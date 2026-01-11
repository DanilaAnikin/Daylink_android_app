// data/local/entities/DatabaseViewEntity.kt
package com.daylink.app.data.local.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.daylink.app.data.local.enums.DatabaseViewType
import kotlinx.serialization.json.Json

/**
 * Room entity for configurable database views of issues/tasks
 *
 * Configurable view of issues/tasks (Table, Board, Calendar, Gallery, List).
 * Table: database_views
 * Context: Inline database views within project/page content.
 *
 * ## Feature 020: Notion-Inspired UI Refactoring
 * Provides multiple view types for organizing and visualizing project data.
 *
 * ## Relationships
 * - Belongs to PageEntity (N:1, optional)
 * - Belongs to ProjectEntity (N:1, optional)
 *
 * ## View Types
 * - TABLE: Spreadsheet-like rows/columns
 * - BOARD: Kanban board with status columns (drag-drop enabled)
 * - CALENDAR: Calendar grid organized by due date
 * - GALLERY: Card grid with images and key properties
 * - LIST: Compact list view with essential fields
 *
 * ## Configuration
 * Each view supports:
 * - Filters: Filter by status, assignee, priority, etc.
 * - Sorts: Sort by any property (ascending/descending)
 * - Visible Columns: Show/hide specific properties
 * - Group By: Group items by status, assignee, etc. (board view)
 *
 * ## Filter JSON Schema
 * ```json
 * {
 *   "status": ["ACTIVE", "ON_HOLD"],
 *   "assignee": ["user123", "user456"],
 *   "priority": ["HIGH", "MEDIUM"],
 *   "dateRange": {
 *     "field": "created_at",
 *     "start": 1697616000000,
 *     "end": 1700294400000
 *   }
 * }
 * ```
 *
 * ## Sort JSON Schema
 * ```json
 * [
 *   {"field": "priority", "order": "DESC"},
 *   {"field": "updated_at", "order": "ASC"}
 * ]
 * ```
 *
 * ## Constraints
 * - Exactly one parent: Must have pageId OR projectId (not both)
 * - filters: Valid JSON or null
 * - sorts: Valid JSON or null
 * - visibleColumns: Valid JSON or null
 *
 * ## Indexes
 * - idx_database_views_page_id: Filter views by page
 * - idx_database_views_project_id: Filter views by project
 */
@Entity(
    tableName = "database_views",
    foreignKeys = [
        ForeignKey(
            entity = PageEntity::class,
            parentColumns = ["id"],
            childColumns = ["page_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = ProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["project_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index("page_id"),
        Index("project_id")
    ]
)
data class DatabaseViewEntity(
    @PrimaryKey
    val id: String,  // UUID

    @ColumnInfo(name = "page_id")
    val pageId: String? = null,  // Nullable: view can be on page

    @ColumnInfo(name = "project_id")
    val projectId: String? = null,  // Nullable: view can be on project

    @ColumnInfo(name = "view_type")
    val viewType: DatabaseViewType,  // TABLE, BOARD, CALENDAR, GALLERY, LIST

    @ColumnInfo(name = "filters")
    val filters: String? = null,  // JSON: {"status": ["ACTIVE"], "assignee": ["user123"]}

    @ColumnInfo(name = "sorts")
    val sorts: String? = null,  // JSON: [{"field": "priority", "order": "DESC"}]

    @ColumnInfo(name = "visible_columns")
    val visibleColumns: String? = null,  // JSON: ["title", "status", "assignee", "due_date"]

    @ColumnInfo(name = "group_by")
    val groupBy: String? = null,  // JSON: {"field": "status"} for board view

    @ColumnInfo(name = "created_at")
    val createdAt: Long,

    @ColumnInfo(name = "updated_at")
    val updatedAt: Long
) {
    init {
        // Enforce single-parent rule
        val parentCount = listOf(pageId, projectId).count { it != null }
        require(parentCount == 1) {
            "DatabaseView must have exactly one parent (page or project)"
        }

        // Validate JSON fields
        filters?.let {
            runCatching { Json.parseToJsonElement(it) }
                .onFailure { throw IllegalArgumentException("Invalid filters JSON: ${it.message}") }
        }

        sorts?.let {
            runCatching { Json.parseToJsonElement(it) }
                .onFailure { throw IllegalArgumentException("Invalid sorts JSON: ${it.message}") }
        }

        visibleColumns?.let {
            runCatching { Json.parseToJsonElement(it) }
                .onFailure { throw IllegalArgumentException("Invalid visibleColumns JSON: ${it.message}") }
        }

        groupBy?.let {
            runCatching { Json.parseToJsonElement(it) }
                .onFailure { throw IllegalArgumentException("Invalid groupBy JSON: ${it.message}") }
        }
    }
}
