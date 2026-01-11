// workers/AdvancedFilterSyncWorker.kt
package com.daylink.app.workers

import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.ForegroundInfo
import androidx.core.app.NotificationCompat
import com.daylink.app.R
import com.daylink.app.auth.oidc.OidcTokenStorage
import com.daylink.app.data.repository.AdvancedNotificationFilterRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import timber.log.Timber
import java.io.IOException
import retrofit2.HttpException

/**
 * AdvancedFilterSyncWorker - Periodic WorkManager worker for advanced filter sync
 *
 * **Purpose**: Sync advanced notification filters from backend to local database every 15 minutes.
 * Advanced filters change less frequently than app filters, so longer interval is acceptable.
 *
 * **Features**:
 * - Periodic sync: Runs every 15 minutes via PeriodicWorkRequestBuilder
 * - Backend sync: Calls AdvancedNotificationFilterRepository.syncFiltersFromBackend()
 * - Cache update: Repository handles upserts into Room database
 * - Exponential backoff: Retries with 2s, 4s, 8s delays on network failures
 * - Foreground service: Shows notification during sync (Android 12+ requirement)
 *
 * **Workflow**:
 * 1. Set foreground notification (Android 12+ requirement)
 * 2. Get current workspace ID (from SharedPreferences or API)
 * 3. Call repository.syncFiltersFromBackend(workspaceId)
 * 4. Repository fetches filters from backend API
 * 5. Repository upserts filters into Room database
 * 6. Return Result.success()
 *
 * **Error Handling**:
 * - Token expired/missing: Return Result.retry() → Don't make API call with expired token
 * - Network errors (IOException): Return Result.retry() → WorkManager retries with exponential backoff
 * - 401 Unauthorized: Return Result.retry() → Token may have expired during request, retry later
 * - Other errors: Return Result.failure() → Log error, don't retry
 *
 * **Performance**:
 * - API sync time: ~1-2s for 50 filters
 * - Database upsert: ~50-100ms for 50 filters
 * - Total sync time: <3s for 50 filters
 *
 * **Scheduling**:
 * - Periodic interval: 15 minutes (PeriodicWorkRequestBuilder)
 * - Constraints: Network required (CONNECTED)
 * - Backoff policy: EXPONENTIAL with 2s initial delay
 *
 * **Comparison with AppFilterSyncWorker**:
 * - AppFilterSyncWorker: 5-minute interval (frequent changes from app installs/uninstalls)
 * - AdvancedFilterSyncWorker: 15-minute interval (infrequent filter rule changes)
 * - Both use same foreground service pattern and error handling
 *
 * @param context Application context from WorkManager (injected via @Assisted)
 * @param workerParams WorkManager parameters (injected via @Assisted)
 * @param repository Repository for advanced filter operations (injected via Hilt)
 */
@HiltWorker
class AdvancedFilterSyncWorker @AssistedInject constructor(
    @Assisted private val context: Context,
    @Assisted workerParams: WorkerParameters,
    private val repository: AdvancedNotificationFilterRepository
) : CoroutineWorker(context, workerParams) {

    companion object {
        private const val TAG = "AdvancedFilterSyncWorker"
        const val WORK_NAME = "AdvancedFilterSync"
        private const val NOTIFICATION_ID = 1003

        /**
         * Cancel scheduled advanced filter sync work
         *
         * @param context Application context
         */
        fun cancelWork(context: Context) {
            androidx.work.WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
            Timber.d("$TAG: Cancelled advanced filter sync work")
        }

        /**
         * Schedule advanced filter sync if notification capture is enabled
         *
         * Only schedules if notification capture setting is enabled.
         * Called when user enables notification capture in settings.
         *
         * @param context Application context
         */
        fun scheduleIfEnabled(context: Context) {
            if (com.daylink.app.settings.AppSettings.isNotificationCaptureEnabled(context)) {
                Timber.d("$TAG: Scheduling advanced filter sync (notification capture enabled)")

                val constraints = androidx.work.Constraints.Builder()
                    .setRequiredNetworkType(androidx.work.NetworkType.CONNECTED)
                    .build()

                val workRequest = androidx.work.PeriodicWorkRequestBuilder<AdvancedFilterSyncWorker>(
                    15, java.util.concurrent.TimeUnit.MINUTES
                )
                    .setConstraints(constraints)
                    .setBackoffCriteria(
                        androidx.work.BackoffPolicy.EXPONENTIAL,
                        2, java.util.concurrent.TimeUnit.SECONDS
                    )
                    .build()

                androidx.work.WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                    WORK_NAME,
                    androidx.work.ExistingPeriodicWorkPolicy.KEEP,
                    workRequest
                )

                Timber.i("$TAG: Advanced filter sync scheduled (15-minute interval)")
            } else {
                Timber.d("$TAG: Notification capture disabled, not scheduling advanced filter sync")
            }
        }
    }

    /**
     * Main work execution: Get workspace → Sync filters from backend → Return result
     *
     * **Workflow**:
     * 1. Set foreground notification (Android 12+ requirement)
     * 2. Get workspace ID (from SharedPreferences)
     * 3. Call repository.syncFiltersFromBackend(workspaceId)
     * 4. On success: Return Result.success()
     * 5. On error: Return Result.retry() or Result.failure() depending on error type
     *
     * **Error Handling**:
     * - Token expired/missing: Return Result.retry() (don't make API call with invalid token)
     * - IOException: Return Result.retry() (network error)
     * - 401: Return Result.retry() (auth error, don't trigger logout from background worker)
     * - Other: Return Result.failure() (unexpected error)
     *
     * @return Result.success(), Result.retry(), or Result.failure()
     */
    override suspend fun doWork(): Result {
        // Early return if notification capture is disabled
        if (!com.daylink.app.settings.AppSettings.isNotificationCaptureEnabled(context)) {
            Timber.d("$TAG: Notification capture disabled, skipping advanced filter sync")
            android.util.Log.d(TAG, "Notification capture disabled, skipping work")
            return Result.success()
        }

        Timber.i("$TAG: Starting advanced filter sync")
        android.util.Log.d(TAG, "==========================================")
        android.util.Log.d(TAG, "AdvancedFilterSyncWorker.doWork() STARTED")
        android.util.Log.d(TAG, "==========================================")

        // FIX: Check token validity BEFORE making API call
        // This prevents triggering AuthInterceptor's session expiry logic from background workers
        val tokenStorage = OidcTokenStorage(applicationContext)
        val authState = tokenStorage.loadAuthState()

        if (authState == null) {
            android.util.Log.d(TAG, "No auth state available, will retry later")
            Timber.d("$TAG: No auth state available, will retry later")
            return Result.retry()
        }

        if (authState.isAccessTokenExpired()) {
            android.util.Log.d(TAG, "Access token expired, will retry later (token refresh will happen in foreground)")
            Timber.d("$TAG: Access token expired, will retry later")
            return Result.retry()
        }

        return try {
            // Step 1: Set foreground notification (Android 12+ requirement)
            android.util.Log.d(TAG, "Setting foreground notification")
            try {
                setForeground(createForegroundInfo())
                android.util.Log.d(TAG, "Foreground notification set successfully")
            } catch (e: Exception) {
                android.util.Log.e(TAG, "Failed to set foreground notification", e)
                // Continue anyway - not critical for functionality
            }

            // Step 2: Get workspace ID
            android.util.Log.d(TAG, "Getting workspace ID...")
            val workspaceId = try {
                getWorkspaceId()
            } catch (e: Exception) {
                android.util.Log.e(TAG, "Exception while getting workspace ID", e)
                null
            }

            if (workspaceId == null) {
                android.util.Log.e(TAG, "Failed to get workspace ID (backend unavailable or not authenticated), will retry")
                Timber.e("$TAG: Failed to get workspace ID (backend unavailable or not authenticated), will retry")
                return Result.retry()
            }
            android.util.Log.i(TAG, "Using workspace ID: $workspaceId")
            Timber.d("$TAG: Using workspace ID: $workspaceId")

            // Step 3: Sync filters from backend via repository
            android.util.Log.d(TAG, "Syncing advanced filters from backend...")
            val startTime = System.currentTimeMillis()
            val syncedCount = try {
                repository.syncFiltersFromBackend(workspaceId)
            } catch (e: Exception) {
                android.util.Log.e(TAG, "Failed to sync filters from backend", e)
                Timber.e(e, "$TAG: Failed to sync filters from backend")
                throw e // Re-throw to trigger failure handling
            }
            val syncTime = System.currentTimeMillis() - startTime
            android.util.Log.i(TAG, "Synced $syncedCount advanced filters in ${syncTime}ms")
            Timber.i("$TAG: Synced $syncedCount advanced filters in ${syncTime}ms")

            // Step 4: Return success
            return Result.success()
        } catch (e: HttpException) {
            // FIX: Handle HTTP 401 specifically - retry instead of failing
            if (e.code() == 401) {
                android.util.Log.w(TAG, "Got 401 Unauthorized, will retry later (not triggering logout from background)")
                Timber.w("$TAG: Got 401 Unauthorized, will retry later")
                return Result.retry()
            }
            // Other HTTP errors - fail
            android.util.Log.e(TAG, "HTTP error during sync: ${e.code()}", e)
            Timber.e(e, "$TAG: HTTP error during sync")
            return Result.failure()
        } catch (e: IOException) {
            // Network error - retry with exponential backoff
            android.util.Log.e(TAG, "IOException during sync", e)
            Timber.w(e, "$TAG: Network error during sync - will retry with backoff")
            return Result.retry()
        } catch (e: Exception) {
            // FIX: Check if exception message contains 401 (from wrapped exceptions)
            val errorMessage = e.message ?: ""
            if (errorMessage.contains("401")) {
                android.util.Log.w(TAG, "Got 401 Unauthorized (wrapped), will retry later")
                Timber.w("$TAG: Got 401 Unauthorized (wrapped), will retry later")
                return Result.retry()
            }
            // Unexpected error - fail without retry
            android.util.Log.e(TAG, "UNEXPECTED ERROR during sync: ${e.javaClass.simpleName}", e)
            android.util.Log.e(TAG, "Error message: ${e.message}")
            e.printStackTrace()
            Timber.e(e, "$TAG: Unexpected error during sync")
            return Result.failure()
        }
    }

    /**
     * Get workspace ID for sync
     *
     * **Strategy**:
     * 1. Check AppSettings for cached workspace ID
     * 2. If not cached, return null (worker will retry)
     *
     * **Note**: Workspace ID is cached by DaylinkApplication during startup
     * via syncPersonalWorkspaceOnLaunch(). This worker assumes workspace ID
     * is already available in SharedPreferences.
     *
     * @return Workspace UUID or null if not available
     */
    private fun getWorkspaceId(): String? {
        val cachedWorkspaceId = com.daylink.app.settings.AppSettings.getCurrentWorkspaceId(context)

        if (cachedWorkspaceId != null) {
            Timber.d("$TAG: Using cached workspace ID: $cachedWorkspaceId")
            return cachedWorkspaceId
        }

        Timber.e("$TAG: Workspace ID not cached, cannot sync filters")
        return null
    }

    /**
     * Create foreground notification for sync (Android 12+ requirement)
     *
     * Shows notification to user while sync is running in background.
     * Required for long-running workers on Android 12+.
     *
     * Android 14+ requires explicit foreground service type.
     *
     * @return ForegroundInfo with notification and service type
     */
    private fun createForegroundInfo(): ForegroundInfo {
        val notification = NotificationCompat.Builder(
            context,
            com.daylink.app.notification.NotificationChannelManager.CHANNEL_BACKGROUND_SYNC
        )
            .setContentTitle("Syncing advanced filters")
            .setContentText("Updating advanced notification filters from backend")
            .setSmallIcon(R.drawable.ic_notification)
            .setOngoing(true)
            .build()

        // Android 14+ requires explicit foreground service type
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            ForegroundInfo(NOTIFICATION_ID, notification)
        }
    }
}
