/**
 * VoiceSessionState.kt - Voice session connection and activity states
 *
 * Part of Feature 070: Voice Assistant Refactor implementing real-time voice session states
 * for the new backend voice gateway API. This sealed class hierarchy provides type-safe
 * state management for voice session lifecycle, connection status, and user/assistant activity.
 *
 * Architecture Layer: Data Layer - Repository Pattern
 * Dependencies: None (pure Kotlin sealed class)
 *
 * Key Features:
 * - Connection states: Disconnected, Connecting, Connected, Error
 * - Speaking states: UserSpeaking, AssistantSpeaking
 * - Transcript tracking: conversation history with role attribution
 *
 * @since 2025-12-20
 * @see VoiceSessionRepository for session management
 * @see VoiceSessionWebSocket for WebSocket connection
 */
package com.daylink.app.data.repository

/**
 * Voice session state hierarchy
 *
 * This sealed class provides a type-safe representation of all possible states
 * a voice session can be in during its lifecycle.
 *
 * **State Transitions**:
 * 1. Disconnected → Connecting (user initiates session)
 * 2. Connecting → Connected (WebSocket handshake succeeds)
 * 3. Connected → UserSpeaking (user starts talking)
 * 4. UserSpeaking → Connected (user stops talking)
 * 5. Connected → AssistantSpeaking (assistant starts responding)
 * 6. AssistantSpeaking → Connected (assistant finishes)
 * 7. Any → Error (connection or protocol error)
 * 8. Any → Disconnected (user ends session)
 * 9. Connected/UserSpeaking/AssistantSpeaking → Reconnecting (unexpected disconnection)
 * 10. Reconnecting → Connected (reconnection succeeds)
 * 11. Reconnecting → Error (max retries exceeded or auth failure)
 *
 * **Thread Safety**: This is a pure data class with no mutable state.
 * Safe to use across coroutines and threads.
 */
sealed class VoiceSessionState {
    /**
     * Session is disconnected, no WebSocket connection
     */
    object Disconnected : VoiceSessionState()

    /**
     * Session is connecting to WebSocket server
     * UI should show connecting indicator
     */
    object Connecting : VoiceSessionState()

    /**
     * Session is connected and ready
     * User can start speaking
     */
    object Connected : VoiceSessionState()

    /**
     * User is currently speaking
     * Microphone is active, audio is being sent to server
     */
    object UserSpeaking : VoiceSessionState()

    /**
     * Assistant is currently speaking
     * Audio is being received and played from server
     */
    object AssistantSpeaking : VoiceSessionState()

    /**
     * Session is attempting to reconnect after unexpected disconnection
     * UI should show reconnecting indicator with attempt info
     *
     * @property attempt Current reconnection attempt number (1-based)
     * @property maxAttempts Maximum number of reconnection attempts
     * @property message Optional user-friendly message about reconnection status
     */
    data class Reconnecting(
        val attempt: Int,
        val maxAttempts: Int,
        val message: String = "Reconnecting..."
    ) : VoiceSessionState() {
        /**
         * Get formatted display message for UI
         */
        fun getDisplayMessage(): String = "Reconnecting ($attempt/$maxAttempts)..."
    }

    /**
     * Session encountered an error
     *
     * @property message User-friendly error message
     * @property code Optional error code for debugging
     */
    data class Error(val message: String, val code: String? = null) : VoiceSessionState() {
        /**
         * Check if this error requires re-authentication
         */
        fun isAuthError(): Boolean = code == "AUTH_REQUIRED" || code == "TOKEN_EXPIRED" || code == "UNAUTHORIZED"

        /**
         * Check if this error was due to reconnection failure
         */
        fun isReconnectFailure(): Boolean = code == "RECONNECT_FAILED"
    }

    /**
     * Check if the session is in an active/connected state
     * @return true if connected, user speaking, assistant speaking, or reconnecting
     */
    fun isActive(): Boolean = when (this) {
        is Connected, is UserSpeaking, is AssistantSpeaking, is Reconnecting -> true
        is Disconnected, is Connecting, is Error -> false
    }

    /**
     * Check if the session can send audio
     * @return true only if fully connected (not reconnecting)
     */
    fun canSendAudio(): Boolean = when (this) {
        is Connected, is UserSpeaking -> true
        else -> false
    }
}

/**
 * Voice session transcript entry
 *
 * Represents a single turn in the conversation with role attribution.
 * Used for displaying conversation history in the UI.
 *
 * @property text The transcript text content
 * @property role The speaker role: "user" or "assistant"
 * @property timestamp Milliseconds since epoch when transcript was created
 */
data class VoiceSessionTranscript(
    val text: String,
    val role: String, // "user" or "assistant"
    val timestamp: Long = System.currentTimeMillis()
)
