package collect

import board.BoardConfig
import board.pageUrl
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class BackfillTest {
    private val config = BoardConfig.load(File("config/boards.json").readText())
    private val kw = config.board("kw")
    private val ee = config.board("ee")

    private fun urls(steps: List<Backfill.Step>, board: board.Board) = steps.map { board.pageUrl(it.page, it.category) }

    @Test
    fun `전체 공지는 카테고리마다 1~5페이지를 읽는다`() {
        val steps = Backfill.steps(kw)
        assertEquals(kw.categories.size * 5, steps.size)
        assertEquals("https://www.kw.ac.kr/ko/life/notice.jsp?srCategoryId=0", urls(steps, kw).first())
        assertEquals("https://www.kw.ac.kr/ko/life/notice.jsp?tpage=5&srCategoryId=10", urls(steps, kw).last())
    }

    @Test
    fun `작성 순 게시판은 증분 수집이 읽지 않은 4~5페이지만 읽고, 페이지 없는 게시판은 읽지 않는다`() {
        assertEquals(listOf(4, 5), Backfill.steps(ee).map { it.page })
        assertEquals(emptyList(), Backfill.steps(config.board("kwuarch")))
        assertEquals(emptyList(), Backfill.steps(config.board("kwmedia")))
    }

    @Test
    fun `커서로 이어서 하고 끝나면 DONE이다`() {
        val first = Backfill.next(ee, cursor = null)!!
        assertEquals(4, first.page)
        val second = Backfill.next(ee, Backfill.after(ee, first, empty = false))!!
        assertEquals(5, second.page)
        assertEquals(Backfill.DONE, Backfill.after(ee, second, empty = false))
        assertNull(Backfill.next(ee, Backfill.DONE))
        assertEquals(Backfill.DONE, Backfill.cursorWhenEmpty(config.board("kwuarch")))
    }

    @Test
    fun `빈 페이지가 나오면 그 카테고리의 남은 페이지를 건너뛴다`() {
        val academic = Backfill.steps(kw).first { it.category?.name == "학사" && it.page == 2 }
        val next = Backfill.next(kw, Backfill.after(kw, academic, empty = true))!!
        assertEquals(1, next.page)
        assertEquals(academic.category!!.srCategoryId + 1, next.category!!.srCategoryId)
        assertEquals(Backfill.DONE, Backfill.after(ee, Backfill.steps(ee).first(), empty = true))
    }

    @Test
    fun `모르는 커서는 처음부터 다시 한다`() {
        assertEquals(Backfill.steps(kw).first(), Backfill.next(kw, "99:1"))
    }
}
