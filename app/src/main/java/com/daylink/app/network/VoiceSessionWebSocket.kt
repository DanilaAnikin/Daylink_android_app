/**
 * VoiceSessionWebSocket.kt - WebSocket client for real-time voice sessions
 *
 * Part of Feature 070: Voice Assistant Refactor implementing WebSocket connection
 * to the AI Gateway service. This class manages the bidirectional WebSocket
 * connection for real-time voice streaming and event handling.
 *
 * Architecture Layer: Network Layer - WebSocket Client
 * Dependencies: OkHttp WebSocket, Gson for JSON parsing
 *
 * Key Features:
 * - Real-time audio streaming (binary frames)
 * - JSON event handling (text frames)
 * - Connection lifecycle management
 * - Error handling with user-friendly messages
 * - Automatic reconnection with exponential backoff
 *
 * WebSocket Protocol:
 * - URL: wss://{ai-gateway}/v1/realtime/voice-session
 * - Auth: Authorization: Bearer {JWT_TOKEN}
 * - Send: {"type": "audio", "data": "<base64>"}
 * - Receive: Binary audio chunks + JSON events
 *
 * JSON Events:
 * - {"type": "transcript", "text": "...", "role": "user|assistant"}
 * - {"type": "user_speech_started"}
 * - {"type": "user_speech_stopped"}
 * - {"type": "assistant_speech_started"}
 * - {"type": "assistant_speech_done"}
 * - {"type": "error", "message": "...", "code": "..."}
 *
 * Reconnection Strategy:
 * - Exponential backoff: 1s, 2s, 4s, 8s, 16s, max 30s
 * - Maximum retry attempts: 5
 * - Automatic reconnection on unexpected disconnection
 * - Manual reconnection via reconnect() method
 *
 * @since 2025-12-20
 * @see VoiceSessionWebSocketFactory for WebSocket creation
 * @see VoiceSessionRepository for high-level session management
 */
package com.daylink.app.network

import android.util.Base64
import android.util.Log
import com.google.gson.Gson
import com.google.gson.JsonObject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * WebSocket client for real-time voice sessions with automatic reconnection
 *
 * This class provides a low-level WebSocket connection to the voice gateway API.
 * It handles connection lifecycle, message parsing, callback invocation, and
 * automatic reconnection with exponential backoff on unexpected disconnections.
 *
 * **Usage Example**:
 * ```kotlin
 * val ws = VoiceSessionWebSocket(
 *     okHttpClient = okHttpClient,
 *     token = jwtToken,
 *     baseUrl = "wss://backend.example.com",
 *     onConnected = { Log.d("Voice", "Connected") },
 *     onAudioReceived = { audioData -> player.play(audioData) },
 *     onTranscript = { text, role -> updateUI(text, role) },
 *     onUserSpeechStarted = { updateUI("User speaking") },
 *     onUserSpeechStopped = { updateUI("User stopped") },
 *     onAssistantSpeechStarted = { updateUI("Assistant speaking") },
 *     onAssistantSpeechDone = { updateUI("Assistant done") },
 *     onError = { error -> showError(error) },
 *     onReconnecting = { attempt, maxAttempts -> showReconnecting(attempt, maxAttempts) },
 *     onReconnectFailed = { showReconnectFailed() }
 * )
 * ws.connect()
 * ws.sendAudio(audioBytes)
 * ws.disconnect()
 * ```
 *
 * **Thread Safety**: All callbacks are invoked on OkHttp's background thread.
 * UI updates must use appropriate dispatching mechanisms (e.g., runOnUiThread, coroutines).
 *
 * **Reconnection**: The WebSocket will automatically attempt to reconnect on unexpected
 * disconnections (non-normal closures and failures). Use disconnect() for intentional
 * disconnection which will not trigger reconnection.
 *
 * @property okHttpClient OkHttp client for WebSocket connections
 * @property token JWT authentication token
 * @property baseUrl Base URL for backend (e.g., "https://backend.example.com")
 * @property onConnected Callback invoked when WebSocket connection is established
 * @property onAudioReceived Callback invoked when binary audio data is received
 * @property onTranscript Callback invoked when transcript event is received
 * @property onUserSpeechStarted Callback invoked when user starts speaking
 * @property onUserSpeechStopped Callback invoked when user stops speaking
 * @property onAssistantSpeechStarted Callback invoked when assistant starts speaking
 * @property onAssistantSpeechDone Callback invoked when assistant finishes speaking
 * @property onError Callback invoked on connection or protocol errors
 * @property onReconnecting Callback invoked when reconnection attempt starts (attempt, maxAttempts)
 * @property onReconnectFailed Callback invoked when all reconnection attempts have been exhausted
 */
class VoiceSessionWebSocket(
    private val okHttpClient: OkHttpClient,
    private val token: String,
    private val baseUrl: String,
    private val onConnected: () -> Unit,
    private val onAudioReceived: (ByteArray) -> Unit,
    private val onTranscript: (text: String, role: String) -> Unit,
    private val onUserSpeechStarted: () -> Unit,
    private val onUserSpeechStopped: () -> Unit,
    private val onAssistantSpeechStarted: () -> Unit,
    private val onAssistantSpeechDone: () -> Unit,
    private val onError: (Throwable) -> Unit,
    private val onReconnecting: ((attempt: Int, maxAttempts: Int) -> Unit)? = null,
    private val onReconnectFailed: (() -> Unit)? = null
) {
    companion object {
        private const val TAG = "VoiceSessionWebSocket"
        private const val NORMAL_CLOSURE_STATUS = 1000

        // Reconnection constants
        private const val MAX_RETRY_ATTEMPTS = 5
        private const val BASE_DELAY_MS = 1000L  // 1 second
        private const val MAX_DELAY_MS = 30000L  // 30 seconds

        // HTTP status codes
        private const val HTTP_UNAUTHORIZED = 401
    }

    private val gson = Gson()
    private var webSocket: WebSocket? = null

    // Reconnection state
    private val retryCount = AtomicInteger(0)
    private val isIntentionalDisconnect = AtomicBoolean(false)
    private val isReconnecting = AtomicBoolean(false)
    private var reconnectionJob: Job? = null
    private val coroutineScope = CoroutineScope(Dispatchers.IO)

    // Track connection state
    private val isConnected = AtomicBoolean(false)

    /**
     * Connect to voice session WebSocket
     *
     * Constructs WebSocket URL from base URL and initiates connection.
     * Adds JWT Bearer token to Authorization header.
     *
     * URL format:
     * - Base URL: https://ai-gateway.team.daylink.ai
     * - WebSocket URL: wss://ai-gateway.team.daylink.ai/v1/realtime/voice-session
     */
    fun connect() {
        // Reset state for new connection
        retryCount.set(0)
        isIntentionalDisconnect.set(false)
        isReconnecting.set(false)

        performConnect()
    }

    /**
     * Perform the actual WebSocket connection
     * Used internally for both initial connection and reconnection attempts
     */
    private fun performConnect() {
        // Convert HTTP/HTTPS to WS/WSS
        val wsUrl = baseUrl
            .replace("https://", "wss://")
            .replace("http://", "ws://")
            .trimEnd('/')

        val url = "$wsUrl/v1/realtime/voice-session"

        Log.d(TAG, "Connecting to voice session: $url")

        val request = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $token")
            .build()

        webSocket = okHttpClient.newWebSocket(request, webSocketListener)
    }

    /**
     * Disconnect from WebSocket
     *
     * Closes WebSocket connection with normal closure status.
     * This is an intentional disconnect and will NOT trigger reconnection.
     * Safe to call multiple times.
     */
    fun disconnect() {
        Log.d(TAG, "Disconnecting from voice session (intentional)")
        isIntentionalDisconnect.set(true)
        isConnected.set(false)

        // Cancel any pending reconnection
        reconnectionJob?.cancel()
        reconnectionJob = null

        webSocket?.close(NORMAL_CLOSURE_STATUS, "Client disconnect")
        webSocket = null
    }

    /**
     * Force reconnection
     *
     * Manually triggers a reconnection attempt. Resets the retry counter.
     * Useful when the user explicitly requests to reconnect.
     */
    fun reconnect() {
        Log.d(TAG, "Manual reconnection requested")

        // Cancel any pending reconnection
        reconnectionJob?.cancel()
        reconnectionJob = null

        // Close existing connection if any
        webSocket?.close(NORMAL_CLOSURE_STATUS, "Reconnecting")
        webSocket = null

        // Reset and connect
        retryCount.set(0)
        isIntentionalDisconnect.set(false)
        isReconnecting.set(false)
        isConnected.set(false)

        performConnect()
    }

    /**
     * Reset retry counter
     *
     * Resets the reconnection attempt counter to zero.
     * Call this when you want to allow fresh reconnection attempts.
     */
    fun resetRetryCount() {
        retryCount.set(0)
    }

    /**
     * Check if WebSocket is currently connected
     *
     * @return true if connected, false otherwise
     */
    fun isConnected(): Boolean = isConnected.get()

    /**
     * Check if currently attempting to reconnect
     *
     * @return true if reconnecting, false otherwise
     */
    fun isReconnecting(): Boolean = isReconnecting.get()

    /**
     * Get current retry attempt number
     *
     * @return current retry attempt (0 = no retries yet)
     */
    fun getRetryCount(): Int = retryCount.get()

    /**
     * Calculate exponential backoff delay for reconnection
     *
     * Uses exponential backoff: 1s, 2s, 4s, 8s, 16s, capped at 30s
     *
     * @param attempt Current retry attempt (0-indexed)
     * @return Delay in milliseconds before next reconnection attempt
     */
    private fun calculateBackoffDelay(attempt: Int): Long {
        val delay = BASE_DELAY_MS * (1L shl attempt.coerceAtMost(5))
        return delay.coerceAtMost(MAX_DELAY_MS)
    }

    /**
     * Attempt reconnection with exponential backoff
     *
     * Called automatically on unexpected disconnection.
     * Will not attempt if disconnection was intentional or max retries exceeded.
     */
    private fun attemptReconnection() {
        if (isIntentionalDisconnect.get()) {
            Log.d(TAG, "Skipping reconnection - intentional disconnect")
            return
        }

        val currentAttempt = retryCount.get()
        if (currentAttempt >= MAX_RETRY_ATTEMPTS) {
            Log.w(TAG, "Max reconnection attempts ($MAX_RETRY_ATTEMPTS) exceeded")
            isReconnecting.set(false)
            onReconnectFailed?.invoke()
            onError(VoiceSessionException(
                "Unable to reconnect after $MAX_RETRY_ATTEMPTS attempts. Please check your connection and try again.",
                "RECONNECT_FAILED"
            ))
            return
        }

        isReconnecting.set(true)
        val delay = calculateBackoffDelay(currentAttempt)

        Log.d(TAG, "Scheduling reconnection attempt ${currentAttempt + 1}/$MAX_RETRY_ATTEMPTS in ${delay}ms")

        // Notify about reconnection attempt
        onReconnecting?.invoke(currentAttempt + 1, MAX_RETRY_ATTEMPTS)

        reconnectionJob = coroutineScope.launch {
            delay(delay)

            if (!isIntentionalDisconnect.get()) {
                retryCount.incrementAndGet()
                Log.d(TAG, "Attempting reconnection ${retryCount.get()}/$MAX_RETRY_ATTEMPTS")
                performConnect()
            }
        }
    }

    /**
     * Send audio data to server
     *
     * Encodes audio bytes as base64 and sends as JSON message:
     * {"type": "audio", "data": "<base64-encoded-audio>"}
     *
     * @param audioData Raw audio bytes (PCM 16-bit, 24kHz mono)
     * @return true if audio was sent successfully, false otherwise
     */
    fun sendAudio(audioData: ByteArray): Boolean {
        if (!isConnected.get()) {
            Log.w(TAG, "Cannot send audio: WebSocket not connected")
            return false
        }

        return try {
            val base64Audio = Base64.encodeToString(audioData, Base64.NO_WRAP)
            val message = JsonObject().apply {
                addProperty("type", "audio")
                addProperty("data", base64Audio)
            }
            val json = gson.toJson(message)
            val sent = webSocket?.send(json) ?: false
            if (!sent) {
                Log.w(TAG, "Failed to send audio: WebSocket send returned false")
            }
            sent
        } catch (e: Exception) {
            Log.e(TAG, "Error sending audio", e)
            onError(e)
            false
        }
    }

    /**
     * WebSocket listener for connection events and messages
     */
    private val webSocketListener = object : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) {
            Log.d(TAG, "WebSocket opened")
            isConnected.set(true)
            isReconnecting.set(false)
            retryCount.set(0)  // Reset retry count on successful connection
            onConnected()
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            Log.d(TAG, "WebSocket text message: $text")
            handleJsonMessage(text)
        }

        override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
            Log.d(TAG, "WebSocket binary message: ${bytes.size} bytes")
            onAudioReceived(bytes.toByteArray())
        }

        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
            Log.d(TAG, "WebSocket closing: $code - $reason")
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            Log.d(TAG, "WebSocket closed: $code - $reason")
            isConnected.set(false)
            this@VoiceSessionWebSocket.webSocket = null

            // Only attempt reconnection if not a normal closure and not intentional
            if (code != NORMAL_CLOSURE_STATUS && !isIntentionalDisconnect.get()) {
                Log.d(TAG, "Unexpected closure, attempting reconnection")
                attemptReconnection()
            }
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            Log.e(TAG, "WebSocket failure: ${t.message}", t)
            isConnected.set(false)
            this@VoiceSessionWebSocket.webSocket = null

            // Check for authentication errors
            val responseCode = response?.code
            if (responseCode == HTTP_UNAUTHORIZED) {
                Log.e(TAG, "Authentication failed (401) - not attempting reconnection")
                isIntentionalDisconnect.set(true)  // Prevent reconnection for auth errors
                onError(VoiceSessionException(
                    "Your session has expired. Please sign in again.",
                    "AUTH_REQUIRED"
                ))
                return
            }

            // For other failures, attempt reconnection
            if (!isIntentionalDisconnect.get()) {
                Log.d(TAG, "Connection failure, attempting reconnection")
                // Notify about the error but don't stop reconnection attempts
                onError(VoiceSessionException(
                    getUserFriendlyErrorMessage(t),
                    "CONNECTION_ERROR"
                ))
                attemptReconnection()
            } else {
                onError(t)
            }
        }
    }

    /**
     * Convert technical error to user-friendly message
     *
     * @param throwable The original error
     * @return User-friendly error message
     */
    private fun getUserFriendlyErrorMessage(throwable: Throwable): String {
        val message = throwable.message?.lowercase() ?: ""

        return when {
            message.contains("timeout") ->
                "Connection timed out. Attempting to reconnect..."
            message.contains("unreachable") || message.contains("no route") ->
                "Server is unreachable. Please check your internet connection."
            message.contains("refused") ->
                "Connection refused. The server may be temporarily unavailable."
            message.contains("ssl") || message.contains("certificate") ->
                "Secure connection failed. Please try again later."
            message.contains("network") || message.contains("internet") ->
                "Network error. Please check your internet connection."
            message.contains("eof") || message.contains("closed") ->
                "Connection was interrupted. Attempting to reconnect..."
            else ->
                "Connection error. Attempting to reconnect..."
        }
    }

    /**
     * Handle JSON message from server
     *
     * Parses JSON event and invokes appropriate callback based on event type.
     *
     * Supported event types:
     * - transcript: {"type": "transcript", "text": "...", "role": "user|assistant"}
     * - user_speech_started: {"type": "user_speech_started"}
     * - user_speech_stopped: {"type": "user_speech_stopped"}
     * - assistant_speech_started: {"type": "assistant_speech_started"}
     * - assistant_speech_done: {"type": "assistant_speech_done"}
     * - error: {"type": "error", "message": "...", "code": "..."}
     */
    private fun handleJsonMessage(text: String) {
        try {
            val json = gson.fromJson(text, JsonObject::class.java)
            val type = json.get("type")?.asString

            when (type) {
                "transcript" -> {
                    val transcriptText = json.get("text")?.asString ?: ""
                    val role = json.get("role")?.asString ?: "unknown"
                    onTranscript(transcriptText, role)
                }

                "user_speech_started" -> {
                    onUserSpeechStarted()
                }

                "user_speech_stopped" -> {
                    onUserSpeechStopped()
                }

                "assistant_speech_started" -> {
                    onAssistantSpeechStarted()
                }

                "assistant_speech_done" -> {
                    onAssistantSpeechDone()
                }

                "error" -> {
                    val message = json.get("message")?.asString ?: "Unknown error"
                    val code = json.get("code")?.asString

                    // Check for auth errors from server
                    if (code == "AUTH_REQUIRED" || code == "TOKEN_EXPIRED" || code == "UNAUTHORIZED") {
                        isIntentionalDisconnect.set(true)  // Prevent reconnection
                        onError(VoiceSessionException(
                            "Your session has expired. Please sign in again.",
                            "AUTH_REQUIRED"
                        ))
                    } else {
                        val error = VoiceSessionException(message, code)
                        onError(error)
                    }
                }

                else -> {
                    Log.w(TAG, "Unknown event type: $type")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing JSON message: $text", e)
            onError(e)
        }
    }
}

/**
 * Exception for voice session errors
 *
 * @property message Error message from server
 * @property code Optional error code for debugging
 */
class VoiceSessionException(
    message: String,
    val code: String? = null
) : Exception("Voice session error ($code): $message")
