package push

import board.BoardConfig
import board.Notice
import board.NoticeEvent
import java.io.File
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class MessageBuilderTest {
    private val config = BoardConfig.load(File("config/boards.json").readText())
    private val builder = MessageBuilder()

    private fun notice(boardId: String, id: String, title: String, url: String, category: String? = null) =
        Notice(boardId, id, title, url, LocalDate.of(2026, 12, 13), isPinned = false, category = category)

    private val ce = config.board("ce")
    private val kw = config.board("kw")
    private val academic = kw.categoryByName("학사")!!

    @Test
    fun `새 글은 게시판 이름과 글 제목을 보내고 탭하면 그 글을 연다`() {
        val url = "https://ce.kw.ac.kr/department_office/lecture.php?admin_mode=read&no=3596&site_type=2"
        val message = builder.build(ce, null, notice("ce", "3596", "★[공지] 2027년도 장학생 추천 안내", url), NoticeEvent.NEW)
        assertEquals("notice-ce", message.target)
        assertEquals("컴퓨터정보공학부 새 공지", message.title)
        assertEquals("2027년도 장학생 추천 안내", message.body)
        assertEquals(
            mapOf(
                "v" to "1",
                "event" to "new",
                "boardId" to "ce",
                "category" to "",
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
    fun `전체 공지 새 글은 카테고리 이름과 토픽을 쓴다`() {
        val url = "https://www.kw.ac.kr/ko/life/notice.jsp?BoardMode=view&DUID=1"
        val message = builder.build(kw, academic, notice("kw", "1", "수강신청 안내", url, category = "학사"), NoticeEvent.NEW)
        assertEquals("notice-kw-academic", message.target)
        assertEquals("학사 새 공지", message.title)
        assertEquals("academic", message.data["category"])
        assertEquals(url, message.data["url"])
        assertEquals("notice-kw-academic", message.threadId)
    }

    @Test
    fun `수정 알림은 수정 토픽과 수정 채널로 보낸다`() {
        val url = "https://www.kw.ac.kr/ko/life/notice.jsp?BoardMode=view&DUID=1"
        val message = builder.build(kw, academic, notice("kw", "1", "수강신청 안내", url, category = "학사"), NoticeEvent.UPDATED)
        assertEquals("notice-kw-academic-updated", message.target)
        assertEquals("학사 공지 수정", message.title)
        assertEquals("수강신청 안내", message.body)
        assertEquals("updated", message.data["event"])
        assertEquals("1", message.data["noticeId"])
        assertEquals("notice-updated", message.androidChannelId)
        assertEquals("notice-kw-academic-updated", message.threadId)
    }

    @Test
    fun `같은 글의 같은 이벤트는 같은 묶음 키를, 다른 글이나 이벤트는 다른 키를 쓴다`() {
        val a = notice("kw", "1", "가", "https://www.kw.ac.kr/1", category = "학사")
        val key = assertNotNull(builder.build(kw, academic, a, NoticeEvent.NEW).collapseKey)
        assertEquals(key, builder.build(kw, academic, a.copy(title = "고친 제목"), NoticeEvent.NEW).collapseKey)
        assertNotEquals(key, builder.build(kw, academic, a, NoticeEvent.UPDATED).collapseKey)
        assertNotEquals(key, builder.build(kw, academic, a.copy(id = "2"), NoticeEvent.NEW).collapseKey)
        assertTrue(key.matches(Regex("[0-9a-f]{32}")), key)
    }

    @Test
    fun `새 글은 게시판 토픽과 맞는 키워드 토픽을 OR 조건 하나로 보내고 제목은 게시판 기준으로 통일한다`() {
        val url = "https://www.kw.ac.kr/ko/life/notice.jsp?BoardMode=view&DUID=1"
        val notice = notice("kw", "1", "2027학년도 1학기 수강 신청 안내", url, category = "학사")
        val plain = builder.build(kw, academic, notice, NoticeEvent.NEW)
        val message = builder.build(kw, academic, notice, NoticeEvent.NEW, listOf(null, "수강신청", "학기"))
        val q1 = keyword.Keywords.topic("수강신청", "kw")
        val q2 = keyword.Keywords.topic("학기", "kw")
        assertEquals(listOf("notice-kw-academic", q1, q2), message.topics)
        assertEquals("'notice-kw-academic' in topics || '$q1' in topics || '$q2' in topics", message.target)
        assertEquals("학사 새 공지", message.title)
        assertEquals(plain.data, message.data)
        assertEquals(false, "keyword" in message.data)
        assertEquals("notice-kw-academic", message.threadId)
        assertEquals(plain.collapseKey, message.collapseKey)
    }

    @Test
    fun `키워드 토픽 하나만 남으면 조건 없이 그 토픽으로 보내고 스레드는 게시판 토픽을 쓴다`() {
        val message = builder.build(ce, null, notice("ce", "2", "수강신청", "https://ce.kw.ac.kr/2"), NoticeEvent.NEW, listOf("수강신청"))
        assertEquals(keyword.Keywords.topic("수강신청", "ce"), message.target)
        assertEquals("notice-ce", message.threadId)
    }

    @Test
    fun `한 메시지에 토픽을 다섯 개보다 많이 담지 않는다`() {
        val notice = notice("ce", "2", "수강신청", "https://ce.kw.ac.kr/2")
        assertEquals(5, PushMessage.MAX_CONDITION_TOPICS)
        assertFailsWith<IllegalArgumentException> {
            builder.build(ce, null, notice, NoticeEvent.NEW, listOf(null, "a1", "a2", "a3", "a4", "a5"))
        }
    }

    @Test
    fun `학교 밖 도메인이면 external을 true로 둔다`() {
        val url = "https://www.kwmedia.info/notices-2026/a"
        assertEquals(
            "true",
            builder.build(config.board("kwmedia"), null, notice("kwmedia", url, "가", url), NoticeEvent.NEW).data["external"],
        )
        val other = "https://notkw.ac.kr.example.com/1"
        assertEquals("true", builder.build(ce, null, notice("ce", "1", "가", other), NoticeEvent.NEW).data["external"])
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
        val message = builder.build(ce, null, notice("ce", "1", long, "https://ce.kw.ac.kr/1"), NoticeEvent.NEW)
        assertTrue(message.payloadBytes() <= 4096, "${message.payloadBytes()}")
        assertTrue(message.body.endsWith("…"))
    }
}
