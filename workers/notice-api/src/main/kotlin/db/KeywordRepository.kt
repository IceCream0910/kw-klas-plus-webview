package db

import java.sql.Connection
import java.time.Instant

enum class KeywordRegistration { REGISTERED, REFRESHED, LIMIT_REACHED }

class KeywordRepository {
    fun register(conn: Connection, keyword: String, now: Instant, limit: Int): KeywordRegistration {
        val refreshed = conn.prepareStatement("UPDATE keywords SET last_registered_at = ? WHERE keyword = ?").use { st ->
            st.bind(listOf(now.epochSecond, keyword))
            st.executeUpdate()
        }
        if (refreshed > 0) return KeywordRegistration.REFRESHED
        if (count(conn) >= limit) return KeywordRegistration.LIMIT_REACHED
        conn.prepareStatement("INSERT INTO keywords (keyword, last_registered_at) VALUES (?, ?)").use { st ->
            st.bind(listOf(keyword, now.epochSecond))
            st.executeUpdate()
        }
        return KeywordRegistration.REGISTERED
    }

    fun all(conn: Connection): List<String> = conn.prepareStatement("SELECT keyword FROM keywords ORDER BY keyword").use { st ->
        st.executeQuery().use { rs -> rs.all { it.getString(1) } }
    }

    fun count(conn: Connection): Int = conn.createStatement().use { st ->
        st.executeQuery("SELECT count(*) FROM keywords").use {
            it.next()
            it.getInt(1)
        }
    }

    fun purge(conn: Connection, registeredBefore: Instant): Int =
        conn.prepareStatement("DELETE FROM keywords WHERE last_registered_at < ?").use { st ->
            st.bind(listOf(registeredBefore.epochSecond))
            st.executeUpdate()
        }
}
