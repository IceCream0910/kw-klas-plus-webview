package collect

import board.Notice
import time.KST
import java.time.Instant
import java.time.LocalDate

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

        val oldest = oldest(now)
        val unknown = own.filter { it.id !in known }
        val fresh = unknown.filter { it.postedAt.isRecent(oldest) }
        // DB에 없더라도 작성일이 지났는데 수정일이 최근이면 옛 글이 수정되어 올라온 것이다(보관 기간이 지나 지운 글, backfill 범위 밖의 글).
        val resurfaced = if (detectUpdates) unknown.filter { it !in fresh && it.modifiedAt.isRecent(oldest) } else emptyList()
        val guarded = unknown.filter { it !in fresh && it !in resurfaced }
        val updated = if (!detectUpdates) {
            emptyList()
        } else {
            own.filter { notice ->
                val before = known[notice.id]?.modifiedAt
                val after = notice.modifiedAt
                notice in resurfaced || (before != null && after != null && after.isAfter(before))
            }
        }
        return Changes(fresh, guarded, updated, own, isBaseline = false)
    }

    // 최근 글과 이미 아는 글은 증분 수집이 판정해야 새 글·수정 알림을 놓치지 않는다.
    // 수정일이 최근인 글도 증분 수집이 수정 이벤트로 판정해야 하므로 작성일과 수정일이 모두 지난 글만 저장한다.
    fun backfillable(notices: List<Notice>, known: Set<String>, now: Instant, excludeIds: Set<String>): List<Notice> {
        val oldest = oldest(now)
        return notices.filter {
            it.id !in known && it.id !in excludeIds && !it.postedAt.isRecent(oldest) && !it.modifiedAt.isRecent(oldest)
        }
    }

    private fun oldest(now: Instant): LocalDate = now.atZone(KST).toLocalDate().minusDays(guardDays)

    private fun LocalDate?.isRecent(oldest: LocalDate) = this != null && !isBefore(oldest)
}
