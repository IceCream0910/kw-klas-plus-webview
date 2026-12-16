package board.parser

import board.BoardKind
import board.BoardType
import board.Fixtures
import board.Notice
import board.testBoard
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TypeBParserTest {
    private fun parse(boardId: String, url: String, page: Int, siteType: String?, kind: BoardKind = BoardKind.DEPARTMENT) =
        TypeBParser(testBoard(boardId, BoardType.TYPE_B, url, kind = kind, siteType = siteType))
            .parse(Fixtures.read("$boardId/page$page.html"))

    private val ce = "https://ce.kw.ac.kr/department_office/lecture.php"
    private val aicon = "https://aicon.kw.ac.kr/administration/notice.php"

    @Test
    fun `ico_nt 이미지로 고정 공지를 구분하고 상세 주소에 site_type을 붙인다`() {
        val notices = parse("ce", ce, 1, siteType = "2")
        assertEquals(10, notices.size)
        assertEquals(9, notices.count { it.isPinned })
        assertEquals(
            Notice(
                boardId = "ce",
                id = "3329",
                title = "★[공지] 컴퓨터정보공학부는 ‘타학과 전공인정 지정과목’ 신규 안내",
                url = "$ce?admin_mode=read&no=3329&site_type=2",
                postedAt = LocalDate.of(2026, 8, 13),
                isPinned = true,
                views = 696,
            ),
            notices.first(),
        )
    }

    @Test
    fun `2페이지에는 고정 공지가 반복되지 않는다`() {
        val notices = parse("ce", ce, 2, siteType = "2")
        assertEquals(10, notices.size)
        assertTrue(notices.none { it.isPinned })
        assertEquals("3571", notices.first().id)
    }

    @Test
    fun `aicon은 학과명 접두어를 빼고 학과 게시판과 같은 no를 쓴다`() {
        val notices = parse("aicon", aicon, 1, siteType = "", kind = BoardKind.COLLEGE)
        val fromIc = notices.single { it.id == "3603" }
        assertEquals("[쎄트렉아이] 2026년 12월 신입 채용, SI Future-Ship 모집 (12/7~12/20)", fromIc.title)
        assertEquals("$aicon?admin_mode=read&no=3603", fromIc.url)

        val ceNotice = parse("ce", ce, 1, siteType = "2").single { it.id == "3596" }
        assertEquals(ceNotice.title, notices.single { it.id == "3596" }.title)
    }

    @Test
    fun `B' 게시판은 span notice로 고정 공지를 구분하고 site_type이 없다`() {
        val url = "https://sports.kw.ac.kr/community/notice.php"
        val notices = parse("sports", url, 1, siteType = null)
        assertEquals(10, notices.size)
        assertEquals(5, notices.count { it.isPinned })
        val first = notices.first()
        assertEquals("68", first.id)
        assertEquals("2026학년도 2학기 성적우수 및 프론티어장학금 신청 안내", first.title)
        assertEquals("$url?admin_mode=read&no=68", first.url)
        assertEquals(LocalDate.of(2026, 5, 27), first.postedAt)
        assertEquals(655, first.views)
    }

    @Test
    fun `B' 게시판은 clip 아이콘으로 첨부를 표시한다`() {
        val notices = parse("sports", "https://sports.kw.ac.kr/community/notice.php", 1, siteType = null)
        assertEquals(true, notices.single { it.id == "68" }.hasAttachment)
        assertEquals(false, notices.single { it.id == "67" }.hasAttachment)
    }

    @Test
    fun `화학공학과는 고정 공지 없이 읽는다`() {
        val notices = parse("chemng", "https://chemng.kw.ac.kr/community/notice.php", 1, siteType = null)
        assertEquals(10, notices.size)
        assertTrue(notices.none { it.isPinned })
        assertEquals("79", notices.first().id)
        assertEquals(LocalDate.of(2026, 11, 17), notices.first().postedAt)
    }

    @Test
    fun `모든 B 유형 게시판의 1페이지와 남겨 둔 2페이지를 읽는다`() {
        val boards = listOf(
            Triple("cni", "https://cni.kw.ac.kr/department_office/lecture.php", "7"),
            Triple("ce", ce, "2"),
            Triple("cs", "https://cs.kw.ac.kr/department_office/lecture.php", "3"),
            Triple("ic", "https://ic.kw.ac.kr/department_office/lecture.php", "4"),
            Triple("aicon", aicon, ""),
            Triple("chemng", "https://chemng.kw.ac.kr/community/notice.php", null),
            Triple("sports", "https://sports.kw.ac.kr/community/notice.php", null),
        )
        boards.forEach { (boardId, url, siteType) ->
            val pages = if (boardId in setOf("chemng", "sports")) listOf(1) else listOf(1, 2)
            pages.forEach { page ->
                val notices = parse(boardId, url, page, siteType)
                assertTrue(notices.size >= 9, "$boardId $page: ${notices.size}")
                notices.forEach {
                    assertTrue(it.title.isNotBlank() && "학부</span>" !in it.title, "$boardId: ${it.title}")
                    assertTrue(it.views != null && it.author == null && it.modifiedAt == null, "$boardId ${it.id}")
                    assertEquals(if (boardId == "sports") it.hasAttachment != null else it.hasAttachment == null, true, "$boardId ${it.id}")
                }
            }
        }
    }
}
