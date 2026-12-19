package board

import board.parser.ChemCmsParser
import board.parser.KwMainParser
import board.parser.TypeAParser
import board.parser.TypeBParser
import board.parser.WixRssParser
import board.parser.WixSitemapParser

object NoticeParsers {
    fun create(board: Board): NoticeParser = when (board.type) {
        BoardType.KW_MAIN -> KwMainParser(board)
        BoardType.TYPE_A -> TypeAParser(board)
        BoardType.TYPE_B -> TypeBParser(board)
        BoardType.WIX_RSS -> WixRssParser(board)
        BoardType.WIX_SITEMAP -> WixSitemapParser(board)
        BoardType.CHEM_CMS -> ChemCmsParser(board)
    }
}
