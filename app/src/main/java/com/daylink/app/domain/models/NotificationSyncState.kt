// domain/models/NotificationSyncState.kt
package com.daylink.app.domain.models

/**
 * Domain model for notification sync state
 *
 * **Feature**: 033 - Android Notifications System
 * **Phase**: 2 - Foundational Infrastructure (T020)
 *
 * Tracks sync status for offline-first notification system.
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
 *
 * @see com.daylink.app.data.local.entities.NotificationSyncStateEntity Database entity
 * @see com.daylink.app.services.NotificationSyncWorker Background sync worker
 */
data class NotificationSyncState(
    /**
     * Notification UUID
     */
    val notificationId: String,

    /**
     * Sync status
     */
    val syncStatus: SyncStatus,

    /**
     * Number of sync attempts made
     */
    val retryCount: Int = 0,

    /**
     * Error message from last sync attempt (null if successful)
     */
    val lastError: String? = null,

    /**
     * Last sync attempt timestamp (Unix milliseconds, null if never attempted)
     */
    val lastAttemptAt: Long? = null,

    /**
     * Sync completion timestamp (Unix milliseconds, null if not synced)
     */
    val syncedAt: Long? = null,

    /**
     * Next retry timestamp (Unix milliseconds, null if no retry scheduled)
     */
    val nextRetryAt: Long? = null
) {
    /**
     * Check if sync is pending
     */
    val isPending: Boolean
        get() = syncStatus == SyncStatus.PENDING

    /**
     * Check if sync succeeded
     */
    val isSynced: Boolean
        get() = syncStatus == SyncStatus.SYNCED

    /**
     * Check if sync failed (max retries exceeded)
     */
    val isFailed: Boolean
        get() = syncStatus == SyncStatus.FAILED

    /**
     * Check if sync abandoned (permanent error)
     */
    val isAbandoned: Boolean
        get() = syncStatus == SyncStatus.ABANDONED

    /**
     * Check if ready for retry (nextRetryAt <= now)
     */
    fun isReadyForRetry(currentTimeMillis: Long = System.currentTimeMillis()): Boolean {
        return isPending && nextRetryAt != null && nextRetryAt <= currentTimeMillis
    }

    /**
     * Check if max retries exceeded
     */
    val isMaxRetriesExceeded: Boolean
        get() = retryCount >= 7

    /**
     * Get time until next retry (milliseconds, null if no retry scheduled)
     */
    fun getTimeUntilNextRetry(currentTimeMillis: Long = System.currentTimeMillis()): Long? {
        return nextRetryAt?.let { maxOf(0, it - currentTimeMillis) }
    }

    companion object {
        /**
         * Max retry attempts before marking as failed
         */
        const val MAX_RETRY_ATTEMPTS = 7

        /**
         * Create initial sync state (pending, no retries)
         */
        fun initial(notificationId: String): NotificationSyncState {
            return NotificationSyncState(
                notificationId = notificationId,
                syncStatus = SyncStatus.PENDING,
                retryCount = 0,
                nextRetryAt = System.currentTimeMillis() // Retry immediately
            )
        }
    }
}
