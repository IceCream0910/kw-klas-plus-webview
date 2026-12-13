package time

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class NoticeDatesTest {
    @Test
    fun `YYYY-MM-DD 형식을 읽는다`() {
        assertEquals(LocalDate.of(2026, 12, 4), NoticeDates.parseIso(" 2026-12-04 "))
    }

    @Test
    fun `화학과 YY_MM_DD 형식은 2000년대로 읽는다`() {
        assertEquals(LocalDate.of(2024, 2, 12), NoticeDates.parseShortDotted("24.02.12"))
    }

    @Test
    fun `RFC 822 시각은 KST 날짜로 바꾼다`() {
        assertEquals(LocalDate.of(2026, 9, 16), NoticeDates.parseRfc822("Wed, 16 Sep 2026 02:24:17 GMT"))
        assertEquals(LocalDate.of(2026, 9, 17), NoticeDates.parseRfc822("Wed, 16 Sep 2026 15:00:00 GMT"))
    }

    @Test
    fun `사이트맵 lastmod는 날짜만 있거나 시각과 오프셋이 함께 있다`() {
        assertEquals(LocalDate.of(2026, 12, 2), NoticeDates.parseLastmod("2026-12-02"))
        assertEquals(LocalDate.of(2026, 12, 3), NoticeDates.parseLastmod("2026-12-02T15:30:00Z"))
        assertEquals(LocalDate.of(2026, 12, 2), NoticeDates.parseLastmod("2026-12-02T23:00:00+09:00"))
    }

    @Test
    fun `형식이 맞지 않으면 예외를 던진다`() {
        assertFailsWith<IllegalArgumentException> { NoticeDates.parseIso("2026.12.04") }
        assertFailsWith<IllegalArgumentException> { NoticeDates.parseShortDotted("2024-02-12") }
    }
}
