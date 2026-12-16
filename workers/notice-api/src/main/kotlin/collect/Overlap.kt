package collect

import board.Board

object Overlap {
    // 학과 게시판 글은 같은 실행에서 이미 저장된 것이어야 한다. 그래야 이번에 받은 학과 글도 함께 빠진다.
    fun excludeIds(board: Board, succeeded: Set<String>, idsOf: (Set<String>) -> Set<String>): Set<String>? {
        if (board.excludeIdsFrom.isEmpty()) return emptySet()
        if (board.excludeIdsFrom.any { it !in succeeded }) return null
        return idsOf(board.excludeIdsFrom.toSet())
    }
}
