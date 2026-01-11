// ui/screens/chat/components/RoomListItem.kt
package com.daylink.app.ui.screens.chat.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.daylink.app.data.chat.entity.ChatRoomEntity
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Chat room list item with unread badge
 *
 * Displays room information in list:
 * - Room name
 * - Last message preview
 * - Last activity time
 * - Unread badge (if unreadCount > 0)
 * - Room avatar
 *
 * ## Feature 096: Android Chat Frontend
 * Real-time messaging with offline-first architecture.
 *
 * ## Features (T037, T045)
 * - Room name and topic display
 * - Last message preview (truncated to 100 chars)
 * - Smart timestamp formatting (HH:mm, MMM d, or MMM d yyyy)
 * - Unread badge with count
 * - Real-time updates via reactive Flow
 *
 * ## Usage
 * ```kotlin
 * RoomListItem(
 *     room = roomEntity,
 *     onClick = { navController.navigate("chat/${room.id}") }
 * )
 * ```
 *
 * @param room Room entity to display
 * @param onClick Callback when item is clicked
 * @param modifier Compose modifier
 */
@Composable
fun RoomListItem(
    room: ChatRoomEntity,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        color = MaterialTheme.colorScheme.surface
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Room avatar with unread badge
            BadgedBox(
                badge = {
                    if (room.unreadCount > 0) {
                        Badge(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ) {
                            Text(
                                text = formatUnreadCount(room.unreadCount),
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }
            ) {
                UserAvatar(
                    displayName = room.name,
                    avatarUrl = null, // TODO: Add room avatar support
                    size = 48.dp
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            // Room info
            Column(
                modifier = Modifier.weight(1f)
            ) {
                // Room name
                Text(
                    text = room.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = if (room.unreadCount > 0) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                // Last message preview
                if (!room.lastMessagePreview.isNullOrBlank()) {
                    Text(
                        text = room.lastMessagePreview,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }

                // Member count
                if (room.memberCount > 0) {
                    Text(
                        text = "${room.memberCount} member${if (room.memberCount > 1) "s" else ""}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }

            // Last activity time
            Text(
                text = formatLastActivity(room.lastActivity),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 8.dp)
            )
        }
    }
}

/**
 * Format unread count for badge
 *
 * Shows "99+" for counts >= 100
 *
 * @param count Unread message count
 * @return Formatted count string
 */
private fun formatUnreadCount(count: Int): String {
    return if (count >= 100) "99+" else count.toString()
}

/**
 * Format last activity timestamp
 *
 * ## Format Rules (FR-014)
 * - "HH:mm" for today (e.g., "14:30")
 * - "MMM d" for this year (e.g., "Jan 5")
 * - "MMM d, yyyy" for other years (e.g., "Dec 25, 2024")
 *
 * @param timestamp Unix timestamp (milliseconds)
 * @return Formatted time string
 */
private fun formatLastActivity(timestamp: Long): String {
    val messageDate = Calendar.getInstance().apply {
        time = Date(timestamp)
    }
    val today = Calendar.getInstance()

    return when {
        // Same day as today - show time
        isSameDay(messageDate, today) -> {
            SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(timestamp))
        }

        // Same year as today - show month and day
        messageDate.get(Calendar.YEAR) == today.get(Calendar.YEAR) -> {
            SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(timestamp))
        }

        // Different year - show full date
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
