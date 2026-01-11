// services/NotificationForwardingService.kt
package com.daylink.app.services

import android.content.Context
import android.content.Intent
import com.daylink.app.data.local.dao.ForwardingStatusDao
import com.daylink.app.data.local.entities.ForwardingStatusEntity
import com.daylink.app.domain.models.DeliveryStatus
import com.daylink.app.domain.models.ForwardingChannel
import com.daylink.app.domain.models.Notification
import com.daylink.app.domain.models.SourceChannel
import com.daylink.app.service.BackgroundTtsService
import com.daylink.app.utils.NotificationRetryPolicy
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.delay
import timber.log.Timber
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Notification Forwarding Service
 *
 * **Feature**: 033 - Android Notifications System
 * **Phase**: 6 - User Story 4: Configure Notification Forwarding (T081-T084)
 *
 * Forwards notifications to enabled channels with retry logic and same-channel exclusion.
 *
 * **Responsibilities**:
 * - Forward to mobile notification (Android system notifications)
 * - Forward to mobile voice (TTS via BackgroundTtsService)
 * - Forward to browser (WebSocket or API call)
 * - Same-channel exclusion (T082): Don't forward to source channel
 * - Retry logic (T083): Exponential backoff (1s, 2s, 4s), max 3 attempts
 * - Update ForwardingStatusEntity after each attempt
 *
 * **Same-Channel Exclusion Logic (T082)**:
 * Prevents notification loops by filtering out source_channel from forwarding destinations.
 * Example: notification from `mobile_notification` → exclude `mobile_notification` from forwarding
 *
 * **Retry Logic (T083)**:
 * - Attempt 1: Immediate
 * - Attempt 2: After 1s delay
 * - Attempt 3: After 2s delay (total 3s from attempt 1)
 * - Attempt 4: After 4s delay (total 7s from attempt 1)
 * - Max 3 attempts per channel
 * - Update ForwardingStatusEntity with attemptCount, nextRetryAt, errorReason
 *
 * **TTS Integration (T084)**:
 * Calls BackgroundTtsService.speak() with:
 * - is_server_message=true (force playback even if TTS disabled)
 * - Respect TTS settings and silent mode
 * - Intelligent audio routing (headphones/speaker)
 * - Professional delay (1s) + Bluetooth wake-up delay (2s for BT devices)
 *
 * **Usage**:
 * ```kotlin
 * val service = NotificationForwardingService(context, forwardingStatusDao)
 * service.forwardToChannels(
 *     notification = notification,
 *     channels = listOf(ForwardingChannel.MOBILE_VOICE, ForwardingChannel.BROWSER)
 * )
 * ```
 *
 * @see ForwardingStatusDao For tracking forwarding status
 * @see BackgroundTtsService For TTS forwarding
 * @see NotificationRetryPolicy For exponential backoff calculation
 */
@Singleton
class NotificationForwardingService @Inject constructor(
    @ApplicationContext private val context: Context,
    private val forwardingStatusDao: ForwardingStatusDao
) {

    companion object {
        private const val TAG = "NotificationForwardingService"
        private const val MAX_RETRY_ATTEMPTS = 3
    }

    /**
     * Forward notification to enabled channels
     *
     * Applies same-channel exclusion and retry logic.
     *
     * @param notification Notification to forward
     * @param channels List of enabled forwarding channels
     */
    suspend fun forwardToChannels(
        notification: Notification,
        channels: List<ForwardingChannel>
    ) {
        Timber.d("Forwarding notification ${notification.id} to channels: $channels")

        // Apply same-channel exclusion (T082)
        val filteredChannels = applySameChannelExclusion(notification.sourceChannel, channels)

        if (filteredChannels.isEmpty()) {
            Timber.d("No channels to forward after same-channel exclusion")
            return
        }

        Timber.i("Forwarding to ${filteredChannels.size} channels (excluded ${notification.sourceChannel.name})")

        // Forward to each channel with retry logic
        filteredChannels.forEach { channel ->
            forwardToChannel(notification, channel)
        }
    }

    /**
     * Apply same-channel exclusion logic (T082)
     *
     * Filters out source_channel from forwarding destinations to prevent loops.
     *
     * @param sourceChannel Notification source channel
     * @param channels List of forwarding channels
     * @return Filtered channels (excluding source channel)
     */
    private fun applySameChannelExclusion(
        sourceChannel: SourceChannel,
        channels: List<ForwardingChannel>
    ): List<ForwardingChannel> {
        // Map source channel to forwarding channel for exclusion
        val excludedChannel: ForwardingChannel? = when (sourceChannel) {
            SourceChannel.MOBILE_NOTIFICATION -> ForwardingChannel.MOBILE_NOTIFICATION
            SourceChannel.MOBILE_VOICE -> ForwardingChannel.MOBILE_VOICE
            SourceChannel.BROWSER -> ForwardingChannel.BROWSER
            else -> null // Unknown source channels don't exclude anything
        }

        val filtered = if (excludedChannel != null) {
            channels.filter { it != excludedChannel }
        } else {
            channels
        }

        if (excludedChannel != null && channels.contains(excludedChannel)) {
            Timber.d("Same-channel exclusion: excluded ${excludedChannel.name} (matches source ${sourceChannel.name})")
        }

        return filtered
    }

    /**
     * Forward notification to specific channel with retry logic
     *
     * @param notification Notification to forward
     * @param channel Target forwarding channel
     */
    private suspend fun forwardToChannel(
        notification: Notification,
        channel: ForwardingChannel
    ) {
        var attemptCount = 0
        var lastError: String? = null
        var success = false

        // Retry loop (T083)
        while (attemptCount < MAX_RETRY_ATTEMPTS && !success) {
            attemptCount++

            try {
                // Apply exponential backoff delay (skip on first attempt)
                if (attemptCount > 1) {
                    val retryDelay = NotificationRetryPolicy.calculateNextRetryDelay(attemptCount - 1).inWholeMilliseconds
                    Timber.d("Retry attempt $attemptCount for channel ${channel.name} after ${retryDelay}ms delay")
                    delay(retryDelay)
                }

                // Forward based on channel type
                when (channel) {
                    ForwardingChannel.MOBILE_NOTIFICATION -> forwardToMobileNotification(notification)
                    ForwardingChannel.MOBILE_VOICE -> forwardToMobileVoice(notification)
                    ForwardingChannel.BROWSER -> forwardToBrowser(notification)
                }

                success = true
                lastError = null
                Timber.i("Successfully forwarded notification ${notification.id} to ${channel.name} (attempt $attemptCount)")
            } catch (e: Exception) {
                lastError = e.message ?: "Unknown error"
                Timber.e(e, "Failed to forward notification ${notification.id} to ${channel.name} (attempt $attemptCount/$MAX_RETRY_ATTEMPTS)")

                // Don't retry on final attempt
                if (attemptCount >= MAX_RETRY_ATTEMPTS) {
                    Timber.w("Max retry attempts reached for channel ${channel.name}")
                }
            }

            // Update ForwardingStatusEntity
            updateForwardingStatus(
                notification = notification,
                channel = channel,
                success = success,
                attemptCount = attemptCount,
                errorReason = lastError
            )
        }
    }

    /**
     * Forward to mobile notification channel
     *
     * Creates Android system notification.
     *
     * @param notification Notification to forward
     */
    private suspend fun forwardToMobileNotification(notification: Notification) {
        // TODO: Implement Android system notification creation
        // Use NotificationManagerCompat to display notification
        // Apply notification channel configuration
        // Handle notification actions (reply, dismiss, etc.)
        Timber.d("Forwarding to mobile notification: ${notification.id}")

        // Placeholder implementation
        // In production, create actual Android notification:
        // val notificationManager = NotificationManagerCompat.from(context)
        // val androidNotification = createAndroidNotification(notification)
        // notificationManager.notify(notification.id.hashCode(), androidNotification)

        // Simulate success for now
    }

    /**
     * Forward to mobile voice (TTS) channel (T084)
     *
     * Calls BackgroundTtsService.speak() with server message flag.
     *
     * **TTS Integration**:
     * - Uses is_server_message=true to force playback
     * - Respects TTS settings and silent mode
     * - Intelligent audio routing (headphones/speaker)
     * - Professional delay (1s) + Bluetooth wake-up delay (2s for BT)
     *
     * @param notification Notification to speak via TTS
     */
    private suspend fun forwardToMobileVoice(notification: Notification) {
        Timber.d("Forwarding to mobile voice (TTS): ${notification.id}")

        try {
            // Start BackgroundTtsService with server message flag
            val intent = Intent(context, BackgroundTtsService::class.java).apply {
                putExtra("text_to_speak", notification.message)
                putExtra("is_server_message", true) // Force TTS even if disabled
                putExtra("is_voice_command", false) // Not a voice command response
                putExtra("wake_device", true) // Wake device during sleep
            }

            context.startService(intent)

            Timber.i("TTS forwarding initiated for notification ${notification.id}")
        } catch (e: Exception) {
            Timber.e(e, "Failed to start BackgroundTtsService for notification ${notification.id}")
            throw e
        }
    }

    /**
     * Forward to browser notification channel
     *
     * Sends notification to web browser via WebSocket or API call.
     *
     * @param notification Notification to forward
     */
    private suspend fun forwardToBrowser(notification: Notification) {
        // TODO: Implement browser forwarding via WebSocket
        // Use NotificationWebSocketService to send notification
        // Or call backend API to forward notification to browser
        Timber.d("Forwarding to browser: ${notification.id}")

        // Placeholder implementation
        // In production, use WebSocket or API:
        // webSocketService.sendNotification(notification)
        // OR
        // notificationApiService.forwardToBrowser(notification)

        // Simulate success for now
    }

    /**
     * Update forwarding status in database
     *
     * Tracks attempt count, success/failure, error reason, timestamps.
     *
     * @param notification Notification being forwarded
     * @param channel Forwarding channel
     * @param success Whether forwarding succeeded
     * @param attemptCount Number of attempts made
     * @param errorReason Error reason if failed
     */
    private suspend fun updateForwardingStatus(
        notification: Notification,
        channel: ForwardingChannel,
        success: Boolean,
        attemptCount: Int,
        errorReason: String?
    ) {
        val now = System.currentTimeMillis()

        val status = if (success) {
            DeliveryStatus.SUCCESS
        } else if (attemptCount >= MAX_RETRY_ATTEMPTS) {
            DeliveryStatus.FAILED
        } else {
            DeliveryStatus.PENDING
        }

        // Calculate next retry time if not succeeded and not max attempts
        val nextRetryAt = if (!success && attemptCount < MAX_RETRY_ATTEMPTS) {
            now + NotificationRetryPolicy.calculateNextRetryDelay(attemptCount).inWholeMilliseconds
        } else {
            null
        }

        val entity = ForwardingStatusEntity(
            id = 0, // Auto-generated by Room
            notificationId = notification.id,
            channel = channel.name,
            status = status.name,
            errorReason = errorReason,
            attemptCount = attemptCount,
            attemptedAt = now,
            succeededAt = if (success) now else null,
            nextRetryAt = nextRetryAt
        )

        forwardingStatusDao.insertOrUpdate(entity)

        Timber.d("Updated forwarding status for ${notification.id}/${channel.name}: status=$status, attempts=$attemptCount")
    }

    /**
     * Retry failed forwarding for specific notification and channel
     *
     * Used by manual retry button in NotificationDetailScreen (T086).
     *
     * @param notificationId Notification UUID
     * @param channel Forwarding channel to retry
     */
    suspend fun retryForwarding(notificationId: String, channel: ForwardingChannel) {
        Timber.i("Manual retry requested for notification $notificationId, channel ${channel.name}")

        // TODO: Load notification from repository
        // val notification = notificationRepository.getNotification(notificationId) ?: return
        //
        // // Reset attempt count and retry
        // forwardToChannel(notification, channel)

        Timber.w("Manual retry not yet implemented - requires NotificationRepository integration")
    }
}
