/**
 * View types for displaying project issues/tasks in different layouts.
 *
 * Provides 5 configurable views for organizing and visualizing project data.
 * Each view supports filters, sorts, and custom column visibility.
 *
 * ## View Types
 *
 * ### TABLE
 * Spreadsheet-like rows and columns
 * - Best for: Detailed data comparison, bulk editing
 * - Features: Sortable columns, inline editing, cell selection
 * - Use case: Viewing all issue properties at once
 *
 * ### BOARD
 * Kanban board with status columns
 * - Best for: Workflow tracking, status updates
 * - Features: Drag-drop between columns, grouped by status
 * - Use case: Sprint planning, issue triage
 *
 * ### CALENDAR
 * Calendar grid organized by due date
 * - Best for: Deadline tracking, scheduling
 * - Features: Month/week/day views, drag-drop dates
 * - Use case: Release planning, milestone tracking
 *
 * ### GALLERY
 * Card grid with images and key properties
 * - Best for: Visual organization, portfolio view
 * - Features: Large cards, cover images, compact metadata
 * - Use case: Design reviews, feature showcases
 *
 * ### LIST
 * Compact list view with essential fields
 * - Best for: Quick scanning, mobile viewing
 * - Features: Minimal layout, fast scrolling
 * - Use case: Daily standup, quick status check
 *
 * ## Configuration
 *
 * Each view supports:
 * - **Filters**: Filter by status, assignee, priority, etc.
 * - **Sorts**: Sort by any property (ascending/descending)
 * - **Visible Columns**: Show/hide specific properties
 * - **Group By**: Group items by status, assignee, etc. (board view)
 *
 * ## Usage Example
 * ```kotlin
 * val view = DatabaseViewEntity(
 *     id = "view-1",
 *     projectId = "project-123",
 *     viewType = DatabaseViewType.BOARD,
 *     filters = """{"status": ["ACTIVE", "ON_HOLD"]}""",
 *     sorts = """[{"field": "priority", "order": "DESC"}]""",
 *     groupBy = """{"field": "status"}""",
 *     // ... other fields
 * )
 * ```
 *
 * @see DatabaseViewEntity
 */
package com.daylink.app.data.local.enums

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class DatabaseViewType {
    /** Spreadsheet-like rows and columns */
    @SerialName("table")
    TABLE,

    /** Kanban board with status columns (drag-drop enabled) */
    @SerialName("board")
    BOARD,

    /** Calendar grid organized by due date */
    @SerialName("calendar")
    CALENDAR,

    /** Card grid with images and key properties */
    @SerialName("gallery")
    GALLERY,

    /** Compact list view with essential fields */
    @SerialName("list")
    LIST
}
