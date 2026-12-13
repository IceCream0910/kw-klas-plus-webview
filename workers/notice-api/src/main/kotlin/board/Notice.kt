package board

import java.time.LocalDate

data class Notice(
    val boardId: String,
    val id: String,
    val title: String,
    val url: String,
    val postedAt: LocalDate,
    val isPinned: Boolean,
    val category: String? = null,
)
