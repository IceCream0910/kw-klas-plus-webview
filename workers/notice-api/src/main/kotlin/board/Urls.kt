package board

import java.net.URI

private const val SCHOOL_DOMAIN = "kw.ac.kr"

fun isExternalUrl(url: String): Boolean {
    val host = runCatching { URI(url).host }.getOrNull()?.lowercase() ?: return true
    return host != SCHOOL_DOMAIN && !host.endsWith(".$SCHOOL_DOMAIN")
}
