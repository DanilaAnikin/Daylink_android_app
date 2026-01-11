// data/local/dao/ForwardingStatusDao.kt
package com.daylink.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.daylink.app.data.local.entities.ForwardingStatusEntity

/**
 * Room DAO for notification forwarding status tracking
 *
 * **Feature**: 033 - Android Notifications System
 * **Phase**: 2 - Foundational Infrastructure (T015)
 *
 * Tracks delivery status for each forwarding channel (mobile notification, mobile voice, browser).
 *
 * **Primary Operations**:
 * - insert: Create forwarding status for new channel
 * - update: Update status after delivery attempt
 * - getByNotificationId: Fetch all forwarding statuses for notification
 * - getPendingForwarding: Fetch channels ready for retry
 *
 * **Forwarding States**:
 * - pending: Awaiting delivery
 * - success: Successfully delivered
 * - failed: Failed after max retry attempts (3)
 *
 * **Retry Logic**:
 * - Exponential backoff: 1s, 2s, 4s
 * - Max retries: 3 attempts per channel
 * - Calculated by NotificationRetryPolicy
 *
 * **Relationships**:
 * - Many-to-One with NotificationEntity (notificationId)
 * - Each notification can have 0-3 forwarding statuses (one per channel)
 *
 * @see ForwardingStatusEntity Forwarding status entity
 * @see com.daylink.app.utils.NotificationRetryPolicy Retry calculation
 * @see com.daylink.app.services.NotificationForwardingService Forwarding service
 */
@Dao
interface ForwardingStatusDao {

    /**
     * Insert forwarding status for new channel
     *
     * Called when notification is queued for forwarding to a channel.
     * Initial state: pending, attemptCount=0, nextRetryAt=now
     *
     * @param status Initial forwarding status entity
     * @return Row ID (auto-generated)
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(status: ForwardingStatusEntity): Long

    /**
     * Insert multiple forwarding statuses in batch
     *
     * @param statuses List of forwarding status entities
     * @return List of row IDs
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(statuses: List<ForwardingStatusEntity>): List<Long>

    /**
     * Update forwarding status after delivery attempt
     *
     * @param status Updated forwarding status entity
     */
    @Update
    suspend fun update(status: ForwardingStatusEntity)

    /**
     * Insert or update forwarding status
     *
     * Uses REPLACE strategy to update if exists, insert if new.
     * Used by NotificationForwardingService to track forwarding attempts.
     *
     * @param status Forwarding status entity
     * @return Row ID
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdate(status: ForwardingStatusEntity): Long

    /**
     * Get forwarding status by ID
     *
     * @param id Forwarding status ID (auto-generated)
     * @return Forwarding status entity or null
     */
    @Query("""
        SELECT * FROM forwarding_status
        WHERE id = :id
        LIMIT 1
    """)
    suspend fun getById(id: Long): ForwardingStatusEntity?

    /**
     * Get all forwarding statuses for notification
     *
     * Returns statuses for all channels (mobile notification, mobile voice, browser).
     * Used by NotificationDetailScreen to display forwarding results.
     *
     * @param notificationId Notification UUID
     * @return List of forwarding statuses (ordered by channel)
     */
    @Query("""
        SELECT * FROM forwarding_status
        WHERE notification_id = :notificationId
        ORDER BY channel ASC
    """)
    suspend fun getByNotificationId(notificationId: String): List<ForwardingStatusEntity>

    /**
     * Get forwarding status for specific channel
     *
     * @param notificationId Notification UUID
     * @param channel Forwarding channel ('mobile_notification', 'mobile_voice', 'browser')
     * @return Forwarding status entity or null
     */
    @Query("""
        SELECT * FROM forwarding_status
        WHERE notification_id = :notificationId
        AND channel = :channel
        LIMIT 1
    """)
    suspend fun getByNotificationAndChannel(
        notificationId: String,
        channel: String
    ): ForwardingStatusEntity?

    /**
     * Get pending forwarding statuses (ready for immediate retry)
     *
     * Returns statuses with:
     * - status = 'pending'
     * - next_retry_at <= :currentTimeMillis (retry window open)
     *
     * Used by NotificationForwardingService to fetch channels ready for retry.
     * Ordered by attempted_at ASC (oldest first) for FIFO processing.
     *
     * **Performance**:
     * - Uses index on (status, next_retry_at)
     * - Expected return size: 0-50 forwarding operations
     *
     * @param currentTimeMillis Current timestamp (Unix milliseconds)
     * @return List of forwarding statuses ready for retry
     */
    @Query("""
        SELECT * FROM forwarding_status
        WHERE status = 'pending'
        AND next_retry_at <= :currentTimeMillis
        ORDER BY attempted_at ASC
    """)
    suspend fun getPendingForwarding(currentTimeMillis: Long): List<ForwardingStatusEntity>

    /**
     * Get failed forwarding statuses (max retries exceeded)
     *
     * Returns statuses with status = 'failed'.
     * Used for debugging and manual retry UI.
     *
     * @return List of failed forwarding statuses (ordered newest first)
     */
    @Query("""
        SELECT * FROM forwarding_status
        WHERE status = 'failed'
        ORDER BY attempted_at DESC
    """)
    suspend fun getFailedForwarding(): List<ForwardingStatusEntity>

    /**
     * Get forwarding status counts by channel
     *
     * Used for metrics and analytics.
     *
     * @param channel Forwarding channel ('mobile_notification', 'mobile_voice', 'browser')
     * @return Count of forwarding operations for channel
     */
    @Query("""
        SELECT COUNT(*) FROM forwarding_status
        WHERE channel = :channel
    """)
    suspend fun getCountByChannel(channel: String): Int

    /**
     * Get forwarding status counts by status
     *
     * Used for metrics and UI status displays.
     *
     * @param status Forwarding status ('pending', 'success', 'failed')
     * @return Count of forwarding operations with given status
     */
    @Query("""
        SELECT COUNT(*) FROM forwarding_status
        WHERE status = :status
    """)
    suspend fun getCountByStatus(status: String): Int

    /**
     * Update status to 'success' after successful delivery
     *
     * @param id Forwarding status ID
     * @param succeededAt Success timestamp (Unix milliseconds)
     */
    @Query("""
        UPDATE forwarding_status
        SET status = 'success',
            succeeded_at = :succeededAt
        WHERE id = :id
    """)
    suspend fun markSuccess(id: Long, succeededAt: Long)

    /**
     * Update status after failed attempt (increments attempt count)
     *
     * @param id Forwarding status ID
     * @param attemptCount New attempt count (incremented)
     * @param errorReason Error message from delivery attempt
     * @param attemptedAt Attempt timestamp (Unix milliseconds)
     * @param nextRetryAt Next retry timestamp (Unix milliseconds, calculated by NotificationRetryPolicy)
     */
    @Query("""
        UPDATE forwarding_status
        SET attempt_count = :attemptCount,
            error_reason = :errorReason,
            attempted_at = :attemptedAt,
            next_retry_at = :nextRetryAt
        WHERE id = :id
    """)
    suspend fun markFailed(
        id: Long,
        attemptCount: Int,
        errorReason: String?,
        attemptedAt: Long,
        nextRetryAt: Long
    )

    /**
     * Update status to 'failed' after max retries exceeded
     *
     * @param id Forwarding status ID
     * @param attemptCount Final attempt count (3)
     * @param errorReason Final error message
     * @param attemptedAt Final attempt timestamp (Unix milliseconds)
     */
    @Query("""
        UPDATE forwarding_status
        SET status = 'failed',
            attempt_count = :attemptCount,
            error_reason = :errorReason,
            attempted_at = :attemptedAt
        WHERE id = :id
    """)
    suspend fun markMaxRetriesExceeded(
        id: Long,
        attemptCount: Int,
        errorReason: String?,
        attemptedAt: Long
    )

    /**
     * Delete forwarding status by ID
     *
     * @param id Forwarding status ID
     */
    @Query("""
        DELETE FROM forwarding_status
        WHERE id = :id
    """)
    suspend fun delete(id: Long)

    /**
     * Delete all forwarding statuses for notification
     *
     * Used when parent notification is deleted.
     * Cascade deletion should handle this automatically via foreign key.
     *
     * @param notificationId Notification UUID
     */
    @Query("""
        DELETE FROM forwarding_status
        WHERE notification_id = :notificationId
    """)
    suspend fun deleteByNotificationId(notificationId: String)

    /**
     * Get all forwarding statuses for debugging
     *
     * @return All forwarding statuses (ordered newest first)
     */
    @Query("""
        SELECT * FROM forwarding_status
        ORDER BY attempted_at DESC
    """)
    suspend fun getAllForwardingStatuses(): List<ForwardingStatusEntity>
}
