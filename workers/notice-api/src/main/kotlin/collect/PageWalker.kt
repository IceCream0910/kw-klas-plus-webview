package collect

import board.Board
import board.Notice
import board.isSortedByModified
import board.maxPages
import board.mergeDuplicates

class PageWalker {
    suspend fun collect(
        board: Board,
        isBaseline: Boolean,
        seenElsewhere: Set<String> = emptySet(),
        stored: (ids: List<String>) -> Map<String, Notice>,
        fetchPage: suspend (page: Int) -> List<Notice>,
    ): List<Notice> {
        val collected = mutableListOf<Notice>()
        for (page in 1..board.maxPages) {
            val notices = fetchPage(page)
            if (notices.isEmpty()) break
            collected += notices
            if (!isBaseline && reachedKnown(board, notices.filterNot { it.isPinned }, seenElsewhere, stored)) break
        }
        return collected.mergeDuplicates()
    }

    // 수정일 순 게시판은 수정일이 날짜 단위라 같은 날짜 안의 순서를 믿을 수 없다.
    // 그래서 페이지의 일반 글이 모두 수정일까지 같은 아는 글일 때만 멈춘다.
    private fun reachedKnown(
        board: Board,
        normal: List<Notice>,
        seenElsewhere: Set<String>,
        stored: (List<String>) -> Map<String, Notice>,
    ): Boolean {
        if (normal.isEmpty()) return false
        if (normal.any { it.id in seenElsewhere }) return true
        val known = stored(normal.map { it.id })
        if (!board.isSortedByModified) return normal.any { it.id in known }
        return normal.all { notice -> known[notice.id]?.modifiedAt?.let { it == notice.modifiedAt } ?: false }
    }
}
