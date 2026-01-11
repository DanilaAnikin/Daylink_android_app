package com.daylink.app.ui.screens.workspace

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.daylink.app.data.local.entities.WorkspaceEntity
import com.daylink.app.ui.viewmodels.WorkspaceViewModel
import com.daylink.app.util.UiState

/**
 * WorkspaceListScreen - Screen showing all user workspaces with ability to switch or create new ones.
 *
 * Part of Phase 6: User Story 4 (Feature 018) implementing multi-workspace support.
 * This screen allows users to view all their workspaces, see member counts, identify owners,
 * and create new workspaces.
 *
 * **Features**:
 * - LazyColumn displaying all workspaces
 * - Owner indicator badge for workspaces user owns
 * - Member count display
 * - "Syncing..." badge for workspaces pending sync
 * - FAB for creating new workspace
 * - Navigation to CreateWorkspaceScreen
 *
 * **Acceptance Criteria** (T038):
 * - LazyColumn displaying workspace list
 * - Each item shows: workspace name, member count, owner indicator
 * - "Create Workspace" FAB at bottom
 * - Tapping workspace triggers navigation or switches workspace
 * - Shows "Syncing..." badge for workspaces in outbox
 *
 * @param onNavigateToCreate Callback to navigate to CreateWorkspaceScreen
 * @param onWorkspaceSelected Callback when workspace is tapped (for switching)
 * @param viewModel WorkspaceViewModel instance
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkspaceListScreen(
    onNavigateToCreate: () -> Unit,
    onWorkspaceSelected: (String) -> Unit,
    viewModel: WorkspaceViewModel = hiltViewModel()
) {
    val workspaces by viewModel.workspaces.collectAsState()
    val currentWorkspaceId by viewModel.currentWorkspaceId.collectAsState()
    val createWorkspaceState by viewModel.createWorkspaceState.collectAsState()

    // Delete confirmation dialog state
    var workspaceToDelete by remember { mutableStateOf<WorkspaceEntity?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Workspaces") },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    titleContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onNavigateToCreate,
                containerColor = MaterialTheme.colorScheme.primary
            ) {
                Icon(Icons.Default.Add, contentDescription = "Create Workspace")
            }
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            when {
                workspaces.isEmpty() -> {
                    // Empty state
                    EmptyWorkspaceState(
                        onCreateClick = onNavigateToCreate,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(workspaces) { workspace ->
                            WorkspaceListItem(
                                workspace = workspace,
                                isSelected = workspace.id == currentWorkspaceId,
                                isSyncing = false, // TODO: Check outbox for this workspace
                                onClick = { onWorkspaceSelected(workspace.id) },
                                onDeleteClick = { workspaceToDelete = workspace }
                            )
                        }
                    }
                }
            }

            // Show creation success/error snackbar
            if (createWorkspaceState is UiState.Success) {
                LaunchedEffect(createWorkspaceState) {
                    // Navigate back or show success message
                }
            }
        }
    }

    // Delete confirmation dialog
    workspaceToDelete?.let { workspace ->
        AlertDialog(
            onDismissRequest = { workspaceToDelete = null },
            title = { Text("Delete Workspace?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Are you sure you want to delete \"${workspace.name}\"?")
                    Text(
                        "This will permanently delete the workspace and all its projects, issues, and data. This action cannot be undone.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteWorkspace(workspace.id)
                        workspaceToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { workspaceToDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

/**
 * Empty state shown when user has no workspaces yet.
 */
@Composable
private fun EmptyWorkspaceState(
    onCreateClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Icon(
            imageVector = Icons.Default.Group,
            contentDescription = null,
            modifier = Modifier.size(64.dp),
            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
        )

        Text(
            text = "No Workspaces Yet",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )

        Text(
            text = "Create your first workspace to organize your projects and collaborate with your team.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Button(
            onClick = onCreateClick,
            modifier = Modifier.padding(top = 8.dp)
        ) {
            Icon(Icons.Default.Add, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Create Workspace")
        }
    }
}

/**
 * Individual workspace list item showing workspace details.
 *
 * **Features**:
 * - Workspace name with truncation
 * - Member count display
 * - Owner indicator badge
 * - "Syncing..." badge when pending sync
 * - Selection state highlighting
 * - Delete button
 *
 * @param workspace Workspace entity to display
 * @param isSelected True if this is the currently active workspace
 * @param isSyncing True if workspace is pending sync in outbox
 * @param onClick Callback when item is tapped
 * @param onDeleteClick Callback when delete button is tapped
 */
@Composable
private fun WorkspaceListItem(
    workspace: WorkspaceEntity,
    isSelected: Boolean,
    isSyncing: Boolean,
    onClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        elevation = CardDefaults.cardElevation(
            defaultElevation = if (isSelected) 4.dp else 2.dp
        )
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
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = workspace.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        }
                    )

                    // Owner indicator badge
                    if (workspace.ownerId == getCurrentUserId()) {
                        Icon(
                            imageVector = Icons.Default.Star,
                            contentDescription = "Owner",
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                // Member count (placeholder - would need actual member count from repository)
                Text(
                    text = "Team workspace", // TODO: Replace with actual member count
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // Syncing badge
                if (isSyncing) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(12.dp),
                            strokeWidth = 2.dp
                        )
                        Text(
                            text = "Syncing...",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            // Delete button
            IconButton(
                onClick = onDeleteClick,
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = "Delete workspace",
                    tint = MaterialTheme.colorScheme.error
                )
            }

            // Selection indicator
            if (isSelected) {
                Icon(
                    imageVector = Icons.Default.Star,
                    contentDescription = "Active",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

/**
 * Get current user ID (placeholder - would be retrieved from AuthRepository).
 */
@Composable
private fun getCurrentUserId(): String {
    // TODO: Get from WorkspaceViewModel or AuthRepository
    return ""
}
