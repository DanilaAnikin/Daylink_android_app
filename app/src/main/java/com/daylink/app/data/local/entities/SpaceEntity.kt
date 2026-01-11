// data/local/entities/SpaceEntity.kt
package com.daylink.app.data.local.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.daylink.app.data.local.enums.SyncStatus

/**
 * Room entity for organizational spaces within workspaces
 *
 * Represents a major organizational section within workspace (e.g., "Projects", "Wiki", "Issues").
 * Table: spaces
 * Hierarchy Level: 2 (below Workspace)
 *
 * ## Feature 020: Notion-Inspired UI Refactoring
 * Spaces provide hierarchical organization similar to Notion's database sections.
 *
 * ## Relationships
 * - Belongs to WorkspaceEntity (N:1)
 * - Has many ProjectEntity (1:N)
 * - Has many PageEntity (1:N, direct children)
 *
 * ## UI State
 * - isExpanded: Tracks expand/collapse state in navigation tree
 * - sortOrder: Determines display order in sidebar
 *
 * ## Constraints
 * - name: Max 200 characters, required
 * - sortOrder: Non-negative integer, unique per workspace
 * - isExpanded: Default true (spaces expanded by default)
 *
 * ## Indexes
 * - idx_spaces_workspace_id: Filter spaces by workspace
 * - idx_spaces_sort_order: Order spaces within workspace
 */
@Entity(
    tableName = "spaces",
    foreignKeys = [
        ForeignKey(
            entity = WorkspaceEntity::class,
            parentColumns = ["id"],
            childColumns = ["workspace_id"],
            onDelete = ForeignKey.CASCADE  // Delete space when workspace deleted
        )
    ],
    indices = [
        Index("workspace_id"),
        Index(value = ["workspace_id", "sort_order"])
    ]
)
data class SpaceEntity(
    @PrimaryKey
    val id: String,  // UUID from server or client-generated

    @ColumnInfo(name = "workspace_id")
    val workspaceId: String,  // Parent workspace

    @ColumnInfo(name = "name")
    val name: String,  // Space title (e.g., "Engineering Projects")

    @ColumnInfo(name = "icon")
    val icon: String? = null,  // Emoji (e.g., "📁")

    @ColumnInfo(name = "sort_order")
    val sortOrder: Int,  // Display order in sidebar (0-based)

    @ColumnInfo(name = "is_expanded")
    val isExpanded: Boolean = true,  // UI state: expanded/collapsed in tree

    @ColumnInfo(name = "created_at")
    val createdAt: Long,

    @ColumnInfo(name = "updated_at")
    val updatedAt: Long,

    @ColumnInfo(name = "sync_status")
    val syncStatus: SyncStatus  // SYNCED, PENDING_SYNC, SYNC_FAILED, LOCAL_ONLY
) {
    init {
        require(name.isNotBlank()) { "Space name cannot be empty" }
        require(name.length <= 200) { "Space name max 200 characters" }
        require(sortOrder >= 0) { "Sort order must be non-negative" }
    }
}
