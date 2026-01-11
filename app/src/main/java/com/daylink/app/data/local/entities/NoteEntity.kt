// data/local/entities/NoteEntity.kt
package com.daylink.app.data.local.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.daylink.app.data.local.enums.NoteColor
import com.daylink.app.data.local.enums.SyncStatus

/**
 * Room entity for notes with offline-first caching.
 *
 * Relationships:
 * - Belongs to Workspace (workspace_id foreign key with CASCADE delete)
 * - Scoped to Space (space_id for filtering)
 *
 * Indexes optimized for:
 * - workspace_id: Filter notes by workspace
 * - space_id: Filter notes by space
 * - is_pinned: Sort pinned notes first
 * - updated_at: Sort by most recently updated
 * - sync_status: Find pending sync items
 *
 * Table: notes
 */
@Entity(
    tableName = "notes",
    foreignKeys = [
        ForeignKey(
            entity = WorkspaceEntity::class,
            parentColumns = ["id"],
            childColumns = ["workspace_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["workspace_id"]),
        Index(value = ["space_id"]),
        Index(value = ["is_pinned"]),
        Index(value = ["updated_at"]),
        Index(value = ["sync_status"])
    ]
)
data class NoteEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,

    @ColumnInfo(name = "workspace_id")
    val workspaceId: String,

    @ColumnInfo(name = "space_id")
    val spaceId: String,

    @ColumnInfo(name = "title")
    val title: String,

    @ColumnInfo(name = "content", defaultValue = "")
    val content: String = "",

    @ColumnInfo(name = "color", defaultValue = "DEFAULT")
    val color: NoteColor = NoteColor.DEFAULT,

    @ColumnInfo(name = "tags", defaultValue = "[]")
    val tags: List<String> = emptyList(),

    @ColumnInfo(name = "is_pinned", defaultValue = "0")
    val isPinned: Boolean = false,

    @ColumnInfo(name = "created_by")
    val createdBy: String? = null,

    @ColumnInfo(name = "created_at")
    val createdAt: Long,

    @ColumnInfo(name = "updated_at")
    val updatedAt: Long,

    @ColumnInfo(name = "sync_status", defaultValue = "SYNCED")
    val syncStatus: SyncStatus = SyncStatus.SYNCED,

    @ColumnInfo(name = "local_id")
    val localId: String? = null
)
