package collect

import board.BACKFILL_PAGES
import board.Board
import board.BoardType
import board.KwCategory
import board.isSinglePage
import board.maxPages

// 목록 API에 충분한 글을 채우려고 기준선 뒤 한 번 더 깊게 읽는다. 커서는 다음에 읽을 단계의 key다.
object Backfill {
    const val DONE = "done"

    data class Step(val category: KwCategory?, val page: Int) {
        val key: String get() = "${category?.srCategoryId ?: "-"}:$page"
    }

    fun steps(board: Board): List<Step> = when {
        board.isSinglePage -> emptyList()
        board.type == BoardType.KW_MAIN -> board.categories.flatMap { category -> (1..BACKFILL_PAGES).map { Step(category, it) } }
        else -> (board.maxPages + 1..BACKFILL_PAGES).map { Step(null, it) }
    }

    fun cursorWhenEmpty(board: Board): String? = if (steps(board).isEmpty()) DONE else null

    fun next(board: Board, cursor: String?): Step? {
        if (cursor == DONE) return null
        val steps = steps(board)
        return steps.firstOrNull { it.key == cursor } ?: steps.firstOrNull()
    }

    fun after(board: Board, step: Step, empty: Boolean): String {
        val rest = steps(board).dropWhile { it != step }.drop(1)
        val next = if (empty) rest.firstOrNull { it.category != step.category } else rest.firstOrNull()
        return next?.key ?: DONE
    }
}
