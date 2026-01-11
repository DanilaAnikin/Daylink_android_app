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
import com.daylink.app.data.repository.InstalledAppsRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import timber.log.Timber
import java.io.IOException
import retrofit2.HttpException

/**
 * InstalledAppsSyncWorker - Periodic WorkManager worker for installed apps sync
 *
 * **Purpose**: Sync installed apps from device to backend every 24 hours.
 * Apps change less frequently than notifications, so daily sync is sufficient.
 *
 * **Features**:
 * - Periodic sync: Runs every 24 hours via PeriodicWorkRequestBuilder
 * - Backend sync: Calls InstalledAppsRepository.syncInstalledApps()
 * - Device detection: Automatically gets device ID from Android secure settings
 * - App extraction: Uses AppMetadataManager to scan all installed apps
 * - Exponential backoff: Retries with 30s, 60s, 120s delays on network failures
 * - Foreground service: Shows notification during sync (Android 12+ requirement)
 *
 * **Workflow**:
 * 1. Set foreground notification (Android 12+ requirement)
 * 2. Get current workspace ID (from SharedPreferences)
 * 3. Call repository.syncInstalledApps(workspaceId)
 * 4. Repository extracts apps and syncs to backend
 * 5. Return Result.success()
 *
 * **Error Handling**:
 * - Token expired/missing: Return Result.retry() -> Don't make API call with expired token
 * - Network errors (IOException): Return Result.retry() -> WorkManager retries with exponential backoff
 * - 401 Unauthorized: Return Result.retry() -> Token may have expired during request, retry later
 * - Other errors: Return Result.failure() -> Log error, don't retry
 *
 * **Performance**:
 * - App extraction time: ~2-5s for 100 apps
 * - API sync time: ~1-2s for 100 apps
 * - Total sync time: <10s for 100 apps
 *
 * **Scheduling**:
 * - Periodic interval: 24 hours (PeriodicWorkRequestBuilder)
 * - Constraints: Network required (CONNECTED)
 * - Backoff policy: EXPONENTIAL with 30s initial delay
 *
 * **Comparison with AdvancedFilterSyncWorker**:
 * - AdvancedFilterSyncWorker: 15-minute interval (frequent filter rule changes)
 * - InstalledAppsSyncWorker: 24-hour interval (infrequent app installs/uninstalls)
 * - Both use same foreground service pattern and error handling
 *
 * @param context Application context from WorkManager (injected via @Assisted)
 * @param workerParams WorkManager parameters (injected via @Assisted)
 * @param repository Repository for installed apps operations (injected via Hilt)
 * @param workspaceDao DAO for querying and verifying personal workspace (injected via Hilt)
 */
@HiltWorker
class InstalledAppsSyncWorker @AssistedInject constructor(
    @Assisted private val context: Context,
    @Assisted workerParams: WorkerParameters,
    private val repository: InstalledAppsRepository,
    private val workspaceDao: com.daylink.app.data.local.dao.WorkspaceDao
) : CoroutineWorker(context, workerParams) {

    companion object {
        private const val TAG = "InstalledAppsSyncWorker"
        const val WORK_NAME = "InstalledAppsSync"
        private const val NOTIFICATION_ID = 1004
        private const val MAX_RETRY_ATTEMPTS = 5 // Maximum retry attempts before permanent failure
    }

    /**
     * Main work execution: Get workspace -> Extract apps -> Sync to backend -> Return result
     *
     * **Workflow**:
     * 1. Check retry attempt count
     * 2. Set foreground notification (Android 12+ requirement)
     * 3. Get PERSONAL workspace ID (verify via Room database)
     * 4. Call repository.syncInstalledApps(workspaceId)
     * 5. On success: Return Result.success()
     * 6. On error: Return Result.retry() or Result.failure() depending on error type
     *
     * **Personal Workspace Verification**:
     * - Reads workspace ID from AppSettings (may be stale after workspace switch)
     * - Queries Room database to verify workspace has is_personal = true
     * - If not personal, queries database for the personal workspace
     * - Updates AppSettings with correct personal workspace ID
     * - This prevents syncing to the wrong workspace after user switches contexts
     *
     * **Error Handling**:
     * - Max retries exceeded: Return Result.failure() (permanent failure)
     * - Token expired/missing: Return Result.retry() (don't make API call with invalid token)
     * - No workspace ID: Return Result.retry() (temporary failure, max 5 retries)
     * - IOException: Return Result.retry() (network error)
     * - 401: Return Result.retry() (auth error, don't trigger logout from background worker)
     * - Other: Return Result.failure() (unexpected error)
     *
     * @return Result.success(), Result.retry(), or Result.failure()
     */
    override suspend fun doWork(): Result {
        Timber.i("$TAG: Starting installed apps sync (attempt ${runAttemptCount + 1})")
        android.util.Log.d(TAG, "==========================================")
        android.util.Log.d(TAG, "InstalledAppsSyncWorker.doWork() STARTED (attempt ${runAttemptCount + 1})")
        android.util.Log.d(TAG, "==========================================")

        // FIX ISSUE 4: Check run attempt count to prevent infinite retries
        if (runAttemptCount >= MAX_RETRY_ATTEMPTS) {
            android.util.Log.e(TAG, "Exceeded maximum retry attempts ($MAX_RETRY_ATTEMPTS), failing permanently")
            Timber.e("$TAG: Exceeded maximum retry attempts ($MAX_RETRY_ATTEMPTS), failing permanently")
            return Result.failure()
        }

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
                android.util.Log.e(TAG, "No workspace ID available, attempt ${runAttemptCount + 1}/$MAX_RETRY_ATTEMPTS")
                Timber.e("$TAG: No workspace ID available, attempt ${runAttemptCount + 1}/$MAX_RETRY_ATTEMPTS")
                return Result.retry()
            }
            android.util.Log.i(TAG, "Using workspace ID: $workspaceId")
            Timber.d("$TAG: Using workspace ID: $workspaceId")

            // Step 3: Sync installed apps to backend via repository
            android.util.Log.d(TAG, "Syncing installed apps to backend...")
            val startTime = System.currentTimeMillis()
            val syncResult = try {
                repository.syncInstalledApps(workspaceId)
            } catch (e: Exception) {
                android.util.Log.e(TAG, "Failed to sync installed apps", e)
                Timber.e(e, "$TAG: Failed to sync installed apps")
                throw e // Re-throw to trigger failure handling
            }

            val syncTime = System.currentTimeMillis() - startTime

            if (syncResult.isSuccess) {
                val response = syncResult.getOrNull()!!
                android.util.Log.i(TAG, "Synced ${response.totalSynced} apps in ${syncTime}ms: " +
                        "added=${response.appsAdded}, " +
                        "updated=${response.appsUpdated}, " +
                        "removed=${response.appsRemoved}")
                Timber.i("$TAG: Synced ${response.totalSynced} apps in ${syncTime}ms")

                // Step 4: Return success
                return Result.success()
            } else {
                val error = syncResult.exceptionOrNull()
                android.util.Log.e(TAG, "Sync failed: ${error?.message}", error)
                Timber.e(error, "$TAG: Sync failed")

                // FIX: Check for 401 errors and return retry instead of failure
                // This prevents background workers from triggering session expiry/logout
                val errorMessage = error?.message ?: ""
                if (errorMessage.contains("401") || error is HttpException && error.code() == 401) {
                    android.util.Log.w(TAG, "Got 401 Unauthorized, will retry later (not triggering logout from background)")
                    Timber.w("$TAG: Got 401 Unauthorized, will retry later")
                    return Result.retry()
                }

                // Check if it's a network error (retry) or other error (fail)
                if (error is IOException) {
                    android.util.Log.w(TAG, "Network error, will retry with backoff")
                    return Result.retry()
                } else {
                    android.util.Log.e(TAG, "Non-network error, will not retry")
                    return Result.failure()
                }
            }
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
     * Get personal workspace ID for sync
     *
     * **Strategy**:
     * 1. Check AppSettings for cached workspace ID
     * 2. Verify the workspace is personal by querying Room database
     * 3. If not personal, query database for the personal workspace (is_personal = true)
     * 4. If personal workspace found, update AppSettings and return it
     * 5. If not found, return null (worker will retry)
     *
     * **Fix**: Ensures worker always syncs to PERSONAL workspace, not a stale workspace ID.
     * Before this fix, switching workspaces could leave a non-personal workspace ID in
     * AppSettings, causing the worker to sync to the wrong workspace.
     *
     * **Note**: Workspace ID is cached by DaylinkApplication during startup
     * via syncPersonalWorkspaceOnLaunch(). This worker ensures it's the PERSONAL workspace.
     *
     * @return Personal workspace UUID or null if not available
     */
    private suspend fun getWorkspaceId(): String? {
        val cachedWorkspaceId = com.daylink.app.settings.AppSettings.getCurrentWorkspaceId(context)

        if (cachedWorkspaceId != null) {
            android.util.Log.d(TAG, "Cached workspace ID from AppSettings: $cachedWorkspaceId")
            Timber.d("$TAG: Cached workspace ID from AppSettings: $cachedWorkspaceId")

            // Verify this workspace is personal by checking Room database
            val workspace = workspaceDao.getById(cachedWorkspaceId)

            if (workspace != null && workspace.isPersonal) {
                android.util.Log.d(TAG, "Verified workspace is personal, using it")
                Timber.d("$TAG: Verified workspace is personal, using it")
                return cachedWorkspaceId
            } else if (workspace != null) {
                android.util.Log.w(TAG, "Cached workspace is NOT personal (is_personal=${workspace.isPersonal}), looking for personal workspace...")
                Timber.w("$TAG: Cached workspace is NOT personal (is_personal=${workspace.isPersonal}), looking for personal workspace...")
            } else {
                android.util.Log.w(TAG, "Cached workspace not found in database, looking for personal workspace...")
                Timber.w("$TAG: Cached workspace not found in database, looking for personal workspace...")
            }
        } else {
            android.util.Log.d(TAG, "No cached workspace ID in AppSettings, looking for personal workspace...")
            Timber.d("$TAG: No cached workspace ID in AppSettings, looking for personal workspace...")
        }

        // Query database for personal workspace using direct query
        android.util.Log.d(TAG, "Querying for personal workspace in database...")
        Timber.d("$TAG: Querying for personal workspace in database...")
        val personalWorkspace = workspaceDao.getPersonalWorkspace()

        if (personalWorkspace != null) {
            android.util.Log.i(TAG, "Found personal workspace: ${personalWorkspace.name} (ID: ${personalWorkspace.id})")
            Timber.i("$TAG: Found personal workspace: ${personalWorkspace.name} (ID: ${personalWorkspace.id})")

            // Update AppSettings to reflect correct personal workspace
            com.daylink.app.settings.AppSettings.setCurrentWorkspaceId(context, personalWorkspace.id)
            android.util.Log.d(TAG, "Updated AppSettings with personal workspace ID")

            return personalWorkspace.id
        } else {
            android.util.Log.e(TAG, "No personal workspace found in database")
            Timber.e("$TAG: No personal workspace found in database")
            return null
        }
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
            .setContentTitle("Syncing installed apps")
            .setContentText("Updating installed apps list for notification filters")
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
