package push

import com.google.firebase.messaging.MessagingErrorCode
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class PushSenderTest {
    private val message = PushMessage(
        topics = listOf("notice-ce"),
        title = "컴퓨터정보공학부 새 공지",
        body = "장학생 추천 안내",
        data = mapOf("url" to "https://ce.kw.ac.kr/1"),
    )

    @Test
    fun `DRY_RUN은 보내지 않고 로그만 남기며 보낸 것으로 돌려준다`() = runBlocking {
        val logs = mutableListOf<String>()
        assertEquals(PushResult.Sent, DryRunPushSender { logs += it }.send(message))
        val line = logs.single()
        assertTrue(line.startsWith("[DRY_RUN] notice-ce") && "https://ce.kw.ac.kr/1" in line, line)
    }

    private fun com.google.firebase.messaging.Message.field(name: String): Any? =
        javaClass.getDeclaredField(name).apply { isAccessible = true }.get(this)

    @Test
    fun `토픽이 하나면 FCM 메시지에 토픽을, 여럿이면 OR 조건을 넣는다`() {
        val now = java.time.Instant.parse("2026-12-18T00:00:00Z")
        val single = message.toFcm(now)
        assertEquals("notice-ce", single.field("topic"))
        assertEquals(null, single.field("condition"))
        val multi = message.copy(topics = listOf("notice-ce", "notice-q-abc-ce")).toFcm(now)
        assertEquals(null, multi.field("topic"))
        assertEquals("'notice-ce' in topics || 'notice-q-abc-ce' in topics", multi.field("condition"))
    }

    @Test
    fun `FCM 오류 중 UNAVAILABLE, INTERNAL, QUOTA_EXCEEDED는 일시적 오류다`() {
        listOf(MessagingErrorCode.UNAVAILABLE, MessagingErrorCode.INTERNAL, MessagingErrorCode.QUOTA_EXCEEDED).forEach {
            assertIs<PushResult.Transient>(FcmErrors.classify(it, httpStatus = null))
        }
    }

    @Test
    fun `HTTP 429와 코드 없는 5xx는 일시적 오류다`() {
        assertIs<PushResult.Transient>(FcmErrors.classify(null, httpStatus = 429))
        assertIs<PushResult.Transient>(FcmErrors.classify(null, httpStatus = 503))
        assertIs<PushResult.Transient>(FcmErrors.classify(null, httpStatus = null))
    }

    @Test
    fun `인증·설정 오류는 모든 발송에 걸리는 문제라 대기열을 지우지 않도록 일시적 오류로 본다`() {
        assertIs<PushResult.Transient>(FcmErrors.classify(null, httpStatus = 401))
        assertIs<PushResult.Transient>(FcmErrors.classify(null, httpStatus = 403))
        assertIs<PushResult.Transient>(FcmErrors.classify(MessagingErrorCode.SENDER_ID_MISMATCH, httpStatus = 403))
        assertIs<PushResult.Transient>(FcmErrors.classify(MessagingErrorCode.THIRD_PARTY_AUTH_ERROR, httpStatus = 401))
    }

    @Test
    fun `그 밖의 오류는 영구 오류다`() {
        assertIs<PushResult.Permanent>(FcmErrors.classify(MessagingErrorCode.INVALID_ARGUMENT, httpStatus = 400))
        assertIs<PushResult.Permanent>(FcmErrors.classify(null, httpStatus = 400))
        assertIs<PushResult.Permanent>(FcmErrors.classify(null, httpStatus = 404))
    }
}
