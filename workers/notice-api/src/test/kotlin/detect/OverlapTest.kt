package detect

import board.Board
import board.BoardKind
import board.BoardType
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class OverlapTest {
    private val now = Instant.parse("2026-12-13T03:00:00Z")
    private val aicon = Board(
        boardId = "aicon", name = "인공지능융합대학", kind = BoardKind.COLLEGE, type = BoardType.TYPE_B,
        url = "https://aicon.kw.ac.kr/administration/notice.php", topic = "notice-aicon", siteType = "",
        excludeIdsFrom = listOf("ce", "cs"),
    )

    @Test
    fun `학과 게시판의 본 ID 집합을 합친다`() {
        val seen = mapOf(
            "ce" to SeenIds().touch(listOf("3596", "3571"), now),
            "cs" to SeenIds().touch(listOf("3599"), now),
            "law" to SeenIds().touch(listOf("1"), now),
        )
        assertEquals(setOf("3596", "3571", "3599"), Overlap.excludeIds(aicon, seen, succeeded = setOf("ce", "cs")))
    }

    @Test
    fun `학과 게시판 중 하나라도 이번 실행에서 실패하면 null을 돌려준다`() {
        val seen = mapOf("ce" to SeenIds().touch(listOf("3596"), now), "cs" to SeenIds().touch(listOf("3599"), now))
        assertNull(Overlap.excludeIds(aicon, seen, succeeded = setOf("ce")))
    }

    @Test
    fun `제외 대상이 없는 게시판은 빈 집합이다`() {
        assertEquals(emptySet(), Overlap.excludeIds(aicon.copy(excludeIdsFrom = emptyList()), emptyMap(), emptySet()))
    }
}
