// data/local/entities/ForwardingSettingsEntity.kt
package com.daylink.app.data.local.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey

/**
 * Room entity for workspace-level notification forwarding configuration
 *
 * **Feature**: 033 - Android Notifications System
 * **Phase**: 2 - Foundational Infrastructure (T011)
 *
 * Stores enabled/disabled status for each forwarding channel.
 *
 * **Validation**: At least one channel must be enabled (prevent all channels disabled)
 *
 * **Channels**:
 * - mobile_notification: Forward to mobile notification channel
 * - mobile_voice: Forward to mobile voice (TTS) channel
 * - browser: Forward to browser notification channel
 *
 * **Relationships**:
 * - One-to-One with WorkspaceEntity (workspaceId)
 *
 * @see WorkspaceEntity Parent workspace
 * @see WorkspaceSettingsDao DAO for settings operations
 */
@Entity(
    tableName = "forwarding_settings",
    foreignKeys = [
        ForeignKey(
            entity = WorkspaceEntity::class,
            parentColumns = ["id"],
            childColumns = ["workspace_id"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class ForwardingSettingsEntity(
    /**
     * Foreign key to workspaces.id (UUID format)
     */
    @PrimaryKey
    @ColumnInfo(name = "workspace_id")
    val workspaceId: String,

    /**
     * Forward to mobile notification channel
     *
     * Default: true
     */
    @ColumnInfo(name = "mobile_notification_enabled")
    val mobileNotificationEnabled: Boolean = true,

    /**
     * Forward to mobile voice (TTS) channel
     *
     * Default: false (opt-in feature)
     */
    @ColumnInfo(name = "mobile_voice_enabled")
    val mobileVoiceEnabled: Boolean = false,

    /**
     * Forward to browser notification channel
     *
     * Default: false (requires browser connection)
     */
    @ColumnInfo(name = "browser_enabled")
    val browserEnabled: Boolean = false,

    /**
     * Last update timestamp (Unix milliseconds)
     */
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long
)
