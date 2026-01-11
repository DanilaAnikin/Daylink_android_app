package com.daylink.app.data.models

import java.time.Instant

/**
 * Data model for captured Android notifications (Feature 030: Notifications System, User Story 3).
 *
 * NOTE: This is a legacy data model that is no longer a Room entity.
 * The captured_notifications table was dropped in migration 23→24.
 * This class is kept for compatibility with existing code that references it.
 *
 * **Migration History:**
 * - v22-23: Created captured_notifications table
 * - v23-24: Dropped captured_notifications table, replaced by NotificationEntity
 *
 * **Current Usage:**
 * - Used as a data transfer object (DTO) in legacy code
 * - Conversion helper: NotificationEntity.toCapturedNotification()
 * - NOT a database entity (no @Entity annotation)
 *
 * **Replacement:**
 * - Use NotificationEntity for all new notification storage
 * - See com.daylink.app.data.local.entities.NotificationEntity
 *
 * @property id Auto-increment primary key (legacy)
 * @property appName Package name of notification source app (e.g., "com.whatsapp")
 * @property message Notification message content (max 50,000 characters per backend limit)
 * @property timestamp When notification was posted to Android status bar
 * @property workspaceId Personal workspace UUID (null until synced)
 * @property syncStatus Sync state: 'pending', 'synced', 'failed'
 * @property createdAt When notification was captured by listener
 *
 * @see com.daylink.app.data.local.entities.NotificationEntity Current notification entity
 * @see com.daylink.app.data.local.dao.NotificationDao
 */
data class CapturedNotification(
    val id: Long = 0,

    /**
     * Package name of the app that posted the notification.
     *
     * Examples: "com.whatsapp", "com.telegram", "com.slack"
     *
     * Maps to backend field: Notification.source_app (VARCHAR 255)
     */
    val appName: String,

    /**
     * Notification message content.
     *
     * Truncated to 50,000 characters to match backend Notification.message limit (FR-034).
     * Full notification text extracted from NotificationCompat.MessagingStyle or
     * notification.extras.getCharSequence(Notification.EXTRA_TEXT).
     *
     * Maps to backend field: Notification.message (TEXT, 1-50,000 chars)
     */
    val message: String,

    /**
     * Timestamp when notification was posted to Android status bar.
     *
     * Extracted from StatusBarNotification.getPostTime().
     * Used for ordering and deduplication.
     */
    val timestamp: Instant,

    /**
     * Personal workspace UUID where notification will be synced.
     *
     * - null: Not yet synced (sync_status = 'pending')
     * - UUID: Successfully synced to personal workspace
     *
     * Retrieved from GET /api/v1/workspaces/personal on first sync.
     * Cached in app preferences to avoid repeated API calls.
     *
     * Maps to backend field: Notification.workspace_id (UUID)
     */
    val workspaceId: String?,

    /**
     * Synchronization status.
     *
     * Values:
     * - 'pending': Waiting for sync to backend
     * - 'synced': Successfully sent to backend API
     * - 'failed': Sync failed after max retries (7 attempts)
     * - 'abandoned': Permanent error (400/403/404) - no retry
     *
     * Queried by NotificationSyncWorker to fetch pending notifications.
     */
    val syncStatus: String, // 'pending', 'synced', 'failed', 'abandoned'

    /**
     * When notification was captured by DaylinkNotificationListener.
     *
     * Used for debugging, retention policy, and analytics.
     * Different from timestamp (which is when notification was posted by source app).
     */
    val createdAt: Instant,

    /**
     * Number of sync retry attempts made (Phase 18, Task T144, FR-039).
     *
     * - 0: First attempt
     * - 1-6: Retry attempts with exponential backoff
     * - 7: Max retries exhausted → status = 'failed'
     *
     * Used for:
     * - Exponential backoff calculation
     * - Debugging failed syncs
     * - Metrics on sync reliability
     *
     * Incremented on each failed sync attempt.
     */
    val retryCount: Int = 0,

    /**
     * Last error message from failed sync attempt (Phase 18, Task T144, FR-040).
     *
     * Stores:
     * - HTTP error codes (e.g., "HTTP 500: Internal Server Error")
     * - Network errors (e.g., "Network timeout: Connection refused")
     * - Validation errors (e.g., "HTTP 400: Invalid message format")
     *
     * Used for:
     * - Debugging sync failures
     * - Permanent error detection (400/403/404)
     * - User-facing error messages
     *
     * Null if sync never attempted or last sync succeeded.
     */
    val lastErrorMessage: String? = null,

    /**
     * Whether notification was filtered out by notification filtering rules.
     *
     * - true: Notification matched filtering rules (e.g., app not in workspace)
     * - false: Notification passed filtering and should be shown by default
     *
     * Used for:
     * - "Show other apps" toggle in NotificationsScreen
     * - Filtering UI to hide/show filtered notifications
     *
     * Maps to domain field: Notification.filteredOut
     */
    val filteredOut: Boolean = false
) {
    companion object {
        /**
         * Maximum message length enforced by backend (FR-034).
         *
         * Backend Notification.message field accepts 1-50,000 characters.
         * Messages longer than this are truncated before sync.
         */
        const val MAX_MESSAGE_LENGTH = 50_000

        /**
         * Source channel constant for Android notifications.
         *
         * Sent to backend as Notification.source_channel = 'android_notification'
         * Distinguishes from other sources (android_voice, browser, api, etc.)
         */
        const val SOURCE_CHANNEL = "android_notification"

        /**
         * Sync status constants.
         */
        const val SYNC_STATUS_PENDING = "pending"
        const val SYNC_STATUS_SYNCED = "synced"
        const val SYNC_STATUS_FAILED = "failed"
        const val SYNC_STATUS_ABANDONED = "abandoned" // Phase 18: Permanent errors (400/403/404)

        /**
         * Maximum retry attempts before marking as failed (Phase 18, FR-032).
         */
        const val MAX_RETRY_ATTEMPTS = 7
    }

    /**
     * Truncate message to backend limit before sync.
     *
     * @return Truncated message (max 50,000 characters)
     */
    fun getTruncatedMessage(): String {
        return message.take(MAX_MESSAGE_LENGTH)
    }

    /**
     * Check if notification is ready for sync.
     *
     * @return true if sync_status = 'pending', false otherwise
     */
    fun isPendingSync(): Boolean {
        return syncStatus == SYNC_STATUS_PENDING
    }

    /**
     * Check if notification was successfully synced.
     *
     * @return true if sync_status = 'synced' and workspaceId is not null
     */
    fun isSynced(): Boolean {
        return syncStatus == SYNC_STATUS_SYNCED && workspaceId != null
    }
}
