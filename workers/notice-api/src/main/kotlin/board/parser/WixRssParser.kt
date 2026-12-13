package board.parser

import board.Board
import board.Notice
import board.NoticeParser
import org.jsoup.Jsoup
import org.jsoup.parser.Parser
import time.NoticeDates

class WixRssParser(private val board: Board) : NoticeParser {
    override fun parse(html: String): List<Notice> =
        Jsoup.parse(html, Parser.xmlParser()).select("item").mapNotNull { item ->
            if (item.select("category").none { it.text() == NOTICE_CATEGORY }) return@mapNotNull null
            Notice(
                boardId = board.boardId,
                id = item.selectFirst("guid")?.text() ?: return@mapNotNull null,
                title = Parser.unescapeEntities(item.selectFirst("title")?.text().orEmpty(), false).trim(),
                url = item.selectFirst("link")?.text() ?: return@mapNotNull null,
                postedAt = NoticeDates.parseRfc822(item.selectFirst("pubDate")?.text() ?: return@mapNotNull null),
                isPinned = false,
            )
        }

    private companion object {
        const val NOTICE_CATEGORY = "공지"
    }
}
