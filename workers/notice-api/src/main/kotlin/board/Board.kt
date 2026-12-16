package board

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class BoardKind {
    @SerialName("main") MAIN,
    @SerialName("department") DEPARTMENT,
    @SerialName("college") COLLEGE,
}

@Serializable
enum class BoardType(val configName: String) {
    @SerialName("kw-main") KW_MAIN("kw-main"),
    @SerialName("type-a") TYPE_A("type-a"),
    @SerialName("type-b") TYPE_B("type-b"),
    @SerialName("wix-rss") WIX_RSS("wix-rss"),
    @SerialName("wix-sitemap") WIX_SITEMAP("wix-sitemap"),
    @SerialName("chem-cms") CHEM_CMS("chem-cms"),
}

@Serializable
data class KwCategory(
    val name: String,
    val srCategoryId: Int,
    val key: String,
    val topic: String,
    val defaultSubscribed: Boolean = false,
)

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
) {
    fun categoryByName(name: String): KwCategory? = categories.firstOrNull { it.name == name }
}
