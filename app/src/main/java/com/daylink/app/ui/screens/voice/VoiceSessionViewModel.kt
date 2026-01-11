package com.daylink.app.ui.screens.voice

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.daylink.app.data.repository.VoiceSessionRepository
import com.daylink.app.data.repository.VoiceSessionState as RepositoryState
import com.daylink.app.network.VoiceSessionException
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

/**
 * VoiceSessionViewModel - Manages voice assistant session state and interactions
 *
 * Part of Feature 070: Voice Assistant Refactor
 *
 * Responsibilities:
 * - Session lifecycle management (start, stop, retry)
 * - State transitions (idle -> connecting -> listening -> thinking -> speaking)
 * - Real-time transcript updates
 * - Speaker state tracking (user vs assistant)
 * - Error handling and recovery
 * - Reconnection coordination
 *
 * State Flow:
 * 1. User taps "Start" -> CONNECTING
 * 2. WebSocket established -> LISTENING
 * 3. User speaks -> audio chunks sent -> THINKING
 * 4. Assistant responds -> SPEAKING
 * 5. Response complete -> LISTENING (ready for next turn)
 * 6. User taps "Stop" -> STOPPED
 *
 * Error Recovery:
 * - Automatic reconnection is handled by the repository/WebSocket layer
 * - retrySession() allows manual reconnection after errors
 * - AUTH_REQUIRED errors require user to re-authenticate
 *
 * @since 2025-12-20
 */
@HiltViewModel
class VoiceSessionViewModel @Inject constructor(
    private val voiceSessionRepository: VoiceSessionRepository
) : ViewModel() {

    companion object {
        private const val TAG = "VoiceSessionViewModel"
    }

    // ============================================================================
    // State Management
    // ============================================================================

    /**
     * Current session state
     * Drives UI updates and controls flow
     */
    private val _sessionState = MutableStateFlow(VoiceSessionState.IDLE)
    val sessionState: StateFlow<VoiceSessionState> = _sessionState.asStateFlow()

    /**
     * Live transcript of the conversation
     * Updated in real-time as user speaks and assistant responds
     */
    private val _transcript = MutableStateFlow("")
    val transcript: StateFlow<String> = _transcript.asStateFlow()

    /**
     * Indicates if user is currently speaking
     * Used for visual feedback (e.g., microphone animation)
     */
    private val _isUserSpeaking = MutableStateFlow(false)
    val isUserSpeaking: StateFlow<Boolean> = _isUserSpeaking.asStateFlow()

    /**
     * Indicates if assistant is currently speaking
     * Used for visual feedback (e.g., speaker animation)
     */
    private val _isAssistantSpeaking = MutableStateFlow(false)
    val isAssistantSpeaking: StateFlow<Boolean> = _isAssistantSpeaking.asStateFlow()

    /**
     * Error message if session failed
     * Null if no error
     */
    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    /**
     * Indicates if the error requires re-authentication
     * UI should show sign-in prompt when true
     */
    private val _requiresReauth = MutableStateFlow(false)
    val requiresReauth: StateFlow<Boolean> = _requiresReauth.asStateFlow()

    /**
     * Reconnection attempt information for UI display
     * Null when not reconnecting
     */
    private val _reconnectionInfo = MutableStateFlow<ReconnectionInfo?>(null)
    val reconnectionInfo: StateFlow<ReconnectionInfo?> = _reconnectionInfo.asStateFlow()

    /**
     * Session ID from backend
     * Used to identify this session for API calls
     */
    private val _sessionId = MutableStateFlow<String?>(null)
    val sessionId: StateFlow<String?> = _sessionId.asStateFlow()

    /**
     * Job tracking the current session
     * Used for cancellation when stopping
     */
    private var sessionJob: Job? = null

    // ============================================================================
    // Session Lifecycle
    // ============================================================================

    /**
     * Start a new voice assistant session
     *
     * Flow:
     * 1. Transition to CONNECTING state
     * 2. Establish WebSocket connection via repository
     * 3. Receive state updates via callbacks
     * 4. Map repository states to UI states
     *
     * If any step fails, transition to ERROR state with user-friendly message
     */
    fun startSession() {
        Log.e(TAG, "════════════════════════════════════════════════════════════")
        Log.e(TAG, "startSession() CALLED - Current state: ${_sessionState.value}")
        Log.e(TAG, "════════════════════════════════════════════════════════════")

        if (_sessionState.value.isActive()) {
            Log.e(TAG, "Session already active (${_sessionState.value}), ignoring start request")
            Timber.w(TAG, "Session already active, ignoring start request")
            return
        }

        Log.e(TAG, "startSession: State is IDLE, proceeding with session start")
        Timber.i(TAG, "Starting voice session - state is IDLE, proceeding")
        resetErrorState()
        _transcript.value = "" // Clear previous transcript

        sessionJob = viewModelScope.launch {
            try {
                Log.e(TAG, "startSession: Calling voiceSessionRepository.startSession()...")

                voiceSessionRepository.startSession(
                    onStateChange = { repoState ->
                        Log.e(TAG, "startSession: Repository state change -> $repoState")
                        handleRepositoryStateChange(repoState)
                    },
                    onTranscript = { text, role ->
                        Log.e(TAG, "startSession: Transcript received -> role=$role, text=$text")
                        onTranscriptReceived(text, role)
                    },
                    onUserSpeakingChange = { isSpeaking ->
                        _isUserSpeaking.value = isSpeaking
                        Log.e(TAG, "startSession: User speaking -> $isSpeaking")
                        Timber.d(TAG, "User speaking: $isSpeaking")
                    },
                    onAssistantSpeakingChange = { isSpeaking ->
                        _isAssistantSpeaking.value = isSpeaking
                        Log.e(TAG, "startSession: Assistant speaking -> $isSpeaking")
                        Timber.d(TAG, "Assistant speaking: $isSpeaking")
                    },
                    onError = { error ->
                        Log.e(TAG, "startSession: Error callback triggered -> ${error.message}")
                        handleSessionError(error)
                    }
                )

                Log.e(TAG, "════════════════════════════════════════════════════════════")
                Log.e(TAG, "startSession: Voice session started successfully")
                Log.e(TAG, "════════════════════════════════════════════════════════════")
                Timber.i(TAG, "Voice session started successfully")

            } catch (e: Exception) {
                Log.e(TAG, "════════════════════════════════════════════════════════════")
                Log.e(TAG, "startSession: EXCEPTION caught -> ${e.message}", e)
                Log.e(TAG, "════════════════════════════════════════════════════════════")
                Timber.e(TAG, "Failed to start session: ${e.message}", e)
                handleSessionError(e)
            }
        }
    }

    /**
     * Handle repository state changes and map to UI state
     */
    private fun handleRepositoryStateChange(repoState: RepositoryState) {
        val uiState = mapRepositoryStateToUiState(repoState)
        _sessionState.value = uiState
        Timber.d(TAG, "State changed: $repoState -> $uiState")

        // Handle reconnection info
        when (repoState) {
            is RepositoryState.Reconnecting -> {
                _reconnectionInfo.value = ReconnectionInfo(
                    attempt = repoState.attempt,
                    maxAttempts = repoState.maxAttempts,
                    message = repoState.getDisplayMessage()
                )
            }
            is RepositoryState.Connected -> {
                // Clear reconnection info on successful connection
                _reconnectionInfo.value = null
            }
            is RepositoryState.Error -> {
                // Clear reconnection info on error
                _reconnectionInfo.value = null
            }
            else -> {
                // Keep reconnection info during other states if we were reconnecting
            }
        }
    }

    /**
     * Map repository state to UI state
     *
     * Repository states (sealed class) are mapped to UI states (enum) as follows:
     * - Disconnected -> IDLE
     * - Connecting -> CONNECTING
     * - Connected -> LISTENING
     * - UserSpeaking -> LISTENING (user is speaking while listening)
     * - AssistantSpeaking -> SPEAKING
     * - Reconnecting -> CONNECTING (show connecting state during reconnection)
     * - Error -> ERROR
     */
    private fun mapRepositoryStateToUiState(repoState: RepositoryState): VoiceSessionState {
        return when (repoState) {
            is RepositoryState.Disconnected -> VoiceSessionState.IDLE
            is RepositoryState.Connecting -> VoiceSessionState.CONNECTING
            is RepositoryState.Connected -> VoiceSessionState.LISTENING
            is RepositoryState.UserSpeaking -> VoiceSessionState.LISTENING
            is RepositoryState.AssistantSpeaking -> VoiceSessionState.SPEAKING
            is RepositoryState.Reconnecting -> {
                // Show connecting state during reconnection attempts
                Timber.d(TAG, "Reconnecting: ${repoState.getDisplayMessage()}")
                VoiceSessionState.CONNECTING
            }
            is RepositoryState.Error -> {
                handleErrorState(repoState)
                VoiceSessionState.ERROR
            }
        }
    }

    /**
     * Handle error state from repository
     */
    private fun handleErrorState(errorState: RepositoryState.Error) {
        _errorMessage.value = errorState.message

        // Check if re-authentication is required
        if (errorState.isAuthError()) {
            _requiresReauth.value = true
            Timber.w(TAG, "Authentication required - user must sign in again")
        }
    }

    /**
     * Handle session errors with user-friendly messages
     */
    private fun handleSessionError(error: Throwable) {
        Timber.e(TAG, "Session error: ${error.message}", error)

        val voiceError = error as? VoiceSessionException
        val errorCode = voiceError?.code

        // Determine if re-authentication is required
        val isAuthError = errorCode == "AUTH_REQUIRED" ||
                errorCode == "TOKEN_EXPIRED" ||
                errorCode == "UNAUTHORIZED" ||
                error.message?.contains("session has expired", ignoreCase = true) == true

        if (isAuthError) {
            _requiresReauth.value = true
            _errorMessage.value = "Your session has expired. Please sign in again."
            _sessionState.value = VoiceSessionState.ERROR
            Timber.w(TAG, "Authentication required - user must sign in again")
        } else {
            _errorMessage.value = getUserFriendlyErrorMessage(error)
            // Only update state to ERROR if not already in ERROR
            if (_sessionState.value != VoiceSessionState.ERROR) {
                _sessionState.value = VoiceSessionState.ERROR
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
            message.contains("reconnect") && message.contains("failed") ->
                "Unable to reconnect. Please try again."
            message.contains("reconnect") ->
                "Connection lost. Attempting to reconnect..."
            else ->
                error.message ?: "An unexpected error occurred. Please try again."
        }
    }

    /**
     * Stop the current voice assistant session
     *
     * Flow:
     * 1. Cancel session job
     * 2. Call repository to stop session (handles WebSocket, audio, cleanup)
     * 3. Transition to STOPPED state
     */
    fun stopSession() {
        if (!_sessionState.value.isActive()) {
            Timber.w(TAG, "Session not active, ignoring stop request")
            return
        }

        Timber.i(TAG, "Stopping voice session")

        viewModelScope.launch {
            try {
                // Cancel ongoing work
                sessionJob?.cancel()
                sessionJob = null

                // Stop session via repository (handles WebSocket, audio cleanup)
                voiceSessionRepository.stopSession()

                // Update state
                _sessionState.value = VoiceSessionState.STOPPED
                _isUserSpeaking.value = false
                _isAssistantSpeaking.value = false
                _reconnectionInfo.value = null

                Timber.i(TAG, "Session stopped")

            } catch (e: Exception) {
                Timber.e(TAG, "Error stopping session: ${e.message}", e)
                // Still transition to STOPPED even if cleanup fails
                _sessionState.value = VoiceSessionState.STOPPED
                _errorMessage.value = "Session stopped with errors: ${e.message}"
            }
        }
    }

    /**
     * Retry session after error
     *
     * This method actually attempts to reconnect, not just reset state.
     * For authentication errors, it resets state so user can navigate to sign in.
     * For connection errors, it attempts to reconnect via the repository.
     */
    fun retrySession() {
        Timber.i(TAG, "Retrying session")

        // If re-authentication is required, just reset state
        // The UI should handle navigation to sign-in
        if (_requiresReauth.value) {
            Timber.d(TAG, "Re-authentication required, resetting to IDLE")
            resetToIdle()
            return
        }

        // Clear error state
        resetErrorState()

        // Attempt reconnection
        viewModelScope.launch {
            try {
                _sessionState.value = VoiceSessionState.CONNECTING

                // Try to reconnect via repository
                voiceSessionRepository.reconnectSession()

                Timber.i(TAG, "Reconnection initiated")

            } catch (e: Exception) {
                Timber.e(TAG, "Failed to retry session: ${e.message}", e)
                handleSessionError(e)
            }
        }
    }

    /**
     * Reset to idle state
     * Used when user dismisses error or after authentication
     */
    fun resetToIdle() {
        Timber.d(TAG, "Resetting to IDLE state")
        _sessionState.value = VoiceSessionState.IDLE
        resetErrorState()
        _transcript.value = ""
        _isUserSpeaking.value = false
        _isAssistantSpeaking.value = false
        _reconnectionInfo.value = null
    }

    /**
     * Clear error state
     */
    private fun resetErrorState() {
        _errorMessage.value = null
        _requiresReauth.value = false
    }

    /**
     * Clear error message (for UI dismiss)
     */
    fun clearError() {
        _errorMessage.value = null
    }

    /**
     * Dismiss authentication requirement (for UI dismiss)
     * This resets to IDLE so user can navigate to sign-in
     */
    fun dismissAuthRequired() {
        _requiresReauth.value = false
        resetToIdle()
    }

    // ============================================================================
    // Audio Processing
    // ============================================================================

    /**
     * Handle user speaking state change
     * Called by audio recorder when voice activity is detected
     *
     * @param isSpeaking true if user is currently speaking
     */
    private fun onUserSpeakingChanged(isSpeaking: Boolean) {
        _isUserSpeaking.value = isSpeaking

        if (isSpeaking && _sessionState.value == VoiceSessionState.LISTENING) {
            Timber.d(TAG, "User started speaking")
        } else if (!isSpeaking && _isUserSpeaking.value) {
            Timber.d(TAG, "User stopped speaking")
            // TODO: Signal end of user turn to backend
            // This might trigger transition to THINKING state
        }
    }

    /**
     * Send audio chunk to backend
     * Called by audio recorder for each audio chunk
     *
     * @param audioData raw audio bytes
     */
    private fun sendAudioToBackend(audioData: ByteArray) {
        viewModelScope.launch {
            try {
                // TODO: Send audio via WebSocket
                // webSocketManager.sendAudio(audioData)

                Timber.v(TAG, "Sent audio chunk: ${audioData.size} bytes")
            } catch (e: Exception) {
                Timber.e(TAG, "Failed to send audio: ${e.message}", e)
                handleSessionError(e)
            }
        }
    }

    /**
     * Handle incoming transcript from backend
     * Called when backend sends transcript updates via WebSocket
     *
     * @param text transcript text to append
     * @param role speaker role ("user" or "assistant")
     */
    private fun onTranscriptReceived(text: String, role: String) {
        val prefix = if (role == "user") "You: " else "Assistant: "
        val currentTranscript = _transcript.value

        _transcript.value = if (currentTranscript.isEmpty()) {
            "$prefix$text"
        } else {
            "$currentTranscript\n\n$prefix$text"
        }

        Timber.d(TAG, "Transcript received: role=$role, text=$text")
    }

    /**
     * Handle incoming assistant audio from backend
     * Called when backend sends audio response via WebSocket
     *
     * @param audioData raw audio bytes to play
     * @param isFinal true if this is the last audio chunk
     */
    private fun onAssistantAudioReceived(audioData: ByteArray, isFinal: Boolean) {
        viewModelScope.launch {
            try {
                if (_sessionState.value != VoiceSessionState.SPEAKING) {
                    _sessionState.value = VoiceSessionState.SPEAKING
                    _isAssistantSpeaking.value = true
                    Timber.d(TAG, "State: SPEAKING")
                }

                // TODO: Play audio
                // audioPlayer.play(audioData)

                if (isFinal) {
                    Timber.d(TAG, "Assistant finished speaking")
                    _isAssistantSpeaking.value = false
                    _sessionState.value = VoiceSessionState.LISTENING
                }
            } catch (e: Exception) {
                Timber.e(TAG, "Failed to play audio: ${e.message}", e)
                handleSessionError(e)
            }
        }
    }

    // ============================================================================
    // Lifecycle
    // ============================================================================

    /**
     * ViewModel cleanup
     * Ensures session is stopped and resources are released
     */
    override fun onCleared() {
        super.onCleared()
        Timber.d(TAG, "ViewModel cleared, stopping session")

        // Stop session if active
        if (_sessionState.value.isActive()) {
            stopSession()
        }

        // Cancel any ongoing work
        sessionJob?.cancel()
    }
}

/**
 * Data class for reconnection information
 * Used to display reconnection status in UI
 */
data class ReconnectionInfo(
    val attempt: Int,
    val maxAttempts: Int,
    val message: String
) {
    /**
     * Get formatted display text for UI
     */
    fun getDisplayText(): String = "Reconnecting ($attempt/$maxAttempts)..."

    /**
     * Get progress fraction (0.0 to 1.0)
     */
    fun getProgress(): Float = attempt.toFloat() / maxAttempts.toFloat()
}
