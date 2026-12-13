package detect

import board.Board
import board.Notice
import board.maxPages
import board.mergeDuplicates

class PageWalker {
    suspend fun collect(board: Board, seen: SeenIds?, fetchPage: suspend (page: Int) -> List<Notice>): List<Notice> {
        val baseline = seen == null || seen.isEmpty()
        val collected = mutableListOf<Notice>()
        for (page in 1..board.maxPages) {
            val notices = fetchPage(page)
            if (notices.isEmpty()) break
            collected += notices
            if (!baseline && notices.any { !it.isPinned && it.id in seen!! }) break
        }
        return collected.mergeDuplicates()
    }
}
