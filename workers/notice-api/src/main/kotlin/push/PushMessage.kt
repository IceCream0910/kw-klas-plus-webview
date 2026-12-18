package push

import java.time.Duration

data class PushMessage(
    val topics: List<String>,
    val title: String,
    val body: String,
    val data: Map<String, String>,
    val androidChannelId: String = ANDROID_CHANNEL_ID,
    val threadId: String = topics.first(),
    val ttl: Duration = Duration.ofDays(1),
    val collapseKey: String? = null,
) {
    init {
        require(topics.size in 1..MAX_CONDITION_TOPICS) { "토픽은 1~${MAX_CONDITION_TOPICS}개여야 합니다: ${topics.size}" }
    }

    // 토픽이 여럿이면 OR 조건으로 보내 여러 토픽을 구독한 기기도 한 번만 받게 한다.
    val condition: String? get() = if (topics.size == 1) null else topics.joinToString(" || ") { "'$it' in topics" }

    val target: String get() = condition ?: topics.single()

    fun payloadBytes(): Int =
        (listOf(target, title, body) + data.flatMap { listOf(it.key, it.value) }).sumOf { it.toByteArray().size }

    companion object {
        // FCM 조건식 하나에 넣을 수 있는 토픽 수
        const val MAX_CONDITION_TOPICS = 5
        const val ANDROID_CHANNEL_ID = "notice"
        const val ANDROID_UPDATED_CHANNEL_ID = "notice-updated"
        const val CONTRACT_VERSION = "1"
    }
}
