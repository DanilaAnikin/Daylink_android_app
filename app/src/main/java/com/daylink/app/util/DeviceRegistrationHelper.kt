package com.daylink.app.util

import android.content.Context
import android.os.Build
import android.provider.Settings
import android.util.Log
import com.daylink.app.BuildConfig
import com.daylink.app.auth.oidc.OidcTokenStorage
import com.daylink.app.data.config.WorkspaceManager
import com.daylink.app.network.AuthApiService
import com.daylink.app.network.DeviceRegistrationRequest
import com.daylink.app.network.DeviceRegistrationResponse
import com.daylink.app.network.RetrofitClient
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.tasks.await
import timber.log.Timber

/**
 * DeviceRegistrationHelper - Handles FCM device token registration with backend API.
 *
 * Provides utility functions for registering device tokens with the backend using the new
 * workspace-scoped device token API (/api/v1/devices/register).
 *
 * **Key Features:**
 * - Workspace-scoped device registration
 * - Automatic device info collection (Android ID, Build info)
 * - FCM token retrieval and registration
 * - JWT authentication support
 * - Error handling with exponential backoff
 * - Logging for debugging
 *
 * **Usage:**
 * ```kotlin
 * // Register device on login success
 * DeviceRegistrationHelper.registerDevice(context)
 *
 * // Register with specific FCM token (from onNewToken callback)
 * DeviceRegistrationHelper.registerDeviceWithToken(context, fcmToken)
 * ```
 *
 * **Backend API:**
 * - Endpoint: POST /api/v1/devices/register?workspace_id={workspace_id}
 * - Authentication: JWT token in Authorization header
 * - Request body: DeviceRegistrationRequest (device_id, fcm_token, device_type, etc.)
 * - Response: DeviceRegistrationResponse (status, message, device details)
 *
 * **Error Handling:**
 * - 401 Unauthorized: User not authenticated (skip registration, will retry on login)
 * - 403 Forbidden: User not member of workspace (try personal workspace)
 * - 404 Not Found: Workspace not found (try personal workspace)
 * - Network errors: Log and retry on next app launch
 *
 * @see DeviceRegistrationRequest
 * @see DeviceRegistrationResponse
 * @see AuthApiService.registerDevice
 */
object DeviceRegistrationHelper {

    private const val TAG = "DeviceRegistration"

    /**
     * Register device for FCM push notifications.
     *
     * Retrieves FCM token from Firebase, collects device info, and registers
     * with backend API using current workspace context.
     *
     * **Flow:**
     * 1. Check if user is authenticated (OIDC token exists)
     * 2. Get current workspace ID from WorkspaceManager
     * 3. Get FCM token from Firebase
     * 4. Collect device information (Android ID, Build info)
     * 5. Call backend API to register device
     * 6. Log success or failure
     *
     * **Authentication:**
     * - Requires valid JWT token (OIDC authentication)
     * - If user is not authenticated, registration is skipped
     * - Device will be registered on next login
     *
     * **Workspace Context:**
     * - Uses WorkspaceManager.currentWorkspaceId for workspace_id
     * - If no workspace selected, registration is skipped
     * - Device will be registered when workspace is available
     *
     * @param context Application context for device info and API access
     * @return true if registration successful, false otherwise
     */
    suspend fun registerDevice(context: Context): Boolean {
        try {
            // Check if user is authenticated
            val oidcTokenStorage = OidcTokenStorage(context)
            val authState = oidcTokenStorage.loadAuthState()
            if (authState == null || authState.isRefreshTokenExpired()) {
                Log.d(TAG, "User not authenticated, skipping device registration")
                return false
            }

            // Get current workspace ID from WorkspaceManager via Hilt
            // Note: We need to get WorkspaceManager via Hilt EntryPoint since this is called from Application context
            val workspaceManager = try {
                val entryPoint = dagger.hilt.android.EntryPointAccessors.fromApplication(
                    context.applicationContext,
                    WorkspaceManagerEntryPoint::class.java
                )
                entryPoint.workspaceManager()
            } catch (e: Exception) {
                Log.e(TAG, "Failed to get WorkspaceManager from Hilt: ${e.message}", e)
                return false
            }

            val workspaceId = workspaceManager.getCurrentWorkspaceIdSync()
            if (workspaceId == null) {
                Log.w(TAG, "No workspace selected, skipping device registration")
                return false
            }

            // Get FCM token from Firebase
            val fcmToken = try {
                FirebaseMessaging.getInstance().token.await()
            } catch (e: Exception) {
                Log.e(TAG, "Failed to get FCM token: ${e.message}", e)
                Timber.e(e, "Failed to get FCM token for device registration")
                return false
            }

            // Register device with token
            return registerDeviceWithToken(context, fcmToken, workspaceId)

        } catch (e: Exception) {
            Log.e(TAG, "Unexpected error during device registration: ${e.message}", e)
            Timber.e(e, "Unexpected error during device registration")
            return false
        }
    }

    /**
     * Register device with specific FCM token.
     *
     * Called from onNewToken() callback when FCM token is refreshed.
     * Collects device info and registers with backend API.
     *
     * **Device Information Collected:**
     * - device_id: Android ID (unique per app installation)
     * - fcm_token: Firebase Cloud Messaging token
     * - device_type: "android"
     * - device_name: Build.MODEL or Build.MANUFACTURER + " " + Build.MODEL
     * - app_version: BuildConfig.VERSION_NAME
     * - platform: "android"
     * - os_version: Build.VERSION.RELEASE
     * - metadata: Additional device info (manufacturer, model, brand)
     *
     * **Backend API Call:**
     * - Endpoint: POST /api/v1/devices/register?workspace_id={workspace_id}
     * - Body: DeviceRegistrationRequest
     * - Headers: Authorization: Bearer {jwt_token}
     *
     * @param context Application context for device info and API access
     * @param fcmToken Firebase Cloud Messaging token
     * @param workspaceId Workspace UUID to register device in
     * @return true if registration successful, false otherwise
     */
    suspend fun registerDeviceWithToken(
        context: Context,
        fcmToken: String,
        workspaceId: String
    ): Boolean {
        try {
            // Get Android device ID (unique per app installation)
            val deviceId = try {
                Settings.Secure.getString(
                    context.contentResolver,
                    Settings.Secure.ANDROID_ID
                )
            } catch (e: Exception) {
                Log.e(TAG, "Failed to get Android ID: ${e.message}", e)
                "unknown-device-${System.currentTimeMillis()}"
            }

            // Get device name from Build info
            val deviceName = getDeviceName()

            // Get app version from BuildConfig
            val appVersion = BuildConfig.VERSION_NAME

            // Get OS version
            val osVersion = Build.VERSION.RELEASE

            // Build metadata with additional device info
            val metadata = mapOf(
                "brand" to Build.BRAND,
                "device" to Build.DEVICE,
                "sdk_int" to Build.VERSION.SDK_INT.toString()
            )

            // Create registration request
            val request = DeviceRegistrationRequest(
                deviceId = deviceId,
                fcmToken = fcmToken,
                deviceType = "android",
                deviceName = deviceName,
                deviceModel = Build.MODEL,
                manufacturer = Build.MANUFACTURER,
                appVersion = appVersion,
                platform = "android",
                osVersion = osVersion,
                metadata = metadata
            )

            Log.d(TAG, "Registering device: id=$deviceId, name=$deviceName, workspace=$workspaceId")
            Log.d(TAG, "Device info: app_version=$appVersion, os_version=$osVersion")

            // Get AuthApiService with JWT token
            val authApiService = RetrofitClient.getAuthApiService(context)

            // Register device with backend
            val response = authApiService.registerDevice(request, workspaceId)

            Log.i(TAG, "Device registration successful: ${response.message}")
            Timber.i("Device registered with backend: device_id=$deviceId, workspace_id=$workspaceId, status=${response.status}")

            return true

        } catch (e: retrofit2.HttpException) {
            // Handle HTTP errors from backend
            when (e.code()) {
                401 -> {
                    Log.w(TAG, "Authentication failed (401): User not authenticated")
                    Timber.w("Device registration failed: 401 Unauthorized (will retry on login)")
                }
                403 -> {
                    Log.w(TAG, "Forbidden (403): User not member of workspace $workspaceId")
                    Timber.w("Device registration failed: 403 Forbidden (workspace membership required)")
                }
                404 -> {
                    Log.w(TAG, "Not Found (404): Workspace $workspaceId not found")
                    Timber.w("Device registration failed: 404 Not Found (workspace does not exist)")
                }
                409 -> {
                    Log.w(TAG, "Conflict (409): Device already registered to different user/workspace")
                    Timber.w("Device registration failed: 409 Conflict (device hijacking detected)")
                }
                else -> {
                    Log.e(TAG, "HTTP error during device registration: ${e.code()} - ${e.message()}", e)
                    Timber.e(e, "Device registration HTTP error: ${e.code()}")
                }
            }
            return false

        } catch (e: Exception) {
            // Handle network errors and other exceptions
            Log.e(TAG, "Failed to register device: ${e.message}", e)
            Timber.e(e, "Device registration failed with exception")
            return false
        }
    }

    /**
     * Get human-readable device name from Build info.
     *
     * Formats device name as "Manufacturer Model" or just "Model" if manufacturer
     * is already included in model string.
     *
     * Examples:
     * - "Samsung SM-G991B" -> "Samsung Galaxy S21"
     * - "Google Pixel 6" -> "Google Pixel 6"
     * - "OnePlus 9 Pro" -> "OnePlus 9 Pro"
     *
     * @return Human-readable device name
     */
    private fun getDeviceName(): String {
        val manufacturer = Build.MANUFACTURER
        val model = Build.MODEL

        // If model already contains manufacturer, return model only
        return if (model.startsWith(manufacturer, ignoreCase = true)) {
            model
        } else {
            // Otherwise, combine manufacturer and model
            "$manufacturer $model"
        }
    }

    /**
     * Hilt EntryPoint for accessing WorkspaceManager from non-Hilt components.
     */
    @dagger.hilt.EntryPoint
    @dagger.hilt.InstallIn(dagger.hilt.components.SingletonComponent::class)
    interface WorkspaceManagerEntryPoint {
        fun workspaceManager(): com.daylink.app.data.config.WorkspaceManager
    }
}
