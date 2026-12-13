package detect

import board.Notice
import java.time.Instant
import time.KST

data class Detection(
    val fresh: List<Notice>,
    val guarded: List<Notice>,
    val seen: SeenIds,
    val isBaseline: Boolean,
)

class NewNoticeDetector(private val guardDays: Long = 3) {
    fun detect(notices: List<Notice>, seen: SeenIds?, now: Instant, excludeIds: Set<String> = emptySet()): Detection? {
        if (notices.isEmpty()) return null
        val updated = (seen ?: SeenIds()).touch(notices.map { it.id }, now)
        if (seen == null || seen.isEmpty()) return Detection(emptyList(), emptyList(), updated, isBaseline = true)

        val oldest = now.atZone(KST).toLocalDate().minusDays(guardDays)
        val unseen = notices.filter { it.id !in seen && it.id !in excludeIds }
        val (fresh, guarded) = unseen.partition { !it.postedAt.isBefore(oldest) }
        return Detection(fresh, guarded, updated, isBaseline = false)
    }
}
