package run

import alert.Alerter
import alert.DailySummary
import board.Board
import board.BoardConfig
import board.BoardKind
import board.BoardType
import board.KwCategory
import board.Notice
import detect.NewNoticeDetector
import detect.Overlap
import detect.PageWalker
import fetch.Backoff
import java.time.Instant
import kotlin.time.Duration
import kotlin.time.toJavaDuration
import push.MessageBuilder
import push.PushResult
import push.PushSender
import push.QuietHours
import state.BoardState
import state.BoardStats
import state.LoadedState
import state.State
import state.StateStore
import time.Clock
import time.KST

class NoticeRunner(
    private val config: BoardConfig,
    private val pages: PageSource,
    private val store: StateStore,
    private val sender: PushSender,
    private val alerter: Alerter,
    private val clock: Clock,
    private val quietHours: QuietHours,
    private val pollInterval: Duration,
    private val dryRun: Boolean,
    private val detector: NewNoticeDetector = NewNoticeDetector(),
    private val walker: PageWalker = PageWalker(),
    private val builder: MessageBuilder = MessageBuilder(),
    private val log: (String) -> Unit = ::println,
) {
    private val boardOrder = listOf(BoardKind.MAIN, BoardKind.DEPARTMENT, BoardKind.COLLEGE)

    suspend fun runOnce() {
        val now = clock.now()
        var state = loadState().withoutRemovedBoards()
        val succeeded = mutableSetOf<String>()
        var freshCount = 0

        for (board in config.boards.sortedBy { boardOrder.indexOf(it.kind) }) {
            val previous = state.boards[board.boardId] ?: BoardState()
            if (previous.retryAfterEpochSeconds?.let { now.epochSecond < it } == true) continue
            val excludeIds = Overlap.excludeIds(board, state.boards.mapValues { it.value.seen }, succeeded) ?: continue

            val notices = try {
                walker.collect(board, previous.seen) { page -> pages.fetchPage(board, page) }
            } catch (e: FetchException) {
                state = state.recordFailure(board, previous, now, e.status, e.message ?: "조회 실패")
                continue
            }
            val detection = detector.detect(notices, previous.seen, now, excludeIds)
            if (detection == null) {
                state = state.recordFailure(board, previous, now, status = null, reason = "파싱 결과 0건", notable = true)
                continue
            }

            if (detection.isBaseline) log("${board.boardId}: 기준선 ${notices.size}건")
            detection.guarded.forEach { log("${board.boardId}: 작성일 가드 ${it.id} ${it.postedAt} ${it.title} ${it.url}") }
            val fresh = detection.fresh.mapNotNull { sendable(board, it) }
            fresh.forEach { log("${board.boardId}: 새 글 ${it.id} ${it.postedAt} ${it.title} ${it.url}") }
            freshCount += fresh.size
            state = state.copy(
                boards = state.boards + (board.boardId to BoardState(seen = detection.seen)),
                outbox = state.outbox + fresh.filter { new -> state.outbox.none { it.boardId == new.boardId && it.id == new.id } },
                stats = state.stats.withBoard(board.boardId) { it.copy(successes = it.successes + 1) },
            )
            succeeded += board.boardId
        }
        store.save(state)

        val sentBefore = state.stats.sent
        if (!quietHours.isQuiet(now)) state = sendOutbox(state)
        log(
            "실행 완료: 조회 성공 ${succeeded.size}/${config.boards.size}곳, 새 글 ${freshCount}건, " +
                "발송 ${state.stats.sent - sentBefore}건, 대기 ${state.outbox.size}건",
        )
        state = sendDailySummary(state, now)
        store.recordRunCompleted(clock.now())
    }

    private fun State.withoutRemovedBoards(): State {
        val ids = config.boards.map { it.boardId }.toSet()
        return copy(boards = boards.filterKeys { it in ids }, stats = stats.copy(boards = stats.boards.filterKeys { it in ids }))
    }

    private suspend fun loadState(): State = when (val loaded = store.load()) {
        is LoadedState.Ok -> loaded.state
        LoadedState.Missing -> State()
        is LoadedState.Corrupt -> {
            alerter.warn("상태 파일을 읽지 못해 모든 게시판의 기준선을 다시 잡습니다: ${loaded.reason}")
            State()
        }
    }

    private suspend fun sendable(board: Board, notice: Notice): Notice? {
        if (board.type == BoardType.KW_MAIN && board.categoryByName(notice.category.orEmpty()) == null) {
            alerter.warn("${board.name}: 매핑에 없는 카테고리 [${notice.category}] 글을 보내지 않았습니다: ${notice.title} ${notice.url}")
            return null
        }
        val title = pages.fetchTitle(board, notice) ?: return notice
        return notice.copy(title = title)
    }

    private suspend fun State.recordFailure(
        board: Board,
        previous: BoardState,
        now: Instant,
        status: Int?,
        reason: String,
        notable: Boolean = status != null && status >= 400,
    ): State {
        val failures = previous.consecutiveFailures + 1
        val alert = !previous.failureAlerted && (notable || failures >= ALERT_AFTER_FAILURES)
        if (alert) alerter.warn("${board.name}(${board.boardId}) 조회 실패 ${failures}회 연속: $reason")
        // 다음 실행 시각이 지터로 조금 앞당겨져도 건너뛰지 않도록 간격의 절반을 뺀다.
        val retryAfter = now + (Backoff.delayAfter(failures, pollInterval) - pollInterval / 2).toJavaDuration()
        val failed = previous.copy(
            consecutiveFailures = failures,
            retryAfterEpochSeconds = retryAfter.epochSecond,
            failureAlerted = previous.failureAlerted || alert,
        )
        return copy(
            boards = boards + (board.boardId to failed),
            stats = stats.withBoard(board.boardId) { it.copy(failures = it.failures + 1) },
        )
    }

    private suspend fun sendOutbox(initial: State): State {
        var state = initial
        val bundles = initial.outbox.groupBy { it.boardId to it.category.takeIf { _ -> isMain(it.boardId) } }
        for ((key, notices) in bundles) {
            val board = config.boards.firstOrNull { it.boardId == key.first }
            val category: KwCategory? = key.second?.let { board?.categoryByName(it) }
            if (board == null || (board.kind == BoardKind.MAIN && category == null)) {
                state = state.withoutOutbox(notices)
                continue
            }
            val message = builder.build(board, category, notices)
            when (val result = sender.send(message)) {
                PushResult.Sent -> state = state.withoutOutbox(notices).let { it.copy(stats = it.stats.copy(sent = it.stats.sent + notices.size)) }
                is PushResult.Permanent -> {
                    alerter.warn("${message.topic} 발송 실패(다시 보내지 않음): ${result.reason} ${notices.joinToString { it.url }}")
                    state = state.withoutOutbox(notices)
                }
                is PushResult.Transient -> alerter.warn("${message.topic} 발송 실패(다음 실행에서 다시 보냄): ${result.reason}")
            }
            store.save(state)
        }
        return state
    }

    private suspend fun sendDailySummary(state: State, now: Instant): State {
        val local = now.atZone(KST)
        val today = local.toLocalDate().toString()
        if (local.hour < SUMMARY_HOUR || state.lastSummaryDate == today) return state
        alerter.dailySummary(
            DailySummary(local.toLocalDate(), state.stats, state.outbox.size, config.boards.associate { it.boardId to it.name }, dryRun),
        )
        return state.copy(stats = state.stats.copy(boards = emptyMap(), sent = 0), lastSummaryDate = today).also(store::save)
    }

    private fun isMain(boardId: String) = config.boards.any { it.boardId == boardId && it.kind == BoardKind.MAIN }

    private fun State.withoutOutbox(sent: List<Notice>) = copy(outbox = outbox - sent.toSet())

    private fun state.DailyStats.withBoard(boardId: String, change: (BoardStats) -> BoardStats) =
        copy(boards = boards + (boardId to change(boards[boardId] ?: BoardStats())))

    private companion object {
        const val ALERT_AFTER_FAILURES = 3
        const val SUMMARY_HOUR = 9
    }
}
