// ui/notifications/components/NotificationListItem.kt
package com.daylink.app.ui.notifications.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material3.Badge
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.daylink.app.domain.models.FilteringStatus
import com.daylink.app.domain.models.Notification
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.absoluteValue

/**
 * Notification list item component
 *
 * **Feature**: 033 - Android Notifications System
 * **Phase**: 3 - User Story 1: View and Search Notification History (T038)
 *
 * Displays:
 * - App icon (abbreviation)
 * - App name (friendly format)
 * - Message preview (3 lines max)
 * - Timestamp (relative or absolute)
 * - Sync status badge
 * - Filtering status indicator
 *
 * @param notification Notification to display
 * @param onClick Click handler for navigation
 */
@Composable
fun NotificationListItem(
    notification: Notification,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(
            containerColor = if (notification.isFiltered) {
                MaterialTheme.colorScheme.surfaceVariant
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            // Header: Icon + App name + Timestamp
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // App Icon
                val appName = notification.friendlySourceApp ?: notification.sourceChannel.name
                AppIcon(
                    appName = appName,
                    modifier = Modifier.size(40.dp)
                )

                Spacer(modifier = Modifier.width(12.dp))

                // App name or source channel
                Text(
                    text = appName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )

                Spacer(modifier = Modifier.width(8.dp))

                // Timestamp
                Text(
                    text = formatTimestamp(notification.createdAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Message preview (3 lines max)
            Text(
                text = notification.message,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 52.dp) // Align with text start (40dp icon + 12dp spacer)
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Footer: Status badges
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = 52.dp) // Align with text start
            ) {
                // Filtering status badge
                if (notification.isFiltered) {
                    FilteringStatusBadge(
                        status = notification.filteringStatus,
                        modifier = Modifier
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }

                // AI processing badge
                if (notification.isAIProcessed) {
                    Badge(
                        containerColor = MaterialTheme.colorScheme.tertiary
                    ) {
                        Text(
                            text = "AI",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                }

                Spacer(modifier = Modifier.weight(1f))

                // Sync status icon
                SyncStatusIcon(notification = notification)
            }
        }
    }
}

/**
 * App Icon with abbreviation
 */
@Composable
fun AppIcon(
    appName: String,
    modifier: Modifier = Modifier
) {
    val abbreviation = remember(appName) {
        getAppAbbreviation(appName)
    }
    val backgroundColor = remember(appName) {
        getAppColor(appName)
    }

    Box(
        modifier = modifier
            .background(color = backgroundColor, shape = CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = abbreviation,
            color = Color.White,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )
    }
}

/**
 * Get app abbreviation (e.g., "Gmail" -> "GM", "System UI" -> "SU")
 */
fun getAppAbbreviation(appName: String): String {
    val trimmed = appName.trim()
    if (trimmed.isEmpty()) return "??"

    val words = trimmed.split("\\s+".toRegex())
    return if (words.size > 1) {
        // First letter of first 2 words
        (words[0].take(1) + words[1].take(1)).uppercase()
    } else {
        // First 2 letters of single word
        trimmed.take(2).uppercase()
    }
}

/**
 * Get deterministic color for app
 */
fun getAppColor(appName: String): Color {
    val hash = appName.hashCode()
    // Generate pastel/vibrant colors using HSV
    // Hue: 0-360 based on hash
    // Saturation: 0.6 (vibrant but not neon)
    // Value: 0.7 (readable with white text)
    val hue = (hash % 360).absoluteValue.toFloat()
    return Color.hsv(hue, 0.6f, 0.7f)
}

/**
 * Filtering status badge
 */
@Composable
private fun FilteringStatusBadge(
    status: FilteringStatus,
    modifier: Modifier = Modifier
) {
    val (text, color) = when (status) {
        FilteringStatus.FILTERED_BLACKLIST -> "Blocked" to MaterialTheme.colorScheme.error
        FilteringStatus.FILTERED_AI -> "AI Blocked" to MaterialTheme.colorScheme.error
        FilteringStatus.FILTERED_WHITELIST -> "Whitelisted" to MaterialTheme.colorScheme.tertiary
        FilteringStatus.PASSED -> "Passed" to MaterialTheme.colorScheme.primary
    }

    Badge(
        containerColor = color,
        modifier = modifier
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onError // Ensure text is readable on error color
        )
    }
}

/**
 * Sync status icon
 */
@Composable
private fun SyncStatusIcon(notification: Notification) {
    // Note: Sync status is in NotificationSyncState, not Notification
    // For now, we'll show a placeholder icon
    // TODO: Add sync status to Notification domain model or fetch separately

    Icon(
        imageVector = Icons.Default.CloudDone,
        contentDescription = "Synced",
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(16.dp)
    )
}

/**
 * Format timestamp for display
 *
 * Shows relative time for recent notifications, absolute time for older ones.
 *
 * Uses notification.createdAt (original creation timestamp from backend) and
 * calculates the difference between createdAt and System.currentTimeMillis().
 *
 * @param timestamp Unix timestamp in milliseconds (from notification.createdAt)
 * @return Human-readable relative time string
 */
private fun formatTimestamp(timestamp: Long): String {
    val now = System.currentTimeMillis()
    val diff = now - timestamp

    return when {
        diff < 60_000L -> "Just now"
        diff < 3600_000L -> {
            val minutes = diff / 60_000L
            "${minutes}m ago"
        }
        diff < 86400_000L -> {
            val hours = diff / 3600_000L
            "${hours}h ago"
        }
        diff < 604800_000L -> {
            val days = diff / 86400_000L
            "${days}d ago"
        }
        else -> {
            val dateFormat = SimpleDateFormat("MMM d, yyyy", Locale.getDefault())
            dateFormat.format(Date(timestamp))
        }
    }
}
