package run

import board.Board
import board.BoardType
import board.KwCategory
import board.Notice
import board.NoticeParsers
import board.pageUrl
import board.parser.WixSitemapParser
import fetch.FetchResult
import fetch.HttpFetcher
import fetch.Pacer

open class FetchException(val status: Int?, message: String) : Exception(message)

// 받은 페이지를 파서가 읽지 못한 경우. 학교 사이트 구조가 바뀐 것이라 첫 실패에 경고한다.
class ParseException(message: String) : FetchException(status = null, message)

interface PageSource {
    suspend fun fetchPage(board: Board, page: Int, category: KwCategory? = null): List<Notice>
    suspend fun fetchTitle(board: Board, notice: Notice): String?
}

class HttpPageSource(private val http: HttpFetcher, private val pacer: Pacer) : PageSource {
    override suspend fun fetchPage(board: Board, page: Int, category: KwCategory?): List<Notice> {
        if (board.type != BoardType.WIX_SITEMAP) {
            val html = get(board.pageUrl(page, category), board)
            return parsing { NoticeParsers.create(board).parse(html) }
        }
        val parser = WixSitemapParser(board)
        val index = get(board.url, board)
        return parsing { parser.noticeSitemapUrls(index) }.flatMap { url ->
            val xml = get(url, board)
            parsing { parser.parse(xml) }
        }
    }

    override suspend fun fetchTitle(board: Board, notice: Notice): String? {
        if (board.type != BoardType.WIX_SITEMAP) return null
        return try {
            WixSitemapParser(board).parseTitle(get(notice.url, board))
        } catch (e: FetchException) {
            null
        }
    }

    private fun <T> parsing(block: () -> T): T = try {
        block()
    } catch (e: RuntimeException) {
        throw ParseException("파싱 실패: ${e.javaClass.simpleName} ${e.message.orEmpty()}".trim())
    }

    private suspend fun get(url: String, board: Board): String {
        pacer.betweenRequests()
        return when (val result = http.get(url, board.charset)) {
            is FetchResult.Success -> result.body
            is FetchResult.Failure -> throw FetchException(result.status, result.message)
        }
    }
}
