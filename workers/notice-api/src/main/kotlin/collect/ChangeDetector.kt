package collect

import board.Notice
import time.KST
import java.time.Instant

data class Changes(
    val fresh: List<Notice>,
    val guarded: List<Notice>,
    val updated: List<Notice>,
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
        detectUpdates: Boolean = false,
    ): Changes? {
        if (notices.isEmpty()) return null
        val own = notices.filter { it.id !in excludeIds }
        if (isBaseline) return Changes(emptyList(), emptyList(), emptyList(), own, isBaseline = true)

        val oldest = now.atZone(KST).toLocalDate().minusDays(guardDays)
        val (fresh, guarded) = own.filter { it.id !in known }.partition { !it.postedAt.isBefore(oldest) }
        val updated = if (!detectUpdates) {
            emptyList()
        } else {
            own.filter { notice ->
                val before = known[notice.id]?.modifiedAt
                val after = notice.modifiedAt
                before != null && after != null && after.isAfter(before)
            }
        }
        return Changes(fresh, guarded, updated, own, isBaseline = false)
    }

    // 최근 글과 이미 아는 글은 증분 수집이 판정해야 새 글·수정 알림을 놓치지 않는다.
    fun backfillable(notices: List<Notice>, known: Set<String>, now: Instant, excludeIds: Set<String>): List<Notice> {
        val oldest = now.atZone(KST).toLocalDate().minusDays(guardDays)
        return notices.filter { it.id !in known && it.id !in excludeIds && it.postedAt.isBefore(oldest) }
    }
}
