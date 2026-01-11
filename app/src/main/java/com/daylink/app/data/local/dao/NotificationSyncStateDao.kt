// data/local/dao/NotificationSyncStateDao.kt
package com.daylink.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.daylink.app.data.local.entities.NotificationSyncStateEntity

/**
 * Room DAO for notification sync state tracking
 *
 * **Feature**: 033 - Android Notifications System
 * **Phase**: 2 - Foundational Infrastructure (T014)
 *
 * Manages sync state for offline-first notification system with exponential backoff retry logic.
 *
 * **Primary Operations**:
 * - insert: Create sync state for new notification (status='pending')
 * - update: Update sync status after attempt (success/failure)
 * - getPendingSync: Fetch notifications ready for sync (nextRetryAt <= now)
 * - getFailedSync: Fetch notifications with sync failures for debugging
 *
 * **Sync States**:
 * - pending: Awaiting sync to backend
 * - synced: Successfully synced to backend
 * - failed: Failed after max retry attempts (7)
 * - abandoned: Permanent error (e.g., 400 Bad Request)
 *
 * **Retry Logic**:
 * - Exponential backoff: 1s, 2s, 4s, 8s, 16s, 32s, 64s
 * - Max retries: 7 attempts
 * - Calculated by NotificationRetryPolicy
 *
 * @see NotificationSyncStateEntity Sync state entity
 * @see com.daylink.app.utils.NotificationRetryPolicy Retry calculation
 * @see com.daylink.app.services.NotificationSyncWorker Background sync worker
 */
@Dao
interface NotificationSyncStateDao {

    /**
     * Insert sync state for new notification
     *
     * Called when notification is first captured/created.
     * Initial state: pending, retryCount=0, nextRetryAt=now
     *
     * @param syncState Initial sync state entity
     * @return Row ID
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(syncState: NotificationSyncStateEntity): Long

    /**
     * Insert multiple sync states in batch
     *
     * @param syncStates List of sync state entities
     * @return List of row IDs
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(syncStates: List<NotificationSyncStateEntity>): List<Long>

    /**
     * Update sync state after sync attempt
     *
     * @param syncState Updated sync state entity
     */
    @Update
    suspend fun update(syncState: NotificationSyncStateEntity)

    /**
     * Get sync state by notification ID
     *
     * @param notificationId Notification UUID
     * @return Sync state entity or null
     */
    @Query("""
        SELECT * FROM notification_sync_state
        WHERE notification_id = :notificationId
        LIMIT 1
    """)
    suspend fun getByNotificationId(notificationId: String): NotificationSyncStateEntity?

    /**
     * Get notifications pending sync (ready for immediate retry)
     *
     * Returns notifications with:
     * - sync_status = 'pending'
     * - next_retry_at <= :currentTimeMillis (retry window open)
     *
     * Used by NotificationSyncWorker to fetch notifications ready for sync.
     * Ordered by last_attempt_at ASC (oldest first) for FIFO processing.
     *
     * **Performance**:
     * - Uses index on (sync_status, next_retry_at)
     * - Expected return size: 0-100 notifications
     *
     * @param currentTimeMillis Current timestamp (Unix milliseconds)
     * @return List of sync states ready for retry
     */
    @Query("""
        SELECT * FROM notification_sync_state
        WHERE sync_status = 'pending'
        AND next_retry_at <= :currentTimeMillis
        ORDER BY last_attempt_at ASC
    """)
    suspend fun getPendingSync(currentTimeMillis: Long): List<NotificationSyncStateEntity>

    /**
     * Get failed sync states (max retries exceeded)
     *
     * Returns notifications with sync_status = 'failed'.
     * Used for debugging and manual retry UI.
     *
     * @return List of failed sync states (ordered newest first)
     */
    @Query("""
        SELECT * FROM notification_sync_state
        WHERE sync_status = 'failed'
        ORDER BY last_attempt_at DESC
    """)
    suspend fun getFailedSync(): List<NotificationSyncStateEntity>

    /**
     * Get abandoned sync states (permanent errors)
     *
     * Returns notifications with sync_status = 'abandoned'.
     * These notifications had unrecoverable errors (e.g., 400 Bad Request).
     *
     * @return List of abandoned sync states (ordered newest first)
     */
    @Query("""
        SELECT * FROM notification_sync_state
        WHERE sync_status = 'abandoned'
        ORDER BY last_attempt_at DESC
    """)
    suspend fun getAbandonedSync(): List<NotificationSyncStateEntity>

    /**
     * Get sync state counts by status
     *
     * Used for metrics and UI status displays.
     *
     * @param syncStatus Sync status ('pending', 'synced', 'failed', 'abandoned')
     * @return Count of sync states with given status
     */
    @Query("""
        SELECT COUNT(*) FROM notification_sync_state
        WHERE sync_status = :syncStatus
    """)
    suspend fun getCountByStatus(syncStatus: String): Int

    /**
     * Update sync status to 'synced' after successful sync
     *
     * @param notificationId Notification UUID
     * @param syncedAt Sync completion timestamp (Unix milliseconds)
     */
    @Query("""
        UPDATE notification_sync_state
        SET sync_status = 'synced',
            synced_at = :syncedAt
        WHERE notification_id = :notificationId
    """)
    suspend fun markSynced(notificationId: String, syncedAt: Long)

    /**
     * Update sync state after failed attempt (increments retry count)
     *
     * @param notificationId Notification UUID
     * @param retryCount New retry count (incremented)
     * @param lastError Error message from sync attempt
     * @param lastAttemptAt Attempt timestamp (Unix milliseconds)
     * @param nextRetryAt Next retry timestamp (Unix milliseconds, calculated by NotificationRetryPolicy)
     */
    @Query("""
        UPDATE notification_sync_state
        SET retry_count = :retryCount,
            last_error = :lastError,
            last_attempt_at = :lastAttemptAt,
            next_retry_at = :nextRetryAt
        WHERE notification_id = :notificationId
    """)
    suspend fun markFailed(
        notificationId: String,
        retryCount: Int,
        lastError: String?,
        lastAttemptAt: Long,
        nextRetryAt: Long
    )

    /**
     * Update sync status to 'failed' after max retries exceeded
     *
     * @param notificationId Notification UUID
     * @param retryCount Final retry count (7)
     * @param lastError Final error message
     * @param lastAttemptAt Final attempt timestamp (Unix milliseconds)
     */
    @Query("""
        UPDATE notification_sync_state
        SET sync_status = 'failed',
            retry_count = :retryCount,
            last_error = :lastError,
            last_attempt_at = :lastAttemptAt
        WHERE notification_id = :notificationId
    """)
    suspend fun markMaxRetriesExceeded(
        notificationId: String,
        retryCount: Int,
        lastError: String?,
        lastAttemptAt: Long
    )

    /**
     * Update sync status to 'abandoned' for permanent errors
     *
     * Used for unrecoverable errors like 400 Bad Request, 404 Not Found.
     *
     * @param notificationId Notification UUID
     * @param lastError Error message
     * @param lastAttemptAt Attempt timestamp (Unix milliseconds)
     */
    @Query("""
        UPDATE notification_sync_state
        SET sync_status = 'abandoned',
            last_error = :lastError,
            last_attempt_at = :lastAttemptAt
        WHERE notification_id = :notificationId
    """)
    suspend fun markAbandoned(
        notificationId: String,
        lastError: String?,
        lastAttemptAt: Long
    )

    /**
     * Delete sync state by notification ID
     *
     * Used when parent notification is deleted.
     * Cascade deletion should handle this automatically via foreign key.
     *
     * @param notificationId Notification UUID
     */
    @Query("""
        DELETE FROM notification_sync_state
        WHERE notification_id = :notificationId
    """)
    suspend fun delete(notificationId: String)

    /**
     * Get all sync states for debugging
     *
     * @return All sync states (ordered newest first)
     */
    @Query("""
        SELECT * FROM notification_sync_state
        ORDER BY last_attempt_at DESC
    """)
    suspend fun getAllSyncStates(): List<NotificationSyncStateEntity>
}
