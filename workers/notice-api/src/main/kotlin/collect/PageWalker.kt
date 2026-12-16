package collect

import board.Board
import board.Notice
import board.maxPages
import board.mergeDuplicates

class PageWalker {
    suspend fun collect(
        board: Board,
        isBaseline: Boolean,
        known: (ids: List<String>) -> Set<String>,
        fetchPage: suspend (page: Int) -> List<Notice>,
    ): List<Notice> {
        val collected = mutableListOf<Notice>()
        for (page in 1..board.maxPages) {
            val notices = fetchPage(page)
            if (notices.isEmpty()) break
            collected += notices
            if (isBaseline) continue
            val normal = notices.filterNot { it.isPinned }.map { it.id }
            if (normal.isNotEmpty() && known(normal).isNotEmpty()) break
        }
        return collected.mergeDuplicates()
    }
}
