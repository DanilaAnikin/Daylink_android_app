package com.daylink.app.domain.models

/**
 * Source channel for notifications.
 *
 * **Feature**: 033 - Android Notifications System
 * **Phase**: 1 - Setup Infrastructure (T005)
 *
 * Represents the channel through which a notification was received:
 * - MOBILE_NOTIFICATION: Android device notification (NotificationListenerService)
 * - MOBILE_VOICE: Voice command received via TTS/speech recognition
 * - BROWSER: Web browser notification (WebSocket or API)
 * - API: Direct API call to backend
 * - INTERNAL: Daylink internal notifications (system-generated)
 *
 * Used for same-channel exclusion rule: notifications from channel X
 * are not forwarded back to channel X.
 */
enum class SourceChannel {
    MOBILE_NOTIFICATION,
    MOBILE_VOICE,
    BROWSER,
    API,
    INTERNAL;

    /**
     * Convert to database string representation.
     * Uses lowercase with underscores for database storage.
     */
    fun toDbString(): String = name.lowercase()

    companion object {
        /**
         * Parse from database string representation.
         * Handles case-insensitive parsing.
         *
         * Note: Backend uses "android_notification" which maps to MOBILE_NOTIFICATION
         * Backend uses "internal" and "internal_system" which both map to INTERNAL
         */
        fun fromDbString(value: String): SourceChannel {
            // Handle backend aliases
            val normalizedValue = when (value.lowercase()) {
                "android_notification" -> "mobile_notification"
                "internal_system" -> "internal"
                else -> value
            }

            return values().firstOrNull {
                it.name.equals(normalizedValue, ignoreCase = true)
            } ?: throw IllegalArgumentException("Invalid SourceChannel: $value")
        }
    }
}
