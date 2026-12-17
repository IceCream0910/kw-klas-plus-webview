package alert

import io.ktor.client.HttpClient
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.content.TextContent
import io.ktor.http.isSuccess
import java.time.LocalDate
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import db.DailyStats

data class KeywordSummary(val registered: Int, val limit: Int) {
    val nearLimit: Boolean get() = registered * 10 >= limit * 9
}

data class DailySummary(
    val date: LocalDate,
    val stats: DailyStats,
    val pending: Int,
    val names: Map<String, String>,
    val dryRun: Boolean,
    val keywords: KeywordSummary,
    val backfillRemaining: List<String> = emptyList(),
) {
    fun format(): String {
        val failed = stats.boards.filterValues { it.failures > 0 }
        val lines = buildList {
            add("📋 $date 공지 알림 요약" + if (dryRun) " (DRY_RUN)" else "")
            add("발송 새 글 ${stats.sentNew}건, 수정 ${stats.sentUpdated}건, 키워드 ${stats.sentKeyword}건, 보류 ${pending}건")
            add((if (keywords.nearLimit) "⚠️ " else "") + "등록 키워드 ${keywords.registered}개 / 상한 ${keywords.limit}개")
            add("정상 ${stats.boards.size - failed.size}곳, 실패가 있었던 게시판 ${failed.size}곳")
            failed.forEach { (id, s) -> add("• ${names[id] ?: id}($id): 성공 ${s.successes} / 실패 ${s.failures}") }
            if (backfillRemaining.isNotEmpty()) {
                add("backfill 진행 중 ${backfillRemaining.size}곳: " + backfillRemaining.joinToString { "${names[it] ?: it}($it)" })
            }
        }
        return lines.joinToString("\n")
    }
}

interface Alerter {
    suspend fun warn(message: String)
    suspend fun dailySummary(summary: DailySummary)
}

class LogAlerter(private val log: (String) -> Unit = ::println) : Alerter {
    override suspend fun warn(message: String) = log("⚠️ $message")
    override suspend fun dailySummary(summary: DailySummary) = log(summary.format())
}

class DiscordAlerter(
    private val client: HttpClient,
    private val webhookUrl: String,
    private val log: (String) -> Unit = ::println,
) : Alerter {
    override suspend fun warn(message: String) = post("⚠️ $message")

    override suspend fun dailySummary(summary: DailySummary) = post(summary.format())

    private suspend fun post(text: String) {
        val content = if (text.length <= MAX_LENGTH) text else text.take(MAX_LENGTH - 1) + "…"
        val body = buildJsonObject {
            put("content", content)
            putJsonObject("allowed_mentions") { putJsonArray("parse") {} }
        }
        try {
            val response = client.post(webhookUrl) { setBody(TextContent(body.toString(), ContentType.Application.Json)) }
            if (!response.status.isSuccess()) log("Discord 전송 실패: HTTP ${response.status.value}")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log("Discord 전송 실패: ${e.javaClass.simpleName}")
        }
    }

    private companion object {
        const val MAX_LENGTH = 2000
    }
}
