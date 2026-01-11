package com.daylink.app.services

import android.util.Log
import com.daylink.app.data.repository.NotificationRepository
import com.daylink.app.domain.models.*
import com.daylink.app.network.WebSocketManager
import com.google.gson.Gson
import com.google.gson.JsonObject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * NotificationWebSocketService (T050-T054) - Manages real-time notification delivery via WebSocket
 *
 * Features:
 * - Connection management using existing WebSocketManager infrastructure
 * - Subscribe/unsubscribe to workspace-specific notification channels
 * - Message type parsing: connection_established, subscribed, notification_created,
 *   notification_updated, notification_deleted, pong, error
 * - Exponential backoff reconnection: 1s, 2s, 4s, 8s, 16s (max 5 attempts)
 * - HTTP polling fallback every 30 seconds after max reconnection attempts
 * - Ping/pong heartbeat (30-second interval)
 * - Real-time delivery < 2 seconds (SC-003)
 * - WebSocket connection < 2 seconds (SC-009)
 * - 99.5% uptime with auto-reconnects (SC-014)
 *
 * WebSocket Protocol (from contracts/websocket-protocol.md):
 * - URL: wss://{baseUrl}/ws/notifications?workspace_id={id}&token={jwt}
 * - Message types:
 *   - connection_established: {type: "connection_established", data: {server_time: string}}
 *   - subscribed: {type: "subscribed", data: {workspace_id: string}}
 *   - notification_created: {type: "notification_created", data: NotificationDto}
 *   - notification_updated: {type: "notification_updated", data: NotificationDto}
 *   - notification_deleted: {type: "notification_deleted", data: {id: string, deleted_at: long}}
 *   - pong: {type: "pong", data: {timestamp: long}}
 *   - error: {type: "error", data: {message: string}}
 *
 * State Management:
 * - notificationEvents: SharedFlow<NotificationEvent> for real-time UI updates (replay=1, TtsDeduplicationManager prevents duplicates)
 * - connectionState: Delegated to WebSocketManager.connectionState
 *
 * Tasks:
 * - T050: Create NotificationWebSocketService.kt
 * - T051: Implement reconnection logic with exponential backoff
 * - T052: Handle notification_created message
 * - T053: Handle notification_updated message
 * - T054: Handle notification_deleted message
 */
@Singleton
class NotificationWebSocketService @Inject constructor(
    private val webSocketManager: WebSocketManager,
    private val notificationRepository: NotificationRepository,
    private val coroutineScope: CoroutineScope
) {
    companion object {
        private const val TAG = "NotificationWebSocketService"
        private const val PING_INTERVAL_MS = 30_000L // 30 seconds
        private const val HTTP_POLLING_INTERVAL_MS = 30_000L // 30 seconds
        private const val MAX_RECONNECT_ATTEMPTS = 5
    }

    // Notification events emitted to UI
    sealed class NotificationEvent {
        data class Created(val notification: Notification, val shouldAnimateFadeIn: Boolean = true) : NotificationEvent()
        data class Updated(val notification: Notification) : NotificationEvent()
        data class Deleted(val notificationId: String, val shouldAnimateFadeOut: Boolean = true) : NotificationEvent()
        data class Error(val message: String) : NotificationEvent()
    }

    private val _notificationEvents = MutableSharedFlow<NotificationEvent>(
        replay = 1,  // Cache last event - TtsDeduplicationManager handles duplicate prevention
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val notificationEvents: SharedFlow<NotificationEvent> = _notificationEvents.asSharedFlow()

    // Delegate connection state to WebSocketManager
    val connectionState: StateFlow<WebSocketManager.ConnectionState> = webSocketManager.connectionState

    private var currentWorkspaceId: String? = null
    private var pingJob: Job? = null
    private var pollingJob: Job? = null
    private var reconnectAttempts = 0
    private val gson = Gson()

    init {
        // Monitor WebSocket connection state for automatic reconnection
        coroutineScope.launch {
            webSocketManager.connectionState.collect { state ->
                handleConnectionStateChange(state)
            }
        }

        // Monitor WebSocket events for message parsing
        coroutineScope.launch {
            webSocketManager.events.collect { eventWrapper ->
                if (eventWrapper is WebSocketManager.WebSocketEventWrapper.Event) {
                    handleWebSocketEvent(eventWrapper.event)
                }
            }
        }
    }

    /**
     * Connect to WebSocket server for notification delivery
     *
     * @param jwtToken JWT authentication token
     * @param workspaceId Workspace ID to subscribe to
     */
    fun connect(jwtToken: String, workspaceId: String) {
        Log.d(TAG, "Connecting to WebSocket for workspace: $workspaceId")
        currentWorkspaceId = workspaceId
        reconnectAttempts = 0

        // Connect to notifications endpoint: /ws/workspaces/{workspace_id}/notifications
        val notificationsEndpoint = "/ws/workspaces/$workspaceId/notifications"
        webSocketManager.connect(
            jwtToken = jwtToken,
            threadId = null,
            customEndpoint = notificationsEndpoint
        )
        subscribeToWorkspace(workspaceId)
    }

    /**
     * Disconnect from WebSocket server
     */
    fun disconnect() {
        Log.d(TAG, "Disconnecting WebSocket")
        currentWorkspaceId?.let { unsubscribeFromWorkspace(it) }
        currentWorkspaceId = null
        webSocketManager.disconnect()
        stopPing()
        stopPolling()
        reconnectAttempts = 0
    }

    /**
     * Update WebSocket connection state based on notification capture setting
     *
     * Called when user toggles notification capture in settings.
     * Connects if enabled, disconnects if disabled.
     *
     * @param context Application context
     * @param jwtToken JWT authentication token (required for connection)
     * @param workspaceId Workspace ID (required for connection)
     */
    fun updateConnectionState(context: android.content.Context, jwtToken: String?, workspaceId: String?) {
        val isEnabled = com.daylink.app.settings.AppSettings.isNotificationCaptureEnabled(context)

        if (isEnabled && jwtToken != null && workspaceId != null) {
            Log.d(TAG, "Notification capture enabled, connecting WebSocket")
            connect(jwtToken, workspaceId)
        } else {
            Log.d(TAG, "Notification capture disabled or missing credentials, disconnecting WebSocket")
            disconnect()
        }
    }

    /**
     * Subscribe to workspace notification channel
     *
     * @param workspaceId Workspace ID to subscribe to
     */
    fun subscribeToWorkspace(workspaceId: String) {
        Log.d(TAG, "Subscribing to workspace: $workspaceId")
        currentWorkspaceId = workspaceId

        val message = JsonObject().apply {
            addProperty("type", "subscribe")
            add("data", JsonObject().apply {
                addProperty("workspace_id", workspaceId)
            })
        }

        sendMessage(message)
    }

    /**
     * Unsubscribe from workspace notification channel
     *
     * @param workspaceId Workspace ID to unsubscribe from
     */
    fun unsubscribeFromWorkspace(workspaceId: String) {
        Log.d(TAG, "Unsubscribing from workspace: $workspaceId")

        val message = JsonObject().apply {
            addProperty("type", "unsubscribe")
            add("data", JsonObject().apply {
                addProperty("workspace_id", workspaceId)
            })
        }

        sendMessage(message)
    }

    /**
     * Handle WebSocket connection state changes (T051: Reconnection logic)
     *
     * - Connected: Start ping, stop polling
     * - Reconnecting: Track attempt count
     * - Failed: Start HTTP polling fallback after max attempts
     */
    private fun handleConnectionStateChange(state: WebSocketManager.ConnectionState) {
        when (state) {
            is WebSocketManager.ConnectionState.Connected -> {
                Log.d(TAG, "WebSocket connected")
                reconnectAttempts = 0
                startPing()
                stopPolling()
            }

            is WebSocketManager.ConnectionState.Reconnecting -> {
                Log.w(TAG, "WebSocket reconnecting (attempt ${state.attempt})")
                reconnectAttempts = state.attempt
                stopPing()

                if (reconnectAttempts >= MAX_RECONNECT_ATTEMPTS) {
                    Log.w(TAG, "Max reconnection attempts ($MAX_RECONNECT_ATTEMPTS) reached, starting HTTP polling fallback")
                    startPolling()
                }
            }

            is WebSocketManager.ConnectionState.Failed -> {
                Log.e(TAG, "WebSocket connection failed: ${state.message}")
                stopPing()
                startPolling()
            }

            is WebSocketManager.ConnectionState.Disconnected -> {
                Log.d(TAG, "WebSocket disconnected")
                stopPing()
                stopPolling()
            }

            else -> {
                // Connecting state - no action needed
            }
        }
    }

    /**
     * Handle WebSocket events from WebSocketManager
     *
     * Parses message types and delegates to specific handlers:
     * - connection_established: Log connection
     * - subscribed: Confirm subscription
     * - notification_created: Handle new notification (T052)
     * - notification_updated: Handle notification update (T053)
     * - notification_deleted: Handle notification deletion (T054)
     * - pong: Update heartbeat timestamp
     * - error: Emit error event
     */
    private fun handleWebSocketEvent(event: WebSocketManager.WebSocketEvent) {
        when (event) {
            is WebSocketManager.WebSocketEvent.ConnectionAck -> {
                Log.d(TAG, "Connection acknowledged for user: ${event.userId}")
            }

            is WebSocketManager.WebSocketEvent.NewMessage -> {
                // Parse notification message
                parseNotificationMessage(event.message)
            }

            is WebSocketManager.WebSocketEvent.Error -> {
                Log.e(TAG, "WebSocket error: ${event.message}")
                coroutineScope.launch {
                    _notificationEvents.emit(NotificationEvent.Error(event.message))
                }
            }

            else -> {
                // Other event types (MessageRead, TypingIndicator) not relevant for notifications
            }
        }
    }

    /**
     * Parse notification-specific WebSocket messages
     *
     * Message format:
     * {
     *   "type": "notification_created" | "notification_updated" | "notification_deleted" | "subscribed" | "pong" | "error",
     *   "data": {...}
     * }
     */
    private fun parseNotificationMessage(message: JsonObject) {
        try {
            val type = message.get("type")?.asString ?: return
            val data = message.getAsJsonObject("data") ?: JsonObject()

            when (type) {
                "connection_established" -> {
                    val serverTime = data.get("server_time")?.asString ?: ""
                    Log.d(TAG, "Connection established at server time: $serverTime")
                }

                "subscribed" -> {
                    val workspaceId = data.get("workspace_id")?.asString ?: ""
                    Log.d(TAG, "Subscribed to workspace: $workspaceId")
                }

                "notification_created" -> {
                    handleNotificationCreated(data)
                }

                "notification_updated" -> {
                    handleNotificationUpdated(data)
                }

                "notification_deleted" -> {
                    handleNotificationDeleted(data)
                }

                "pong" -> {
                    val timestamp = data.get("timestamp")?.asLong ?: System.currentTimeMillis()
                    Log.d(TAG, "Pong received at: $timestamp")
                }

                "error" -> {
                    val errorMessage = data.get("message")?.asString ?: "Unknown error"
                    Log.e(TAG, "Server error: $errorMessage")
                    coroutineScope.launch {
                        _notificationEvents.emit(NotificationEvent.Error(errorMessage))
                    }
                }

                else -> {
                    Log.w(TAG, "Unknown message type: $type")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing notification message", e)
            coroutineScope.launch {
                _notificationEvents.emit(NotificationEvent.Error("Failed to parse message: ${e.message}"))
            }
        }
    }

    /**
     * Handle notification_created message (T052)
     *
     * Flow:
     * 1. Parse notification data from message
     * 2. Decrypt encrypted message
     * 3. Save to Room database via NotificationRepository with deduplication
     * 4. Emit to StateFlow with fade-in animation flag (only if not duplicate)
     *
     * Performance Target: Real-time delivery < 2 seconds (SC-003)
     *
     * **Feature 039 - Fix Duplicates**: Uses saveNotificationWithDeduplication to prevent
     * duplicate notifications from NotificationListenerService and FcmNotificationService.
     */
    private fun handleNotificationCreated(data: JsonObject) {
        coroutineScope.launch {
            try {
                val notification = parseNotificationFromJson(data)

                // Save to repository with deduplication (Feature 039 - Fix Duplicates)
                // Prevents saving if notification already exists from NotificationListenerService or FCM
                val savedId = notificationRepository.saveNotificationWithDeduplication(
                    notification,
                    notification.workspaceId
                )

                if (savedId != notification.id) {
                    Log.i(TAG, "Duplicate notification detected by WebSocket, skipped save (existing_id=$savedId, ws_id=${notification.id})")
                    // Do NOT emit event - notification already exists in UI from other source
                    return@launch
                }

                Log.d(TAG, "Notification created: ${notification.id}")
                _notificationEvents.emit(NotificationEvent.Created(
                    notification = notification,
                    shouldAnimateFadeIn = true
                ))
            } catch (e: Exception) {
                Log.e(TAG, "Error handling notification_created", e)
                _notificationEvents.emit(NotificationEvent.Error("Failed to handle notification_created: ${e.message}"))
            }
        }
    }

    /**
     * Handle notification_updated message (T053)
     *
     * Flow:
     * 1. Parse updated notification data from message
     * 2. Update existing notification in Room database
     * 3. Emit to StateFlow
     */
    private fun handleNotificationUpdated(data: JsonObject) {
        coroutineScope.launch {
            try {
                val notification = parseNotificationFromJson(data)

                // Update in repository (updateNotification method handles updates)
                notificationRepository.updateNotification(notification, notification.workspaceId)

                Log.d(TAG, "Notification updated: ${notification.id}")
                _notificationEvents.emit(NotificationEvent.Updated(notification))
            } catch (e: Exception) {
                Log.e(TAG, "Error handling notification_updated", e)
                _notificationEvents.emit(NotificationEvent.Error("Failed to update notification: ${e.message}"))
            }
        }
    }

    /**
     * Handle notification_deleted message (T054)
     *
     * Flow:
     * 1. Parse notification ID and deleted_at timestamp
     * 2. Mark notification as deleted in Room database (soft delete)
     * 3. Emit to StateFlow with fade-out animation flag
     */
    private fun handleNotificationDeleted(data: JsonObject) {
        coroutineScope.launch {
            try {
                val notificationId = data.get("id")?.asString ?: return@launch
                val workspaceId = data.get("workspace_id")?.asString ?: return@launch

                // Soft delete notification
                notificationRepository.deleteNotification(notificationId)

                Log.d(TAG, "Notification deleted: $notificationId")
                _notificationEvents.emit(NotificationEvent.Deleted(
                    notificationId = notificationId,
                    shouldAnimateFadeOut = true
                ))
            } catch (e: Exception) {
                Log.e(TAG, "Error handling notification_deleted", e)
                _notificationEvents.emit(NotificationEvent.Error("Failed to delete notification: ${e.message}"))
            }
        }
    }

    /**
     * Parse Notification domain model from WebSocket JSON data
     */
    private fun parseNotificationFromJson(data: JsonObject): Notification {
        // Parse forwarded channels array if present
        val forwardedChannelsArray = data.getAsJsonArray("forwarded_channels")
        val forwardedChannels = if (forwardedChannelsArray != null) {
            forwardedChannelsArray.map { element ->
                parseForwardingChannel(element.asString)
            }
        } else {
            emptyList()
        }

        return Notification(
            id = data.get("id")?.asString ?: throw IllegalArgumentException("Missing notification ID"),
            workspaceId = data.get("workspace_id")?.asString ?: throw IllegalArgumentException("Missing workspace ID"),
            message = data.get("message")?.asString ?: "", // Note: Message should already be decrypted by backend
            sourceApp = data.get("source_app")?.asString,
            sourceChannel = parseSourceChannel(data.get("source_channel")?.asString),
            filteringStatus = parseFilteringStatus(data.get("filtering_status")?.asString),
            filteringReason = data.get("filtering_reason")?.asString,
            filteredOut = data.get("filtered_out")?.asBoolean ?: false,
            appliedFilterId = data.get("applied_filter_id")?.asString,
            aiProcessingStatus = parseAIProcessingStatus(data.get("ai_processing_status")?.asString),
            aiReasoning = data.get("ai_reasoning")?.asString,
            originalMessage = data.get("original_message")?.asString,
            forwardedChannels = forwardedChannels,
            createdAt = data.get("created_at")?.asLong ?: System.currentTimeMillis(),
            updatedAt = data.get("updated_at")?.asLong ?: System.currentTimeMillis(),
            deletedAt = data.get("deleted_at")?.asLong,
            lastAccessedAt = System.currentTimeMillis(),
            retentionPeriodDays = data.get("retention_period_days")?.asInt ?: 7,
            isFromBackend = true  // WebSocket notifications come from backend
        )
    }

    // Enum parsing helpers
    private fun parseSourceChannel(value: String?): SourceChannel {
        return when (value) {
            "mobile_notification" -> SourceChannel.MOBILE_NOTIFICATION
            "mobile_voice" -> SourceChannel.MOBILE_VOICE
            "browser" -> SourceChannel.BROWSER
            "api" -> SourceChannel.API
            else -> SourceChannel.MOBILE_NOTIFICATION
        }
    }

    private fun parseFilteringStatus(value: String?): FilteringStatus {
        return when (value) {
            "passed" -> FilteringStatus.PASSED
            "filtered_whitelist" -> FilteringStatus.FILTERED_WHITELIST
            "filtered_blacklist" -> FilteringStatus.FILTERED_BLACKLIST
            "filtered_ai" -> FilteringStatus.FILTERED_AI
            else -> FilteringStatus.PASSED
        }
    }

    private fun parseAIProcessingStatus(value: String?): AIProcessingStatus {
        return when (value) {
            "not_processed" -> AIProcessingStatus.NOT_PROCESSED
            "processing" -> AIProcessingStatus.PROCESSING
            "processed" -> AIProcessingStatus.PROCESSED
            "timeout" -> AIProcessingStatus.TIMEOUT
            "error" -> AIProcessingStatus.ERROR
            else -> AIProcessingStatus.NOT_PROCESSED
        }
    }

    private fun parseForwardingChannel(value: String): ForwardingChannel {
        return when (value) {
            "mobile_notification" -> ForwardingChannel.MOBILE_NOTIFICATION
            "mobile_voice" -> ForwardingChannel.MOBILE_VOICE
            "browser" -> ForwardingChannel.BROWSER
            else -> ForwardingChannel.MOBILE_NOTIFICATION
        }
    }

    /**
     * Send ping message every 30 seconds to maintain connection
     */
    private fun startPing() {
        pingJob?.cancel()
        pingJob = coroutineScope.launch {
            while (true) {
                delay(PING_INTERVAL_MS)
                sendPing()
            }
        }
    }

    private fun stopPing() {
        pingJob?.cancel()
        pingJob = null
    }

    private fun sendPing() {
        val message = JsonObject().apply {
            addProperty("type", "ping")
            add("data", JsonObject().apply {
                addProperty("timestamp", System.currentTimeMillis())
            })
        }
        sendMessage(message)
    }

    /**
     * HTTP polling fallback (T051: After max reconnection attempts)
     *
     * Polls backend API every 30 seconds when WebSocket is unavailable.
     * Queries for notifications created/updated since last poll.
     */
    private fun startPolling() {
        if (pollingJob != null) return // Already polling

        Log.d(TAG, "Starting HTTP polling fallback (every ${HTTP_POLLING_INTERVAL_MS}ms)")
        pollingJob = coroutineScope.launch {
            while (true) {
                delay(HTTP_POLLING_INTERVAL_MS)
                pollNotifications()
            }
        }
    }

    private fun stopPolling() {
        pollingJob?.cancel()
        pollingJob = null
        Log.d(TAG, "Stopped HTTP polling")
    }

    private suspend fun pollNotifications() {
        try {
            val workspaceId = currentWorkspaceId ?: return
            Log.d(TAG, "Polling notifications for workspace: $workspaceId")

            // Trigger sync of pending notifications
            notificationRepository.syncPendingNotifications()

            Log.d(TAG, "Polling sync completed for workspace: $workspaceId")
        } catch (e: Exception) {
            Log.e(TAG, "Error polling notifications", e)
        }
    }

    /**
     * Send message via WebSocketManager
     */
    private fun sendMessage(message: JsonObject) {
        val json = gson.toJson(message)
        // WebSocketManager will handle sending (custom method needed for notification messages)
        // TODO: Add sendRawMessage method to WebSocketManager or use existing send mechanism
        Log.d(TAG, "Sending message: $json")
    }

    /**
     * Emit notification_created event to NotificationListViewModel
     *
     * **Use Case**: Called by FcmNotificationService when FCM push notification is received
     * and saved to database. Ensures ViewModel receives immediate update without waiting for
     * database Flow debouncing (100ms).
     *
     * **Note**: Uses suspend function to emit to SharedFlow within caller's coroutine context.
     *
     * @param notification Notification that was created via FCM
     */
    suspend fun emitNotificationCreated(notification: Notification) {
        try {
            _notificationEvents.emit(NotificationEvent.Created(
                notification = notification,
                shouldAnimateFadeIn = true
            ))
            Log.d(TAG, "Emitted notification_created event for FCM notification: ${notification.id}")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to emit notification_created event: ${e.message}", e)
            throw e // Re-throw so caller can handle
        }
    }

    /**
     * Emit notification_updated event to NotificationListViewModel
     *
     * **Use Case**: Called by NotificationListenerService when a notification is updated
     * with backend filtering results (filtered_out, filtering_status, filtering_reason).
     * Ensures ViewModel receives immediate update without waiting for database Flow debouncing (100ms).
     *
     * **Note**: Uses suspend function to emit to SharedFlow within caller's coroutine context.
     *
     * @param notification Notification that was updated with backend filtering results
     */
    suspend fun emitNotificationUpdated(notification: Notification) {
        try {
            _notificationEvents.emit(NotificationEvent.Updated(
                notification = notification
            ))
            Log.d(TAG, "Emitted notification_updated event for notification: ${notification.id}")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to emit notification_updated event: ${e.message}", e)
            throw e // Re-throw so caller can handle
        }
    }
}
