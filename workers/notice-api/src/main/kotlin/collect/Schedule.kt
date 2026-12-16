package collect

import board.Board
import board.BoardKind
import db.BoardState
import java.time.Instant

object Schedule {
    private val order = listOf(BoardKind.MAIN, BoardKind.DEPARTMENT, BoardKind.COLLEGE)

    // aicon이 학과 글을 거르려면 같은 실행에서 학과 게시판을 먼저 조회해야 해서, 시각이 안 된 학과 게시판도 함께 조회한다.
    fun due(boards: List<Board>, states: Map<String, BoardState>, now: Instant): List<Board> {
        fun isDue(board: Board) = states[board.boardId]?.nextPollAt?.let { !now.isBefore(it) } ?: true
        fun inBackoff(board: Board) = states[board.boardId]?.let { it.consecutiveFailures > 0 && !isDue(board) } ?: false

        val due = boards.filter(::isDue).toMutableSet()
        boards.filter { it in due }.forEach { board ->
            board.excludeIdsFrom.mapNotNull { id -> boards.firstOrNull { it.boardId == id } }
                .filterNot(::inBackoff)
                .forEach(due::add)
        }
        return ordered(boards.filter { it in due })
    }

    fun ordered(boards: List<Board>): List<Board> = boards.sortedBy { order.indexOf(it.kind) }
}
