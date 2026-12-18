package api

import board.Board
import board.BoardConfig
import board.BoardKind
import board.Notice
import board.isExternalUrl
import db.Cursor
import db.Database
import db.KeywordRegistration
import db.KeywordRepository
import db.NoticeQuery
import db.NoticeRepository
import db.ProvidedFields
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.Parameters
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.plugins.cors.routing.CORS
import io.ktor.server.plugins.swagger.swaggerUI
import io.ktor.server.request.contentLength
import io.ktor.server.request.contentType
import io.ktor.server.request.receiveChannel
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.routing.RoutingCall
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import io.ktor.utils.io.readRemaining
import keyword.Keywords
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.io.readByteArray
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import push.MessageBuilder
import time.Clock
import java.net.URI
import java.time.Duration
import java.time.Instant

data class ApiContext(
    val config: BoardConfig,
    val db: Database,
    val clock: Clock,
    val lastRunAt: () -> Instant?,
    val corsOrigins: List<String> = emptyList(),
    val docs: Boolean = false,
    val keywordLimit: Int = Keywords.LIMIT,
    val notices: NoticeRepository = NoticeRepository(),
    val keywordStore: KeywordRepository = KeywordRepository(),
)

private class BadRequest(message: String) : Exception(message)

private const val DEFAULT_LIMIT = 20
private const val MAX_LIMIT = 100
private const val MAX_QUERY_LENGTH = 100
private val STALE_AFTER: Duration = Duration.ofMinutes(45)

fun Application.noticeApi(context: ApiContext) {
    install(ContentNegotiation) { json() }
    if (context.corsOrigins.isNotEmpty()) {
        install(CORS) {
            allowMethod(HttpMethod.Get)
            allowMethod(HttpMethod.Post)
            allowHeader(HttpHeaders.ContentType)
            context.corsOrigins.forEach { origin ->
                val uri = URI(origin)
                allowHost(uri.authority, schemes = listOf(uri.scheme))
            }
        }
    }
    val boards = context.config.boards.associateBy { it.boardId }

    routing {
        if (context.docs) swaggerUI(path = "docs", swaggerFile = "openapi.yaml")
        get("/v1/boards") {
            val fields = withContext(Dispatchers.IO) { context.db.read { context.notices.providedFields(it) } }
            call.respondCached(
                BoardsResponse(
                    boards = context.config.boards.map { it.toDto(fields[it.boardId] ?: ProvidedFields.NONE) },
                    departmentsWithoutBoard = context.config.departmentsWithoutBoard.map { DepartmentWithoutBoardDto(it.name, it.college) },
                ),
            )
        }
        get("/v1/notices") {
            call.respondNotices(context, boards) { params, query -> query.copy(categories = categoryNames(params, context.config)) }
        }
        get("/v1/notices/search") {
            call.respondNotices(context, boards) { params, query ->
                val text = params["q"]?.trim().orEmpty()
                if (text.isEmpty() || text.length > MAX_QUERY_LENGTH) throw BadRequest("q는 1~${MAX_QUERY_LENGTH}자여야 합니다")
                query.copy(text = text)
            }
        }
        post("/v1/keywords") { call.registerKeyword(context) }
        get("/health") {
            call.response.header(HttpHeaders.CacheControl, "no-store")
            val lastRun = context.lastRunAt()
            val dbOk = runCatching {
                withContext(Dispatchers.IO) { context.db.read { it.createStatement().use { st -> st.execute("SELECT 1") } } }
            }.isSuccess
            val status = when {
                !dbOk -> "db_error"
                lastRun == null || Duration.between(lastRun, context.clock.now()) > STALE_AFTER -> "stale"
                else -> "ok"
            }
            call.respond(
                if (status ==
                    "ok"
                ) {
                    HttpStatusCode.OK
                } else {
                    HttpStatusCode.ServiceUnavailable
                },
                HealthResponse(status, lastRun?.toString()),
            )
        }
    }
}

// Content-Length가 없거나 거짓인 요청도 상한까지만 읽는다. 넘으면 null.
private suspend fun RoutingCall.readBoundedBody(limit: Int): ByteArray? {
    if ((request.contentLength() ?: 0) > limit) return null
    val bytes = receiveChannel().readRemaining(limit + 1L).readByteArray()
    return bytes.takeIf { it.size <= limit }
}

// 키워드와 요청자를 함께 남기지 않도록 이 경로는 로그를 쓰지 않는다.
private suspend fun RoutingCall.registerKeyword(context: ApiContext) {
    response.header(HttpHeaders.CacheControl, "no-store")
    if (!request.contentType().match(ContentType.Application.Json)) {
        respond(HttpStatusCode.UnsupportedMediaType, ErrorResponse("Content-Type은 application/json이어야 합니다"))
        return
    }
    val bytes = readBoundedBody(Keywords.MAX_BODY_BYTES)
    if (bytes == null) {
        respond(HttpStatusCode.PayloadTooLarge, ErrorResponse("본문은 ${Keywords.MAX_BODY_BYTES}바이트를 넘을 수 없습니다"))
        return
    }
    val raw = runCatching {
        (Json.parseToJsonElement(bytes.decodeToString()) as? JsonObject)?.get("keyword")?.jsonPrimitive?.takeIf { it.isString }?.content
    }
        .getOrNull()
    val keyword = raw?.let(Keywords::normalize)
    if (keyword == null) {
        respond(
            HttpStatusCode.BadRequest,
            ErrorResponse("keyword는 공백을 뺀 ${Keywords.MIN_LENGTH}~${Keywords.MAX_LENGTH}자 문자열이어야 합니다"),
        )
        return
    }
    val result = withContext(Dispatchers.IO) {
        context.db.transaction { context.keywordStore.register(it, keyword, context.clock.now(), context.keywordLimit) }
    }
    if (result == KeywordRegistration.LIMIT_REACHED) {
        respond(HttpStatusCode.ServiceUnavailable, ErrorResponse("등록할 수 있는 키워드 수를 넘었습니다"))
        return
    }
    respond(KeywordResponse(keyword, Keywords.topicPrefix(keyword)))
}

private suspend fun RoutingCall.respondNotices(
    context: ApiContext,
    boards: Map<String, Board>,
    refine: (Parameters, NoticeQuery) -> NoticeQuery,
) {
    val page = try {
        val params = request.queryParameters
        val query = refine(params, baseQuery(params, boards))
        withContext(Dispatchers.IO) { context.db.read { context.notices.query(it, query) } }
    } catch (e: BadRequest) {
        respond(HttpStatusCode.BadRequest, ErrorResponse(e.message.orEmpty()))
        return
    }
    respondCached(NoticesResponse(page.items.map { it.notice.toDto(boards.getValue(it.notice.boardId)) }, page.next?.encode()))
}

private fun baseQuery(params: Parameters, boards: Map<String, Board>): NoticeQuery {
    val selected = params["boards"]?.let { raw ->
        val ids = raw.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        if (ids.isEmpty()) throw BadRequest("boards가 비어 있습니다")
        ids.firstOrNull { it !in boards }?.let { throw BadRequest("모르는 게시판입니다: $it") }
        ids
    } ?: boards.keys
    val limit = params["limit"]?.let { raw ->
        raw.toIntOrNull()?.takeIf { it in 1..MAX_LIMIT } ?: throw BadRequest("limit은 1~${MAX_LIMIT} 사이 숫자여야 합니다")
    } ?: DEFAULT_LIMIT
    val cursor = params["cursor"]?.let { Cursor.decode(it) ?: throw BadRequest("cursor가 올바르지 않습니다") }
    val pinnedFirst = when (params["pinned"]) {
        null -> false
        "first" -> true
        else -> throw BadRequest("pinned는 first만 쓸 수 있습니다")
    }
    return NoticeQuery(boards = selected, pinnedFirst = pinnedFirst, cursor = cursor, limit = limit)
}

private fun categoryNames(params: Parameters, config: BoardConfig): Set<String>? {
    val key = params["category"] ?: return null
    val category = config.boards.filter { it.kind == BoardKind.MAIN }.flatMap { it.categories }.firstOrNull { it.key == key }
        ?: throw BadRequest("모르는 카테고리입니다: $key")
    return setOf(category.name)
}

private suspend inline fun <reified T : Any> RoutingCall.respondCached(body: T) {
    response.header(HttpHeaders.CacheControl, "public, max-age=60")
    respond(body)
}

private fun Board.toDto(fields: ProvidedFields) = BoardDto(
    boardId = boardId,
    name = name,
    kind = when (kind) {
        BoardKind.MAIN -> "main"
        BoardKind.DEPARTMENT -> "department"
        BoardKind.COLLEGE -> "college"
    },
    college = college,
    topic = topic,
    external = isExternalUrl(url),
    categories = categories.map { CategoryDto(it.key, it.name, it.topic, MessageBuilder.updatedTopic(it.topic), it.defaultSubscribed) },
    departments = departmentNames,
    fields = FieldsDto(fields.author, fields.modifiedAt, fields.hasAttachment, fields.views),
)

private fun Notice.toDto(board: Board) = NoticeDto(
    boardId = boardId,
    noticeId = id,
    title = title,
    url = url,
    category = category,
    categoryKey = category?.let { board.categoryByName(it)?.key },
    author = author,
    postedAt = postedAt.toString(),
    modifiedAt = modifiedAt?.toString(),
    hasAttachment = hasAttachment,
    views = views,
    isPinned = isPinned,
    external = isExternalUrl(url),
)
