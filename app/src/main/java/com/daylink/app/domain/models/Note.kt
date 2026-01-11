package com.daylink.app.domain.models

import com.daylink.app.data.local.entities.NoteEntity
import com.daylink.app.data.local.enums.NoteColor
import com.daylink.app.data.local.enums.SyncStatus
import com.daylink.app.data.local.constants.NoteConstants

/**
 * Domain model for Note (business logic layer).
 * Decoupled from database entity for clean architecture.
 */
data class Note(
    val id: String,
    val workspaceId: String,
    val spaceId: String,
    val title: String,
    val content: String,
    val color: NoteColor,
    val tags: List<String>,
    val isPinned: Boolean,
    val createdBy: String?,
    val createdAt: Long,
    val updatedAt: Long,
    val syncStatus: SyncStatus,
    val isLocal: Boolean
) {
    /**
     * Generate preview for list view (first 150 chars)
     */
    val preview: String
        get() = content
            .take(NoteConstants.PREVIEW_LENGTH)
            .replace(Regex("\\s+"), " ")
            .trim()
            .let { if (content.length > NoteConstants.PREVIEW_LENGTH) "$it..." else it }

    /**
     * Check if note has unsaved changes
     */
    val isPendingSync: Boolean
        get() = syncStatus != SyncStatus.SYNCED

    companion object {
        fun fromEntity(entity: NoteEntity): Note = Note(
            id = entity.id,
            workspaceId = entity.workspaceId,
            spaceId = entity.spaceId,
            title = entity.title,
            content = entity.content,
            color = entity.color,
            tags = entity.tags,
            isPinned = entity.isPinned,
            createdBy = entity.createdBy,
            createdAt = entity.createdAt,
            updatedAt = entity.updatedAt,
            syncStatus = entity.syncStatus,
            isLocal = entity.localId != null
        )
    }
}

/**
 * Extension function for entity to domain conversion
 */
fun NoteEntity.toDomain(): Note = Note.fromEntity(this)

/**
 * Lightweight note model for list views.
 * Reduces memory footprint by excluding full content.
 */
data class NoteListItem(
    val id: String,
    val title: String,
    val preview: String,
    val color: NoteColor,
    val tags: List<String>,
    val isPinned: Boolean,
    val createdAt: Long,
    val updatedAt: Long,
    val syncStatus: SyncStatus
) {
    companion object {
        fun fromNote(note: Note): NoteListItem = NoteListItem(
            id = note.id,
            title = note.title,
            preview = note.preview,
            color = note.color,
            tags = note.tags,
            isPinned = note.isPinned,
            createdAt = note.createdAt,
            updatedAt = note.updatedAt,
            syncStatus = note.syncStatus
        )
    }
}

/**
 * Sort options for note list queries
 */
enum class NoteSortOption(val apiValue: String, val displayName: String) {
    UPDATED("updated", "Last Modified"),
    CREATED("created", "Date Created"),
    TITLE("title", "Title (A-Z)")
}

/**
 * Immutable filter state container
 */
data class NoteFilterOptions(
    val search: String? = null,
    val colors: List<NoteColor> = emptyList(),
    val tags: List<String> = emptyList(),
    val pinnedOnly: Boolean = false,
    val sortBy: NoteSortOption = NoteSortOption.UPDATED
) {
    val isActive: Boolean
        get() = !search.isNullOrBlank() || colors.isNotEmpty() || tags.isNotEmpty() || pinnedOnly

    val activeFilterCount: Int
        get() = listOfNotNull(
            search?.takeIf { it.isNotBlank() },
            colors.takeIf { it.isNotEmpty() },
            tags.takeIf { it.isNotEmpty() },
            pinnedOnly.takeIf { it }
        ).size
}
