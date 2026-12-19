package collect

import board.Board
import board.BoardKind
import board.BoardType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class OverlapTest {
    private val aicon = Board(
        boardId = "aicon",
        name = "인공지능융합대학",
        kind = BoardKind.COLLEGE,
        type = BoardType.TYPE_B,
        url = "https://aicon.kw.ac.kr/administration/notice.php",
        topic = "notice-aicon",
        siteType = "",
        excludeIdsFrom = listOf("ce", "cs"),
    )
    private val stored = mapOf("ce" to setOf("3596", "3571"), "cs" to setOf("3599"), "law" to setOf("1"))
    private val idsOf: (Set<String>) -> Set<String> = { boards -> boards.flatMap { stored[it].orEmpty() }.toSet() }

    @Test
    fun `학과 게시판에 저장된 글 ID를 합친다`() {
        assertEquals(setOf("3596", "3571", "3599"), Overlap.excludeIds(aicon, succeeded = setOf("ce", "cs"), idsOf))
    }

    @Test
    fun `학과 게시판 중 하나라도 이번 실행에서 실패하면 null을 돌려준다`() {
        assertNull(Overlap.excludeIds(aicon, succeeded = setOf("ce"), idsOf))
    }

    @Test
    fun `제외 대상이 없는 게시판은 빈 집합이다`() {
        assertEquals(emptySet(), Overlap.excludeIds(aicon.copy(excludeIdsFrom = emptyList()), emptySet()) { error("조회하지 않는다") })
    }
}
