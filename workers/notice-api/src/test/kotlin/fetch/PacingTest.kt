package fetch

import kotlinx.coroutines.runBlocking
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class PacingTest {
    @Test
    fun `게시판 사이에 1초에서 3초 사이로 쉰다`() = runBlocking {
        val sleeps = mutableListOf<Duration>()
        val pacer = Pacer(Random(42), Sleeper { sleeps += it })
        repeat(200) { pacer.betweenRequests() }
        assertTrue(sleeps.all { it >= 1.seconds && it <= 3.seconds }, "$sleeps")
        assertTrue(sleeps.toSet().size > 10)
    }

    @Test
    fun `실행 시작 시각에 0초에서 60초 사이 지터를 둔다`() = runBlocking {
        val sleeps = mutableListOf<Duration>()
        val pacer = Pacer(Random(7), Sleeper { sleeps += it })
        repeat(100) { pacer.beforeRun() }
        assertTrue(sleeps.all { it >= Duration.ZERO && it <= 60.seconds }, "$sleeps")
    }

    @Test
    fun `연속 실패 횟수에 따라 조회 간격을 두 배씩 늘리고 2시간에서 멈춘다`() {
        val interval = 15.minutes
        assertEquals(listOf(15.minutes, 30.minutes, 1.hours, 2.hours, 2.hours), (1..5).map { Backoff.delayAfter(it, interval) })
    }

    @Test
    fun `60분 주기 게시판은 4시간에서 멈춘다`() {
        assertEquals(listOf(1.hours, 2.hours, 4.hours, 4.hours), (1..4).map { Backoff.delayAfter(it, 60.minutes) })
        assertEquals(2.hours, Backoff.delayAfter(10, 10.minutes))
    }
}
