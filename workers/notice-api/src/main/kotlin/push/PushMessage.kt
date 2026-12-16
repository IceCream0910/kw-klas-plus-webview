package push

import java.time.Duration

data class PushMessage(
    val topic: String,
    val title: String,
    val body: String,
    val data: Map<String, String>,
    val androidChannelId: String = ANDROID_CHANNEL_ID,
    val threadId: String = topic,
    val ttl: Duration = Duration.ofDays(1),
    val collapseKey: String? = null,
) {
    fun payloadBytes(): Int =
        (listOf(topic, title, body) + data.flatMap { listOf(it.key, it.value) }).sumOf { it.toByteArray().size }

    companion object {
        const val ANDROID_CHANNEL_ID = "notice"
        const val ANDROID_UPDATED_CHANNEL_ID = "notice-updated"
        const val CONTRACT_VERSION = "1"
    }
}
