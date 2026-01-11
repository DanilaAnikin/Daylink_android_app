package com.daylink.app.domain.models

/**
 * High-level source type for notification filtering.
 * Maps multiple SourceChannel values to broader categories.
 */
enum class NotificationSourceType {
    ANDROID_SYSTEM,    // sourceChannel = MOBILE_NOTIFICATION, MOBILE_VOICE, BROWSER
    CLI_API,           // sourceChannel = API
    DAYLINK_INTERNAL;  // sourceChannel = INTERNAL

    fun toDbString(): String = when (this) {
        ANDROID_SYSTEM -> "android_system"
        CLI_API -> "cli_api"
        DAYLINK_INTERNAL -> "daylink_internal"
    }

    fun getDisplayName(): String = when (this) {
        ANDROID_SYSTEM -> "Android System"
        CLI_API -> "API / CLI"
        DAYLINK_INTERNAL -> "Daylink Internal"
    }

    fun getDescription(): String = when (this) {
        ANDROID_SYSTEM -> "Notifications from apps like WhatsApp, Instagram"
        CLI_API -> "Notifications from CLI commands or API calls"
        DAYLINK_INTERNAL -> "Notifications from Daylink app itself"
    }

    companion object {
        fun fromDbString(value: String): NotificationSourceType {
            return when (value.lowercase()) {
                "android_system" -> ANDROID_SYSTEM
                "cli_api" -> CLI_API
                "daylink_internal" -> DAYLINK_INTERNAL
                else -> throw IllegalArgumentException("Invalid NotificationSourceType: $value")
            }
        }

        fun fromSourceChannel(channel: SourceChannel): NotificationSourceType {
            return when (channel) {
                SourceChannel.MOBILE_NOTIFICATION,
                SourceChannel.MOBILE_VOICE,
                SourceChannel.BROWSER -> ANDROID_SYSTEM
                SourceChannel.API -> CLI_API
                SourceChannel.INTERNAL -> DAYLINK_INTERNAL
            }
        }
    }
}
