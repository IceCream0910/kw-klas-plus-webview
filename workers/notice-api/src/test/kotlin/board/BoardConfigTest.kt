package board

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes

class BoardConfigTest {
    private val config = BoardConfig.load(File("config/boards.json").readText())

    @Test
    fun `config의 boards_json은 전체 공지와 게시판 27곳을 담는다`() {
        assertEquals(28, config.boards.size)
        assertEquals(1, config.boards.count { it.kind == BoardKind.MAIN })
        assertEquals(setOf("aicon", "ei", "chss"), config.boards.filter { it.kind == BoardKind.COLLEGE }.map { it.boardId }.toSet())
        assertEquals(listOf("ce", "cs", "ic", "cni"), config.board("aicon").excludeIdsFrom)
        assertEquals("ei", config.board("ee").college)
        assertEquals("aicon", config.board("cni").college)
        assertEquals("x-windows-949", config.board("english").charset)
    }

    @Test
    fun `국내 VPS에서 조회할 수 있는 스포츠융합과학과를 포함한다`() {
        val sports = config.board("sports")
        assertEquals("https://sports.kw.ac.kr/community/notice.php", sports.url)
        assertEquals("notice-sports", sports.topic)
        assertEquals(BoardType.TYPE_B, sports.type)
        assertEquals(null, sports.siteType)
        assertEquals(null, sports.college)
    }

    @Test
    fun `앱이 처음 구독할 카테고리는 학사다`() {
        assertEquals(listOf("academic"), config.board("kw").categories.filter { it.defaultSubscribed }.map { it.key })
    }

    @Test
    fun `학과 게시판은 그 게시판을 쓰는 학과 이름을 갖는다`() {
        assertEquals(listOf("컴퓨터정보공학부"), config.board("ce").departmentNames)
        assertEquals(listOf("경영학부", "국제통상학부"), config.board("biz").departmentNames)
        assertEquals(listOf("금융부동산법무학과", "게임콘텐츠학과", "스마트전기전자학과", "스포츠상담재활학과"), config.board("kwlife").departmentNames)
        assertEquals(emptyList<String>(), config.board("kw").departmentNames)
        assertEquals(emptyList<String>(), config.board("aicon").departmentNames)
    }

    @Test
    fun `게시판이 없는 학과는 대신 구독할 단과대 게시판을 갖는다`() {
        val colleges = config.departmentsWithoutBoard.associate { it.name to it.college }
        assertEquals(9, colleges.size)
        assertEquals("chss", colleges["동북아문화산업학부"])
        assertEquals("aicon", colleges["지능형로봇학과"])
        assertNull(colleges["수학과"])
    }

    @Test
    fun `KLAS 개설 학과 목록의 모든 학과를 게시판이나 게시판 없는 학과로 찾는다`() {
        val known = config.boards.flatMap { it.departmentNames } + config.departmentsWithoutBoard.map { it.name }
        val klas = Json.decodeFromString<List<KlasDepartment>>(File("src/test/resources/fixtures/klas/departments-2026-2.json").readText())
        assertEquals(emptyList<String>(), klas.map { it.department }.filter { it !in known })
    }

    @Serializable
    private data class KlasDepartment(val college: String, val department: String)

    @Test
    fun `학과 이름은 한 곳에만 둔다`() {
        val error = assertFailsWith<IllegalArgumentException> {
            BoardConfig.load(json(department("ce", departments = listOf("컴퓨터정보공학부")), department("cs", departments = listOf("컴퓨터정보공학부"))))
        }
        assertTrue("학과 중복: 컴퓨터정보공학부" in error.message!!, error.message)
        val unboarded = assertFailsWith<IllegalArgumentException> {
            BoardConfig.load(json(department("ce")) { """[{"name": "ce", "college": null}]""" })
        }
        assertTrue("학과 중복: ce" in unboarded.message!!, unboarded.message)
    }

    @Test
    fun `학과 이름은 학과 게시판에만 두고 게시판 없는 학과는 있는 단과대를 가리켜야 한다`() {
        val college = """
            {"boardId": "aicon", "name": "인공지능융합대학", "kind": "college", "type": "type-b",
             "url": "https://aicon.kw.ac.kr/administration/notice.php", "topic": "notice-aicon", "siteType": "",
             "departments": ["인공지능융합대학"]}
        """
        val error = assertFailsWith<IllegalArgumentException> {
            BoardConfig.load(
                json(college, department("ce")) {
                    """[{"name": "수학과", "college": "ce"}, {"name": "환경공학과", "college": "nope"}, {"name": " ", "college": null}]"""
                },
            )
        }
        assertTrue("aicon: 학과 이름은 학과 게시판에만 둡니다" in error.message!!, error.message)
        assertTrue("수학과: college ce는 단과대 게시판이 아닙니다" in error.message!!, error.message)
        assertTrue("환경공학과: college nope이 없습니다" in error.message!!, error.message)
        assertTrue("학과 이름이 비어 있습니다" in error.message!!, error.message)
    }

    @Test
    fun `전체 공지 카테고리 11개를 토픽과 연결한다`() {
        val kw = config.board("kw")
        assertEquals(11, kw.categories.size)
        assertEquals("notice-kw-academic", kw.categoryByName("학사")?.topic)
        assertEquals(4, kw.categoryByName("등록/장학")?.srCategoryId)
        assertNull(kw.categoryByName("신설"))
    }

    @Test
    fun `fixture에 나온 전체 공지 카테고리는 모두 매핑에 있다`() {
        val kw = config.board("kw")
        val parser = NoticeParsers.create(kw)
        listOf("kw/page1.html", "kw/page2.html").flatMap { parser.parse(Fixtures.read(it)) }.forEach {
            assertTrue(kw.categoryByName(it.category!!) != null, "매핑에 없는 카테고리: ${it.category}")
        }
    }

    @Test
    fun `설정의 주소, site_type, 문자셋으로 모든 게시판 fixture를 읽는다`() {
        config.boards.forEach { board ->
            val path = when (board.type) {
                BoardType.WIX_RSS -> "${board.boardId}/blog-feed.xml"
                BoardType.WIX_SITEMAP -> "${board.boardId}/notices-sitemap.xml"
                else -> "${board.boardId}/page1.html"
            }
            val notices = NoticeParsers.create(board).parse(Fixtures.read(path, board.charset))
            assertTrue(notices.isNotEmpty(), board.boardId)
            notices.forEach {
                assertEquals(board.boardId, it.boardId)
                assertTrue(it.url.startsWith("https://"), it.url)
                assertTrue('�' !in it.title, "${board.boardId}: ${it.title}")
            }
        }
    }

    @Test
    fun `boardId가 겹치면 거부한다`() {
        val error = assertFailsWith<IllegalArgumentException> {
            BoardConfig.load(json(department("ce"), department("ce")))
        }
        assertTrue("boardId 중복: ce" in error.message!!, error.message)
    }

    @Test
    fun `토픽은 notice-boardId 형식이어야 한다`() {
        val error = assertFailsWith<IllegalArgumentException> {
            BoardConfig.load(json(department("ce", topic = "ce-notice")))
        }
        assertTrue("ce: 토픽은 notice-ce" in error.message!!, error.message)
    }

    @Test
    fun `전체 공지 카테고리 토픽은 notice-kw-key 형식이어야 한다`() {
        val main = """
            {"boardId": "kw", "name": "전체 공지", "kind": "main", "type": "kw-main", "url": "https://www.kw.ac.kr/ko/life/notice.jsp",
             "categories": [{"name": "학사", "srCategoryId": 1, "key": "academic", "topic": "notice-academic"}]}
        """
        val error = assertFailsWith<IllegalArgumentException> { BoardConfig.load(json(main)) }
        assertTrue("kw: 학사 카테고리 토픽은 notice-kw-academic" in error.message!!, error.message)
    }

    @Test
    fun `college는 있는 단과대 게시판을 가리켜야 한다`() {
        val error = assertFailsWith<IllegalArgumentException> {
            BoardConfig.load(json(department("ce", college = "aicon"), department("cs", college = "ce")))
        }
        assertTrue("ce: college aicon이 없습니다" in error.message!!, error.message)
        assertTrue("cs: college ce는 단과대 게시판이 아닙니다" in error.message!!, error.message)
    }

    @Test
    fun `excludeIdsFrom은 같은 CMS의 학과 게시판을 가리켜야 한다`() {
        val college = """
            {"boardId": "aicon", "name": "인공지능융합대학", "kind": "college", "type": "type-b",
             "url": "https://aicon.kw.ac.kr/administration/notice.php", "topic": "notice-aicon", "siteType": "",
             "excludeIdsFrom": ["ce", "law", "nope"]}
        """
        val law = """
            {"boardId": "law", "name": "법학부", "kind": "department", "type": "type-a",
             "url": "https://law.kw.ac.kr/bulletin/notice.php", "topic": "notice-law"}
        """
        val error = assertFailsWith<IllegalArgumentException> {
            BoardConfig.load(json(college, department("ce"), law))
        }
        assertTrue("aicon: excludeIdsFrom nope이 없습니다" in error.message!!, error.message)
        assertTrue("aicon: excludeIdsFrom law는 같은 유형(type-b)의 학과 게시판이 아닙니다" in error.message!!, error.message)
    }

    @Test
    fun `조회 주기는 전체 공지 10분, 학과와 단과대 60분이다`() {
        assertEquals(10.minutes, config.board("kw").pollInterval)
        assertTrue(config.boards.filter { it.kind != BoardKind.MAIN }.all { it.pollInterval == 60.minutes })
    }

    @Test
    fun `게시판 설정으로 조회 주기를 바꿀 수 있고 5분보다 짧거나 형식이 틀리면 거부한다`() {
        assertEquals(30.minutes, BoardConfig.load(json(department("ce", interval = "30m"))).board("ce").pollInterval)
        listOf("4m", "자주").forEach { interval ->
            val error = assertFailsWith<IllegalArgumentException> { BoardConfig.load(json(department("ce", interval = interval))) }
            assertTrue("ce: 조회 주기" in error.message!!, error.message)
        }
    }

    @Test
    fun `excludeIdsFrom으로 묶인 게시판은 조회 주기가 같아야 한다`() {
        val college = """
            {"boardId": "aicon", "name": "인공지능융합대학", "kind": "college", "type": "type-b",
             "url": "https://aicon.kw.ac.kr/administration/notice.php", "topic": "notice-aicon", "siteType": "",
             "excludeIdsFrom": ["ce"]}
        """
        val error = assertFailsWith<IllegalArgumentException> { BoardConfig.load(json(college, department("ce", interval = "30m"))) }
        assertTrue("aicon: excludeIdsFrom ce와 조회 주기가 다릅니다" in error.message!!, error.message)
    }

    private fun department(
        boardId: String,
        topic: String = "notice-$boardId",
        college: String? = null,
        interval: String? = null,
        departments: List<String>? = null,
    ) = """
        {"boardId": "$boardId", "name": "$boardId", "kind": "department", "type": "type-b",
         "url": "https://$boardId.kw.ac.kr/department_office/lecture.php", "topic": "$topic", "siteType": "1"
         ${college?.let { """, "college": "$it"""" } ?: ""}
         ${interval?.let { """, "pollInterval": "$it"""" } ?: ""}
         ${departments?.let { list -> """, "departments": [${list.joinToString(",") { "\"$it\"" }}]""" } ?: ""}}
    """

    private fun json(vararg boards: String, departmentsWithoutBoard: () -> String = { "[]" }) =
        """{"boards": [${boards.joinToString(",")}], "departmentsWithoutBoard": ${departmentsWithoutBoard()}}"""
}
