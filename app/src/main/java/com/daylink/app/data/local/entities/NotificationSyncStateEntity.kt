// data/local/entities/NotificationSyncStateEntity.kt
package com.daylink.app.data.local.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Room entity for notification synchronization state tracking
 *
 * **Feature**: 033 - Android Notifications System
 * **Phase**: 2 - Foundational Infrastructure (T008)
 *
 * Tracks sync status for locally captured notifications that need to be sent to backend.
 * Implements exponential backoff retry logic (1s, 2s, 4s, 8s, 16s, 32s, 64s).
 *
 * **State Transitions**:
 * - pending → synced (on successful sync)
 * - pending → failed (after retry)
 * - failed → synced (on successful retry)
 * - failed → abandoned (after 7 failed retries)
 *
 * **Indexes**:
 * - Primary: notificationId
 * - Composite: (syncStatus, nextRetryAt) for WorkManager retry queries
 *
 * **Relationships**:
 * - One-to-One with NotificationEntity (notificationId)
 *
 * @see NotificationEntity Parent notification
 * @see NotificationSyncStateDao DAO for sync operations
 */
@Entity(
    tableName = "notification_sync_state",
    foreignKeys = [
        ForeignKey(
            entity = NotificationEntity::class,
            parentColumns = ["id"],
            childColumns = ["notification_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["sync_status", "next_retry_at"], name = "idx_sync_state_status_retry")
    ]
)
data class NotificationSyncStateEntity(
    /**
     * Foreign key to notifications.id (UUID format)
     */
    @PrimaryKey
    @ColumnInfo(name = "notification_id")
    val notificationId: String,

    /**
     * Sync state
     *
     * Valid values: pending, synced, failed, abandoned
     */
    @ColumnInfo(name = "sync_status")
    val syncStatus: String,

    /**
     * Number of sync attempts (0-7)
     *
     * - 0: No attempts yet
     * - 1-6: Retry attempts with exponential backoff
     * - 7: Final attempt, mark as abandoned if fails
     */
    @ColumnInfo(name = "retry_count")
    val retryCount: Int = 0,

    /**
     * Error message from last failed attempt (nullable)
     *
     * Example: "Network timeout after 30s", "HTTP 500: Internal server error"
     */
    @ColumnInfo(name = "last_error")
    val lastError: String? = null,

    /**
     * Timestamp of last sync attempt (Unix milliseconds, nullable)
     */
    @ColumnInfo(name = "last_attempt_at")
    val lastAttemptAt: Long? = null,

    /**
     * Timestamp when successfully synced (Unix milliseconds, nullable)
     * null if not synced yet
     */
    @ColumnInfo(name = "synced_at")
    val syncedAt: Long? = null,

    /**
     * Scheduled time for next retry (Unix milliseconds, nullable)
     *
     * Calculated as: lastAttemptAt + exponentialDelay(retryCount)
     * Delays: 1s, 2s, 4s, 8s, 16s, 32s, 64s
     */
    @ColumnInfo(name = "next_retry_at")
    val nextRetryAt: Long? = null
)
