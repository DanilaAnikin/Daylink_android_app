package com.daylink.app.ui.screens.projects

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.daylink.app.data.local.enums.TaskStatus
import com.daylink.app.ui.components.common.ErrorState
import com.daylink.app.ui.components.common.ErrorType
import com.daylink.app.ui.components.common.OfflineIndicatorBadge
import com.daylink.app.ui.components.common.TaskItemSkeleton
import com.daylink.app.ui.components.project.*
import com.daylink.app.ui.viewmodels.ProjectDetailViewModel
import com.daylink.app.ui.viewmodels.ProjectsViewModel
import com.daylink.app.util.UiState

/**
 * Project detail screen - Shows project header, progress, and task list.
 * Allows adding new tasks and viewing task details.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProjectDetailScreen(
    projectId: String,
    onNavigateBack: () -> Unit,
    onNavigateToCreateTask: (String) -> Unit,
    onNavigateToTaskDetail: (String) -> Unit,
    viewModel: ProjectDetailViewModel = hiltViewModel(),
    projectsViewModel: ProjectsViewModel = hiltViewModel(),
    modifier: Modifier = Modifier
) {
    val projectState by viewModel.projectState.collectAsState()
    val tasksState by viewModel.tasksState.collectAsState()
    val deleteProjectState by projectsViewModel.deleteProjectState.collectAsState()
    val context = androidx.compose.ui.platform.LocalContext.current
    val connectivityManager = context.getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
    val isOnline = connectivityManager.activeNetwork != null

    // Delete confirmation dialog state
    var showDeleteDialog by remember { mutableStateOf(false) }

    // Load project and tasks
    LaunchedEffect(projectId) {
        viewModel.loadProject(projectId)
        viewModel.loadTasks(projectId)
    }

    // Handle successful deletion
    LaunchedEffect(deleteProjectState) {
        if (deleteProjectState is UiState.Success) {
            onNavigateBack()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    when (val state = projectState) {
                        is UiState.Success -> Text(
                            text = state.data?.title ?: "Project",
                            modifier = Modifier.semantics { heading() }
                        )
                        else -> Text("Project")
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.Default.ArrowBack,
                            contentDescription = "Navigate back"
                        )
                    }
                },
                actions = {
                    // Delete button
                    IconButton(onClick = { showDeleteDialog = true }) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "Delete project",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }

                    // T149: Offline indicator badge
                    OfflineIndicatorBadge(
                        isOnline = isOnline,
                        pendingChangesCount = 0 // TODO: Get from OutboxDao
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                )
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { onNavigateToCreateTask(projectId) },
                containerColor = MaterialTheme.colorScheme.primaryContainer
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "Add new task"
                )
            }
        },
        modifier = modifier
    ) { padding ->
        when (val state = projectState) {
            is UiState.Idle -> {
                LoadingState(modifier = Modifier.padding(padding))
            }

            is UiState.Loading -> {
                LoadingState(modifier = Modifier.padding(padding))
            }

            is UiState.Success -> {
                state.data?.let { project ->
                    ProjectDetailContent(
                        project = project,
                        tasksState = tasksState,
                        onTaskClick = onNavigateToTaskDetail,
                        onStatusToggle = { taskId ->
                            // TODO: Implement task status toggle
                            // Requires determining next status in cycle: TODO -> IN_PROGRESS -> DONE
                        },
                        modifier = Modifier.padding(padding)
                    )
                }
            }

            is UiState.Error -> {
                ErrorState(
                    message = state.message,
                    onRetry = {
                        viewModel.loadProject(projectId)
                        viewModel.loadTasks(projectId)
                    },
                    errorType = ErrorType.GENERIC,
                    modifier = Modifier.padding(padding)
                )
            }
        }
    }

    // Delete confirmation dialog
    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Delete Project?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Are you sure you want to delete this project?")
                    Text(
                        "This will permanently delete the project and all its tasks. This action cannot be undone.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        projectsViewModel.deleteProject(projectId)
                        showDeleteDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error
                    ),
                    enabled = deleteProjectState !is UiState.Loading
                ) {
                    if (deleteProjectState is UiState.Loading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = MaterialTheme.colorScheme.onError,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteDialog = false },
                    enabled = deleteProjectState !is UiState.Loading
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun LoadingState(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Project header skeleton
        Surface(
            modifier = Modifier.fillMaxWidth().height(150.dp),
            shape = MaterialTheme.shapes.medium
        ) {}

        // Task list skeletons
        repeat(5) {
            TaskItemSkeleton()
        }
    }
}

@Composable
private fun ProjectDetailContent(
    project: com.daylink.app.domain.models.Project,
    tasksState: UiState<List<com.daylink.app.domain.models.Task>>,
    onTaskClick: (String) -> Unit,
    onStatusToggle: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Project Header Card
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Title and Priority
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = project.title,
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f)
                    )

                    PriorityBadge(priority = project.priority)
                }

                // Description
                project.description?.let { description ->
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Progress
                ProjectProgressBar(
                    progress = project.progress,
                    showPercentage = true
                )

                // Task status breakdown (calculate from tasks)
                when (val state = tasksState) {
                    is UiState.Idle -> {
                        // Initial state, don't show breakdown yet
                    }
                    is UiState.Success -> {
                        val tasks = state.data
                        val doneCount = tasks.count { it.status == TaskStatus.DONE }
                        val inProgressCount = tasks.count { it.status == TaskStatus.IN_PROGRESS || it.status == TaskStatus.IN_REVIEW }
                        val todoCount = tasks.count { it.status == TaskStatus.TODO }

                        TaskStatusBreakdown(
                            doneCount = doneCount,
                            inProgressCount = inProgressCount,
                            todoCount = todoCount
                        )
                    }
                    else -> {}
                }
            }
        }

        // Tasks Section
        Text(
            text = "Tasks",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier
                .padding(horizontal = 16.dp)
                .semantics { heading() }
        )

        // Task List
        when (val state = tasksState) {
            is UiState.Idle -> {
                repeat(3) {
                    TaskItemSkeleton()
                }
            }

            is UiState.Loading -> {
                repeat(3) {
                    TaskItemSkeleton()
                }
            }

            is UiState.Success -> {
                TaskList(
                    tasks = state.data,
                    onTaskClick = onTaskClick,
                    onStatusToggle = onStatusToggle,
                    groupByStatus = true,
                    emptyMessage = "No tasks yet. Tap + to add one."
                )
            }

            is UiState.Error -> {
                Text(
                    text = "Failed to load tasks: ${state.message}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(16.dp)
                )
            }
        }
    }
}
