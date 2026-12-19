package board

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

@Serializable
enum class BoardKind {
    @SerialName("main")
    MAIN,

    @SerialName("department")
    DEPARTMENT,

    @SerialName("college")
    COLLEGE,
}

@Serializable
enum class BoardType(val configName: String) {
    @SerialName("kw-main")
    KW_MAIN("kw-main"),

    @SerialName("type-a")
    TYPE_A("type-a"),

    @SerialName("type-b")
    TYPE_B("type-b"),

    @SerialName("wix-rss")
    WIX_RSS("wix-rss"),

    @SerialName("wix-sitemap")
    WIX_SITEMAP("wix-sitemap"),

    @SerialName("chem-cms")
    CHEM_CMS("chem-cms"),
}

@Serializable
data class KwCategory(val name: String, val srCategoryId: Int, val key: String, val topic: String, val defaultSubscribed: Boolean = false)

// 학과 게시판이 없는 학과. college는 대신 구독할 단과대 게시판이고 없으면 null.
@Serializable
data class DepartmentWithoutBoard(val name: String, val college: String? = null)

@Serializable
data class Board(
    val boardId: String,
    val name: String,
    val kind: BoardKind,
    val type: BoardType,
    val url: String,
    val listUrl: String? = null,
    val topic: String? = null,
    val siteType: String? = null,
    val charset: String = "UTF-8",
    val college: String? = null,
    val excludeIdsFrom: List<String> = emptyList(),
    val categories: List<KwCategory> = emptyList(),
    @SerialName("pollInterval") val pollIntervalText: String? = null,
    val departments: List<String> = emptyList(),
) {
    val departmentNames: List<String>
        get() = departments.ifEmpty { if (kind == BoardKind.DEPARTMENT) listOf(name) else emptyList() }

    fun categoryByName(name: String): KwCategory? = categories.firstOrNull { it.name == name }

    val pollInterval: Duration
        get() = pollIntervalText?.let { requireNotNull(Duration.parseOrNull(it)) { "$boardId: 조회 주기 형식이 틀렸습니다: $it" } }
            ?: if (kind == BoardKind.MAIN) MAIN_POLL_INTERVAL else BOARD_POLL_INTERVAL

    companion object {
        val MAIN_POLL_INTERVAL = 10.minutes
        val BOARD_POLL_INTERVAL = 60.minutes
        val MIN_POLL_INTERVAL = 5.minutes
    }
}
