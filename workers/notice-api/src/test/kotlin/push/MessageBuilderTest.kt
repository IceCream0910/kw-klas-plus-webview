package push

import board.BoardConfig
import board.Notice
import java.io.File
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MessageBuilderTest {
    private val config = BoardConfig.load(File("config/boards.json").readText())
    private val builder = MessageBuilder()

    private fun notice(boardId: String, id: String, title: String, url: String, day: Int = 13, category: String? = null) =
        Notice(boardId, id, title, url, LocalDate.of(2026, 12, day), isPinned = false, category = category)

    private val ce = config.board("ce")

    @Test
    fun `1건이면 게시판 이름과 글 제목을 보내고 탭하면 그 글을 연다`() {
        val url = "https://ce.kw.ac.kr/department_office/lecture.php?admin_mode=read&no=3596&site_type=2"
        val message = builder.build(ce, null, listOf(notice("ce", "3596", "★[공지] 2027년도 장학생 추천 안내", url)))
        assertEquals("notice-ce", message.topic)
        assertEquals("컴퓨터정보공학부 새 공지", message.title)
        assertEquals("2027년도 장학생 추천 안내", message.body)
        assertEquals(
            mapOf(
                "v" to "1",
                "boardId" to "ce",
                "noticeId" to "3596",
                "title" to "2027년도 장학생 추천 안내",
                "url" to url,
                "external" to "false",
            ),
            message.data,
        )
        assertEquals("notice", message.androidChannelId)
        assertEquals("notice-ce", message.threadId)
        assertEquals(java.time.Duration.ofDays(1), message.ttl)
    }

    @Test
    fun `여러 건이면 건수와 최신 글 제목을 보내고 탭하면 게시판 목록을 연다`() {
        val message = builder.build(
            ce,
            null,
            listOf(
                notice("ce", "1", "어제 글", "https://ce.kw.ac.kr/1", day = 12),
                notice("ce", "2", "오늘 글", "https://ce.kw.ac.kr/2", day = 13),
                notice("ce", "3", "그제 글", "https://ce.kw.ac.kr/3", day = 11),
            ),
        )
        assertEquals("컴퓨터정보공학부 새 공지 3건", message.title)
        assertEquals("오늘 글 외 2건", message.body)
        assertEquals("", message.data["noticeId"])
        assertEquals("오늘 글", message.data["title"])
        assertEquals("https://ce.kw.ac.kr/department_office/lecture.php?site_type=2", message.data["url"])
    }

    @Test
    fun `전체 공지는 카테고리 이름과 토픽, 카테고리 목록 주소를 쓴다`() {
        val kw = config.board("kw")
        val academic = kw.categoryByName("학사")!!
        val notices = listOf(
            notice("kw", "1", "가", "https://www.kw.ac.kr/ko/life/notice.jsp?BoardMode=view&DUID=1", category = "학사"),
            notice("kw", "2", "나", "https://www.kw.ac.kr/ko/life/notice.jsp?BoardMode=view&DUID=2", category = "학사"),
        )
        val message = builder.build(kw, academic, notices)
        assertEquals("notice-kw-academic", message.topic)
        assertEquals("학사 새 공지 2건", message.title)
        assertEquals("academic", message.data["category"])
        assertEquals("https://www.kw.ac.kr/ko/life/notice.jsp?srCategoryId=1", message.data["url"])
        assertEquals("notice-kw-academic", message.threadId)
    }

    @Test
    fun `학교 밖 도메인이면 external을 true로 둔다`() {
        val kwmedia = config.board("kwmedia")
        val url = "https://www.kwmedia.info/notices-2026/a"
        val one = builder.build(kwmedia, null, listOf(notice("kwmedia", url, "가", url)))
        assertEquals("true", one.data["external"])
        assertFalse("category" in one.data)

        val many = builder.build(kwmedia, null, listOf(notice("kwmedia", url, "가", url), notice("kwmedia", "$url-2", "나", "$url-2")))
        assertEquals("https://www.kwmedia.info/notices-2026", many.data["url"])
        assertEquals("true", many.data["external"])

        val kwuarch = config.board("kwuarch")
        val rss = builder.build(kwuarch, null, listOf(notice("kwuarch", "g1", "가", "https://www.kwuarchitecture.com/single-post/a"), notice("kwuarch", "g2", "나", "https://www.kwuarchitecture.com/single-post/b")))
        assertEquals("https://www.kwuarchitecture.com/blank-1", rss.data["url"])
        assertEquals("true", rss.data["external"])
    }

    @Test
    fun `kw_ac_kr을 흉내 낸 도메인은 외부로 본다`() {
        val url = "https://notkw.ac.kr.example.com/1"
        assertEquals("true", builder.build(ce, null, listOf(notice("ce", "1", "가", url))).data["external"])
    }

    @Test
    fun `제목을 정리한다`() {
        val cases = mapOf(
            "★[공지] 컴퓨터정보공학부는 ‘타학과 전공인정 지정과목’ 신규 안내" to "컴퓨터정보공학부는 ‘타학과 전공인정 지정과목’ 신규 안내",
            "[공지]★ 2027년도 (재)운해장학재단 장학생 신청 안내 [~12/11 (금)]" to "2027년도 (재)운해장학재단 장학생 신청 안내 [~12/11 (금)]",
            "[[공지]]2026학년도 인문학 기업 탐방 안내" to "2026학년도 인문학 기업 탐방 안내",
            "★중요★[2027학년도 졸업논문(작품) 주제 및 지도교수 신청]" to "[2027학년도 졸업논문(작품) 주제 및 지도교수 신청]",
            "[취업] 2025 포스코 A&#38;C   신입사원  공개채용" to "[취업] 2025 포스코 A&C 신입사원 공개채용",
            "[장학] 2027학년도 1학기 프론티어장학금 신청 안내" to "[장학] 2027학년도 1학기 프론티어장학금 신청 안내",
        )
        cases.forEach { (raw, expected) -> assertEquals(expected, TitleCleaner.clean(raw)) }
    }

    @Test
    fun `payload가 4KB를 넘지 않도록 제목을 자른다`() {
        val long = "가".repeat(5000)
        val message = builder.build(ce, null, listOf(notice("ce", "1", long, "https://ce.kw.ac.kr/1")))
        assertTrue(message.payloadBytes() <= 4096, "${message.payloadBytes()}")
        assertTrue(message.body.endsWith("…"))
    }
}
