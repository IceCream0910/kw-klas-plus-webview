package push

import board.Board
import board.BoardType
import board.KwCategory
import board.Notice
import board.pageUrl
import java.net.URI

class MessageBuilder(private val maxTitleLength: Int = 100) {
    fun build(board: Board, category: KwCategory?, notices: List<Notice>): PushMessage {
        require(notices.isNotEmpty()) { "${board.boardId}: 보낼 글이 없습니다" }
        val label = category?.name ?: board.name
        val topic = category?.topic ?: requireNotNull(board.topic) { "${board.boardId}: 토픽이 없습니다" }
        val latest = notices.maxBy { it.postedAt }
        val latestTitle = TitleCleaner.truncate(TitleCleaner.clean(latest.title), maxTitleLength)
        val single = notices.size == 1
        val url = if (single) latest.url else listUrl(board, category, latest)
        val data = buildMap {
            put("v", PushMessage.CONTRACT_VERSION)
            put("boardId", board.boardId)
            category?.let { put("category", it.key) }
            put("noticeId", if (single) latest.id else "")
            put("title", latestTitle)
            put("url", url)
            put("external", isExternal(url).toString())
        }
        return PushMessage(
            topic = topic,
            title = if (single) "$label 새 공지" else "$label 새 공지 ${notices.size}건",
            body = if (single) latestTitle else "$latestTitle 외 ${notices.size - 1}건",
            data = data,
        )
    }

    private fun listUrl(board: Board, category: KwCategory?, latest: Notice): String = when {
        category != null -> "${board.url}?srCategoryId=${category.srCategoryId}"
        board.listUrl != null -> board.listUrl
        board.type == BoardType.WIX_SITEMAP -> latest.url.substringBeforeLast('/')
        else -> board.pageUrl(1)
    }

    private fun isExternal(url: String): Boolean {
        val host = runCatching { URI(url).host }.getOrNull()?.lowercase() ?: return true
        return host != SCHOOL_DOMAIN && !host.endsWith(".$SCHOOL_DOMAIN")
    }

    private companion object {
        const val SCHOOL_DOMAIN = "kw.ac.kr"
    }
}
