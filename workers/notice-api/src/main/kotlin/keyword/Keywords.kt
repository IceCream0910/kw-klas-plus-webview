package keyword

import java.security.MessageDigest
import java.text.Normalizer
import java.util.Locale

object Keywords {
    const val MIN_LENGTH = 2
    const val MAX_LENGTH = 20
    const val MAX_INPUT_LENGTH = 100

    // 등록 요청 본문 상한. 키워드 100자(UTF-8로 최대 400바이트)와 JSON 틀을 담고도 남는다.
    const val MAX_BODY_BYTES = 1024

    // 등록 키워드 전체 상한. 넘으면 새 키워드만 거부한다.
    const val LIMIT = 10_000

    // 키워드는 그것을 쓰는 모든 기기가 함께 쓰므로 짧게 만료하면 앱을 한동안 열지 않은 사용자의 알림이 말없이 끊긴다.
    // Android는 270일 동안 활동이 없으면 FCM이 토큰과 토픽 구독을 만료시키므로 그보다 길게 둔다.
    val TTL: java.time.Duration = java.time.Duration.ofDays(365)

    private val WHITESPACE = Regex("""[\s\p{Z}]+""")

    // 띄어쓰기와 대소문자를 무시하고 맞추므로 키워드와 제목을 같은 규칙으로 정규화한다.
    // NFKC로 전각 영문·숫자를 반각으로 모으고, 전각 공백과 NBSP 같은 유니코드 공백도 지운다.
    private fun fold(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFKC).lowercase(Locale.ROOT).replace(WHITESPACE, "")

    fun normalize(raw: String): String? {
        if (raw.length > MAX_INPUT_LENGTH) return null
        val key = fold(raw)
        if (key.length !in MIN_LENGTH..MAX_LENGTH) return null
        if (key.any { Character.isISOControl(it) || Character.getType(it) == Character.FORMAT.toInt() }) return null
        return key
    }

    // 키워드가 많아도 제목은 한 번만 정규화한다.
    fun matching(title: String, keywords: List<String>): List<String> {
        val folded = fold(title)
        return keywords.filter { it in folded }
    }

    // FCM 토픽 이름에 한글을 쓸 수 없어 정규화한 키워드의 SHA-256 앞 16바이트를 쓴다.
    fun topicPrefix(keyword: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(keyword.toByteArray(Charsets.UTF_8))
        return "notice-q-" + digest.take(16).joinToString("") { "%02x".format(it) }
    }

    fun topic(keyword: String, boardId: String): String = "${topicPrefix(keyword)}-$boardId"
}
