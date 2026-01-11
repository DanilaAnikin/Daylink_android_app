// app/src/main/java/com/danila/voiceassistant/network/ChatService.kt
package com.danila.voiceassistant.network

import com.daylink.app.network.models.CreateNotificationRequest
import com.daylink.app.network.models.CreateNotificationResponse
import com.daylink.app.network.models.TtsDecisionResponse
import com.squareup.moshi.Json
import kotlinx.serialization.SerialName
import kotlinx.serialization.Contextual
import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

@Serializable
data class ChatRequest(
  @Json(name = "text") val text: String?,
  @Json(name = "spoken") val spoken: Boolean = false,
  @Json(name = "device_id") val deviceId: String
)

@Serializable
data class ChatResponse(
  @Json(name = "User") val user: String?,
  @Json(name = "AI") val ai: String?,
  @Json(name = "error") val error: String?
)

@Serializable
data class DeviceRegistrationRequest(
  @SerialName("device_id") val deviceId: String,
  @SerialName("fcm_token") val fcmToken: String,
  @SerialName("device_type") val deviceType: String = "android",
  @SerialName("device_name") val deviceName: String? = null,
  @SerialName("app_version") val appVersion: String? = null,
  @SerialName("platform") val platform: String = "android",
  @SerialName("os_version") val osVersion: String? = null,
  @SerialName("metadata") val metadata: kotlinx.serialization.json.JsonObject? = null
)

@Serializable
data class DeviceRegistrationResponse(
  @SerialName("status") val status: String,
  @SerialName("message") val message: String?,
  @SerialName("device_id") val deviceId: String?
)

interface ChatService {
  @POST("chat")
  suspend fun chat(@Body body: ChatRequest): ChatResponse

  @Deprecated("Use NotificationApiService.createNotification() instead")
  @POST("notify")
  suspend fun processNotification(@Body body: CreateNotificationRequest): CreateNotificationResponse

  /**
   * Check if app is enabled in any user workspace (TTS decision endpoint).
   *
   * **Backend Endpoint**: GET /api/v1/users/{user_id}/app-enabled-in-any-workspace (T045)
   *
   * Used by Android TTS decision logic to determine if notification should be read aloud.
   * Returns true if app is enabled in at least one workspace the user has access to.
   *
   * @param userId User UUID
   * @param appPackageName Android package name (e.g., "com.slack")
   * @return TTS decision response (enabled_in_any_workspace boolean)
   */
  @GET("api/v1/users/{user_id}/app-enabled-in-any-workspace")
  suspend fun checkAppEnabledInAnyWorkspace(
    @Path("user_id") userId: String,
    @Query("app_package_name") appPackageName: String
  ): TtsDecisionResponse

  /**
   * Create notification in workspace (proper API endpoint for notification capture).
   *
   * **Backend Endpoint**: POST /api/v1/workspaces/{workspace_id}/notifications
   *
   * Used by NotificationListenerService to save captured notifications to database.
   * Replaces deprecated /notify endpoint which doesn't persist to database.
   *
   * @param workspaceId Workspace UUID
   * @param request Notification creation request
   * @return Created notification response
   */
  @POST("api/v1/workspaces/{workspace_id}/notifications")
  suspend fun createNotification(
    @Path("workspace_id") workspaceId: String,
    @Body request: CreateNotificationRequest
  ): CreateNotificationResponse

  /**
   * DEPRECATED: Use AuthApiService.registerDevice() instead.
   *
   * This endpoint calls the old unauthenticated /register_device endpoint which returns 403.
   * The new authenticated endpoint is /api/v1/devices/register with JWT token and workspace_id.
   *
   * @see com.danila.voiceassistant.network.AuthApiService.registerDevice
   * @see com.danila.voiceassistant.util.DeviceRegistrationHelper
   */
  @Deprecated(
    message = "Use AuthApiService.registerDevice() with JWT authentication and workspace_id",
    replaceWith = ReplaceWith(
      "AuthApiService.registerDevice(request, workspaceId)",
      "com.danila.voiceassistant.network.AuthApiService"
    ),
    level = DeprecationLevel.ERROR
  )
  @POST("register_device")
  suspend fun registerDevice(@Body body: DeviceRegistrationRequest): DeviceRegistrationResponse
}

/**
 * TTS decision response from backend.
 *
 * @property app_package_name Package name that was checked
 * @property enabled_in_any_workspace True if enabled in at least one workspace
 * @property enabled_workspace_count Number of workspaces where app is enabled
 */
@Serializable
data class TtsDecisionResponse(
  @SerialName("app_package_name") val appPackageName: String,
  @SerialName("enabled_in_any_workspace") val enabledInAnyWorkspace: Boolean,
  @SerialName("enabled_workspace_count") val enabledWorkspaceCount: Int
)
