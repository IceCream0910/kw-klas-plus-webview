package board

import kotlinx.serialization.Serializable
import time.LocalDateSerializer
import java.time.LocalDate

@Serializable
data class Notice(
    val boardId: String,
    val id: String,
    val title: String,
    val url: String,
    @Serializable(with = LocalDateSerializer::class) val postedAt: LocalDate,
    val isPinned: Boolean,
    val category: String? = null,
    val author: String? = null,
    @Serializable(with = LocalDateSerializer::class) val modifiedAt: LocalDate? = null,
    val hasAttachment: Boolean? = null,
    val views: Int? = null,
)
