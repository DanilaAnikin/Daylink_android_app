// data/local/entities/FavoriteEntity.kt
package com.daylink.app.data.local.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.daylink.app.data.local.enums.FavoriteTargetType

/**
 * Room entity for user-saved favorites for quick access
 *
 * User-saved shortcuts to frequently accessed content.
 * Table: favorites
 * UI Location: Horizontal scrollable section at top of sidebar.
 *
 * ## Feature 020: Notion-Inspired UI Refactoring
 * Provides quick access to favorite pages, projects, and spaces.
 *
 * ## Relationships
 * - Belongs to WorkspaceEntity (N:1)
 * - Polymorphic reference to PageEntity, ProjectEntity, or SpaceEntity
 *
 * ## Polymorphic Relationship
 * ```
 * FavoriteEntity
 *     ├─ targetType = PAGE    → PageEntity
 *     ├─ targetType = PROJECT → ProjectEntity
 *     └─ targetType = SPACE   → SpaceEntity
 * ```
 *
 * ## Constraints
 * - Unique: One favorite per (workspace_id, target_type, target_id) tuple
 * - sortOrder: Non-negative, unique per workspace
 * - Max Favorites: UI limit of 50 favorites per workspace (enforced in business logic)
 *
 * ## Indexes
 * - idx_favorites_workspace_id: Filter favorites by workspace
 * - idx_favorites_sort_order: Order favorites within workspace
 * - idx_favorites_unique: Prevent duplicate favorites
 *
 * ## Usage Example
 * ```kotlin
 * val favorite = FavoriteEntity(
 *     workspaceId = "workspace-1",
 *     targetType = FavoriteTargetType.PAGE,
 *     targetId = "page-123",
 *     sortOrder = 0,
 *     addedAt = System.currentTimeMillis()
 * )
 * ```
 */
@Entity(
    tableName = "favorites",
    foreignKeys = [
        ForeignKey(
            entity = WorkspaceEntity::class,
            parentColumns = ["id"],
            childColumns = ["workspace_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index("workspace_id"),
        Index(value = ["workspace_id", "sort_order"]),
        Index(value = ["workspace_id", "target_type", "target_id"], unique = true)  // Prevent duplicates
    ]
)
data class FavoriteEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,  // Auto-increment local ID

    @ColumnInfo(name = "workspace_id")
    val workspaceId: String,  // Scope favorites to workspace

    @ColumnInfo(name = "target_type")
    val targetType: FavoriteTargetType,  // PAGE, PROJECT, SPACE

    @ColumnInfo(name = "target_id")
    val targetId: String,  // ID of favorited entity

    @ColumnInfo(name = "sort_order")
    val sortOrder: Int,  // Display order in favorites section

    @ColumnInfo(name = "added_at")
    val addedAt: Long  // Unix timestamp
) {
    init {
        require(sortOrder >= 0) { "Sort order must be non-negative" }
    }
}
