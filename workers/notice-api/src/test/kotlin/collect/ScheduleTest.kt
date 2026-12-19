package collect

import board.BoardConfig
import db.BoardState
import java.io.File
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals

class ScheduleTest {
    private val all = BoardConfig.load(File("config/boards.json").readText())
    private val boards = all.boards.filter { it.boardId in setOf("aicon", "kw", "ce", "cs", "ic", "cni", "law") }
    private val now = Instant.parse("2026-12-16T03:00:00Z")
    private val later = now.plusSeconds(600)

    private fun due(states: Map<String, BoardState>) = Schedule.due(boards, states, now).map { it.boardId }

    private fun state(id: String, next: Instant?, failures: Int = 0) =
        id to BoardState(id, consecutiveFailures = failures, nextPollAt = next)

    @Test
    fun `처음에는 모든 게시판을 전체 공지, 학과, 단과대 순으로, 같은 종류는 설정 순서로 조회한다`() {
        assertEquals(listOf("kw", "cni", "ce", "cs", "ic", "law", "aicon"), due(emptyMap()))
    }

    @Test
    fun `다음 조회 시각이 된 게시판만 조회한다`() {
        val states = boards.associate { state(it.boardId, later) } + state("kw", now) + state("law", now.minusSeconds(60))
        assertEquals(listOf("kw", "law"), due(states))
    }

    @Test
    fun `aicon을 조회할 때는 시각이 되지 않은 학과 게시판 4곳도 먼저 함께 조회한다`() {
        val states = boards.associate { state(it.boardId, later) } + state("aicon", now)
        assertEquals(listOf("cni", "ce", "cs", "ic", "aicon"), due(states))
    }

    @Test
    fun `backoff 중인 학과 게시판은 aicon 때문에 앞당겨 조회하지 않는다`() {
        val states = boards.associate { state(it.boardId, later) } + state("aicon", now) + state("cs", later, failures = 2)
        assertEquals(listOf("cni", "ce", "ic", "aicon"), due(states))
    }
}
