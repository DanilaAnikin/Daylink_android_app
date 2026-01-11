package com.daylink.app.ui.screens.projects

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.daylink.app.data.chat.User
import com.daylink.app.data.local.enums.Priority
import com.daylink.app.data.local.enums.ProjectStatus
import com.daylink.app.data.remote.models.CreateProjectRequest
import com.daylink.app.data.remote.models.CreateTaskRequest
import com.daylink.app.ui.components.common.WorkspaceMemberPickerDialog
import com.daylink.app.ui.viewmodels.ProjectDetailViewModel
import com.daylink.app.ui.viewmodels.ProjectsViewModel
import com.daylink.app.util.UiState

/**
 * T059: CreateProjectScreen.kt - Full form with validation
 * T139: Bulk task input UI - Add multiple tasks inline
 * T140: Bulk task creation integration
 *
 * Features:
 * - Title TextField (required)
 * - Description TextField (markdown, optional)
 * - Status dropdown (default: ACTIVE)
 * - Priority dropdown (default: MEDIUM)
 * - Bulk task input (10+ tasks with assignee picker)
 * - Save button with validation
 * - Accessibility support
 * - Error handling
 */

/**
 * T139: Data class for task input state management
 */
data class TaskInput(
    val id: String = java.util.UUID.randomUUID().toString(),
    val title: String = "",
    val assigneeId: String? = null,
    val assigneeName: String? = null
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateProjectScreen(
    workspaceId: String,
    onNavigateBack: () -> Unit,
    onProjectCreated: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ProjectsViewModel = hiltViewModel(),
    projectDetailViewModel: ProjectDetailViewModel = hiltViewModel()
) {
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var selectedStatus by remember { mutableStateOf(ProjectStatus.ACTIVE) }
    var selectedPriority by remember { mutableStateOf(Priority.MEDIUM) }
    var showStatusDropdown by remember { mutableStateOf(false) }
    var showPriorityDropdown by remember { mutableStateOf(false) }

    // T139: Bulk task input state
    val taskInputs = remember { mutableStateListOf<TaskInput>() }
    var showTasksExpanded by remember { mutableStateOf(false) }
    var showMemberPicker by remember { mutableStateOf(false) }
    var currentTaskForAssignee by remember { mutableStateOf<TaskInput?>(null) }
    val workspaceMembers = remember { mutableStateListOf<User>() } // TODO: Load from workspace

    // T140: Bulk creation state
    var isBulkCreating by remember { mutableStateOf(false) }
    var bulkCreateProgress by remember { mutableStateOf(0) }
    var bulkCreateTotal by remember { mutableStateOf(0) }

    // Form validation
    var titleError by remember { mutableStateOf<String?>(null) }
    var isFormValid by remember { mutableStateOf(false) }

    // Observe create project state
    val createProjectState by viewModel.createProjectState.collectAsState()

    // Validate form on input changes
    LaunchedEffect(title) {
        titleError = when {
            title.isBlank() -> "Title is required"
            title.length < 3 -> "Title must be at least 3 characters"
            title.length > 200 -> "Title must be less than 200 characters"
            else -> null
        }
        isFormValid = titleError == null && title.isNotBlank()
    }

    // T140: Handle create project result and bulk task creation
    LaunchedEffect(createProjectState) {
        when (val state = createProjectState) {
            is UiState.Success -> {
                val projectId = state.data.id

                // If tasks added, bulk create them
                if (taskInputs.isNotEmpty()) {
                    isBulkCreating = true
                    bulkCreateTotal = taskInputs.size
                    bulkCreateProgress = 0

                    try {
                        // Convert task inputs to CreateTaskRequest
                        val taskRequests = taskInputs
                            .filter { it.title.isNotBlank() }
                            .map { taskInput ->
                                CreateTaskRequest(
                                    projectId = projectId,
                                    title = taskInput.title.trim(),
                                    description = null,
                                    assigneeId = taskInput.assigneeId,
                                    priority = Priority.MEDIUM,
                                    dueDate = null
                                )
                            }

                        // Call bulk create
                        val createdTasks = projectDetailViewModel.bulkCreateTasks(taskRequests)
                        bulkCreateProgress = createdTasks.size

                        isBulkCreating = false
                        onProjectCreated(projectId)
                    } catch (e: Exception) {
                        isBulkCreating = false
                        // Still navigate, tasks can be added later
                        onProjectCreated(projectId)
                    }
                } else {
                    onProjectCreated(projectId)
                }
            }
            else -> {}
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Create Project",
                        modifier = Modifier.semantics {
                            contentDescription = "Create Project screen"
                        }
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.semantics {
                            contentDescription = "Back button"
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { paddingValues ->
        Box(
            modifier = modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Title TextField
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title *") },
                    placeholder = { Text("Enter project title") },
                    isError = titleError != null,
                    supportingText = {
                        if (titleError != null) {
                            Text(
                                text = titleError!!,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics {
                            contentDescription = "Project title input field"
                        }
                )

                // Description TextField
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description (optional)") },
                    placeholder = { Text("Enter project description (supports markdown)") },
                    minLines = 4,
                    maxLines = 10,
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics {
                            contentDescription = "Project description input field, supports markdown formatting"
                        }
                )

                // Status Dropdown
                ExposedDropdownMenuBox(
                    expanded = showStatusDropdown,
                    onExpandedChange = { showStatusDropdown = !showStatusDropdown }
                ) {
                    OutlinedTextField(
                        value = selectedStatus.name.replace('_', ' '),
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Status") },
                        trailingIcon = {
                            ExposedDropdownMenuDefaults.TrailingIcon(expanded = showStatusDropdown)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor()
                            .semantics {
                                contentDescription = "Status dropdown, currently selected: ${selectedStatus.name.replace('_', ' ')}"
                            }
                    )

                    ExposedDropdownMenu(
                        expanded = showStatusDropdown,
                        onDismissRequest = { showStatusDropdown = false }
                    ) {
                        ProjectStatus.entries.forEach { status ->
                            DropdownMenuItem(
                                text = { Text(status.name.replace('_', ' ')) },
                                onClick = {
                                    selectedStatus = status
                                    showStatusDropdown = false
                                },
                                modifier = Modifier.semantics {
                                    contentDescription = "Select ${status.name.replace('_', ' ')} status"
                                }
                            )
                        }
                    }
                }

                // Priority Dropdown
                ExposedDropdownMenuBox(
                    expanded = showPriorityDropdown,
                    onExpandedChange = { showPriorityDropdown = !showPriorityDropdown }
                ) {
                    OutlinedTextField(
                        value = selectedPriority.name,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Priority") },
                        trailingIcon = {
                            ExposedDropdownMenuDefaults.TrailingIcon(expanded = showPriorityDropdown)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor()
                            .semantics {
                                contentDescription = "Priority dropdown, currently selected: ${selectedPriority.name}"
                            }
                    )

                    ExposedDropdownMenu(
                        expanded = showPriorityDropdown,
                        onDismissRequest = { showPriorityDropdown = false }
                    ) {
                        Priority.entries.forEach { priority ->
                            DropdownMenuItem(
                                text = { Text(priority.name) },
                                onClick = {
                                    selectedPriority = priority
                                    showPriorityDropdown = false
                                },
                                modifier = Modifier.semantics {
                                    contentDescription = "Select ${priority.name} priority"
                                }
                            )
                        }
                    }
                }

                Divider(modifier = Modifier.padding(vertical = 8.dp))

                // T139: Bulk Task Input UI
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Tasks (${taskInputs.size})",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            TextButton(
                                onClick = { showTasksExpanded = !showTasksExpanded },
                                modifier = Modifier.semantics {
                                    contentDescription = if (showTasksExpanded) {
                                        "Collapse task list"
                                    } else {
                                        "Expand task list to add multiple tasks"
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = if (showTasksExpanded) Icons.Default.Close else Icons.Default.Add,
                                    contentDescription = null
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(if (showTasksExpanded) "Hide Tasks" else "Add Multiple Tasks")
                            }
                        }

                        if (showTasksExpanded) {
                            // Task input list
                            if (taskInputs.isEmpty()) {
                                Text(
                                    text = "No tasks added yet. Tap 'Add Another Task' below.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                    modifier = Modifier.padding(vertical = 8.dp)
                                )
                            } else {
                                taskInputs.forEachIndexed { index, taskInput ->
                                    TaskInputRow(
                                        taskInput = taskInput,
                                        index = index,
                                        onTitleChange = { newTitle ->
                                            taskInputs[index] = taskInput.copy(title = newTitle)
                                        },
                                        onAssigneeClick = {
                                            currentTaskForAssignee = taskInput
                                            showMemberPicker = true
                                        },
                                        onRemove = {
                                            taskInputs.removeAt(index)
                                        }
                                    )
                                }
                            }

                            // Add Another Task button
                            OutlinedButton(
                                onClick = {
                                    taskInputs.add(TaskInput())
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .semantics {
                                        contentDescription = "Add another task to the list"
                                    }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Add,
                                    contentDescription = null
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Add Another Task")
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // T140: Bulk creation progress indicator
                if (isBulkCreating) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Creating $bulkCreateProgress of $bulkCreateTotal tasks...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        LinearProgressIndicator(
                            progress = {
                                if (bulkCreateTotal > 0) {
                                    bulkCreateProgress.toFloat() / bulkCreateTotal.toFloat()
                                } else 0f
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                // Save Button
                Button(
                    onClick = {
                        if (isFormValid) {
                            val request = CreateProjectRequest(
                                title = title.trim(),
                                workspaceId = workspaceId,  // Pass workspace_id from composable parameter
                                description = description.trim().takeIf { it.isNotEmpty() },
                                status = selectedStatus,
                                priority = selectedPriority
                            )
                            viewModel.createProject(request)
                        }
                    },
                    enabled = isFormValid &&
                            createProjectState !is UiState.Loading &&
                            !isBulkCreating,
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics {
                            contentDescription = "Save project button"
                        }
                ) {
                    if (createProjectState is UiState.Loading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text("Save Project")
                }

                // Error Message
                if (createProjectState is UiState.Error) {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = (createProjectState as UiState.Error).message,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            }
        }
    }

    // T139: Member picker dialog for task assignees
    if (showMemberPicker && currentTaskForAssignee != null) {
        WorkspaceMemberPickerDialog(
            members = workspaceMembers,
            selectedUserId = currentTaskForAssignee?.assigneeId,
            onMemberSelected = { member ->
                val taskIndex = taskInputs.indexOfFirst { it.id == currentTaskForAssignee?.id }
                if (taskIndex >= 0) {
                    taskInputs[taskIndex] = taskInputs[taskIndex].copy(
                        assigneeId = member.id.toString(),
                        assigneeName = member.displayName
                    )
                }
                showMemberPicker = false
                currentTaskForAssignee = null
            },
            onDismiss = {
                showMemberPicker = false
                currentTaskForAssignee = null
            },
            title = "Assign Task"
        )
    }
}

/**
 * T139: Task input row composable for bulk task creation
 * Displays a single task input with title, assignee picker, and remove button
 */
@Composable
private fun TaskInputRow(
    taskInput: TaskInput,
    index: Int,
    onTitleChange: (String) -> Unit,
    onAssigneeClick: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
            ) {
                Text(
                    text = "Task ${index + 1}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                IconButton(
                    onClick = onRemove,
                    modifier = Modifier
                        .size(32.dp)
                        .semantics {
                            contentDescription = "Remove task ${index + 1}"
                        }
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }

            OutlinedTextField(
                value = taskInput.title,
                onValueChange = onTitleChange,
                label = { Text("Task Title *") },
                placeholder = { Text("Enter task title") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics {
                        contentDescription = "Task ${index + 1} title input field"
                    }
            )

            OutlinedButton(
                onClick = onAssigneeClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics {
                        contentDescription = if (taskInput.assigneeName != null) {
                            "Change assignee, currently assigned to ${taskInput.assigneeName}"
                        } else {
                            "Assign task to team member"
                        }
                    }
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = null
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = taskInput.assigneeName ?: "Assign to...",
                    maxLines = 1
                )
            }
        }
    }
}
