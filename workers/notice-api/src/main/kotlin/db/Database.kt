package db

import java.nio.file.Files
import java.nio.file.Path
import java.sql.Connection
import java.sql.DriverManager

class Database private constructor(private val url: String) {
    private val writeLock = Any()

    fun <T> read(block: (Connection) -> T): T = connect().use(block)

    // 쓰기는 수집 루프 하나만 하지만, 같은 프로세스 안에서 겹치지 않도록 한 번에 하나씩만 연다.
    fun <T> transaction(block: (Connection) -> T): T = synchronized(writeLock) {
        connect().use { conn ->
            conn.autoCommit = false
            try {
                block(conn).also { conn.commit() }
            } catch (e: Throwable) {
                conn.rollback()
                throw e
            }
        }
    }

    private fun connect(): Connection = DriverManager.getConnection(url).also { conn ->
        conn.createStatement().use {
            it.execute("PRAGMA busy_timeout = 5000")
            it.execute("PRAGMA foreign_keys = ON")
        }
    }

    private fun migrate() {
        transaction { conn ->
            val current = conn.createStatement().use { st ->
                st.executeQuery("PRAGMA user_version").use {
                    it.next()
                    it.getInt(1)
                }
            }
            check(current <= SCHEMA_VERSION) { "DB 스키마 버전($current)이 이 버전이 아는 최신($SCHEMA_VERSION)보다 높습니다" }
            Migrations.all.drop(current).forEachIndexed { index, statements ->
                conn.createStatement().use { st ->
                    statements.forEach(st::execute)
                    st.execute("PRAGMA user_version = ${current + index + 1}")
                }
            }
        }
    }

    companion object {
        val SCHEMA_VERSION: Int get() = Migrations.all.size

        fun open(path: Path): Database {
            path.toAbsolutePath().parent?.let(Files::createDirectories)
            val db = Database("jdbc:sqlite:${path.toAbsolutePath()}")
            db.connect().use { conn -> conn.createStatement().use { it.execute("PRAGMA journal_mode = WAL") } }
            db.migrate()
            return db
        }
    }
}
