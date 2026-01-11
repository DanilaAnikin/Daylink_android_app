package com.daylink.app.data.local.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.daylink.app.data.local.enums.TaskStatus
import com.daylink.app.data.local.enums.Priority

/**
 * TaskEntity - Tasks within projects, supporting subtask hierarchy (max 3 levels)
 *
 * Relationships:
 * - Belongs to Workspace (foreign key) - Feature 019
 * - Belongs to Project (foreign key)
 * - Belongs to Task (optional, self-referential for subtasks)
 * - Assigned to User (optional)
 * - Can have Dependencies (via TaskDependency junction table)
 *
 * Indexes:
 * - workspace_id - Critical for data isolation (Feature 019)
 * - project_id - Filter tasks by project
 * - parent_task_id - Query subtasks
 * - assignee_id - Filter by assignee
 * - status - Filter by status (TODO/IN_PROGRESS/DONE)
 * - sort_order - Drag-drop ordering
 * - due_date - Sort by due date
 *
 * Business Rules:
 * - Max subtask depth: 3 levels (parent → subtask → sub-subtask)
 * - Circular dependencies prevented by client-side validation
 * - Progress calculation: (DONE tasks / total tasks) * 100
 */
@Entity(
    tableName = "tasks",
    foreignKeys = [
        ForeignKey(
            entity = WorkspaceEntity::class,
            parentColumns = ["id"],
            childColumns = ["workspace_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = ProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["project_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = TaskEntity::class,
            parentColumns = ["id"],
            childColumns = ["parent_task_id"],
            onDelete = ForeignKey.SET_NULL  // Orphan subtasks if parent deleted
        )
    ],
    indices = [
        Index("workspace_id"),      // NEW - Feature 019
        Index("project_id"),
        Index("parent_task_id"),
        Index("assignee_id"),
        Index("status"),
        Index("sort_order"),
        Index("due_date")
    ]
)
data class TaskEntity(
    @PrimaryKey
    val id: String,

    @ColumnInfo(name = "workspace_id")
    val workspaceId: String,                  // NEW - Feature 019: FK to WorkspaceEntity

    @ColumnInfo(name = "project_id")
    val projectId: String,

    @ColumnInfo(name = "parent_task_id")
    val parentTaskId: String?,  // Nullable: root task or subtask

    val title: String,
    val description: String?,

    @ColumnInfo(name = "status")
    val status: TaskStatus,  // TODO, IN_PROGRESS, DONE, ARCHIVED

    @ColumnInfo(name = "priority")
    val priority: Priority,

    @ColumnInfo(name = "assignee_id")
    val assigneeId: String?,  // Nullable: unassigned

    @ColumnInfo(name = "due_date")
    val dueDate: Long?,  // Unix timestamp, nullable

    @ColumnInfo(name = "estimated_hours")
    val estimatedHours: Float?,  // Decimal hours (e.g., 2.5 hours)

    @ColumnInfo(name = "sort_order")
    val sortOrder: Int,  // For drag-drop reordering

    @ColumnInfo(name = "created_at")
    val createdAt: Long,

    @ColumnInfo(name = "updated_at")
    val updatedAt: Long,

    // T153: Last synced timestamp for offline sync tracking
    @ColumnInfo(name = "last_synced_at")
    val lastSyncedAt: Long? = null  // Unix timestamp (milliseconds), null if never synced
)
