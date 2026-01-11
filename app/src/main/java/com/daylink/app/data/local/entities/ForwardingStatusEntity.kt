// data/local/entities/ForwardingStatusEntity.kt
package com.daylink.app.data.local.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Room entity for notification forwarding status tracking
 *
 * **Feature**: 033 - Android Notifications System
 * **Phase**: 2 - Foundational Infrastructure (T009)
 *
 * Tracks notification forwarding to each channel with retry logic.
 * Implements exponential backoff for failed forwarding attempts (1s, 2s, 4s).
 *
 * **State Transitions**:
 * - pending → success (on successful forwarding)
 * - pending → failed (after retry)
 * - failed → success (on successful retry)
 * - failed → failed (after 3 failed attempts, no more retries)
 *
 * **Same-Channel Exclusion Rule**:
 * Notification received via channel X must NOT be forwarded to channel X again.
 * This rule is enforced in NotificationForwardingService business logic.
 *
 * **Indexes**:
 * - Primary: id (auto-increment)
 * - Composite: (notificationId, channel) for querying status by notification and channel
 * - Composite: (status, nextRetryAt) for retry queries
 *
 * **Relationships**:
 * - Many-to-One with NotificationEntity (notificationId)
 *
 * @see NotificationEntity Parent notification
 * @see ForwardingStatusDao DAO for forwarding operations
 */
@Entity(
    tableName = "forwarding_status",
    foreignKeys = [
        ForeignKey(
            entity = NotificationEntity::class,
            parentColumns = ["id"],
            childColumns = ["notification_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["notification_id", "channel"], name = "idx_forwarding_status_notification_channel"),
        Index(value = ["status", "next_retry_at"], name = "idx_forwarding_status_retry")
    ]
)
data class ForwardingStatusEntity(
    /**
     * Unique forwarding attempt identifier (auto-increment)
     */
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0,

    /**
     * Foreign key to notifications.id (UUID format)
     */
    @ColumnInfo(name = "notification_id")
    val notificationId: String,

    /**
     * Forwarding destination channel
     *
     * Valid values: mobile_notification, mobile_voice, browser
     */
    @ColumnInfo(name = "channel")
    val channel: String,

    /**
     * Delivery state
     *
     * Valid values: pending, success, failed
     */
    @ColumnInfo(name = "status")
    val status: String,

    /**
     * Human-readable error reason if failed (nullable)
     *
     * Examples:
     * - "Browser not connected"
     * - "TTS disabled in settings"
     * - "Network timeout after 10s"
     */
    @ColumnInfo(name = "error_reason")
    val errorReason: String? = null,

    /**
     * Number of forwarding attempts (0-3)
     *
     * - 0: No attempts yet
     * - 1-2: Retry attempts with exponential backoff
     * - 3: Final attempt, no more retries
     */
    @ColumnInfo(name = "attempt_count")
    val attemptCount: Int = 0,

    /**
     * Timestamp of last forwarding attempt (Unix milliseconds, nullable)
     */
    @ColumnInfo(name = "attempted_at")
    val attemptedAt: Long? = null,

    /**
     * Timestamp when forwarding succeeded (Unix milliseconds, nullable)
     * null if not successful yet
     */
    @ColumnInfo(name = "succeeded_at")
    val succeededAt: Long? = null,

    /**
     * Scheduled time for next retry (Unix milliseconds, nullable)
     *
     * Calculated as: attemptedAt + exponentialDelay(attemptCount)
     * Delays: 1s, 2s, 4s
     */
    @ColumnInfo(name = "next_retry_at")
    val nextRetryAt: Long? = null
)
