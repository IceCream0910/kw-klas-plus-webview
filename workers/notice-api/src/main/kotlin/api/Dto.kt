package api

import kotlinx.serialization.Serializable

@Serializable
data class BoardsResponse(val boards: List<BoardDto>, val departmentsWithoutBoard: List<DepartmentWithoutBoardDto>)

@Serializable
data class BoardDto(
    val boardId: String,
    val name: String,
    val kind: String,
    val college: String?,
    val topic: String?,
    val external: Boolean,
    val categories: List<CategoryDto>,
    val departments: List<String>,
    val fields: FieldsDto,
)

@Serializable
data class DepartmentWithoutBoardDto(val name: String, val college: String?)

@Serializable
data class CategoryDto(val key: String, val name: String, val topic: String, val updatedTopic: String, val defaultSubscribed: Boolean)

@Serializable
data class FieldsDto(val author: Boolean, val modifiedAt: Boolean, val hasAttachment: Boolean, val views: Boolean)

@Serializable
data class NoticesResponse(val items: List<NoticeDto>, val nextCursor: String?)

@Serializable
data class NoticeDto(
    val boardId: String,
    val noticeId: String,
    val title: String,
    val url: String,
    val category: String?,
    val categoryKey: String?,
    val author: String?,
    val postedAt: String,
    val modifiedAt: String?,
    val hasAttachment: Boolean?,
    val views: Int?,
    val isPinned: Boolean,
    val external: Boolean,
)

@Serializable
data class KeywordResponse(val keyword: String, val topicPrefix: String)

@Serializable
data class HealthResponse(val status: String, val lastRunAt: String?)

@Serializable
data class ErrorResponse(val error: String)
