package board.parser

import board.BoardType
import board.Fixtures
import board.testBoard
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WixSitemapParserTest {
    private val parser = WixSitemapParser(testBoard("kwmedia", BoardType.WIX_SITEMAP, "https://www.kwmedia.info/sitemap.xml"))
    private val firstUrl = "https://www.kwmedia.info/notices-2026/" +
        "%EB%AF%B8%EB%94%94%EC%96%B4-2027%ED%95%99%EB%85%84%EB%8F%84-1%ED%95%99%EA%B8%B0-" +
        "%ED%94%84%EB%A1%A0%ED%8B%B0%EC%96%B4%EC%9E%A5%ED%95%99%EA%B8%88-%EC%8B%A0%EC%B2%AD-%EC%95%88%EB%82%B4"

    @Test
    fun `사이트맵 목차에서 공지 컬렉션 사이트맵만 찾는다`() {
        assertEquals(
            listOf("https://www.kwmedia.info/dynamic-notices-2026_p_3f002cf8_9fdf_4635_aa13_830a04311d3e_0_5000-sitemap.xml"),
            parser.noticeSitemapUrls(Fixtures.read("kwmedia/sitemap.xml")),
        )
    }

    @Test
    fun `해가 바뀌어 컬렉션이 늘면 모두 찾는다`() {
        val index = """
            <sitemapindex xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">
              <sitemap><loc>https://www.kwmedia.info/pages-sitemap.xml</loc></sitemap>
              <sitemap><loc>https://www.kwmedia.info/dynamic-notices-2026_p_a_0_5000-sitemap.xml</loc></sitemap>
              <sitemap><loc>https://www.kwmedia.info/dynamic-notices-2027_p_b_0_5000-sitemap.xml</loc></sitemap>
            </sitemapindex>
        """.trimIndent()
        assertEquals(2, parser.noticeSitemapUrls(index).size)
    }

    @Test
    fun `글 사이트맵에서 상세 주소를 ID로, lastmod를 작성일과 수정일로 읽는다`() {
        val notices = parser.parse(Fixtures.read("kwmedia/notices-sitemap.xml"))
        assertEquals(86, notices.size)
        assertEquals(86, notices.map { it.id }.toSet().size)
        val first = notices.first()
        assertEquals(firstUrl, first.id)
        assertEquals(firstUrl, first.url)
        assertEquals(LocalDate.of(2026, 12, 2), first.postedAt)
        assertEquals(LocalDate.of(2026, 12, 2), first.modifiedAt)
        assertEquals(false, first.isPinned)
        assertTrue(notices.any { "&apos;" !in it.id && "'" in it.id })
    }

    @Test
    fun `상세 페이지를 열기 전 제목은 주소 slug로 만든다`() {
        val first = parser.parse(Fixtures.read("kwmedia/notices-sitemap.xml")).first()
        assertEquals("미디어 2027학년도 1학기 프론티어장학금 신청 안내", first.title)
    }

    @Test
    fun `상세 페이지 title에서 사이트 이름을 뺀 제목을 읽는다`() {
        assertEquals("[미디어] 2027학년도 1학기 프론티어장학금 신청 안내", parser.parseTitle(Fixtures.read("kwmedia/detail.html")))
        assertNull(parser.parseTitle("<html><head></head></html>"))
    }
}
