package db

import board.NoticeEvent
import java.sql.Connection

data class BoardStats(
    val successes: Int = 0,
    val failures: Int = 0,
    val sentNew: Int = 0,
    val sentUpdated: Int = 0,
    val sentKeyword: Int = 0,
)

data class DailyStats(val boards: Map<String, BoardStats> = emptyMap()) {
    val sentNew: Int get() = boards.values.sumOf { it.sentNew }
    val sentUpdated: Int get() = boards.values.sumOf { it.sentUpdated }
    val sentKeyword: Int get() = boards.values.sumOf { it.sentKeyword }
}

class StatsRepository {
    fun recordSuccess(conn: Connection, boardId: String) = increment(conn, boardId, "successes", 1)

    fun recordFailure(conn: Connection, boardId: String) = increment(conn, boardId, "failures", 1)

    fun recordSent(conn: Connection, boardId: String, event: NoticeEvent, count: Int) =
        increment(conn, boardId, if (event == NoticeEvent.NEW) "sent_new" else "sent_updated", count)

    fun recordKeywordSent(conn: Connection, boardId: String, count: Int) = increment(conn, boardId, "sent_keyword", count)

    fun snapshot(conn: Connection): DailyStats = conn.prepareStatement("SELECT * FROM daily_stats").use { st ->
        st.executeQuery().use { rs ->
            rs.all {
                it.getString("board_id") to BoardStats(
                    successes = it.getInt("successes"),
                    failures = it.getInt("failures"),
                    sentNew = it.getInt("sent_new"),
                    sentUpdated = it.getInt("sent_updated"),
                    sentKeyword = it.getInt("sent_keyword"),
                )
            }
        }
    }.let { DailyStats(it.toMap()) }

    fun clear(conn: Connection) {
        conn.createStatement().use { it.executeUpdate("DELETE FROM daily_stats") }
    }

    fun deleteExcept(conn: Connection, boardIds: Set<String>) = conn.deleteRowsNotIn("daily_stats", boardIds)

    fun meta(conn: Connection, key: String): String? = conn.prepareStatement("SELECT value FROM meta WHERE key = ?").use { st ->
        st.setString(1, key)
        st.executeQuery().use { if (it.next()) it.getString(1) else null }
    }

    fun setMeta(conn: Connection, key: String, value: String) {
        conn.prepareStatement(
            "INSERT INTO meta (key, value) VALUES (?, ?) ON CONFLICT (key) DO UPDATE SET value = excluded.value",
        ).use { st ->
            st.bind(listOf(key, value))
            st.executeUpdate()
        }
    }

    private fun increment(conn: Connection, boardId: String, column: String, count: Int) {
        val sql =
            "INSERT INTO daily_stats (board_id, $column) VALUES (?, ?) " +
                "ON CONFLICT (board_id) DO UPDATE SET $column = $column + excluded.$column"
        conn.prepareStatement(sql).use { st ->
            st.bind(listOf(boardId, count))
            st.executeUpdate()
        }
    }
}
