// data/local/entities/PageEntity.kt
package com.daylink.app.data.local.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.daylink.app.data.local.enums.SyncStatus

/**
 * Room entity for Notion-style pages with block-based content
 *
 * Content container with hierarchical nesting and block-based editing.
 * Table: pages
 * Hierarchy Level: 4 (below Project or Space or nested Page)
 *
 * ## Feature 020: Notion-Inspired UI Refactoring
 * Core entity for block-based content management similar to Notion pages.
 *
 * ## Relationships
 * - Belongs to WorkspaceEntity (N:1)
 * - Belongs to SpaceEntity (N:1, optional)
 * - Belongs to ProjectEntity (N:1, optional)
 * - Belongs to PageEntity (N:1, optional, self-reference)
 * - Has many BlockEntity (1:N)
 * - Has many PageEntity (1:N, nested pages)
 *
 * ## Hierarchy Rules
 * - Max nesting depth: 4 levels (nestingLevel 0-3)
 * - Exactly one parent: Must have spaceId, projectId, OR parentPageId (not multiple)
 * - Root pages: Belong to space or project (nestingLevel = 0)
 * - Nested pages: Belong to parent page (nestingLevel = parent.nestingLevel + 1)
 *
 * ## Constraints
 * - title: Max 500 characters, required, truncate at 60 chars in UI
 * - nestingLevel: Range [0, 3], enforced in business logic
 * - isFavorite: Default false
 *
 * ## Indexes
 * - idx_pages_workspace_id: Filter pages by workspace
 * - idx_pages_space_id: Filter pages by space
 * - idx_pages_project_id: Filter pages by project
 * - idx_pages_parent_page_id: Filter nested pages
 * - idx_pages_updated_at: Sort by most recently updated
 * - idx_pages_is_favorite: Filter favorite pages
 * - idx_pages_search: Search by title (upgrade to FTS5 for >1000 pages)
 *
 * ## Example Hierarchies
 * ```
 * Valid:
 * Workspace → Space → Page → Page (4 levels)
 * Workspace → Space → Project → Page (4 levels)
 *
 * Invalid:
 * Workspace → Space → Page → Page → Page → Page (5 levels - REJECTED)
 * ```
 */
@Entity(
    tableName = "pages",
    foreignKeys = [
        ForeignKey(
            entity = WorkspaceEntity::class,
            parentColumns = ["id"],
            childColumns = ["workspace_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = SpaceEntity::class,
            parentColumns = ["id"],
            childColumns = ["space_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = ProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["project_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = PageEntity::class,
            parentColumns = ["id"],
            childColumns = ["parent_page_id"],
            onDelete = ForeignKey.CASCADE  // Cascade delete nested pages
        )
    ],
    indices = [
        Index("workspace_id"),
        Index("space_id"),
        Index("project_id"),
        Index("parent_page_id"),
        Index(value = ["workspace_id", "updated_at"]),
        Index(value = ["workspace_id", "is_favorite"]),
        Index("title")  // Upgrade to FTS5 when workspace exceeds 1000 pages
    ]
)
data class PageEntity(
    @PrimaryKey
    val id: String,  // UUID

    @ColumnInfo(name = "workspace_id")
    val workspaceId: String,  // Required: all pages belong to workspace

    @ColumnInfo(name = "space_id")
    val spaceId: String? = null,  // Nullable: page can be in space

    @ColumnInfo(name = "project_id")
    val projectId: String? = null,  // Nullable: page can be in project

    @ColumnInfo(name = "parent_page_id")
    val parentPageId: String? = null,  // Nullable: page can nest within page

    @ColumnInfo(name = "title")
    val title: String,  // Page title (displayed in sidebar)

    @ColumnInfo(name = "icon")
    val icon: String? = null,  // Emoji (e.g., "📝")

    @ColumnInfo(name = "cover_image_url")
    val coverImageUrl: String? = null,  // Cover image

    @ColumnInfo(name = "nesting_level")
    val nestingLevel: Int,  // 0-3 (max 4 levels), calculated from hierarchy

    @ColumnInfo(name = "is_favorite")
    val isFavorite: Boolean = false,  // Show in favorites section

    @ColumnInfo(name = "created_at")
    val createdAt: Long,

    @ColumnInfo(name = "updated_at")
    val updatedAt: Long,

    @ColumnInfo(name = "sync_status")
    val syncStatus: SyncStatus,

    @ColumnInfo(typeAffinity = ColumnInfo.BLOB)
    val encryptedContent: ByteArray? = null  // Additional encryption for sensitive pages
) {
    init {
        require(title.isNotBlank()) { "Page title cannot be empty" }
        require(title.length <= 500) { "Page title max 500 characters" }
        require(nestingLevel in 0..3) { "Page nesting max 4 levels (0-3)" }

        // Enforce single-parent rule
        val parentCount = listOf(spaceId, projectId, parentPageId).count { it != null }
        require(parentCount == 1) {
            "Page must have exactly one parent (space, project, or page)"
        }
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as PageEntity

        if (id != other.id) return false
        if (workspaceId != other.workspaceId) return false
        if (spaceId != other.spaceId) return false
        if (projectId != other.projectId) return false
        if (parentPageId != other.parentPageId) return false
        if (title != other.title) return false
        if (icon != other.icon) return false
        if (coverImageUrl != other.coverImageUrl) return false
        if (nestingLevel != other.nestingLevel) return false
        if (isFavorite != other.isFavorite) return false
        if (createdAt != other.createdAt) return false
        if (updatedAt != other.updatedAt) return false
        if (syncStatus != other.syncStatus) return false
        if (encryptedContent != null) {
            if (other.encryptedContent == null) return false
            if (!encryptedContent.contentEquals(other.encryptedContent)) return false
        } else if (other.encryptedContent != null) return false

        return true
    }

    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + workspaceId.hashCode()
        result = 31 * result + (spaceId?.hashCode() ?: 0)
        result = 31 * result + (projectId?.hashCode() ?: 0)
        result = 31 * result + (parentPageId?.hashCode() ?: 0)
        result = 31 * result + title.hashCode()
        result = 31 * result + (icon?.hashCode() ?: 0)
        result = 31 * result + (coverImageUrl?.hashCode() ?: 0)
        result = 31 * result + nestingLevel
        result = 31 * result + isFavorite.hashCode()
        result = 31 * result + createdAt.hashCode()
        result = 31 * result + updatedAt.hashCode()
        result = 31 * result + syncStatus.hashCode()
        result = 31 * result + (encryptedContent?.contentHashCode() ?: 0)
        return result
    }
}
