// data/local/entities/NotificationEntity.kt
package com.daylink.app.data.local.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Room entity for notifications with encryption support
 *
 * **Feature**: 033 - Android Notifications System
 * **Phase**: 2 - Foundational Infrastructure (T006)
 *
 * Represents a notification with full metadata including filtering, AI processing,
 * and forwarding status. Message content is stored encrypted (AES-256-GCM).
 *
 * **Indexes**:
 * - Primary: id
 * - Composite: (workspaceId, createdAt DESC) for fast workspace-scoped chronological queries
 * - Composite: (workspaceId, filteringStatus) for filter toggle
 * - Single: lastAccessedAt ASC for LRU cleanup queries
 *
 * **Relationships**:
 * - Many-to-One with WorkspaceEntity (workspaceId)
 * - One-to-One with NotificationSyncStateEntity
 * - One-to-Many with ForwardingStatusEntity
 *
 * @see NotificationFtsEntity Full-text search support
 * @see NotificationSyncStateEntity Sync state tracking
 * @see ForwardingStatusEntity Channel forwarding status
 */
@Entity(
    tableName = "notifications",
    indices = [
        Index(value = ["workspace_id", "created_at"], name = "idx_notifications_workspace_created"),
        Index(value = ["workspace_id", "filtering_status"], name = "idx_notifications_workspace_filtering"),
        Index(value = ["last_accessed_at"], name = "idx_notifications_last_accessed"),
        Index(value = ["applied_filter_id"], name = "idx_notifications_applied_filter")
    ]
)
data class NotificationEntity(
    /**
     * Unique notification identifier (UUID format, generated server-side)
     */
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,

    /**
     * Workspace this notification belongs to (UUID format)
     */
    @ColumnInfo(name = "workspace_id")
    val workspaceId: String,

    /**
     * Encrypted message content (AES-256-GCM with Android Keystore)
     *
     * Storage format: ByteArray containing IV || ciphertext || GCM tag
     * Encryption handled by NotificationEncryptionManager
     */
    @ColumnInfo(name = "encrypted_message", typeAffinity = ColumnInfo.BLOB)
    val encryptedMessage: ByteArray,

    /**
     * Plaintext sanitized content for full-text search
     *
     * Max length: 10,000 characters (truncated if longer)
     * Sensitive data removed: passwords, tokens, API keys, credit cards
     */
    @ColumnInfo(name = "searchable_content")
    val searchableContent: String,

    /**
     * App package name that generated notification (e.g., "com.whatsapp")
     * Nullable for non-app sources (voice, browser, API)
     */
    @ColumnInfo(name = "source_app")
    val sourceApp: String? = null,

    /**
     * Channel notification was received from
     *
     * Valid values: mobile_notification, mobile_voice, browser, api
     */
    @ColumnInfo(name = "source_channel")
    val sourceChannel: String,

    /**
     * Filtering result
     *
     * Valid values: passed, filtered_whitelist, filtered_blacklist, filtered_ai
     */
    @ColumnInfo(name = "filtering_status")
    val filteringStatus: String,

    /**
     * Human-readable reason for filtering (nullable if passed)
     *
     * Example: "App on blacklist: Facebook", "Text pattern matched: promotional"
     */
    @ColumnInfo(name = "filtering_reason")
    val filteringReason: String? = null,

    /**
     * Whether notification was filtered out by advanced filters
     * When true, notification should not be shown to the user
     */
    @ColumnInfo(name = "filtered_out")
    val filteredOut: Boolean = false,

    /**
     * ID of the notification filter that was applied (UUID format, nullable)
     * Null if no specific filter was applied or notification passed without filtering
     */
    @ColumnInfo(name = "applied_filter_id")
    val appliedFilterId: String? = null,

    /**
     * AI processing state
     *
     * Valid values: not_processed, processing, processed, timeout, error
     */
    @ColumnInfo(name = "ai_processing_status")
    val aiProcessingStatus: String,

    /**
     * AI explanation of changes made during processing (nullable if not processed)
     */
    @ColumnInfo(name = "ai_reasoning")
    val aiReasoning: String? = null,

    /**
     * Original message before AI refactoring (nullable, only set if AI processed)
     * Stored as plaintext (not encrypted) for comparison purposes
     */
    @ColumnInfo(name = "original_message")
    val originalMessage: String? = null,

    /**
     * JSON array of channels notification was forwarded to
     *
     * Example: ["browser", "mobile_voice"]
     * Stored as JSON string, parsed by TypeConverter
     */
    @ColumnInfo(name = "forwarded_channels")
    val forwardedChannels: String = "[]",

    /**
     * Notification creation timestamp (Unix milliseconds, server-side)
     */
    @ColumnInfo(name = "created_at")
    val createdAt: Long,

    /**
     * Last update timestamp (Unix milliseconds)
     */
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long,

    /**
     * Soft delete timestamp (nullable, Unix milliseconds)
     * null = not deleted
     */
    @ColumnInfo(name = "deleted_at")
    val deletedAt: Long? = null,

    /**
     * Last time user viewed this notification (Unix milliseconds)
     * Used for LRU cleanup logic
     */
    @ColumnInfo(name = "last_accessed_at")
    val lastAccessedAt: Long,

    /**
     * Days to retain notification locally before cleanup
     * Default: 7 days
     */
    @ColumnInfo(name = "retention_period_days")
    val retentionPeriodDays: Int = 7,

    /**
     * Whether notification is from backend (FCM, WebSocket, API sync)
     *
     * true (1): Notification from backend - message is already plaintext, no encryption needed
     * false (0): Notification captured locally (NotificationListenerService) - needs local encryption
     *
     * This field determines encryption behavior:
     * - Backend notifications (true): encryptedMessage field contains plaintext
     * - Local notifications (false): encryptedMessage field contains AES-256-GCM encrypted data
     *
     * Default: false for backward compatibility with existing locally-captured notifications
     */
    @ColumnInfo(name = "is_from_backend")
    val isFromBackend: Boolean = false
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as NotificationEntity

        if (id != other.id) return false
        if (workspaceId != other.workspaceId) return false
        if (!encryptedMessage.contentEquals(other.encryptedMessage)) return false
        if (searchableContent != other.searchableContent) return false
        if (sourceApp != other.sourceApp) return false
        if (sourceChannel != other.sourceChannel) return false
        if (filteringStatus != other.filteringStatus) return false
        if (filteringReason != other.filteringReason) return false
        if (filteredOut != other.filteredOut) return false
        if (appliedFilterId != other.appliedFilterId) return false
        if (aiProcessingStatus != other.aiProcessingStatus) return false
        if (aiReasoning != other.aiReasoning) return false
        if (originalMessage != other.originalMessage) return false
        if (forwardedChannels != other.forwardedChannels) return false
        if (createdAt != other.createdAt) return false
        if (updatedAt != other.updatedAt) return false
        if (deletedAt != other.deletedAt) return false
        if (lastAccessedAt != other.lastAccessedAt) return false
        if (retentionPeriodDays != other.retentionPeriodDays) return false
        if (isFromBackend != other.isFromBackend) return false

        return true
    }

    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + workspaceId.hashCode()
        result = 31 * result + encryptedMessage.contentHashCode()
        result = 31 * result + searchableContent.hashCode()
        result = 31 * result + (sourceApp?.hashCode() ?: 0)
        result = 31 * result + sourceChannel.hashCode()
        result = 31 * result + filteringStatus.hashCode()
        result = 31 * result + (filteringReason?.hashCode() ?: 0)
        result = 31 * result + filteredOut.hashCode()
        result = 31 * result + (appliedFilterId?.hashCode() ?: 0)
        result = 31 * result + aiProcessingStatus.hashCode()
        result = 31 * result + (aiReasoning?.hashCode() ?: 0)
        result = 31 * result + (originalMessage?.hashCode() ?: 0)
        result = 31 * result + forwardedChannels.hashCode()
        result = 31 * result + createdAt.hashCode()
        result = 31 * result + updatedAt.hashCode()
        result = 31 * result + (deletedAt?.hashCode() ?: 0)
        result = 31 * result + lastAccessedAt.hashCode()
        result = 31 * result + retentionPeriodDays
        result = 31 * result + isFromBackend.hashCode()
        return result
    }
}
