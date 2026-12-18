package db

import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class DatabaseTest {
    private val dir = Files.createTempDirectory("notice-db-test")
    private val path = dir.resolve("notice.db")

    private fun Database.scalar(sql: String): String = read { conn ->
        conn.createStatement().use {
            it.executeQuery(sql).use { rs ->
                rs.next()
                rs.getString(1)
            }
        }
    }

    @Test
    fun `처음 열면 WAL 모드로 최신 스키마까지 마이그레이션한다`() {
        val db = Database.open(path)
        assertEquals("wal", db.scalar("PRAGMA journal_mode"))
        assertEquals(Database.SCHEMA_VERSION.toString(), db.scalar("PRAGMA user_version"))
        val tables = db.read { conn ->
            conn.createStatement().use { st ->
                st.executeQuery("SELECT name FROM sqlite_master WHERE type = 'table' ORDER BY name").use { rs ->
                    buildList { while (rs.next()) add(rs.getString(1)) }
                }
            }
        }
        assertEquals(
            listOf("boards", "daily_stats", "keywords", "meta", "notices", "outbox"),
            tables.filterNot {
                it.startsWith("sqlite_")
            },
        )
    }

    @Test
    fun `다시 열어도 데이터를 지우지 않는다`() {
        Database.open(path).transaction { it.createStatement().use { st -> st.execute("INSERT INTO meta(key, value) VALUES ('k', 'v')") } }
        assertEquals("v", Database.open(path).scalar("SELECT value FROM meta WHERE key = 'k'"))
    }

    @Test
    fun `트랜잭션 안에서 예외가 나면 되돌린다`() {
        val db = Database.open(path)
        assertFailsWith<IllegalStateException> {
            db.transaction { conn ->
                conn.createStatement().use { it.execute("INSERT INTO meta(key, value) VALUES ('k', 'v')") }
                error("실패")
            }
        }
        assertEquals("0", db.scalar("SELECT count(*) FROM meta"))
    }

    @Test
    fun `대기열은 같은 글·이벤트도 키워드마다 한 줄씩 둔다`() {
        val db = Database.open(path)
        db.transaction { conn ->
            conn.createStatement().use { st ->
                st.execute("INSERT INTO outbox (board_id, notice_id, event, created_at) VALUES ('ce', '1', 'new', 0)")
                st.execute("INSERT INTO outbox (board_id, notice_id, event, created_at, keyword) VALUES ('ce', '1', 'new', 0, '수강신청')")
            }
        }
        assertEquals("2", db.scalar("SELECT count(*) FROM outbox"))
        assertEquals("1", Database.SCHEMA_VERSION.toString())
    }

    @Test
    fun `코드보다 새 스키마의 DB는 열지 않는다`() {
        Database.open(path).transaction {
            it.createStatement().use { st -> st.execute("PRAGMA user_version = ${Database.SCHEMA_VERSION + 1}") }
        }
        assertFailsWith<IllegalStateException> { Database.open(path) }
    }
}
