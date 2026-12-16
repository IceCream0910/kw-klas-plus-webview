package run

import alert.Alerter
import alert.DailySummary
import board.Board
import board.BoardConfig
import board.BoardKind
import board.BoardType
import board.KwCategory
import board.Notice
import collect.ChangeDetector
import collect.Overlap
import collect.PageWalker
import db.BoardState
import db.BoardStateRepository
import db.Database
import db.NoticeEvent
import db.NoticeRepository
import db.OutboxEntry
import db.OutboxRepository
import db.StatsRepository
import fetch.Backoff
import java.time.Duration as JavaDuration
import java.time.Instant
import kotlin.time.Duration
import kotlin.time.toJavaDuration
import push.MessageBuilder
import push.PushResult
import push.PushSender
import push.QuietHours
import time.Clock
import time.KST

class CollectRunner(
    private val config: BoardConfig,
    private val pages: PageSource,
    private val db: Database,
    private val sender: PushSender,
    private val alerter: Alerter,
    private val clock: Clock,
    private val quietHours: QuietHours,
    private val pollInterval: Duration,
    private val retention: JavaDuration,
    private val dryRun: Boolean,
    private val recorder: RunRecorder,
    private val detector: ChangeDetector = ChangeDetector(),
    private val walker: PageWalker = PageWalker(),
    private val builder: MessageBuilder = MessageBuilder(),
    private val notices: NoticeRepository = NoticeRepository(),
    private val boards: BoardStateRepository = BoardStateRepository(),
    private val outbox: OutboxRepository = OutboxRepository(notices),
    private val stats: StatsRepository = StatsRepository(),
    private val log: (String) -> Unit = ::println,
) {
    private val boardOrder = listOf(BoardKind.MAIN, BoardKind.DEPARTMENT, BoardKind.COLLEGE)
    private val boardIds = config.boards.map { it.boardId }.toSet()

    suspend fun runOnce() {
        val now = clock.now()
        removeUnconfiguredBoards()
        val succeeded = mutableSetOf<String>()
        var freshCount = 0

        for (board in config.boards.sortedBy { boardOrder.indexOf(it.kind) }) {
            val previous = db.read { boards.get(it, board.boardId) } ?: BoardState(board.boardId)
            if (previous.retryAfter?.let { now < it } == true) continue
            val excludeIds = Overlap.excludeIds(board, succeeded) { ids -> db.read { notices.ids(it, ids) } } ?: continue
            val isBaseline = previous.baselineAt == null

            val fetched = try {
                walker.collect(board, isBaseline, known = { ids -> knownIds(board, ids) + ids.filter { it in excludeIds } }) { page ->
                    pages.fetchPage(board, page)
                }
            } catch (e: FetchException) {
                recordFailure(board, previous, now, e.status, e.message ?: "조회 실패")
                continue
            }
            val known = db.read { notices.find(it, board.boardId, fetched.map { n -> n.id }) }.mapValues { it.value.notice }
            val changes = detector.detect(fetched, known, isBaseline, now, excludeIds)
            if (changes == null) {
                recordFailure(board, previous, now, status = null, reason = "파싱 결과 0건", notable = true)
                continue
            }

            if (changes.isBaseline) log("${board.boardId}: 기준선 ${changes.toStore.size}건")
            changes.guarded.forEach { log("${board.boardId}: 작성일 가드 ${it.id} ${it.postedAt} ${it.title} ${it.url}") }
            val fresh = changes.fresh.mapNotNull { sendable(board, it) }
            fresh.forEach { log("${board.boardId}: 새 글 ${it.id} ${it.postedAt} ${it.title} ${it.url}") }
            freshCount += fresh.size

            val titled = fresh.associateBy { it.id }
            val toStore = changes.toStore.map { notice -> titled[notice.id] ?: keepFetchedTitle(board, notice, known[notice.id]) }
            db.transaction { conn ->
                notices.upsert(conn, toStore, now)
                fresh.forEach { outbox.add(conn, board.boardId, it.id, NoticeEvent.NEW, now) }
                boards.save(
                    conn,
                    previous.copy(
                        consecutiveFailures = 0,
                        retryAfter = null,
                        failureAlerted = false,
                        baselineAt = previous.baselineAt ?: now,
                        lastSuccessAt = now,
                    ),
                )
                stats.recordSuccess(conn, board.boardId)
            }
            succeeded += board.boardId
        }

        val sent = if (quietHours.isQuiet(now)) 0 else sendOutbox()
        log(
            "실행 완료: 조회 성공 ${succeeded.size}/${config.boards.size}곳, 새 글 ${freshCount}건, " +
                "발송 ${sent}건, 대기 ${db.read { outbox.count(it) }}건",
        )
        purgeOnceADay(now)
        sendDailySummary(now)
        recorder.recordRunCompleted(clock.now())
    }

    private fun knownIds(board: Board, ids: List<String>): Set<String> = db.read { notices.find(it, board.boardId, ids) }.keys

    // 미디어커뮤니케이션학부는 목록(사이트맵)에 제목이 없어 새 글일 때 상세 페이지에서 읽은 제목을 계속 쓴다.
    private fun keepFetchedTitle(board: Board, notice: Notice, stored: Notice?): Notice =
        if (board.type == BoardType.WIX_SITEMAP && stored != null) notice.copy(title = stored.title) else notice

    private fun removeUnconfiguredBoards() = db.transaction { conn ->
        boards.deleteExcept(conn, boardIds)
        outbox.deleteExcept(conn, boardIds)
        stats.deleteExcept(conn, boardIds)
    }

    private suspend fun sendable(board: Board, notice: Notice): Notice? {
        if (board.type == BoardType.KW_MAIN && board.categoryByName(notice.category.orEmpty()) == null) {
            alerter.warn("${board.name}: 매핑에 없는 카테고리 [${notice.category}] 글을 보내지 않았습니다: ${notice.title} ${notice.url}")
            return null
        }
        val title = pages.fetchTitle(board, notice) ?: return notice
        return notice.copy(title = title)
    }

    private suspend fun recordFailure(
        board: Board,
        previous: BoardState,
        now: Instant,
        status: Int?,
        reason: String,
        notable: Boolean = status != null && status >= 400,
    ) {
        val failures = previous.consecutiveFailures + 1
        val alert = !previous.failureAlerted && (notable || failures >= ALERT_AFTER_FAILURES)
        if (alert) alerter.warn("${board.name}(${board.boardId}) 조회 실패 ${failures}회 연속: $reason")
        // 다음 실행 시각이 지터로 조금 앞당겨져도 건너뛰지 않도록 간격의 절반을 뺀다.
        val retryAfter = now + (Backoff.delayAfter(failures, pollInterval) - pollInterval / 2).toJavaDuration()
        db.transaction { conn ->
            boards.save(
                conn,
                previous.copy(consecutiveFailures = failures, retryAfter = retryAfter, failureAlerted = previous.failureAlerted || alert),
            )
            stats.recordFailure(conn, board.boardId)
        }
    }

    private suspend fun sendOutbox(): Int {
        var sent = 0
        val bundles = db.read { outbox.pending(it) }.groupBy { it.boardId to it.notice?.category.takeIf { _ -> isMain(it.boardId) } }
        for ((key, entries) in bundles) {
            val board = config.boards.firstOrNull { it.boardId == key.first }
            val category: KwCategory? = key.second?.let { board?.categoryByName(it) }
            val sendable = entries.filter { it.notice != null }
            if (board == null || sendable.isEmpty() || (board.kind == BoardKind.MAIN && category == null)) {
                db.transaction { outbox.remove(it, entries.map { e -> e.id }) }
                continue
            }
            val message = builder.build(board, category, sendable.map { it.notice!! })
            when (val result = sender.send(message)) {
                PushResult.Sent -> {
                    db.transaction { conn ->
                        outbox.remove(conn, entries.map { it.id })
                        stats.recordSent(conn, board.boardId, NoticeEvent.NEW, sendable.size)
                    }
                    sent += sendable.size
                }
                is PushResult.Permanent -> {
                    alerter.warn("${message.topic} 발송 실패(다시 보내지 않음): ${result.reason} ${sendable.joinToString { it.notice!!.url }}")
                    db.transaction { outbox.remove(it, entries.map { e -> e.id }) }
                }
                is PushResult.Transient -> {
                    alerter.warn("${message.topic} 발송 실패(다음 실행에서 다시 보냄): ${result.reason}")
                    db.transaction { outbox.recordFailure(it, entries.map(OutboxEntry::id), result.reason) }
                }
            }
        }
        return sent
    }

    private fun purgeOnceADay(now: Instant) {
        val today = now.atZone(KST).toLocalDate()
        if (db.read { stats.meta(it, LAST_PURGE_DATE) } == today.toString()) return
        val removed = db.transaction { conn ->
            notices.purge(conn, seenBefore = now - retention, postedBefore = today.minusDays(retention.toDays()))
                .also { stats.setMeta(conn, LAST_PURGE_DATE, today.toString()) }
        }
        if (removed > 0) log("보관 기간이 지난 글 ${removed}건을 지웠습니다")
    }

    private suspend fun sendDailySummary(now: Instant) {
        val local = now.atZone(KST)
        val today = local.toLocalDate().toString()
        if (local.hour < SUMMARY_HOUR || db.read { stats.meta(it, LAST_SUMMARY_DATE) } == today) return
        val (snapshot, pending) = db.read { stats.snapshot(it) to outbox.count(it) }
        alerter.dailySummary(DailySummary(local.toLocalDate(), snapshot, pending, config.boards.associate { it.boardId to it.name }, dryRun))
        db.transaction { conn ->
            stats.clear(conn)
            stats.setMeta(conn, LAST_SUMMARY_DATE, today)
        }
    }

    private fun isMain(boardId: String) = config.boards.any { it.boardId == boardId && it.kind == BoardKind.MAIN }

    private companion object {
        const val ALERT_AFTER_FAILURES = 3
        const val SUMMARY_HOUR = 9
        const val LAST_SUMMARY_DATE = "last_summary_date"
        const val LAST_PURGE_DATE = "last_purge_date"
    }
}
