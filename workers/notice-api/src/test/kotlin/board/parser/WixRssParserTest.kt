package board.parser

import board.BoardType
import board.Fixtures
import board.testBoard
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WixRssParserTest {
    private val parser = WixRssParser(testBoard("kwuarch", BoardType.WIX_RSS, "https://www.kwuarchitecture.com/blog-feed.xml"))
    private val notices = parser.parse(Fixtures.read("kwuarch/blog-feed.xml"))

    @Test
    fun `공지 카테고리 글만 읽는다`() {
        assertEquals(8, notices.size)
        assertTrue(notices.none { it.title.startsWith("[취업]") || it.title.startsWith("[수상]") })
    }

    @Test
    fun `guid를 ID로, link를 주소로, pubDate를 KST 날짜로 읽는다`() {
        val first = notices.first()
        assertEquals("6aa9fd2272df054056875890", first.id)
        assertEquals("2026학년도 2학기 교수학습센터 기초학력증진프로그램 기초학력 클리닉 튜터링 안내", first.title)
        assertTrue(first.url.startsWith("https://www.kwuarchitecture.com/single-post/2026%ED%95%99"), first.url)
        assertEquals(LocalDate.of(2026, 9, 16), first.postedAt)
        assertEquals(false, first.isPinned)
    }

    @Test
    fun `CDATA 안의 HTML 엔티티를 푼다`() {
        val xml = """
            <rss version="2.0"><channel><item>
              <title><![CDATA[[공지] A&#38;C 안내]]></title>
              <link>https://www.kwuarchitecture.com/single-post/a</link>
              <guid isPermaLink="false">abc</guid>
              <category><![CDATA[공지]]></category>
              <pubDate>Sun, 13 Dec 2026 01:00:00 GMT</pubDate>
            </item></channel></rss>
        """.trimIndent()
        assertEquals("[공지] A&C 안내", parser.parse(xml).single().title)
    }
}
