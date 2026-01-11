package com.daylink.app.util

/**
 * TimeFormatter - Utility for formatting timestamps to human-readable strings
 *
 * Provides relative time formatting for last synced timestamps
 * Example outputs:
 * - "Just now" (< 1 minute ago)
 * - "5 minutes ago"
 * - "2 hours ago"
 * - "Yesterday"
 * - "3 days ago"
 * - "Jan 15" (> 7 days ago)
 *
 * Usage:
 * ```kotlin
 * val lastSynced = TimeFormatter.formatRelativeTime(timestamp)
 * Text("Last synced: $lastSynced")
 * ```
 */
object TimeFormatter {

    /**
     * Format timestamp to relative time string
     *
     * @param timestamp Unix timestamp in milliseconds, or null if never synced
     * @return Human-readable relative time string
     */
    fun formatRelativeTime(timestamp: Long?): String {
        if (timestamp == null) {
            return "Never synced"
        }

        val now = System.currentTimeMillis()
        val diffMs = now - timestamp

        return when {
            diffMs < 0 -> "Just now" // Future timestamp (clock skew)
            diffMs < 60_000 -> "Just now" // < 1 minute
            diffMs < 3600_000 -> {
                val minutes = diffMs / 60_000
                "${minutes}m ago"
            }
            diffMs < 86400_000 -> {
                val hours = diffMs / 3600_000
                "${hours}h ago"
            }
            diffMs < 172800_000 -> "Yesterday" // < 2 days
            diffMs < 604800_000 -> {
                val days = diffMs / 86400_000
                "${days}d ago"
            }
            else -> {
                // Format as date: "Jan 15"
                val date = java.util.Date(timestamp)
                java.text.SimpleDateFormat("MMM d", java.util.Locale.getDefault()).format(date)
            }
        }
    }

    /**
     * Format timestamp to full date-time string
     *
     * @param timestamp Unix timestamp in milliseconds
     * @return Formatted date-time string "Jan 15, 2025 3:45 PM"
     */
    fun formatFullDateTime(timestamp: Long): String {
        val date = java.util.Date(timestamp)
        val formatter = java.text.SimpleDateFormat("MMM d, yyyy h:mm a", java.util.Locale.getDefault())
        return formatter.format(date)
    }

    /**
     * Format sync status with color indicator
     *
     * Returns pair of (message, isStale) for UI styling
     * Stale = not synced in last 24 hours
     *
     * @param lastSyncedAt Unix timestamp in milliseconds, or null
     * @return Pair<String, Boolean> - (message, isStale)
     */
    fun formatSyncStatus(lastSyncedAt: Long?): Pair<String, Boolean> {
        if (lastSyncedAt == null) {
            return Pair("Not synced", true)
        }

        val now = System.currentTimeMillis()
        val diffMs = now - lastSyncedAt
        val isStale = diffMs > 86400_000 // > 24 hours

        val relativeTime = formatRelativeTime(lastSyncedAt)
        return Pair("Last synced: $relativeTime", isStale)
    }
}
