package com.daylink.app.ui.screens.notifications

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.daylink.app.domain.models.AIProcessingStatus
import com.daylink.app.domain.models.FilteringStatus
import com.daylink.app.domain.models.Notification
import com.daylink.app.ui.utils.NotificationUtils
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Notification Detail Screen (Phase 22, Task T175).
 *
 * Displays notification fields:
 * - Backend fields: id, workspace_id, message, original_message,
 *   source_app, source_channel, filtering_status, filtering_reason,
 *   ai_processing_status, ai_reasoning, forwarding_channels,
 *   created_at, updated_at, deleted_at, retention_period_days
 *
 * **Features:**
 * - Material3 badges for enum fields (filtering_status, ai_processing_status)
 * - Human-readable enum labels via NotificationUtils
 * - Formatted timestamps and lists
 * - Scrollable view for long content
 *
 * **Requirements:**
 * - SC-011: Display all notification metadata fields
 * - FR-014: Human-readable enum labels
 *
 * @param notification Notification domain model with all fields
 * @param onBack Back button callback
 *
 * @see Notification
 * @see NotificationUtils
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationDetailScreen(
    notification: Notification,
    onBack: () -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Notification Details") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.Default.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // ========================================================================
            // Status Badges Section
            // ========================================================================

            StatusBadgesSection(
                filteringStatus = notification.filteringStatus,
                aiProcessingStatus = notification.aiProcessingStatus
            )

            Divider()

            // ========================================================================
            // Message Section
            // ========================================================================

            SectionHeader("Message")

            DetailField(
                label = "Message",
                value = notification.message
            )

            if (notification.originalMessage != null) {
                DetailField(
                    label = "Original Message",
                    value = notification.originalMessage!!,
                    helperText = "Original message before AI refactoring"
                )
            }

            Divider()

            // ========================================================================
            // Source Section
            // ========================================================================

            SectionHeader("Source")

            DetailField(
                label = "Source App",
                value = notification.friendlySourceApp ?: "Unknown"
            )

            DetailField(
                label = "Source Channel",
                value = notification.sourceChannel.toDbString()
            )

            Divider()

            // ========================================================================
            // Filtering Section
            // ========================================================================

            SectionHeader("Filtering")

            DetailField(
                label = "Filtering Status",
                value = NotificationUtils.getFilteringStatusLabel(notification.filteringStatus)
            )

            if (notification.filteringReason != null) {
                DetailField(
                    label = "Filtering Reason",
                    value = notification.filteringReason!!
                )
            }

            Divider()

            // ========================================================================
            // AI Processing Section
            // ========================================================================

            SectionHeader("AI Processing")

            DetailField(
                label = "AI Processing Status",
                value = NotificationUtils.getAiProcessingStatusLabel(notification.aiProcessingStatus)
            )

            if (notification.aiReasoning != null) {
                DetailField(
                    label = "AI Reasoning",
                    value = notification.aiReasoning!!,
                    helperText = "AI classification explanation"
                )
            }

            Divider()

            // ========================================================================
            // Forwarding Section
            // ========================================================================

            SectionHeader("Forwarding")

            DetailField(
                label = "Forwarded Channels",
                value = NotificationUtils.formatStringList(
                    notification.forwardedChannels.map { it.toDbString() }
                )
            )

            Divider()

            // ========================================================================
            // Timestamps Section
            // ========================================================================

            SectionHeader("Timestamps")

            DetailField(
                label = "Created At",
                value = formatTimestamp(Instant.ofEpochMilli(notification.createdAt))
            )

            DetailField(
                label = "Updated At",
                value = formatTimestamp(Instant.ofEpochMilli(notification.updatedAt))
            )

            if (notification.deletedAt != null) {
                DetailField(
                    label = "Deleted At",
                    value = formatTimestamp(Instant.ofEpochMilli(notification.deletedAt!!)),
                    isWarning = true
                )
            }

            DetailField(
                label = "Last Accessed At",
                value = formatTimestamp(Instant.ofEpochMilli(notification.lastAccessedAt))
            )

            Divider()

            // ========================================================================
            // IDs Section
            // ========================================================================

            SectionHeader("Identifiers")

            DetailField(
                label = "Notification ID",
                value = notification.id,
                isMono = true
            )

            DetailField(
                label = "Workspace ID",
                value = notification.workspaceId,
                isMono = true
            )
        }
    }
}

/**
 * Status badges section component (Phase 22, Task T176).
 */
@Composable
private fun StatusBadgesSection(
    filteringStatus: FilteringStatus,
    aiProcessingStatus: AIProcessingStatus
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "Status",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            // Filtering Status Badge
            StatusBadge(
                label = NotificationUtils.getFilteringStatusLabel(filteringStatus),
                color = NotificationUtils.getFilteringStatusColor(filteringStatus)
            )

            // AI Processing Status Badge
            StatusBadge(
                label = NotificationUtils.getAiProcessingStatusLabel(aiProcessingStatus),
                color = NotificationUtils.getAiProcessingStatusColor(aiProcessingStatus)
            )
        }
    }
}

/**
 * Status badge component with Material3 styling.
 */
@Composable
private fun StatusBadge(
    label: String,
    color: Color
) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = color.copy(alpha = 0.12f)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

/**
 * Section header component.
 */
@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary
    )
}

/**
 * Detail field component.
 */
@Composable
private fun DetailField(
    label: String,
    value: String,
    helperText: String? = null,
    isMono: Boolean = false,
    isWarning: Boolean = false,
    isError: Boolean = false
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Text(
            text = value,
            style = if (isMono) {
                MaterialTheme.typography.bodyMedium.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
            } else {
                MaterialTheme.typography.bodyMedium
            },
            color = when {
                isError -> MaterialTheme.colorScheme.error
                isWarning -> Color(0xFFFF9800) // Orange
                else -> MaterialTheme.colorScheme.onSurface
            }
        )

        if (helperText != null) {
            Text(
                text = helperText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
            )
        }
    }
}

/**
 * Format Instant to full timestamp string.
 */
private fun formatTimestamp(instant: Instant): String {
    val formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss z")
    return instant.atZone(ZoneId.systemDefault()).format(formatter)
}
