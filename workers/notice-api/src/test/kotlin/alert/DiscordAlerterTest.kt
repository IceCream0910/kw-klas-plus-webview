package alert

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import state.BoardStats
import state.DailyStats
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DiscordAlerterTest {
    private val webhook = "https://discord.com/api/webhooks/123/secret-token"
    private val bodies = mutableListOf<String>()
    private val logs = mutableListOf<String>()

    private fun alerter(engine: MockEngine) = DiscordAlerter(HttpClient(engine), webhook, log = { logs += it })

    private val ok = MockEngine { request ->
        assertEquals(webhook, request.url.toString())
        bodies += (request.body as TextContent).text
        respond("", HttpStatusCode.NoContent)
    }

    @Test
    fun `경고를 webhook으로 보내고 멘션은 막는다`() = runBlocking {
        alerter(ok).warn("컴퓨터정보공학부: HTTP 503 @everyone")
        val json = Json.parseToJsonElement(bodies.single()).jsonObject
        assertEquals("⚠️ 컴퓨터정보공학부: HTTP 503 @everyone", json["content"]!!.jsonPrimitive.content)
        assertEquals(0, json["allowed_mentions"]!!.jsonObject["parse"]!!.jsonArray.size)
    }

    @Test
    fun `Discord 길이 제한에 맞춰 자른다`() = runBlocking {
        alerter(ok).warn("가".repeat(3000))
        val content = Json.parseToJsonElement(bodies.single()).jsonObject["content"]!!.jsonPrimitive.content
        assertEquals(2000, content.length)
        assertTrue(content.endsWith("…"))
    }

    @Test
    fun `하루 요약에 게시판별 성공·실패, 발송 수, 보류 수를 담는다`() = runBlocking {
        val stats = DailyStats(
            boards = mapOf("ce" to BoardStats(successes = 96), "chemng" to BoardStats(successes = 90, failures = 6)),
            sent = 12,
        )
        alerter(ok).dailySummary(
            DailySummary(LocalDate.of(2026, 12, 13), stats, pending = 3, names = mapOf("ce" to "컴퓨터정보공학부", "chemng" to "화학공학과"), dryRun = true),
        )
        val content = Json.parseToJsonElement(bodies.single()).jsonObject["content"]!!.jsonPrimitive.content
        assertEquals(
            """
            📋 2026-12-13 공지 알림 요약 (DRY_RUN)
            발송 12건, 보류 3건
            정상 1곳, 실패가 있었던 게시판 1곳
            • 화학공학과(chemng): 성공 90 / 실패 6
            """.trimIndent(),
            content,
        )
    }

    @Test
    fun `전송에 실패해도 로그에 webhook 주소를 남기지 않는다`() = runBlocking {
        alerter(MockEngine { throw IOException("connect failed: $webhook") }).warn("경고")
        alerter(MockEngine { respondError(HttpStatusCode.Unauthorized) }).warn("경고")
        assertEquals(2, logs.size)
        assertTrue(logs.none { "secret-token" in it || "webhooks/123" in it }, "$logs")
    }

    @Test
    fun `webhook이 없으면 로그에만 남긴다`() = runBlocking {
        LogAlerter(log = { logs += it }).warn("경고")
        assertEquals(listOf("⚠️ 경고"), logs)
    }
}
