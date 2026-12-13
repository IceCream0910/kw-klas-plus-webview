package state

import board.Notice
import detect.SeenIds
import kotlinx.serialization.Serializable

@Serializable
data class BoardState(
    val seen: SeenIds = SeenIds(),
    val consecutiveFailures: Int = 0,
    val retryAfterEpochSeconds: Long? = null,
    val failureAlerted: Boolean = false,
)

@Serializable
data class BoardStats(val successes: Int = 0, val failures: Int = 0)

@Serializable
data class DailyStats(
    val boards: Map<String, BoardStats> = emptyMap(),
    val sent: Int = 0,
)

@Serializable
data class State(
    val boards: Map<String, BoardState> = emptyMap(),
    val outbox: List<Notice> = emptyList(),
    val stats: DailyStats = DailyStats(),
    val lastSummaryDate: String? = null,
)
