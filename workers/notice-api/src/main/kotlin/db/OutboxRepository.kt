package db

import board.Notice
import board.NoticeEvent
import java.sql.Connection
import java.time.Instant

data class OutboxEntry(
    val id: Long,
    val boardId: String,
    val noticeId: String,
    val event: NoticeEvent,
    val keyword: String?,
    val createdAt: Instant,
    val attempts: Int,
    val lastError: String?,
    val notice: Notice?,
)

class OutboxRepository(private val notices: NoticeRepository = NoticeRepository()) {
    fun add(conn: Connection, boardId: String, noticeId: String, event: NoticeEvent, now: Instant, keyword: String? = null) {
        val sql = "INSERT INTO outbox (board_id, notice_id, event, keyword, created_at) VALUES (?, ?, ?, ?, ?) ON CONFLICT DO NOTHING"
        conn.prepareStatement(sql).use { st ->
            st.bind(listOf(boardId, noticeId, event.key, keyword.orEmpty(), now.epochSecond))
            st.executeUpdate()
        }
    }

    fun pending(conn: Connection): List<OutboxEntry> {
        val rows = conn.prepareStatement("SELECT * FROM outbox ORDER BY id").use { st ->
            st.executeQuery().use { rs ->
                rs.all {
                    OutboxEntry(
                        id = it.getLong("id"),
                        boardId = it.getString("board_id"),
                        noticeId = it.getString("notice_id"),
                        event = NoticeEvent.of(it.getString("event")),
                        keyword = it.getString("keyword").ifEmpty { null },
                        createdAt = Instant.ofEpochSecond(it.getLong("created_at")),
                        attempts = it.getInt("attempts"),
                        lastError = it.getString("last_error"),
                        notice = null,
                    )
                }
            }
        }
        val stored = rows.groupBy { it.boardId }.flatMap { (boardId, entries) ->
            notices.find(conn, boardId, entries.map { it.noticeId }.distinct()).values
        }.associateBy { it.notice.boardId to it.notice.id }
        return rows.map { it.copy(notice = stored[it.boardId to it.noticeId]?.notice) }
    }

    fun count(conn: Connection): Int = conn.createStatement().use { st ->
        st.executeQuery("SELECT count(*) FROM outbox").use {
            it.next()
            it.getInt(1)
        }
    }

    fun remove(conn: Connection, ids: List<Long>) {
        if (ids.isEmpty()) return
        conn.prepareStatement("DELETE FROM outbox WHERE id IN (${placeholders(ids.size)})").use { st ->
            st.bind(ids)
            st.executeUpdate()
        }
    }

    fun recordFailure(conn: Connection, ids: List<Long>, error: String) {
        if (ids.isEmpty()) return
        conn.prepareStatement(
            "UPDATE outbox SET attempts = attempts + 1, last_error = ? WHERE id IN (${placeholders(ids.size)})",
        ).use { st ->
            st.bind(listOf(error) + ids)
            st.executeUpdate()
        }
    }

    fun deleteExcept(conn: Connection, boardIds: Set<String>) = conn.deleteRowsNotIn("outbox", boardIds)
}
