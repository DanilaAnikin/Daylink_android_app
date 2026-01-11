package com.daylink.app.ui.screens.projects

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.daylink.app.data.chat.User
import com.daylink.app.data.local.enums.Priority
import com.daylink.app.data.remote.models.CreateTaskRequest
import com.daylink.app.ui.components.project.AssigneeAvatar
import com.daylink.app.ui.components.project.PriorityBadge
import com.daylink.app.ui.viewmodels.TasksViewModel
import com.daylink.app.util.UiState
import kotlinx.datetime.*

/**
 * T061: CreateTaskScreen.kt - Form with date picker and assignee selector
 *
 * Features:
 * - Title TextField (required)
 * - Description TextField (optional, markdown)
 * - Assignee picker from workspace members
 * - Due date picker (Material3 DatePicker)
 * - Priority dropdown (default: MEDIUM)
 * - Estimated hours input
 * - Save button with validation
 * - Accessibility support
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateTaskScreen(
    projectId: String,
    workspaceMembers: List<User>,
    onNavigateBack: () -> Unit,
    onTaskCreated: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: TasksViewModel = hiltViewModel()
) {
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var selectedPriority by remember { mutableStateOf(Priority.MEDIUM) }
    var selectedAssignee by remember { mutableStateOf<User?>(null) }
    var dueDate by remember { mutableStateOf<LocalDate?>(null) }
    var estimatedHours by remember { mutableStateOf("") }

    var showPriorityDropdown by remember { mutableStateOf(false) }
    var showAssigneeDialog by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }

    val datePickerState = rememberDatePickerState()

    // Form validation
    var titleError by remember { mutableStateOf<String?>(null) }
    var estimatedHoursError by remember { mutableStateOf<String?>(null) }
    var isFormValid by remember { mutableStateOf(false) }

    // Observe create task state
    val createTaskState by viewModel.createTaskState.collectAsState()

    // Validate form on input changes
    LaunchedEffect(title, estimatedHours) {
        titleError = when {
            title.isBlank() -> "Title is required"
            title.length < 3 -> "Title must be at least 3 characters"
            title.length > 200 -> "Title must be less than 200 characters"
            else -> null
        }

        estimatedHoursError = if (estimatedHours.isNotEmpty()) {
            estimatedHours.toFloatOrNull()?.let {
                when {
                    it <= 0 -> "Must be greater than 0"
                    it > 1000 -> "Must be less than 1000"
                    else -> null
                }
            } ?: "Invalid number"
        } else {
            null
        }

        isFormValid = titleError == null && estimatedHoursError == null && title.isNotBlank()
    }

    // Handle date picker result
    LaunchedEffect(datePickerState.selectedDateMillis) {
        datePickerState.selectedDateMillis?.let { millis ->
            dueDate = Instant.fromEpochMilliseconds(millis).toLocalDateTime(TimeZone.UTC).date
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Create Task",
                        modifier = Modifier.semantics {
                            contentDescription = "Create Task screen"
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
                    placeholder = { Text("Enter task title") },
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
                            contentDescription = "Task title input field"
                        }
                )

                // Description TextField
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description (optional)") },
                    placeholder = { Text("Enter task description (supports markdown)") },
                    minLines = 4,
                    maxLines = 10,
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics {
                            contentDescription = "Task description input field, supports markdown formatting"
                        }
                )

                // Assignee Picker
                OutlinedCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showAssigneeDialog = true }
                        .semantics {
                            contentDescription = if (selectedAssignee != null) {
                                "Assigned to ${selectedAssignee?.displayName}, tap to change"
                            } else {
                                "No assignee, tap to assign"
                            }
                        }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = "Assignee",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = selectedAssignee?.displayName ?: "Unassigned",
                                style = MaterialTheme.typography.bodyLarge
                            )
                        }

                        if (selectedAssignee != null) {
                            AssigneeAvatar(user = selectedAssignee!!)
                        }
                    }
                }

                // Due Date Picker
                OutlinedCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showDatePicker = true }
                        .semantics {
                            contentDescription = if (dueDate != null) {
                                "Due date: ${dueDate}, tap to change"
                            } else {
                                "No due date, tap to set"
                            }
                        }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = "Due Date",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = dueDate?.toString() ?: "No due date",
                                style = MaterialTheme.typography.bodyLarge
                            )
                        }

                        Icon(
                            imageVector = Icons.Default.CalendarToday,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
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
                        leadingIcon = {
                            PriorityBadge(priority = selectedPriority)
                        },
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
                                leadingIcon = {
                                    PriorityBadge(priority = priority)
                                },
                                modifier = Modifier.semantics {
                                    contentDescription = "Select ${priority.name} priority"
                                }
                            )
                        }
                    }
                }

                // Estimated Hours
                OutlinedTextField(
                    value = estimatedHours,
                    onValueChange = { estimatedHours = it },
                    label = { Text("Estimated Hours (optional)") },
                    placeholder = { Text("e.g., 8.5") },
                    isError = estimatedHoursError != null,
                    supportingText = {
                        if (estimatedHoursError != null) {
                            Text(
                                text = estimatedHoursError!!,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics {
                            contentDescription = "Estimated hours input field"
                        }
                )

                Spacer(modifier = Modifier.height(8.dp))

                // Save Button
                Button(
                    onClick = {
                        if (isFormValid) {
                            val request = CreateTaskRequest(
                                projectId = projectId,
                                title = title.trim(),
                                description = description.trim().takeIf { it.isNotEmpty() },
                                priority = selectedPriority,
                                assigneeId = selectedAssignee?.id?.toString(),
                                dueDate = dueDate?.let { date ->
                                    date.atStartOfDayIn(TimeZone.UTC).toString()
                                },
                                estimatedHours = estimatedHours.toFloatOrNull()
                            )
                            viewModel.createTask(request)
                        }
                    },
                    enabled = isFormValid,
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics {
                            contentDescription = "Save task button"
                        }
                ) {
                    Text("Save Task")
                }
            }
        }
    }

    // Assignee Dialog
    if (showAssigneeDialog) {
        AlertDialog(
            onDismissRequest = { showAssigneeDialog = false },
            title = { Text("Select Assignee") },
            text = {
                Column {
                    // Unassigned option
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                selectedAssignee = null
                                showAssigneeDialog = false
                            }
                            .padding(vertical = 4.dp)
                    ) {
                        Text(
                            text = "Unassigned",
                            modifier = Modifier.padding(16.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Workspace members
                    workspaceMembers.forEach { user ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedAssignee = user
                                    showAssigneeDialog = false
                                }
                                .padding(vertical = 4.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                AssigneeAvatar(user = user)
                                Text(
                                    text = user.displayName,
                                    style = MaterialTheme.typography.bodyLarge
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAssigneeDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Date Picker Dialog
    if (showDatePicker) {
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    showDatePicker = false
                }) {
                    Text("OK")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showDatePicker = false
                    dueDate = null
                    datePickerState.selectedDateMillis = null
                }) {
                    Text("Clear")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}
