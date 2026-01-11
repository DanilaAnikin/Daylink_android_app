package com.daylink.app.ui.utils

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.daylink.app.domain.models.AIProcessingStatus
import com.daylink.app.domain.models.FilteringStatus
import com.daylink.app.domain.models.SyncStatus

/**
 * Utility functions for notification display (Phase 22, Task T174).
 *
 * Provides:
 * - Human-readable labels for enum values
 * - Color coding for status badges
 * - Formatting helpers for notification metadata
 *
 * **Requirements:**
 * - SC-011: Display all notification metadata fields
 * - FR-014: Human-readable enum labels
 *
 * **Enum Label Mappings:**
 * - FilteringStatus: PASSED → "Passed", FILTERED_AI → "Filtered (AI)", etc.
 * - AiProcessingStatus: NOT_PROCESSED → "Not Processed", PROCESSED → "Processed", etc.
 * - SyncStatus: PENDING → "Pending", SYNCED → "Synced", FAILED → "Failed"
 *
 * @see FilteringStatus
 * @see AiProcessingStatus
 * @see SyncStatus
 */
object NotificationUtils {

    // ============================================================================
    // FilteringStatus Labels
    // ============================================================================

    /**
     * Get human-readable label for FilteringStatus enum.
     *
     * **Mappings:**
     * - PASSED → "Passed"
     * - FILTERED_WHITELIST → "Filtered (Whitelist)"
     * - FILTERED_BLACKLIST → "Filtered (Blacklist)"
     * - FILTERED_AI → "Filtered (AI)"
     *
     * @param status FilteringStatus enum value
     * @return Human-readable label
     */
    fun getFilteringStatusLabel(status: FilteringStatus): String {
        return when (status) {
            FilteringStatus.PASSED -> "Passed"
            FilteringStatus.FILTERED_WHITELIST -> "Filtered (Whitelist)"
            FilteringStatus.FILTERED_BLACKLIST -> "Filtered (Blacklist)"
            FilteringStatus.FILTERED_AI -> "Filtered (AI)"
        }
    }

    /**
     * Get color for FilteringStatus badge.
     *
     * @param status FilteringStatus enum value
     * @return Color for badge
     */
    @Composable
    fun getFilteringStatusColor(status: FilteringStatus): Color {
        return when (status) {
            FilteringStatus.PASSED -> MaterialTheme.colorScheme.primary
            FilteringStatus.FILTERED_WHITELIST -> MaterialTheme.colorScheme.secondary
            FilteringStatus.FILTERED_BLACKLIST -> MaterialTheme.colorScheme.error
            FilteringStatus.FILTERED_AI -> MaterialTheme.colorScheme.tertiary
        }
    }

    // ============================================================================
    // AiProcessingStatus Labels
    // ============================================================================

    /**
     * Get human-readable label for AIProcessingStatus enum.
     *
     * **Mappings:**
     * - NOT_PROCESSED → "Not Processed"
     * - PROCESSING → "Processing"
     * - PROCESSED → "Processed"
     * - TIMEOUT → "Timeout"
     * - ERROR → "Error"
     *
     * @param status AIProcessingStatus enum value
     * @return Human-readable label
     */
    fun getAiProcessingStatusLabel(status: AIProcessingStatus): String {
        return when (status) {
            AIProcessingStatus.NOT_PROCESSED -> "Not Processed"
            AIProcessingStatus.PROCESSING -> "Processing"
            AIProcessingStatus.PROCESSED -> "Processed"
            AIProcessingStatus.TIMEOUT -> "Timeout"
            AIProcessingStatus.ERROR -> "Error"
        }
    }

    /**
     * Get color for AIProcessingStatus badge.
     *
     * @param status AIProcessingStatus enum value
     * @return Color for badge
     */
    @Composable
    fun getAiProcessingStatusColor(status: AIProcessingStatus): Color {
        return when (status) {
            AIProcessingStatus.NOT_PROCESSED -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
            AIProcessingStatus.PROCESSING -> MaterialTheme.colorScheme.tertiary
            AIProcessingStatus.PROCESSED -> MaterialTheme.colorScheme.primary
            AIProcessingStatus.TIMEOUT -> Color(0xFFFF9800) // Orange
            AIProcessingStatus.ERROR -> MaterialTheme.colorScheme.error
        }
    }

    // ============================================================================
    // SyncStatus Labels
    // ============================================================================

    /**
     * Get human-readable label for SyncStatus enum.
     *
     * **Mappings:**
     * - PENDING → "Pending"
     * - SYNCED → "Synced"
     * - FAILED → "Failed"
     * - ABANDONED → "Abandoned"
     *
     * @param status SyncStatus enum value
     * @return Human-readable label
     */
    fun getSyncStatusLabel(status: SyncStatus): String {
        return when (status) {
            SyncStatus.PENDING -> "Pending"
            SyncStatus.SYNCED -> "Synced"
            SyncStatus.FAILED -> "Failed"
            SyncStatus.ABANDONED -> "Abandoned"
        }
    }

    /**
     * Get color for SyncStatus badge.
     *
     * @param status SyncStatus enum value
     * @return Color for badge
     */
    @Composable
    fun getSyncStatusColor(status: SyncStatus): Color {
        return when (status) {
            SyncStatus.PENDING -> MaterialTheme.colorScheme.tertiary
            SyncStatus.SYNCED -> MaterialTheme.colorScheme.primary
            SyncStatus.FAILED -> MaterialTheme.colorScheme.error
            SyncStatus.ABANDONED -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
        }
    }

    // ============================================================================
    // Formatting Helpers
    // ============================================================================

    /**
     * Format list of strings as comma-separated string.
     *
     * Used for:
     * - forwarding_destinations: ["email", "slack", "telegram"]
     * - tags: ["urgent", "work", "meeting"]
     *
     * @param items List of strings
     * @return Comma-separated string, or "None" if empty
     */
    fun formatStringList(items: List<String>): String {
        return if (items.isEmpty()) {
            "None"
        } else {
            items.joinToString(", ")
        }
    }

    /**
     * Format map of strings as key-value pairs.
     *
     * Used for:
     * - forwarding_status: {"email": "sent", "slack": "pending"}
     *
     * @param map Map of string keys to any values
     * @return Formatted string with key-value pairs
     */
    fun formatStringMap(map: Map<String, Any>): String {
        return if (map.isEmpty()) {
            "None"
        } else {
            map.entries.joinToString(separator = "\n") { (key, value) ->
                "$key: $value"
            }
        }
    }

    /**
     * Truncate message to specified length with ellipsis.
     *
     * @param message Message content
     * @param maxLength Maximum length (default 200 characters)
     * @return Truncated message with "..." if longer than maxLength
     */
    fun truncateMessage(message: String, maxLength: Int = 200): String {
        return if (message.length > maxLength) {
            message.take(maxLength) + "..."
        } else {
            message
        }
    }

    /**
     * Check if notification is filtered (not PASSED).
     *
     * @param status FilteringStatus enum value
     * @return true if notification was filtered
     */
    fun isFiltered(status: FilteringStatus): Boolean {
        return status != FilteringStatus.PASSED
    }

    /**
     * Check if AI processing completed successfully.
     *
     * @param status AIProcessingStatus enum value
     * @return true if AI processing is complete (PROCESSED)
     */
    fun isAiProcessed(status: AIProcessingStatus): Boolean {
        return status == AIProcessingStatus.PROCESSED
    }

    /**
     * Get severity level for notification (for sorting/prioritization).
     *
     * Higher severity = more important.
     *
     * @param filteringStatus FilteringStatus
     * @param aiProcessingStatus AIProcessingStatus
     * @return Severity level (0-10, higher = more severe)
     */
    fun getNotificationSeverity(
        filteringStatus: FilteringStatus,
        aiProcessingStatus: AIProcessingStatus
    ): Int {
        var severity = 5 // Default severity

        // Adjust for filtering status
        when (filteringStatus) {
            FilteringStatus.PASSED -> severity += 2 // Passed notifications more important
            FilteringStatus.FILTERED_AI -> severity -= 2 // AI filtered less important
            FilteringStatus.FILTERED_BLACKLIST -> severity -= 3 // Blacklist filtered least important
            FilteringStatus.FILTERED_WHITELIST -> severity += 1 // Whitelist approved more important
        }

        // Adjust for AI processing status
        when (aiProcessingStatus) {
            AIProcessingStatus.PROCESSED -> severity += 1 // AI analyzed = more context
            AIProcessingStatus.ERROR -> severity -= 1 // Processing error
            AIProcessingStatus.TIMEOUT -> severity -= 1 // Timeout
            else -> {} // No adjustment for NOT_PROCESSED, PROCESSING
        }

        return severity.coerceIn(0, 10)
    }
}
