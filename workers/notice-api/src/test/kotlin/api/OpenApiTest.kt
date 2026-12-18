package api

import board.BoardConfig
import board.Notice
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory
import db.NoticeRepository
import db.tempDatabase
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.server.application.plugin
import io.ktor.server.routing.RoutingRoot
import io.ktor.server.routing.getAllRoutes
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.io.File
import java.time.Instant
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// openapi.yaml이 실제 응답과 어긋나지 않는지 확인한다. 명세가 쓰는 JSON Schema 기능만 검사한다.
class OpenApiTest {
    private val spec: JsonObject = run {
        val yaml = requireNotNull(javaClass.getResource("/openapi.yaml")) { "openapi.yaml이 없습니다" }.readText()
        Json.parseToJsonElement(ObjectMapper().writeValueAsString(ObjectMapper(YAMLFactory()).readTree(yaml))).jsonObject
    }
    private val config = BoardConfig.load(File("config/boards.json").readText())
    private val db = tempDatabase()
    private val now = Instant.parse("2026-12-16T03:00:00Z")
    private var lastRunAt: Instant? = now.minusSeconds(600)

    private fun api(block: suspend ApplicationTestBuilder.() -> Unit) = testApplication {
        application { noticeApi(ApiContext(config, db, clock = { now }, lastRunAt = { lastRunAt }, keywordLimit = 1)) }
        block()
    }

    private fun schemaOf(path: String, status: Int, method: String = "get"): JsonObject {
        val response = spec.obj("paths").obj(path).obj(method).obj("responses").obj("$status")
        val resolved =
            response["\$ref"]?.let { spec.obj("components").obj("responses").obj(it.jsonPrimitive.content.substringAfterLast('/')) }
                ?: response
        return resolved.obj("content").obj("application/json").obj("schema")
    }

    private suspend fun ApplicationTestBuilder.assertMatches(path: String, url: String = path) {
        val response = client.get(url)
        val errors = mutableListOf<String>()
        validate(schemaOf(path, response.status.value), Json.parseToJsonElement(response.bodyAsText()), "$", errors)
        assertTrue(errors.isEmpty(), "$url ${response.status.value}: $errors")
    }

    private suspend fun ApplicationTestBuilder.assertPostMatches(
        path: String,
        body: String,
        type: ContentType = ContentType.Application.Json,
    ) {
        val response = client.post(path) {
            contentType(type)
            setBody(body)
        }
        val errors = mutableListOf<String>()
        validate(schemaOf(path, response.status.value, method = "post"), Json.parseToJsonElement(response.bodyAsText()), "$", errors)
        assertTrue(errors.isEmpty(), "POST $path ${response.status.value}: $errors")
    }

    @Test
    fun `명세의 경로는 실제 API 경로와 같다`() = api {
        startApplication()
        val actual = application.plugin(RoutingRoot).getAllRoutes()
            .map { it.toString().substringBefore("/(method:") }
            .toSet()
        assertEquals(actual, spec.obj("paths").keys)
    }

    @Test
    fun `응답이 명세의 스키마와 맞는다`() = api {
        db.transaction { conn ->
            NoticeRepository().upsert(
                conn,
                listOf(
                    Notice("kw", "1", "수강신청 안내", "https://www.kw.ac.kr/1", LocalDate.of(2026, 12, 15), isPinned = true, category = "학사")
                        .copy(author = "교육지원팀", modifiedAt = LocalDate.of(2026, 12, 16), hasAttachment = true, views = 3),
                    Notice("ce", "2", "장학 안내", "https://ce.kw.ac.kr/2", LocalDate.of(2026, 12, 14), isPinned = false),
                    Notice(
                        "kwmedia",
                        "https://www.kwmedia.info/a",
                        "미디어 공지",
                        "https://www.kwmedia.info/a",
                        LocalDate.of(2026, 12, 13),
                        isPinned = false,
                    ),
                ),
                now,
            )
        }
        assertMatches("/v1/boards")
        assertMatches("/v1/notices", "/v1/notices?limit=1&pinned=first")
        assertMatches("/v1/notices", "/v1/notices?limit=0")
        assertMatches("/v1/notices/search", "/v1/notices/search?q=안내")
        assertMatches("/v1/notices/search", "/v1/notices/search")
        assertMatches("/health")
        lastRunAt = null
        assertMatches("/health")
        assertPostMatches("/v1/keywords", """{"keyword": "수강신청"}""")
        assertPostMatches("/v1/keywords", """{"keyword": "가"}""")
        assertPostMatches("/v1/keywords", """{"keyword": "장학"}""")
        assertPostMatches("/v1/keywords", """{"keyword": "수강신청", "pad": "${"x".repeat(2048)}"}""")
        assertPostMatches("/v1/keywords", """{"keyword": "수강신청"}""", ContentType.Text.Plain)
    }

    @Test
    fun `명세의 키워드 요청 본문은 실제로 받는 필드와 같다`() {
        val body = spec.obj("paths").obj("/v1/keywords").obj("post").obj("requestBody").obj("content").obj("application/json").obj("schema")
        val errors = mutableListOf<String>()
        validate(body, Json.parseToJsonElement("""{"keyword": "수강신청"}"""), "$", errors)
        assertEquals(emptyList(), errors)
        validate(body, Json.parseToJsonElement("""{}"""), "$", errors)
        assertTrue(errors.isNotEmpty())
    }

    @Test
    fun `스키마 검사는 빠진 필드, 모르는 필드, 틀린 타입을 잡는다`() {
        val schema = spec.obj("components").obj("schemas").obj("Error")
        fun errors(json: String) = mutableListOf<String>().also { validate(schema, Json.parseToJsonElement(json), "$", it) }
        assertEquals(emptyList(), errors("""{"error": "x"}"""))
        assertTrue(errors("""{}""").isNotEmpty())
        assertTrue(errors("""{"error": "x", "extra": 1}""").isNotEmpty())
        assertTrue(errors("""{"error": 1}""").isNotEmpty())
    }

    private fun validate(schema: JsonObject, value: JsonElement, at: String, errors: MutableList<String>) {
        schema["\$ref"]?.let { ref ->
            val name = ref.jsonPrimitive.content.removePrefix("#/components/schemas/")
            return validate(spec.obj("components").obj("schemas").obj(name), value, at, errors)
        }
        val types = when (val type = schema["type"]) {
            null -> null
            is JsonArray -> type.map { it.jsonPrimitive.content }
            else -> listOf(type.jsonPrimitive.content)
        }
        if (types != null && types.none { matchesType(it, value) }) {
            errors += "$at: $types 타입이 아닙니다: $value"
            return
        }
        schema["enum"]?.jsonArray?.let { if (value !in it) errors += "$at: ${it}에 없는 값입니다: $value" }
        when (value) {
            is JsonObject -> {
                val properties = schema["properties"]?.jsonObject ?: JsonObject(emptyMap())
                schema["required"]?.jsonArray?.map { it.jsonPrimitive.content }?.filter { it !in value }?.forEach {
                    errors +=
                        "$at.$it: 빠졌습니다"
                }
                if (schema["additionalProperties"]?.jsonPrimitive?.booleanOrNull == false) {
                    (value.keys - properties.keys).forEach { errors += "$at.$it: 명세에 없는 필드입니다" }
                }
                value.forEach { (key, child) -> properties[key]?.jsonObject?.let { validate(it, child, "$at.$key", errors) } }
            }

            is JsonArray -> schema["items"]?.jsonObject?.let { items ->
                value.forEachIndexed { i, child -> validate(items, child, "$at[$i]", errors) }
            }

            else -> {}
        }
    }

    private fun matchesType(type: String, value: JsonElement): Boolean = when (type) {
        "null" -> value is JsonNull
        "object" -> value is JsonObject
        "array" -> value is JsonArray
        "string" -> value is JsonPrimitive && value !is JsonNull && value.isString
        "boolean" -> value is JsonPrimitive && !value.isString && value.booleanOrNull != null
        "integer" -> value is JsonPrimitive && !value.isString && value.longOrNull != null
        else -> error("검사하지 않는 타입입니다: $type")
    }

    private fun JsonObject.obj(key: String): JsonObject = requireNotNull(get(key)) { "$key 가 없습니다" }.jsonObject
}
