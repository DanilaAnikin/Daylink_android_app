package com.daylink.app.ui.content

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.daylink.app.data.local.entities.TaskEntity
import com.daylink.app.data.local.enums.Priority
import com.daylink.app.data.local.enums.TaskStatus
import java.text.SimpleDateFormat
import java.util.*

/**
 * TaskDetailScreenEnhanced - Enhanced task detail view with Material3 design
 *
 * Features:
 * - Task title (H2, 24sp bold)
 * - Metadata chips (24dp height, 12sp text)
 * - Color-coded status badges:
 *   - Green for DONE
 *   - Orange for IN_PROGRESS
 *   - Red for BLOCKED
 * - Material3 design system
 * - Proper spacing and layout
 *
 * Part of Feature 021 - Notion-Like UI & Navigation Refactoring
 * Task: T032
 *
 * ## Layout Specifications
 * - Title: 24sp bold (H2)
 * - Metadata chips: 24dp height, 12sp text
 * - Section spacing: 20dp
 * - Content padding: 16dp
 * - Card elevation: 2dp
 *
 * ## Color Coding
 * - DONE: Green (#4CAF50)
 * - IN_PROGRESS, IN_REVIEW: Orange (#FF9800)
 * - BLOCKED: Red (#F44336)
 * - TODO: Gray (#9E9E9E)
 * - ARCHIVED: Gray (#757575)
 *
 * ## Accessibility
 * - Content descriptions for screen readers
 * - High contrast status colors
 * - Clear visual hierarchy
 *
 * @param task TaskEntity to display
 * @param onNavigateBack Callback when back button pressed
 * @param onStatusChange Callback when status is changed
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskDetailScreenEnhanced(
    task: TaskEntity,
    onNavigateBack: () -> Unit,
    onStatusChange: ((TaskStatus) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Task Details") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { paddingValues ->
        TaskContent(
            task = task,
            onStatusChange = onStatusChange,
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        )
    }
}

/**
 * Main task content display
 */
@Composable
private fun TaskContent(
    task: TaskEntity,
    onStatusChange: ((TaskStatus) -> Unit)?,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.testTag("task_detail_content"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // Task header
        item {
            TaskHeader(task = task)
        }

        // Status section with action
        item {
            StatusSection(
                status = task.status,
                onStatusChange = onStatusChange
            )
        }

        // Metadata section
        item {
            MetadataCard(task = task)
        }

        // Description section
        if (!task.description.isNullOrBlank()) {
            item {
                DescriptionCard(description = task.description)
            }
        }

        // Progress section for subtasks (if applicable)
        if (task.parentTaskId != null) {
            item {
                SubtaskInfoCard(parentTaskId = task.parentTaskId)
            }
        }
    }
}

/**
 * Task header with title and quick metadata
 */
@Composable
private fun TaskHeader(task: TaskEntity) {
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Task title (H2 - 24sp bold)
        Text(
            text = task.title,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            lineHeight = 32.sp
        )

        // Quick metadata chips
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.testTag("task_chips")
        ) {
            // Priority chip
            StatusChip(
                status = task.priority.name,
                color = getPriorityColor(task.priority)
            )

            // Due date chip if exists
            task.dueDate?.let { dueDate ->
                DueDateChip(dueDate = dueDate)
            }

            // Estimated hours chip if exists
            task.estimatedHours?.let { hours ->
                EstimatedHoursChip(hours = hours)
            }
        }
    }
}

/**
 * Status section with status indicator and change action
 */
@Composable
private fun StatusSection(
    status: TaskStatus,
    onStatusChange: ((TaskStatus) -> Unit)?
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("status_section"),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Status",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            // Current status with color coding
            StatusChip(
                status = status.name,
                color = getStatusColor(status),
                modifier = Modifier.testTag("current_status_chip")
            )

            // Status description
            Text(
                text = getStatusDescription(status),
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 20.sp
            )

            // Status change options (if callback provided)
            if (onStatusChange != null) {
                Divider(modifier = Modifier.padding(vertical = 8.dp))
                Text(
                    text = "Change Status",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                StatusChangeButtons(
                    currentStatus = status,
                    onStatusChange = onStatusChange
                )
            }
        }
    }
}

/**
 * Status change buttons
 */
@Composable
private fun StatusChangeButtons(
    currentStatus: TaskStatus,
    onStatusChange: (TaskStatus) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TaskStatus.entries.filter { it != currentStatus && it != TaskStatus.ARCHIVED }
            .forEach { status ->
                OutlinedButton(
                    onClick = { onStatusChange(status) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(formatTaskStatus(status))
                }
            }
    }
}

/**
 * Metadata card with key-value pairs
 */
@Composable
private fun MetadataCard(task: TaskEntity) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Details",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(bottom = 8.dp)
            )

            MetadataRow(
                label = "Priority",
                value = formatPriority(task.priority)
            )

            task.assigneeId?.let { assigneeId ->
                MetadataRow(
                    label = "Assignee",
                    value = assigneeId // TODO: Replace with user name when available
                )
            }

            task.dueDate?.let { dueDate ->
                MetadataRow(
                    label = "Due Date",
                    value = formatDueDate(dueDate)
                )
            }

            task.estimatedHours?.let { hours ->
                MetadataRow(
                    label = "Estimated",
                    value = formatEstimatedHours(hours)
                )
            }

            MetadataRow(
                label = "Created",
                value = formatTimestamp(task.createdAt)
            )

            MetadataRow(
                label = "Updated",
                value = formatTimestamp(task.updatedAt)
            )

            task.lastSyncedAt?.let { syncedAt ->
                MetadataRow(
                    label = "Last Synced",
                    value = formatTimestamp(syncedAt)
                )
            }
        }
    }
}

/**
 * Description card
 */
@Composable
private fun DescriptionCard(description: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Description",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = description,
                fontSize = 16.sp,
                color = MaterialTheme.colorScheme.onSurface,
                lineHeight = 24.sp
            )
        }
    }
}

/**
 * Subtask info card
 */
@Composable
private fun SubtaskInfoCard(parentTaskId: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "↳",
                fontSize = 20.sp,
                color = MaterialTheme.colorScheme.primary
            )
            Column {
                Text(
                    text = "Subtask",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Part of parent task",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/**
 * Due date chip
 */
@Composable
private fun DueDateChip(dueDate: Long) {
    val isOverdue = dueDate < System.currentTimeMillis()
    val backgroundColor = if (isOverdue) Color(0xFFF44336) else Color(0xFF2196F3)

    StatusChip(
        status = "📅 ${formatDueDateShort(dueDate)}",
        color = backgroundColor
    )
}

/**
 * Estimated hours chip
 */
@Composable
private fun EstimatedHoursChip(hours: Float) {
    StatusChip(
        status = "⏱️ ${formatEstimatedHours(hours)}",
        color = Color(0xFF9C27B0)
    )
}

/**
 * Get status color based on TaskStatus
 */
private fun getStatusColor(status: TaskStatus): Color {
    return when (status) {
        TaskStatus.DONE -> Color(0xFF4CAF50) // Green
        TaskStatus.IN_PROGRESS, TaskStatus.IN_REVIEW -> Color(0xFFFF9800) // Orange
        TaskStatus.BLOCKED -> Color(0xFFF44336) // Red
        TaskStatus.TODO -> Color(0xFF9E9E9E) // Gray
        TaskStatus.ARCHIVED -> Color(0xFF757575) // Dark gray
    }
}

/**
 * Get priority color
 */
private fun getPriorityColor(priority: Priority): Color {
    return when (priority) {
        Priority.CRITICAL -> Color(0xFFB71C1C) // Dark Red
        Priority.HIGH -> Color(0xFFF44336) // Red
        Priority.MEDIUM -> Color(0xFFFF9800) // Orange
        Priority.LOW -> Color(0xFF4CAF50) // Green
    }
}

/**
 * Get status description
 */
private fun getStatusDescription(status: TaskStatus): String {
    return when (status) {
        TaskStatus.TODO -> "This task is ready to be started."
        TaskStatus.IN_PROGRESS -> "This task is currently being worked on."
        TaskStatus.BLOCKED -> "This task is blocked and cannot proceed."
        TaskStatus.IN_REVIEW -> "This task is complete and awaiting review."
        TaskStatus.DONE -> "This task has been completed."
        TaskStatus.ARCHIVED -> "This task has been archived."
    }
}

/**
 * Format task status for display
 */
private fun formatTaskStatus(status: TaskStatus): String {
    return when (status) {
        TaskStatus.TODO -> "To Do"
        TaskStatus.IN_PROGRESS -> "In Progress"
        TaskStatus.BLOCKED -> "Blocked"
        TaskStatus.IN_REVIEW -> "In Review"
        TaskStatus.DONE -> "Done"
        TaskStatus.ARCHIVED -> "Archived"
    }
}

/**
 * Format priority for display
 */
private fun formatPriority(priority: Priority): String {
    return when (priority) {
        Priority.CRITICAL -> "Critical"
        Priority.HIGH -> "High"
        Priority.MEDIUM -> "Medium"
        Priority.LOW -> "Low"
    }
}

/**
 * Format due date (full format)
 */
private fun formatDueDate(dueDate: Long): String {
    val formatter = SimpleDateFormat("MMM dd, yyyy 'at' hh:mm a", Locale.getDefault())
    return formatter.format(Date(dueDate))
}

/**
 * Format due date (short format for chip)
 */
private fun formatDueDateShort(dueDate: Long): String {
    val formatter = SimpleDateFormat("MMM dd", Locale.getDefault())
    return formatter.format(Date(dueDate))
}

/**
 * Format estimated hours
 */
private fun formatEstimatedHours(hours: Float): String {
    return if (hours == hours.toInt().toFloat()) {
        "${hours.toInt()}h"
    } else {
        "${String.format("%.1f", hours)}h"
    }
}

/**
 * Format timestamp for display
 */
private fun formatTimestamp(timestamp: Long): String {
    val now = System.currentTimeMillis()
    val diff = now - timestamp

    return when {
        diff < 60_000 -> "Just now"
        diff < 3_600_000 -> "${diff / 60_000} minutes ago"
        diff < 86_400_000 -> "${diff / 3_600_000} hours ago"
        diff < 604_800_000 -> "${diff / 86_400_000} days ago"
        else -> {
            val formatter = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault())
            formatter.format(Date(timestamp))
        }
    }
}
