package board.parser

import board.Board
import board.Notice
import board.NoticeParser
import board.mergeDuplicates
import org.jsoup.Jsoup
import time.NoticeDates

class TypeAParser(private val board: Board) : NoticeParser {
    private val uid = Regex("""[?&]BoardMode=view&UID=(\d+)""")

    override fun parse(html: String): List<Notice> =
        Jsoup.parse(html).select("tbody tr").mapNotNull { row ->
            val link = row.selectFirst("td.d_sj a[href]") ?: return@mapNotNull null
            val id = uid.find(link.attr("href"))?.groupValues?.get(1) ?: return@mapNotNull null
            val date = row.selectFirst("td.d_dt")?.text() ?: return@mapNotNull null
            val number = row.selectFirst("td.d_no")
            Notice(
                boardId = board.boardId,
                id = id,
                title = link.text(),
                url = "${board.url}?BoardMode=view&UID=$id",
                postedAt = NoticeDates.parseIso(date),
                isPinned = row.hasClass("notice_tr") ||
                    number?.selectFirst("img[src*=icon_notice]") != null ||
                    number?.text() == "공지",
            )
        }.mergeDuplicates()
}
