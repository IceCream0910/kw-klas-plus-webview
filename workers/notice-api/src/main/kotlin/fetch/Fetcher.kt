package fetch

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.java.Java
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsBytes
import io.ktor.http.HttpHeaders
import java.nio.charset.Charset
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

const val USER_AGENT = "KLASPlusNoticeBot/1.0 (+https://github.com/IceCream0910/kw-klas-plus)"

sealed interface FetchResult {
    data class Success(val body: String) : FetchResult
    data class Failure(val status: Int?, val message: String) : FetchResult
}

interface HttpFetcher {
    suspend fun get(url: String, charset: String): FetchResult
}

fun createHttpClient(engine: HttpClientEngine = Java.create(), timeout: Duration = 20.seconds): HttpClient =
    HttpClient(engine) {
        expectSuccess = false
        followRedirects = true
        install(HttpTimeout) {
            requestTimeoutMillis = timeout.inWholeMilliseconds
            connectTimeoutMillis = timeout.inWholeMilliseconds
        }
    }

class KtorFetcher(
    private val client: HttpClient,
    private val retries: Int = 2,
    private val retryDelay: Duration = 5.seconds,
    private val sleeper: Sleeper = Sleeper.Real,
) : HttpFetcher {
    override suspend fun get(url: String, charset: String): FetchResult {
        var last: FetchResult.Failure? = null
        repeat(retries + 1) { attempt ->
            if (attempt > 0) sleeper.sleep(retryDelay)
            when (val result = attempt(url, charset)) {
                is FetchResult.Success -> return result
                is FetchResult.Failure -> {
                    last = result
                    if (result.status != null && result.status < 500) return result
                }
            }
        }
        return last!!
    }

    private suspend fun attempt(url: String, charset: String): FetchResult = try {
        val response = client.get(url) { header(HttpHeaders.UserAgent, USER_AGENT) }
        val status = response.status.value
        if (status in 200..299) {
            FetchResult.Success(String(response.bodyAsBytes(), Charset.forName(charset)))
        } else {
            FetchResult.Failure(status, "HTTP $status")
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        FetchResult.Failure(null, e.message ?: e.javaClass.simpleName)
    }
}
