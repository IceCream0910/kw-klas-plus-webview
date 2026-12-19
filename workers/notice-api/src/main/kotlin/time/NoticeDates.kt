package time

import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

val KST: ZoneId = ZoneId.of("Asia/Seoul")

object NoticeDates {
    private val iso = Regex("""\d{4}-\d{2}-\d{2}""")
    private val shortDotted = Regex("""(\d{2})\.(\d{2})\.(\d{2})""")

    fun parseIso(text: String): LocalDate {
        val value = text.trim()
        require(iso.matches(value)) { "YYYY-MM-DD 형식이 아닙니다: $value" }
        return LocalDate.parse(value)
    }

    fun parseShortDotted(text: String): LocalDate {
        val match = requireNotNull(shortDotted.matchEntire(text.trim())) { "YY.MM.DD 형식이 아닙니다: $text" }
        val (year, month, day) = match.destructured
        return LocalDate.of(2000 + year.toInt(), month.toInt(), day.toInt())
    }

    fun parseRfc822(text: String): LocalDate = try {
        ZonedDateTime.parse(text.trim(), DateTimeFormatter.RFC_1123_DATE_TIME).withZoneSameInstant(KST).toLocalDate()
    } catch (e: DateTimeParseException) {
        throw IllegalArgumentException("RFC 822 형식이 아닙니다: $text", e)
    }

    fun parseLastmod(text: String): LocalDate {
        val value = text.trim()
        if (iso.matches(value)) return LocalDate.parse(value)
        return try {
            OffsetDateTime.parse(value).atZoneSameInstant(KST).toLocalDate()
        } catch (e: DateTimeParseException) {
            throw IllegalArgumentException("lastmod 형식이 아닙니다: $value", e)
        }
    }
}
