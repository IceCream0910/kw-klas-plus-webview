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
            // 첨부 표시는 제목 칸이 td.title인 B' 게시판(스포츠융합과학과)에만 있다.
            val titleCell = row.selectFirst("td.title")
            Notice(
                boardId = board.boardId,
                id = id,
                title = link.text(),
                url = "${board.url}?admin_mode=read&no=$id$siteTypeParam",
                postedAt = NoticeDates.parseIso(date),
                isPinned = row.selectFirst("img[src*=ico_nt], span.notice") != null,
                hasAttachment = titleCell?.let { it.selectFirst("img[src*=clip_icon]") != null },
                views = row.select("td.w_cell, td.hit").lastOrNull()?.text()?.let(::parseCount),
            )
        }.mergeDuplicates()
}
