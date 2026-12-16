package run

import board.Board
import board.BoardConfig
import board.Fixtures
import board.Notice
import board.pageUrl
import db.BoardState
import db.BoardStateRepository
import db.NoticeEvent
import db.NoticeRepository
import db.OutboxRepository
import db.StatsRepository
import db.tempDatabase
import fetch.FetchResult
import fetch.Pacer
import fetch.Sleeper
import java.io.File
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.random.Random
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.runBlocking
import push.PushResult
import push.QuietHours
import time.KST
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CollectRunnerTest {
    private val all = BoardConfig.load(File("config/boards.json").readText())
    private val config = BoardConfig(all.boards.filter { it.boardId in setOf("kw", "ce", "cs", "ic", "cni", "aicon", "kwmedia") })
    private val http = FakeHttp()
    private val sender = FakePushSender()
    private val alerter = FakeAlerter()
    private val db = tempDatabase()
    private val notices = NoticeRepository()
    private val boards = BoardStateRepository()
    private val outbox = OutboxRepository()
    private val stats = StatsRepository()
    private val recorder = FakeRunRecorder()
    private val clock = FakeClock(kst(2026, 12, 13, 12, 0))
    private val logs = mutableListOf<String>()

    private val kwmediaIndex = "https://www.kwmedia.info/dynamic-notices-2026_p_3f002cf8_9fdf_4635_aa13_830a04311d3e_0_5000-sitemap.xml"
    private val kwmediaFirst = "https://www.kwmedia.info/notices-2026/" +
        "%EB%AF%B8%EB%94%94%EC%96%B4-2027%ED%95%99%EB%85%84%EB%8F%84-1%ED%95%99%EA%B8%B0-" +
        "%ED%94%84%EB%A1%A0%ED%8B%B0%EC%96%B4%EC%9E%A5%ED%95%99%EA%B8%88-%EC%8B%A0%EC%B2%AD-%EC%95%88%EB%82%B4"

    init {
        config.boards.filter { it.boardId != "kwmedia" }.forEach { board ->
            listOf(1, 2).forEach { page -> http.routes[board.pageUrl(page)] = fixture(board, "${board.boardId}/page$page.html") }
        }
        val kwmedia = config.board("kwmedia")
        http.routes[kwmedia.url] = fixture(kwmedia, "kwmedia/sitemap.xml")
        http.routes[kwmediaIndex] = fixture(kwmedia, "kwmedia/notices-sitemap.xml")
        http.routes[kwmediaFirst] = fixture(kwmedia, "kwmedia/detail.html")
    }

    private fun fixture(board: Board, path: String) = FetchResult.Success(Fixtures.read(path, board.charset))

    private fun kst(y: Int, m: Int, d: Int, h: Int, min: Int): Instant = LocalDateTime.of(y, m, d, h, min).atZone(KST).toInstant()

    private fun runner(quiet: Boolean = false) = CollectRunner(
        config = config,
        pages = HttpPageSource(http, Pacer(Random(0), Sleeper {})),
        db = db,
        sender = sender,
        alerter = alerter,
        clock = clock,
        quietHours = QuietHours(enabled = quiet),
        pollInterval = 15.minutes,
        retention = Duration.ofDays(365),
        dryRun = false,
        recorder = recorder,
        log = { logs += it },
    )

    private fun run(quiet: Boolean = false) = runBlocking { runner(quiet).runOnce() }

    private fun baseline() {
        run()
        sender.sent.clear()
        alerter.warnings.clear()
        alerter.summaries.clear()
        http.requested.clear()
    }

    private fun forget(boardId: String, vararg ids: String) = db.transaction { conn ->
        conn.prepareStatement("DELETE FROM notices WHERE board_id = ? AND notice_id = ?").use { st ->
            ids.forEach {
                st.setString(1, boardId)
                st.setString(2, it)
                st.executeUpdate()
            }
        }
    }

    private fun stored(boardId: String): Set<String> = db.read { notices.ids(it, setOf(boardId)) }

    private fun storedNotice(boardId: String, id: String): Notice = db.read { notices.find(it, boardId, listOf(id)) }.getValue(id).notice

    private fun boardState(boardId: String): BoardState = db.read { boards.get(it, boardId) }!!

    private fun pending() = db.read { outbox.pending(it) }

    private fun resetRetry() = db.transaction { conn -> boards.all(conn).values.forEach { boards.save(conn, it.copy(retryAfter = null)) } }

    @Test
    fun `처음 실행하면 기준선만 잡고 알림을 보내지 않는다`() {
        run()
        assertEquals(emptyList(), sender.sent)
        assertEquals(config.boards.map { it.boardId }.toSet(), db.read { boards.all(it).keys })
        assertTrue(config.boards.all { boardState(it.boardId).baselineAt == clock.now })
        assertTrue("53844" in stored("kw"))
        assertTrue(kwmediaFirst in stored("kwmedia"))
        assertEquals(emptyList(), pending())
        assertEquals(clock.now, recorder.lastRun)
        assertEquals(emptyList(), alerter.warnings)
    }

    @Test
    fun `목록에서 읽은 필드를 함께 저장한다`() {
        run()
        val notice = storedNotice("kw", "52442")
        assertEquals("학생상담센터", notice.author)
        assertEquals(LocalDate.of(2026, 12, 7), notice.modifiedAt)
        assertEquals(true, notice.hasAttachment)
        assertEquals("학생", notice.category)
    }

    @Test
    fun `새 글을 카테고리 토픽으로 보내고 작성일이 지난 글은 보내지 않는다`() {
        baseline()
        forget("kw", "53845")
        forget("ce", "3596")
        run()
        val message = sender.sent.single()
        assertEquals("notice-kw-general", message.topic)
        assertEquals("일반 새 공지", message.title)
        assertEquals("2027학년도 1학기 '글로벌 사회봉사' 교과목 참여 학생 사전 모집", message.body)
        assertTrue("53845" in stored("kw") && "3596" in stored("ce"))
        assertEquals(emptyList(), pending())
        assertEquals(1, db.read { stats.snapshot(it) }.sentNew)
    }

    @Test
    fun `새 글과 작성일 가드에 걸린 글, 실행 요약을 로그로 남긴다`() {
        baseline()
        logs.clear()
        forget("kw", "53845")
        forget("ce", "3596")
        run()
        assertTrue(logs.any { "새 글" in it && "53845" in it && "글로벌 사회봉사" in it }, "$logs")
        assertTrue(logs.any { "작성일 가드" in it && "3596" in it && "2026-12-04" in it }, "$logs")
        assertTrue(logs.any { "실행 완료" in it && "새 글 1건" in it && "발송 1건" in it }, "$logs")
    }

    @Test
    fun `조회 순서는 전체 공지, 학과, 단과대이다`() {
        run()
        val order = http.requested.mapNotNull { url -> config.boards.firstOrNull { url.startsWith(it.url) }?.boardId }.distinct()
        assertEquals("kw", order.first())
        assertEquals("aicon", order.last())
    }

    @Test
    fun `aicon은 학과 게시판에 있는 글을 보내지도 aicon 글로 저장하지도 않는다`() {
        baseline()
        assertTrue("3596" in stored("ce") && "3596" !in stored("aicon"))
        clock.now = kst(2026, 12, 5, 12, 0)
        forget("ce", "3596")
        run()
        assertEquals(listOf("notice-ce"), sender.sent.map { it.topic })
        assertTrue("3596" !in stored("aicon"))
    }

    @Test
    fun `aicon 자체 글은 aicon 토픽으로 보낸다`() {
        baseline()
        forget("aicon", "3616")
        run()
        assertEquals("notice-aicon", sender.sent.single().topic)
        assertEquals("인공지능융합대학 새 공지", sender.sent.single().title)
    }

    @Test
    fun `학과 게시판 하나가 실패하면 aicon은 조회도 상태 갱신도 하지 않는다`() {
        baseline()
        forget("aicon", "3616")
        val aiconBefore = boardState("aicon")
        http.routes[config.board("cs").pageUrl(1)] = FetchResult.Failure(503, "HTTP 503")
        run()
        assertTrue(http.requested.none { it.startsWith(config.board("aicon").url) })
        assertEquals(aiconBefore, boardState("aicon"))
        assertEquals(emptyList(), sender.sent)
        assertEquals(1, boardState("cs").consecutiveFailures)
    }

    @Test
    fun `야간 보류를 켜면 야간에 찾은 글은 08시 이후 첫 실행에서 보낸다`() {
        baseline()
        clock.now = kst(2026, 12, 13, 3, 0)
        forget("kw", "53845", "53839")
        run(quiet = true)
        assertEquals(emptyList(), sender.sent)
        assertEquals(setOf("53845", "53839"), pending().map { it.noticeId }.toSet())

        clock.now = kst(2026, 12, 13, 8, 5)
        run(quiet = true)
        assertEquals(emptyList(), pending())
        assertEquals("일반 새 공지 2건", sender.sent.single().title)
    }

    @Test
    fun `같은 토픽의 새 글 여러 건은 알림 하나로 묶는다`() {
        baseline()
        forget("kw", "53845", "53839", "53841")
        run()
        assertEquals(2, sender.sent.size)
        assertEquals("일반 새 공지 2건", sender.sent.single { it.topic == "notice-kw-general" }.title)
        assertEquals("학사 새 공지", sender.sent.single { it.topic == "notice-kw-academic" }.title)
    }

    @Test
    fun `야간 보류가 꺼져 있으면 야간에도 바로 보낸다`() {
        baseline()
        clock.now = kst(2026, 12, 13, 3, 0)
        forget("kw", "53845")
        run()
        assertEquals(1, sender.sent.size)
    }

    @Test
    fun `일시적 오류는 대기열에 남겨 다음 실행에서 다시 보내고 다른 토픽은 그대로 보낸다`() {
        baseline()
        forget("kw", "53845")
        forget("aicon", "3616")
        sender.resultFor = { if (it.topic == "notice-aicon") PushResult.Transient("UNAVAILABLE") else PushResult.Sent }
        run()
        assertEquals(listOf("notice-kw-general"), sender.sent.map { it.topic })
        val left = pending().single()
        assertEquals("3616", left.noticeId)
        assertEquals(1, left.attempts)
        assertTrue(alerter.warnings.any { "UNAVAILABLE" in it })

        sender.resultFor = { PushResult.Sent }
        run()
        assertEquals(listOf("notice-kw-general", "notice-aicon"), sender.sent.map { it.topic })
        assertEquals(emptyList(), pending())
    }

    @Test
    fun `영구 오류는 경고하고 대기열에서 뺀다`() {
        baseline()
        forget("aicon", "3616")
        sender.resultFor = { PushResult.Permanent("INVALID_ARGUMENT") }
        run()
        assertEquals(emptyList(), pending())
        assertTrue(alerter.warnings.any { "INVALID_ARGUMENT" in it && "notice-aicon" in it })
    }

    @Test
    fun `매핑에 없는 카테고리는 보내지 않고 경고한 뒤 저장만 한다`() {
        baseline()
        val kw = config.board("kw")
        http.routes[kw.pageUrl(1)] = FetchResult.Success(
            """
            <div class="board-list-box"><ul>
              <li class=""><div class="board-text">
                <a href="/ko/life/notice.jsp?BoardMode=view&DUID=99999"><strong class='category'>[신설]</strong> 새 카테고리 글</a>
                <p class="info">작성일 2026-12-13 | 수정일 2026-12-13 | 담당</p></div></li>
              <li class=""><div class="board-text">
                <a href="/ko/life/notice.jsp?BoardMode=view&DUID=53845"><strong class='category'>[일반]</strong> 본 글</a>
                <p class="info">작성일 2026-12-11 | 수정일 2026-12-11 | 담당</p></div></li>
            </ul></div>
            """.trimIndent(),
        )
        run()
        assertEquals(emptyList(), sender.sent)
        assertEquals(emptyList(), pending())
        assertTrue(alerter.warnings.any { "신설" in it && "새 카테고리 글" in it })
        assertTrue("99999" in stored("kw"))
    }

    @Test
    fun `파싱 결과가 0건이면 DB를 바꾸지 않고 경고한다`() {
        baseline()
        val before = stored("ce")
        http.routes[config.board("ce").pageUrl(1)] = FetchResult.Success("<html><body>점검 중</body></html>")
        run()
        assertEquals(before, stored("ce"))
        assertEquals(1, boardState("ce").consecutiveFailures)
        assertTrue(alerter.warnings.any { "컴퓨터정보공학부" in it && "0건" in it })
    }

    @Test
    fun `연속으로 실패한 게시판은 조회 간격을 늘리고 성공하면 되돌린다`() {
        baseline()
        val ce = config.board("ce")
        http.routes[ce.pageUrl(1)] = FetchResult.Failure(null, "timeout")
        run()
        clock.now = clock.now.plusSeconds(15 * 60)
        run()
        assertEquals(2, boardState("ce").consecutiveFailures)
        val retryAfter = assertNotNull(boardState("ce").retryAfter)
        assertTrue(retryAfter.epochSecond > clock.now.epochSecond + 15 * 60)

        http.requested.clear()
        clock.now = clock.now.plusSeconds(15 * 60)
        run()
        assertTrue(http.requested.none { it.startsWith(ce.url) })

        http.routes[ce.pageUrl(1)] = fixture(ce, "ce/page1.html")
        clock.now = retryAfter.plusSeconds(60)
        run()
        assertEquals(0, boardState("ce").consecutiveFailures)
        assertNull(boardState("ce").retryAfter)
        assertEquals(clock.now, boardState("ce").lastSuccessAt)
    }

    @Test
    fun `HTTP 4xx·5xx는 첫 실패에, 그 밖의 실패는 3번 연속일 때 경고한다`() {
        baseline()
        http.routes[config.board("ce").pageUrl(1)] = FetchResult.Failure(403, "HTTP 403")
        http.routes[config.board("cs").pageUrl(1)] = FetchResult.Failure(null, "timeout")
        repeat(3) { i ->
            resetRetry()
            run()
            val ce = alerter.warnings.count { "컴퓨터정보공학부" in it }
            val cs = alerter.warnings.count { "소프트웨어학부" in it }
            assertEquals(1, ce, "run $i")
            assertEquals(if (i == 2) 1 else 0, cs, "run $i")
        }
    }

    @Test
    fun `오전 9시 이후 첫 실행에서 하루 요약을 한 번 보낸다`() {
        clock.now = kst(2026, 12, 13, 8, 50)
        run()
        assertEquals(emptyList(), alerter.summaries)

        clock.now = kst(2026, 12, 13, 9, 5)
        run()
        val summary = alerter.summaries.single()
        assertEquals(2, summary.stats.boards.getValue("ce").successes)
        assertEquals("컴퓨터정보공학부", summary.names["ce"])
        assertEquals(emptyMap(), db.read { stats.snapshot(it) }.boards)

        clock.now = kst(2026, 12, 13, 9, 20)
        run()
        assertEquals(1, alerter.summaries.size)
    }

    @Test
    fun `설정에서 뺀 게시판은 수집 상태, 대기열, 하루 요약에서 지우고 공지는 남긴다`() {
        clock.now = kst(2026, 12, 13, 8, 50)
        run()
        val sports = Notice("sports", "68", "글", "https://sports.kw.ac.kr/68", LocalDate.of(2026, 12, 13), isPinned = false)
        db.transaction { conn ->
            boards.save(conn, BoardState("sports", consecutiveFailures = 1))
            notices.upsert(conn, listOf(sports), clock.now)
            outbox.add(conn, "sports", "68", NoticeEvent.NEW, clock.now)
            stats.recordFailure(conn, "sports")
        }

        clock.now = kst(2026, 12, 13, 9, 5)
        run()
        val summary = alerter.summaries.single()
        assertTrue("sports" !in summary.stats.boards, "${summary.stats.boards.keys}")
        assertNull(db.read { boards.get(it, "sports") })
        assertTrue(pending().none { it.boardId == "sports" })
        assertEquals(setOf("68"), stored("sports"))
    }

    @Test
    fun `미디어커뮤니케이션학부 새 글은 상세 페이지 제목으로 보내고 그 제목을 계속 유지한다`() {
        clock.now = kst(2026, 12, 3, 12, 0)
        baseline()
        forget("kwmedia", kwmediaFirst)
        run()
        val message = sender.sent.single()
        assertEquals("미디어커뮤니케이션학부 새 공지", message.title)
        assertEquals("[미디어] 2027학년도 1학기 프론티어장학금 신청 안내", message.body)
        assertEquals("true", message.data["external"])
        assertTrue(kwmediaFirst in http.requested)

        run()
        assertEquals("[미디어] 2027학년도 1학기 프론티어장학금 신청 안내", storedNotice("kwmedia", kwmediaFirst).title)
    }

    @Test
    fun `보관 기간이 지난 글을 하루 한 번 지운다`() {
        val old = Notice("ce", "old", "옛 글", "https://ce.kw.ac.kr/old", LocalDate.of(2025, 1, 1), isPinned = false)
        db.transaction { notices.upsert(it, listOf(old), clock.now.minus(Duration.ofDays(400))) }
        run()
        assertTrue("old" !in stored("ce"))

        db.transaction { notices.upsert(it, listOf(old), clock.now.minus(Duration.ofDays(400))) }
        clock.now = clock.now.plusSeconds(3600)
        run()
        assertTrue("old" in stored("ce"))
    }

    @Test
    fun `일부 게시판이 실패해도 실행이 끝난 시각을 남긴다`() {
        http.routes[config.board("ce").pageUrl(1)] = FetchResult.Failure(500, "HTTP 500")
        val start = clock.now
        clock.tick = Duration.ofSeconds(30)
        run()
        assertTrue(recorder.lastRun!! > start, "${recorder.lastRun} > $start")
        assertEquals(clock.now.minusSeconds(30), recorder.lastRun)
    }
}
