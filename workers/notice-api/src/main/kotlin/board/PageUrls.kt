package board

const val MAX_PAGES = 3

val Board.maxPages: Int
    get() = when (type) {
        BoardType.WIX_RSS, BoardType.WIX_SITEMAP -> 1
        else -> MAX_PAGES
    }

fun Board.pageUrl(page: Int): String {
    require(page in 1..maxPages) { "$boardId: 페이지 범위를 벗어났습니다: $page" }
    return when (type) {
        BoardType.KW_MAIN -> if (page == 1) url else "$url?tpage=$page"
        BoardType.TYPE_A -> if (page == 1) url else "$url?CURRENT_PAGE=$page"
        BoardType.CHEM_CMS -> if (page == 1) url else "$url?page=$page"
        BoardType.TYPE_B -> typeBPageUrl(page)
        BoardType.WIX_RSS, BoardType.WIX_SITEMAP -> url
    }
}

private fun Board.typeBPageUrl(page: Int): String {
    val siteType = siteType
    return when {
        page == 1 && siteType.isNullOrEmpty() -> url
        page == 1 -> "$url?site_type=$siteType"
        siteType == null -> "$url?page=$page"
        else -> "$url?page=$page&site_type=$siteType"
    }
}
