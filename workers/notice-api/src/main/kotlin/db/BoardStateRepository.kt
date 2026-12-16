package db

import java.sql.Connection
import java.sql.ResultSet
import java.time.Instant

data class BoardState(
    val boardId: String,
    val consecutiveFailures: Int = 0,
    val retryAfter: Instant? = null,
    val failureAlerted: Boolean = false,
    val baselineAt: Instant? = null,
    val lastSuccessAt: Instant? = null,
    val nextPollAt: Instant? = null,
    val backfillCursor: String? = null,
)

class BoardStateRepository {
    fun get(conn: Connection, boardId: String): BoardState? =
        conn.prepareStatement("SELECT * FROM boards WHERE board_id = ?").use { st ->
            st.setString(1, boardId)
            st.executeQuery().use { rs -> if (rs.next()) rs.toState() else null }
        }

    fun all(conn: Connection): Map<String, BoardState> =
        conn.prepareStatement("SELECT * FROM boards").use { st -> st.executeQuery().use { rs -> rs.all { it.toState() } } }
            .associateBy { it.boardId }

    fun save(conn: Connection, state: BoardState) {
        val sql = """
            INSERT INTO boards (board_id, next_poll_at, consecutive_failures, retry_after, failure_alerted, baseline_at,
                                backfill_cursor, last_success_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT (board_id) DO UPDATE SET
                next_poll_at = excluded.next_poll_at, consecutive_failures = excluded.consecutive_failures,
                retry_after = excluded.retry_after, failure_alerted = excluded.failure_alerted, baseline_at = excluded.baseline_at,
                backfill_cursor = excluded.backfill_cursor, last_success_at = excluded.last_success_at
        """
        conn.prepareStatement(sql).use { st ->
            st.bind(
                listOf(
                    state.boardId, state.nextPollAt?.epochSecond, state.consecutiveFailures, state.retryAfter?.epochSecond,
                    state.failureAlerted, state.baselineAt?.epochSecond, state.backfillCursor, state.lastSuccessAt?.epochSecond,
                ),
            )
            st.executeUpdate()
        }
    }

    fun deleteExcept(conn: Connection, boardIds: Set<String>) = conn.deleteRowsNotIn("boards", boardIds)

    private fun ResultSet.toState() = BoardState(
        boardId = getString("board_id"),
        consecutiveFailures = getInt("consecutive_failures"),
        retryAfter = instant("retry_after"),
        failureAlerted = getInt("failure_alerted") == 1,
        baselineAt = instant("baseline_at"),
        lastSuccessAt = instant("last_success_at"),
        nextPollAt = instant("next_poll_at"),
        backfillCursor = getString("backfill_cursor"),
    )
}

internal fun ResultSet.instant(column: String): Instant? = getObject(column)?.let { Instant.ofEpochSecond(getLong(column)) }

internal fun Connection.deleteRowsNotIn(table: String, boardIds: Set<String>) {
    val sql = if (boardIds.isEmpty()) "DELETE FROM $table" else "DELETE FROM $table WHERE board_id NOT IN (${placeholders(boardIds.size)})"
    prepareStatement(sql).use { st ->
        st.bind(boardIds.toList())
        st.executeUpdate()
    }
}
