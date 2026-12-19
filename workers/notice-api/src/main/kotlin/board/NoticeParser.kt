package board

interface NoticeParser {
    fun parse(html: String): List<Notice>
}
