package fetch

import kotlin.random.Random
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class Pacer(private val random: Random = Random.Default, private val sleeper: Sleeper = Sleeper.Real) {
    suspend fun betweenRequests() = sleeper.sleep(randomBetween(1.seconds, 3.seconds))

    suspend fun beforeRun() = sleeper.sleep(randomBetween(Duration.ZERO, 60.seconds))

    private fun randomBetween(min: Duration, max: Duration): Duration =
        random.nextLong(min.inWholeMilliseconds, max.inWholeMilliseconds + 1).milliseconds
}

object Backoff {
    val MAX: Duration = 2.hours
    val MAX_FOR_HOURLY: Duration = 4.hours

    fun delayAfter(consecutiveFailures: Int, interval: Duration): Duration {
        require(consecutiveFailures >= 1)
        val factor = 1L shl (consecutiveFailures - 1).coerceAtMost(20)
        val max = if (interval >= 1.hours) MAX_FOR_HOURLY else MAX
        return (interval * factor.toDouble()).coerceAtMost(max)
    }
}
