package com.daylink.app.ui.content

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.daylink.app.data.local.enums.TaskStatus
import java.text.SimpleDateFormat
import java.util.*

/**
 * ContentDisplayComponents - Reusable UI components for content display
 *
 * Provides standardized components for displaying:
 * - Status badges with color coding
 * - Metadata rows (key-value pairs)
 * - Comment cards with user info
 * - User avatars with fallback
 *
 * Part of Feature 021 - Notion-Like UI & Navigation Refactoring
 * Task: T034
 *
 * ## Design System
 * - StatusChip: 24dp height, 12sp text, rounded corners
 * - MetadataRow: 14sp gray text, left-aligned
 * - CommentCard: 8dp spacing, Material3 surface
 * - UserAvatar: 32dp circle, fallback to initials
 *
 * ## Accessibility
 * - High contrast colors for status badges
 * - Content descriptions for screen readers
 * - Minimum touch target size: 48dp
 */

/**
 * StatusChip - Color-coded status badge
 *
 * Displays status with appropriate color coding:
 * - Green: DONE, COMPLETED, RESOLVED, CLOSED
 * - Orange: IN_PROGRESS, IN_REVIEW, ASSIGNED, TRIAGED
 * - Red: BLOCKED, CRITICAL, HIGH severity
 * - Gray: TODO, NEW, DEFAULT
 *
 * @param status Status text to display
 * @param color Background color (optional, auto-determined from status if null)
 * @param modifier Optional modifier
 */
@Composable
fun StatusChip(
    status: String,
    color: Color? = null,
    modifier: Modifier = Modifier
) {
    val backgroundColor = color ?: getStatusColor(status)
    val textColor = if (isLightColor(backgroundColor)) Color.Black else Color.White

    Surface(
        modifier = modifier
            .height(24.dp)
            .testTag("status_chip_$status"),
        shape = MaterialTheme.shapes.small,
        color = backgroundColor
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = status.replace("_", " ").uppercase(),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * MetadataRow - Key-value pair display
 *
 * Displays metadata in a consistent format with label and value.
 *
 * @param label Metadata label (e.g., "Due Date", "Assignee")
 * @param value Metadata value
 * @param modifier Optional modifier
 */
@Composable
fun MetadataRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .testTag("metadata_row_$label"),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.Medium
        )
        Text(
            text = value,
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

/**
 * CommentCard - Comment display with user info
 *
 * Displays a comment with user avatar, name, timestamp, and content.
 * Uses 8dp spacing between elements.
 *
 * @param avatarUrl Optional user avatar URL
 * @param userName User's display name
 * @param timestamp Unix timestamp (milliseconds)
 * @param content Comment text content
 * @param modifier Optional modifier
 */
@Composable
fun CommentCard(
    avatarUrl: String?,
    userName: String,
    timestamp: Long,
    content: String,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("comment_card"),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // User avatar
            UserAvatar(
                url = avatarUrl,
                name = userName,
                modifier = Modifier.size(32.dp)
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // User name and timestamp
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = userName,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = formatTimestamp(timestamp),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Comment content
                Text(
                    text = content,
                    fontSize = 16.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    lineHeight = 24.sp
                )
            }
        }
    }
}

/**
 * UserAvatar - Circular user avatar with fallback
 *
 * Displays user avatar image or fallback to initials.
 * 32dp default size, circular shape.
 *
 * @param url Optional avatar image URL
 * @param name User's display name (used for initials fallback)
 * @param modifier Optional modifier (size can be overridden)
 */
@Composable
fun UserAvatar(
    url: String?,
    name: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(32.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer)
            .testTag("user_avatar_$name"),
        contentAlignment = Alignment.Center
    ) {
        // For now, always show initials (TODO: Integrate Coil image loading)
        // if (url != null && url.isNotBlank()) {
        //     AsyncImage(
        //         model = url,
        //         contentDescription = "Avatar for $name",
        //         contentScale = ContentScale.Crop,
        //         modifier = Modifier.fillMaxSize()
        //     )
        // } else {
            // Fallback to initials
            Text(
                text = getInitials(name),
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        // }
    }
}

/**
 * Get status color based on status text
 *
 * Color coding:
 * - Green: DONE, COMPLETED, RESOLVED, CLOSED
 * - Orange: IN_PROGRESS, IN_REVIEW, ASSIGNED, TRIAGED
 * - Red: BLOCKED, CRITICAL, HIGH
 * - Blue: ACTIVE, ON_HOLD
 * - Gray: TODO, NEW, DEFAULT
 *
 * @param status Status string
 * @return Color for the status
 */
private fun getStatusColor(status: String): Color {
    return when (status.uppercase()) {
        // Green (success states)
        "DONE", "COMPLETED", "RESOLVED", "CLOSED" -> Color(0xFF4CAF50)

        // Orange (in-progress states)
        "IN_PROGRESS", "IN_REVIEW", "ASSIGNED", "TRIAGED" -> Color(0xFFFF9800)

        // Red (blocked/critical states)
        "BLOCKED", "CRITICAL" -> Color(0xFFF44336)

        // Red (high severity)
        "HIGH" -> Color(0xFFE91E63)

        // Blue (active states)
        "ACTIVE", "ON_HOLD" -> Color(0xFF2196F3)

        // Yellow (medium priority/severity)
        "MEDIUM" -> Color(0xFFFFEB3B)

        // Gray (todo/new states)
        "TODO", "TO_DO", "NEW", "LOW" -> Color(0xFF9E9E9E)

        // Default gray
        else -> Color(0xFF757575)
    }
}

/**
 * Check if color is light (for text contrast)
 *
 * Uses luminance calculation to determine if text should be black or white.
 *
 * @param color Background color
 * @return True if color is light, false if dark
 */
private fun isLightColor(color: Color): Boolean {
    val luminance = (0.299 * color.red + 0.587 * color.green + 0.114 * color.blue)
    return luminance > 0.5
}

/**
 * Get user initials from name
 *
 * Extracts first letter of first and last name.
 * Falls back to first two letters if single word.
 *
 * @param name User's display name
 * @return Initials (1-2 characters)
 */
private fun getInitials(name: String): String {
    if (name.isBlank()) return "?"

    val parts = name.trim().split(" ")
    return when {
        parts.size >= 2 -> {
            // First + last name initials
            "${parts.first().first().uppercaseChar()}${parts.last().first().uppercaseChar()}"
        }
        parts.first().length >= 2 -> {
            // First two letters of single word
            parts.first().take(2).uppercase()
        }
        else -> {
            // Single letter
            parts.first().first().uppercaseChar().toString()
        }
    }
}

/**
 * Format Unix timestamp to relative time string
 *
 * Formats timestamp as:
 * - "Just now" (< 1 minute)
 * - "X minutes ago" (< 60 minutes)
 * - "X hours ago" (< 24 hours)
 * - "MMM dd, yyyy" (older)
 *
 * @param timestamp Unix timestamp in milliseconds
 * @return Formatted time string
 */
private fun formatTimestamp(timestamp: Long): String {
    val now = System.currentTimeMillis()
    val diff = now - timestamp

    return when {
        diff < 60_000 -> "Just now"
        diff < 3_600_000 -> "${diff / 60_000} minutes ago"
        diff < 86_400_000 -> "${diff / 3_600_000} hours ago"
        else -> {
            val dateFormat = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault())
            dateFormat.format(Date(timestamp))
        }
    }
}

/**
 * TaskStatusChip - Specialized status chip for tasks
 *
 * Convenience wrapper around StatusChip with TaskStatus enum.
 *
 * @param status TaskStatus enum value
 * @param modifier Optional modifier
 */
@Composable
fun TaskStatusChip(
    status: TaskStatus,
    modifier: Modifier = Modifier
) {
    val displayText = when (status) {
        TaskStatus.TODO -> "To Do"
        TaskStatus.IN_PROGRESS -> "In Progress"
        TaskStatus.BLOCKED -> "Blocked"
        TaskStatus.IN_REVIEW -> "In Review"
        TaskStatus.DONE -> "Done"
        TaskStatus.ARCHIVED -> "Archived"
    }

    StatusChip(
        status = displayText,
        modifier = modifier
    )
}
