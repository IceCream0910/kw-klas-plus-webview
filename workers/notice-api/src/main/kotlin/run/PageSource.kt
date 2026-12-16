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

class FetchException(val status: Int?, message: String) : Exception(message)

interface PageSource {
    suspend fun fetchPage(board: Board, page: Int, category: KwCategory? = null): List<Notice>
    suspend fun fetchTitle(board: Board, notice: Notice): String?
}

class HttpPageSource(private val http: HttpFetcher, private val pacer: Pacer) : PageSource {
    override suspend fun fetchPage(board: Board, page: Int, category: KwCategory?): List<Notice> {
        if (board.type != BoardType.WIX_SITEMAP) return NoticeParsers.create(board).parse(get(board.pageUrl(page, category), board))
        val parser = WixSitemapParser(board)
        return parser.noticeSitemapUrls(get(board.url, board)).flatMap { parser.parse(get(it, board)) }
    }

    override suspend fun fetchTitle(board: Board, notice: Notice): String? {
        if (board.type != BoardType.WIX_SITEMAP) return null
        return try {
            WixSitemapParser(board).parseTitle(get(notice.url, board))
        } catch (e: FetchException) {
            null
        }
    }

    private suspend fun get(url: String, board: Board): String {
        pacer.betweenRequests()
        return when (val result = http.get(url, board.charset)) {
            is FetchResult.Success -> result.body
            is FetchResult.Failure -> throw FetchException(result.status, result.message)
        }
    }
}
