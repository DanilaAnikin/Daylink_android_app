// domain/models/Notification.kt
package com.daylink.app.domain.models

import com.daylink.app.utils.AppNameParser

/**
 * Domain model for notification (decrypted version for UI layer)
 *
 * **Feature**: 033 - Android Notifications System
 * **Phase**: 2 - Foundational Infrastructure (T020)
 *
 * This is the UI-facing model with decrypted message content.
 * Converted from NotificationEntity by NotificationRepository.
 *
 * **Key Differences from NotificationEntity**:
 * - message: String (decrypted) vs ByteArray (encrypted)
 * - All enums as domain types vs String database representations
 * - No searchableContent (internal implementation detail)
 * - Includes computed properties for UI convenience
 *
 * @see com.daylink.app.data.local.entities.NotificationEntity Database entity
 * @see com.daylink.app.data.repository.NotificationRepository Conversion logic
 */
data class Notification(
    /**
     * Unique notification identifier (UUID format)
     */
    val id: String,

    /**
     * Workspace this notification belongs to (UUID format)
     */
    val workspaceId: String,

    /**
     * Decrypted notification message
     *
     * If AI processed: Contains refactored message
     * If not AI processed: Contains original message
     */
    val message: String,

    /**
     * App package name that generated notification (e.g., "com.whatsapp")
     * Null for non-app sources (voice, browser, API)
     */
    val sourceApp: String? = null,

    /**
     * Channel notification was received from
     */
    val sourceChannel: SourceChannel,

    /**
     * Filtering result
     */
    val filteringStatus: FilteringStatus,

    /**
     * Human-readable reason for filtering (null if passed)
     */
    val filteringReason: String? = null,

    /**
     * Whether notification was filtered out by advanced filters
     * When true, notification should not be shown to the user
     */
    val filteredOut: Boolean = false,

    /**
     * ID of the notification filter that was applied (UUID format, null if not applicable)
     * Null if no specific filter was applied or notification passed without filtering
     */
    val appliedFilterId: String? = null,

    /**
     * AI processing state
     */
    val aiProcessingStatus: AIProcessingStatus,

    /**
     * AI explanation of changes made during processing (null if not processed)
     */
    val aiReasoning: String? = null,

    /**
     * Original message before AI refactoring (null if AI not applied)
     */
    val originalMessage: String? = null,

    /**
     * Channels notification was forwarded to
     */
    val forwardedChannels: List<ForwardingChannel> = emptyList(),

    /**
     * Notification creation timestamp (Unix milliseconds)
     */
    val createdAt: Long,

    /**
     * Last update timestamp (Unix milliseconds)
     */
    val updatedAt: Long,

    /**
     * Soft delete timestamp (null = not deleted, Unix milliseconds)
     */
    val deletedAt: Long? = null,

    /**
     * Last time user viewed this notification (Unix milliseconds)
     */
    val lastAccessedAt: Long,

    /**
     * Days to retain notification locally before cleanup
     */
    val retentionPeriodDays: Int = 7,

    /**
     * Whether notification is from backend (FCM, WebSocket, API sync)
     *
     * true: Notification from backend - message is already plaintext, no encryption needed
     * false: Notification captured locally (NotificationListenerService) - needs local encryption
     *
     * This field determines encryption behavior:
     * - Backend notifications are stored as plaintext (already decrypted by backend)
     * - Local notifications are encrypted before storage using Android Keystore
     */
    val isFromBackend: Boolean = false
) {
    /**
     * Check if notification is soft-deleted
     */
    val isDeleted: Boolean
        get() = deletedAt != null

    /**
     * Check if notification was processed by AI
     */
    val isAIProcessed: Boolean
        get() = aiProcessingStatus == AIProcessingStatus.PROCESSED

    /**
     * Check if notification was filtered out
     *
     * This checks the `filteredOut` field which represents the final filtering decision
     * from the backend, including user-defined filters. Do NOT check `filteringStatus`
     * because a notification can have `filteringStatus = PASSED` (passed AI filter)
     * but still be `filteredOut = true` (matched user filter rule).
     */
    val isFiltered: Boolean
        get() = filteredOut

    /**
     * Get friendly source app name (e.g., "WhatsApp" instead of "com.whatsapp")
     *
     * **Format Handling**:
     * - If sourceApp contains "|", split and use first part (friendly name)
     * - Otherwise, use naive capitalization of last segment
     *
     * **Examples**:
     * - "WhatsApp|com.whatsapp" → "WhatsApp"
     * - "com.whatsapp" → "Whatsapp"
     * - "Gmail|com.google.android.gm" → "Gmail"
     */
    val friendlySourceApp: String?
        get() = AppNameParser.getFriendlyName(sourceApp)

    /**
     * Get package name from sourceApp field (handles enhanced format)
     *
     * **Format Handling**:
     * - If sourceApp contains "|", return second part (package name)
     * - Otherwise, return sourceApp as-is
     *
     * **Examples**:
     * - "WhatsApp|com.whatsapp" → "com.whatsapp"
     * - "com.whatsapp" → "com.whatsapp"
     * - "Gmail|com.google.android.gm" → "com.google.android.gm"
     */
    val packageName: String?
        get() = AppNameParser.getPackageName(sourceApp)

    /**
     * Get message preview (first 100 characters)
     */
    val messagePreview: String
        get() = if (message.length > 100) {
            message.substring(0, 100) + "..."
        } else {
            message
        }

    /**
     * Check if notification is recent (created within last hour)
     */
    val isRecent: Boolean
        get() = (System.currentTimeMillis() - createdAt) < 3600_000L

    /**
     * Get age in hours
     */
    val ageHours: Long
        get() = (System.currentTimeMillis() - createdAt) / 3600_000L
}
