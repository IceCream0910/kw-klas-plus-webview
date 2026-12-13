package push

import org.jsoup.parser.Parser

object TitleCleaner {
    private val leadingNotice = Regex("""^(\s*(\[+공지]+|★)\s*)+""")
    private val whitespace = Regex("""\s+""")

    fun clean(raw: String): String =
        Parser.unescapeEntities(raw, false)
            .replace("★중요★", "")
            .replace(leadingNotice, "")
            .replace("★", "")
            .replace(whitespace, " ")
            .trim()

    fun truncate(text: String, maxLength: Int): String =
        if (text.length <= maxLength) text else text.take(maxLength - 1).trimEnd() + "…"
}
