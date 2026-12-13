package board.parser

import board.Board
import board.Notice
import board.NoticeParser
import java.net.URLDecoder
import org.jsoup.Jsoup
import org.jsoup.parser.Parser
import time.NoticeDates

class WixSitemapParser(private val board: Board) : NoticeParser {
    fun noticeSitemapUrls(indexXml: String): List<String> =
        Jsoup.parse(indexXml, Parser.xmlParser()).select("sitemap > loc").map { it.text().trim() }
            .filter { it.substringAfterLast('/').startsWith("dynamic-notices-") }

    override fun parse(html: String): List<Notice> =
        Jsoup.parse(html, Parser.xmlParser()).select("url").mapNotNull { entry ->
            val url = entry.selectFirst("loc")?.text()?.trim() ?: return@mapNotNull null
            val lastmod = entry.selectFirst("lastmod")?.text() ?: return@mapNotNull null
            Notice(
                boardId = board.boardId,
                id = url,
                title = titleFromSlug(url),
                url = url,
                postedAt = NoticeDates.parseLastmod(lastmod),
                isPinned = false,
            )
        }

    fun parseTitle(detailHtml: String): String? =
        Jsoup.parse(detailHtml).title().substringBeforeLast(" | ").trim().ifEmpty { null }

    private fun titleFromSlug(url: String): String =
        URLDecoder.decode(url.substringAfterLast('/').replace("+", "%2B"), Charsets.UTF_8)
            .replace(Regex("""[\[\]]"""), "")
            .replace('-', ' ')
            .trim()
}
