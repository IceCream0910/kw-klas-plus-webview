package board.parser

import board.Board
import board.Notice
import board.NoticeParser
import board.mergeDuplicates
import org.jsoup.Jsoup
import time.NoticeDates

class TypeBParser(private val board: Board) : NoticeParser {
    private val no = Regex("""[?&]admin_mode=read&no=(\d+)""")
    private val siteTypeParam = board.siteType?.takeIf { it.isNotEmpty() }?.let { "&site_type=$it" } ?: ""

    override fun parse(html: String): List<Notice> =
        Jsoup.parse(html).select("tbody tr").mapNotNull { row ->
            val link = row.selectFirst("a[href*=admin_mode=read]") ?: return@mapNotNull null
            val id = no.find(link.attr("href"))?.groupValues?.get(1) ?: return@mapNotNull null
            val date = row.selectFirst("td.w_date, td.date")?.text() ?: return@mapNotNull null
            link.select("span.university").remove()
            Notice(
                boardId = board.boardId,
                id = id,
                title = link.text(),
                url = "${board.url}?admin_mode=read&no=$id$siteTypeParam",
                postedAt = NoticeDates.parseIso(date),
                isPinned = row.selectFirst("img[src*=ico_nt], span.notice") != null,
            )
        }.mergeDuplicates()
}
