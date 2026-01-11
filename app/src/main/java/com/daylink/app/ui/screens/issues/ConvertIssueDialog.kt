package com.daylink.app.ui.screens.issues

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.daylink.app.domain.models.Project
import com.daylink.app.ui.viewmodels.IssueDetailViewModel
import com.daylink.app.ui.viewmodels.ProjectsViewModel
import com.daylink.app.util.ApiResult
import com.daylink.app.util.UiState

/**
 * T085: ConvertIssueDialog.kt - Convert issue to task dialog
 *
 * Features:
 * - Project picker dropdown
 * - "Convert" button
 * - Loading state
 * - Navigates to created task on success
 * - Uses IssueDetailViewModel and ProjectsViewModel
 */
@Composable
fun ConvertIssueDialog(
    issueId: String,
    workspaceId: String,
    onDismiss: () -> Unit,
    onTaskCreated: (String) -> Unit,
    issueViewModel: IssueDetailViewModel = hiltViewModel(),
    projectsViewModel: ProjectsViewModel = hiltViewModel(),
    modifier: Modifier = Modifier
) {
    val projectsState by projectsViewModel.uiState.collectAsState()
    val convertResult by issueViewModel.convertTaskResult.collectAsState()
    var selectedProjectId by remember { mutableStateOf<String?>(null) }
    var isConverting by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    // Load projects
    LaunchedEffect(workspaceId) {
        projectsViewModel.loadProjects(workspaceId)
    }

    // Handle convert result
    LaunchedEffect(convertResult) {
        convertResult?.let { result ->
            when (result) {
                is ApiResult.Success -> {
                    isConverting = false
                    result.data.id?.let { taskId ->
                        issueViewModel.resetConvertTaskResult()
                        onTaskCreated(taskId)
                    } ?: run {
                        errorMessage = "Task created but ID not available"
                        isConverting = false
                    }
                }
                is ApiResult.Error -> {
                    isConverting = false
                    errorMessage = result.message ?: "Failed to convert issue"
                }
                is ApiResult.NetworkError -> {
                    isConverting = false
                    errorMessage = "No internet connection"
                }
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!isConverting) onDismiss() },
        title = {
            Text(
                text = "Convert to Task",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Select a project to convert this issue into a task:",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                when (val state = projectsState) {
                    is UiState.Idle -> {
                        // Initial state, show loading as projects are being fetched
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(100.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }

                    is UiState.Loading -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(100.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }

                    is UiState.Success -> {
                        if (state.data.isEmpty()) {
                            Text(
                                text = "No projects available. Please create a project first.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        } else {
                            ProjectDropdown(
                                projects = state.data,
                                selectedProjectId = selectedProjectId,
                                onProjectSelected = { selectedProjectId = it }
                            )
                        }
                    }

                    is UiState.Error -> {
                        Text(
                            text = "Failed to load projects: ${state.message}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }

                errorMessage?.let { error ->
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    selectedProjectId?.let { projectId ->
                        isConverting = true
                        errorMessage = null
                        issueViewModel.convertToTask(projectId)
                    } ?: run {
                        errorMessage = "Please select a project"
                    }
                },
                enabled = !isConverting && selectedProjectId != null,
                modifier = Modifier.semantics {
                    contentDescription = "Convert issue to task button"
                }
            ) {
                if (isConverting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text("Convert")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isConverting,
                modifier = Modifier.semantics {
                    contentDescription = "Cancel button"
                }
            ) {
                Text("Cancel")
            }
        },
        modifier = modifier
    )
}

@Composable
private fun ProjectDropdown(
    projects: List<Project>,
    selectedProjectId: String?,
    onProjectSelected: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedProject = projects.find { it.id == selectedProjectId }

    Box(modifier = modifier.fillMaxWidth()) {
        OutlinedButton(
            onClick = { expanded = true },
            modifier = Modifier
                .fillMaxWidth()
                .semantics {
                    contentDescription = if (selectedProject != null) {
                        "Selected project: ${selectedProject.title}"
                    } else {
                        "Select a project"
                    }
                }
        ) {
            Text(
                text = selectedProject?.title ?: "Select Project",
                modifier = Modifier.weight(1f)
            )
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier
                .fillMaxWidth()
                .semantics {
                    contentDescription = "Project selection dropdown"
                }
        ) {
            projects.forEach { project ->
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(
                                text = project.title,
                                style = MaterialTheme.typography.bodyLarge
                            )
                            Text(
                                text = "${project.taskCount} tasks",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    onClick = {
                        onProjectSelected(project.id)
                        expanded = false
                    },
                    modifier = Modifier.semantics {
                        contentDescription = "Project: ${project.title} with ${project.taskCount} tasks"
                    }
                )
            }
        }
    }
}
