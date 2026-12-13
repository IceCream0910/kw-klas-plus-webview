package detect

import board.Board

object Overlap {
    // 학과 게시판 상태는 같은 실행에서 이미 갱신된 것이어야 한다. 그래야 이번에 받은 학과 글도 함께 빠진다.
    fun excludeIds(board: Board, seenByBoard: Map<String, SeenIds?>, succeeded: Set<String>): Set<String>? {
        if (board.excludeIdsFrom.any { it !in succeeded }) return null
        return board.excludeIdsFrom.flatMapTo(mutableSetOf()) { seenByBoard[it]?.ids.orEmpty() }
    }
}
