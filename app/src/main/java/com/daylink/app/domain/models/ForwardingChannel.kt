package com.daylink.app.domain.models

/**
 * Forwarding channel for multi-channel notification delivery.
 *
 * **Feature**: 033 - Android Notifications System
 * **Phase**: 1 - Setup Infrastructure (T005)
 *
 * Represents a destination channel for forwarding notifications:
 * - MOBILE_NOTIFICATION: Android device notification (system tray)
 * - MOBILE_VOICE: Text-to-speech voice notification (BackgroundTtsService)
 * - BROWSER: Web browser notification (WebSocket or API)
 *
 * Forwarding rules:
 * - Multiple channels can be enabled simultaneously
 * - Same-channel exclusion: notification from channel X not forwarded to channel X
 * - At least one channel must be enabled (enforced in business logic)
 * - Each channel has independent retry logic (max 3 attempts with exponential backoff)
 *
 * TTS voice forwarding specifics:
 * - Respects TTS settings (speed, pitch, language)
 * - Respects silent mode (no voice in silent/vibrate)
 * - Applies professional delay (1 second)
 * - Applies Bluetooth wake-up delay (2 seconds for BT devices)
 */
enum class ForwardingChannel {
    MOBILE_NOTIFICATION,
    MOBILE_VOICE,
    BROWSER;

    /**
     * Convert to database string representation.
     * Uses lowercase with underscores for database storage.
     */
    fun toDbString(): String = name.lowercase()

    /**
     * Get user-friendly display name for UI.
     */
    fun displayName(): String = when (this) {
        MOBILE_NOTIFICATION -> "Mobile Notification"
        MOBILE_VOICE -> "Mobile Voice (TTS)"
        BROWSER -> "Browser"
    }

    companion object {
        /**
         * Parse from database string representation.
         * Handles case-insensitive parsing.
         */
        fun fromDbString(value: String): ForwardingChannel {
            return values().firstOrNull {
                it.name.equals(value, ignoreCase = true)
            } ?: throw IllegalArgumentException("Invalid ForwardingChannel: $value")
        }
    }
}
