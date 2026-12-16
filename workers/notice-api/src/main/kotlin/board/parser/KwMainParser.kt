package board.parser

import board.Board
import board.Notice
import board.NoticeParser
import org.jsoup.Jsoup
import time.NoticeDates

class KwMainParser(private val board: Board) : NoticeParser {
    private val postedAt = Regex("""작성일\s*(\d{4}-\d{2}-\d{2})""")
    private val modifiedAt = Regex("""수정일\s*(\d{4}-\d{2}-\d{2})""")
    private val views = Regex("""조회수\s*([\d,]+)""")
    private val duid = Regex("""[?&]DUID=(\d+)""")

    override fun parse(html: String): List<Notice> =
        Jsoup.parse(html).select("div.board-list-box li").mapNotNull { item ->
            val link = item.selectFirst("a[href*=DUID=]") ?: return@mapNotNull null
            val id = duid.find(link.attr("href"))?.groupValues?.get(1) ?: return@mapNotNull null
            val category = link.selectFirst("strong.category")?.text()?.removeSurrounding("[", "]")
            val hasAttachment = link.selectFirst("span.ico-file") != null
            link.select("strong.category, span").remove()
            val info = item.select("p.info").text()
            val date = postedAt.find(info)?.groupValues?.get(1) ?: return@mapNotNull null
            Notice(
                boardId = board.boardId,
                id = id,
                title = link.text(),
                url = "${board.url}?BoardMode=view&DUID=$id",
                postedAt = NoticeDates.parseIso(date),
                isPinned = item.hasClass("top-notice"),
                category = category,
                author = info.substringAfterLast('|', "").trim().ifEmpty { null },
                modifiedAt = modifiedAt.find(info)?.groupValues?.get(1)?.let(NoticeDates::parseIso),
                hasAttachment = hasAttachment,
                views = views.find(info)?.groupValues?.get(1)?.let(::parseCount),
            )
        }
}
