// domain/usecases/ForwardNotificationUseCase.kt
package com.daylink.app.domain.usecases

import com.daylink.app.data.repository.WorkspaceSettingsRepository
import com.daylink.app.domain.models.ForwardingSettings
import com.daylink.app.domain.models.Notification
import com.daylink.app.services.NotificationForwardingService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject

/**
 * Use case to forward notification to enabled channels
 *
 * **Feature**: 033 - Android Notifications System
 * **Phase**: 6 - User Story 4: Configure Notification Forwarding (T080)
 *
 * **Responsibilities**:
 * 1. Retrieve forwarding settings from WorkspaceSettingsRepository
 * 2. Extract enabled channels from settings
 * 3. Call NotificationForwardingService to forward to enabled channels
 * 4. Handle errors gracefully (log but don't fail notification creation)
 *
 * **Flow**:
 * ```
 * notification → getForwardingSettings(workspaceId)
 *              → filter enabled channels
 *              → NotificationForwardingService.forwardToChannels()
 *              → same-channel exclusion + retry logic
 * ```
 *
 * **Error Handling**:
 * - If settings not found: Use defaults (mobile notification only)
 * - If no channels enabled: Skip forwarding (should not happen due to validation)
 * - If forwarding fails: Log error but don't fail notification creation
 *
 * **Usage**:
 * ```kotlin
 * val useCase = ForwardNotificationUseCase(repository, forwardingService)
 * useCase.invoke(notification)
 * ```
 *
 * @see WorkspaceSettingsRepository For loading forwarding settings
 * @see NotificationForwardingService For actual forwarding logic
 */
class ForwardNotificationUseCase @Inject constructor(
    private val workspaceSettingsRepository: WorkspaceSettingsRepository,
    private val notificationForwardingService: NotificationForwardingService
) {

    companion object {
        private const val TAG = "ForwardNotificationUseCase"
    }

    /**
     * Forward notification to enabled channels
     *
     * Retrieves forwarding settings and delegates to NotificationForwardingService.
     *
     * @param notification Notification to forward
     * @return Result indicating success or failure
     */
    suspend operator fun invoke(notification: Notification): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            Timber.d("Forwarding notification ${notification.id} for workspace ${notification.workspaceId}")

            // Retrieve forwarding settings for workspace
            val settings = workspaceSettingsRepository.getForwardingSettings(notification.workspaceId)
                ?: ForwardingSettings.default(notification.workspaceId)

            Timber.d("Forwarding settings: mobileNotification=${settings.mobileNotificationEnabled}, " +
                    "mobileVoice=${settings.mobileVoiceEnabled}, browser=${settings.browserEnabled}")

            // Extract enabled channels
            val enabledChannels = settings.enabledChannels

            if (enabledChannels.isEmpty()) {
                Timber.w("No enabled forwarding channels for workspace ${notification.workspaceId}")
                return@withContext Result.success(Unit) // Not an error - just nothing to do
            }

            Timber.i("Forwarding notification ${notification.id} to ${enabledChannels.size} channels: $enabledChannels")

            // Forward to enabled channels
            notificationForwardingService.forwardToChannels(notification, enabledChannels)

            Result.success(Unit)
        } catch (e: Exception) {
            Timber.e(e, "Failed to forward notification ${notification.id}")
            // Don't fail notification creation - forwarding is a best-effort operation
            Result.failure(e)
        }
    }

    /**
     * Retry forwarding for specific channel
     *
     * Used by manual retry button in NotificationDetailScreen.
     *
     * @param notificationId Notification UUID
     * @param channel Forwarding channel to retry
     * @return Result indicating success or failure
     */
    suspend fun retryChannel(notificationId: String, channel: com.daylink.app.domain.models.ForwardingChannel): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            Timber.i("Retrying forwarding for notification $notificationId, channel ${channel.name}")

            notificationForwardingService.retryForwarding(notificationId, channel)

            Result.success(Unit)
        } catch (e: Exception) {
            Timber.e(e, "Failed to retry forwarding for notification $notificationId, channel ${channel.name}")
            Result.failure(e)
        }
    }
}
