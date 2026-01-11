// data/local/entities/FilteringRulesEntity.kt
package com.daylink.app.data.local.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey

/**
 * Room entity for workspace-level notification filtering configuration
 *
 * **Feature**: 033 - Android Notifications System
 * **Phase**: 2 - Foundational Infrastructure (T010)
 *
 * Stores app whitelist/blacklist and text pattern whitelist/blacklist for notification filtering.
 *
 * **Filtering Logic**:
 * 1. If filteringEnabled = false → PASS (skip filtering)
 * 2. Check text patterns:
 *    - If textWhitelist matches → PASS (override app blacklist)
 *    - If textBlacklist matches → FILTER
 * 3. Check app patterns:
 *    - If appWhitelist matches → PASS
 *    - If appBlacklist matches → FILTER
 * 4. Default → PASS (no rule matched)
 *
 * **Whitelist Precedence**: Text whitelist overrides all blacklists (app + text)
 *
 * **Pattern Matching**: Case-insensitive substring matching
 *
 * **Relationships**:
 * - One-to-One with WorkspaceEntity (workspaceId)
 *
 * @see WorkspaceEntity Parent workspace
 * @see WorkspaceSettingsDao DAO for settings operations
 */
@Entity(
    tableName = "filtering_rules",
    foreignKeys = [
        ForeignKey(
            entity = WorkspaceEntity::class,
            parentColumns = ["id"],
            childColumns = ["workspace_id"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class FilteringRulesEntity(
    /**
     * Foreign key to workspaces.id (UUID format)
     */
    @PrimaryKey
    @ColumnInfo(name = "workspace_id")
    val workspaceId: String,

    /**
     * Whether filtering is active
     *
     * - true: Apply filtering rules
     * - false: Pass all notifications (skip filtering)
     */
    @ColumnInfo(name = "filtering_enabled")
    val filteringEnabled: Boolean = false,

    /**
     * JSON array of app package names to always pass
     *
     * Example: ["com.whatsapp", "com.slack"]
     * Stored as JSON string, parsed by TypeConverter
     */
    @ColumnInfo(name = "app_whitelist")
    val appWhitelist: String = "[]",

    /**
     * JSON array of app package names to always filter
     *
     * Example: ["com.facebook.katana", "com.twitter.android"]
     * Stored as JSON string, parsed by TypeConverter
     */
    @ColumnInfo(name = "app_blacklist")
    val appBlacklist: String = "[]",

    /**
     * JSON array of text patterns to always pass (case-insensitive substring)
     *
     * Example: ["urgent", "password reset"]
     * Stored as JSON string, parsed by TypeConverter
     */
    @ColumnInfo(name = "text_whitelist")
    val textWhitelist: String = "[]",

    /**
     * JSON array of text patterns to always filter (case-insensitive substring)
     *
     * Example: ["promotional", "sale"]
     * Stored as JSON string, parsed by TypeConverter
     */
    @ColumnInfo(name = "text_blacklist")
    val textBlacklist: String = "[]",

    /**
     * Last update timestamp (Unix milliseconds)
     */
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long
)
