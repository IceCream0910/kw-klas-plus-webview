package board.parser

import board.Board
import board.Notice
import board.NoticeParser
import org.jsoup.Jsoup
import time.NoticeDates

class ChemCmsParser(private val board: Board) : NoticeParser {
    private val idx = Regex("""[?&]idx=(\d+)""")

    override fun parse(html: String): List<Notice> =
        Jsoup.parse(html, board.url).select("#sb-list tbody tr").mapNotNull { row ->
            val link = row.selectFirst("td.sbj a[href*=viewMode=view]") ?: return@mapNotNull null
            val id = idx.find(link.attr("href"))?.groupValues?.get(1) ?: return@mapNotNull null
            val date = row.selectFirst("td.date")?.ownText() ?: return@mapNotNull null
            Notice(
                boardId = board.boardId,
                id = id,
                title = link.text(),
                url = "${link.absUrl("href").substringBefore('?')}?viewMode=view&idx=$id",
                postedAt = NoticeDates.parseShortDotted(date),
                isPinned = false,
                author = row.selectFirst("td.writer")?.text()?.trim()?.ifEmpty { null },
                views = row.selectFirst("td.view")?.text()?.let(::parseCount),
            )
        }
}
