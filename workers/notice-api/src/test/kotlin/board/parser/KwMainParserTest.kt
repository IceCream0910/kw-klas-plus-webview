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

class KwMainParserTest {
    private val parser = KwMainParser(
        testBoard("kw", BoardType.KW_MAIN, "https://www.kw.ac.kr/ko/life/notice.jsp", kind = BoardKind.MAIN),
    )
    private val page1 = parser.parse(Fixtures.read("kw/page1.html"))
    private val page2 = parser.parse(Fixtures.read("kw/page2.html"))

    @Test
    fun `1페이지는 고정 공지 46건과 일반 글 10건이다`() {
        assertEquals(56, page1.size)
        assertEquals(46, page1.count { it.isPinned })
        assertEquals(56, page1.map { it.id }.toSet().size)
    }

    @Test
    fun `고정 공지의 ID, 제목, 상세 주소, 작성일, 카테고리를 읽는다`() {
        assertEquals(
            Notice(
                boardId = "kw",
                id = "53844",
                title = "2027학년도 1학기 학부 외국인 신·편입생 2차 모집 필기고사 안내",
                url = "https://www.kw.ac.kr/ko/life/notice.jsp?BoardMode=view&DUID=53844",
                postedAt = LocalDate.of(2026, 12, 11),
                isPinned = true,
                category = "국제학생",
                author = "글로벌전략팀",
                modifiedAt = LocalDate.of(2026, 12, 11),
                hasAttachment = true,
                views = 279,
            ),
            page1.first(),
        )
    }

    @Test
    fun `일반 글은 고정 표시가 없다`() {
        val notice = page1.single { it.id == "53845" }
        assertEquals(false, notice.isPinned)
        assertEquals("일반", notice.category)
        assertEquals("2027학년도 1학기 '글로벌 사회봉사' 교과목 참여 학생 사전 모집", notice.title)
    }

    @Test
    fun `목록은 수정일 순이고 작성일과 수정일을 따로 읽는다`() {
        val notice = page1.single { it.id == "52442" }
        assertEquals(LocalDate.of(2026, 5, 4), notice.postedAt)
        assertEquals(LocalDate.of(2026, 12, 7), notice.modifiedAt)
        assertEquals("학생상담센터", notice.author)
        assertEquals(11876, notice.views)
    }

    @Test
    fun `첨부 아이콘이 없으면 첨부 없음이다`() {
        assertEquals(false, page1.single { it.id == "53841" }.hasAttachment)
        assertEquals(31, page1.count { it.hasAttachment == true })
    }

    @Test
    fun `제목에서 카테고리와 신규게시글, Attachment 표시를 뺀다`() {
        (page1 + page2).forEach {
            assertTrue(!it.title.startsWith("[${it.category}]"), it.title)
            assertTrue("신규게시글" !in it.title && "Attachment" !in it.title, it.title)
        }
    }

    @Test
    fun `2페이지부터는 고정 공지가 다시 나오지 않는다`() {
        assertEquals(10, page2.size)
        assertTrue(page2.none { it.isPinned })
        assertEquals("53806", page2.first().id)
        assertEquals("외부", page2.first().category)
    }

    @Test
    fun `매핑에 없는 카테고리도 이름 그대로 읽는다`() {
        val html = """
            <div class="board-list-box"><ul>
              <li class="">
                <div class="board-text">
                  <a href="/ko/life/notice.jsp?BoardMode=view&DUID=1&tpage=1"><strong class='category'>[신설]</strong> 새 카테고리 글</a>
                  <p class="info">작성일 2026-12-13 | 수정일 2026-12-13 | 담당</p>
                </div>
              </li>
            </ul></div>
        """.trimIndent()
        val notice = parser.parse(html).single()
        assertEquals("신설", notice.category)
        assertEquals("담당", notice.author)
        assertEquals(null, notice.views)
    }
}
