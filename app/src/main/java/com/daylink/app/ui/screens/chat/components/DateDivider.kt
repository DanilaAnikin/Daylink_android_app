// ui/screens/chat/components/DateDivider.kt
package com.daylink.app.ui.screens.chat.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Date divider for chronological organization
 *
 * Shows date label with divider lines on both sides.
 * Used to separate messages by day in conversation view.
 *
 * ## Feature 096: Android Chat Frontend
 * Real-time messaging with offline-first architecture.
 *
 * ## Features (T036)
 * - Smart date formatting:
 *   - "Today" for current day
 *   - "Yesterday" for previous day
 *   - "MMM d" for this year (e.g., "Jan 5")
 *   - "MMM d, yyyy" for other years (e.g., "Dec 25, 2024")
 * - Centered text with divider lines
 *
 * ## Usage
 * ```kotlin
 * DateDivider(timestamp = message.timestamp)
 * ```
 *
 * @param timestamp Unix timestamp (milliseconds)
 * @param modifier Compose modifier
 */
@Composable
fun DateDivider(
    timestamp: Long,
    modifier: Modifier = Modifier
) {
    val dateText = formatDate(timestamp)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Left divider
        HorizontalDivider(
            modifier = Modifier.weight(1f),
            color = MaterialTheme.colorScheme.outlineVariant
        )

        // Date text
        Text(
            text = dateText,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp)
        )

        // Right divider
        HorizontalDivider(
            modifier = Modifier.weight(1f),
            color = MaterialTheme.colorScheme.outlineVariant
        )
    }
}

/**
 * Format timestamp as date string with smart formatting
 *
 * ## Format Rules (FR-014)
 * - "Today" for current day
 * - "Yesterday" for previous day
 * - "MMM d" for this year (e.g., "Jan 5")
 * - "MMM d, yyyy" for other years (e.g., "Dec 25, 2024")
 *
 * @param timestamp Unix timestamp (milliseconds)
 * @return Formatted date string
 */
private fun formatDate(timestamp: Long): String {
    val messageDate = Calendar.getInstance().apply {
        time = Date(timestamp)
    }
    val today = Calendar.getInstance()
    val yesterday = Calendar.getInstance().apply {
        add(Calendar.DAY_OF_YEAR, -1)
    }

    return when {
        // Same day as today
        isSameDay(messageDate, today) -> "Today"

        // Same day as yesterday
        isSameDay(messageDate, yesterday) -> "Yesterday"

        // Same year as today
        messageDate.get(Calendar.YEAR) == today.get(Calendar.YEAR) -> {
            SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(timestamp))
        }

        // Different year
        else -> {
            SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(timestamp))
        }
    }
}

/**
 * Check if two Calendar instances represent the same day
 */
private fun isSameDay(cal1: Calendar, cal2: Calendar): Boolean {
    return cal1.get(Calendar.YEAR) == cal2.get(Calendar.YEAR) &&
            cal1.get(Calendar.DAY_OF_YEAR) == cal2.get(Calendar.DAY_OF_YEAR)
}
