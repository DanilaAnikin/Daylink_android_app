package com.daylink.app.service

import android.content.Context
import android.util.Log
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.daylink.app.data.AppDatabase
import com.daylink.app.data.models.CapturedNotification
import com.daylink.app.network.NotificationApiService
import com.daylink.app.network.models.CreateNotificationRequest
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * WorkManager worker for syncing captured notifications to backend API.
 *
 * **Feature**: 030 - Notifications System (User Story 3: Android Notification Capture)
 * **Tasks**: T085, T086
 *
 * **Functionality**:
 * - Fetches pending notifications from Room database (sync_status='pending')
 * - Gets personal workspace ID from backend (cached after first fetch)
 * - POSTs each notification to backend API
 * - Updates sync status (synced/failed) in database
 * - Handles errors with exponential backoff retry (WorkManager automatic)
 *
 * **Sync Flow**:
 * 1. Fetch pending notifications: notificationDao.getPendingSync()
 * 2. Get personal workspace ID: GET /api/v1/workspaces/personal (cached)
 * 3. For each notification:
 *    a. Build request: {message, source_app, source_channel='android_notification'}
 *    b. POST to /api/v1/workspaces/{workspace_id}/notifications
 *    c. On success: Update sync_status='synced', set workspace_id
 *    d. On failure: Return Result.retry() (WorkManager handles backoff)
 * 4. Return Result.success() when all notifications synced
 *
 * **Error Handling**:
 * - 400 Bad Request: Mark as failed (invalid data)
 * - 401 Unauthorized: Retry after token refresh (AuthInterceptor handles this)
 * - 403 Forbidden: Mark as failed (permission issue)
 * - 404 Not Found: Refresh personal workspace ID and retry
 * - 429 Too Many Requests: Retry with exponential backoff
 * - 503 Service Unavailable: Retry with exponential backoff
 * - Network errors: Retry with exponential backoff
 *
 * **WorkManager Configuration**:
 * - Constraints: CONNECTED network required
 * - Backoff policy: EXPONENTIAL with 30-second initial delay
 * - Max retries: 10 attempts (WorkManager default)
 *
 * **Caching Strategy**:
 * - Personal workspace ID cached in SharedPreferences after first fetch
 * - Cache key: "personal_workspace_id"
 * - Cache invalidation: On 404 error or user logout
 *
 * **Triggering**:
 * - DaylinkNotificationListener triggers on each notification capture
 * - Manual trigger: WorkManager.enqueue(OneTimeWorkRequest)
 * - Periodic trigger: PeriodicWorkRequest every 15 minutes (optional)
 *
 * @param context Application context
 * @param workerParams Worker parameters
 * @param database Injected AppDatabase instance
 * @param notificationApiService Injected Retrofit API service
 */
@HiltWorker
class NotificationSyncWorker @AssistedInject constructor(
    @Assisted private val context: Context,
    @Assisted workerParams: WorkerParameters,
    private val database: AppDatabase,
    private val notificationApiService: NotificationApiService
) : CoroutineWorker(context, workerParams) {

    companion object {
        private const val TAG = "NotificationSyncWorker"

        // SharedPreferences keys for caching
        private const val PREFS_NAME = "notification_sync_prefs"
        private const val KEY_PERSONAL_WORKSPACE_ID = "personal_workspace_id"

        // Retry configuration
        private const val MAX_SYNC_RETRIES = 7 // Per notification (before marking as failed)
        // Exponential backoff: 2^(n-1) seconds = 1s, 2s, 4s, 8s, 16s, 32s, 64s
    }

    /**
     * Main work execution method.
     *
     * **Task**: T086 - Implement API Sync Logic
     *
     * **Flow**:
     * 1. Check network connectivity
     * 2. Fetch pending notifications
     * 3. Get personal workspace ID (cached)
     * 4. Sync each notification to backend
     * 5. Return success or retry result
     *
     * **Return Values**:
     * - Result.success(): All notifications synced successfully
     * - Result.retry(): Network error or API error (WorkManager retries with backoff)
     * - Result.failure(): Permanent failure (should not happen)
     */
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        // Early return if notification capture is disabled
        if (!com.daylink.app.settings.AppSettings.isNotificationCaptureEnabled(context)) {
            Log.d(TAG, "Notification capture disabled, skipping sync work")
            return@withContext Result.success()
        }

        Log.d(TAG, "Starting notification sync work")

        try {
            // 1. Fetch pending notifications from database
            val currentTimeMillis = System.currentTimeMillis()
            val syncStateDao = database.notificationSyncStateDao()
            val notificationDao = database.notificationDao()

            // Get pending sync states (ready for retry)
            val pendingSyncStates = syncStateDao.getPendingSync(currentTimeMillis)

            if (pendingSyncStates.isEmpty()) {
                Log.d(TAG, "No pending notifications to sync")
                return@withContext Result.success()
            }

            Log.d(TAG, "Found ${pendingSyncStates.size} pending sync states")

            // Load corresponding NotificationEntity for each sync state
            // Note: We work with NotificationEntity directly since it contains all needed data
            val pendingPairs = pendingSyncStates.mapNotNull { syncState ->
                val notification = notificationDao.getById(syncState.notificationId)
                if (notification == null) {
                    Log.w(TAG, "Notification ${syncState.notificationId} not found in database, skipping")
                    null
                } else {
                    Pair(notification, syncState)
                }
            }

            if (pendingPairs.isEmpty()) {
                Log.d(TAG, "No valid notifications to sync after filtering")
                return@withContext Result.success()
            }

            Log.d(TAG, "Found ${pendingPairs.size} pending notifications")

            // 2. Get personal workspace ID (cached)
            val workspaceId = getPersonalWorkspaceId() ?: run {
                Log.e(TAG, "Failed to get personal workspace ID, will retry")
                return@withContext Result.retry()
            }

            Log.d(TAG, "Using personal workspace ID: $workspaceId")

            // 3. Sync each notification
            var hasRetryableError = false
            var successCount = 0
            var failedCount = 0

            for ((notification, syncState) in pendingPairs) {
                val result = syncNotification(notification, syncState, workspaceId)

                when (result) {
                    SyncResult.SUCCESS -> {
                        successCount++
                        Log.d(TAG, "Successfully synced notification ${notification.id}")
                    }
                    SyncResult.RETRY -> {
                        hasRetryableError = true
                        Log.w(TAG, "Retryable error for notification ${notification.id}")
                    }
                    SyncResult.FAILED -> {
                        failedCount++
                        Log.e(TAG, "Permanently failed to sync notification ${notification.id}")
                    }
                }
            }

            Log.d(TAG, "Sync completed - Success: $successCount, Failed: $failedCount, Retry: ${pendingPairs.size - successCount - failedCount}")

            // 4. Return result based on outcomes
            return@withContext when {
                hasRetryableError -> Result.retry() // Retry entire batch if any notification had retryable error
                successCount > 0 -> Result.success() // At least some notifications synced
                else -> Result.failure() // All failed permanently (should not happen)
            }

        } catch (e: Exception) {
            Log.e(TAG, "Unexpected error during sync", e)
            return@withContext Result.retry()
        }
    }

    /**
     * Get personal workspace ID from cache or fetch from backend.
     *
     * **Caching Strategy**:
     * - First call: Fetch from GET /api/v1/workspaces/personal and cache
     * - Subsequent calls: Return cached value
     * - Cache invalidation: On 404 error or user logout
     *
     * @return Personal workspace UUID or null on error
     */
    private suspend fun getPersonalWorkspaceId(): String? {
        // Check cache first
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val cachedWorkspaceId = prefs.getString(KEY_PERSONAL_WORKSPACE_ID, null)

        if (!cachedWorkspaceId.isNullOrBlank()) {
            Log.d(TAG, "Using cached personal workspace ID")
            return cachedWorkspaceId
        }

        // Fetch from backend
        Log.d(TAG, "Fetching personal workspace ID from backend")

        return try {
            val response = notificationApiService.getPersonalWorkspace()

            if (response.isSuccessful) {
                val workspaceId = response.body()?.id

                if (workspaceId != null) {
                    // Cache workspace ID
                    prefs.edit().putString(KEY_PERSONAL_WORKSPACE_ID, workspaceId).apply()
                    Log.d(TAG, "Cached personal workspace ID: $workspaceId")
                    workspaceId
                } else {
                    Log.e(TAG, "Personal workspace response body is null")
                    null
                }
            } else {
                Log.e(TAG, "Failed to fetch personal workspace: ${response.code()} ${response.message()}")
                null
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error fetching personal workspace ID", e)
            null
        }
    }

    /**
     * Clear cached personal workspace ID.
     *
     * Called when 404 error indicates workspace doesn't exist or on user logout.
     */
    private fun clearPersonalWorkspaceCache() {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().remove(KEY_PERSONAL_WORKSPACE_ID).apply()
        Log.d(TAG, "Cleared personal workspace cache")
    }

    /**
     * Sync single notification to backend API.
     *
     * **Task**: T086 (part of API sync implementation)
     *
     * **Flow**:
     * 1. Build CreateNotificationRequest
     * 2. POST to /api/v1/workspaces/{workspace_id}/notifications
     * 3. Handle response:
     *    - 201 Created: Update sync_status='synced', set workspace_id
     *    - 400 Bad Request: Mark as failed (invalid data)
     *    - 401 Unauthorized: Return retry (AuthInterceptor handles refresh)
     *    - 403 Forbidden: Mark as failed (permission issue)
     *    - 404 Not Found: Clear cache and return retry
     *    - 429 Too Many Requests: Return retry (backoff)
     *    - 503 Service Unavailable: Return retry
     *    - Network error: Return retry
     *
     * @param notification Notification entity to sync
     * @param syncState Current sync state entity
     * @param workspaceId Personal workspace UUID
     * @return Sync result (SUCCESS, RETRY, FAILED)
     */
    private suspend fun syncNotification(
        notification: com.daylink.app.data.local.entities.NotificationEntity,
        syncState: com.daylink.app.data.local.entities.NotificationSyncStateEntity,
        workspaceId: String
    ): SyncResult {
        try {
            // Build request (matching backend schema: message, source_channel, source_app)
            // Use searchableContent (plaintext) instead of encrypted message
            val truncatedMessage = notification.searchableContent.take(CapturedNotification.MAX_MESSAGE_LENGTH)

            val request = CreateNotificationRequest(
                message = truncatedMessage,
                sourceChannel = notification.sourceChannel,
                sourceApp = notification.sourceApp ?: "unknown"
            )

            Log.d(TAG, "Syncing notification ${notification.id}: ${notification.sourceApp}")

            // POST to backend
            val response = notificationApiService.createNotification(workspaceId, request)

            // Handle response
            return when (response.code()) {
                201 -> {
                    // Success: Update sync status to 'synced'
                    val syncStateDao = database.notificationSyncStateDao()
                    val notificationDao = database.notificationDao()
                    val currentTime = System.currentTimeMillis()

                    // Mark sync state as synced
                    syncStateDao.markSynced(
                        notificationId = notification.id,
                        syncedAt = currentTime
                    )

                    // Update workspace_id in notification entity if not already set
                    if (notification.workspaceId != workspaceId) {
                        val updatedNotification = notification.copy(
                            workspaceId = workspaceId,
                            updatedAt = currentTime
                        )
                        notificationDao.update(updatedNotification)
                    }

                    Log.d(TAG, "Notification ${notification.id} synced successfully")
                    SyncResult.SUCCESS
                }

                400 -> {
                    // Bad request: Mark as abandoned (invalid data - permanent failure)
                    val syncStateDao = database.notificationSyncStateDao()
                    val currentTime = System.currentTimeMillis()
                    val errorMessage = "HTTP 400: Bad Request - Invalid notification data"

                    syncStateDao.markAbandoned(
                        notificationId = notification.id,
                        lastError = errorMessage,
                        lastAttemptAt = currentTime
                    )

                    Log.e(TAG, "Notification ${notification.id} abandoned: Bad request (400)")
                    SyncResult.FAILED
                }

                401 -> {
                    // Unauthorized: Retry with exponential backoff (AuthInterceptor should refresh token)
                    val syncStateDao = database.notificationSyncStateDao()
                    val currentTime = System.currentTimeMillis()
                    val newRetryCount = syncState.retryCount + 1

                    if (newRetryCount >= MAX_SYNC_RETRIES) {
                        syncStateDao.markMaxRetriesExceeded(
                            notificationId = notification.id,
                            retryCount = newRetryCount,
                            lastError = "HTTP 401: Unauthorized - Max retries exceeded",
                            lastAttemptAt = currentTime
                        )
                        Log.e(TAG, "Notification ${notification.id} exceeded max retries (401)")
                        SyncResult.FAILED
                    } else {
                        val delaySeconds = (1 shl (newRetryCount - 1)).toLong() // 2^(n-1) seconds
                        val nextRetryAt = currentTime + (delaySeconds * 1000)

                        syncStateDao.markFailed(
                            notificationId = notification.id,
                            retryCount = newRetryCount,
                            lastError = "HTTP 401: Unauthorized",
                            lastAttemptAt = currentTime,
                            nextRetryAt = nextRetryAt
                        )
                        Log.w(TAG, "Notification ${notification.id} unauthorized (401), will retry in ${delaySeconds}s (attempt ${newRetryCount}/${MAX_SYNC_RETRIES})")
                        SyncResult.RETRY
                    }
                }

                403 -> {
                    // Forbidden: Mark as abandoned (permission issue - permanent failure)
                    val syncStateDao = database.notificationSyncStateDao()
                    val currentTime = System.currentTimeMillis()
                    val errorMessage = "HTTP 403: Forbidden - Permission denied"

                    syncStateDao.markAbandoned(
                        notificationId = notification.id,
                        lastError = errorMessage,
                        lastAttemptAt = currentTime
                    )

                    Log.e(TAG, "Notification ${notification.id} abandoned: Forbidden (403)")
                    SyncResult.FAILED
                }

                404 -> {
                    // Not found: Clear workspace cache and retry
                    clearPersonalWorkspaceCache()
                    Log.w(TAG, "Workspace not found (404), cleared cache and will retry")
                    SyncResult.RETRY
                }

                429 -> {
                    // Rate limited: Retry with exponential backoff
                    val syncStateDao = database.notificationSyncStateDao()
                    val currentTime = System.currentTimeMillis()
                    val newRetryCount = syncState.retryCount + 1

                    if (newRetryCount >= MAX_SYNC_RETRIES) {
                        syncStateDao.markMaxRetriesExceeded(
                            notificationId = notification.id,
                            retryCount = newRetryCount,
                            lastError = "HTTP 429: Rate Limited - Max retries exceeded",
                            lastAttemptAt = currentTime
                        )
                        Log.e(TAG, "Notification ${notification.id} exceeded max retries (429)")
                        SyncResult.FAILED
                    } else {
                        val delaySeconds = (1 shl (newRetryCount - 1)).toLong() // 2^(n-1) seconds
                        val nextRetryAt = currentTime + (delaySeconds * 1000)

                        syncStateDao.markFailed(
                            notificationId = notification.id,
                            retryCount = newRetryCount,
                            lastError = "HTTP 429: Rate Limited",
                            lastAttemptAt = currentTime,
                            nextRetryAt = nextRetryAt
                        )
                        Log.w(TAG, "Notification ${notification.id} rate limited (429), will retry in ${delaySeconds}s (attempt ${newRetryCount}/${MAX_SYNC_RETRIES})")
                        SyncResult.RETRY
                    }
                }

                in 500..599 -> {
                    // Server error: Retry with exponential backoff
                    val syncStateDao = database.notificationSyncStateDao()
                    val currentTime = System.currentTimeMillis()
                    val newRetryCount = syncState.retryCount + 1

                    if (newRetryCount >= MAX_SYNC_RETRIES) {
                        syncStateDao.markMaxRetriesExceeded(
                            notificationId = notification.id,
                            retryCount = newRetryCount,
                            lastError = "HTTP ${response.code()}: Server Error - Max retries exceeded",
                            lastAttemptAt = currentTime
                        )
                        Log.e(TAG, "Notification ${notification.id} exceeded max retries (${response.code()})")
                        SyncResult.FAILED
                    } else {
                        val delaySeconds = (1 shl (newRetryCount - 1)).toLong() // 2^(n-1) seconds
                        val nextRetryAt = currentTime + (delaySeconds * 1000)

                        syncStateDao.markFailed(
                            notificationId = notification.id,
                            retryCount = newRetryCount,
                            lastError = "HTTP ${response.code()}: Server Error",
                            lastAttemptAt = currentTime,
                            nextRetryAt = nextRetryAt
                        )
                        Log.w(TAG, "Notification ${notification.id} server error (${response.code()}), will retry in ${delaySeconds}s (attempt ${newRetryCount}/${MAX_SYNC_RETRIES})")
                        SyncResult.RETRY
                    }
                }

                else -> {
                    // Unexpected status: Retry with exponential backoff
                    val syncStateDao = database.notificationSyncStateDao()
                    val currentTime = System.currentTimeMillis()
                    val newRetryCount = syncState.retryCount + 1

                    if (newRetryCount >= MAX_SYNC_RETRIES) {
                        syncStateDao.markMaxRetriesExceeded(
                            notificationId = notification.id,
                            retryCount = newRetryCount,
                            lastError = "HTTP ${response.code()}: Unexpected Status - Max retries exceeded",
                            lastAttemptAt = currentTime
                        )
                        Log.e(TAG, "Notification ${notification.id} exceeded max retries (${response.code()})")
                        SyncResult.FAILED
                    } else {
                        val delaySeconds = (1 shl (newRetryCount - 1)).toLong() // 2^(n-1) seconds
                        val nextRetryAt = currentTime + (delaySeconds * 1000)

                        syncStateDao.markFailed(
                            notificationId = notification.id,
                            retryCount = newRetryCount,
                            lastError = "HTTP ${response.code()}: Unexpected Status",
                            lastAttemptAt = currentTime,
                            nextRetryAt = nextRetryAt
                        )
                        Log.w(TAG, "Notification ${notification.id} unexpected status (${response.code()}), will retry in ${delaySeconds}s (attempt ${newRetryCount}/${MAX_SYNC_RETRIES})")
                        SyncResult.RETRY
                    }
                }
            }

        } catch (e: Exception) {
            // Network exception or other transient error: Retry with exponential backoff
            val syncStateDao = database.notificationSyncStateDao()
            val currentTime = System.currentTimeMillis()
            val newRetryCount = syncState.retryCount + 1

            if (newRetryCount >= MAX_SYNC_RETRIES) {
                syncStateDao.markMaxRetriesExceeded(
                    notificationId = notification.id,
                    retryCount = newRetryCount,
                    lastError = e.message ?: "Unknown error - Max retries exceeded",
                    lastAttemptAt = currentTime
                )
                Log.e(TAG, "Notification ${notification.id} exceeded max retries: ${e.message}", e)
                return SyncResult.FAILED
            } else {
                val delaySeconds = (1 shl (newRetryCount - 1)).toLong() // 2^(n-1) seconds
                val nextRetryAt = currentTime + (delaySeconds * 1000)

                syncStateDao.markFailed(
                    notificationId = notification.id,
                    retryCount = newRetryCount,
                    lastError = e.message,
                    lastAttemptAt = currentTime,
                    nextRetryAt = nextRetryAt
                )
                Log.e(TAG, "Notification ${notification.id} error, will retry in ${delaySeconds}s (attempt ${newRetryCount}/${MAX_SYNC_RETRIES}): ${e.message}", e)
                return SyncResult.RETRY
            }
        }
    }

    /**
     * Sync result enum for notification sync operations.
     */
    private enum class SyncResult {
        SUCCESS,  // Notification synced successfully
        RETRY,    // Retryable error (network, 401, 429, 5xx)
        FAILED    // Permanent failure (400, 403)
    }
}
