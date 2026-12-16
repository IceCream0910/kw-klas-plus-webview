package board

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class PageUrlsTest {
    @Test
    fun `전체 공지는 tpage를 쓴다`() {
        val board = testBoard("kw", BoardType.KW_MAIN, "https://www.kw.ac.kr/ko/life/notice.jsp", kind = BoardKind.MAIN)
        assertEquals("https://www.kw.ac.kr/ko/life/notice.jsp", board.pageUrl(1))
        assertEquals("https://www.kw.ac.kr/ko/life/notice.jsp?tpage=3", board.pageUrl(3))
    }

    @Test
    fun `A 유형은 CURRENT_PAGE를 쓴다`() {
        val board = testBoard("ee", BoardType.TYPE_A, "https://ee.kw.ac.kr/HTML/department/undergrad_info.php")
        assertEquals("https://ee.kw.ac.kr/HTML/department/undergrad_info.php", board.pageUrl(1))
        assertEquals("https://ee.kw.ac.kr/HTML/department/undergrad_info.php?CURRENT_PAGE=2", board.pageUrl(2))
    }

    @Test
    fun `B 유형은 page와 site_type을 쓴다`() {
        val board = testBoard("ce", BoardType.TYPE_B, "https://ce.kw.ac.kr/department_office/lecture.php", siteType = "2")
        assertEquals("https://ce.kw.ac.kr/department_office/lecture.php?site_type=2", board.pageUrl(1))
        assertEquals("https://ce.kw.ac.kr/department_office/lecture.php?page=2&site_type=2", board.pageUrl(2))
    }

    @Test
    fun `aicon은 빈 site_type을 붙인다`() {
        val board = testBoard("aicon", BoardType.TYPE_B, "https://aicon.kw.ac.kr/administration/notice.php", siteType = "")
        assertEquals("https://aicon.kw.ac.kr/administration/notice.php", board.pageUrl(1))
        assertEquals("https://aicon.kw.ac.kr/administration/notice.php?page=2&site_type=", board.pageUrl(2))
    }

    @Test
    fun `site_type이 없는 B' 유형과 화학과는 page만 쓴다`() {
        val sports = testBoard("sports", BoardType.TYPE_B, "https://sports.kw.ac.kr/community/notice.php")
        assertEquals("https://sports.kw.ac.kr/community/notice.php?page=2", sports.pageUrl(2))
        val chem = testBoard("chem", BoardType.CHEM_CMS, "https://chem.kw.ac.kr/board/department")
        assertEquals("https://chem.kw.ac.kr/board/department?page=2", chem.pageUrl(2))
    }

    @Test
    fun `전체 공지 카테고리 목록은 srCategoryId와 tpage를 쓴다`() {
        val category = KwCategory(name = "학사", srCategoryId = 1, key = "academic", topic = "notice-kw-academic")
        val board = testBoard("kw", BoardType.KW_MAIN, "https://www.kw.ac.kr/ko/life/notice.jsp", kind = BoardKind.MAIN)
        assertEquals("https://www.kw.ac.kr/ko/life/notice.jsp?srCategoryId=1", board.pageUrl(1, category))
        assertEquals("https://www.kw.ac.kr/ko/life/notice.jsp?tpage=5&srCategoryId=1", board.pageUrl(5, category))
    }

    @Test
    fun `backfill을 위해 5페이지까지 주소를 만든다`() {
        val board = testBoard("ee", BoardType.TYPE_A, "https://ee.kw.ac.kr/HTML/department/undergrad_info.php")
        assertEquals("https://ee.kw.ac.kr/HTML/department/undergrad_info.php?CURRENT_PAGE=5", board.pageUrl(5))
        assertFailsWith<IllegalArgumentException> { board.pageUrl(6) }
    }

    @Test
    fun `RSS와 사이트맵은 페이지가 하나뿐이다`() {
        val rss = testBoard("kwuarch", BoardType.WIX_RSS, "https://www.kwuarchitecture.com/blog-feed.xml")
        val sitemap = testBoard("kwmedia", BoardType.WIX_SITEMAP, "https://www.kwmedia.info/sitemap.xml")
        assertEquals(1, rss.maxPages)
        assertEquals(1, sitemap.maxPages)
        assertEquals(3, testBoard("ee", BoardType.TYPE_A, "https://ee.kw.ac.kr/").maxPages)
        assertEquals("https://www.kwuarchitecture.com/blog-feed.xml", rss.pageUrl(1))
        assertFailsWith<IllegalArgumentException> { rss.pageUrl(2) }
    }
}
