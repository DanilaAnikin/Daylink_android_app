package com.daylink.app.data.local.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.daylink.app.data.local.enums.IssueStatus
import com.daylink.app.data.local.enums.Severity
import com.daylink.app.data.local.enums.Impact
import com.daylink.app.data.local.enums.IssueQueue

/**
 * IssueEntity - Bug reports, support requests, and change requests with triage workflow
 *
 * Relationships:
 * - Belongs to Workspace (foreign key)
 * - Assigned to User (optional)
 * - Has many Comments (one-to-many)
 * - Has many Attachments (one-to-many, image files)
 * - Linked to Task (optional, when converted)
 *
 * Indexes:
 * - workspace_id - Filter issues by workspace
 * - status - Triage workflow (NEW → TRIAGED → ...)
 * - severity + impact - Prioritization
 * - queue - Group by queue (Bugs/Support/Change Requests)
 * - assignee_id - Filter by assignee
 * - created_at - Sort by newest first
 *
 * Workflow Transitions:
 * NEW → (assign severity/priority) → TRIAGED
 * TRIAGED → (assign to user) → ASSIGNED
 * ASSIGNED → (start work) → IN_PROGRESS
 * IN_PROGRESS → (fix complete) → RESOLVED
 * RESOLVED → (verify fix) → CLOSED
 */
@Entity(
    tableName = "issues",
    // NOTE: Foreign key to WorkspaceConversation removed - workspace_id comes from backend server
    // and may not exist in local workspace_conversations table during initial sync
    indices = [
        Index("workspace_id"),
        Index("status"),
        Index("severity"),
        Index("impact"),
        Index("queue"),
        Index("assignee_id"),
        Index("created_at")
    ]
)
data class IssueEntity(
    @PrimaryKey
    val id: String,

    @ColumnInfo(name = "workspace_id")
    val workspaceId: String,

    val title: String,
    val description: String?,

    @ColumnInfo(name = "status")
    val status: IssueStatus,  // NEW, TRIAGED, ASSIGNED, IN_PROGRESS, RESOLVED, CLOSED

    @ColumnInfo(name = "severity")
    val severity: Severity,  // CRITICAL, HIGH, MEDIUM, LOW

    @ColumnInfo(name = "impact")
    val impact: Impact,  // HIGH, MEDIUM, LOW

    @ColumnInfo(name = "queue")
    val queue: IssueQueue,  // BUGS, SUPPORT_REQUESTS, CHANGE_REQUESTS

    @ColumnInfo(name = "assignee_id")
    val assigneeId: String?,  // Nullable: unassigned

    @ColumnInfo(name = "created_by_user_id")
    val createdByUserId: String,

    @ColumnInfo(name = "task_id")
    val taskId: String?,  // Nullable: link to converted task

    @ColumnInfo(name = "created_at")
    val createdAt: Long,

    @ColumnInfo(name = "updated_at")
    val updatedAt: Long,

    // T153: Last synced timestamp for offline sync tracking
    @ColumnInfo(name = "last_synced_at")
    val lastSyncedAt: Long? = null  // Unix timestamp (milliseconds), null if never synced
)
