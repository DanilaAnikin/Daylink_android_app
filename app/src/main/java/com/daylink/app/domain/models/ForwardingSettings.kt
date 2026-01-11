// domain/models/ForwardingSettings.kt
package com.daylink.app.domain.models

/**
 * Domain model for workspace notification forwarding settings
 *
 * **Feature**: 033 - Android Notifications System
 * **Phase**: 2 - Foundational Infrastructure (T020)
 *
 * Configures enabled/disabled status for each forwarding channel.
 *
 * **Validation**: At least one channel must be enabled (enforced in UI/business logic)
 *
 * @see com.daylink.app.data.local.entities.ForwardingSettingsEntity Database entity
 * @see com.daylink.app.services.NotificationForwardingService Forwarding service
 */
data class ForwardingSettings(
    /**
     * Workspace UUID
     */
    val workspaceId: String,

    /**
     * Forward to mobile notification channel
     * - true: Forward to Android system notifications
     * - false: Skip mobile notification forwarding
     */
    val mobileNotificationEnabled: Boolean = true,

    /**
     * Forward to mobile voice (TTS) channel
     * - true: Speak notification via TTS
     * - false: Skip TTS forwarding
     */
    val mobileVoiceEnabled: Boolean = false,

    /**
     * Forward to browser notification channel
     * - true: Forward to web browser via WebSocket
     * - false: Skip browser forwarding
     */
    val browserEnabled: Boolean = false,

    /**
     * Last update timestamp (Unix milliseconds)
     */
    val updatedAt: Long
) {
    /**
     * Get list of enabled forwarding channels
     */
    val enabledChannels: List<ForwardingChannel>
        get() = buildList {
            if (mobileNotificationEnabled) add(ForwardingChannel.MOBILE_NOTIFICATION)
            if (mobileVoiceEnabled) add(ForwardingChannel.MOBILE_VOICE)
            if (browserEnabled) add(ForwardingChannel.BROWSER)
        }

    /**
     * Check if channel is enabled
     */
    fun isChannelEnabled(channel: ForwardingChannel): Boolean {
        return when (channel) {
            ForwardingChannel.MOBILE_NOTIFICATION -> mobileNotificationEnabled
            ForwardingChannel.MOBILE_VOICE -> mobileVoiceEnabled
            ForwardingChannel.BROWSER -> browserEnabled
        }
    }

    /**
     * Check if at least one channel is enabled
     */
    val hasEnabledChannels: Boolean
        get() = enabledChannels.isNotEmpty()

    companion object {
        /**
         * Create default forwarding settings (mobile notification only)
         */
        fun default(workspaceId: String): ForwardingSettings {
            return ForwardingSettings(
                workspaceId = workspaceId,
                mobileNotificationEnabled = true,
                mobileVoiceEnabled = false,
                browserEnabled = false,
                updatedAt = System.currentTimeMillis()
            )
        }
    }
}
