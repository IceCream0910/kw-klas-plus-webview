package collect

import board.Notice
import java.time.Instant
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ChangeDetectorTest {
    private val now = Instant.parse("2026-12-13T03:00:00Z")
    private val today = LocalDate.of(2026, 12, 13)
    private val detector = ChangeDetector()

    private fun notice(id: String, postedAt: LocalDate = today, pinned: Boolean = false) =
        Notice("ce", id, "글 $id", "https://ce.kw.ac.kr/$id", postedAt, pinned)

    private fun known(vararg ids: String) = ids.associateWith { notice(it) }

    @Test
    fun `기준선이면 모두 저장하고 새 글로 보지 않는다`() {
        val result = detector.detect(listOf(notice("1"), notice("2")), known = emptyMap(), isBaseline = true, now = now)!!
        assertTrue(result.isBaseline)
        assertEquals(emptyList(), result.fresh)
        assertEquals(listOf("1", "2"), result.toStore.map { it.id })
    }

    @Test
    fun `DB에 없는 글을 새 글로 보고, 고정 공지도 포함한다`() {
        val result = detector.detect(listOf(notice("3", pinned = true), notice("2"), notice("1")), known("1"), isBaseline = false, now = now)!!
        assertEquals(listOf("3", "2"), result.fresh.map { it.id })
        assertEquals(listOf("3", "2", "1"), result.toStore.map { it.id })
    }

    @Test
    fun `작성일이 3일 넘게 지난 글은 보내지 않고 저장만 한다`() {
        val result = detector.detect(
            listOf(notice("old", today.minusDays(4)), notice("edge", today.minusDays(3)), notice("0")),
            known("0"),
            isBaseline = false,
            now = now,
        )!!
        assertEquals(listOf("edge"), result.fresh.map { it.id })
        assertEquals(listOf("old"), result.guarded.map { it.id })
        assertTrue(result.toStore.any { it.id == "old" })
    }

    @Test
    fun `작성일 가드는 KST 날짜로 판단한다`() {
        val kstMidnight = Instant.parse("2026-12-13T15:30:00Z")
        val result = detector.detect(listOf(notice("x", LocalDate.of(2026, 12, 10))), known("0"), isBaseline = false, now = kstMidnight)!!
        assertEquals(listOf("x"), result.guarded.map { it.id })
    }

    @Test
    fun `제외 ID는 새 글로 보지 않고 이 게시판 글로 저장하지도 않는다`() {
        val result = detector.detect(listOf(notice("3596"), notice("3616")), known("0"), isBaseline = false, now = now, excludeIds = setOf("3596"))!!
        assertEquals(listOf("3616"), result.fresh.map { it.id })
        assertEquals(listOf("3616"), result.toStore.map { it.id })
    }

    @Test
    fun `파싱 결과가 0건이면 판정하지 않는다`() {
        assertNull(detector.detect(emptyList(), known("1"), isBaseline = false, now = now))
    }
}
