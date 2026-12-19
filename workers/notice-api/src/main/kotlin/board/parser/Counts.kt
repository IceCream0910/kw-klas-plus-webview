package board.parser

internal fun parseCount(text: String): Int? = text.filter(Char::isDigit).toIntOrNull()
