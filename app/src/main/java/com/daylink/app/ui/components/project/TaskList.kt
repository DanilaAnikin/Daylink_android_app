package com.daylink.app.ui.components.project

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.daylink.app.data.chat.User
import com.daylink.app.data.local.enums.Priority
import com.daylink.app.data.local.enums.TaskStatus
import com.daylink.app.domain.models.Task
import kotlinx.datetime.Clock

/**
 * LazyColumn of TaskItems with status checkboxes and assignee chips.
 * Supports grouping by status or flat list.
 */
@Composable
fun TaskList(
    tasks: List<Task>,
    onTaskClick: (String) -> Unit,
    onStatusToggle: (String) -> Unit,
    modifier: Modifier = Modifier,
    groupByStatus: Boolean = false,
    showAssignee: Boolean = true,
    emptyMessage: String = "No tasks yet"
) {
    if (tasks.isEmpty()) {
        EmptyTaskListState(message = emptyMessage)
    } else if (groupByStatus) {
        GroupedTaskList(
            tasks = tasks,
            onTaskClick = onTaskClick,
            onStatusToggle = onStatusToggle,
            showAssignee = showAssignee,
            modifier = modifier
        )
    } else {
        FlatTaskList(
            tasks = tasks,
            onTaskClick = onTaskClick,
            onStatusToggle = onStatusToggle,
            showAssignee = showAssignee,
            modifier = modifier
        )
    }
}

@Composable
private fun FlatTaskList(
    tasks: List<Task>,
    onTaskClick: (String) -> Unit,
    onStatusToggle: (String) -> Unit,
    showAssignee: Boolean,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(vertical = 8.dp)
    ) {
        items(
            items = tasks,
            key = { it.id }
        ) { task ->
            TaskItem(
                task = task,
                onTaskClick = { onTaskClick(task.id) },
                onStatusToggle = { onStatusToggle(task.id) },
                showAssignee = showAssignee
            )

            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 16.dp),
                color = MaterialTheme.colorScheme.outlineVariant
            )
        }
    }
}

@Composable
private fun GroupedTaskList(
    tasks: List<Task>,
    onTaskClick: (String) -> Unit,
    onStatusToggle: (String) -> Unit,
    showAssignee: Boolean,
    modifier: Modifier = Modifier
) {
    // Group tasks by status
    val groupedTasks = tasks.groupBy { it.status }
    val statusOrder = listOf(
        TaskStatus.TODO,
        TaskStatus.IN_PROGRESS,
        TaskStatus.IN_REVIEW,
        TaskStatus.BLOCKED,
        TaskStatus.DONE
    )

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(vertical = 8.dp)
    ) {
        statusOrder.forEach { status ->
            val tasksForStatus = groupedTasks[status] ?: emptyList()

            if (tasksForStatus.isNotEmpty()) {
                // Status Group Header
                item(key = "header_$status") {
                    TaskGroupHeader(
                        status = status,
                        count = tasksForStatus.size
                    )
                }

                // Tasks in this status group
                items(
                    items = tasksForStatus,
                    key = { it.id }
                ) { task ->
                    TaskItem(
                        task = task,
                        onTaskClick = { onTaskClick(task.id) },
                        onStatusToggle = { onStatusToggle(task.id) },
                        showAssignee = showAssignee
                    )

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                }

                // Spacing between groups
                item(key = "spacer_$status") {
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }
}

@Composable
private fun TaskGroupHeader(
    status: TaskStatus,
    count: Int
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .semantics { heading() }
    ) {
        Text(
            text = "${status.name.replace('_', ' ')} ($count)",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun EmptyTaskListState(message: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(32.dp),
        contentAlignment = androidx.compose.ui.Alignment.Center
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun TaskListPreview() {
    val sampleTasks = listOf(
        Task(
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
        Task(
            id = "2",
            projectId = "p1",
            parentTaskId = null,
            title = "Update documentation",
            description = null,
            status = TaskStatus.IN_PROGRESS,
            priority = Priority.MEDIUM,
            assigneeId = "user2",
            dueDate = null,
            estimatedHours = null,
            sortOrder = 1,
            createdAt = Clock.System.now(),
            updatedAt = Clock.System.now(),
            assignee = User(id = "2", username = "bob", email = "bob@example.com", firstName = "Bob", lastName = "Jones")
        ),
        Task(
            id = "3",
            projectId = "p1",
            parentTaskId = null,
            title = "Fix login bug",
            description = null,
            status = TaskStatus.DONE,
            priority = Priority.CRITICAL,
            assigneeId = "user3",
            dueDate = null,
            estimatedHours = 1f,
            sortOrder = 2,
            createdAt = Clock.System.now(),
            updatedAt = Clock.System.now(),
            assignee = User(id = "3", username = "charlie", email = "charlie@example.com", firstName = "Charlie", lastName = "Brown")
        )
    )

    MaterialTheme {
        TaskList(
            tasks = sampleTasks,
            onTaskClick = {},
            onStatusToggle = {},
            groupByStatus = true
        )
    }
}

@Preview(showBackground = true, name = "Empty State")
@Composable
private fun EmptyTaskListPreview() {
    MaterialTheme {
        TaskList(
            tasks = emptyList(),
            onTaskClick = {},
            onStatusToggle = {}
        )
    }
}
