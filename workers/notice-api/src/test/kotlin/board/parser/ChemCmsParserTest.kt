package board.parser

import board.BoardType
import board.Fixtures
import board.Notice
import board.testBoard
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class ChemCmsParserTest {
    private val parser = ChemCmsParser(testBoard("chem", BoardType.CHEM_CMS, "https://chem.kw.ac.kr/board/department"))

    @Test
    fun `idx를 ID로, YY_MM_DD 작성일을 날짜로 읽는다`() {
        val notices = parser.parse(Fixtures.read("chem/page1.html"))
        assertEquals(10, notices.size)
        assertEquals(
            Notice(
                boardId = "chem",
                id = "18",
                title = "외국계기업과 함께하는 위셋 글로벌 멘토링 참여자 모집 안내",
                url = "https://chem.kw.ac.kr/kor/board/department?viewMode=view&idx=18",
                postedAt = LocalDate.of(2024, 2, 12),
                isPinned = false,
                author = "관리자",
                views = 4347,
            ),
            notices.first(),
        )
    }

    @Test
    fun `2페이지를 읽는다`() {
        assertEquals(listOf("6", "5"), parser.parse(Fixtures.read("chem/page2.html")).map { it.id })
    }
}
