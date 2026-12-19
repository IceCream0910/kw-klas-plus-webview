package db

import board.Notice
import board.NoticeEvent
import java.time.Instant
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class StateRepositoriesTest {
    private val db = tempDatabase()
    private val boards = BoardStateRepository()
    private val outbox = OutboxRepository()
    private val stats = StatsRepository()
    private val notices = NoticeRepository()
    private val t0 = Instant.parse("2026-12-16T00:00:00Z")

    private fun notice(boardId: String, id: String) =
        Notice(boardId, id, "글 $id", "https://$boardId.kw.ac.kr/$id", LocalDate.of(2026, 12, 16), isPinned = false)

    @Test
    fun `게시판 수집 상태를 저장하고 다시 읽는다`() {
        assertNull(db.read { boards.get(it, "ce") })
        val state = BoardState(
            boardId = "ce",
            consecutiveFailures = 2,
            failureAlerted = true,
            baselineAt = t0.minusSeconds(3600),
            lastSuccessAt = t0.minusSeconds(60),
            nextPollAt = t0.plusSeconds(3600),
            backfillCursor = "3",
        )
        db.transaction { boards.save(it, state) }
        assertEquals(state, db.read { boards.get(it, "ce") })
        db.transaction { boards.save(it, state.copy(consecutiveFailures = 0, nextPollAt = null)) }
        assertEquals(mapOf("ce" to state.copy(consecutiveFailures = 0, nextPollAt = null)), db.read { boards.all(it) })
    }

    @Test
    fun `설정에서 뺀 게시판의 수집 상태, 대기열, 통계를 지운다`() {
        db.transaction { conn ->
            listOf("ce", "sports").forEach {
                boards.save(conn, BoardState(it))
                notices.upsert(conn, listOf(notice(it, "1")), t0)
                outbox.add(conn, it, "1", NoticeEvent.NEW, t0)
                stats.recordSuccess(conn, it)
            }
        }
        db.transaction { conn ->
            setOf("ce").let { keep ->
                boards.deleteExcept(conn, keep)
                outbox.deleteExcept(conn, keep)
                stats.deleteExcept(conn, keep)
            }
        }
        assertEquals(setOf("ce"), db.read { boards.all(it).keys })
        assertEquals(listOf("ce"), db.read { outbox.pending(it).map { e -> e.boardId } })
        assertEquals(setOf("ce"), db.read { stats.snapshot(it).boards.keys })
        assertEquals(setOf("1"), db.read { notices.ids(it, setOf("sports")) })
    }

    @Test
    fun `같은 글의 같은 이벤트는 대기열에 한 번만 넣는다`() {
        db.transaction { conn ->
            notices.upsert(conn, listOf(notice("kw", "1"), notice("kw", "2")), t0)
            outbox.add(conn, "kw", "1", NoticeEvent.NEW, t0)
            outbox.add(conn, "kw", "1", NoticeEvent.NEW, t0.plusSeconds(60))
            outbox.add(conn, "kw", "1", NoticeEvent.UPDATED, t0.plusSeconds(60))
            outbox.add(conn, "kw", "2", NoticeEvent.NEW, t0.plusSeconds(120))
        }
        val pending = db.read { outbox.pending(it) }
        assertEquals(
            listOf("1" to NoticeEvent.NEW, "1" to NoticeEvent.UPDATED, "2" to NoticeEvent.NEW),
            pending.map {
                it.noticeId to
                    it.event
            },
        )
        assertEquals("글 1", pending.first().notice?.title)
        assertEquals(t0, pending.first().createdAt)
        assertEquals(3, db.read { outbox.count(it) })
    }

    @Test
    fun `같은 글의 키워드 발송은 키워드마다 대기열에 한 번씩 넣는다`() {
        db.transaction { conn ->
            notices.upsert(conn, listOf(notice("kw", "1")), t0)
            outbox.add(conn, "kw", "1", NoticeEvent.NEW, t0)
            outbox.add(conn, "kw", "1", NoticeEvent.NEW, t0, keyword = "수강신청")
            outbox.add(conn, "kw", "1", NoticeEvent.NEW, t0, keyword = "수강신청")
            outbox.add(conn, "kw", "1", NoticeEvent.NEW, t0, keyword = "학사")
        }
        assertEquals(listOf(null, "수강신청", "학사"), db.read { outbox.pending(it) }.map { it.keyword })
    }

    @Test
    fun `키워드 발송은 새 글·수정과 따로 센다`() {
        db.transaction { conn ->
            stats.recordSent(conn, "kw", NoticeEvent.NEW, 2)
            stats.recordKeywordSent(conn, "kw", 3)
        }
        val snapshot = db.read { stats.snapshot(it) }
        assertEquals(2, snapshot.sentNew)
        assertEquals(3, snapshot.sentKeyword)
    }

    @Test
    fun `보낸 항목을 지우고 실패한 항목은 시도 횟수와 오류를 남긴다`() {
        db.transaction { conn ->
            notices.upsert(conn, listOf(notice("kw", "1"), notice("kw", "2")), t0)
            outbox.add(conn, "kw", "1", NoticeEvent.NEW, t0)
            outbox.add(conn, "kw", "2", NoticeEvent.NEW, t0)
        }
        val (first, second) = db.read { outbox.pending(it) }
        db.transaction { conn ->
            outbox.remove(conn, listOf(first.id))
            outbox.recordFailure(conn, listOf(second.id), "UNAVAILABLE")
        }
        val left = db.read { outbox.pending(it) }.single()
        assertEquals("2", left.noticeId)
        assertEquals(1, left.attempts)
        assertEquals("UNAVAILABLE", left.lastError)
    }

    @Test
    fun `대기열 항목의 글이 지워졌으면 notice가 null이다`() {
        db.transaction { outbox.add(it, "kw", "없는 글", NoticeEvent.NEW, t0) }
        assertNull(db.read { outbox.pending(it) }.single().notice)
    }

    @Test
    fun `하루 통계를 게시판별로 쌓고 비운다`() {
        db.transaction { conn ->
            stats.recordSuccess(conn, "ce")
            stats.recordSuccess(conn, "ce")
            stats.recordFailure(conn, "ce")
            stats.recordFailure(conn, "cs")
            stats.recordSent(conn, "ce", NoticeEvent.NEW, 3)
            stats.recordSent(conn, "kw", NoticeEvent.UPDATED, 1)
        }
        val snapshot = db.read { stats.snapshot(it) }
        assertEquals(BoardStats(successes = 2, failures = 1, sentNew = 3), snapshot.boards["ce"])
        assertEquals(BoardStats(failures = 1), snapshot.boards["cs"])
        assertEquals(3, snapshot.sentNew)
        assertEquals(1, snapshot.sentUpdated)
        db.transaction { stats.clear(it) }
        assertEquals(DailyStats(), db.read { stats.snapshot(it) })
    }

    @Test
    fun `메타 값을 저장한다`() {
        assertNull(db.read { stats.meta(it, "last_summary_date") })
        db.transaction { stats.setMeta(it, "last_summary_date", "2026-12-16") }
        db.transaction { stats.setMeta(it, "last_summary_date", "2026-12-17") }
        assertEquals("2026-12-17", db.read { stats.meta(it, "last_summary_date") })
    }
}
