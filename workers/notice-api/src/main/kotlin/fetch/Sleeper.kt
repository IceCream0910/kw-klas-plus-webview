package fetch

import kotlin.time.Duration
import kotlinx.coroutines.delay

fun interface Sleeper {
    suspend fun sleep(duration: Duration)

    companion object {
        val Real = Sleeper { delay(it) }
    }
}
