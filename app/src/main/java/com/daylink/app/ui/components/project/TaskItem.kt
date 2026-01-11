package com.daylink.app.ui.components.project

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.daylink.app.data.chat.User
import com.daylink.app.data.local.enums.Priority
import com.daylink.app.data.local.enums.TaskStatus
import com.daylink.app.domain.models.Task
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/**
 * Task row UI with title, status, priority badge, due date, and assignee avatar.
 * Shows status checkbox, supports click to view details.
 */
@Composable
fun TaskItem(
    task: Task,
    onTaskClick: () -> Unit,
    onStatusToggle: () -> Unit,
    modifier: Modifier = Modifier,
    showAssignee: Boolean = true
) {
    val isCompleted = task.status == TaskStatus.DONE

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onTaskClick)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .semantics {
                contentDescription = "Task: ${task.title}, ${task.status.name.lowercase().replace('_', ' ')}, priority ${task.priority.name.lowercase()}${if (task.isOverdue) ", overdue" else ""}"
            },
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Status Checkbox
        IconButton(
            onClick = onStatusToggle,
            modifier = Modifier.size(24.dp)
        ) {
            Icon(
                imageVector = if (isCompleted) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                contentDescription = if (isCompleted) "Mark as incomplete" else "Mark as complete",
                tint = if (isCompleted) Color(0xFF34C759) else MaterialTheme.colorScheme.outline
            )
        }

        // Task Details Column
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // Title
            Text(
                text = task.title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (isCompleted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                textDecoration = if (isCompleted) TextDecoration.LineThrough else TextDecoration.None,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            // Badges Row: Status, Priority, Due Date
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Status Badge
                TaskStatusBadge(status = task.status)

                // Priority Badge
                PriorityBadge(priority = task.priority)

                // Due Date with Overdue Warning
                if (task.dueDate != null) {
                    DueDateChip(
                        dueDate = task.dueDate,
                        isOverdue = task.isOverdue
                    )
                }
            }
        }

        // Assignee Avatar
        if (showAssignee && task.assignee != null) {
            AssigneeAvatar(
                user = task.assignee,
                size = 32
            )
        }
    }
}

@Composable
private fun TaskStatusBadge(status: TaskStatus) {
    val (backgroundColor, textColor) = when (status) {
        TaskStatus.TODO -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
        TaskStatus.IN_PROGRESS -> Color(0xFFFFCC00) to Color.Black
        TaskStatus.BLOCKED -> Color(0xFFFF3B30) to Color.White
        TaskStatus.IN_REVIEW -> Color(0xFF007AFF) to Color.White
        TaskStatus.DONE -> Color(0xFF34C759) to Color.White
        TaskStatus.ARCHIVED -> Color(0xFF8E8E93) to Color.White
    }

    Surface(
        color = backgroundColor,
        shape = MaterialTheme.shapes.extraSmall,
        modifier = Modifier.semantics {
            contentDescription = "Status: ${status.name.lowercase().replace('_', ' ')}"
        }
    ) {
        Text(
            text = status.name.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() },
            style = MaterialTheme.typography.labelSmall,
            color = textColor,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun DueDateChip(
    dueDate: Instant,
    isOverdue: Boolean
) {
    val localDate = dueDate.toLocalDateTime(TimeZone.currentSystemDefault())
    val dateText = "${localDate.month.name.take(3)} ${localDate.dayOfMonth}"

    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isOverdue) {
            Icon(
                imageVector = Icons.Default.Warning,
                contentDescription = "Overdue",
                tint = Color(0xFFFF3B30),
                modifier = Modifier.size(14.dp)
            )
        }

        Text(
            text = dateText,
            style = MaterialTheme.typography.labelSmall,
            color = if (isOverdue) Color(0xFFFF3B30) else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.semantics {
                contentDescription = if (isOverdue) "Due date: $dateText, overdue" else "Due date: $dateText"
            }
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun TaskItemPreview() {
    MaterialTheme {
        Column {
            TaskItem(
                task = Task(
                    id = "1",
                    projectId = "p1",
                    parentTaskId = null,
                    title = "Review budget proposal",
                    description = null,
                    status = TaskStatus.TODO,
                    priority = Priority.HIGH,
                    assigneeId = "user1",
                    dueDate = Clock.System.now(),
                    estimatedHours = 2f,
                    sortOrder = 0,
                    createdAt = Clock.System.now(),
                    updatedAt = Clock.System.now(),
                    assignee = User(id = "1", username = "alice", email = "alice@example.com", firstName = "Alice", lastName = "Smith")
                ),
                onTaskClick = {},
                onStatusToggle = {}
            )

            HorizontalDivider()

            TaskItem(
                task = Task(
                    id = "2",
                    projectId = "p1",
                    parentTaskId = null,
                    title = "Update documentation with API changes and examples",
                    description = null,
                    status = TaskStatus.DONE,
                    priority = Priority.MEDIUM,
                    assigneeId = "user2",
                    dueDate = null,
                    estimatedHours = null,
                    sortOrder = 1,
                    createdAt = Clock.System.now(),
                    updatedAt = Clock.System.now(),
                    assignee = User(id = "2", username = "bob", email = "bob@example.com", firstName = "Bob", lastName = "Jones")
                ),
                onTaskClick = {},
                onStatusToggle = {}
            )
        }
    }
}
