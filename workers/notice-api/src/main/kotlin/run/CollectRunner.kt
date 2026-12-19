package run

import alert.Alerter
import alert.DailySummary
import alert.KeywordSummary
import board.Board
import board.BoardConfig
import board.BoardKind
import board.BoardType
import board.KwCategory
import board.Notice
import board.NoticeEvent
import board.detectsUpdates
import collect.Backfill
import collect.ChangeDetector
import collect.Overlap
import collect.PageWalker
import collect.Schedule
import db.BoardState
import db.BoardStateRepository
import db.Database
import db.KeywordRepository
import db.NoticeRepository
import db.OutboxRepository
import db.StatsRepository
import fetch.Backoff
import keyword.Keywords
import push.MessageBuilder
import push.PushMessage
import push.PushResult
import push.PushSender
import push.TitleCleaner
import time.Clock
import time.KST
import java.time.Instant
import kotlin.time.toJavaDuration
import java.time.Duration as JavaDuration

class CollectRunner(
    private val config: BoardConfig,
    private val pages: PageSource,
    private val db: Database,
    private val sender: PushSender,
    private val alerter: Alerter,
    private val clock: Clock,
    private val retention: JavaDuration,
    private val dryRun: Boolean,
    private val recorder: RunRecorder,
    private val beforeBoards: suspend () -> Unit = {},
    private val backfillPagesPerRun: Int = BACKFILL_PAGES_PER_RUN,
    private val keywordLimit: Int = Keywords.LIMIT,
    private val detector: ChangeDetector = ChangeDetector(),
    private val walker: PageWalker = PageWalker(),
    private val builder: MessageBuilder = MessageBuilder(),
    private val notices: NoticeRepository = NoticeRepository(),
    private val boards: BoardStateRepository = BoardStateRepository(),
    private val outbox: OutboxRepository = OutboxRepository(notices),
    private val stats: StatsRepository = StatsRepository(),
    private val keywordStore: KeywordRepository = KeywordRepository(),
    private val log: (String) -> Unit = ::println,
) {
    private val boardIds = config.boards.map { it.boardId }.toSet()

    suspend fun runOnce() {
        val now = clock.now()
        removeUnconfiguredBoards()
        val states = db.read { boards.all(it) }
        val due = Schedule.due(config.boards, states, now)
        // 조회할 게시판이 없으면 학교 사이트만 부르지 않는다. 남은 대기열, 보관 정리, 하루 요약은 실행마다 한다.
        val collecting = due.isNotEmpty() || backfillTargets(states).isNotEmpty()
        if (collecting) beforeBoards()
        val succeeded = mutableSetOf<String>()
        var freshCount = 0
        var updatedCount = 0
        var keywordCount = 0

        for (board in due) {
            val previous = db.read { boards.get(it, board.boardId) } ?: BoardState(board.boardId)
            val excludeIds = Overlap.excludeIds(board, succeeded) { ids -> db.read { notices.ids(it, ids) } }
            if (excludeIds == null) {
                defer(board, previous, now, blockers = board.excludeIdsFrom.filterNot { it in succeeded })
                continue
            }
            val isBaseline = previous.baselineAt == null
            // 학과 글은 aicon이 마지막으로 성공한 실행까지 받은 것만 멈춤 기준으로 쓴다. 그 뒤에 받은 글은 aicon이 아직 지나가지 않았다.
            // 같은 초에 다시 실행되거나 시계가 뒤로 가도 이번 실행에서 받은 글은 넣지 않도록 상한을 now 직전으로 둔다.
            val seenByLastSuccess = if (excludeIds.isEmpty() || previous.lastSuccessAt == null) {
                emptySet()
            } else {
                val seenUntil = minOf(previous.lastSuccessAt, now.minusSeconds(1))
                db.read { notices.ids(it, board.excludeIdsFrom.toSet(), firstSeenAtMost = seenUntil) }
            }

            val fetched = try {
                walker.collect(board, isBaseline, seenByLastSuccess, stored = { ids -> storedNotices(board, ids) }) { page ->
                    pages.fetchPage(board, page)
                }
            } catch (e: FetchException) {
                recordFailure(board, previous, now, e.status, e.message ?: "조회 실패", notable = e.isNotable)
                continue
            }
            val known = db.read { notices.find(it, board.boardId, fetched.map { n -> n.id }) }.mapValues { it.value.notice }
            val changes = detector.detect(fetched, known, isBaseline, now, excludeIds, detectUpdates = board.detectsUpdates)
            if (changes == null) {
                recordFailure(board, previous, now, status = null, reason = "파싱 결과 0건", notable = true)
                continue
            }

            if (changes.isBaseline) log("${board.boardId}: 기준선 ${changes.toStore.size}건")
            changes.guarded.forEach {
                val modified = it.modifiedAt?.let { date -> " 수정일 $date" }.orEmpty()
                log("${board.boardId}: 작성일 가드 ${it.id} ${it.postedAt}$modified ${it.title} ${it.url}")
            }
            val fresh = changes.fresh.mapNotNull { sendable(board, it) }
            fresh.forEach { log("${board.boardId}: 새 글 ${it.id} ${it.postedAt} ${it.title} ${it.url}") }
            freshCount += fresh.size
            val updated = changes.updated.filter { board.type != BoardType.KW_MAIN || board.categoryByName(it.category.orEmpty()) != null }
            updated.forEach { log("${board.boardId}: 수정 ${it.id} ${it.modifiedAt} ${it.title} ${it.url}") }
            updatedCount += updated.size

            val titled = fresh.associateBy { it.id }
            val toStore = changes.toStore.map { notice -> titled[notice.id] ?: keepStoredFields(board, notice, known[notice.id]) }
            db.transaction { conn ->
                notices.upsert(conn, toStore, now)
                // 고정 글은 일반 글보다 앞에 나오므로, 읽은 페이지에 일반 글이 있어야 고정 글을 모두 본 것이다.
                // 고정 글이 페이지 칸을 차지하는 게시판은 고정 글이 많으면 다음 페이지로 넘어간다.
                if (fetched.any { !it.isPinned }) {
                    notices.unpinExcept(conn, board.boardId, toStore.filter { it.isPinned }.map { it.id }.toSet())
                }
                fresh.forEach { outbox.add(conn, board.boardId, it.id, NoticeEvent.NEW, now) }
                val registered = if (fresh.isEmpty()) emptyList() else keywordStore.all(conn)
                fresh.forEach { notice ->
                    val title = TitleCleaner.clean(notice.title)
                    Keywords.matching(title, registered).forEach {
                        outbox.add(conn, board.boardId, notice.id, NoticeEvent.NEW, now, keyword = it)
                        keywordCount++
                    }
                }
                updated.forEach { outbox.add(conn, board.boardId, it.id, NoticeEvent.UPDATED, now) }
                boards.save(
                    conn,
                    previous.copy(
                        consecutiveFailures = 0,
                        nextPollAt = now + board.pollInterval.toJavaDuration(),
                        failureAlerted = false,
                        baselineAt = previous.baselineAt ?: now,
                        lastSuccessAt = now,
                    ),
                )
                stats.recordSuccess(conn, board.boardId)
            }
            succeeded += board.boardId
        }

        if (collecting) backfill(now)
        val sent = sendOutbox()
        if (collecting || sent > 0) {
            log(
                "실행 완료: 조회 성공 ${succeeded.size}/${due.size}곳, 새 글 ${freshCount}건, 수정 ${updatedCount}건, 키워드 ${keywordCount}건, " +
                    "발송 ${sent}건, 대기 ${db.read { outbox.count(it) }}건",
            )
        }
        purgeOnceADay(now)
        sendDailySummary(now)
        recorder.recordRunCompleted(clock.now())
    }

    // aicon은 학과 게시판 backfill이 끝난 뒤에 해야 학과 글을 aicon 글로 저장하지 않는다.
    private fun backfillTargets(states: Map<String, BoardState>): List<Board> {
        if (backfillPagesPerRun <= 0) return emptyList()
        fun done(boardId: String) = states[boardId]?.backfillCursor == Backfill.DONE
        return Schedule.ordered(config.boards).filter { board ->
            val state = states[board.boardId]
            state != null && state.baselineAt != null && state.consecutiveFailures == 0 && !done(board.boardId) &&
                board.excludeIdsFrom.all(::done)
        }
    }

    private suspend fun backfill(now: Instant) {
        var budget = backfillPagesPerRun
        while (budget > 0) {
            val board = backfillTargets(db.read { boards.all(it) }).firstOrNull() ?: return
            var state = db.read { boards.get(it, board.boardId) }!!
            val step = Backfill.next(board, state.backfillCursor)
            if (step == null) {
                db.transaction { boards.save(it, state.copy(backfillCursor = Backfill.DONE)) }
                continue
            }
            budget--
            val listed = try {
                pages.fetchPage(board, step.page, step.category)
            } catch (e: FetchException) {
                recordFailure(board, state, now, e.status, "backfill ${step.key}: ${e.message ?: "조회 실패"}", notable = e.isNotable)
                continue
            }
            val excludeIds = if (board.excludeIdsFrom.isEmpty()) emptySet() else db.read { notices.ids(it, board.excludeIdsFrom.toSet()) }
            val known = db.read { notices.find(it, board.boardId, listed.map { n -> n.id }) }.keys
            val toStore = detector.backfillable(listed, known, now, excludeIds)
            state = state.copy(backfillCursor = Backfill.after(board, step, empty = listed.isEmpty()))
            db.transaction { conn ->
                notices.upsert(conn, toStore, now)
                boards.save(conn, state)
            }
            log(
                "${board.boardId}: backfill ${step.key} ${listed.size}건 중 ${toStore.size}건 저장" +
                    if (state.backfillCursor == Backfill.DONE) ", 완료" else "",
            )
        }
    }

    private fun storedNotices(board: Board, ids: List<String>): Map<String, Notice> =
        db.read { notices.find(it, board.boardId, ids) }.mapValues { it.value.notice }

    // 미디어커뮤니케이션학부는 목록(사이트맵)에 제목과 작성일이 없다. 새 글일 때 상세 페이지에서 읽은 제목과
    // 처음 본 lastmod(작성일)를 계속 쓰고, 그 뒤로 바뀌는 lastmod는 수정일로만 둔다.
    private fun keepStoredFields(board: Board, notice: Notice, stored: Notice?): Notice =
        if (board.type == BoardType.WIX_SITEMAP && stored != null) notice.copy(title = stored.title, postedAt = stored.postedAt) else notice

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

    // 학과 게시판이 실패한 실행에서는 aicon 목록의 학과 글을 거를 수 없어 조회하지 않는다.
    // 매분 다시 시도하지 않도록 학과 게시판의 다음 조회 시각까지 미루고, 계속 미뤄지면 알 수 있게 실패로 센다.
    private suspend fun defer(board: Board, previous: BoardState, now: Instant, blockers: List<String>) {
        val states = db.read { boards.all(it) }
        val nextPollAt = blockers.mapNotNull { states[it]?.nextPollAt }.minOrNull()?.let { maxOf(it, now) }
            ?: (now + board.pollInterval.toJavaDuration())
        val names = blockers.joinToString { id -> config.boards.firstOrNull { it.boardId == id }?.let { "${it.name}($id)" } ?: id }
        recordFailure(board, previous, now, status = null, reason = "학과 게시판 ${names}이 실패해 조회를 미뤘습니다", nextPollAt = nextPollAt)
    }

    private val FetchException.isNotable: Boolean get() = this is ParseException || (status != null && status >= 400)

    private suspend fun recordFailure(
        board: Board,
        previous: BoardState,
        now: Instant,
        status: Int?,
        reason: String,
        notable: Boolean = status != null && status >= 400,
        nextPollAt: Instant? = null,
    ) {
        val failures = previous.consecutiveFailures + 1
        val alert = !previous.failureAlerted && (notable || failures >= ALERT_AFTER_FAILURES)
        if (alert) alerter.warn("${board.name}(${board.boardId}) 조회 실패 ${failures}회 연속: $reason")
        val nextPollAt = nextPollAt ?: (now + Backoff.delayAfter(failures, board.pollInterval).toJavaDuration())
        db.transaction { conn ->
            boards.save(
                conn,
                previous.copy(consecutiveFailures = failures, nextPollAt = nextPollAt, failureAlerted = previous.failureAlerted || alert),
            )
            stats.recordFailure(conn, board.boardId)
        }
    }

    private suspend fun sendOutbox(): Int {
        var sent = 0
        val failedTopics = mutableSetOf<String>()
        val groups = db.read { outbox.pending(it) }.groupBy { Triple(it.boardId, it.noticeId, it.event) }.values
        for (entries in groups) {
            val first = entries.first()
            val board = config.boards.firstOrNull { it.boardId == first.boardId }
            val notice = first.notice
            val category: KwCategory? = notice?.category?.let { board?.categoryByName(it) }
            if (board == null || notice == null || (board.kind == BoardKind.MAIN && category == null)) {
                db.transaction { outbox.remove(it, entries.map { e -> e.id }) }
                continue
            }
            // 게시판 토픽을 먼저 두고 키워드 토픽을 이어 붙여 다섯 개씩 나눈다. 묶음마다 메시지 하나다.
            val chunks = entries.sortedWith(compareBy(nullsFirst()) { it.keyword }).chunked(PushMessage.MAX_CONDITION_TOPICS)
            for (chunk in chunks) {
                val ids = chunk.map { it.id }
                val message = builder.build(board, category, notice, first.event, chunk.map { it.keyword })
                if (message.topics.any { it in failedTopics }) continue
                when (val result = sender.send(message)) {
                    PushResult.Sent -> {
                        db.transaction { conn ->
                            outbox.remove(conn, ids)
                            if (chunk.any { it.keyword == null }) stats.recordSent(conn, board.boardId, first.event, 1)
                            chunk.count { it.keyword != null }.takeIf { it > 0 }?.let { stats.recordKeywordSent(conn, board.boardId, it) }
                        }
                        sent++
                    }

                    is PushResult.Permanent -> {
                        alerter.warn("${message.target} 발송 실패(다시 보내지 않음): ${result.reason} ${notice.title} ${notice.url}")
                        db.transaction { outbox.remove(it, ids) }
                    }

                    is PushResult.Transient -> {
                        // 같은 토픽은 이번 실행에서 더 보내지 않고 다음 실행에서 함께 다시 보낸다. 성공한 묶음은 이미 지웠으므로 다시 보내지 않는다.
                        failedTopics += message.topics
                        // 대기열은 실행마다 다시 보내므로, 경고는 그 항목이 처음 실패했을 때만 보낸다.
                        if (chunk.any { it.attempts == 0 }) alerter.warn("${message.target} 발송 실패(다음 실행에서 다시 보냄): ${result.reason}")
                        db.transaction { outbox.recordFailure(it, ids, result.reason) }
                    }
                }
            }
        }
        return sent
    }

    private fun purgeOnceADay(now: Instant) {
        val today = now.atZone(KST).toLocalDate()
        if (db.read { stats.meta(it, LAST_PURGE_DATE) } == today.toString()) return
        val removed = db.transaction { conn ->
            val expired = keywordStore.purge(conn, registeredBefore = now - Keywords.TTL)
            if (expired > 0) log("오래 다시 등록되지 않은 키워드 ${expired}개를 지웠습니다")
            notices.purge(conn, seenBefore = now - retention, postedBefore = today.minusDays(retention.toDays()))
                .also { stats.setMeta(conn, LAST_PURGE_DATE, today.toString()) }
        }
        if (removed > 0) log("보관 기간이 지난 글 ${removed}건을 지웠습니다")
    }

    private suspend fun sendDailySummary(now: Instant) {
        val local = now.atZone(KST)
        val today = local.toLocalDate().toString()
        if (local.hour < SUMMARY_HOUR || db.read { stats.meta(it, LAST_SUMMARY_DATE) } == today) return
        val (snapshot, pending, states) = db.read { Triple(stats.snapshot(it), outbox.count(it), boards.all(it)) }
        val backfillRemaining = config.boards.map { it.boardId }.filter { states[it]?.backfillCursor != Backfill.DONE }
        val keywordSummary = KeywordSummary(registered = db.read { keywordStore.count(it) }, limit = keywordLimit)
        alerter.dailySummary(
            DailySummary(
                local.toLocalDate(),
                snapshot,
                pending,
                config.boards.associate { it.boardId to it.name },
                dryRun,
                keywords = keywordSummary,
                backfillRemaining = backfillRemaining,
            ),
        )
        db.transaction { conn ->
            stats.clear(conn)
            stats.setMeta(conn, LAST_SUMMARY_DATE, today)
        }
    }

    private companion object {
        const val ALERT_AFTER_FAILURES = 3
        const val BACKFILL_PAGES_PER_RUN = 5
        const val SUMMARY_HOUR = 9
        const val LAST_SUMMARY_DATE = "last_summary_date"
        const val LAST_PURGE_DATE = "last_purge_date"
    }
}
