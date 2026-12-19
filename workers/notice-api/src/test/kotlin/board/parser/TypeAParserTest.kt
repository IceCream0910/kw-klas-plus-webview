package board.parser

import board.BoardType
import board.Fixtures
import board.Notice
import board.testBoard
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TypeAParserTest {
    private fun parse(boardId: String, url: String, page: Int, charset: String = "UTF-8"): List<Notice> =
        TypeAParser(testBoard(boardId, BoardType.TYPE_A, url, charset = charset))
            .parse(Fixtures.read("$boardId/page$page.html", charset))

    private val ee = "https://ee.kw.ac.kr/HTML/department/undergrad_info.php"

    @Test
    fun `icon_notice 이미지로 고정 공지를 구분한다`() {
        val notices = parse("ee", ee, 1)
        assertEquals(37, notices.size)
        assertEquals(22, notices.count { it.isPinned })
        assertEquals(
            Notice(
                boardId = "ee",
                id = "656",
                title = "2027학년도 (재)운해장학재단 장학생 추천 의뢰",
                url = "$ee?BoardMode=view&UID=656",
                postedAt = LocalDate.of(2026, 12, 4),
                isPinned = true,
                author = "전자과",
                views = 873,
            ),
            notices.first(),
        )
    }

    @Test
    fun `고정 공지는 모든 페이지에 반복된다`() {
        val pinned1 = parse("ee", ee, 1).filter { it.isPinned }.map { it.id }
        val page2 = parse("ee", ee, 2)
        assertEquals(pinned1, page2.filter { it.isPinned }.map { it.id })
        assertTrue(page2.filterNot { it.isPinned }.none { it.id in pinned1 })
    }

    @Test
    fun `d_no 칸의 공지 글자로 고정 공지를 구분하고 tr이 빠진 HTML도 읽는다`() {
        val notices = parse("law", "https://law.kw.ac.kr/bulletin/notice.php", 1)
        assertEquals(105, notices.size)
        assertEquals(listOf("518", "507", "503", "408", "360"), notices.filter { it.isPinned }.map { it.id })
        val normal = notices.single { it.id == "529" }
        assertEquals("[행사] 공인노무사 합격 선배 초청 특강 및 멘토링 안내", normal.title)
        assertEquals(LocalDate.of(2026, 12, 7), normal.postedAt)
        assertEquals(false, normal.isPinned)
        assertEquals("관리*", normal.author)
        assertEquals(153, normal.views)
    }

    @Test
    fun `게시판 표 밖의 링크는 읽지 않는다`() {
        val notices = parse("ei", "https://ei.kw.ac.kr/community/notice.php", 1)
        assertEquals(23, notices.size)
        assertTrue(notices.none { it.id == "2196" })
    }

    @Test
    fun `고정 공지와 일반 목록에 함께 나오는 글은 일반 글 하나로 읽는다`() {
        val notices = parse("chss", "https://chss.kw.ac.kr/notice/news.php", 1)
        assertEquals(20, notices.size)
        assertEquals(1, notices.count { it.id == "204" })
        assertEquals(false, notices.single { it.id == "204" }.isPinned)
    }

    @Test
    fun `meta와 달리 CP949로 보내는 게시판은 설정한 문자셋으로 읽는다`() {
        val notices = parse("english", "https://english.kw.ac.kr/new/bulletin/notice.php", 1, charset = "x-windows-949")
        assertEquals("1307", notices.first().id)
        assertEquals("[학과 사무실] 2027학년도 동계방학중 학과사무실 운영시간 안내", notices.first().title)
    }

    @Test
    fun `모든 A 유형 게시판의 1페이지를 읽는다`() {
        val boards = mapOf(
            "ei" to "https://ei.kw.ac.kr/community/notice.php",
            "ee" to ee,
            "elcomm" to "https://elcomm.kw.ac.kr/department/office_notice.php",
            "radiowave" to "https://radiowave.kw.ac.kr/community/s_notice.php",
            "electric" to "https://electric.kw.ac.kr/community/s_notice.php",
            "snme" to "https://snme.kw.ac.kr/college/college_notice.php",
            "semicon" to "https://semicon.kw.ac.kr/HTML/community/notice.php",
            "archi" to "https://archi.kw.ac.kr/community/notice.php",
            "chss" to "https://chss.kw.ac.kr/notice/news.php",
            "korean" to "https://korean.kw.ac.kr/community/notice.php",
            "english" to "https://english.kw.ac.kr/new/bulletin/notice.php",
            "psy" to "https://psy.kw.ac.kr/community/notice.php",
            "kwpa" to "https://kwpa.kw.ac.kr/notice/faculty.php",
            "law" to "https://law.kw.ac.kr/bulletin/notice.php",
            "biz" to "https://biz.kw.ac.kr/community/notice.php",
            "kwlife" to "https://kwlife.kw.ac.kr/notice/notice.php",
            "ingenium" to "https://ingenium.kw.ac.kr/inform/notice.php",
        )
        boards.forEach { (boardId, url) ->
            val charset = if (boardId == "english") "x-windows-949" else "UTF-8"
            val notices = parse(boardId, url, 1, charset)
            assertTrue(notices.size >= 20, "$boardId: ${notices.size}")
            notices.forEach {
                assertTrue(it.title.isNotBlank() && '�' !in it.title, "$boardId: ${it.title}")
                assertTrue(it.url.startsWith("$url?BoardMode=view&UID="), it.url)
                assertTrue(!it.author.isNullOrBlank() && it.views != null, "$boardId ${it.id}: ${it.author} ${it.views}")
                assertEquals(null, it.modifiedAt)
                assertEquals(null, it.hasAttachment)
            }
        }
    }
}
