package push

import board.Board
import board.KwCategory
import board.Notice
import board.NoticeEvent
import board.isExternalUrl
import java.security.MessageDigest
import keyword.Keywords

class MessageBuilder(private val maxTitleLength: Int = 100) {
    fun build(board: Board, category: KwCategory?, notice: Notice, event: NoticeEvent): PushMessage {
        val label = category?.name ?: board.name
        val baseTopic = category?.topic ?: requireNotNull(board.topic) { "${board.boardId}: 토픽이 없습니다" }
        val title = TitleCleaner.truncate(TitleCleaner.clean(notice.title), maxTitleLength)
        val topic = if (event == NoticeEvent.UPDATED) updatedTopic(baseTopic) else baseTopic
        return PushMessage(
            topic = topic,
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

    // 게시판 알림과 같은 묶음 키를 써서, 게시판과 키워드를 함께 구독한 기기에도 알림이 하나만 남게 한다.
    fun buildKeyword(board: Board, category: KwCategory?, notice: Notice, keyword: String): PushMessage {
        val base = build(board, category, notice, NoticeEvent.NEW)
        val topic = Keywords.topic(keyword, board.boardId)
        return base.copy(
            topic = topic,
            threadId = topic,
            title = "\"$keyword\" 키워드 공지",
            data = base.data + ("keyword" to keyword),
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
