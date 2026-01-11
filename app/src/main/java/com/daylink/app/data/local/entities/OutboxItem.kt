package com.daylink.app.data.local.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.daylink.app.data.local.enums.EntityType
import com.daylink.app.data.local.enums.Operation
import com.daylink.app.data.local.enums.OutboxStatus

/**
 * OutboxItem - Queue for failed API operations (offline sync pattern)
 *
 * **Feature 019 Phase 4 (T051)**: Added workspace_id for workspace-scoped sync
 *
 * Relationships:
 * - No foreign keys (polymorphic reference by entityType + entityId)
 * - workspace_id links to WorkspaceEntity but not enforced by FK (allows orphaned items if workspace deleted)
 *
 * Indexes:
 * - status - Query PENDING items for sync
 * - entity_type - Group by entity type
 * - retry_count - Find items exceeding max retries
 * - created_at - Sort by oldest first
 * - workspace_id - Query outbox items for specific workspace (NEW T051)
 *
 * Business Rules:
 * - Max 3 retry attempts with exponential backoff (1s, 2s, 4s)
 * - After 3 failures, status changes to FAILED, user notified
 * - ModuleSyncWorker processes PENDING items every 15 minutes
 * - On success, OutboxItem deleted and entity updated with server response
 * - On 404 (entity deleted remotely), OutboxItem deleted and local entity removed
 * - **NEW (T051)**: Outbox items include workspace_id to ensure sync operations are workspace-scoped
 *
 * **Why workspace_id?**:
 * - Ensures offline changes are synced to correct workspace on server
 * - Prevents accidental cross-workspace data leakage during sync
 * - Enables per-workspace sync monitoring and cleanup
 */
@Entity(
    tableName = "outbox",
    indices = [
        Index("status"),
        Index("entity_type"),
        Index("retry_count"),
        Index("created_at"),
        Index("workspace_id") // T051: Index for workspace-scoped queries
    ]
)
data class OutboxItem(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    @ColumnInfo(name = "entity_type")
    val entityType: EntityType,  // PROJECT, TASK, ISSUE, COMMENT

    @ColumnInfo(name = "entity_id")
    val entityId: String,  // UUID of affected entity

    @ColumnInfo(name = "operation")
    val operation: Operation,  // CREATE, UPDATE, DELETE

    @ColumnInfo(name = "payload")
    val payload: String,  // JSON serialized entity

    @ColumnInfo(name = "retry_count")
    val retryCount: Int = 0,  // 0-3 attempts

    @ColumnInfo(name = "status")
    val status: OutboxStatus,  // PENDING, FAILED, SYNCED

    @ColumnInfo(name = "created_at")
    val createdAt: Long,

    @ColumnInfo(name = "last_retry_at")
    val lastRetryAt: Long?,

    /**
     * Workspace ID this outbox item belongs to (T051).
     *
     * **Purpose**: Ensures sync operations are workspace-scoped, preventing cross-workspace data leakage.
     * **Nullable**: Yes, for backward compatibility with existing outbox items (migration sets to empty string)
     * **Migration**: v15→v16 adds this column with default value ""
     */
    @ColumnInfo(name = "workspace_id", defaultValue = "")
    val workspaceId: String = ""
)
