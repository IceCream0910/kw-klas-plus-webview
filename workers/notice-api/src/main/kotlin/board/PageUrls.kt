package board

const val MAX_PAGES = 3
const val MAX_PAGES_SORTED_BY_MODIFIED = 5
const val BACKFILL_PAGES = 5

val Board.isSortedByModified: Boolean get() = type == BoardType.KW_MAIN

val Board.maxPages: Int
    get() = when {
        isSinglePage -> 1
        isSortedByModified -> MAX_PAGES_SORTED_BY_MODIFIED
        else -> MAX_PAGES
    }

val Board.isSinglePage: Boolean get() = type == BoardType.WIX_RSS || type == BoardType.WIX_SITEMAP

fun Board.pageUrl(page: Int, category: KwCategory? = null): String {
    val last = if (isSinglePage) 1 else maxOf(maxPages, BACKFILL_PAGES)
    require(page in 1..last) { "$boardId: 페이지 범위를 벗어났습니다: $page" }
    require(category == null || type == BoardType.KW_MAIN) { "$boardId: 카테고리 목록은 전체 공지에만 있습니다" }
    return when (type) {
        BoardType.KW_MAIN -> kwPageUrl(page, category)
        BoardType.TYPE_A -> if (page == 1) url else "$url?CURRENT_PAGE=$page"
        BoardType.CHEM_CMS -> if (page == 1) url else "$url?page=$page"
        BoardType.TYPE_B -> typeBPageUrl(page)
        BoardType.WIX_RSS, BoardType.WIX_SITEMAP -> url
    }
}

// 학교 사이트의 페이지 링크가 tpage와 srCategoryId를 함께 쓴다(kw fixture).
private fun Board.kwPageUrl(page: Int, category: KwCategory?): String {
    val params = listOfNotNull(
        "tpage=$page".takeIf { page > 1 },
        category?.let { "srCategoryId=${it.srCategoryId}" },
    )
    return if (params.isEmpty()) url else "$url?${params.joinToString("&")}"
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
