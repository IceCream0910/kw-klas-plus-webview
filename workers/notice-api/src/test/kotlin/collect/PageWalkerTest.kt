package collect

import board.BoardType
import board.Notice
import board.testBoard
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

class PageWalkerTest {
    private val board = testBoard("ee", BoardType.TYPE_A, "https://ee.kw.ac.kr/")
    private val walker = PageWalker()

    private fun n(id: String, pinned: Boolean = false) =
        Notice("ee", id, id, "https://ee.kw.ac.kr/$id", LocalDate.of(2026, 12, 13), pinned)

    private fun seen(vararg ids: String) = ids.toSet()

    private fun walk(pages: Map<Int, List<Notice>>, seen: Set<String>?, target: board.Board = board): Pair<List<String>, List<Int>> {
        val requested = mutableListOf<Int>()
        val lookups = mutableListOf<List<String>>()
        val notices = runBlocking {
            walker.collect(target, isBaseline = seen == null, known = { ids -> lookups += ids; ids.filter { it in seen.orEmpty() }.toSet() }) { page ->
                requested += page
                pages[page].orEmpty()
            }
        }
        if (seen == null) assertEquals(emptyList(), lookups)
        return notices.map { it.id } to requested
    }

    private val pages = mapOf(
        1 to listOf(n("p1", pinned = true), n("10"), n("9")),
        2 to listOf(n("p1", pinned = true), n("8"), n("7")),
        3 to listOf(n("p1", pinned = true), n("6"), n("5")),
    )

    @Test
    fun `이미 본 일반 글이 나오면 그 페이지에서 멈춘다`() {
        val (ids, requested) = walk(pages, seen("p1", "9"))
        assertEquals(listOf(1), requested)
        assertEquals(listOf("p1", "10", "9"), ids)
    }

    @Test
    fun `이미 본 고정 공지만으로는 멈추지 않는다`() {
        val (ids, requested) = walk(pages, seen("p1", "7"))
        assertEquals(listOf(1, 2), requested)
        assertEquals(listOf("p1", "10", "9", "8", "7"), ids)
    }

    @Test
    fun `이미 본 글이 없어도 최대 3페이지까지만 읽는다`() {
        val (ids, requested) = walk(pages, seen("other"))
        assertEquals(listOf(1, 2, 3), requested)
        assertEquals(1, ids.count { it == "p1" })
    }

    @Test
    fun `기준선을 잡을 때는 3페이지를 모두 읽는다`() {
        assertEquals(listOf(1, 2, 3), walk(pages, seen = null).second)
    }

    @Test
    fun `빈 페이지가 나오면 멈춘다`() {
        assertEquals(listOf(1, 2), walk(mapOf(1 to listOf(n("10"))), seen = null).second)
    }

    @Test
    fun `페이지가 없는 게시판은 한 번만 읽는다`() {
        val rss = testBoard("kwuarch", BoardType.WIX_RSS, "https://www.kwuarchitecture.com/blog-feed.xml")
        assertEquals(listOf(1), walk(pages, seen("other"), rss).second)
    }
}
