package collect

import board.Board
import board.BoardKind
import board.BoardType
import board.Notice
import board.maxPages
import board.testBoard
import kotlinx.coroutines.runBlocking
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class PageWalkerTest {
    private val board = testBoard("ee", BoardType.TYPE_A, "https://ee.kw.ac.kr/")
    private val kw = testBoard("kw", BoardType.KW_MAIN, "https://www.kw.ac.kr/ko/life/notice.jsp", kind = BoardKind.MAIN)
    private val walker = PageWalker()
    private val today = LocalDate.of(2026, 12, 13)

    private fun n(id: String, pinned: Boolean = false, boardId: String = "ee", modified: LocalDate? = null) =
        Notice(boardId, id, id, "https://$boardId.kw.ac.kr/$id", LocalDate.of(2026, 11, 1), pinned, modifiedAt = modified)

    private fun walk(
        pages: Map<Int, List<Notice>>,
        stored: List<Notice>?,
        target: Board = board,
        seenElsewhere: Set<String> = emptySet(),
    ): Pair<List<String>, List<Int>> {
        val requested = mutableListOf<Int>()
        val lookups = mutableListOf<List<String>>()
        val byId = stored.orEmpty().associateBy { it.id }
        val notices = runBlocking {
            walker.collect(
                target,
                isBaseline = stored == null,
                seenElsewhere = seenElsewhere,
                stored = { ids ->
                    lookups += ids
                    byId.filterKeys { it in ids }
                },
            ) { page ->
                requested += page
                pages[page].orEmpty()
            }
        }
        if (stored == null) assertEquals(emptyList(), lookups)
        return notices.map { it.id } to requested
    }

    private val pages = mapOf(
        1 to listOf(n("p1", pinned = true), n("10"), n("9")),
        2 to listOf(n("p1", pinned = true), n("8"), n("7")),
        3 to listOf(n("p1", pinned = true), n("6"), n("5")),
    )

    private fun known(vararg ids: String) = ids.map { n(it) }

    @Test
    fun `이미 아는 일반 글이 나오면 그 페이지에서 멈춘다`() {
        val (ids, requested) = walk(pages, known("p1", "9"))
        assertEquals(listOf(1), requested)
        assertEquals(listOf("p1", "10", "9"), ids)
    }

    @Test
    fun `이미 아는 고정 공지만으로는 멈추지 않는다`() {
        val (ids, requested) = walk(pages, known("p1", "7"))
        assertEquals(listOf(1, 2), requested)
        assertEquals(listOf("p1", "10", "9", "8", "7"), ids)
    }

    @Test
    fun `이미 아는 글이 없어도 최대 3페이지까지만 읽는다`() {
        val (ids, requested) = walk(pages, known("other"))
        assertEquals(listOf(1, 2, 3), requested)
        assertEquals(1, ids.count { it == "p1" })
    }

    @Test
    fun `기준선을 잡을 때는 최대 페이지를 모두 읽는다`() {
        assertEquals(listOf(1, 2, 3), walk(pages, stored = null).second)
    }

    @Test
    fun `빈 페이지가 나오면 멈춘다`() {
        assertEquals(listOf(1, 2), walk(mapOf(1 to listOf(n("10"))), stored = null).second)
    }

    @Test
    fun `페이지가 없는 게시판은 한 번만 읽는다`() {
        val rss = testBoard("kwuarch", BoardType.WIX_RSS, "https://www.kwuarchitecture.com/blog-feed.xml")
        assertEquals(listOf(1), walk(pages, known("other"), rss).second)
    }

    @Test
    fun `다른 게시판에서 이미 본 글도 아는 글로 보고 멈춘다`() {
        assertEquals(listOf(1), walk(pages, known("other"), seenElsewhere = setOf("9")).second)
    }

    @Test
    fun `수정일 순 게시판은 수정되어 올라온 아는 글로는 멈추지 않고 그 아래 새 글까지 읽는다`() {
        val old = today.minusDays(40)
        val edited = (1..10).map { n("o$it", boardId = "kw", modified = today) }
        val kwPages = mapOf(
            1 to listOf(n("p1", pinned = true, boardId = "kw", modified = old)) + edited,
            2 to listOf(n("new", boardId = "kw", modified = today.minusDays(1)), n("u", boardId = "kw", modified = old)),
            3 to listOf(n("older", boardId = "kw", modified = old)),
        )
        val stored =
            edited.map { it.copy(modifiedAt = old) } + n("u", boardId = "kw", modified = old) + n("p1", boardId = "kw", modified = old) +
                n("older", boardId = "kw", modified = old)
        val (ids, requested) = walk(kwPages, stored, kw)
        assertEquals(listOf(1, 2, 3), requested)
        assertEquals(true, "new" in ids)
    }

    @Test
    fun `수정일 순 게시판은 오늘 이미 본 글이 있어도 같은 날짜의 새 글이 다음 페이지로 밀렸으면 읽는다`() {
        val seenToday = n("y", boardId = "kw", modified = today)
        val editedToday = (1..9).map { n("e$it", boardId = "kw", modified = today) }
        val old = today.minusDays(40)
        val kwPages = mapOf(
            1 to listOf(seenToday) + editedToday,
            2 to listOf(n("x", boardId = "kw", modified = today), n("u", boardId = "kw", modified = old)),
            3 to listOf(n("v", boardId = "kw", modified = old)),
        )
        val stored = listOf(seenToday, n("u", boardId = "kw", modified = old), n("v", boardId = "kw", modified = old)) +
            editedToday.map { it.copy(modifiedAt = old) }
        val (ids, requested) = walk(kwPages, stored, kw)
        assertEquals(true, "x" in ids)
        assertEquals(listOf(1, 2, 3), requested)
    }

    @Test
    fun `수정일 순 게시판은 페이지의 일반 글이 모두 수정일까지 같은 아는 글이면 멈춘다`() {
        val old = today.minusDays(40)
        val page1 =
            listOf(
                n("p1", pinned = true, boardId = "kw", modified = old),
                n("a", boardId = "kw", modified = today),
                n("b", boardId = "kw", modified = old),
            )
        val kwPages = mapOf(1 to page1, 2 to listOf(n("c", boardId = "kw", modified = old)))
        assertEquals(listOf(1), walk(kwPages, page1, kw).second)
    }

    @Test
    fun `수정일 순 게시판은 최대 5페이지까지 읽는다`() {
        assertEquals(5, kw.maxPages)
        val kwPages = (1..6).associateWith { listOf(n("k$it", boardId = "kw", modified = today)) }
        assertEquals(listOf(1, 2, 3, 4, 5), walk(kwPages, listOf(n("other", boardId = "kw")), kw).second)
    }
}
