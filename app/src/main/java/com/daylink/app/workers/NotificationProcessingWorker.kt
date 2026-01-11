package com.daylink.app.workers

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.daylink.app.data.local.dao.NotificationDao
import com.daylink.app.data.local.dao.toCapturedNotification
import com.daylink.app.data.models.CapturedNotification
import com.daylink.app.domain.usecases.SyncNotificationUseCase
import com.google.gson.Gson
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.time.Instant

/**
 * WorkManager worker for processing FCM notifications on background thread.
 *
 * Implements Phase 20 requirements:
 * - T162: Heavy operations (database writes, network calls) on background thread
 * - FR-038: All operations on Dispatchers.IO (no main thread blocking)
 * - SC-003: Main thread execution time <50ms (heavy work offloaded here)
 *
 * **Architecture:**
 * - Worker Layer: Offloads heavy operations from onMessageReceived()
 * - Executes on background thread pool (not main thread)
 * - Automatic retry with exponential backoff (WorkManager built-in)
 * - Survives app restarts and device reboots
 *
 * **Processing Flow:**
 * 1. Receive notification data from FcmNotificationService
 * 2. Parse notification payload (JSON deserialization)
 * 3. Insert notification into local database (Dispatchers.IO)
 * 4. Sync notification to backend API (Dispatchers.IO)
 * 5. Return Result.success() or Result.retry()
 *
 * **Error Handling:**
 * - All exceptions caught and logged
 * - Failed operations return Result.retry() for automatic retry
 * - WorkManager handles retry logic with exponential backoff
 * - Maximum retry attempts configured in WorkRequest
 *
 * **Dependencies:**
 * - NotificationDao: Database operations
 * - SyncNotificationUseCase: Network sync operations
 * - Hilt: Dependency injection with @HiltWorker + @AssistedInject
 *
 * **Usage:**
 * ```kotlin
 * val workRequest = OneTimeWorkRequestBuilder<NotificationProcessingWorker>()
 *     .setInputData(workDataOf("notification_data" to notificationJson))
 *     .build()
 * WorkManager.getInstance(context).enqueue(workRequest)
 * ```
 *
 * @param context Application context (provided by WorkManager)
 * @param params Worker parameters (provided by WorkManager)
 * @property notificationDao DAO for local database storage
 * @property syncNotificationUseCase Use case for sync with retry logic
 *
 * @see FcmNotificationService
 * @see SyncNotificationUseCase
 * @see NotificationDao
 */
@HiltWorker
class NotificationProcessingWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val notificationDao: NotificationDao,
    private val syncNotificationUseCase: SyncNotificationUseCase
) : CoroutineWorker(context, params) {

    companion object {
        private const val TAG = "NotificationProcessingWorker"

        /**
         * Input data keys for WorkManager.
         */
        const val KEY_MESSAGE = "message"
        const val KEY_APP_NAME = "app_name"
        const val KEY_WORKSPACE_ID = "workspace_id"
    }

    private val gson = Gson()

    /**
     * Execute worker on background thread.
     *
     * **Threading:**
     * - Executes on Dispatchers.IO (WorkManager default)
     * - withContext(Dispatchers.IO) ensures database and network on background thread
     * - No main thread blocking
     *
     * **Flow:**
     * 1. Extract notification data from input
     * 2. Create CapturedNotification entity
     * 3. Insert into local database (offline queue)
     * 4. Attempt sync via SyncNotificationUseCase
     * 5. Return success or retry
     *
     * **Return Values:**
     * - Result.success(): Notification processed successfully
     * - Result.retry(): Processing failed, WorkManager will retry
     * - Result.failure(): Permanent failure, no retry
     *
     * @return Result indicating success, retry, or failure
     */
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        // Early return if notification capture is disabled
        if (!com.daylink.app.settings.AppSettings.isNotificationCaptureEnabled(applicationContext)) {
            Timber.d("$TAG: Notification capture disabled, skipping work")
            return@withContext Result.success()
        }

        try {
            Timber.d("$TAG: Starting notification processing on background thread")

            // Extract notification data from input
            val message = inputData.getString(KEY_MESSAGE) ?: run {
                Timber.w("$TAG: Missing message field in input data")
                return@withContext Result.failure()
            }

            val appName = inputData.getString(KEY_APP_NAME) ?: "unknown"
            val workspaceId = inputData.getString(KEY_WORKSPACE_ID) ?: run {
                Timber.w("$TAG: Missing workspace_id field in input data")
                return@withContext Result.failure()
            }

            Timber.i("$TAG: Processing notification from app: $appName")

            // Create notification entity
            val notification = CapturedNotification(
                id = 0, // Auto-increment
                appName = appName,
                message = message,
                timestamp = Instant.now(),
                workspaceId = null, // Set after successful sync
                syncStatus = CapturedNotification.SYNC_STATUS_PENDING,
                createdAt = Instant.now(),
                retryCount = 0,
                lastErrorMessage = null
            )

            // Insert into local database (offline queue)
            // Database operation on Dispatchers.IO (FR-038)
            val notificationId = notificationDao.insert(notification)
            Timber.d("$TAG: Notification stored in database with ID: $notificationId")

            // Load notification with generated ID
            val storedNotification = notificationDao.getById(notificationId) ?: run {
                Timber.e("$TAG: Failed to retrieve stored notification with ID: $notificationId")
                return@withContext Result.retry()
            }

            // Attempt sync via use case (with exponential backoff retry)
            // Network operation on Dispatchers.IO (FR-038)
            val syncSuccess = syncNotificationUseCase.syncNotification(
                notification = storedNotification?.toCapturedNotification() ?: return@withContext Result.retry(),
                workspaceId = workspaceId
            )

            if (syncSuccess) {
                Timber.i("$TAG: Notification synced successfully: $notificationId")
                return@withContext Result.success()
            } else {
                Timber.w("$TAG: Notification sync failed, will retry: $notificationId")
                // WorkManager will retry with exponential backoff
                return@withContext Result.retry()
            }

        } catch (e: Exception) {
            Timber.e(e, "$TAG: Exception during notification processing")
            // Return retry for transient errors
            return@withContext Result.retry()
        }
    }
}
