package com.daylink.app.data.repository

import android.content.Context
import android.provider.Settings
import android.util.Log
import com.daylink.app.data.remote.api.InstalledAppsApi
import com.daylink.app.data.remote.dto.InstalledAppDto
import com.daylink.app.data.remote.dto.InstalledAppsSyncRequest
import com.daylink.app.data.remote.dto.InstalledAppsSyncResponse
import com.daylink.app.domain.manager.AppMetadataManager
import dagger.hilt.android.qualifiers.ApplicationContext
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * InstalledAppsRepository - Manages installed apps sync with backend
 *
 * **Purpose**: Extract installed apps from device and sync to backend for notification filtering.
 *
 * **Features**:
 * - Extract all installed apps via AppMetadataManager
 * - Convert AppMetadata to DTOs
 * - Sync to backend via POST /api/v1/workspaces/{workspace_id}/installed-apps/sync
 * - Handle device ID generation (Android ID)
 * - Error handling for network failures and API errors
 *
 * **Workflow**:
 * 1. Get device ID (Settings.Secure.ANDROID_ID)
 * 2. Extract installed apps via AppMetadataManager.extractInstalledApps()
 * 3. Convert to InstalledAppDto list
 * 4. POST to backend with device_id and apps list
 * 5. Backend performs bulk sync (add/update/remove)
 * 6. Return sync statistics
 *
 * **Performance**:
 * - App extraction: ~2-5s for 100 apps
 * - API call: ~1-2s for 100 apps
 * - Total sync time: <10s for 100 apps
 *
 * **Error Handling**:
 * - Network errors: Return failure result, allow WorkManager to retry
 * - 401 Unauthorized: Return failure, user must re-login
 * - API errors: Log and return failure
 *
 * @param context Application context for device ID and PackageManager access
 * @param api Retrofit API interface for installed apps endpoints
 * @param appMetadataManager Manager for extracting app metadata
 */
@Singleton
class InstalledAppsRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val api: InstalledAppsApi,
    private val appMetadataManager: AppMetadataManager
) {
    companion object {
        private const val TAG = "InstalledAppsRepository"
    }

    /**
     * Sync installed apps to backend for a workspace
     *
     * **Workflow**:
     * 1. Get device ID (Android ID)
     * 2. Extract installed apps from device
     * 3. Convert to DTOs
     * 4. POST to backend
     * 5. Return sync statistics
     *
     * **Performance**: ~5-10s for 100 apps (extraction + API call)
     *
     * **Error Handling**:
     * - Returns Result.success with sync response on success
     * - Returns Result.failure with exception on error
     *
     * @param workspaceId Workspace UUID to sync apps to
     * @return Result with sync response or exception
     */
    suspend fun syncInstalledApps(workspaceId: String): Result<InstalledAppsSyncResponse> {
        return try {
            Log.i(TAG, "Starting installed apps sync for workspace: $workspaceId")
            Timber.i("$TAG: Starting installed apps sync for workspace: $workspaceId")

            // Step 1: Get device ID
            val deviceId = getDeviceId()
            Log.d(TAG, "Using device ID: $deviceId")

            // Step 2: Extract installed apps
            Log.d(TAG, "Extracting installed apps...")
            val startTime = System.currentTimeMillis()
            val appMetadataList = appMetadataManager.extractInstalledApps()
            val extractionTime = System.currentTimeMillis() - startTime
            Log.i(TAG, "Extracted ${appMetadataList.size} apps in ${extractionTime}ms")
            Timber.i("$TAG: Extracted ${appMetadataList.size} apps in ${extractionTime}ms")

            // Step 3: Convert to DTOs
            val appDtos = appMetadataList.map { metadata ->
                InstalledAppDto(
                    appPackageName = metadata.packageName,
                    appName = metadata.appName,
                    appIconBase64 = metadata.iconBase64
                )
            }

            // Step 4: Create sync request
            val syncRequest = InstalledAppsSyncRequest(
                deviceId = deviceId,
                apps = appDtos
            )

            // Step 5: POST to backend
            Log.d(TAG, "Syncing ${appDtos.size} apps to backend...")
            val apiStartTime = System.currentTimeMillis()
            val response = api.syncInstalledApps(workspaceId, syncRequest)
            val apiTime = System.currentTimeMillis() - apiStartTime

            if (response.isSuccessful && response.body() != null) {
                val syncResponse = response.body()!!
                Log.i(TAG, "Sync successful in ${apiTime}ms: " +
                        "added=${syncResponse.appsAdded}, " +
                        "updated=${syncResponse.appsUpdated}, " +
                        "removed=${syncResponse.appsRemoved}")
                Timber.i("$TAG: Sync successful: " +
                        "added=${syncResponse.appsAdded}, " +
                        "updated=${syncResponse.appsUpdated}, " +
                        "removed=${syncResponse.appsRemoved}")

                return Result.success(syncResponse)
            } else {
                val errorMsg = "API error: ${response.code()} ${response.message()}"
                Log.e(TAG, errorMsg)
                Timber.e("$TAG: $errorMsg")
                return Result.failure(Exception(errorMsg))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to sync installed apps", e)
            Timber.e(e, "$TAG: Failed to sync installed apps")
            return Result.failure(e)
        }
    }

    /**
     * Get device ID using Android secure ID
     *
     * Uses Settings.Secure.ANDROID_ID for stable device identification.
     * Falls back to timestamp-based ID if unavailable.
     *
     * **Security Note**:
     * - ANDROID_ID is unique per app installation and device
     * - Resets on factory reset or app reinstall
     * - Same across apps on same device
     *
     * @return Device ID string
     */
    private fun getDeviceId(): String {
        return try {
            Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ANDROID_ID
            ) ?: "unknown-device-${System.currentTimeMillis()}"
        } catch (e: Exception) {
            Log.e(TAG, "Failed to get Android ID: ${e.message}", e)
            Timber.e(e, "$TAG: Failed to get Android ID, using fallback")
            "unknown-device-${System.currentTimeMillis()}"
        }
    }
}
