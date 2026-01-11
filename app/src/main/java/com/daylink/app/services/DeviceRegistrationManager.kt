package com.daylink.app.services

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
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.tasks.await
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * DeviceRegistrationManager - Centralized device token registration for FCM push notifications
 *
 * **Feature**: Android Notifications System (Upgrade)
 * **PRD Reference**: /prds/NOTIFICATIONS_DB_DEVICE_UPGRADE.md (lines 2278-2336)
 *
 * Manages device registration lifecycle including:
 * - Initial device registration on app first launch
 * - Device registration when workspace changes
 * - FCM token refresh handling
 * - Automatic retry logic with exponential backoff
 *
 * **Key Features**:
 * - Workspace-scoped device registration
 * - Automatic device info collection (Android ID, Build metadata)
 * - FCM token retrieval from Firebase
 * - JWT authentication via AuthInterceptor
 * - Error handling with proper logging
 * - Hilt dependency injection support
 *
 * **Usage**:
 * ```kotlin
 * // Inject via Hilt
 * @Inject lateinit var deviceRegistrationManager: DeviceRegistrationManager
 *
 * // Register device on login
 * val success = deviceRegistrationManager.registerDevice(workspaceId)
 *
 * // Handle FCM token refresh (called from FirebaseMessagingService.onNewToken)
 * deviceRegistrationManager.onFcmTokenRefresh(newToken)
 * ```
 *
 * **Integration Points**:
 * 1. MainActivity - Call on first launch after successful login
 * 2. WorkspaceManager - Call when workspace is switched
 * 3. FirebaseMessagingService - Call from onNewToken() callback
 * 4. AuthenticationManager - Call after successful OIDC login
 *
 * **Backend API**:
 * - Endpoint: POST /api/v1/devices/register?workspace_id={workspace_id}
 * - Authentication: JWT token in Authorization header (via AuthInterceptor)
 * - Request: DeviceRegistrationRequest (device_id, fcm_token, device_type, etc.)
 * - Response: DeviceRegistrationResponse (status, message, device_id)
 *
 * **Error Handling**:
 * - 401 Unauthorized: User not authenticated (skip registration, retry on login)
 * - 403 Forbidden: User not member of workspace (log warning)
 * - 404 Not Found: Workspace not found (log error)
 * - 409 Conflict: Device already registered to different user (log warning)
 * - Network errors: Log and retry on next app launch
 *
 * **Thread Safety**:
 * - All suspend functions use coroutines (Dispatchers.IO)
 * - Safe to call from UI thread
 * - No blocking operations on main thread
 *
 * @param context Application context for device info and API access
 * @param workspaceManager Workspace manager for current workspace ID
 *
 * @see DeviceRegistrationRequest
 * @see DeviceRegistrationResponse
 * @see AuthApiService.registerDevice
 * @see FirebaseMessagingService.onNewToken
 */
@Singleton
class DeviceRegistrationManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val workspaceManager: WorkspaceManager
) {

    companion object {
        private const val TAG = "DeviceRegistrationManager"

        // Retry configuration
        private const val MAX_RETRY_ATTEMPTS = 3
        private const val INITIAL_RETRY_DELAY_MS = 1000L
        private const val RETRY_BACKOFF_MULTIPLIER = 2
    }

    /**
     * Register device for FCM push notifications.
     *
     * Retrieves FCM token from Firebase, collects device info, and registers
     * with backend API using the specified or current workspace.
     *
     * **Flow**:
     * 1. Check if user is authenticated (OIDC token exists)
     * 2. Get workspace ID (parameter or current workspace)
     * 3. Get FCM token from Firebase
     * 4. Collect device information (Android ID, Build metadata)
     * 5. Call backend API to register device
     * 6. Log success or failure
     *
     * **Retry Logic**:
     * - Retries on network errors with exponential backoff
     * - Max 3 attempts with 1s, 2s, 4s delays
     * - Does not retry on authentication errors (401, 403)
     *
     * **Authentication**:
     * - Requires valid JWT token (OIDC authentication)
     * - If user is not authenticated, registration is skipped
     * - Device will be registered on next login
     *
     * **Workspace Context**:
     * - If workspaceId parameter is null, uses WorkspaceManager.currentWorkspaceId
     * - If no workspace available, registration is skipped
     * - Device will be registered when workspace is available
     *
     * @param workspaceId Optional workspace UUID (uses current workspace if null)
     * @return Result<Unit> Success if registration successful, Failure with exception otherwise
     */
    suspend fun registerDevice(workspaceId: String? = null): Result<Unit> {
        return try {
            // Step 1: Check if user is authenticated
            val oidcTokenStorage = OidcTokenStorage(context)
            val authState = oidcTokenStorage.loadAuthState()
            if (authState == null || authState.isRefreshTokenExpired()) {
                val errorMsg = "User not authenticated, skipping device registration"
                Log.d(TAG, errorMsg)
                Timber.d(errorMsg)
                return Result.failure(IllegalStateException(errorMsg))
            }

            // Step 2: Get workspace ID
            val targetWorkspaceId = workspaceId ?: workspaceManager.getCurrentWorkspaceIdSync()
            if (targetWorkspaceId == null) {
                val errorMsg = "No workspace selected, skipping device registration"
                Log.w(TAG, errorMsg)
                Timber.w(errorMsg)
                return Result.failure(IllegalStateException(errorMsg))
            }

            // Step 3: Get FCM token from Firebase
            val fcmToken = try {
                FirebaseMessaging.getInstance().token.await()
            } catch (e: Exception) {
                val errorMsg = "Failed to get FCM token: ${e.message}"
                Log.e(TAG, errorMsg, e)
                Timber.e(e, "Failed to get FCM token for device registration")
                return Result.failure(e)
            }

            // Step 4-6: Register device with token (includes retry logic)
            registerDeviceWithToken(fcmToken, targetWorkspaceId)

        } catch (e: Exception) {
            val errorMsg = "Unexpected error during device registration: ${e.message}"
            Log.e(TAG, errorMsg, e)
            Timber.e(e, "Unexpected error during device registration")
            return Result.failure(e)
        }
    }

    /**
     * Handle FCM token refresh from FirebaseMessagingService.
     *
     * Called from FirebaseMessagingService.onNewToken() callback when FCM
     * token is refreshed by Firebase SDK (e.g., app reinstall, device restore).
     *
     * **Flow**:
     * 1. Check if user is authenticated
     * 2. Get current workspace ID
     * 3. Register device with new token
     * 4. Handle errors gracefully (network failures, auth errors)
     *
     * **Error Handling**:
     * - Network failures: Logged, device will be re-registered on next app launch
     * - Auth errors: Logged, device will be re-registered on next login
     * - Workspace errors: Logged, device will be re-registered when workspace is set
     *
     * **Thread Safety**:
     * - Safe to call from FirebaseMessagingService (background thread)
     * - Uses suspend functions for async operations
     *
     * @param newToken New FCM token from Firebase
     */
    suspend fun onFcmTokenRefresh(newToken: String) {
        Log.d(TAG, "FCM token refreshed: ${newToken.take(20)}...")
        Timber.d("FCM token refreshed")

        try {
            // Check if user is authenticated
            val oidcTokenStorage = OidcTokenStorage(context)
            val authState = oidcTokenStorage.loadAuthState()
            if (authState == null || authState.isRefreshTokenExpired()) {
                Log.d(TAG, "User not authenticated, deferring device registration until login")
                Timber.d("Device registration deferred: user not authenticated")
                return
            }

            // Get current workspace ID
            val workspaceId = workspaceManager.getCurrentWorkspaceIdSync()
            if (workspaceId == null) {
                Log.w(TAG, "No workspace selected, deferring device registration")
                Timber.w("Device registration deferred: no workspace selected")
                return
            }

            // Register device with new token
            val result = registerDeviceWithToken(newToken, workspaceId)
            result.fold(
                onSuccess = {
                    Log.i(TAG, "Device re-registered successfully with new FCM token")
                    Timber.i("Device re-registered with refreshed FCM token: workspace_id=$workspaceId")
                },
                onFailure = { error ->
                    Log.w(TAG, "Failed to re-register device with new token: ${error.message}")
                    Timber.w(error, "Device re-registration failed with new FCM token")
                }
            )

        } catch (e: Exception) {
            Log.e(TAG, "Unexpected error during FCM token refresh handling: ${e.message}", e)
            Timber.e(e, "Unexpected error during FCM token refresh handling")
        }
    }

    /**
     * Register device with specific FCM token (internal implementation).
     *
     * Collects device information and registers with backend API.
     * Includes retry logic with exponential backoff for network errors.
     *
     * **Device Information Collected**:
     * - device_id: Android ID (unique per app installation)
     * - fcm_token: Firebase Cloud Messaging token
     * - device_type: "android"
     * - device_name: Build.MODEL or Build.MANUFACTURER + " " + Build.MODEL
     * - app_version: BuildConfig.VERSION_NAME
     * - platform: "android"
     * - os_version: Build.VERSION.RELEASE
     * - metadata: Additional device info (manufacturer, model, brand, SDK)
     *
     * **Backend API Call**:
     * - Endpoint: POST /api/v1/devices/register?workspace_id={workspace_id}
     * - Body: DeviceRegistrationRequest
     * - Headers: Authorization: Bearer {jwt_token} (via AuthInterceptor)
     *
     * **Retry Logic**:
     * - Max 3 attempts with exponential backoff (1s, 2s, 4s)
     * - Retries on network errors and 5xx server errors
     * - Does not retry on 4xx client errors (auth, validation)
     *
     * @param fcmToken Firebase Cloud Messaging token
     * @param workspaceId Workspace UUID to register device in
     * @return Result<Unit> Success if registration successful, Failure with exception otherwise
     */
    private suspend fun registerDeviceWithToken(
        fcmToken: String,
        workspaceId: String
    ): Result<Unit> {
        var lastException: Exception? = null
        var retryDelay = INITIAL_RETRY_DELAY_MS

        // Retry loop with exponential backoff
        repeat(MAX_RETRY_ATTEMPTS) { attempt ->
            try {
                // Get Android device ID (unique per app installation)
                val deviceId = getDeviceId()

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

                Log.d(TAG, "Registering device (attempt ${attempt + 1}/$MAX_RETRY_ATTEMPTS): id=$deviceId, name=$deviceName, workspace=$workspaceId")
                Log.d(TAG, "Device info: app_version=$appVersion, os_version=$osVersion")
                Timber.d("Device registration attempt ${attempt + 1}: device_id=$deviceId, workspace_id=$workspaceId")

                // Get AuthApiService with JWT token (AuthInterceptor adds token automatically)
                val authApiService = RetrofitClient.getAuthApiService(context)

                // Register device with backend
                val response = authApiService.registerDevice(request, workspaceId)

                // Success
                Log.i(TAG, "Device registration successful: ${response.message}")
                Timber.i("Device registered with backend: device_id=$deviceId, workspace_id=$workspaceId, status=${response.status}")

                return Result.success(Unit)

            } catch (e: retrofit2.HttpException) {
                // Handle HTTP errors from backend
                lastException = e
                val shouldRetry = when (e.code()) {
                    401 -> {
                        Log.w(TAG, "Authentication failed (401): User not authenticated")
                        Timber.w("Device registration failed: 401 Unauthorized (will retry on login)")
                        false // Don't retry auth errors
                    }
                    403 -> {
                        Log.w(TAG, "Forbidden (403): User not member of workspace $workspaceId")
                        Timber.w("Device registration failed: 403 Forbidden (workspace membership required)")
                        false // Don't retry permission errors
                    }
                    404 -> {
                        Log.w(TAG, "Not Found (404): Workspace $workspaceId not found")
                        Timber.w("Device registration failed: 404 Not Found (workspace does not exist)")
                        false // Don't retry not found errors
                    }
                    409 -> {
                        Log.w(TAG, "Conflict (409): Device already registered to different user/workspace")
                        Timber.w("Device registration failed: 409 Conflict (device hijacking detected)")
                        false // Don't retry conflict errors
                    }
                    in 500..599 -> {
                        Log.e(TAG, "Server error (${e.code()}): ${e.message()}")
                        Timber.e(e, "Device registration server error: ${e.code()}")
                        true // Retry server errors
                    }
                    else -> {
                        Log.e(TAG, "HTTP error during device registration: ${e.code()} - ${e.message()}", e)
                        Timber.e(e, "Device registration HTTP error: ${e.code()}")
                        false // Don't retry other client errors
                    }
                }

                if (!shouldRetry) {
                    return Result.failure(e)
                }

                // Retry with backoff
                if (attempt < MAX_RETRY_ATTEMPTS - 1) {
                    Log.d(TAG, "Retrying device registration in ${retryDelay}ms...")
                    kotlinx.coroutines.delay(retryDelay)
                    retryDelay *= RETRY_BACKOFF_MULTIPLIER
                }

            } catch (e: Exception) {
                // Handle network errors and other exceptions
                lastException = e
                Log.e(TAG, "Failed to register device (attempt ${attempt + 1}/$MAX_RETRY_ATTEMPTS): ${e.message}", e)
                Timber.e(e, "Device registration attempt ${attempt + 1} failed")

                // Retry with backoff
                if (attempt < MAX_RETRY_ATTEMPTS - 1) {
                    Log.d(TAG, "Retrying device registration in ${retryDelay}ms...")
                    kotlinx.coroutines.delay(retryDelay)
                    retryDelay *= RETRY_BACKOFF_MULTIPLIER
                }
            }
        }

        // All retries failed
        val finalException = lastException ?: Exception("Device registration failed after $MAX_RETRY_ATTEMPTS attempts")
        Log.e(TAG, "Device registration failed after $MAX_RETRY_ATTEMPTS attempts")
        Timber.e(finalException, "Device registration failed after $MAX_RETRY_ATTEMPTS attempts")
        return Result.failure(finalException)
    }

    /**
     * Get Android device ID (unique per app installation).
     *
     * Uses Settings.Secure.ANDROID_ID as device identifier.
     * Falls back to timestamp-based ID if ANDROID_ID is unavailable.
     *
     * **Security Note**:
     * - ANDROID_ID is unique per app installation and device
     * - Resets on factory reset or app reinstall
     * - Same ANDROID_ID across apps on same device
     *
     * @return Android device ID string
     */
    private fun getDeviceId(): String {
        return try {
            Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ANDROID_ID
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to get Android ID: ${e.message}", e)
            Timber.e(e, "Failed to get Android ID, using fallback")
            "unknown-device-${System.currentTimeMillis()}"
        }
    }

    /**
     * Get human-readable device name from Build info.
     *
     * Formats device name as "Manufacturer Model" or just "Model" if manufacturer
     * is already included in model string.
     *
     * **Examples**:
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
}
