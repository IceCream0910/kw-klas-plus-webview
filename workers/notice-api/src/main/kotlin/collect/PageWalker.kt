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
        excluded: Set<String> = emptySet(),
        stored: (ids: List<String>) -> Map<String, Notice>,
        fetchPage: suspend (page: Int) -> List<Notice>,
    ): List<Notice> {
        val collected = mutableListOf<Notice>()
        for (page in 1..board.maxPages) {
            val notices = fetchPage(page)
            if (notices.isEmpty()) break
            collected += notices
            if (!isBaseline && reachedKnown(board, notices.filterNot { it.isPinned }, excluded, stored)) break
        }
        return collected.mergeDuplicates()
    }

    // 수정일 순 게시판은 수정되어 위로 올라온 옛 글 아래에도 새 글이 있을 수 있어, 수정일까지 같은 아는 글에서만 멈춘다.
    private fun reachedKnown(
        board: Board,
        normal: List<Notice>,
        excluded: Set<String>,
        stored: (List<String>) -> Map<String, Notice>,
    ): Boolean {
        if (normal.isEmpty()) return false
        if (normal.any { it.id in excluded }) return true
        val known = stored(normal.map { it.id })
        return normal.any { notice ->
            val before = known[notice.id] ?: return@any false
            !board.isSortedByModified || before.modifiedAt == notice.modifiedAt
        }
    }
}
