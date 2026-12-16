package collect

import board.Notice
import java.time.Instant
import time.KST

data class Changes(
    val fresh: List<Notice>,
    val guarded: List<Notice>,
    val toStore: List<Notice>,
    val isBaseline: Boolean,
)

class ChangeDetector(private val guardDays: Long = 3) {
    fun detect(
        notices: List<Notice>,
        known: Map<String, Notice>,
        isBaseline: Boolean,
        now: Instant,
        excludeIds: Set<String> = emptySet(),
    ): Changes? {
        if (notices.isEmpty()) return null
        val own = notices.filter { it.id !in excludeIds }
        if (isBaseline) return Changes(emptyList(), emptyList(), own, isBaseline = true)

        val oldest = now.atZone(KST).toLocalDate().minusDays(guardDays)
        val (fresh, guarded) = own.filter { it.id !in known }.partition { !it.postedAt.isBefore(oldest) }
        return Changes(fresh, guarded, own, isBaseline = false)
    }
}
