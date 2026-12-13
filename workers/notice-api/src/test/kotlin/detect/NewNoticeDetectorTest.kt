package detect

import board.Notice
import java.time.Instant
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NewNoticeDetectorTest {
    private val now = Instant.parse("2026-12-13T03:00:00Z")
    private val today = LocalDate.of(2026, 12, 13)
    private val detector = NewNoticeDetector()

    private fun notice(id: String, postedAt: LocalDate = today, pinned: Boolean = false) =
        Notice("ce", id, "글 $id", "https://ce.kw.ac.kr/$id", postedAt, pinned)

    @Test
    fun `본 ID 집합이 없으면 기준선으로 모두 넣고 새 글로 보지 않는다`() {
        val result = detector.detect(listOf(notice("1"), notice("2")), seen = null, now = now)!!
        assertTrue(result.isBaseline)
        assertEquals(emptyList(), result.fresh)
        assertEquals(setOf("1", "2"), result.seen.ids)
    }

    @Test
    fun `집합에 없는 글을 새 글로 보고, 고정 공지도 포함한다`() {
        val seen = SeenIds().touch(listOf("1"), now.minusSeconds(900))
        val result = detector.detect(listOf(notice("3", pinned = true), notice("2"), notice("1")), seen, now)!!
        assertEquals(listOf("3", "2"), result.fresh.map { it.id })
        assertEquals(setOf("1", "2", "3"), result.seen.ids)
        assertEquals(now, result.seen.lastSeenAt("1"))
    }

    @Test
    fun `작성일이 3일 넘게 지난 글은 보내지 않고 집합에만 넣는다`() {
        val seen = SeenIds().touch(listOf("0"), now)
        val result = detector.detect(
            listOf(notice("old", today.minusDays(4)), notice("edge", today.minusDays(3)), notice("0")),
            seen,
            now,
        )!!
        assertEquals(listOf("edge"), result.fresh.map { it.id })
        assertEquals(listOf("old"), result.guarded.map { it.id })
        assertTrue("old" in result.seen)
    }

    @Test
    fun `작성일 가드는 KST 날짜로 판단한다`() {
        val seen = SeenIds().touch(listOf("0"), now)
        val kstMidnight = Instant.parse("2026-12-13T15:30:00Z")
        val result = detector.detect(listOf(notice("x", LocalDate.of(2026, 12, 10))), seen, kstMidnight)!!
        assertEquals(listOf("x"), result.guarded.map { it.id })
    }

    @Test
    fun `제외 ID는 새 글로 보지 않지만 집합에는 넣는다`() {
        val seen = SeenIds().touch(listOf("0"), now)
        val result = detector.detect(listOf(notice("3596"), notice("3616")), seen, now, excludeIds = setOf("3596"))!!
        assertEquals(listOf("3616"), result.fresh.map { it.id })
        assertTrue("3596" in result.seen)
    }

    @Test
    fun `파싱 결과가 0건이면 판정하지 않는다`() {
        assertNull(detector.detect(emptyList(), SeenIds().touch(listOf("1"), now), now))
    }
}
