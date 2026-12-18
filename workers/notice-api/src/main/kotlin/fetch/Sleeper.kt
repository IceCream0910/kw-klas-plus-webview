package fetch

import kotlinx.coroutines.delay
import kotlin.time.Duration

fun interface Sleeper {
    suspend fun sleep(duration: Duration)

    companion object {
        val Real = Sleeper { delay(it) }
    }
}
