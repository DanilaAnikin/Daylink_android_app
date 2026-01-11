package com.daylink.app.ui.screens.workspace

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.daylink.app.ui.viewmodels.WorkspaceSettingsViewModel
import com.daylink.app.util.UiState

/**
 * WorkspaceSettingsScreen - Screen for managing workspace settings.
 *
 * Part of Feature 019 Phase 8: User Story 5 (T087).
 * This screen allows workspace owners to edit name and archive workspace.
 * Non-owners see a read-only view of workspace details.
 *
 * **Features**:
 * - Display current workspace name
 * - Editable text field (owner only)
 * - Read-only display (non-owners)
 * - "Save" button to update name (owner only)
 * - "Archive workspace" button with confirmation (owner only)
 * - Material3 design with permission-based UI
 *
 * **Acceptance Criteria** (T087, US5-AC5 through US5-AC8):
 * - Owner can edit workspace name
 * - Owner can archive workspace with confirmation
 * - Archived workspaces hidden from dropdown
 * - Non-owners see read-only settings
 * - Name validation (not empty, max 255 chars)
 *
 * **Validation Rules**:
 * - Name must be 1-255 characters
 * - Name cannot be blank
 * - Name cannot contain only whitespace
 *
 * **Permission Model**:
 * - Owner: Can edit name, archive workspace
 * - Admin/Editor/Viewer: Read-only view
 *
 * @param workspaceId UUID of workspace to manage
 * @param onNavigateBack Callback to navigate back to previous screen
 * @param viewModelFactory Factory for creating WorkspaceSettingsViewModel
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkspaceSettingsScreen(
    workspaceId: String,
    onNavigateBack: () -> Unit,
    viewModelFactory: WorkspaceSettingsViewModel.Factory
) {
    val viewModel: WorkspaceSettingsViewModel = viewModel(
        factory = WorkspaceSettingsViewModel.provideFactory(viewModelFactory, workspaceId)
    )
    val workspace by viewModel.currentWorkspace.collectAsState()
    val isOwner by viewModel.isOwner.collectAsState()
    val workspaceName by viewModel.workspaceName.collectAsState()
    val updateState by viewModel.updateState.collectAsState()
    val archiveState by viewModel.archiveState.collectAsState()
    val focusManager = LocalFocusManager.current

    var showArchiveDialog by remember { mutableStateOf(false) }
    var nameError by remember { mutableStateOf<String?>(null) }

    // Navigate back on successful archive
    LaunchedEffect(archiveState) {
        if (archiveState is UiState.Success) {
            onNavigateBack()
        }
    }

    // Clear name error when user types
    LaunchedEffect(workspaceName) {
        nameError = null
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Workspace Settings") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    titleContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Read-only indicator for non-owners
            if (!isOwner) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                ) {
                    Text(
                        text = "Read-Only: Only workspace owners can modify settings",
                        modifier = Modifier.padding(16.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Archived indicator
            if (workspace?.isArchived == true) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Archived",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Text(
                            text = "This workspace is archived and hidden from the workspace dropdown.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }

            // Workspace name field
            OutlinedTextField(
                value = workspaceName,
                onValueChange = { viewModel.onNameChange(it) },
                label = { Text("Workspace Name") },
                placeholder = { Text("e.g., Engineering Team") },
                enabled = isOwner && workspace?.isArchived == false,
                isError = nameError != null,
                supportingText = {
                    if (nameError != null) {
                        Text(nameError!!, color = MaterialTheme.colorScheme.error)
                    } else if (isOwner) {
                        Text("${workspaceName.length}/255 characters")
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("workspace_name_field"),
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Words,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(
                    onDone = { focusManager.clearFocus() }
                )
            )

            // Workspace ID (for debugging/support)
            OutlinedTextField(
                value = workspaceId,
                onValueChange = {},
                label = { Text("Workspace ID") },
                enabled = false,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            Spacer(modifier = Modifier.weight(1f))

            // Update error message
            if (updateState is UiState.Error) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    )
                ) {
                    Text(
                        text = (updateState as UiState.Error).message,
                        modifier = Modifier.padding(16.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }

            // Archive error message
            if (archiveState is UiState.Error) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    )
                ) {
                    Text(
                        text = (archiveState as UiState.Error).message,
                        modifier = Modifier.padding(16.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }

            // Save button (owner only)
            if (isOwner && workspace?.isArchived == false) {
                Button(
                    onClick = {
                        // Validate workspace name
                        val error = viewModel.validateName(workspaceName)
                        if (error != null) {
                            nameError = error
                        } else {
                            viewModel.updateWorkspaceName(workspaceName)
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = updateState !is UiState.Loading
                ) {
                    if (updateState is UiState.Loading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Saving...")
                    } else {
                        Text("Save")
                    }
                }
            }

            // Archive button (owner only, not already archived)
            if (isOwner && workspace?.isArchived == false) {
                OutlinedButton(
                    onClick = { showArchiveDialog = true },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    ),
                    enabled = archiveState !is UiState.Loading
                ) {
                    if (archiveState is UiState.Loading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.error
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Archiving...")
                    } else {
                        Text("Archive Workspace")
                    }
                }
            }
        }
    }

    // Archive confirmation dialog
    if (showArchiveDialog) {
        AlertDialog(
            onDismissRequest = { showArchiveDialog = false },
            title = { Text("Archive Workspace?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("This will hide the workspace from your list. You can still access it directly if needed.")
                    Text(
                        text = "Note: This does not delete any data.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showArchiveDialog = false
                        viewModel.archiveWorkspace()
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text("Archive")
                }
            },
            dismissButton = {
                TextButton(onClick = { showArchiveDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
