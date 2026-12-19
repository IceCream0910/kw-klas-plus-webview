package board.parser

import board.Board
import board.Notice
import board.NoticeParser
import org.jsoup.Jsoup
import org.jsoup.parser.Parser
import time.NoticeDates
import java.net.URLDecoder

class WixSitemapParser(private val board: Board) : NoticeParser {
    fun noticeSitemapUrls(indexXml: String): List<String> =
        Jsoup.parse(indexXml, Parser.xmlParser()).select("sitemap > loc").map { it.text().trim() }
            .filter { it.substringAfterLast('/').startsWith("dynamic-notices-") }

    override fun parse(html: String): List<Notice> = Jsoup.parse(html, Parser.xmlParser()).select("url").mapNotNull { entry ->
        val url = entry.selectFirst("loc")?.text()?.trim() ?: return@mapNotNull null
        // 사이트맵에는 작성일이 없어 lastmod를 둘 다에 넣는다. 작성일은 처음 본 값으로 고정한다(CollectRunner).
        val lastmod = NoticeDates.parseLastmod(entry.selectFirst("lastmod")?.text() ?: return@mapNotNull null)
        Notice(
            boardId = board.boardId,
            id = url,
            title = titleFromSlug(url),
            url = url,
            postedAt = lastmod,
            isPinned = false,
            modifiedAt = lastmod,
        )
    }

    fun parseTitle(detailHtml: String): String? = Jsoup.parse(detailHtml).title().substringBeforeLast(" | ").trim().ifEmpty { null }

    private fun titleFromSlug(url: String): String = URLDecoder.decode(url.substringAfterLast('/').replace("+", "%2B"), Charsets.UTF_8)
        .replace(Regex("""[\[\]]"""), "")
        .replace('-', ' ')
        .trim()
}
