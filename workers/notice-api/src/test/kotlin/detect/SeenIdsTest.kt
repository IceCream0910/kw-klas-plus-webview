package detect

import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SeenIdsTest {
    private val t0 = Instant.parse("2026-12-13T00:00:00Z")

    @Test
    fun `본 ID마다 마지막으로 본 시각을 기록한다`() {
        val seen = SeenIds().touch(listOf("1", "2"), t0).touch(listOf("2"), t0.plusSeconds(60))
        assertTrue("1" in seen && "2" in seen)
        assertFalse("3" in seen)
        assertEquals(t0, seen.lastSeenAt("1"))
        assertEquals(t0.plusSeconds(60), seen.lastSeenAt("2"))
    }

    @Test
    fun `최대 개수를 넘으면 마지막으로 본 시각이 가장 오래된 것부터 지운다`() {
        val seen = SeenIds(limit = 3)
            .touch(listOf("a", "b"), t0)
            .touch(listOf("c"), t0.plusSeconds(5))
            .touch(listOf("a"), t0.plusSeconds(10))
            .touch(listOf("d"), t0.plusSeconds(20))
        assertEquals(setOf("a", "c", "d"), seen.ids)
    }

    @Test
    fun `매번 보이는 오래된 고정 공지는 새 글이 쌓여도 남는다`() {
        var seen = SeenIds(limit = 500).touch(listOf("pinned"), t0)
        repeat(600) { i -> seen = seen.touch(listOf("pinned", "n$i"), t0.plusSeconds(i + 1L)) }
        assertTrue("pinned" in seen)
        assertEquals(500, seen.ids.size)
    }
}
