package push

import time.KST
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals

class QuietHoursTest {
    private fun at(hour: Int, minute: Int) = LocalDateTime.of(2026, 12, 13, hour, minute).atZone(KST).toInstant()

    @Test
    fun `KST 00시부터 08시 전까지 보류한다`() {
        val quiet = QuietHours(enabled = true)
        assertEquals(false, quiet.isQuiet(at(23, 59)))
        assertEquals(true, quiet.isQuiet(at(0, 0)))
        assertEquals(true, quiet.isQuiet(at(7, 59)))
        assertEquals(false, quiet.isQuiet(at(8, 0)))
    }

    @Test
    fun `끄면 보류하지 않는다`() {
        assertEquals(false, QuietHours(enabled = false).isQuiet(at(3, 0)))
    }
}
