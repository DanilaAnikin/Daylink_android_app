package com.daylink.app.domain.usecases

import android.util.Log
import com.daylink.app.data.local.dao.NotificationDao
import com.daylink.app.data.models.CapturedNotification
import com.daylink.app.network.NotificationApiService
import com.daylink.app.network.models.CreateNotificationRequest
import kotlinx.coroutines.delay
import retrofit2.HttpException
import javax.inject.Inject

/**
 * **DEPRECATED**: Use case for syncing captured notifications to backend (Feature 030 - OLD).
 *
 * **WARNING**: This class is part of the OLD notification system (Feature 030) and is incompatible
 * with the NEW notification system (Feature 033) currently being implemented.
 *
 * **Legacy Context**:
 * - Feature 030: Captured notifications from Android NotificationListenerService
 * - Entity: CapturedNotification (captured_notifications table)
 * - Used by: NotificationProcessingWorker, FcmNotificationService
 *
 * **New System (Feature 033)**:
 * - Entity: NotificationEntity (notifications table)
 * - Repository: NotificationRepositoryImpl
 * - Use Cases: GetNotificationsUseCase, SearchNotificationsUseCase
 *
 * **Migration Path**:
 * This class will be REMOVED once Feature 030 is fully deprecated and replaced by Feature 033.
 * Do NOT add new features to this class. Use NotificationRepositoryImpl instead.
 *
 * @property notificationDao DAO for database operations (Feature 030 - OLD)
 * @property notificationApiService Retrofit service for backend API calls
 *
 * @see CapturedNotification Legacy notification entity (Feature 030)
 * @see com.daylink.app.data.repository.NotificationRepositoryImpl New repository (Feature 033)
 */
@Deprecated(
    message = "Use NotificationRepositoryImpl instead (Feature 033). This class is for Feature 030 (OLD).",
    replaceWith = ReplaceWith(
        "NotificationRepositoryImpl",
        "com.daylink.app.data.repository.NotificationRepositoryImpl"
    ),
    level = DeprecationLevel.WARNING
)
class SyncNotificationUseCase @Inject constructor(
    private val notificationDao: NotificationDao,
    private val notificationApiService: NotificationApiService
) {

    companion object {
        private const val TAG = "SyncNotificationUseCase"

        /**
         * Exponential backoff delays in milliseconds (FR-032).
         *
         * Delays: 1s, 2s, 4s, 8s, 16s, 32s, 64s
         * Total 7 attempts (1 initial + 6 retries)
         */
        private val RETRY_DELAYS_MS = listOf(
            1_000L,   // 1 second
            2_000L,   // 2 seconds
            4_000L,   // 4 seconds
            8_000L,   // 8 seconds
            16_000L,  // 16 seconds
            32_000L,  // 32 seconds
            64_000L   // 64 seconds
        )

        /**
         * Permanent error HTTP status codes (FR-034).
         *
         * These errors indicate the request will never succeed:
         * - 400 Bad Request: Invalid data (malformed message)
         * - 403 Forbidden: Not authorized (token invalid/expired)
         * - 404 Not Found: Workspace deleted or doesn't exist
         *
         * No retry attempted for these errors.
         */
        private val PERMANENT_ERROR_CODES = setOf(400, 403, 404)
    }

    /**
     * **DEPRECATED**: Sync notification to backend with exponential backoff retry logic.
     *
     * **WARNING**: This method is part of Feature 030 (OLD) and uses CapturedNotification entity
     * which is incompatible with the NEW notification system (Feature 033).
     *
     * **Stub Implementation**: This method now returns false immediately to prevent runtime errors.
     * The actual sync logic has been moved to NotificationRepositoryImpl.syncPendingNotifications().
     *
     * **Migration**: Use NotificationRepositoryImpl.syncPendingNotifications() instead.
     *
     * @param notification Notification to sync (Feature 030 - OLD)
     * @param workspaceId Target workspace UUID
     * @return false (stub implementation - use NotificationRepositoryImpl instead)
     *
     * @see com.daylink.app.data.repository.NotificationRepositoryImpl.syncPendingNotifications New implementation
     */
    @Deprecated(
        message = "Use NotificationRepositoryImpl.syncPendingNotifications() instead (Feature 033)",
        replaceWith = ReplaceWith(
            "notificationRepository.syncPendingNotifications(workspaceId)",
            "com.daylink.app.data.repository.NotificationRepositoryImpl"
        ),
        level = DeprecationLevel.WARNING
    )
    suspend fun syncNotification(
        notification: CapturedNotification,
        workspaceId: String
    ): Boolean {
        Log.w(TAG, "DEPRECATED: SyncNotificationUseCase.syncNotification() called. " +
                "This method is part of Feature 030 (OLD) and should not be used. " +
                "Use NotificationRepositoryImpl.syncPendingNotifications() instead (Feature 033).")

        // Stub implementation - return false to prevent runtime errors
        // The actual sync logic is now in NotificationRepositoryImpl.syncPendingNotifications()
        return false
    }

    /**
     * Check if HTTP error code indicates a permanent error (FR-034).
     *
     * Permanent errors (no retry):
     * - 400 Bad Request: Invalid data format
     * - 403 Forbidden: Not authorized (expired token, insufficient permissions)
     * - 404 Not Found: Workspace deleted or doesn't exist
     *
     * Transient errors (retry with backoff):
     * - 500 Internal Server Error
     * - 502 Bad Gateway
     * - 503 Service Unavailable
     * - Network timeouts
     *
     * @param httpStatusCode HTTP status code from backend response
     * @return true if permanent error (no retry), false if transient error (retry)
     */
    private fun isPermanentError(httpStatusCode: Int): Boolean {
        return httpStatusCode in PERMANENT_ERROR_CODES
    }
}
