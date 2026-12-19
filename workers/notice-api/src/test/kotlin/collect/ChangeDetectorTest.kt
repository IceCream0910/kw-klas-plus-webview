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
        val result = detector.detect(
            listOf(notice("3", pinned = true), notice("2"), notice("1")),
            known("1"),
            isBaseline = false,
            now = now,
        )!!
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
        val result = detector.detect(
            listOf(notice("3596"), notice("3616")),
            known("0"),
            isBaseline = false,
            now = now,
            excludeIds = setOf("3596"),
        )!!
        assertEquals(listOf("3616"), result.fresh.map { it.id })
        assertEquals(listOf("3616"), result.toStore.map { it.id })
    }

    private fun kw(id: String, posted: LocalDate, modified: LocalDate?, title: String = "글 $id") =
        Notice("kw", id, title, "https://www.kw.ac.kr/$id", posted, isPinned = false, modifiedAt = modified)

    @Test
    fun `수정일이 바뀐 글은 수정 이벤트로 본다`() {
        val old = today.minusDays(30)
        val known = mapOf("1" to kw("1", old, old), "2" to kw("2", old, today.minusDays(1)), "3" to kw("3", old, old))
        val listed = listOf(kw("1", old, today), kw("2", old, today.minusDays(1)), kw("3", old, old, title = "제목만 바뀜"))
        val result = detector.detect(listed, known, isBaseline = false, now = now, detectUpdates = true)!!
        assertEquals(listOf("1"), result.updated.map { it.id })
        assertEquals(emptyList(), result.fresh)
        assertEquals(emptyList(), result.guarded)
    }

    @Test
    fun `수정 이벤트에는 작성일 가드를 쓰지 않는다`() {
        val old = today.minusDays(200)
        val result = detector.detect(
            listOf(kw("1", old, today)),
            mapOf("1" to kw("1", old, old)),
            isBaseline = false,
            now = now,
            detectUpdates = true,
        )!!
        assertEquals(listOf("1"), result.updated.map { it.id })
    }

    @Test
    fun `수정 감지를 하지 않는 게시판, 기준선, 새 글은 수정 이벤트가 없다`() {
        val old = today.minusDays(30)
        val known = mapOf("1" to kw("1", old, old))
        val listed = listOf(kw("1", old, today), kw("2", today, today))
        assertEquals(emptyList(), detector.detect(listed, known, isBaseline = false, now = now, detectUpdates = false)!!.updated)
        assertEquals(emptyList(), detector.detect(listed, known, isBaseline = true, now = now, detectUpdates = true)!!.updated)
        assertEquals(
            listOf("1"),
            detector.detect(listed, known, isBaseline = false, now = now, detectUpdates = true)!!.updated.map {
                it.id
            },
        )
    }

    @Test
    fun `수정일이 없거나 앞당겨진 글은 수정으로 보지 않는다`() {
        val old = today.minusDays(30)
        val known = mapOf("1" to kw("1", old, null), "2" to kw("2", old, today))
        val listed = listOf(kw("1", old, today), kw("2", old, old))
        assertEquals(emptyList(), detector.detect(listed, known, isBaseline = false, now = now, detectUpdates = true)!!.updated)
    }

    @Test
    fun `backfill은 모르는 옛 글만 저장하고 최근 글과 아는 글은 증분 수집에 남긴다`() {
        val old = today.minusDays(30)
        val listed = listOf(kw("known", old, today), kw("old", old, old), kw("recent", today.minusDays(1), null), kw("excluded", old, old))
        val result = detector.backfillable(listed, known = setOf("known"), now = now, excludeIds = setOf("excluded"))
        assertEquals(listOf("old"), result.map { it.id })
    }

    @Test
    fun `DB에 없는 글은 작성일이 지났어도 수정일이 3일 안이면 수정 이벤트로 본다`() {
        val old = today.minusDays(30)
        val listed = listOf(
            kw("edited", old, today),
            kw("edge", old, today.minusDays(3)),
            kw("stale", old, today.minusDays(4)),
            kw("new", today.minusDays(1), today),
            kw("0", old, old),
        )
        val result = detector.detect(listed, mapOf("0" to kw("0", old, old)), isBaseline = false, now = now, detectUpdates = true)!!
        assertEquals(listOf("edited", "edge"), result.updated.map { it.id })
        assertEquals(listOf("new"), result.fresh.map { it.id })
        assertEquals(listOf("stale"), result.guarded.map { it.id })
        assertEquals(listed.map { it.id }, result.toStore.map { it.id })
    }

    @Test
    fun `수정 감지를 하지 않는 게시판은 DB에 없는 옛 글을 수정일과 관계없이 가드에 건다`() {
        val old = today.minusDays(30)
        val result = detector.detect(listOf(kw("edited", old, today)), known("0"), isBaseline = false, now = now, detectUpdates = false)!!
        assertEquals(emptyList(), result.updated)
        assertEquals(listOf("edited"), result.guarded.map { it.id })
    }

    @Test
    fun `backfill은 작성일이 지났어도 수정일이 3일 안인 글은 증분 수집에 남긴다`() {
        val old = today.minusDays(30)
        val listed = listOf(kw("edited", old, today), kw("edge", old, today.minusDays(3)), kw("stale", old, today.minusDays(4)))
        val result = detector.backfillable(listed, known = emptySet(), now = now, excludeIds = emptySet())
        assertEquals(listOf("stale"), result.map { it.id })
    }

    @Test
    fun `파싱 결과가 0건이면 판정하지 않는다`() {
        assertNull(detector.detect(emptyList(), known("1"), isBaseline = false, now = now))
    }
}
