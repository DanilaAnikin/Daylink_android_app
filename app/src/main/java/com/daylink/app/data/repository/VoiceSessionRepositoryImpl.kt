/**
 * VoiceSessionRepositoryImpl.kt - Concrete implementation of voice session management
 *
 * Part of Feature 070: Voice Assistant Refactor implementing the Repository Pattern
 * for real-time voice session coordination. This class manages WebSocket connections,
 * audio recording, audio playback, and state synchronization.
 *
 * Architecture Layer: Data Layer - Repository Pattern Implementation
 * Dependencies:
 * - VoiceSessionWebSocketFactory for WebSocket creation
 * - OidcTokenStorage for JWT authentication
 * - Coroutines for async operations and main thread dispatching
 * - AudioRecorder for capturing user audio (PCM 16-bit @ 24kHz)
 * - AudioPlayer for playing assistant audio (PCM 16-bit @ 24kHz)
 *
 * Key Features:
 * - WebSocket lifecycle management
 * - Real-time state synchronization
 * - Main thread callback dispatching
 * - Error handling and recovery
 * - Automatic reconnection with exponential backoff
 * - Token expiration handling
 * - Resource cleanup on session end
 *
 * **State Management**:
 * - currentState: Atomic state updates
 * - Callbacks: Always dispatched to main thread via Dispatchers.Main
 * - Thread-safe: All public methods are coroutine-based or synchronized
 *
 * @since 2025-12-20
 * @see VoiceSessionRepository for interface contract
 * @see VoiceSessionWebSocket for WebSocket connection
 * @see VoiceSessionWebSocketFactory for WebSocket creation
 */
package com.daylink.app.data.repository

import android.content.Context
import android.util.Log
import com.daylink.app.audio.player.AudioPlayer
import com.daylink.app.audio.player.AudioPlayerFactory
import com.daylink.app.audio.recorder.AudioRecorder
import com.daylink.app.audio.recorder.AudioRecorderFactory
import com.daylink.app.auth.oidc.OidcTokenStorage
import com.daylink.app.network.VoiceSessionException
import com.daylink.app.network.VoiceSessionWebSocket
import com.daylink.app.network.VoiceSessionWebSocketFactory
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Repository implementation for voice session management
 *
 * This implementation coordinates WebSocket connections with audio I/O
 * for real-time voice assistant sessions. It manages the full session lifecycle
 * from connection to disconnection, including automatic reconnection handling.
 *
 * **Architecture**:
 * ```
 * VoiceSessionRepositoryImpl
 *   ├── VoiceSessionWebSocket (connection with reconnection)
 *   ├── AudioRecorder (captures user audio, sends to WebSocket)
 *   └── AudioPlayer (plays assistant audio from WebSocket)
 * ```
 *
 * **State Synchronization**:
 * - WebSocket events trigger state changes
 * - State changes trigger UI callbacks (on main thread)
 * - Audio I/O is coordinated based on state
 * - Reconnection states are properly propagated to UI
 *
 * **Thread Model**:
 * - WebSocket callbacks: OkHttp background thread
 * - State updates: Synchronized, then dispatched to main thread
 * - Audio recording: Background thread (AudioRecord)
 * - Audio playback: Background thread (AudioTrack)
 * - UI callbacks: Main thread (Dispatchers.Main)
 *
 * **Error Handling**:
 * - Token expiration: Triggers AUTH_REQUIRED error
 * - Connection failures: Automatic reconnection with exponential backoff
 * - Max retries exceeded: RECONNECT_FAILED error state
 *
 * **Usage Example**:
 * ```kotlin
 * @Inject lateinit var repository: VoiceSessionRepository
 *
 * viewModelScope.launch {
 *     repository.startSession(
 *         onStateChange = { state -> _uiState.value = state },
 *         onTranscript = { text, role -> _transcripts.add(text, role) },
 *         onUserSpeakingChange = { speaking -> _userSpeaking.value = speaking },
 *         onAssistantSpeakingChange = { speaking -> _assistantSpeaking.value = speaking },
 *         onError = { error -> _errorMessage.value = error.message }
 *     )
 * }
 * ```
 *
 * @property webSocketFactory Factory for creating VoiceSessionWebSocket instances
 * @property tokenStorage Storage for OIDC authentication tokens
 * @constructor Creates repository with injected dependencies via Hilt
 */
@Singleton
class VoiceSessionRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val webSocketFactory: VoiceSessionWebSocketFactory,
    private val tokenStorage: OidcTokenStorage
) : VoiceSessionRepository {

    companion object {
        private const val TAG = "VoiceSessionRepositoryImpl"

        // Token expiration buffer - refresh if token expires within this time
        private const val TOKEN_EXPIRY_BUFFER_MS = 60_000L // 1 minute

        // Note: Previously had MIN_INTERRUPTION_DURATION_MS = 400L for delayed interruption,
        // but this was removed in favor of immediate stop. The server handles response
        // cancellation, so there's no benefit to delaying the audio stop on the client.
    }

    /**
     * Repository-scoped CoroutineScope for dispatching callbacks to main thread.
     * Uses SupervisorJob to prevent child coroutine failures from cancelling the scope.
     * Since this repository is a Singleton, the scope lives for the app's lifetime.
     */
    private val repositoryScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    // WebSocket connection
    private var webSocket: VoiceSessionWebSocket? = null

    // Current session state
    @Volatile
    private var currentState: VoiceSessionState = VoiceSessionState.Disconnected

    // Session callbacks (stored for internal state updates)
    private var onStateChange: ((VoiceSessionState) -> Unit)? = null
    private var onTranscript: ((String, String) -> Unit)? = null
    private var onUserSpeakingChange: ((Boolean) -> Unit)? = null
    private var onAssistantSpeakingChange: ((Boolean) -> Unit)? = null
    private var onError: ((Throwable) -> Unit)? = null

    // Audio components
    private var audioRecorder: AudioRecorder? = null
    private var audioPlayer: AudioPlayer? = null

    // Interruption handling state
    // Track if user is currently in a speaking state (from server VAD perspective)
    @Volatile
    private var isUserSpeaking: Boolean = false

    // Job for delayed interruption - allows cancellation if user speech was just noise
    private var pendingInterruptionJob: Job? = null

    // Track whether we were speaking when user started (to detect interruption scenario)
    @Volatile
    private var wasAssistantSpeakingWhenUserStarted: Boolean = false

    // Track the time when the last audio chunk was received
    // Used to wait for audio chunks to settle before finishing playback
    @Volatile
    private var lastAudioChunkTime: Long = 0L

    /**
     * Start a new voice session
     *
     * Performs the following steps:
     * 1. Validates authentication token (checks expiration)
     * 2. Updates state to Connecting
     * 3. Creates WebSocket connection with reconnection support
     * 4. Initializes audio components (when implemented)
     * 5. Connects to server
     *
     * All callbacks are dispatched to the main thread for UI safety.
     *
     * **Token Handling**:
     * - Checks if token is expired or about to expire
     * - Returns AUTH_REQUIRED error if token is invalid
     * - Token refresh should be handled by the caller before starting session
     */
    override suspend fun startSession(
        onStateChange: (VoiceSessionState) -> Unit,
        onTranscript: (String, String) -> Unit,
        onUserSpeakingChange: (Boolean) -> Unit,
        onAssistantSpeakingChange: (Boolean) -> Unit,
        onError: (Throwable) -> Unit
    ) {
        Log.d(TAG, "Starting voice session")

        // Store callbacks
        this.onStateChange = onStateChange
        this.onTranscript = onTranscript
        this.onUserSpeakingChange = onUserSpeakingChange
        this.onAssistantSpeakingChange = onAssistantSpeakingChange
        this.onError = onError

        // Validate authentication with expiration check
        val tokenValidationResult = validateAndGetToken()
        if (tokenValidationResult.isFailure) {
            val error = tokenValidationResult.exceptionOrNull() ?: Exception("Unknown authentication error")
            Log.e(TAG, "Token validation failed: ${error.message}")

            val errorState = when {
                error.message?.contains("AUTH_REQUIRED") == true ->
                    VoiceSessionState.Error("Your session has expired. Please sign in again.", "AUTH_REQUIRED")
                error.message?.contains("expired") == true ->
                    VoiceSessionState.Error("Your session has expired. Please sign in again.", "AUTH_REQUIRED")
                else ->
                    VoiceSessionState.Error(error.message ?: "Authentication error", "AUTH_ERROR")
            }

            updateState(errorState)
            withContext(Dispatchers.Main) {
                onError(error)
            }
            return
        }

        val token = tokenValidationResult.getOrNull()!!

        // Update state to connecting
        updateState(VoiceSessionState.Connecting)

        try {
            // Create WebSocket with callbacks including reconnection handlers
            // Note: Audio components (AudioRecorder and AudioPlayer) are initialized
            // in the onConnected callback. AudioRecorder must be created first because
            // AudioRecord auto-generates its session ID, which is then passed to
            // AudioPlayer/AudioTrack for proper AEC (Acoustic Echo Cancellation).
            webSocket = webSocketFactory.create(
                token = token,
                onConnected = {
                    Log.d(TAG, "WebSocket connected")

                    try {
                        // STEP 1: Create AudioRecorder FIRST (gets auto-generated session ID)
                        // AudioRecord cannot have its session ID set externally - it auto-generates one.
                        // We must create AudioRecorder first, then pass its session ID to AudioPlayer.
                        audioRecorder = AudioRecorderFactory.create(
                            context = context,
                            onAudioData = { data ->
                                webSocket?.sendAudio(data)
                            },
                            onError = { error ->
                                Log.e(TAG, "AudioRecorder error", error)
                                dispatchError(error)
                            },
                            onAudioFocusLost = {
                                Log.w(TAG, "AudioRecorder lost audio focus")
                            }
                        )

                        // STEP 2: Get the session ID from AudioRecorder for AEC
                        val sharedSessionId = audioRecorder?.getAudioSessionId() ?: 0
                        Log.d(TAG, "AudioRecorder session ID for AEC: $sharedSessionId")

                        // STEP 3: Create AudioPlayer with the SAME session ID
                        // This enables AEC - AudioTrack knows to coordinate with this AudioRecord
                        audioPlayer = AudioPlayerFactory.create(
                            context = context,
                            audioSessionId = sharedSessionId,
                            onAudioFocusLost = {
                                Log.w(TAG, "AudioPlayer lost audio focus")
                            }
                        )
                        Log.d(TAG, "AudioPlayer created with shared session ID: $sharedSessionId")

                        // STEP 4: Start recording
                        audioRecorder?.startRecording()

                        // Log AEC status
                        val aecEnabled = audioRecorder?.isAecEnabled() ?: false
                        Log.d(TAG, "AEC enabled: $aecEnabled, shared session ID: $sharedSessionId")

                        updateState(VoiceSessionState.Connected)

                    } catch (e: SecurityException) {
                        Log.e(TAG, "Missing RECORD_AUDIO permission", e)
                        dispatchError(e)
                    } catch (e: Exception) {
                        Log.e(TAG, "Failed to initialize audio components", e)
                        dispatchError(e)
                    }
                },
                onAudioReceived = { audioData ->
                    lastAudioChunkTime = System.currentTimeMillis()
                    Log.d(TAG, "Audio received: ${audioData.size} bytes")
                    audioPlayer?.play(audioData)
                },
                onTranscript = { text, role ->
                    Log.d(TAG, "Transcript received: role=$role, text=$text")
                    dispatchTranscript(text, role)
                },
                onUserSpeechStarted = {
                    Log.d(TAG, "User speech started")
                    isUserSpeaking = true

                    // Check if assistant is currently speaking - this is an interruption
                    val assistantWasSpeaking = currentState == VoiceSessionState.AssistantSpeaking
                    wasAssistantSpeakingWhenUserStarted = assistantWasSpeaking

                    // IMMEDIATE stop: When user starts speaking while assistant is playing,
                    // stop playback immediately. The server will cancel the current response
                    // and start a new one, so continuing old audio serves no purpose.
                    // This ensures the new response audio starts fresh without mixing
                    // old and new audio chunks.
                    //
                    // With shared audio session ID and AEC enabled, recording continues
                    // during assistant speech (true barge-in support). The user can
                    // interrupt at any time and their speech will be detected.
                    if (assistantWasSpeaking) {
                        Log.d(TAG, "User interrupted assistant - stopping audio immediately")
                        audioPlayer?.stop()
                    }

                    // Cancel any pending interruption job from previous logic
                    pendingInterruptionJob?.cancel()
                    pendingInterruptionJob = null

                    updateState(VoiceSessionState.UserSpeaking)
                    dispatchUserSpeakingChange(true)
                },
                onUserSpeechStopped = {
                    Log.d(TAG, "User speech stopped")
                    isUserSpeaking = false

                    // No need to cancel pending interruption - we stop immediately now
                    // when user starts speaking (in onUserSpeechStarted)

                    updateState(VoiceSessionState.Connected)
                    dispatchUserSpeakingChange(false)
                },
                onAssistantSpeechStarted = {
                    Log.d(TAG, "Assistant speech started")

                    // Check if headphones are connected
                    val headphonesConnected = audioPlayer?.isHeadphonesConnected() ?: false

                    if (!headphonesConnected) {
                        // No headphones - pause recording to prevent echo from speaker
                        Log.d(TAG, "No headphones detected - pausing recording to prevent echo")
                        audioRecorder?.pauseRecording()
                    } else {
                        // Headphones connected - user can interrupt, no echo issue
                        Log.d(TAG, "Headphones detected - recording continues, user can interrupt")
                    }

                    // Cancel any pending interruption job since a new response is starting
                    pendingInterruptionJob?.cancel()
                    pendingInterruptionJob = null

                    updateState(VoiceSessionState.AssistantSpeaking)
                    dispatchAssistantSpeakingChange(true)
                },
                onAssistantSpeechDone = {
                    Log.d(TAG, "Assistant speech done - waiting for audio to complete")

                    // Launch a coroutine to wait for audio chunks to stop arriving
                    // and then wait for playback to finish before updating state
                    repositoryScope.launch {
                        val settleTimeMs = 300L // Wait 300ms after last chunk
                        val maxWaitMs = 30000L // 30 seconds is plenty for network latency
                        val startTime = System.currentTimeMillis()

                        // Wait until no new audio chunks have arrived for settleTimeMs
                        while (System.currentTimeMillis() - lastAudioChunkTime < settleTimeMs) {
                            if (System.currentTimeMillis() - startTime > maxWaitMs) {
                                Log.w(TAG, "Timeout waiting for audio chunks to settle")
                                break
                            }
                            delay(50)
                        }

                        Log.d(TAG, "Audio chunks settled, calling finishPlayback")

                        // Use suspendCancellableCoroutine to wait for finishPlayback to complete
                        suspendCancellableCoroutine<Unit> { continuation ->
                            audioPlayer?.finishPlayback {
                                Log.d(TAG, "AudioPlayer finished, audio focus released")
                                continuation.resume(Unit)
                            } ?: continuation.resume(Unit)
                        }

                        // NOW update state - after audio has fully played
                        Log.d(TAG, "Audio playback complete, updating state")

                        // Resume recording if it was paused (for speaker mode without headphones)
                        if (audioRecorder?.isPaused() == true) {
                            Log.d(TAG, "Resuming recording after assistant finished speaking")
                            audioRecorder?.resumeRecording()
                        }

                        updateState(VoiceSessionState.Connected)
                        dispatchAssistantSpeakingChange(false)
                    }
                },
                onError = { error ->
                    Log.e(TAG, "WebSocket error", error)
                    handleWebSocketError(error)
                },
                onReconnecting = { attempt, maxAttempts ->
                    Log.d(TAG, "Reconnecting attempt $attempt/$maxAttempts")
                    updateState(VoiceSessionState.Reconnecting(
                        attempt = attempt,
                        maxAttempts = maxAttempts,
                        message = "Connection lost. Reconnecting..."
                    ))
                },
                onReconnectFailed = {
                    Log.e(TAG, "Reconnection failed after max attempts")
                    updateState(VoiceSessionState.Error(
                        "Unable to reconnect. Please check your connection and try again.",
                        "RECONNECT_FAILED"
                    ))
                }
            )

            // Connect to server
            webSocket?.connect()

            Log.d(TAG, "Voice session started successfully")

        } catch (e: Exception) {
            Log.e(TAG, "Failed to start voice session", e)
            updateState(VoiceSessionState.Error(
                getUserFriendlyErrorMessage(e),
                "SESSION_START_FAILED"
            ))
            dispatchError(e)
        }
    }

    /**
     * Stop the current voice session
     *
     * Performs cleanup in the following order:
     * 1. Stops audio recording (if active)
     * 2. Stops audio playback (if active)
     * 3. Disconnects WebSocket (intentional, no reconnection)
     * 4. Clears callbacks
     * 5. Updates state to Disconnected
     */
    override suspend fun stopSession() {
        Log.d(TAG, "Stopping voice session")

        try {
            // Cancel any pending interruption job
            pendingInterruptionJob?.cancel()
            pendingInterruptionJob = null

            // Reset interruption tracking state
            isUserSpeaking = false
            wasAssistantSpeakingWhenUserStarted = false
            lastAudioChunkTime = 0L

            // Stop and release audio components
            audioRecorder?.release()
            audioRecorder = null
            audioPlayer?.release()
            audioPlayer = null

            // Disconnect WebSocket (intentional disconnect - no reconnection)
            webSocket?.disconnect()
            webSocket = null

            // Update state
            updateState(VoiceSessionState.Disconnected)

            Log.d(TAG, "Voice session stopped successfully")

        } catch (e: Exception) {
            Log.e(TAG, "Error stopping voice session", e)
            dispatchError(e)
        } finally {
            // Clear callbacks
            onStateChange = null
            onTranscript = null
            onUserSpeakingChange = null
            onAssistantSpeakingChange = null
            onError = null
        }
    }

    /**
     * Reconnect the voice session
     *
     * Manually triggers a reconnection attempt. Useful when:
     * - User explicitly requests reconnection after an error
     * - Automatic reconnection has been exhausted and user wants to try again
     *
     * This method:
     * 1. Resets the retry counter
     * 2. Triggers a fresh connection attempt
     * 3. Updates state to Connecting
     */
    override suspend fun reconnectSession() {
        Log.d(TAG, "Reconnecting voice session")

        // Validate we have a valid token before reconnecting
        val tokenValidationResult = validateAndGetToken()
        if (tokenValidationResult.isFailure) {
            val error = tokenValidationResult.exceptionOrNull() ?: Exception("Authentication required")
            Log.e(TAG, "Cannot reconnect - token validation failed: ${error.message}")

            updateState(VoiceSessionState.Error(
                "Your session has expired. Please sign in again.",
                "AUTH_REQUIRED"
            ))
            dispatchError(error)
            return
        }

        // If WebSocket exists, trigger reconnection
        if (webSocket != null) {
            updateState(VoiceSessionState.Connecting)
            webSocket?.reconnect()
        } else {
            // No existing WebSocket, need to start a fresh session
            Log.d(TAG, "No existing WebSocket, starting fresh session")
            val callbacks = listOfNotNull(
                onStateChange,
                onTranscript,
                onUserSpeakingChange,
                onAssistantSpeakingChange,
                onError
            )

            if (callbacks.size == 5) {
                startSession(
                    onStateChange = onStateChange!!,
                    onTranscript = onTranscript!!,
                    onUserSpeakingChange = onUserSpeakingChange!!,
                    onAssistantSpeakingChange = onAssistantSpeakingChange!!,
                    onError = onError!!
                )
            } else {
                Log.e(TAG, "Cannot reconnect - callbacks not available")
                updateState(VoiceSessionState.Error(
                    "Unable to reconnect. Please start a new session.",
                    "RECONNECT_ERROR"
                ))
            }
        }
    }

    /**
     * Check if session is active
     *
     * @return true if state is Connected, UserSpeaking, AssistantSpeaking, or Reconnecting
     */
    override fun isSessionActive(): Boolean {
        return currentState.isActive()
    }

    /**
     * Get current session state
     *
     * @return The current VoiceSessionState
     */
    override fun getCurrentState(): VoiceSessionState {
        return currentState
    }

    /**
     * Validate authentication token and return it if valid
     *
     * Checks:
     * 1. Auth state exists
     * 2. Access token is not null
     * 3. Token is not expired (with buffer for near-expiry)
     *
     * @return Result containing valid token or failure with appropriate exception
     */
    private fun validateAndGetToken(): Result<String> {
        val authState = tokenStorage.loadAuthState()

        if (authState == null) {
            Log.e(TAG, "No authentication state found")
            return Result.failure(VoiceSessionException(
                "Not authenticated. Please sign in.",
                "AUTH_REQUIRED"
            ))
        }

        val token = authState.accessToken
        if (token == null) {
            Log.e(TAG, "Access token is null")
            return Result.failure(VoiceSessionException(
                "No access token available. Please sign in again.",
                "AUTH_REQUIRED"
            ))
        }

        // Check if token is expired or about to expire
        if (authState.isAccessTokenExpired()) {
            Log.e(TAG, "Access token is expired")
            return Result.failure(VoiceSessionException(
                "Your session has expired. Please sign in again.",
                "AUTH_REQUIRED"
            ))
        }

        // Check if token is about to expire (within buffer time)
        val timeUntilExpiry = authState.getAccessTokenRemainingTime()
        if (timeUntilExpiry < TOKEN_EXPIRY_BUFFER_MS) {
            Log.w(TAG, "Access token expires in ${timeUntilExpiry}ms, which is within buffer")
            return Result.failure(VoiceSessionException(
                "Your session is about to expire. Please sign in again.",
                "AUTH_REQUIRED"
            ))
        }

        return Result.success(token)
    }

    /**
     * Handle WebSocket errors with appropriate state updates
     *
     * Maps error types to user-friendly states:
     * - AUTH_REQUIRED: Authentication error, no reconnection
     * - CONNECTION_ERROR: Transient error, reconnection may be attempted
     * - Other: General error state
     */
    private fun handleWebSocketError(error: Throwable) {
        val voiceError = error as? VoiceSessionException

        when (voiceError?.code) {
            "AUTH_REQUIRED", "TOKEN_EXPIRED", "UNAUTHORIZED" -> {
                Log.e(TAG, "Authentication error - user must re-authenticate")
                updateState(VoiceSessionState.Error(
                    "Your session has expired. Please sign in again.",
                    "AUTH_REQUIRED"
                ))
                dispatchError(error)
            }
            "RECONNECT_FAILED" -> {
                Log.e(TAG, "Reconnection failed - max attempts exceeded")
                updateState(VoiceSessionState.Error(
                    error.message ?: "Unable to reconnect. Please try again.",
                    "RECONNECT_FAILED"
                ))
                dispatchError(error)
            }
            "CONNECTION_ERROR" -> {
                // Connection error during reconnection - state is already being managed
                // by the WebSocket's reconnection logic, just dispatch the error
                Log.w(TAG, "Connection error during reconnection attempt")
                dispatchError(error)
            }
            else -> {
                // Other errors - update state to error
                Log.e(TAG, "WebSocket error: ${error.message}")
                updateState(VoiceSessionState.Error(
                    getUserFriendlyErrorMessage(error),
                    voiceError?.code ?: "UNKNOWN_ERROR"
                ))
                dispatchError(error)
            }
        }
    }

    /**
     * Convert technical error to user-friendly message
     */
    private fun getUserFriendlyErrorMessage(error: Throwable): String {
        val message = error.message?.lowercase() ?: ""

        return when {
            message.contains("auth") || message.contains("unauthorized") || message.contains("401") ->
                "Your session has expired. Please sign in again."
            message.contains("timeout") ->
                "Connection timed out. Please check your internet connection and try again."
            message.contains("unreachable") || message.contains("no route") ->
                "Unable to reach the server. Please check your internet connection."
            message.contains("refused") ->
                "The server is temporarily unavailable. Please try again later."
            message.contains("ssl") || message.contains("certificate") ->
                "Secure connection failed. Please try again later."
            message.contains("network") || message.contains("internet") ->
                "Network error. Please check your internet connection."
            message.contains("reconnect") ->
                "Connection lost. Please try again."
            else ->
                error.message ?: "An unexpected error occurred. Please try again."
        }
    }

    /**
     * Update session state and notify callback
     *
     * Thread-safe state update with main thread dispatching.
     */
    private fun updateState(newState: VoiceSessionState) {
        synchronized(this) {
            currentState = newState
        }

        // Dispatch to main thread using repository-scoped coroutine
        onStateChange?.let { callback ->
            repositoryScope.launch {
                callback(newState)
            }
        }
    }

    /**
     * Dispatch transcript to callback on main thread
     */
    private fun dispatchTranscript(text: String, role: String) {
        onTranscript?.let { callback ->
            repositoryScope.launch {
                callback(text, role)
            }
        }
    }

    /**
     * Dispatch user speaking change to callback on main thread
     */
    private fun dispatchUserSpeakingChange(isSpeaking: Boolean) {
        onUserSpeakingChange?.let { callback ->
            repositoryScope.launch {
                callback(isSpeaking)
            }
        }
    }

    /**
     * Dispatch assistant speaking change to callback on main thread
     */
    private fun dispatchAssistantSpeakingChange(isSpeaking: Boolean) {
        onAssistantSpeakingChange?.let { callback ->
            repositoryScope.launch {
                callback(isSpeaking)
            }
        }
    }

    /**
     * Dispatch error to callback on main thread
     */
    private fun dispatchError(error: Throwable) {
        onError?.let { callback ->
            repositoryScope.launch {
                callback(error)
            }
        }
    }
}
