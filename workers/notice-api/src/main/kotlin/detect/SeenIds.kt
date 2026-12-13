package detect

import java.time.Instant
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

const val MAX_SEEN_IDS = 500

@Serializable
data class SeenIds(
    val lastSeenEpochSeconds: Map<String, Long> = emptyMap(),
    @Transient val limit: Int = MAX_SEEN_IDS,
) {
    val ids: Set<String> get() = lastSeenEpochSeconds.keys

    fun isEmpty(): Boolean = lastSeenEpochSeconds.isEmpty()

    operator fun contains(id: String): Boolean = id in lastSeenEpochSeconds

    fun lastSeenAt(id: String): Instant? = lastSeenEpochSeconds[id]?.let(Instant::ofEpochSecond)

    fun touch(ids: Collection<String>, now: Instant): SeenIds {
        val updated = LinkedHashMap(lastSeenEpochSeconds)
        ids.forEach { updated[it] = now.epochSecond }
        val kept = if (updated.size <= limit) updated else
            updated.entries.sortedByDescending { it.value }.take(limit).associate { it.key to it.value }
        return copy(lastSeenEpochSeconds = kept)
    }
}
