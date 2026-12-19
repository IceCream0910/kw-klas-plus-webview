package push

import board.Board
import board.KwCategory
import board.Notice
import board.NoticeEvent
import board.isExternalUrl
import keyword.Keywords
import java.security.MessageDigest

class MessageBuilder(private val maxTitleLength: Int = 100) {
    // keywords의 null은 게시판·카테고리 토픽, 나머지는 그 게시판의 키워드 토픽이다.
    fun build(
        board: Board,
        category: KwCategory?,
        notice: Notice,
        event: NoticeEvent,
        keywords: List<String?> = listOf(null),
    ): PushMessage {
        val label = category?.name ?: board.name
        val baseTopic = category?.topic ?: requireNotNull(board.topic) { "${board.boardId}: 토픽이 없습니다" }
        val title = TitleCleaner.truncate(TitleCleaner.clean(notice.title), maxTitleLength)
        val topic = if (event == NoticeEvent.UPDATED) updatedTopic(baseTopic) else baseTopic
        require(event == NoticeEvent.NEW || keywords == listOf(null)) { "키워드 알림은 새 글에만 보냅니다" }
        return PushMessage(
            topics = keywords.map { keyword -> keyword?.let { Keywords.topic(it, board.boardId) } ?: topic },
            threadId = topic,
            title = if (event == NoticeEvent.UPDATED) "$label 공지 수정" else "$label 새 공지",
            body = title,
            data = mapOf(
                "v" to PushMessage.CONTRACT_VERSION,
                "event" to event.key,
                "boardId" to board.boardId,
                "category" to category?.key.orEmpty(),
                "noticeId" to notice.id,
                "title" to title,
                "url" to notice.url,
                "external" to isExternalUrl(notice.url).toString(),
            ),
            androidChannelId = if (event == NoticeEvent.UPDATED) PushMessage.ANDROID_UPDATED_CHANNEL_ID else PushMessage.ANDROID_CHANNEL_ID,
            collapseKey = collapseKey(board.boardId, notice.id, event),
        )
    }

    // Android tag와 apns-collapse-id(64바이트 이하)에 쓴다. 같은 글의 같은 이벤트가 다시 발송돼도 알림이 겹쳐 쌓이지 않는다.
    private fun collapseKey(boardId: String, noticeId: String, event: NoticeEvent): String =
        MessageDigest.getInstance("SHA-256").digest("$boardId\n$noticeId\n${event.key}".toByteArray())
            .take(16).joinToString("") { "%02x".format(it) }

    companion object {
        fun updatedTopic(topic: String) = "$topic-updated"
    }
}
