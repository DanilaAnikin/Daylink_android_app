package com.daylink.app.ui.content

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.daylink.app.data.local.enums.Priority
import com.daylink.app.data.local.enums.ProjectStatus
import com.daylink.app.domain.models.Project
import com.daylink.app.domain.models.Task
import com.daylink.app.ui.viewmodels.ProjectDetailViewModel
import com.daylink.app.ui.viewmodels.TaskStatusCounts
import com.daylink.app.util.UiState

/**
 * ProjectDetailScreenEnhanced - Enhanced project detail view with Material3 design
 *
 * Features:
 * - H1 title (28sp bold)
 * - Description body text (16sp)
 * - 16dp margins throughout
 * - Material3 design system
 * - Proper spacing between sections
 * - Progress tracking with visual indicator
 * - Task status breakdown
 * - Task list display
 *
 * Part of Feature 021 - Notion-Like UI & Navigation Refactoring
 * Task: T031
 *
 * ## Layout Specifications
 * - Title: 28sp bold (H1)
 * - Description: 16sp regular
 * - Section spacing: 24dp
 * - Content padding: 16dp
 * - Card elevation: 2dp
 *
 * ## Accessibility
 * - Content descriptions for screen readers
 * - High contrast text
 * - Clear visual hierarchy
 *
 * @param projectId Project ID to display
 * @param onNavigateBack Callback when back button pressed
 * @param onTaskClick Callback when task item clicked
 * @param viewModel ProjectDetailViewModel (injected via Hilt)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProjectDetailScreenEnhanced(
    projectId: String,
    onNavigateBack: () -> Unit,
    onTaskClick: (String) -> Unit,
    viewModel: ProjectDetailViewModel = hiltViewModel()
) {
    val projectState by viewModel.projectState.collectAsState()
    val tasksState by viewModel.tasksState.collectAsState()
    val progressState by viewModel.progressState.collectAsState()
    val taskStatusBreakdown by viewModel.taskStatusBreakdown.collectAsState()

    // Load project and tasks on initial composition
    LaunchedEffect(projectId) {
        viewModel.loadProject(projectId)
        viewModel.loadTasks(projectId)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Project Details") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            when (projectState) {
                is UiState.Loading -> {
                    LoadingState()
                }
                is UiState.Error -> {
                    ErrorState(
                        message = (projectState as UiState.Error).message,
                        onRetry = { viewModel.loadProject(projectId) }
                    )
                }
                is UiState.Success -> {
                    val project = (projectState as UiState.Success).data
                    if (project != null) {
                        ProjectContent(
                            project = project,
                            tasksState = tasksState,
                            progress = progressState,
                            taskStatusBreakdown = taskStatusBreakdown,
                            onTaskClick = onTaskClick
                        )
                    } else {
                        ErrorState(
                            message = "Project not found",
                            onRetry = { viewModel.loadProject(projectId) }
                        )
                    }
                }
                is UiState.Idle -> {
                    LoadingState()
                }
            }
        }
    }
}

/**
 * Main project content display
 */
@Composable
private fun ProjectContent(
    project: Project,
    tasksState: UiState<List<Task>>,
    progress: Int,
    taskStatusBreakdown: TaskStatusCounts,
    onTaskClick: (String) -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("project_detail_content"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        // Project header
        item {
            ProjectHeader(project = project)
        }

        // Progress section
        item {
            ProgressSection(
                progress = progress,
                taskStatusBreakdown = taskStatusBreakdown
            )
        }

        // Metadata section
        item {
            MetadataSection(project = project)
        }

        // Description section
        if (!project.description.isNullOrBlank()) {
            item {
                DescriptionSection(description = project.description)
            }
        }

        // Tasks section header
        item {
            Text(
                text = "Tasks",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(top = 8.dp)
            )
        }

        // Tasks list
        when (tasksState) {
            is UiState.Loading -> {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }
            }
            is UiState.Error -> {
                item {
                    Text(
                        text = "Failed to load tasks: ${tasksState.message}",
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
            is UiState.Success -> {
                val tasks = tasksState.data
                if (tasks.isEmpty()) {
                    item {
                        EmptyTasksState()
                    }
                } else {
                    items(tasks, key = { it.id }) { task ->
                        TaskListItem(
                            task = task,
                            onClick = { onTaskClick(task.id) }
                        )
                    }
                }
            }
            is UiState.Idle -> {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Ready to load tasks")
                    }
                }
            }
        }
    }
}

/**
 * Project header with title and status
 */
@Composable
private fun ProjectHeader(project: Project) {
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Project title (H1 - 28sp bold)
        Text(
            text = project.title,
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            lineHeight = 36.sp
        )

        // Status and priority chips
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StatusChip(status = project.status.name)
            StatusChip(status = project.priority.name)
        }
    }
}

/**
 * Progress section with visual indicator
 */
@Composable
private fun ProgressSection(
    progress: Int,
    taskStatusBreakdown: TaskStatusCounts
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("progress_section"),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Progress header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Progress",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "$progress%",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            // Progress bar
            LinearProgressIndicator(
                progress = { progress / 100f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp),
            )

            // Task breakdown
            if (taskStatusBreakdown.total > 0) {
                Text(
                    text = taskStatusBreakdown.toDisplayString(),
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/**
 * Metadata section with key-value pairs
 */
@Composable
private fun MetadataSection(project: Project) {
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
                label = "Status",
                value = formatProjectStatus(project.status)
            )
            MetadataRow(
                label = "Priority",
                value = formatPriority(project.priority)
            )
            MetadataRow(
                label = "Created",
                value = formatProjectTimestamp(project.createdAt.toEpochMilliseconds())
            )
            MetadataRow(
                label = "Updated",
                value = formatProjectTimestamp(project.updatedAt.toEpochMilliseconds())
            )
        }
    }
}

/**
 * Description section
 */
@Composable
private fun DescriptionSection(description: String) {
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
 * Task list item
 */
@Composable
private fun TaskListItem(
    task: Task,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("task_item_${task.id}"),
        onClick = onClick,
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = task.title,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                TaskStatusChip(status = task.status)
            }
        }
    }
}

/**
 * Empty tasks state
 */
@Composable
private fun EmptyTasksState() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "📝",
                fontSize = 48.sp
            )
            Text(
                text = "No tasks yet",
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Create your first task to get started",
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * Loading state
 */
@Composable
private fun LoadingState() {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        CircularProgressIndicator()
    }
}

/**
 * Error state with retry
 */
@Composable
private fun ErrorState(
    message: String,
    onRetry: () -> Unit
) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = "⚠️",
                fontSize = 48.sp
            )
            Text(
                text = "Error: $message",
                fontSize = 16.sp,
                color = MaterialTheme.colorScheme.error
            )
            Button(onClick = onRetry) {
                Text("Retry")
            }
        }
    }
}

/**
 * Format project status for display
 */
private fun formatProjectStatus(status: ProjectStatus): String {
    return when (status) {
        ProjectStatus.ACTIVE -> "Active"
        ProjectStatus.ON_HOLD -> "On Hold"
        ProjectStatus.COMPLETED -> "Completed"
        ProjectStatus.ARCHIVED -> "Archived"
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
 * Format timestamp for display
 */
private fun formatProjectTimestamp(timestamp: Long): String {
    val now = System.currentTimeMillis()
    val diff = now - timestamp

    return when {
        diff < 60_000 -> "Just now"
        diff < 3_600_000 -> "${diff / 60_000} minutes ago"
        diff < 86_400_000 -> "${diff / 3_600_000} hours ago"
        diff < 604_800_000 -> "${diff / 86_400_000} days ago"
        else -> {
            val date = java.util.Date(timestamp)
            java.text.SimpleDateFormat("MMM dd, yyyy", java.util.Locale.getDefault()).format(date)
        }
    }
}
