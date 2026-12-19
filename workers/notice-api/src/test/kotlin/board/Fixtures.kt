package board

import java.nio.charset.Charset

object Fixtures {
    fun read(path: String, charset: String = "UTF-8"): String {
        val stream = requireNotNull(javaClass.getResourceAsStream("/fixtures/$path")) { "fixture가 없습니다: $path" }
        return stream.use { String(it.readBytes(), Charset.forName(charset)) }
    }
}

fun testBoard(
    boardId: String,
    type: BoardType,
    url: String,
    kind: BoardKind = BoardKind.DEPARTMENT,
    siteType: String? = null,
    charset: String = "UTF-8",
) = Board(
    boardId = boardId,
    name = boardId,
    kind = kind,
    type = type,
    url = url,
    topic = if (kind == BoardKind.MAIN) null else "notice-$boardId",
    siteType = siteType,
    charset = charset,
)
