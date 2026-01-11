/**
 * VoiceSessionRepository.kt - Voice session management abstraction layer
 *
 * Part of Feature 070: Voice Assistant Refactor implementing the Repository Pattern
 * for real-time voice session management. This interface defines the contract for
 * coordinating WebSocket connections, audio recording, audio playback, and session state.
 *
 * Architecture Layer: Data Layer - Repository Pattern
 * Dependencies: VoiceSessionWebSocket, AudioRecorder, AudioPlayer (to be implemented)
 *
 * Key Features:
 * - Session lifecycle management (start, stop)
 * - Real-time state updates via callbacks
 * - Transcript tracking
 * - Speaking state monitoring (user and assistant)
 * - Error handling with user-friendly messages
 *
 * **Session Lifecycle**:
 * 1. startSession() → Connecting
 * 2. WebSocket connects → Connected
 * 3. User speaks → UserSpeaking → Audio sent to server
 * 4. User stops → Connected → Server processes
 * 5. Assistant responds → AssistantSpeaking → Audio received and played
 * 6. Assistant finishes → Connected
 * 7. stopSession() → Disconnected
 *
 * **Thread Safety**: All callbacks are invoked on the main thread (UI-safe).
 * Suspend functions can be called from any coroutine context.
 *
 * @since 2025-12-20
 * @see VoiceSessionRepositoryImpl for concrete implementation
 * @see VoiceSessionWebSocket for WebSocket connection
 * @see VoiceSessionState for state definitions
 */
package com.daylink.app.data.repository

/**
 * Repository interface for voice session management
 *
 * This interface provides a high-level API for managing real-time voice sessions
 * with the backend voice gateway. It coordinates WebSocket connections, audio I/O,
 * and state management.
 *
 * **Implementation Requirements**:
 * - All callbacks must be invoked on the main thread
 * - State transitions must be atomic and ordered
 * - Audio data must be buffered and streamed in real-time
 * - Errors must be caught and reported via onError callback
 * - Automatic reconnection with exponential backoff on unexpected disconnections
 *
 * **Usage Example**:
 * ```kotlin
 * val repository: VoiceSessionRepository = VoiceSessionRepositoryImpl(...)
 *
 * repository.startSession(
 *     onStateChange = { state ->
 *         when (state) {
 *             is VoiceSessionState.Connecting -> showConnecting()
 *             is VoiceSessionState.Connected -> showReady()
 *             is VoiceSessionState.UserSpeaking -> showUserSpeaking()
 *             is VoiceSessionState.AssistantSpeaking -> showAssistantSpeaking()
 *             is VoiceSessionState.Reconnecting -> showReconnecting(state.attempt, state.maxAttempts)
 *             is VoiceSessionState.Error -> showError(state.message)
 *             is VoiceSessionState.Disconnected -> showDisconnected()
 *         }
 *     },
 *     onTranscript = { text, role ->
 *         addToConversationHistory(text, role)
 *     },
 *     onUserSpeakingChange = { isSpeaking ->
 *         updateMicIcon(isSpeaking)
 *     },
 *     onAssistantSpeakingChange = { isSpeaking ->
 *         updateSpeakerIcon(isSpeaking)
 *     },
 *     onError = { error ->
 *         showErrorDialog(error.message)
 *     }
 * )
 *
 * // Later, when user wants to end session
 * repository.stopSession()
 *
 * // To manually reconnect after an error
 * repository.reconnectSession()
 * ```
 */
interface VoiceSessionRepository {

    /**
     * Start a new voice session
     *
     * Initiates WebSocket connection, starts audio recording (when user speaks),
     * and sets up audio playback (for assistant responses).
     *
     * This method performs the following operations:
     * 1. Validates authentication token (checks expiration)
     * 2. Connects to WebSocket server
     * 3. Initializes audio recorder (ready to start on user input)
     * 4. Initializes audio player (ready to play assistant audio)
     * 5. Emits state updates via onStateChange callback
     *
     * **State Flow**:
     * - Immediately: onStateChange(Connecting)
     * - On success: onStateChange(Connected)
     * - On reconnection: onStateChange(Reconnecting)
     * - On error: onStateChange(Error), then onError()
     *
     * **Thread Safety**: Can be called from any coroutine context.
     * All callbacks are dispatched to main thread.
     *
     * @param onStateChange Callback for session state changes
     * @param onTranscript Callback for transcript updates (text, role)
     * @param onUserSpeakingChange Callback for user speaking state (true = speaking)
     * @param onAssistantSpeakingChange Callback for assistant speaking state (true = speaking)
     * @param onError Callback for errors (connection, audio, protocol)
     */
    suspend fun startSession(
        onStateChange: (VoiceSessionState) -> Unit,
        onTranscript: (text: String, role: String) -> Unit,
        onUserSpeakingChange: (Boolean) -> Unit,
        onAssistantSpeakingChange: (Boolean) -> Unit,
        onError: (Throwable) -> Unit
    )

    /**
     * Stop the current voice session
     *
     * Gracefully terminates the session by:
     * 1. Stopping audio recording (if active)
     * 2. Stopping audio playback (if active)
     * 3. Closing WebSocket connection (intentional - no reconnection)
     * 4. Emitting final state update: onStateChange(Disconnected)
     *
     * Safe to call multiple times. Idempotent if no session is active.
     *
     * **Thread Safety**: Can be called from any coroutine context.
     */
    suspend fun stopSession()

    /**
     * Reconnect the voice session
     *
     * Manually triggers a reconnection attempt. Useful when:
     * - User explicitly requests reconnection after an error
     * - Automatic reconnection has been exhausted and user wants to try again
     *
     * This method:
     * 1. Validates authentication token
     * 2. Resets the retry counter
     * 3. Triggers a fresh connection attempt
     * 4. Updates state to Connecting
     *
     * If token is invalid, emits AUTH_REQUIRED error state.
     *
     * **Thread Safety**: Can be called from any coroutine context.
     */
    suspend fun reconnectSession()

    /**
     * Check if a session is currently active
     *
     * @return true if session is active (Connected, UserSpeaking, AssistantSpeaking, or Reconnecting)
     */
    fun isSessionActive(): Boolean

    /**
     * Get current session state
     *
     * @return The current VoiceSessionState
     */
    fun getCurrentState(): VoiceSessionState
}
