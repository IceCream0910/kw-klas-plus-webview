package db

import board.Notice
import java.sql.Connection
import java.sql.PreparedStatement
import java.sql.ResultSet
import java.sql.Types
import java.time.Instant
import java.time.LocalDate
import java.util.Base64

data class StoredNotice(val notice: Notice, val firstSeenAt: Instant, val lastSeenAt: Instant)

data class NoticeQuery(
    val boards: Set<String>,
    val categories: Set<String>? = null,
    val text: String? = null,
    val pinnedFirst: Boolean = false,
    val cursor: Cursor? = null,
    val limit: Int = 20,
)

data class ProvidedFields(val author: Boolean, val modifiedAt: Boolean, val hasAttachment: Boolean, val views: Boolean) {
    companion object {
        val NONE = ProvidedFields(author = false, modifiedAt = false, hasAttachment = false, views = false)
    }
}

data class NoticePage(val items: List<StoredNotice>, val next: Cursor?)

data class Cursor(val pinned: Int, val sortDate: String, val postedAt: String, val boardId: String, val noticeId: String) {
    fun encode(): String = Base64.getUrlEncoder().withoutPadding().encodeToString(
        listOf(pinned, sortDate, postedAt, boardId, noticeId).joinToString(SEPARATOR).toByteArray(),
    )

    companion object {
        private const val SEPARATOR = "\u001f"

        fun decode(text: String): Cursor? {
            val parts = runCatching { String(Base64.getUrlDecoder().decode(text)).split(SEPARATOR) }.getOrNull() ?: return null
            if (parts.size != 5) return null
            val pinned = parts[0].toIntOrNull()?.takeIf { it == 0 || it == 1 } ?: return null
            return Cursor(pinned, parts[1], parts[2], parts[3], parts[4])
        }
    }
}

class NoticeRepository {
    fun find(conn: Connection, boardId: String, ids: Collection<String>): Map<String, StoredNotice> {
        if (ids.isEmpty()) return emptyMap()
        val sql = "SELECT * FROM notices WHERE board_id = ? AND notice_id IN (${placeholders(ids.size)})"
        return conn.prepareStatement(sql).use { st ->
            st.bind(listOf(boardId) + ids)
            st.executeQuery().use { rs -> rs.all { it.toStored() } }.associateBy { it.notice.id }
        }
    }

    fun upsert(conn: Connection, notices: List<Notice>, now: Instant) {
        if (notices.isEmpty()) return
        val sql = """
            INSERT INTO notices (board_id, notice_id, title, url, category, author, posted_at, modified_at,
                                 has_attachment, views, is_pinned, first_seen_at, last_seen_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT (board_id, notice_id) DO UPDATE SET
                title = excluded.title, url = excluded.url, category = excluded.category, author = excluded.author,
                posted_at = excluded.posted_at, modified_at = excluded.modified_at, has_attachment = excluded.has_attachment,
                views = excluded.views, is_pinned = excluded.is_pinned, last_seen_at = excluded.last_seen_at
        """
        conn.prepareStatement(sql).use { st ->
            notices.forEach { n ->
                st.bind(
                    listOf(
                        n.boardId, n.id, n.title, n.url, n.category, n.author, n.postedAt.toString(), n.modifiedAt?.toString(),
                        n.hasAttachment, n.views, n.isPinned, now.epochSecond, now.epochSecond,
                    ),
                )
                st.addBatch()
            }
            st.executeBatch()
        }
    }

    // 고정이 풀린 옛 글은 증분 수집이 읽는 앞쪽 페이지에 다시 나오지 않아 upsert로는 고정 표시가 내려가지 않는다.
    fun unpinExcept(conn: Connection, boardId: String, pinnedIds: Set<String>) {
        val keep = if (pinnedIds.isEmpty()) "" else " AND notice_id NOT IN (${placeholders(pinnedIds.size)})"
        conn.prepareStatement("UPDATE notices SET is_pinned = 0 WHERE board_id = ? AND is_pinned = 1$keep").use { st ->
            st.bind(listOf(boardId) + pinnedIds)
            st.executeUpdate()
        }
    }

    fun ids(conn: Connection, boardIds: Set<String>, firstSeenAtMost: Instant? = null): Set<String> {
        if (boardIds.isEmpty()) return emptySet()
        val seen = if (firstSeenAtMost == null) "" else " AND first_seen_at <= ?"
        return conn.prepareStatement("SELECT notice_id FROM notices WHERE board_id IN (${placeholders(boardIds.size)})$seen").use { st ->
            st.bind(boardIds.toList() + listOfNotNull(firstSeenAtMost?.epochSecond))
            st.executeQuery().use { rs -> rs.all { it.getString(1) } }.toSet()
        }
    }

    fun hasAny(conn: Connection, boardId: String): Boolean =
        conn.prepareStatement("SELECT 1 FROM notices WHERE board_id = ? LIMIT 1").use { st ->
            st.setString(1, boardId)
            st.executeQuery().use { it.next() }
        }

    fun query(conn: Connection, query: NoticeQuery): NoticePage {
        if (query.boards.isEmpty() || query.categories?.isEmpty() == true) return NoticePage(emptyList(), null)
        val pinned = if (query.pinnedFirst) "is_pinned" else "0"
        val where = mutableListOf("board_id IN (${placeholders(query.boards.size)})")
        val args = mutableListOf<Any?>()
        args.addAll(query.boards)
        query.categories?.let {
            where += "category IN (${placeholders(it.size)})"
            args.addAll(it)
        }
        query.text?.let {
            where += "(title LIKE ? ESCAPE '\\' OR coalesce(author, '') LIKE ? ESCAPE '\\')"
            val pattern = "%${escapeLike(it)}%"
            args.addAll(listOf(pattern, pattern))
        }
        query.cursor?.let {
            where += "($pinned, sort_date, posted_at, board_id, notice_id) < (?, ?, ?, ?, ?)"
            args.addAll(listOf(it.pinned, it.sortDate, it.postedAt, it.boardId, it.noticeId))
        }
        val sql = """
            SELECT *, $pinned AS pin_key FROM notices
            WHERE ${where.joinToString(" AND ")}
            ORDER BY pin_key DESC, sort_date DESC, posted_at DESC, board_id DESC, notice_id DESC
            LIMIT ?
        """
        args.add(query.limit + 1)
        val rows = conn.prepareStatement(sql).use { st ->
            st.bind(args)
            st.executeQuery().use { rs -> rs.all { it.toStored() to it.cursor() } }
        }
        val page = rows.take(query.limit)
        return NoticePage(page.map { it.first }, if (rows.size > query.limit) page.last().second else null)
    }

    fun providedFields(conn: Connection): Map<String, ProvidedFields> {
        val sql = """
            SELECT board_id, max(author IS NOT NULL), max(modified_at IS NOT NULL), max(has_attachment IS NOT NULL), max(views IS NOT NULL)
            FROM notices GROUP BY board_id
        """
        return conn.prepareStatement(sql).use { st ->
            st.executeQuery().use { rs ->
                rs.all { it.getString(1) to ProvidedFields(it.getInt(2) == 1, it.getInt(3) == 1, it.getInt(4) == 1, it.getInt(5) == 1) }
            }
        }.toMap()
    }

    fun purge(conn: Connection, seenBefore: Instant, postedBefore: LocalDate): Int {
        val removed = conn.prepareStatement("DELETE FROM notices WHERE last_seen_at < ? AND posted_at < ?").use { st ->
            st.bind(listOf(seenBefore.epochSecond, postedBefore.toString()))
            st.executeUpdate()
        }
        conn.createStatement().use {
            it.executeUpdate(
                "DELETE FROM outbox WHERE NOT EXISTS (SELECT 1 FROM notices n WHERE n.board_id = outbox.board_id AND n.notice_id = outbox.notice_id)",
            )
        }
        return removed
    }

    private fun escapeLike(text: String) = text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")

    private fun ResultSet.toStored() = StoredNotice(
        notice = Notice(
            boardId = getString("board_id"),
            id = getString("notice_id"),
            title = getString("title"),
            url = getString("url"),
            postedAt = LocalDate.parse(getString("posted_at")),
            isPinned = getInt("is_pinned") == 1,
            category = getString("category"),
            author = getString("author"),
            modifiedAt = getString("modified_at")?.let(LocalDate::parse),
            hasAttachment = getObject("has_attachment")?.let { getInt("has_attachment") == 1 },
            views = getObject("views")?.let { getInt("views") },
        ),
        firstSeenAt = Instant.ofEpochSecond(getLong("first_seen_at")),
        lastSeenAt = Instant.ofEpochSecond(getLong("last_seen_at")),
    )

    private fun ResultSet.cursor() =
        Cursor(getInt("pin_key"), getString("sort_date"), getString("posted_at"), getString("board_id"), getString("notice_id"))
}

internal fun placeholders(count: Int) = List(count) { "?" }.joinToString(", ")

internal fun PreparedStatement.bind(values: List<Any?>) {
    values.forEachIndexed { index, value ->
        val position = index + 1
        when (value) {
            null -> setNull(position, Types.NULL)
            is String -> setString(position, value)
            is Int -> setInt(position, value)
            is Long -> setLong(position, value)
            is Boolean -> setInt(position, if (value) 1 else 0)
            else -> error("바인딩할 수 없는 값: ${value::class.simpleName}")
        }
    }
}

internal fun <T> ResultSet.all(map: (ResultSet) -> T): List<T> = buildList { while (next()) add(map(this@all)) }
