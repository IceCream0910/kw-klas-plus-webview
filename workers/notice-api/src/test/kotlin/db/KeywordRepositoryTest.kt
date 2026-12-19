package db

import java.time.Duration
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals

class KeywordRepositoryTest {
    private val db = tempDatabase()
    private val keywords = KeywordRepository()
    private val t0 = Instant.parse("2026-12-17T00:00:00Z")

    @Test
    fun `새 키워드를 등록하고 같은 키워드는 등록 시각만 갱신한다`() {
        assertEquals(KeywordRegistration.REGISTERED, db.transaction { keywords.register(it, "수강신청", t0, limit = 10) })
        assertEquals(KeywordRegistration.REFRESHED, db.transaction { keywords.register(it, "수강신청", t0.plusSeconds(60), limit = 10) })
        assertEquals(listOf("수강신청"), db.read { keywords.all(it) })
        assertEquals(1, db.read { keywords.count(it) })
    }

    @Test
    fun `상한에 닿으면 새 키워드는 거부하지만 이미 있는 키워드는 갱신한다`() {
        db.transaction { keywords.register(it, "수강신청", t0, limit = 1) }
        assertEquals(KeywordRegistration.LIMIT_REACHED, db.transaction { keywords.register(it, "장학", t0, limit = 1) })
        assertEquals(KeywordRegistration.REFRESHED, db.transaction { keywords.register(it, "수강신청", t0, limit = 1) })
        assertEquals(listOf("수강신청"), db.read { keywords.all(it) })
    }

    @Test
    fun `오래 다시 등록되지 않은 키워드를 지운다`() {
        db.transaction { conn ->
            keywords.register(conn, "수강신청", t0.minus(Duration.ofDays(400)), limit = 10)
            keywords.register(conn, "장학", t0.minus(Duration.ofDays(10)), limit = 10)
        }
        assertEquals(1, db.transaction { keywords.purge(it, registeredBefore = t0.minus(Duration.ofDays(365))) })
        assertEquals(listOf("장학"), db.read { keywords.all(it) })
    }
}
