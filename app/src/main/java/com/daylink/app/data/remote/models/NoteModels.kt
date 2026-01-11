package com.daylink.app.data.remote.models

import com.daylink.app.data.local.entities.NoteEntity
import com.daylink.app.data.local.enums.NoteColor
import com.daylink.app.data.local.enums.SyncStatus
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.datetime.Instant

/**
 * API response DTO for a full note
 */
@Serializable
data class NoteDto(
    val id: String,
    val title: String,
    val content: String,
    val color: String,
    val tags: List<String>,
    @SerialName("is_pinned") val isPinned: Boolean,
    @SerialName("space_id") val spaceId: String,
    @SerialName("created_by") val createdBy: String?,
    @SerialName("created_at") val createdAt: String, // ISO 8601
    @SerialName("updated_at") val updatedAt: String  // ISO 8601
) {
    /**
     * Convert to Room entity
     */
    fun toEntity(workspaceId: String): NoteEntity {
        return NoteEntity(
            id = id,
            workspaceId = workspaceId,
            spaceId = spaceId,
            title = title,
            content = content,
            color = NoteColor.fromString(color),
            tags = tags,
            isPinned = isPinned,
            createdBy = createdBy,
            createdAt = Instant.parse(createdAt).toEpochMilliseconds(),
            updatedAt = Instant.parse(updatedAt).toEpochMilliseconds(),
            syncStatus = SyncStatus.SYNCED,
            localId = null
        )
    }
}

/**
 * API response DTO for lightweight note list item
 */
@Serializable
data class NoteListItemDto(
    val id: String,
    val title: String,
    val preview: String,
    val color: String,
    val tags: List<String>,
    @SerialName("is_pinned") val isPinned: Boolean,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String
)

/**
 * API response DTO for paginated note list
 */
@Serializable
data class NoteListResponse(
    val items: List<NoteListItemDto>,
    val total: Int,
    @SerialName("next_cursor") val nextCursor: String?
)

/**
 * API request DTO for creating a note
 */
@Serializable
data class CreateNoteRequest(
    val title: String,
    val content: String = "",
    val color: String = "default",
    val tags: List<String> = emptyList(),
    @SerialName("is_pinned") val isPinned: Boolean = false
)

/**
 * API request DTO for updating a note (partial update)
 */
@Serializable
data class UpdateNoteRequest(
    val title: String? = null,
    val content: String? = null,
    val color: String? = null,
    val tags: List<String>? = null,
    @SerialName("is_pinned") val isPinned: Boolean? = null
)

/**
 * Extension function to convert entity to API format
 */
fun NoteEntity.toDto(): NoteDto {
    return NoteDto(
        id = id,
        title = title,
        content = content,
        color = color.name.lowercase(),
        tags = tags,
        isPinned = isPinned,
        spaceId = spaceId,
        createdBy = createdBy,
        createdAt = Instant.fromEpochMilliseconds(createdAt).toString(),
        updatedAt = Instant.fromEpochMilliseconds(updatedAt).toString()
    )
}
