// data/local/entities/SyncQueueEntity.kt
package com.daylink.app.data.local.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.daylink.app.data.local.enums.SyncEntityType
import com.daylink.app.data.local.enums.SyncOperation
import com.daylink.app.data.local.enums.SyncStatus
import kotlinx.serialization.json.Json

/**
 * Room entity for offline edit queue (outbox pattern)
 *
 * Queue for offline edits (outbox pattern).
 * Table: sync_queue
 * Context: Stores pending CREATE/UPDATE/DELETE operations for sync.
 *
 * ## Feature 020: Notion-Inspired UI Refactoring
 * Implements offline-first sync with exponential backoff retry logic.
 *
 * ## Relationships
 * - Polymorphic reference to any entity with pending changes
 *
 * ## Sync Queue Workflow
 * ```
 * User Action (Create/Edit/Delete)
 *     ↓
 * 1. Write to Local Database (Room)
 *     ├─ Set syncStatus = PENDING_SYNC
 *     └─ Update updatedAt timestamp
 *     ↓
 * 2. Queue to SyncQueueEntity
 *     ├─ entityType = PAGE/BLOCK/etc.
 *     ├─ operation = CREATE/UPDATE/DELETE
 *     ├─ payload = JSON(entity)
 *     └─ status = PENDING_SYNC
 *     ↓
 * 3. Return Success to UI (Optimistic Update)
 *     ↓
 * 4. Trigger Sync (if online)
 *     ├─ WorkManager periodic job (15 minutes)
 *     └─ Manual pull-to-refresh
 *     ↓
 * 5. Process Sync Queue
 *     ├─ Fetch pending items (status = PENDING_SYNC)
 *     ├─ Send API request (POST/PUT/DELETE)
 *     ├─ On Success:
 *     │   ├─ Update entity.syncStatus = SYNCED
 *     │   └─ Delete from sync_queue
 *     └─ On Failure:
 *         ├─ Increment retry_count
 *         ├─ Set status = SYNC_FAILED (if retry_count >= 3)
 *         └─ Store error_message
 * ```
 *
 * ## Retry Logic
 * - Max retries: 3 attempts
 * - Backoff: Exponential (1s, 2s, 4s)
 * - Failure: After 3 retries, mark as SYNC_FAILED
 *
 * ## Constraints
 * - retryCount: Range [0, 3], fail permanently after 3 retries
 * - payload: Valid JSON, max 500KB per item
 * - errorMessage: Max 1000 characters
 *
 * ## Indexes
 * - idx_sync_queue_status: Prioritize pending items
 * - idx_sync_queue_entity_type: Filter by entity type
 * - idx_sync_queue_timestamp: Order by timestamp
 *
 * ## Usage Example
 * ```kotlin
 * val queueItem = SyncQueueEntity(
 *     entityType = SyncEntityType.PAGE,
 *     entityId = "page-123",
 *     operation = SyncOperation.UPDATE,
 *     payload = json.encodeToString(pageEntity),
 *     timestamp = System.currentTimeMillis(),
 *     retryCount = 0,
 *     status = SyncStatus.PENDING_SYNC
 * )
 * ```
 */
@Entity(
    tableName = "sync_queue",
    indices = [
        Index(value = ["status", "retry_count"]),  // Prioritize pending items
        Index("entity_type"),
        Index("timestamp")
    ]
)
data class SyncQueueEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,  // Auto-increment local ID

    @ColumnInfo(name = "entity_type")
    val entityType: SyncEntityType,  // PAGE, BLOCK, PROJECT, etc.

    @ColumnInfo(name = "entity_id")
    val entityId: String,  // ID of affected entity

    @ColumnInfo(name = "operation")
    val operation: SyncOperation,  // CREATE, UPDATE, DELETE

    @ColumnInfo(name = "payload")
    val payload: String,  // JSON serialized entity

    @ColumnInfo(name = "timestamp")
    val timestamp: Long,  // Unix timestamp (ms)

    @ColumnInfo(name = "retry_count")
    val retryCount: Int = 0,  // Exponential backoff counter

    @ColumnInfo(name = "status")
    val status: SyncStatus,  // PENDING_SYNC, SYNCED, SYNC_FAILED

    @ColumnInfo(name = "error_message")
    val errorMessage: String? = null  // Null if no error
) {
    init {
        require(retryCount in 0..3) { "Retry count must be 0-3" }
        require(payload.length <= 500_000) { "Payload max 500KB" }
        errorMessage?.let {
            require(it.length <= 1000) { "Error message max 1000 characters" }
        }

        // Validate JSON payload
        runCatching { Json.parseToJsonElement(payload) }
            .onFailure { throw IllegalArgumentException("Invalid payload JSON: ${it.message}") }
    }

    /**
     * Calculate exponential backoff delay in milliseconds
     * Returns: 1s, 2s, 4s, 8s for retry counts 0, 1, 2, 3
     */
    fun calculateBackoffMs(): Long {
        return (Math.pow(2.0, retryCount.toDouble()) * 1000).toLong()
    }
}
