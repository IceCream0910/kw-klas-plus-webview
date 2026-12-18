package fetch

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class KtorFetcherTest {
    private val sleeps = mutableListOf<Duration>()
    private val sleeper = Sleeper { sleeps += it }

    private fun fetcher(engine: MockEngine, timeout: Duration = 20.seconds) =
        KtorFetcher(createHttpClient(engine, timeout), sleeper = sleeper)

    @Test
    fun `봇 User-Agent로 요청하고 설정한 문자셋으로 읽는다`() = runBlocking {
        var userAgent: String? = null
        val engine = MockEngine { request ->
            userAgent = request.headers["User-Agent"]
            respond("<p>영어산업학과</p>".toByteArray(charset("x-windows-949")), HttpStatusCode.OK)
        }
        val result = fetcher(engine).get("https://english.kw.ac.kr/", "x-windows-949")
        assertEquals("KLASPlusNoticeBot/1.0", userAgent)
        assertEquals(FetchResult.Success("<p>영어산업학과</p>"), result)
    }

    @Test
    fun `5xx는 두 번 다시 시도한다`() = runBlocking {
        var calls = 0
        val engine = MockEngine {
            calls++
            if (calls < 3) respondError(HttpStatusCode.BadGateway) else respond("ok")
        }
        assertEquals(FetchResult.Success("ok"), fetcher(engine).get("https://ce.kw.ac.kr/", "UTF-8"))
        assertEquals(3, calls)
        assertEquals(2, sleeps.size)
    }

    @Test
    fun `재시도를 다 쓰면 마지막 상태 코드로 실패한다`() = runBlocking {
        var calls = 0
        val engine = MockEngine {
            calls++
            respondError(HttpStatusCode.ServiceUnavailable)
        }
        val result = fetcher(engine).get("https://ce.kw.ac.kr/", "UTF-8")
        assertEquals(3, calls)
        assertEquals(503, (result as FetchResult.Failure).status)
    }

    @Test
    fun `4xx는 다시 시도하지 않는다`() = runBlocking {
        var calls = 0
        val engine = MockEngine {
            calls++
            respondError(HttpStatusCode.BadRequest)
        }
        val result = fetcher(engine).get("https://www.kw.ac.kr/", "UTF-8")
        assertEquals(1, calls)
        assertEquals(400, (result as FetchResult.Failure).status)
    }

    @Test
    fun `네트워크 오류도 다시 시도하고 실패를 돌려준다`() = runBlocking {
        var calls = 0
        val engine = MockEngine {
            calls++
            throw IOException("connection reset")
        }
        val result = fetcher(engine).get("https://ce.kw.ac.kr/", "UTF-8")
        assertEquals(3, calls)
        assertIs<FetchResult.Failure>(result)
        assertEquals(null, result.status)
    }

    @Test
    fun `타임아웃을 넘기면 실패한다`() = runBlocking {
        val engine = MockEngine {
            delay(2.seconds)
            respond("late")
        }
        val result = fetcher(engine, timeout = 100.milliseconds).get("https://ce.kw.ac.kr/", "UTF-8")
        assertIs<FetchResult.Failure>(result)
    }
}
