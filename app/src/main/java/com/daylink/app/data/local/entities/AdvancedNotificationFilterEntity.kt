package com.daylink.app.data.local.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Advanced notification filter entity for sophisticated filtering criteria.
 *
 * Supports multiple filter criteria types:
 * - Text pattern (contains or regex)
 * - Source app (package name or friendly name)
 * - Date range (start/end timestamps)
 * - Days of week (multiple selection)
 * - Source type (Android system, API/CLI, Daylink internal)
 *
 * Filters are workspace-scoped and have priority-based conflict resolution.
 * When multiple filters match, highest priority wins. Equal priority: DENY beats ACCEPT.
 */
@Entity(
    tableName = "advanced_notification_filters",
    indices = [
        Index(value = ["workspace_id", "priority"], name = "idx_adv_filters_workspace_priority"),
        Index(value = ["workspace_id", "is_enabled"], name = "idx_adv_filters_workspace_enabled"),
        Index(value = ["user_id"], name = "idx_adv_filters_user"),
        Index(value = ["created_at"], name = "idx_adv_filters_created")
    ]
)
data class AdvancedNotificationFilterEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,  // UUID

    @ColumnInfo(name = "workspace_id")
    val workspaceId: String,  // UUID

    @ColumnInfo(name = "user_id")
    val userId: String,  // UUID - references user from backend (no local FK)

    @ColumnInfo(name = "name")
    val name: String,  // User-friendly name (max 100 chars)

    @ColumnInfo(name = "description")
    val description: String?,  // Optional user notes

    @ColumnInfo(name = "action")
    val action: String,  // "accept" or "deny"

    @ColumnInfo(name = "priority")
    val priority: Int,  // 1-10 (CHECK constraint: priority >= 1 AND priority <= 10)

    @ColumnInfo(name = "is_enabled", defaultValue = "1")
    val isEnabled: Boolean = true,  // Filter enabled/disabled

    // Criteria fields (nullable, ALL non-null criteria must match)
    @ColumnInfo(name = "text_pattern")
    val textPattern: String?,  // Text to search in message

    @ColumnInfo(name = "text_pattern_type")
    val textPatternType: String?,  // "contains" or "regex"

    @ColumnInfo(name = "source_app_package")
    val sourceAppPackage: String?,  // Package name (e.g., "com.whatsapp")

    @ColumnInfo(name = "source_app_name")
    val sourceAppName: String?,  // Friendly name (e.g., "WhatsApp")

    @ColumnInfo(name = "date_range_start")
    val dateRangeStart: Long?,  // Unix timestamp (milliseconds)

    @ColumnInfo(name = "date_range_end")
    val dateRangeEnd: Long?,  // Unix timestamp (milliseconds)

    @ColumnInfo(name = "days_of_week")
    val daysOfWeek: String?,  // JSON array: ["monday", "friday"]

    @ColumnInfo(name = "source_type")
    val sourceType: String?,  // "android_system" | "cli_api" | "daylink_internal"

    // Metadata
    @ColumnInfo(name = "created_at")
    val createdAt: Long,

    @ColumnInfo(name = "updated_at")
    val updatedAt: Long,

    @ColumnInfo(name = "deleted_at")
    val deletedAt: Long?  // Soft delete
) {
    /**
     * Check if filter has at least one criterion defined
     */
    fun hasAnyCriteria(): Boolean {
        return textPattern != null ||
               sourceAppPackage != null ||
               (dateRangeStart != null && dateRangeEnd != null) ||
               daysOfWeek != null ||
               sourceType != null
    }
}
