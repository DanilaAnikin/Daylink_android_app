// ui/utils/TimestampFormatter.kt
package com.daylink.app.ui.utils

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Utility for consistent timestamp formatting across chat UI
 *
 * Provides standardized timestamp formatting for messages and UI elements.
 *
 * ## Feature 096: Android Chat Frontend - Phase 9 (T097)
 * Consistent timestamp display following Material Design best practices.
 *
 * ## Formatting Rules (FR-014)
 * - Today: "HH:mm" (e.g., "14:30")
 * - Yesterday: "Yesterday HH:mm" (e.g., "Yesterday 14:30")
 * - This year: "MMM d" (e.g., "Jan 5")
 * - Other years: "MMM d, yyyy" (e.g., "Jan 5, 2025")
 *
 * ## Usage
 * ```kotlin
 * val timestamp = System.currentTimeMillis()
 * val formatted = TimestampFormatter.format(timestamp)
 * // Returns: "14:30" for today, "Yesterday 14:30" for yesterday, etc.
 * ```
 *
 * @see ChatMessageEntity
 * @see MessageBubble
 */
object TimestampFormatter {
    private val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())
    private val dateThisYearFormat = SimpleDateFormat("MMM d", Locale.getDefault())
    private val dateOtherYearFormat = SimpleDateFormat("MMM d, yyyy", Locale.getDefault())

    /**
     * Format timestamp according to FR-014 rules
     *
     * @param timestamp Unix timestamp in milliseconds
     * @return Formatted timestamp string
     */
    fun format(timestamp: Long): String {
        val date = Date(timestamp)
        val calendar = Calendar.getInstance()
        val now = calendar.timeInMillis

        // Get calendar instances for comparison
        val messageCalendar = Calendar.getInstance().apply {
            time = date
        }
        val todayCalendar = Calendar.getInstance()

        // Check if same day
        if (isSameDay(messageCalendar, todayCalendar)) {
            // Today: "HH:mm"
            return timeFormat.format(date)
        }

        // Check if yesterday
        val yesterdayCalendar = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, -1)
        }
        if (isSameDay(messageCalendar, yesterdayCalendar)) {
            // Yesterday: "Yesterday HH:mm"
            return "Yesterday ${timeFormat.format(date)}"
        }

        // Check if same year
        if (messageCalendar.get(Calendar.YEAR) == todayCalendar.get(Calendar.YEAR)) {
            // This year: "MMM d"
            return dateThisYearFormat.format(date)
        }

        // Other years: "MMM d, yyyy"
        return dateOtherYearFormat.format(date)
    }

    /**
     * Format timestamp for message bubbles (includes time for yesterday)
     *
     * Same as format() but optimized for message display.
     *
     * @param timestamp Unix timestamp in milliseconds
     * @return Formatted timestamp string
     */
    fun formatMessage(timestamp: Long): String {
        return format(timestamp)
    }

    /**
     * Format timestamp for date dividers (no time component)
     *
     * Formats timestamp for use in date divider headers.
     * Excludes time component for cleaner display.
     *
     * @param timestamp Unix timestamp in milliseconds
     * @return Formatted date string
     */
    fun formatDateDivider(timestamp: Long): String {
        val date = Date(timestamp)
        val messageCalendar = Calendar.getInstance().apply {
            time = date
        }
        val todayCalendar = Calendar.getInstance()

        // Check if same day
        if (isSameDay(messageCalendar, todayCalendar)) {
            return "Today"
        }

        // Check if yesterday
        val yesterdayCalendar = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, -1)
        }
        if (isSameDay(messageCalendar, yesterdayCalendar)) {
            return "Yesterday"
        }

        // Check if same year
        if (messageCalendar.get(Calendar.YEAR) == todayCalendar.get(Calendar.YEAR)) {
            // This year: "MMM d"
            return dateThisYearFormat.format(date)
        }

        // Other years: "MMM d, yyyy"
        return dateOtherYearFormat.format(date)
    }

    /**
     * Format relative time (e.g., "5 minutes ago", "2 hours ago")
     *
     * Provides human-readable relative time for recent timestamps.
     * Falls back to standard format for older timestamps.
     *
     * @param timestamp Unix timestamp in milliseconds
     * @return Relative time string
     */
    fun formatRelative(timestamp: Long): String {
        val now = System.currentTimeMillis()
        val diff = now - timestamp

        val seconds = diff / 1000
        val minutes = seconds / 60
        val hours = minutes / 60
        val days = hours / 24

        return when {
            seconds < 60 -> "Just now"
            minutes < 60 -> "$minutes minute${if (minutes != 1L) "s" else ""} ago"
            hours < 24 -> "$hours hour${if (hours != 1L) "s" else ""} ago"
            days < 7 -> "$days day${if (days != 1L) "s" else ""} ago"
            else -> format(timestamp) // Fall back to standard format
        }
    }

    /**
     * Check if two Calendar instances represent the same day
     *
     * @param cal1 First calendar
     * @param cal2 Second calendar
     * @return true if same day, false otherwise
     */
    private fun isSameDay(cal1: Calendar, cal2: Calendar): Boolean {
        return cal1.get(Calendar.YEAR) == cal2.get(Calendar.YEAR) &&
                cal1.get(Calendar.DAY_OF_YEAR) == cal2.get(Calendar.DAY_OF_YEAR)
    }

    /**
     * Format timestamp for short display (time only if today, date otherwise)
     *
     * Compact format for list items and previews.
     *
     * @param timestamp Unix timestamp in milliseconds
     * @return Short formatted string
     */
    fun formatShort(timestamp: Long): String {
        val date = Date(timestamp)
        val messageCalendar = Calendar.getInstance().apply {
            time = date
        }
        val todayCalendar = Calendar.getInstance()

        // Today: show time only
        if (isSameDay(messageCalendar, todayCalendar)) {
            return timeFormat.format(date)
        }

        // Yesterday
        val yesterdayCalendar = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, -1)
        }
        if (isSameDay(messageCalendar, yesterdayCalendar)) {
            return "Yesterday"
        }

        // This year: "MMM d"
        if (messageCalendar.get(Calendar.YEAR) == todayCalendar.get(Calendar.YEAR)) {
            return dateThisYearFormat.format(date)
        }

        // Other years: "MMM d, yyyy"
        return dateOtherYearFormat.format(date)
    }
}
