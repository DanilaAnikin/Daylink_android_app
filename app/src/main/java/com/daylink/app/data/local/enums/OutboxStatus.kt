/**
 * Status values for offline sync outbox pattern.
 *
 * Tracks the current state of an [OutboxItem] through its retry lifecycle.
 * Used by [ModuleSyncWorker] to determine which items need processing and
 * which have permanently failed.
 *
 * ## Status Values
 * - **PENDING**: Item waiting to be synced (default for new items)
 * - **FAILED**: Item exceeded max retry attempts (3), user intervention needed
 * - **SYNCED**: Item successfully synced to server (ready for cleanup)
 *
 * ## Status Transitions
 * ```
 * PENDING → (retry 1) → PENDING
 *   ↓
 * PENDING → (retry 2) → PENDING
 *   ↓
 * PENDING → (retry 3) → PENDING
 *   ↓
 * PENDING → (retry 4, max exceeded) → FAILED
 *
 * PENDING → (sync success) → SYNCED → (deleted)
 * ```
 *
 * ## Retry Logic
 * [ModuleSyncWorker] runs every 15 minutes and processes PENDING items:
 * 1. Fetch all PENDING items ordered by created_at (FIFO)
 * 2. For each item, attempt sync with exponential backoff
 * 3. On success: delete OutboxItem, update local entity, mark as SYNCED
 * 4. On failure: increment retry_count, update last_retry_at
 * 5. If retry_count >= 3: change status to FAILED, show notification
 *
 * ## Usage Example
 * ```kotlin
 * // Create new outbox item (starts as PENDING)
 * val outboxItem = OutboxItem(
 *     entityType = EntityType.TASK,
 *     entityId = "task-123",
 *     operation = Operation.CREATE,
 *     payload = gson.toJson(task),
 *     status = OutboxStatus.PENDING,  // Will be retried
 *     retryCount = 0,
 *     createdAt = System.currentTimeMillis(),
 *     lastRetryAt = null
 * )
 * outboxDao.insert(outboxItem)
 *
 * // ModuleSyncWorker processes the item
 * val pendingItems = outboxDao.getPendingItems()
 * for (item in pendingItems) {
 *     try {
 *         syncItem(item)
 *         // Success: mark as SYNCED and delete
 *         outboxDao.deleteById(item.id)
 *     } catch (e: Exception) {
 *         if (item.retryCount >= 3) {
 *             // Max retries exceeded: mark as FAILED
 *             outboxDao.update(item.copy(
 *                 status = OutboxStatus.FAILED,
 *                 lastRetryAt = System.currentTimeMillis()
 *             ))
 *             notifyUser("Failed to sync ${item.entityType}")
 *         } else {
 *             // Increment retry count, keep as PENDING
 *             outboxDao.update(item.copy(
 *                 retryCount = item.retryCount + 1,
 *                 lastRetryAt = System.currentTimeMillis()
 *             ))
 *         }
 *     }
 * }
 * ```
 *
 * ## User Notification
 * When status changes to FAILED:
 * - Show notification: "Failed to sync [entity type] after 3 attempts"
 * - Provide action: "Retry Now" or "Discard Changes"
 * - Log details for debugging and support
 *
 * ## Cleanup Strategy
 * - **PENDING**: Keep indefinitely until synced or failed
 * - **FAILED**: Keep for 7 days, then auto-delete with user notification
 * - **SYNCED**: Delete immediately after successful sync
 *
 * ## Storage
 * Stored in Room database as String (enum name) via TypeConverter.
 * See [Converters.fromOutboxStatus] and [Converters.toOutboxStatus].
 *
 * @see OutboxItem
 * @see Operation
 * @see EntityType
 */
package com.daylink.app.data.local.enums

enum class OutboxStatus {
    /** Item waiting to be synced (default for new items) */
    PENDING,

    /** Item exceeded max retry attempts, user intervention needed */
    FAILED,

    /** Item successfully synced to server (ready for cleanup) */
    SYNCED
}
