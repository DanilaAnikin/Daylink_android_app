package com.daylink.app.ui.screens.notifications

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.daylink.app.domain.models.Notification
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Notification Filter Tab Screen
 *
 * **Feature**: Advanced Notification Filtering Visualization
 *
 * Displays a 3-column layout showing filter evaluation in real-time:
 * - Column 1: Incoming notifications (all notifications before filtering)
 * - Column 2: Matched filter indicator (which filter matched each notification)
 * - Column 3: Result (notification if ACCEPT, placeholder if DENY)
 *
 * **Border Color Mapping:**
 * - Green (0xFF4CAF50): Android system (MOBILE_NOTIFICATION, MOBILE_VOICE, BROWSER)
 * - Blue (0xFF2196F3): API
 * - Purple (0xFF9C27B0): INTERNAL
 *
 * **Usage:**
 * ```kotlin
 * NotificationsFilterTabScreen(
 *     workspaceId = currentWorkspaceId,
 *     notifications = listOf(...),
 *     onNotificationClick = { id -> ... },
 *     onManageFiltersClick = { ... }
 * )
 * ```
 *
 * @param workspaceId Current workspace UUID
 * @param notifications List of notifications to display
 * @param onNotificationClick Callback when notification is clicked
 * @param onManageFiltersClick Callback to navigate to filter management screen
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsFilterTabScreen(
    workspaceId: String,
    notifications: List<Notification>,
    onNotificationClick: (String) -> Unit,
    onManageFiltersClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Filter Visualization") },
                actions = {
                    IconButton(onClick = onManageFiltersClick) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "Manage filters"
                        )
                    }
                }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            // Header row with column titles
            FilterVisualizationHeader(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            )

            Divider()

            // Content
            if (notifications.isEmpty()) {
                EmptyFilterState(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp)
                )
            } else {
                FilterVisualizationContent(
                    notifications = notifications,
                    onNotificationClick = onNotificationClick,
                    listState = listState,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

/**
 * Header row with column titles
 */
@Composable
private fun FilterVisualizationHeader(
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Column 1: Incoming
        Text(
            text = "Incoming",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )

        // Column 2: Matched Filter
        Text(
            text = "Filter",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(0.6f)
        )

        // Column 3: Result
        Text(
            text = "Result",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
    }
}

/**
 * Main content with synchronized scrolling rows
 */
@Composable
private fun FilterVisualizationContent(
    notifications: List<Notification>,
    onNotificationClick: (String) -> Unit,
    listState: LazyListState,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier,
        state = listState,
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(
            items = notifications,
            key = { it.id }
        ) { notification ->
            FilterVisualizationRow(
                notification = notification,
                onNotificationClick = onNotificationClick
            )
        }
    }
}

/**
 * Single row displaying incoming notification, matched filter, and result
 */
@Composable
private fun FilterVisualizationRow(
    notification: Notification,
    onNotificationClick: (String) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top
    ) {
        // Column 1: Incoming notification
        NotificationCard(
            notification = notification,
            borderColor = getSourceBorderColor(notification.sourceChannel.toDbString()),
            onClick = { onNotificationClick(notification.id) },
            modifier = Modifier.weight(1f)
        )

        // Column 2: Matched filter indicator
        FilterMatchIndicator(
            filteredOut = notification.filteredOut,
            modifier = Modifier.weight(0.6f)
        )

        // Column 3: Result
        if (!notification.filteredOut) {
            NotificationCard(
                notification = notification,
                borderColor = getSourceBorderColor(notification.sourceChannel.toDbString()),
                onClick = { onNotificationClick(notification.id) },
                modifier = Modifier.weight(1f)
            )
        } else {
            FilteredPlaceholder(
                modifier = Modifier.weight(1f)
            )
        }
    }
}

/**
 * Notification card component - compact version for 3-column layout
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NotificationCard(
    notification: Notification,
    borderColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        onClick = onClick,
        modifier = modifier.border(
            BorderStroke(2.dp, borderColor),
            shape = MaterialTheme.shapes.medium
        ),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // Source app
            Text(
                text = notification.friendlySourceApp ?: notification.sourceChannel.name,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 9.sp,
                    lineHeight = 10.sp
                ),
                fontWeight = FontWeight.Bold,
                color = borderColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            // Message preview (truncated to 2 lines)
            Text(
                text = notification.message,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 10.sp,
                    lineHeight = 12.sp
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            // Timestamp
            Text(
                text = formatTimestamp(notification.createdAt),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 8.sp,
                    lineHeight = 9.sp
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * Filter match indicator - compact and minimal design
 * Shows whether notification was filtered out by backend
 */
@Composable
private fun FilterMatchIndicator(
    filteredOut: Boolean,
    modifier: Modifier = Modifier
) {
    val icon = if (filteredOut) Icons.Default.Block else Icons.Default.Remove
    val iconColor = if (filteredOut) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
    val textColor = if (filteredOut) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
    val displayText = if (filteredOut) "Filtered Out" else "No filter"

    // Non-clickable indicator
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(4.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconColor,
            modifier = Modifier.size(16.dp)
        )

        Spacer(modifier = Modifier.size(4.dp))

        Text(
            text = displayText,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 9.sp,
                lineHeight = 10.sp
            ),
            color = textColor,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
    }
}

/**
 * Placeholder shown when notification is filtered out
 */
@Composable
private fun FilteredPlaceholder(
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(24.dp)
            )

            Text(
                text = "[FILTERED]",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.error
            )

            Text(
                text = "Filtered by advanced filters",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 8.sp,
                    lineHeight = 9.sp
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        }
    }
}

/**
 * Empty state when no notifications to display
 */
@Composable
private fun EmptyFilterState(
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Default.CheckCircle,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(64.dp)
        )

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = "No notifications to visualize",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = "Notifications will appear here as they arrive",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
    }
}

/**
 * Get border color based on source channel
 *
 * @param sourceChannel Source channel identifier
 * @return Border color
 */
private fun getSourceBorderColor(sourceChannel: String): Color {
    return when (sourceChannel.lowercase()) {
        "mobile_notification", "mobile_voice", "browser" -> Color(0xFF4CAF50) // Green
        "api" -> Color(0xFF2196F3) // Blue
        "internal" -> Color(0xFF9C27B0) // Purple
        else -> Color(0xFF757575) // Gray (fallback)
    }
}

/**
 * Format timestamp to human-readable relative time
 */
private fun formatTimestamp(createdAt: Long): String {
    val instant = Instant.ofEpochMilli(createdAt)
    val now = Instant.now()
    val duration = java.time.Duration.between(instant, now)

    return when {
        duration.toMinutes() < 1 -> "Just now"
        duration.toMinutes() < 60 -> "${duration.toMinutes()}m ago"
        duration.toHours() < 24 -> "${duration.toHours()}h ago"
        duration.toDays() < 7 -> "${duration.toDays()}d ago"
        else -> {
            val formatter = DateTimeFormatter.ofPattern("MMM d, yyyy")
            instant.atZone(ZoneId.systemDefault()).format(formatter)
        }
    }
}
