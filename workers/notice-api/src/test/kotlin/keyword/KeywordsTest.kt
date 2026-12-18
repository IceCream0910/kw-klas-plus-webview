package keyword

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class KeywordsTest {
    @Test
    fun `키워드는 공백을 모두 지우고 영문을 소문자로 바꿔 정규화한다`() {
        assertEquals("수강신청", Keywords.normalize("  수강 신청 "))
        assertEquals("toeic", Keywords.normalize("TOEIC"))
    }

    @Test
    fun `정규화한 키워드는 2~20자여야 하고 제어 문자를 받지 않는다`() {
        assertNull(Keywords.normalize("가"))
        assertNull(Keywords.normalize("   "))
        assertNull(Keywords.normalize("가".repeat(21)))
        assertEquals("가".repeat(20), Keywords.normalize("가".repeat(20)))
        assertNull(Keywords.normalize("수강\u0000신청"))
        assertNull(Keywords.normalize("수강‮신청"))
    }

    @Test
    fun `유니코드 조합형도 같은 키워드로 본다`() {
        val decomposed = java.text.Normalizer.normalize("수강신청", java.text.Normalizer.Form.NFD)
        assertEquals("수강신청", Keywords.normalize(decomposed))
    }

    @Test
    fun `제목은 띄어쓰기와 대소문자를 무시하고 부분 일치로 맞춘다`() {
        assertEquals(listOf("수강신청"), Keywords.matching("2027학년도 1학기 수강 신청 안내", listOf("수강신청")))
        assertEquals(listOf("toeic"), Keywords.matching("TOEIC 특강 모집", listOf("toeic")))
        assertEquals(emptyList(), Keywords.matching("장학생 선발 안내", listOf("수강신청")))
    }

    @Test
    fun `제목 하나를 여러 키워드와 맞추면 들어 있는 키워드만 돌려준다`() {
        assertEquals(
            listOf("수강신청", "toeic"),
            Keywords.matching("2027학년도 TOEIC 우수자 수강 신청 안내", listOf("수강신청", "장학", "toeic")),
        )
        assertEquals(emptyList(), Keywords.matching("장학생 선발 안내", listOf("수강신청")))
    }

    @Test
    fun `토픽은 키워드 해시 접두사 뒤에 게시판 ID를 붙이고 FCM 토픽 이름 규칙을 지킨다`() {
        val prefix = Keywords.topicPrefix("수강신청")
        assertTrue(Regex("""notice-q-[0-9a-f]{32}""").matches(prefix), prefix)
        assertEquals(prefix, Keywords.topicPrefix("수강신청"))
        assertNotEquals(prefix, Keywords.topicPrefix("장학"))
        assertEquals("$prefix-ce", Keywords.topic("수강신청", "ce"))
        assertTrue(Regex("""[a-zA-Z0-9\-_.~%]{1,900}""").matches(Keywords.topic("수강신청", "kw")))
    }
}
