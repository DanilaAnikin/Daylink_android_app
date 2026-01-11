package com.daylink.app.network

import android.util.Log
import com.google.gson.Gson
import com.google.gson.JsonObject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.TimeUnit
import kotlin.math.min
import kotlin.math.pow

/**
 * WebSocketManager (T025) - Manages WebSocket connection for real-time chat
 *
 * Features:
 * - Connection state management (Disconnected, Connecting, Connected, Reconnecting, Failed)
 * - Exponential backoff reconnection (1s, 2s, 4s, 8s intervals, max 30s, max 5 attempts)
 * - Network awareness: automatic reconnection when network becomes available
 * - Ping/pong heartbeat (30s interval)
 * - Event parsing: new_message, message_read, typing_indicator, connection_ack
 * - Error handling with user-friendly messages (FR-004b)
 * - Dynamic server configuration: supports both instance discovery and legacy port-based URLs
 *
 * WebSocket Protocol (from contracts/android-chat-api.yaml):
 * - URL (instance discovery): wss://{subdomain}.daylink.ai/ws/chat?token={jwt}
 * - URL (legacy): ws://{serverIp}:8000/ws/chat?token={jwt}
 * - Events: new_message, message_read, typing, connection_ack
 * - Client sends: subscribe, unsubscribe, typing_start, typing_stop
 *
 * Note: Base URL is determined by instance discovery flag in ServerConfiguration
 */
class WebSocketManager(
    private val context: android.content.Context,
    private val okHttpClient: OkHttpClient,
    private val coroutineScope: CoroutineScope,
    private val networkMonitor: com.daylink.app.util.NetworkMonitor,
    private val gson: Gson = Gson()
) {
    companion object {
        private const val TAG = "WebSocketManager"
        private const val PING_INTERVAL_MS = 30_000L // 30 seconds
        private const val MAX_RECONNECT_ATTEMPTS = 5 // FR-004b: 5 attempts before showing error
        private const val BASE_RECONNECT_DELAY_MS = 1000L // 1 second
        private const val MAX_RECONNECT_DELAY_MS = 30_000L // 30 seconds max
    }

    // Connection state
    sealed class ConnectionState {
        object Disconnected : ConnectionState()
        object Connecting : ConnectionState()
        object Connected : ConnectionState()
        data class Reconnecting(val attempt: Int) : ConnectionState()
        data class Failed(val message: String) : ConnectionState()
    }

    // WebSocket events
    sealed class WebSocketEvent {
        data class NewMessage(val message: JsonObject, val threadId: String) : WebSocketEvent()
        data class MessageRead(val threadId: String, val userId: String, val readUntil: String) : WebSocketEvent()
        data class TypingIndicator(val threadId: String, val userId: String, val isTyping: Boolean) : WebSocketEvent()
        data class ConnectionAck(val userId: String, val connectedAt: String) : WebSocketEvent()
        data class Error(val message: String) : WebSocketEvent()
    }

    /**
     * WebSocketEventWrapper - Wrapper for WebSocket events to eliminate nullable StateFlow
     *
     * **Problem**: Previously, events were stored as StateFlow<WebSocketEvent?> requiring null checks
     * on every collect, even though null only indicated "no event yet" state.
     *
     * **Solution**: Use sealed class wrapper with None state for "no event" and Event state for actual events.
     * This eliminates nullable StateFlow and improves type safety.
     */
    sealed class WebSocketEventWrapper {
        object None : WebSocketEventWrapper()
        data class Event(val event: WebSocketEvent) : WebSocketEventWrapper()
    }

    private var webSocket: WebSocket? = null
    private var reconnectAttempts = 0
    private var currentUrl: String? = null
    private var lastToken: String? = null
    private var lastThreadId: String? = null
    private var shouldReconnect = true // Flag to control reconnection attempts

    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _events = MutableStateFlow<WebSocketEventWrapper>(WebSocketEventWrapper.None)
    val events: StateFlow<WebSocketEventWrapper> = _events.asStateFlow()

    init {
        // Monitor network state for automatic reconnection
        coroutineScope.launch {
            networkMonitor.isConnectedFlow.collect { isOnline ->
                if (isOnline && shouldReconnect) {
                    // Network became available
                    val currentState = _connectionState.value
                    if (currentState is ConnectionState.Failed ||
                        currentState is ConnectionState.Disconnected) {
                        Log.d(TAG, "Network available, attempting reconnection")
                        // Reset reconnect attempts when network becomes available
                        reconnectAttempts = 0
                        lastToken?.let { token ->
                            connect(token, lastThreadId)
                        }
                    }
                } else if (!isOnline) {
                    // Network lost
                    Log.d(TAG, "Network lost, connection will retry when available")
                }
            }
        }
    }

    /**
     * Connect to WebSocket server
     *
     * Constructs WebSocket URL from server configuration:
     * - If instance discovery is enabled: converts discovered backend URL to WebSocket format
     * - If legacy mode: constructs WebSocket URL from server IP (port-based)
     *
     * Supports both chat and notifications WebSocket endpoints:
     * - Chat: /ws/chat/{threadId} (requires threadId parameter)
     * - Notifications: /ws/workspaces/{workspaceId}/notifications (use customEndpoint parameter)
     * - Custom: Any endpoint path (use customEndpoint parameter)
     *
     * @param jwtToken JWT authentication token
     * @param threadId Optional thread ID for chat WebSocket (/ws/chat/{threadId})
     * @param customEndpoint Optional custom endpoint path (e.g., "/ws/workspaces/{id}/notifications")
     *                       If provided, overrides default chat endpoint construction
     */
    fun connect(jwtToken: String, threadId: String? = null, customEndpoint: String? = null) {
        // Store credentials for reconnection
        lastToken = jwtToken
        lastThreadId = threadId
        shouldReconnect = true

        // Get base URL from server configuration
        val baseUrl = try {
            val dataSource = com.daylink.app.data.config.ServerConfigDataSource(context)
            val config = dataSource.getConfiguration()

            // Use discovered backend URL if instance discovery is enabled, otherwise construct from IP
            if (config.usesInstanceDiscovery) {
                // For instance discovery, use the discovered backend URL
                // Remove port if present (instance URLs shouldn't have ports)
                val url = config.backendUrl.trimEnd('/')
                // Parse URL to remove port if it's explicitly set (e.g., :8000)
                try {
                    val parsedUrl = java.net.URL(url)
                    val scheme = parsedUrl.protocol
                    val host = parsedUrl.host
                    val path = parsedUrl.path.takeIf { it.isNotEmpty() } ?: ""
                    // Reconstruct URL without port
                    "$scheme://$host$path"
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to parse URL, using as-is: $url", e)
                    url
                }
            } else {
                com.daylink.app.data.config.ServerConfiguration.DEFAULT_BACKEND_URL
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to read server configuration, using BuildConfig default", e)
            com.daylink.app.BuildConfig.DEFAULT_BASE_URL
        }

        // Convert HTTP/HTTPS to WS/WSS protocol
        val wsUrl = baseUrl
            .replace("https://", "wss://")
            .replace("http://", "ws://")

        // Build WebSocket URL based on custom endpoint or default chat endpoint
        val url = if (customEndpoint != null) {
            // Use custom endpoint (e.g., for notifications: "/ws/workspaces/{id}/notifications")
            "$wsUrl$customEndpoint?token=$jwtToken"
        } else if (threadId != null) {
            // Default chat endpoint with thread ID
            "$wsUrl/ws/chat/$threadId?token=$jwtToken"
        } else {
            // Default chat endpoint without thread ID (invalid for chat, requires thread_id)
            Log.w(TAG, "Connecting to /ws/chat without thread_id - this may fail if endpoint requires thread_id")
            "$wsUrl/ws/chat?token=$jwtToken"
        }

        currentUrl = url

        if (_connectionState.value is ConnectionState.Connected) {
            Log.d(TAG, "Already connected, disconnecting first")
            disconnect()
        }

        // Check network availability before connecting
        if (!networkMonitor.isOnline) {
            Log.w(TAG, "Network unavailable, deferring connection until online")
            _connectionState.value = ConnectionState.Disconnected
            return
        }

        _connectionState.value = ConnectionState.Connecting
        Log.d(TAG, "=== WebSocket Connection Details ===")
        Log.d(TAG, "Base URL: $baseUrl")
        Log.d(TAG, "WS Base URL: $wsUrl")
        Log.d(TAG, "Custom Endpoint: $customEndpoint")
        Log.d(TAG, "Thread ID: $threadId")
        Log.d(TAG, "Final URL (sanitized): ${url.replace(jwtToken, "***TOKEN***")}")
        Log.d(TAG, "==================================")

        val request = Request.Builder()
            .url(url)
            .build()

        webSocket = okHttpClient.newWebSocket(request, webSocketListener)
    }

    /**
     * Disconnect from WebSocket
     * Clears reconnection state to prevent automatic reconnection
     */
    fun disconnect() {
        Log.d(TAG, "Disconnecting WebSocket")
        shouldReconnect = false // Disable automatic reconnection
        webSocket?.close(1000, "User disconnect")
        webSocket = null
        _connectionState.value = ConnectionState.Disconnected
        reconnectAttempts = 0
        lastToken = null
        lastThreadId = null
        currentUrl = null
    }

    /**
     * Subscribe to a chat thread for real-time updates
     */
    fun subscribeToThread(threadId: String) {
        val message = JsonObject().apply {
            addProperty("type", "subscribe")
            add("data", JsonObject().apply {
                addProperty("thread_id", threadId)
            })
        }
        sendMessage(message)
    }

    /**
     * Unsubscribe from chat thread
     */
    fun unsubscribeFromThread(threadId: String) {
        val message = JsonObject().apply {
            addProperty("type", "unsubscribe")
            add("data", JsonObject().apply {
                addProperty("thread_id", threadId)
            })
        }
        sendMessage(message)
    }

    /**
     * Send typing indicator
     */
    fun sendTypingStart(threadId: String) {
        val message = JsonObject().apply {
            addProperty("type", "typing_start")
            add("data", JsonObject().apply {
                addProperty("thread_id", threadId)
            })
        }
        sendMessage(message)
    }

    /**
     * Stop typing indicator
     */
    fun sendTypingStop(threadId: String) {
        val message = JsonObject().apply {
            addProperty("type", "typing_stop")
            add("data", JsonObject().apply {
                addProperty("thread_id", threadId)
            })
        }
        sendMessage(message)
    }

    private fun sendMessage(message: JsonObject) {
        val json = gson.toJson(message)
        webSocket?.send(json) ?: Log.w(TAG, "Cannot send message, not connected")
    }

    private val webSocketListener = object : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) {
            Log.d(TAG, "WebSocket opened")
            _connectionState.value = ConnectionState.Connected
            reconnectAttempts = 0 // Reset on successful connection
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            Log.d(TAG, "WebSocket message received: $text")
            coroutineScope.launch {
                handleMessage(text)
            }
        }

        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
            Log.d(TAG, "WebSocket closing: $code - $reason")
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            Log.d(TAG, "WebSocket closed: $code - $reason")
            _connectionState.value = ConnectionState.Disconnected
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            Log.e(TAG, "WebSocket failure: ${t.message}", t)
            _connectionState.value = ConnectionState.Reconnecting(reconnectAttempts + 1)
            scheduleReconnect()
        }
    }

    private fun handleMessage(text: String) {
        try {
            val json = gson.fromJson(text, JsonObject::class.java)
            val type = json.get("type")?.asString ?: return
            val data = json.getAsJsonObject("data") ?: JsonObject()

            when (type) {
                "connection_ack" -> {
                    val userId = data.get("user_id")?.asString ?: ""
                    val connectedAt = data.get("connected_at")?.asString ?: ""
                    _events.value = WebSocketEventWrapper.Event(WebSocketEvent.ConnectionAck(userId, connectedAt))
                }

                "new_message" -> {
                    val message = data.getAsJsonObject("message") ?: JsonObject()
                    val threadId = data.get("thread_id")?.asString ?: ""
                    _events.value = WebSocketEventWrapper.Event(WebSocketEvent.NewMessage(message, threadId))
                }

                "message_read" -> {
                    val threadId = data.get("thread_id")?.asString ?: ""
                    val userId = data.get("user_id")?.asString ?: ""
                    val readUntil = data.get("read_until")?.asString ?: ""
                    _events.value = WebSocketEventWrapper.Event(WebSocketEvent.MessageRead(threadId, userId, readUntil))
                }

                "typing" -> {
                    val threadId = data.get("thread_id")?.asString ?: ""
                    val userId = data.get("user_id")?.asString ?: ""
                    val isTyping = data.get("is_typing")?.asBoolean ?: false
                    _events.value = WebSocketEventWrapper.Event(WebSocketEvent.TypingIndicator(threadId, userId, isTyping))
                }

                else -> {
                    Log.w(TAG, "Unknown event type: $type")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing WebSocket message: ${e.message}", e)
            _events.value = WebSocketEventWrapper.Event(WebSocketEvent.Error("Failed to parse message: ${e.message}"))
        }
    }

    /**
     * Schedule reconnection with exponential backoff
     *
     * FR-004b: Reconnection logic with exponential backoff (1s, 2s, 4s intervals, max 30s, max 5 attempts)
     * After 5 failed attempts, show error: "Connection failed. Tap to retry."
     *
     * Enhanced with network awareness: checks network state before reconnecting
     */
    private fun scheduleReconnect() {
        if (!shouldReconnect) {
            Log.d(TAG, "Reconnection disabled, not scheduling retry")
            return
        }

        if (reconnectAttempts >= MAX_RECONNECT_ATTEMPTS) {
            Log.e(TAG, "Max reconnect attempts ($MAX_RECONNECT_ATTEMPTS) reached")
            _connectionState.value = ConnectionState.Failed("Connection failed. Tap to retry.")
            return
        }

        reconnectAttempts++
        val delayMs = calculateBackoffDelay(reconnectAttempts)

        Log.d(TAG, "Scheduling reconnect attempt $reconnectAttempts in ${delayMs}ms")

        coroutineScope.launch {
            delay(delayMs)

            // Verify we still want to reconnect and have network
            if (!shouldReconnect) {
                Log.d(TAG, "Reconnection cancelled during delay")
                return@launch
            }

            if (!networkMonitor.isOnline) {
                Log.w(TAG, "Network unavailable during reconnect attempt, will retry when network available")
                _connectionState.value = ConnectionState.Disconnected
                return@launch
            }

            if (_connectionState.value is ConnectionState.Reconnecting) {
                lastToken?.let { token ->
                    connect(token, lastThreadId)
                }
            }
        }
    }

    /**
     * Calculate exponential backoff delay
     *
     * Formula: min(BASE_DELAY * 2^(attempt-1), MAX_DELAY)
     * - Attempt 1: 1s
     * - Attempt 2: 2s
     * - Attempt 3: 4s
     * - Attempt 4: 8s
     * - Attempt 5: 16s (capped at 30s)
     */
    private fun calculateBackoffDelay(attempt: Int): Long {
        val exponentialDelay = BASE_RECONNECT_DELAY_MS * (2.0.pow(attempt - 1)).toLong()
        return min(exponentialDelay, MAX_RECONNECT_DELAY_MS)
    }

    /**
     * Manual retry after failure
     *
     * Called when user taps "Tap to retry" message (FR-004b)
     * Resets reconnection attempts and re-enables automatic reconnection
     */
    fun retryConnection() {
        if (_connectionState.value is ConnectionState.Failed) {
            Log.d(TAG, "Manual retry requested")
            reconnectAttempts = 0 // Reset attempts
            shouldReconnect = true // Re-enable automatic reconnection

            lastToken?.let { token ->
                connect(token, lastThreadId)
            } ?: run {
                Log.e(TAG, "Cannot retry: no stored credentials")
                _events.value = WebSocketEventWrapper.Event(WebSocketEvent.Error("Cannot retry: no stored credentials"))
            }
        }
    }

    /**
     * Clean up resources when WebSocketManager is destroyed
     * Call this method when the owning component (Activity/ViewModel) is destroyed
     */
    fun cleanup() {
        Log.d(TAG, "Cleaning up WebSocketManager")
        shouldReconnect = false
        disconnect()
    }

    /**
     * Clear all cached state during logout
     *
     * Clears all cached connection parameters to ensure fresh state on next login.
     * This is critical when user logs in with a different server URL.
     *
     * **Called by**: LogoutHelper during comprehensive logout cleanup
     *
     * **Clears**:
     * - currentUrl (cached WebSocket URL)
     * - lastToken (JWT token for reconnection)
     * - lastThreadId (thread ID for reconnection)
     * - shouldReconnect flag (prevents auto-reconnect)
     * - Connection state (sets to Disconnected)
     * - WebSocket instance (closes connection)
     */
    fun clearAllState() {
        Log.d(TAG, "Clearing all WebSocketManager state for logout")
        shouldReconnect = false
        webSocket?.close(1000, "Logout")
        webSocket = null
        _connectionState.value = ConnectionState.Disconnected
        reconnectAttempts = 0
        lastToken = null
        lastThreadId = null
        currentUrl = null
        _events.value = WebSocketEventWrapper.None
        Log.d(TAG, "WebSocketManager state cleared completely")
    }
}
