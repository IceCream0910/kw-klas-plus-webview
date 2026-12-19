package run

import alert.KeywordSummary
import board.Board
import board.BoardConfig
import board.Fixtures
import board.Notice
import board.NoticeEvent
import board.NoticeParsers
import board.pageUrl
import db.BoardState
import db.BoardStateRepository
import db.KeywordRepository
import db.NoticeRepository
import db.OutboxRepository
import db.StatsRepository
import db.tempDatabase
import fetch.FetchResult
import fetch.Pacer
import fetch.Sleeper
import keyword.Keywords
import kotlinx.coroutines.runBlocking
import push.PushResult
import time.KST
import java.io.File
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.random.Random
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
    private var jitters = 0
    private var backfillPagesPerRun = 0
    private val keywords = KeywordRepository()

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

    private fun runner() = CollectRunner(
        config = config,
        pages = HttpPageSource(http, Pacer(Random(0), Sleeper {})),
        db = db,
        sender = sender,
        alerter = alerter,
        clock = clock,
        beforeBoards = { jitters++ },
        backfillPagesPerRun = backfillPagesPerRun,
        keywordLimit = 10,
        retention = Duration.ofDays(365),
        dryRun = false,
        recorder = recorder,
        log = { logs += it },
    )

    // 시나리오 테스트는 매번 모든 게시판을 조회한다. 주기 자체는 allDue = false로 따로 확인한다.
    private fun run(allDue: Boolean = true) = runBlocking {
        if (allDue) makeAllDue()
        runner().runOnce()
    }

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

    private fun makeAllDue() = db.transaction { conn -> boards.all(conn).values.forEach { boards.save(conn, it.copy(nextPollAt = null)) } }

    private fun requestedBoards() = config.boards.filter { b -> http.requested.any { it.startsWith(b.url) } }.map { it.boardId }.toSet()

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
        assertEquals("notice-kw-general", message.target)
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
        assertEquals(listOf("notice-ce"), sender.sent.map { it.target })
        assertTrue("3596" !in stored("aicon"))
    }

    @Test
    fun `aicon 페이지의 학과 글이 이번 실행에서 처음 받은 글이면 멈추지 않고 다음 페이지까지 읽는다`() {
        baseline()
        val aicon = config.boards.first { it.boardId == "aicon" }
        val departments = aicon.excludeIdsFrom
        // aicon 1페이지는 고정 글 5건과 일반 글 5건이다. 일반 글을 모두 이번에 처음 올라온 글로 만든다.
        val page1 = listOf("3603", "3599", "3597", "3596", "3594")
        val page2 = listOf("3593", "3592", "3573", "3572", "3571", "3570", "3564", "3556", "3555", "3552")
        val target = page2.first { it in stored("aicon") }
        (departments + "aicon").forEach { forget(it, *page1.toTypedArray()) }
        forget("aicon", target)
        http.requested.clear()

        run()
        assertTrue(page1.any { id -> departments.any { id in stored(it) } }, "1페이지에 이번에 받은 학과 글이 있어야 한다")
        assertTrue(aicon.pageUrl(2) in http.requested)
        assertTrue(target in stored("aicon"))
    }

    @Test
    fun `aicon이 미뤄진 사이 다른 학과 게시판이 먼저 받은 글에서도 멈추지 않고 다음 페이지까지 읽는다`() {
        baseline()
        val aicon = config.boards.first { it.boardId == "aicon" }
        val cs = config.board("cs")
        val departments = aicon.excludeIdsFrom
        val page1 = listOf("3603", "3599", "3597", "3596", "3594")
        val page2 = listOf("3593", "3592", "3573", "3572", "3571", "3570", "3564", "3556", "3555", "3552")
        val target = page2.first { it in stored("aicon") }
        (departments + "aicon").forEach { forget(it, *page1.toTypedArray()) }
        forget("aicon", target)

        // T=60m: cs만 실패해 aicon이 미뤄지고, 다른 학과 게시판은 1페이지 학과 글을 먼저 저장한다.
        http.routes[cs.pageUrl(1)] = FetchResult.Failure(503, "HTTP 503")
        clock.now = clock.now.plusSeconds(60 * 60)
        run(allDue = false)
        assertTrue(page1.any { id -> (departments - "cs").any { id in stored(it) } }, "미뤄진 사이 다른 학과 게시판이 받은 글이 있어야 한다")
        assertTrue(target !in stored("aicon"))

        // T=120m: cs가 회복되어 aicon이 조회된다.
        http.routes[cs.pageUrl(1)] = fixture(cs, "cs/page1.html")
        http.requested.clear()
        clock.now = clock.now.plusSeconds(60 * 60)
        run(allDue = false)
        assertTrue(aicon.pageUrl(2) in http.requested)
        assertTrue(target in stored("aicon"))
    }

    @Test
    fun `aicon 자체 글은 aicon 토픽으로 보낸다`() {
        baseline()
        forget("aicon", "3616")
        run()
        assertEquals("notice-aicon", sender.sent.single().target)
        assertEquals("인공지능융합대학 새 공지", sender.sent.single().title)
    }

    @Test
    fun `학과 게시판 하나가 실패하면 aicon은 조회하지 않고 그 학과 게시판의 다음 조회 시각까지 미룬다`() {
        baseline()
        forget("aicon", "3616")
        http.routes[config.board("cs").pageUrl(1)] = FetchResult.Failure(503, "HTTP 503")
        clock.now = clock.now.plusSeconds(60 * 60)
        run(allDue = false)
        assertTrue(http.requested.none { it.startsWith(config.board("aicon").url) })
        assertEquals(emptyList(), sender.sent)
        assertEquals(1, boardState("cs").consecutiveFailures)
        assertEquals(1, boardState("aicon").consecutiveFailures)
        assertEquals(boardState("cs").nextPollAt, boardState("aicon").nextPollAt)
        assertEquals(1, db.read { stats.snapshot(it) }.boards.getValue("aicon").failures)

        val jittersBefore = jitters
        clock.now = clock.now.plusSeconds(60)
        run(allDue = false)
        assertEquals(jittersBefore, jitters)
    }

    @Test
    fun `학과 게시판 실패로 aicon을 3번 연속 미루면 한 번 경고하고 학과 게시판이 회복되면 함께 조회한다`() {
        baseline()
        forget("aicon", "3616")
        val cs = config.board("cs")
        http.routes[cs.pageUrl(1)] = FetchResult.Failure(503, "HTTP 503")
        clock.now = clock.now.plusSeconds(60 * 60)
        repeat(4) {
            run(allDue = false)
            clock.now = maxOf(clock.now, boardState("aicon").nextPollAt!!)
        }
        assertEquals(4, boardState("aicon").consecutiveFailures)
        assertEquals(1, alerter.warnings.count { "인공지능융합대학" in it && "소프트웨어학부" in it }, "${alerter.warnings}")

        http.routes[cs.pageUrl(1)] = fixture(cs, "cs/page1.html")
        run(allDue = false)
        assertEquals(0, boardState("aicon").consecutiveFailures)
        assertEquals(listOf("notice-aicon"), sender.sent.map { it.target })
    }

    @Test
    fun `야간에 찾은 글도 보류하지 않고 바로 보낸다`() {
        baseline()
        clock.now = kst(2026, 12, 13, 3, 0)
        forget("kw", "53845", "53839")
        run()
        assertEquals(emptyList(), pending())
        assertEquals(listOf("일반 새 공지", "일반 새 공지"), sender.sent.map { it.title })
    }

    @Test
    fun `같은 토픽의 새 글 여러 건도 글마다 알림 하나씩 보낸다`() {
        baseline()
        forget("kw", "53845", "53839", "53841")
        run()
        assertEquals(3, sender.sent.size)
        assertEquals(setOf("53845", "53839"), sender.sent.filter { it.target == "notice-kw-general" }.map { it.data["noticeId"] }.toSet())
        assertEquals("학사 새 공지", sender.sent.single { it.target == "notice-kw-academic" }.title)
        assertEquals(3, db.read { stats.snapshot(it) }.sentNew)
    }

    private fun setStored(boardId: String, id: String, change: (Notice) -> Notice) {
        val stored = storedNotice(boardId, id)
        db.transaction { notices.upsert(it, listOf(change(stored)), clock.now) }
    }

    @Test
    fun `전체 공지의 수정일이 바뀌면 수정 토픽으로 알린다`() {
        baseline()
        setStored("kw", "52442") { it.copy(modifiedAt = LocalDate.of(2026, 12, 1)) }
        logs.clear()
        run()
        val message = sender.sent.single()
        assertEquals("notice-kw-student-updated", message.target)
        assertEquals("학생 공지 수정", message.title)
        assertEquals("updated", message.data["event"])
        assertEquals(LocalDate.of(2026, 12, 7), storedNotice("kw", "52442").modifiedAt)
        assertEquals(1, db.read { stats.snapshot(it) }.sentUpdated)
        assertTrue(logs.any { "수정" in it && "52442" in it }, "$logs")

        run()
        assertEquals(1, sender.sent.size)
    }

    @Test
    fun `DB에 없는 옛 글이 수정되어 목록에 오면 수정 토픽으로 알리고 수정일도 오래된 글은 저장만 한다`() {
        baseline()
        forget("kw", "53681", "52442")
        logs.clear()
        run()
        val message = sender.sent.single()
        assertEquals("notice-kw-general-updated", message.target)
        assertEquals("일반 공지 수정", message.title)
        assertEquals("updated", message.data["event"])
        assertEquals("53681", message.data["noticeId"])
        assertTrue("53681" in stored("kw") && "52442" in stored("kw"))
        assertEquals(1, db.read { stats.snapshot(it) }.sentUpdated)
        assertTrue(logs.any { "작성일 가드" in it && "52442" in it && "수정일 2026-12-07" in it }, "$logs")

        run()
        assertEquals(1, sender.sent.size)
    }

    private fun kwPage(vararg rows: String) = FetchResult.Success(
        "<div class=\"board-list-box\"><ul>" + rows.joinToString("") + "</ul></div>",
    )

    private fun kwRow(id: String, category: String, title: String, posted: String, modified: String) =
        "<li class=\"\"><div class=\"board-text\"><a href=\"/ko/life/notice.jsp?BoardMode=view&DUID=$id\">" +
            "<strong class='category'>[$category]</strong> $title</a>" +
            "<p class=\"info\">작성일 $posted | 수정일 $modified | 담당</p></div></li>"

    @Test
    fun `보관 기간이 지나 지워진 글이 수정되어 다시 나오면 수정 알림이 간다`() {
        baseline()
        val old = Notice(
            "kw",
            "40000",
            "옛 공지",
            "https://www.kw.ac.kr/ko/life/notice.jsp?BoardMode=view&DUID=40000",
            LocalDate.of(2025, 1, 2),
            isPinned = false,
            category = "일반",
            modifiedAt = LocalDate.of(2025, 1, 2),
        )
        db.transaction { notices.upsert(it, listOf(old), clock.now.minus(Duration.ofDays(400))) }
        clock.now = kst(2026, 12, 14, 12, 0)
        run()
        assertTrue("40000" !in stored("kw"))

        http.routes[config.board("kw").pageUrl(1)] = kwPage(
            kwRow("40000", "일반", "옛 공지", "2025-01-02", "2026-12-14"),
            kwRow("53845", "일반", "본 글", "2026-12-11", "2026-12-11"),
        )
        run()
        assertEquals(listOf("notice-kw-general-updated"), sender.sent.map { it.target })
        assertEquals("40000", sender.sent.single().data["noticeId"])
    }

    @Test
    fun `backfill이 증분 수집보다 먼저 읽은 수정된 옛 글은 저장하지 않고 다음 증분 수집에서 알린다`() {
        backfillPagesPerRun = 5
        val kw = config.board("kw")
        val general = kw.categoryByName("일반")!!
        http.routes[kw.pageUrl(1, general)] = kwPage(kwRow("99001", "일반", "고친 옛 공지", "2026-11-01", "2026-12-13"))
        run(allDue = false)
        assertTrue("99001" !in stored("kw"))
        assertEquals(emptyList(), sender.sent)

        http.routes[kw.pageUrl(1)] = kwPage(
            kwRow("99001", "일반", "고친 옛 공지", "2026-11-01", "2026-12-13"),
            kwRow("53845", "일반", "본 글", "2026-12-11", "2026-12-11"),
        )
        clock.now = clock.now.plusSeconds(10 * 60)
        run(allDue = false)
        assertEquals(listOf("notice-kw-general-updated"), sender.sent.map { it.target })
        assertTrue("99001" in stored("kw"))
    }

    private fun storeUnlistedPinned(id: String) {
        val pinned = Notice(
            "kw",
            id,
            "고정이 풀린 공지",
            "https://www.kw.ac.kr/ko/life/notice.jsp?BoardMode=view&DUID=$id",
            LocalDate.of(2026, 9, 1),
            isPinned = true,
            category = "일반",
            modifiedAt = LocalDate.of(2026, 9, 1),
        )
        db.transaction { notices.upsert(it, listOf(pinned), clock.now) }
    }

    @Test
    fun `목록에서 더 고정으로 보이지 않는 글은 고정 표시를 내리고 계속 고정인 글은 그대로 둔다`() {
        baseline()
        assertTrue(storedNotice("kw", "52442").isPinned)
        storeUnlistedPinned("30000")
        run()
        assertEquals(false, storedNotice("kw", "30000").isPinned)
        assertEquals(true, storedNotice("kw", "52442").isPinned)
        assertEquals(emptyList(), sender.sent)
    }

    @Test
    fun `읽은 페이지가 모두 고정 글이면 뒤쪽 페이지에 고정 글이 더 있을 수 있어 고정 표시를 바꾸지 않는다`() {
        baseline()
        val ic = config.board("ic")
        val pinned = storedNotice("ic", db.read { notices.ids(it, setOf("ic")) }.first()).copy(id = "99999", isPinned = true)
        db.transaction { notices.upsert(it, listOf(pinned), clock.now) }
        run()
        assertTrue(http.requested.any { it == ic.pageUrl(2) })
        assertEquals(true, storedNotice("ic", "99999").isPinned)
    }

    private fun typeBRow(id: String, title: String, date: String, pinned: Boolean) =
        "<tr><td class=\"w_cell\">" + (if (pinned) "<img src=\"../img/common/ico_nt.gif\">" else id) + "</td>" +
            "<td class=\"subject\"><a href=\"/department_office/lecture.php?admin_mode=read&no=$id&site_type=4\">$title</a></td>" +
            "<td class=\"w_date\">$date</td><td class=\"w_cell\">10</td></tr>"

    @Test
    fun `고정 글이 3페이지까지 이어져도 3페이지에 일반 글이 있으면 고정 표시를 내린다`() {
        val ic = config.board("ic")
        http.routes[ic.pageUrl(3)] = FetchResult.Success(
            "<table><tbody>" +
                typeBRow("3401", "3페이지 고정 글 1", "2026-03-02", pinned = true) +
                typeBRow("3400", "3페이지 고정 글 2", "2026-03-01", pinned = true) +
                typeBRow("3390", "일반 글 1", "2026-02-20", pinned = false) +
                typeBRow("3389", "일반 글 2", "2026-02-19", pinned = false) +
                typeBRow("3388", "일반 글 3", "2026-02-18", pinned = false) +
                "</tbody></table>",
        )
        baseline()
        val pinnedOnPages = db.read { notices.ids(it, setOf("ic")) }.filter { storedNotice("ic", it).isPinned }.toSet()
        assertTrue(pinnedOnPages.containsAll(setOf("3401", "3400", "3446")), "$pinnedOnPages")
        val unlisted = storedNotice("ic", "3401").copy(id = "99999")
        db.transaction { notices.upsert(it, listOf(unlisted), clock.now) }

        run()
        assertTrue(http.requested.any { it == ic.pageUrl(3) })
        assertEquals(false, storedNotice("ic", "99999").isPinned)
        assertTrue(pinnedOnPages.all { storedNotice("ic", it).isPinned })
        assertEquals(false, storedNotice("ic", "3390").isPinned)
        assertEquals(emptyList(), sender.sent)
    }

    @Test
    fun `조회에 실패하거나 파싱 결과가 0건이면 고정 표시를 바꾸지 않는다`() {
        baseline()
        storeUnlistedPinned("30000")
        val kw = config.board("kw")
        http.routes[kw.pageUrl(1)] = FetchResult.Failure(503, "HTTP 503")
        run()
        assertEquals(true, storedNotice("kw", "30000").isPinned)

        http.routes[kw.pageUrl(1)] = FetchResult.Success("<html><body>점검 중</body></html>")
        run()
        assertEquals(true, storedNotice("kw", "30000").isPinned)
    }

    @Test
    fun `학과 게시판은 제목이 바뀌어도 DB만 갱신하고 알리지 않는다`() {
        baseline()
        setStored("ce", "3596") { it.copy(title = "옛 제목") }
        run()
        assertEquals(emptyList(), sender.sent)
        assertTrue(storedNotice("ce", "3596").title != "옛 제목")
    }

    @Test
    fun `일시적 오류는 대기열에 남겨 다음 실행에서 다시 보내고 다른 토픽은 그대로 보낸다`() {
        baseline()
        forget("kw", "53845")
        forget("aicon", "3616")
        sender.resultFor = { if (it.target == "notice-aicon") PushResult.Transient("UNAVAILABLE") else PushResult.Sent }
        run()
        assertEquals(listOf("notice-kw-general"), sender.sent.map { it.target })
        val left = pending().single()
        assertEquals("3616", left.noticeId)
        assertEquals(1, left.attempts)
        assertTrue(alerter.warnings.any { "UNAVAILABLE" in it })

        sender.resultFor = { PushResult.Sent }
        run()
        assertEquals(listOf("notice-kw-general", "notice-aicon"), sender.sent.map { it.target })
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
    fun `게시판마다 주기에 맞춰 조회한다`() {
        val start = clock.now
        baseline()
        assertEquals(start.plusSeconds(10 * 60), boardState("kw").nextPollAt)
        assertEquals(start.plusSeconds(60 * 60), boardState("ce").nextPollAt)

        clock.now = start.plusSeconds(5 * 60)
        run(allDue = false)
        assertEquals(emptySet(), requestedBoards())

        clock.now = start.plusSeconds(10 * 60)
        run(allDue = false)
        assertEquals(setOf("kw"), requestedBoards())
        assertEquals(clock.now.plusSeconds(10 * 60), boardState("kw").nextPollAt)

        http.requested.clear()
        clock.now = start.plusSeconds(60 * 60)
        run(allDue = false)
        assertEquals(config.boards.map { it.boardId }.toSet(), requestedBoards())
    }

    @Test
    fun `시각이 된 게시판이 없으면 학교 사이트를 부르지 않고 실행 시각만 남긴다`() {
        baseline()
        jitters = 0
        clock.now = clock.now.plusSeconds(60)
        run(allDue = false)
        assertEquals(emptyList(), http.requested)
        assertEquals(0, jitters)
        assertEquals(clock.now, recorder.lastRun)

        clock.now = clock.now.plusSeconds(10 * 60)
        run(allDue = false)
        assertEquals(1, jitters)
    }

    @Test
    fun `시각이 된 게시판이 없어도 대기열에 남은 알림은 다시 보낸다`() {
        baseline()
        forget("kw", "53845")
        sender.resultFor = { PushResult.Transient("UNAVAILABLE") }
        run()
        assertEquals(1, pending().size)

        sender.resultFor = { PushResult.Sent }
        http.requested.clear()
        jitters = 0
        clock.now = clock.now.plusSeconds(60)
        run(allDue = false)
        assertEquals(listOf("notice-kw-general"), sender.sent.map { it.target })
        assertEquals(emptyList(), pending())
        assertEquals(emptyList(), http.requested)
        assertEquals(0, jitters)
    }

    @Test
    fun `시각이 된 게시판이 없어도 날이 바뀌면 보관 정리를 하고 오전 9시 이후면 하루 요약을 보낸다`() {
        val old = Notice("ce", "old", "옛 글", "https://ce.kw.ac.kr/old", LocalDate.of(2025, 1, 1), isPinned = false)
        clock.now = kst(2026, 12, 13, 23, 58)
        run()
        db.transaction { notices.upsert(it, listOf(old), clock.now.minus(Duration.ofDays(400))) }

        http.requested.clear()
        clock.now = kst(2026, 12, 14, 0, 1)
        run(allDue = false)
        assertEquals(emptyList(), http.requested)
        assertTrue("old" !in stored("ce"))

        clock.now = kst(2026, 12, 14, 8, 58)
        run()
        alerter.summaries.clear()
        http.requested.clear()
        clock.now = kst(2026, 12, 14, 9, 1)
        run(allDue = false)
        assertEquals(emptyList(), http.requested)
        assertEquals(1, alerter.summaries.size)
    }

    @Test
    fun `일시적 발송 실패가 이어져도 경고는 대기열 항목마다 처음 한 번만 보낸다`() {
        baseline()
        forget("kw", "53845")
        sender.resultFor = { PushResult.Transient("UNAVAILABLE") }
        run()
        repeat(3) {
            clock.now = clock.now.plusSeconds(60)
            run(allDue = false)
        }
        assertEquals(4, pending().single().attempts)
        assertEquals(1, alerter.warnings.count { "발송 실패" in it })
    }

    @Test
    fun `기준선 뒤 backfill로 깊은 페이지를 실행마다 나눠 읽고 옛 글만 알림 없이 저장한다`() {
        backfillPagesPerRun = 5
        val kw = config.board("kw")
        val ce = config.board("ce")
        val academic = kw.categoryByName("학사")!!
        http.routes.remove(kw.pageUrl(2))
        http.routes.remove(ce.pageUrl(2))
        http.routes[kw.pageUrl(1, academic)] = fixture(kw, "kw/page2.html")
        http.routes[ce.pageUrl(4)] = fixture(ce, "ce/page2.html")
        val backfillUrls = config.boards.flatMap { b -> collect.Backfill.steps(b).map { b.pageUrl(it.page, it.category) } }.toSet()

        repeat(30) {
            http.requested.clear()
            run(allDue = false)
            assertTrue(http.requested.count { it in backfillUrls } <= 5, "${http.requested}")
            clock.now = clock.now.plusSeconds(60)
        }

        assertTrue(config.boards.all { boardState(it.boardId).backfillCursor == collect.Backfill.DONE })
        val guardFrom = LocalDate.of(2026, 12, 10)
        listOf(kw to "kw/page2.html", ce to "ce/page2.html").forEach { (board, path) ->
            val firstPage = NoticeParsers.create(board).parse(Fixtures.read("${board.boardId}/page1.html", board.charset)).map {
                it.id
            }.toSet()
            val listed = NoticeParsers.create(board).parse(Fixtures.read(path, board.charset)).filter { it.id !in firstPage }
            val (recent, old) = listed.partition { !it.postedAt.isBefore(guardFrom) }
            assertTrue(old.isNotEmpty())
            assertTrue(old.all { it.id in stored(board.boardId) }, board.boardId)
            assertTrue(recent.none { it.id in stored(board.boardId) }, board.boardId)
        }
        assertEquals(emptyList(), sender.sent)
        assertEquals(emptyList(), pending())
    }

    @Test
    fun `파싱 중 예외가 나면 그 게시판만 실패로 기록하고 나머지 게시판 조회와 발송을 이어 간다`() {
        baseline()
        forget("aicon", "3616")
        val kw = config.board("kw")
        http.routes[kw.pageUrl(1)] = FetchResult.Success(
            """
            <div class="board-list-box"><ul>
              <li class=""><div class="board-text">
                <a href="/ko/life/notice.jsp?BoardMode=view&DUID=99999"><strong class='category'>[일반]</strong> 날짜가 깨진 글</a>
                <p class="info">작성일 2026-13-45 | 수정일 2026-13-45 | 담당</p></div></li>
            </ul></div>
            """.trimIndent(),
        )
        run()
        assertEquals(1, boardState("kw").consecutiveFailures)
        assertEquals(clock.now.plusSeconds(10 * 60), boardState("kw").nextPollAt)
        assertTrue(alerter.warnings.any { "전체 공지" in it && "파싱" in it }, "${alerter.warnings}")
        assertEquals(listOf("notice-aicon"), sender.sent.map { it.target })
        assertEquals(clock.now, recorder.lastRun)

        http.requested.clear()
        clock.now = clock.now.plusSeconds(60)
        run(allDue = false)
        assertTrue("kw" !in requestedBoards())
    }

    @Test
    fun `backfill 중 파싱 예외가 나면 그 게시판만 실패로 기록하고 backfill을 미룬다`() {
        backfillPagesPerRun = 5
        val ce = config.board("ce")
        http.routes[ce.pageUrl(4)] = FetchResult.Success(
            """<table><tbody><tr><td class="w_cell">1</td><td><a href="?admin_mode=read&no=1">글</a></td>""" +
                """<td class="w_date">2026.12.01</td><td class="w_cell">3</td></tr></tbody></table>""",
        )
        repeat(20) {
            run(allDue = false)
            clock.now = clock.now.plusSeconds(60)
        }
        assertEquals(1, boardState("ce").consecutiveFailures)
        assertEquals(1, http.requested.count { it == ce.pageUrl(4) })
        assertTrue(alerter.warnings.any { "컴퓨터정보공학부" in it && "파싱" in it }, "${alerter.warnings}")
        assertTrue(boardState("ce").backfillCursor != collect.Backfill.DONE)
    }

    @Test
    fun `backfill 중 조회에 실패하면 그 게시판 backoff가 끝날 때까지 backfill도 미룬다`() {
        backfillPagesPerRun = 5
        val ce = config.board("ce")
        http.routes[ce.pageUrl(4)] = FetchResult.Failure(503, "HTTP 503")
        repeat(20) {
            run(allDue = false)
            clock.now = clock.now.plusSeconds(60)
        }
        assertEquals(1, boardState("ce").consecutiveFailures)
        assertEquals(1, http.requested.count { it == ce.pageUrl(4) })
        assertTrue(boardState("ce").backfillCursor != collect.Backfill.DONE)
    }

    @Test
    fun `연속으로 실패한 게시판은 그 게시판 주기를 기준으로 간격을 늘리고 성공하면 되돌린다`() {
        baseline()
        val ce = config.board("ce")
        http.routes[ce.pageUrl(1)] = FetchResult.Failure(null, "timeout")
        val first = clock.now.plusSeconds(60 * 60)
        clock.now = first
        run(allDue = false)
        assertEquals(1, boardState("ce").consecutiveFailures)
        assertEquals(first.plusSeconds(60 * 60), boardState("ce").nextPollAt)

        clock.now = first.plusSeconds(60 * 60)
        run(allDue = false)
        assertEquals(2, boardState("ce").consecutiveFailures)
        val retry = assertNotNull(boardState("ce").nextPollAt)
        assertEquals(clock.now.plusSeconds(2 * 60 * 60), retry)

        http.requested.clear()
        clock.now = clock.now.plusSeconds(60 * 60)
        run(allDue = false)
        assertTrue("ce" !in requestedBoards())

        http.routes[ce.pageUrl(1)] = fixture(ce, "ce/page1.html")
        clock.now = retry
        run(allDue = false)
        assertEquals(0, boardState("ce").consecutiveFailures)
        assertEquals(clock.now.plusSeconds(60 * 60), boardState("ce").nextPollAt)
        assertEquals(clock.now, boardState("ce").lastSuccessAt)
    }

    @Test
    fun `HTTP 4xx·5xx는 첫 실패에, 그 밖의 실패는 3번 연속일 때 경고한다`() {
        baseline()
        http.routes[config.board("ce").pageUrl(1)] = FetchResult.Failure(403, "HTTP 403")
        http.routes[config.board("cs").pageUrl(1)] = FetchResult.Failure(null, "timeout")
        repeat(3) { i ->
            makeAllDue()
            run()
            val ce = alerter.warnings.count { it.startsWith("컴퓨터정보공학부(ce)") }
            val cs = alerter.warnings.count { it.startsWith("소프트웨어학부(cs)") }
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
        assertEquals(config.boards.map { it.boardId }, summary.backfillRemaining)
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
    fun `미디어커뮤니케이션학부는 처음 본 lastmod를 작성일로 유지하고 바뀐 lastmod는 수정일로 저장한다`() {
        clock.now = kst(2026, 12, 3, 12, 0)
        baseline()
        forget("kwmedia", kwmediaFirst)
        run()
        assertEquals(LocalDate.of(2026, 12, 2), storedNotice("kwmedia", kwmediaFirst).postedAt)
        assertEquals(LocalDate.of(2026, 12, 2), storedNotice("kwmedia", kwmediaFirst).modifiedAt)

        setStored("kwmedia", kwmediaFirst) { it.copy(postedAt = LocalDate.of(2026, 11, 25), modifiedAt = LocalDate.of(2026, 11, 25)) }
        run()
        val stored = storedNotice("kwmedia", kwmediaFirst)
        assertEquals(LocalDate.of(2026, 11, 25), stored.postedAt)
        assertEquals(LocalDate.of(2026, 12, 2), stored.modifiedAt)
        assertEquals("[미디어] 2027학년도 1학기 프론티어장학금 신청 안내", stored.title)
        assertEquals(1, sender.sent.size)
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

    private fun register(vararg words: String, at: Instant = clock.now) =
        db.transaction { conn -> words.forEach { keywords.register(conn, it, at, limit = 10) } }

    @Test
    fun `키워드가 제목에 있는 새 글은 게시판 토픽과 키워드 토픽을 OR 조건 하나로 보낸다`() {
        baseline()
        register("글로벌사회봉사", "장학생", "수강신청")
        forget("kw", "53845")
        forget("ce", "3596")
        run()
        val q = Keywords.topic("글로벌사회봉사", "kw")
        assertEquals(listOf("'notice-kw-general' in topics || '$q' in topics"), sender.sent.map { it.target })
        assertEquals("일반 새 공지", sender.sent.single().title)
        assertEquals(emptyList(), pending())
        val snapshot = db.read { stats.snapshot(it) }
        assertEquals(1, snapshot.sentNew)
        assertEquals(1, snapshot.sentKeyword)
    }

    private val fiveKeywords = arrayOf("글로벌사회봉사", "2027학년도", "1학기", "교과목", "사전모집")

    @Test
    fun `토픽이 다섯 개를 넘으면 다섯 개씩 나눠 보낸다`() {
        baseline()
        register(*fiveKeywords)
        forget("kw", "53845")
        run()
        val topics = listOf("1학기", "2027학년도", "교과목", "글로벌사회봉사").map { Keywords.topic(it, "kw") }
        assertEquals(
            listOf(listOf("notice-kw-general") + topics, listOf(Keywords.topic("사전모집", "kw"))),
            sender.sent.map { it.topics },
        )
        assertEquals(1, sender.sent.map { it.collapseKey }.distinct().size)
        assertEquals(5, db.read { stats.snapshot(it) }.sentKeyword)
    }

    @Test
    fun `나눠 보낸 묶음 중 실패한 묶음만 다음 실행에서 다시 보낸다`() {
        baseline()
        register(*fiveKeywords)
        forget("kw", "53845")
        val last = Keywords.topic("사전모집", "kw")
        sender.resultFor = { if (last in it.topics) PushResult.Transient("UNAVAILABLE") else PushResult.Sent }
        run()
        assertEquals(1, sender.sent.size)
        assertEquals(listOf("사전모집"), pending().map { it.keyword })

        sender.sent.clear()
        sender.resultFor = { PushResult.Sent }
        clock.now = clock.now.plusSeconds(60)
        run()
        assertEquals(listOf(listOf(last)), sender.sent.map { it.topics })
        assertEquals(emptyList(), pending())
    }

    @Test
    fun `기준선과 수정 글은 키워드로 보내지 않는다`() {
        register("글로벌사회봉사", "폭력예방교육")
        run()
        assertEquals(emptyList(), sender.sent)

        setStored("kw", "52442") { it.copy(modifiedAt = LocalDate.of(2026, 12, 1)) }
        run()
        assertEquals(listOf("notice-kw-student-updated"), sender.sent.map { it.target })
    }

    @Test
    fun `365일 동안 다시 등록되지 않은 키워드를 하루 한 번 지운다`() {
        register("수강신청", at = clock.now.minus(Duration.ofDays(366)))
        register("장학", at = clock.now.minus(Duration.ofDays(30)))
        run()
        assertEquals(listOf("장학"), db.read { keywords.all(it) })
    }

    @Test
    fun `하루 요약에 등록 키워드 수와 상한을 담는다`() {
        register("수강신청", "장학")
        clock.now = kst(2026, 12, 13, 9, 5)
        run()
        assertEquals(KeywordSummary(registered = 2, limit = 10), alerter.summaries.single().keywords)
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
