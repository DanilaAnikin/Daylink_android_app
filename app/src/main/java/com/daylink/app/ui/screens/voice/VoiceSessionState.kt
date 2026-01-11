package com.daylink.app.ui.screens.voice

/**
 * VoiceSessionState - Enum representing the various states of a voice assistant session
 *
 * Part of Feature 070: Voice Assistant Refactor
 *
 * State Transitions:
 * - IDLE → CONNECTING → LISTENING ↔ THINKING ↔ SPEAKING → STOPPED
 * - Any state can transition to ERROR
 *
 * @since 2025-12-20
 */
enum class VoiceSessionState {
    /**
     * Not started - initial state
     * User can tap to start the session
     */
    IDLE,

    /**
     * Connecting to backend
     * Establishing WebSocket connection and session
     */
    CONNECTING,

    /**
     * Waiting for user speech
     * Microphone is active and recording
     */
    LISTENING,

    /**
     * Processing user input
     * Sending audio to backend and waiting for response
     */
    THINKING,

    /**
     * Assistant is speaking
     * Playing audio response from assistant
     */
    SPEAKING,

    /**
     * Session ended
     * User stopped the session or it completed normally
     */
    STOPPED,

    /**
     * Error occurred
     * Connection failed, audio error, or other failure
     */
    ERROR;

    /**
     * Convert state to user-friendly display text
     *
     * @return Human-readable text describing the current state
     */
    fun toDisplayText(): String = when (this) {
        IDLE -> "Tap to start"
        CONNECTING -> "Connecting..."
        LISTENING -> "Listening..."
        THINKING -> "Thinking..."
        SPEAKING -> "Speaking..."
        STOPPED -> "Session ended"
        ERROR -> "Error occurred"
    }

    /**
     * Check if the session is in an active state
     * (not idle, stopped, or error)
     *
     * @return true if session is active (connecting, listening, thinking, or speaking)
     */
    fun isActive(): Boolean = when (this) {
        CONNECTING, LISTENING, THINKING, SPEAKING -> true
        IDLE, STOPPED, ERROR -> false
    }

    /**
     * Check if microphone should be active in this state
     *
     * @return true if microphone should be recording
     */
    fun isMicrophoneActive(): Boolean = when (this) {
        LISTENING -> true
        else -> false
    }

    /**
     * Check if speaker should be active in this state
     *
     * @return true if speaker should be playing audio
     */
    fun isSpeakerActive(): Boolean = when (this) {
        SPEAKING -> true
        else -> false
    }
}
