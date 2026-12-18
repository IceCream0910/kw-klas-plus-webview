package api

import board.BoardConfig
import board.Notice
import db.KeywordRepository
import db.NoticeRepository
import db.tempDatabase
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.options
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.contentType
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import io.ktor.utils.io.ByteWriteChannel
import io.ktor.utils.io.writeFully
import keyword.Keywords
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.time.Instant
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RoutesTest {
    private val config = BoardConfig.load(File("config/boards.json").readText())
    private val db = tempDatabase()
    private val now = Instant.parse("2026-12-16T03:00:00Z")
    private var lastRunAt: Instant? = now.minusSeconds(600)

    private fun notice(boardId: String, id: String, posted: String, title: String = "글 $id", category: String? = null) =
        Notice(boardId, id, title, "https://$boardId.kw.ac.kr/$id", LocalDate.parse(posted), isPinned = false, category = category)

    private fun save(vararg notices: Notice) = db.transaction { NoticeRepository().upsert(it, notices.toList(), now) }

    private fun api(
        corsOrigins: List<String> = emptyList(),
        docs: Boolean = false,
        keywordLimit: Int = 10,
        block: suspend ApplicationTestBuilder.() -> Unit,
    ) = testApplication {
        application {
            noticeApi(
                ApiContext(config, db, clock = {
                    now
                }, lastRunAt = { lastRunAt }, corsOrigins = corsOrigins, docs = docs, keywordLimit = keywordLimit),
            )
        }
        block()
    }

    private suspend fun HttpResponse.json(): JsonElement = Json.parseToJsonElement(bodyAsText())

    private val JsonElement.items: List<JsonObject> get() = jsonObject.getValue("items").jsonArray.map { it.jsonObject }

    private fun JsonObject.str(key: String): String? = get(key)?.takeIf { it !is JsonNull }?.jsonPrimitive?.content

    @Test
    fun `게시판 목록은 설정의 게시판과 카테고리, 실제로 제공하는 필드를 돌려준다`() = api {
        save(
            notice(
                "kw",
                "1",
                "2026-12-15",
                category = "학사",
            ).copy(author = "교육지원팀", modifiedAt = LocalDate.of(2026, 12, 16), hasAttachment = true, views = 3),
            notice("ce", "2", "2026-12-15").copy(views = 10),
        )
        val response = client.get("/v1/boards")
        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals("public, max-age=60", response.headers[HttpHeaders.CacheControl])
        val boards = response.json().jsonObject.getValue("boards").jsonArray.map { it.jsonObject }
        assertEquals(config.boards.map { it.boardId }, boards.map { it.str("boardId") })

        val kw = boards.first()
        assertEquals("main", kw.str("kind"))
        assertNull(kw.str("topic"))
        val categories = kw.getValue("categories").jsonArray.map { it.jsonObject }
        assertEquals(11, categories.size)
        assertEquals(
            listOf("general" to "false", "academic" to "true", "student" to "false"),
            categories.take(3).map { it.str("key") to it.str("defaultSubscribed") },
        )
        assertEquals("notice-kw-academic", categories[1].str("topic"))
        assertEquals("notice-kw-academic-updated", categories[1].str("updatedTopic"))
        assertEquals(mapOf("author" to "true", "modifiedAt" to "true", "hasAttachment" to "true", "views" to "true"), kw.fields())

        val ce = boards.single { it.str("boardId") == "ce" }
        assertEquals("notice-ce", ce.str("topic"))
        assertEquals("aicon", ce.str("college"))
        assertEquals("false", ce.str("external"))
        assertEquals(mapOf("author" to "false", "modifiedAt" to "false", "hasAttachment" to "false", "views" to "true"), ce.fields())
        assertEquals(JsonArray(emptyList()), ce.getValue("categories"))
        assertEquals(listOf("컴퓨터정보공학부"), ce.strings("departments"))
        assertEquals(listOf("경영학부", "국제통상학부"), boards.single { it.str("boardId") == "biz" }.strings("departments"))
        assertEquals(emptyList<String>(), kw.strings("departments"))

        val unboarded = response.json().jsonObject.getValue("departmentsWithoutBoard").jsonArray.map { it.jsonObject }
        assertEquals(9, unboarded.size)
        assertEquals("chss", unboarded.single { it.str("name") == "동북아문화산업학부" }.str("college"))
        assertNull(unboarded.single { it.str("name") == "수학과" }.str("college"))

        assertEquals("true", boards.single { it.str("boardId") == "kwmedia" }.str("external"))
    }

    private fun JsonObject.strings(key: String) = getValue(key).jsonArray.map { it.jsonPrimitive.content }

    private fun JsonObject.fields() = getValue("fields").jsonObject.mapValues { it.value.jsonPrimitive.content }

    @Test
    fun `공지 목록은 여러 게시판을 합쳐 최신 순으로 돌려주고 커서로 이어 읽는다`() = api {
        save(
            notice("kw", "1", "2026-12-16", category = "학사"),
            notice("ce", "2", "2026-12-15"),
            notice("cs", "3", "2026-12-14"),
            notice("ic", "4", "2026-12-17"),
        )
        val first = client.get("/v1/notices?boards=kw,ce,cs&limit=2")
        assertEquals(HttpStatusCode.OK, first.status)
        assertEquals("public, max-age=60", first.headers[HttpHeaders.CacheControl])
        val body = first.json()
        assertEquals(listOf("1", "2"), body.items.map { it.str("noticeId") })
        val cursor = body.jsonObject.getValue("nextCursor").jsonPrimitive.content

        val second = client.get("/v1/notices?boards=kw,ce,cs&limit=2&cursor=$cursor").json()
        assertEquals(listOf("3"), second.items.map { it.str("noticeId") })
        assertEquals(JsonNull, second.jsonObject.getValue("nextCursor"))
    }

    @Test
    fun `공지 항목은 웹뷰가 쓰던 필드를 모두 담고 게시판이 주지 않는 필드는 null이다`() = api {
        save(
            notice("kw", "53844", "2026-12-11", title = "필기고사 안내", category = "국제학생")
                .copy(author = "글로벌전략팀", modifiedAt = LocalDate.of(2026, 12, 12), hasAttachment = true, views = 279, isPinned = true),
            notice(
                "kwmedia",
                "https://www.kwmedia.info/notices-2026/a",
                "2026-12-10",
            ).copy(url = "https://www.kwmedia.info/notices-2026/a"),
        )
        val items = client.get("/v1/notices").json().items
        assertEquals(
            mapOf(
                "boardId" to "kw", "noticeId" to "53844", "title" to "필기고사 안내", "url" to "https://kw.kw.ac.kr/53844",
                "category" to "국제학생", "categoryKey" to "intl-student", "author" to "글로벌전략팀", "postedAt" to "2026-12-11",
                "modifiedAt" to "2026-12-12", "hasAttachment" to "true", "views" to "279", "isPinned" to "true", "external" to "false",
            ),
            items.first().mapValues { it.value.jsonPrimitive.content },
        )
        val media = items.last()
        assertEquals("true", media.str("external"))
        listOf("category", "categoryKey", "author", "modifiedAt", "hasAttachment", "views").forEach {
            assertEquals(JsonNull, media.getValue(it), it)
        }
    }

    @Test
    fun `게시판을 고르지 않으면 설정의 모든 게시판에서 찾고 설정에서 뺀 게시판 글은 내보내지 않는다`() = api {
        save(notice("ce", "1", "2026-12-15"), notice("removed", "2", "2026-12-16"))
        assertEquals(listOf("1"), client.get("/v1/notices").json().items.map { it.str("noticeId") })
    }

    @Test
    fun `카테고리 키로 전체 공지를 거른다`() = api {
        save(notice("kw", "1", "2026-12-16", category = "학사"), notice("kw", "2", "2026-12-15", category = "일반"))
        assertEquals(listOf("1"), client.get("/v1/notices?boards=kw&category=academic").json().items.map { it.str("noticeId") })
    }

    @Test
    fun `고정 공지를 먼저 보여 줄 수 있다`() = api {
        save(notice("ce", "1", "2026-12-16"), notice("ce", "2", "2026-12-01").copy(isPinned = true))
        assertEquals(listOf("2", "1"), client.get("/v1/notices?boards=ce&pinned=first").json().items.map { it.str("noticeId") })
    }

    @Test
    fun `검색은 제목과 작성 부서에서 찾는다`() = api {
        save(
            notice("kw", "1", "2026-12-16", title = "장학금 신청 안내").copy(author = "학생복지팀"),
            notice("kw", "2", "2026-12-15", title = "수강신청").copy(author = "교육지원팀"),
            notice("ce", "3", "2026-12-14", title = "학과 장학 안내"),
        )
        assertEquals(listOf("1", "3"), client.get("/v1/notices/search?q=%EC%9E%A5%ED%95%99").json().items.map { it.str("noticeId") })
        assertEquals(
            listOf("2"),
            client.get("/v1/notices/search?q=%EA%B5%90%EC%9C%A1%EC%A7%80%EC%9B%90&boards=kw").json().items.map {
                it.str("noticeId")
            },
        )
    }

    @Test
    fun `잘못된 요청은 400으로 거절한다`() = api {
        listOf(
            "/v1/notices?boards=unknown",
            "/v1/notices?boards=",
            "/v1/notices?category=unknown",
            "/v1/notices?limit=0",
            "/v1/notices?limit=101",
            "/v1/notices?limit=abc",
            "/v1/notices?cursor=broken",
            "/v1/notices?pinned=last",
            "/v1/notices/search",
            "/v1/notices/search?q=%20",
            "/v1/notices/search?q=" + "a".repeat(101),
        ).forEach { path ->
            val response = client.get(path)
            assertEquals(HttpStatusCode.BadRequest, response.status, path)
            assertTrue(response.json().jsonObject.containsKey("error"), path)
        }
    }

    @Test
    fun `상태 확인은 마지막 수집이 45분 안이면 정상이다`() = api {
        val ok = client.get("/health")
        assertEquals(HttpStatusCode.OK, ok.status)
        assertEquals("ok", ok.json().jsonObject.str("status"))
        assertEquals(now.minusSeconds(600).toString(), ok.json().jsonObject.str("lastRunAt"))

        lastRunAt = now.minusSeconds(46 * 60)
        val stale = client.get("/health")
        assertEquals(HttpStatusCode.ServiceUnavailable, stale.status)
        assertEquals("stale", stale.json().jsonObject.str("status"))

        lastRunAt = null
        assertEquals(HttpStatusCode.ServiceUnavailable, client.get("/health").status)
    }

    @Test
    fun `API 문서는 켰을 때만 Swagger UI와 명세 파일을 내준다`() {
        api {
            assertEquals(HttpStatusCode.NotFound, client.get("/docs").status)
            assertEquals(HttpStatusCode.NotFound, client.get("/docs/openapi.yaml").status)
        }
        api(docs = true) {
            val page = client.get("/docs")
            assertEquals(HttpStatusCode.OK, page.status)
            assertTrue("swagger-ui" in page.bodyAsText())
            val spec = client.get("/docs/openapi.yaml")
            assertEquals(HttpStatusCode.OK, spec.status)
            assertTrue(spec.bodyAsText().startsWith("openapi: 3.1.0"))
        }
    }

    @Test
    fun `CORS는 설정한 origin에만 허용한다`() = api(corsOrigins = listOf("https://klasplus.example", "http://localhost:3000")) {
        val allowed = client.get("/v1/boards") { header(HttpHeaders.Origin, "https://klasplus.example") }
        assertEquals("https://klasplus.example", allowed.headers[HttpHeaders.AccessControlAllowOrigin])
        val local = client.get("/v1/boards") { header(HttpHeaders.Origin, "http://localhost:3000") }
        assertEquals("http://localhost:3000", local.headers[HttpHeaders.AccessControlAllowOrigin])
        val other = client.get("/v1/boards") { header(HttpHeaders.Origin, "https://evil.example") }
        assertNull(other.headers[HttpHeaders.AccessControlAllowOrigin])
    }

    private suspend fun ApplicationTestBuilder.register(body: String) = client.post("/v1/keywords") {
        contentType(ContentType.Application.Json)
        setBody(body)
    }

    @Test
    fun `키워드를 정규화해 등록하고 구독할 토픽 접두사를 돌려준다`() = api {
        val response = register("""{"keyword": " 수강 신청 "}""")
        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals("no-store", response.headers[HttpHeaders.CacheControl])
        val body = response.json().jsonObject
        assertEquals("수강신청", body.str("keyword"))
        assertEquals(Keywords.topicPrefix("수강신청"), body.str("topicPrefix"))
        assertEquals(HttpStatusCode.OK, register("""{"keyword": "수강신청"}""").status)
        assertEquals(listOf("수강신청"), db.read { KeywordRepository().all(it) })
    }

    @Test
    fun `잘못된 키워드는 400으로 거부한다`() = api {
        listOf(
            """{"keyword": "가"}""",
            """{"keyword": ""}""",
            """{}""",
            "not json",
            """{"keyword": "${"가".repeat(101)}"}""",
        ).forEach { body ->
            val response = register(body)
            assertEquals(HttpStatusCode.BadRequest, response.status, body)
            assertTrue(response.json().jsonObject.str("error")!!.isNotEmpty())
        }
        assertEquals(emptyList<String>(), db.read { KeywordRepository().all(it) })
    }

    @Test
    fun `등록 키워드가 상한에 닿으면 새 키워드는 503으로 거부하고 있던 키워드는 다시 등록한다`() = api(keywordLimit = 1) {
        assertEquals(HttpStatusCode.OK, register("""{"keyword": "수강신청"}""").status)
        assertEquals(HttpStatusCode.ServiceUnavailable, register("""{"keyword": "장학"}""").status)
        assertEquals(HttpStatusCode.OK, register("""{"keyword": "수강신청"}""").status)
    }

    @Test
    fun `키워드 등록 본문이 1KiB를 넘으면 413으로 거부하고 등록하지 않는다`() = api {
        val padded = """{"keyword": "수강신청", "pad": "${"x".repeat(Keywords.MAX_BODY_BYTES)}"}"""
        val response = register(padded)
        assertEquals(HttpStatusCode.PayloadTooLarge, response.status)
        assertTrue(response.json().jsonObject.str("error")!!.isNotEmpty())
        val chunked = client.post("/v1/keywords") {
            contentType(ContentType.Application.Json)
            setBody(object : OutgoingContent.WriteChannelContent() {
                override val contentType = ContentType.Application.Json
                override suspend fun writeTo(channel: ByteWriteChannel) = channel.writeFully(padded.toByteArray())
            })
        }
        assertEquals(HttpStatusCode.PayloadTooLarge, chunked.status)
        assertEquals(emptyList<String>(), db.read { KeywordRepository().all(it) })
    }

    @Test
    fun `키워드 등록 본문이 JSON이 아니면 415로 거부한다`() = api {
        val response = client.post("/v1/keywords") {
            contentType(ContentType.Text.Plain)
            setBody("""{"keyword": "수강신청"}""")
        }
        assertEquals(HttpStatusCode.UnsupportedMediaType, response.status)
        assertTrue(response.json().jsonObject.str("error")!!.isNotEmpty())
        assertEquals(emptyList<String>(), db.read { KeywordRepository().all(it) })
    }

    @Test
    fun `CORS는 키워드 등록 POST도 허용한다`() = api(corsOrigins = listOf("https://klasplus.example")) {
        val preflight = client.options("/v1/keywords") {
            header(HttpHeaders.Origin, "https://klasplus.example")
            header(HttpHeaders.AccessControlRequestMethod, "POST")
            header(HttpHeaders.AccessControlRequestHeaders, "content-type")
        }
        assertEquals(HttpStatusCode.OK, preflight.status)
        assertEquals("https://klasplus.example", preflight.headers[HttpHeaders.AccessControlAllowOrigin])
    }
}
