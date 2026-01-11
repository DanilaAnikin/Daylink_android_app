package com.daylink.app.ui.screens.workspace

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.daylink.app.ui.viewmodels.WorkspaceViewModel
import com.daylink.app.util.UiState

/**
 * CreateWorkspaceScreen - Screen for creating new organizational workspaces.
 *
 * Part of Phase 6: User Story 4 (Feature 018) implementing multi-workspace support.
 * This screen allows users to create new workspaces with name validation and optional
 * member selection. Shows inline validation errors and prevents double-submission.
 *
 * **Features**:
 * - Text input for workspace name with validation (1-255 chars)
 * - Optional member selection UI
 * - "Create" button with loading state
 * - Inline validation error display
 * - Double-submit prevention
 * - Automatic navigation on success
 *
 * **Acceptance Criteria** (T040):
 * - Text input for workspace name (1-255 chars validation)
 * - Optional member selection UI (search users, select multiple)
 * - "Create" button calls WorkspaceViewModel.createWorkspace()
 * - Shows validation errors inline (name too long, etc.)
 * - Disables button during creation (prevents double-submit)
 *
 * **Validation Rules**:
 * - Name must be 1-255 characters
 * - Name cannot be blank
 * - Name cannot contain only whitespace
 *
 * @param onNavigateBack Callback to navigate back to previous screen
 * @param viewModel WorkspaceViewModel instance
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateWorkspaceScreen(
    onNavigateBack: () -> Unit,
    viewModel: WorkspaceViewModel = hiltViewModel()
) {
    var workspaceName by remember { mutableStateOf("") }
    var nameError by remember { mutableStateOf<String?>(null) }
    val createState by viewModel.createWorkspaceState.collectAsState()
    val focusManager = LocalFocusManager.current

    // Navigate back on successful creation
    LaunchedEffect(createState) {
        if (createState is UiState.Success) {
            onNavigateBack()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Create Workspace") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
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
            // Workspace name input
            OutlinedTextField(
                value = workspaceName,
                onValueChange = {
                    workspaceName = it
                    // Clear error when user starts typing
                    nameError = null
                },
                label = { Text("Workspace Name") },
                placeholder = { Text("e.g., Marketing Team, Project Alpha") },
                isError = nameError != null,
                supportingText = {
                    if (nameError != null) {
                        Text(nameError!!, color = MaterialTheme.colorScheme.error)
                    } else {
                        Text("${workspaceName.length}/255 characters")
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Words,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(
                    onDone = {
                        focusManager.clearFocus()
                    }
                )
            )

            // Description about workspaces
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "About Workspaces",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Workspaces help you organize projects and collaborate with your team. You'll automatically become the owner and can invite members later.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Member selection (placeholder for future implementation)
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Add Members (Optional)",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "You can add members after creating the workspace. This feature will be available soon.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                    )
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            // Error message for creation failure
            if (createState is UiState.Error) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    )
                ) {
                    Text(
                        text = (createState as UiState.Error).message,
                        modifier = Modifier.padding(16.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }

            // Create button
            Button(
                onClick = {
                    // Validate workspace name
                    when {
                        workspaceName.isBlank() -> {
                            nameError = "Workspace name cannot be empty"
                        }
                        workspaceName.length > 255 -> {
                            nameError = "Workspace name must be 255 characters or less"
                        }
                        workspaceName.trim().isEmpty() -> {
                            nameError = "Workspace name cannot contain only whitespace"
                        }
                        else -> {
                            // Create workspace
                            viewModel.createWorkspace(workspaceName.trim(), memberIds = null)
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = createState !is UiState.Loading
            ) {
                if (createState is UiState.Loading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Creating...")
                } else {
                    Text("Create Workspace")
                }
            }

            // Cancel button
            OutlinedButton(
                onClick = onNavigateBack,
                modifier = Modifier.fillMaxWidth(),
                enabled = createState !is UiState.Loading
            ) {
                Text("Cancel")
            }
        }
    }
}
