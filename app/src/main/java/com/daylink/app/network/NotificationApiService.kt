package com.daylink.app.network

import com.daylink.app.network.models.AIProcessRequest
import com.daylink.app.network.models.AIProcessResponse
import com.daylink.app.network.models.CreateNotificationRequest
import com.daylink.app.network.models.CreateNotificationResponse
import com.daylink.app.network.models.DeleteAllNotificationsResponse
import com.daylink.app.network.models.NotificationDto
import com.daylink.app.network.models.NotificationListResponse
import com.daylink.app.network.models.NotificationResponse
import com.daylink.app.network.models.PersonalWorkspaceResponse
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Retrofit API service interface for notification endpoints.
 *
 * **Feature**: 030 - Notifications System (User Story 3: Android Notification Capture)
 * **Tasks**: T085-T086
 *
 * **Endpoints**:
 * - GET /api/v1/workspaces/personal: Get user's personal workspace
 * - POST /api/v1/workspaces/{workspace_id}/notifications: Create notification
 *
 * **Authentication**:
 * - All endpoints require JWT Bearer token via AuthInterceptor
 *
 * **Usage**:
 * - NotificationSyncWorker uses this service to sync captured notifications
 * - Personal workspace ID is cached in SharedPreferences after first fetch
 *
 * @see NotificationSyncWorker Sync worker that uses these endpoints
 * @see CreateNotificationRequest Request body for notification creation
 * @see PersonalWorkspaceResponse Personal workspace details
 */
interface NotificationApiService {

    /**
     * Get authenticated user's personal workspace.
     *
     * **Backend Endpoint**: GET /api/v1/workspaces/personal (T120)
     *
     * Returns personal workspace where is_personal=true for authenticated user.
     * Personal workspace is auto-created on user registration.
     *
     * **Caching Strategy**:
     * - First call: Fetch from backend and cache workspace_id in SharedPreferences
     * - Subsequent calls: Use cached workspace_id (avoid repeated API calls)
     * - Cache invalidation: On user logout or 401 Unauthorized error
     *
     * **Possible Responses**:
     * - 200 OK: Personal workspace retrieved successfully
     * - 401 Unauthorized: Invalid or expired JWT token
     * - 404 Not Found: Personal workspace doesn't exist (should auto-create)
     * - 503 Service Unavailable: Backend temporarily unavailable
     *
     * **Error Handling**:
     * - 401: Retry after token refresh
     * - 404: Log error (should never happen - workspace auto-created on registration)
     * - 503: Retry with exponential backoff
     *
     * @return Personal workspace details (id, name, is_personal, owner_id, created_at)
     */
    @GET("/api/v1/workspaces/personal")
    suspend fun getPersonalWorkspace(): Response<PersonalWorkspaceResponse>

    /**
     * Create notification in specified workspace.
     *
     * **Backend Endpoint**: POST /api/v1/workspaces/{workspace_id}/notifications (T031)
     *
     * Saves captured Android notification to backend for processing and filtering.
     *
     * **Request Body**:
     * - message: Notification message content (1-50,000 characters)
     * - source_app: Package name of app (e.g., "com.whatsapp")
     * - source_channel: Constant "android_notification"
     *
     * **Possible Responses**:
     * - 201 Created: Notification created successfully
     * - 400 Bad Request: Invalid request body (message too long, missing fields)
     * - 401 Unauthorized: Invalid or expired JWT token
     * - 403 Forbidden: User not a member of workspace
     * - 404 Not Found: Workspace does not exist
     * - 429 Too Many Requests: Rate limit exceeded
     * - 503 Service Unavailable: Backend temporarily unavailable
     *
     * **Error Handling**:
     * - 400: Mark notification as failed (invalid data)
     * - 401: Retry after token refresh
     * - 403: Mark notification as failed (permission issue)
     * - 404: Refresh personal workspace ID and retry
     * - 429: Retry with exponential backoff (WorkManager handles this)
     * - 503: Retry with exponential backoff
     *
     * @param workspaceId Personal workspace UUID
     * @param request Notification creation request
     * @return Created notification details (id, workspace_id, message, source_app, source_channel, created_at)
     */
    @POST("/api/v1/workspaces/{workspace_id}/notifications")
    suspend fun createNotification(
        @Path("workspace_id") workspaceId: String,
        @Body request: CreateNotificationRequest
    ): Response<CreateNotificationResponse>

    /**
     * Get paginated notifications for workspace.
     *
     * **Backend Endpoint**: GET /api/v1/workspaces/{workspace_id}/notifications
     *
     * Fetches notifications from backend for syncing to local database.
     * Used by pull-to-refresh and initial load.
     *
     * **Query Parameters**:
     * - limit: Max notifications per page (1-1000, default 100)
     * - offset: Pagination offset (default 0)
     * - show_filtered: Include filtered notifications (default false)
     * - search: Optional full-text search query
     *
     * **Possible Responses**:
     * - 200 OK: Notifications retrieved successfully
     * - 401 Unauthorized: Invalid or expired JWT token
     * - 403 Forbidden: User not a member of workspace
     * - 404 Not Found: Workspace does not exist
     * - 503 Service Unavailable: Backend temporarily unavailable
     *
     * @param workspaceId Workspace UUID
     * @param limit Maximum notifications per page
     * @param offset Pagination offset
     * @param showFiltered Include filtered notifications
     * @param search Optional full-text search query
     * @return Paginated notification list with metadata
     */
    @GET("/api/v1/workspaces/{workspace_id}/notifications")
    suspend fun getNotifications(
        @Path("workspace_id") workspaceId: String,
        @Query("limit") limit: Int = 100,
        @Query("offset") offset: Int = 0,
        @Query("show_filtered") showFiltered: Boolean = false,
        @Query("search") search: String? = null
    ): Response<NotificationListResponse>

    /**
     * Get single notification by ID.
     *
     * **Backend Endpoint**: GET /api/v1/workspaces/{workspace_id}/notifications/{notification_id}
     *
     * Fetches a single notification from backend by UUID.
     * Used as fallback when notification not found in local database (backend-first architecture).
     *
     * **Possible Responses**:
     * - 200 OK: Notification retrieved successfully
     * - 401 Unauthorized: Invalid or expired JWT token
     * - 403 Forbidden: User not a member of workspace
     * - 404 Not Found: Notification does not exist
     * - 503 Service Unavailable: Backend temporarily unavailable
     *
     * @param workspaceId Workspace UUID
     * @param notificationId Notification UUID
     * @return Single notification details
     */
    @GET("/api/v1/workspaces/{workspace_id}/notifications/{notification_id}")
    suspend fun getNotificationById(
        @Path("workspace_id") workspaceId: String,
        @Path("notification_id") notificationId: String
    ): Response<NotificationDto>

    /**
     * Process notification with AI agent.
     *
     * **Backend Endpoint**: POST /api/notifications/{notification_id}/process-ai (T094)
     *
     * Sends notification to backend AI agent for refactoring with custom system prompt.
     * Returns refactored message, AI reasoning, and filtering decision.
     *
     * **Request Body**:
     * - system_prompt: Custom instructions for AI (max 2000 characters)
     *
     * **Timeout**: 10 seconds (enforced by withTimeout in repository layer)
     *
     * **Possible Responses**:
     * - 200 OK: AI processing completed successfully
     * - 400 Bad Request: Invalid system prompt or notification not found
     * - 401 Unauthorized: Invalid or expired JWT token
     * - 408 Request Timeout: AI processing took too long (> 10s)
     * - 500 Internal Server Error: AI processing failed
     * - 503 Service Unavailable: Backend AI service unavailable
     *
     * **Error Handling**:
     * - 400: Mark as error status with validation message
     * - 401: Retry after token refresh
     * - 408/Timeout: Mark as timeout status
     * - 500/503: Mark as error status with API error message
     *
     * @param notificationId Notification UUID
     * @param request AI process request with system prompt
     * @return AI processing response (refactored message, reasoning, filtering decision)
     */
    @POST("/api/notifications/{notification_id}/process-ai")
    suspend fun processAI(
        @Path("notification_id") notificationId: String,
        @Body request: AIProcessRequest
    ): Response<AIProcessResponse>

    /**
     * Check if app is enabled in any user workspace (TTS decision endpoint).
     *
     * **Backend Endpoint**: GET /api/v1/users/{user_id}/app-enabled-in-any-workspace (T045)
     *
     * Used by Android TTS decision logic to determine if notification should be read aloud.
     * Returns true if app is enabled in at least one workspace the user has access to.
     *
     * **Query Parameters**:
     * - app_package_name: Android package name (e.g., "com.slack")
     *
     * **Possible Responses**:
     * - 200 OK: Successfully checked app status
     * - 400 Bad Request: Invalid app_package_name format
     * - 401 Unauthorized: Invalid or expired JWT token
     * - 403 Forbidden: Cannot check other user's settings
     * - 500 Internal Server Error: Database error
     *
     * **Error Handling**:
     * - 400: Log error and default to false (don't play TTS)
     * - 401: Retry after token refresh
     * - 403: Log error and default to false
     * - 500: Log error and default to false
     *
     * @param userId User UUID
     * @param appPackageName Android package name
     * @return TTS decision response (should_read boolean)
     */
    @GET("/api/v1/users/{user_id}/app-enabled-in-any-workspace")
    suspend fun checkAppEnabledInAnyWorkspace(
        @Path("user_id") userId: String,
        @Query("app_package_name") appPackageName: String
    ): Response<TtsDecisionResponse>

    /**
     * Resend notification (for debugging purposes).
     *
     * **Backend Endpoint**: POST /api/v1/workspaces/{workspace_id}/notifications/{notification_id}/resend
     *
     * Resends an existing notification by creating a new notification with the same content.
     * Used for debugging and testing notification processing pipeline.
     *
     * **IMPORTANT**: Backend returns full NotificationResponse (not CreateNotificationResponse)
     * which includes additional fields like user_id, forwarding info, and AI processing details.
     *
     * **Possible Responses**:
     * - 201 Created: Notification resent successfully
     * - 400 Bad Request: Invalid notification or workspace ID
     * - 401 Unauthorized: Invalid or expired JWT token
     * - 403 Forbidden: User not a member of workspace
     * - 404 Not Found: Notification or workspace not found
     * - 429 Too Many Requests: Rate limit exceeded
     * - 503 Service Unavailable: Backend temporarily unavailable
     *
     * **Error Handling**:
     * - 400: Show error message to user
     * - 401: Retry after token refresh
     * - 403: Show error message to user
     * - 404: Show error message to user
     * - 429: Show rate limit error
     * - 503: Retry with backoff
     *
     * @param workspaceId Workspace UUID
     * @param notificationId Notification UUID to resend
     * @return Full notification details (NotificationResponse)
     */
    @POST("/api/v1/workspaces/{workspace_id}/notifications/{notification_id}/resend")
    suspend fun resendNotification(
        @Path("workspace_id") workspaceId: String,
        @Path("notification_id") notificationId: String
    ): Response<NotificationResponse>

    /**
     * Delete all notifications in workspace.
     *
     * **Backend Endpoint**: DELETE /api/v1/workspaces/{workspace_id}/notifications
     *
     * Deletes all notifications in the specified workspace for the authenticated user.
     * This is a bulk operation that permanently removes all notification records.
     *
     * **Possible Responses**:
     * - 200 OK: All notifications deleted successfully
     * - 401 Unauthorized: Invalid or expired JWT token
     * - 403 Forbidden: User not a member of workspace
     * - 404 Not Found: Workspace does not exist
     * - 503 Service Unavailable: Backend temporarily unavailable
     *
     * **Error Handling**:
     * - 401: Retry after token refresh
     * - 403: Show error message to user (permission denied)
     * - 404: Show error message to user (workspace not found)
     * - 503: Retry with exponential backoff
     *
     * @param workspaceId Workspace UUID
     * @return Delete operation details (success status, deleted count, timestamp)
     */
    @DELETE("/api/v1/workspaces/{workspace_id}/notifications")
    suspend fun deleteAllNotifications(
        @Path("workspace_id") workspaceId: String
    ): Response<DeleteAllNotificationsResponse>
}

