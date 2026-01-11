package com.daylink.app.ui.navigation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.daylink.app.data.local.entities.WorkspaceEntity

/**
 * WorkspaceSwitcher - Workspace switcher dropdown
 *
 * Shows current workspace with dropdown icon.
 * Tap to show list of all workspaces.
 *
 * Part of Feature 020: Phase 3 - User Story 1 (Navigate Workspace Hierarchy)
 * Enhanced in Feature 033: Phase 4 - User Story 2 (T058 - Unread notification badges)
 *
 * ## Features
 * - Displays current workspace with icon and name
 * - Dropdown icon (▼) indicates interactive element
 * - DropdownMenu shows all available workspaces
 * - Each workspace shows emoji icon + name
 * - Unread notification badges for non-active workspaces (T058)
 * - Closes automatically on selection
 *
 * ## Usage Example
 * ```kotlin
 * val workspaces by workspaceRepository.observeWorkspaces().collectAsState(initial = emptyList())
 * val currentWorkspace = workspaces.firstOrNull { it.id == currentWorkspaceId }
 * val unreadCounts by notificationViewModel.unreadCounts.collectAsState()
 *
 * WorkspaceSwitcher(
 *     currentWorkspace = currentWorkspace,
 *     allWorkspaces = workspaces,
 *     unreadCounts = unreadCounts,
 *     onWorkspaceSelected = { workspaceId ->
 *         viewModel.selectWorkspace(workspaceId)
 *     }
 * )
 * ```
 *
 * @param currentWorkspace The currently selected workspace (null if none)
 * @param allWorkspaces List of all available workspaces
 * @param unreadCounts Map of workspace ID to unread notification count (T058)
 * @param onWorkspaceSelected Callback when a workspace is selected
 * @param modifier Optional modifier for the component
 *
 * @since 2025-10-19
 * @see HamburgerMenuScreen
 */
@Composable
fun WorkspaceSwitcher(
    currentWorkspace: WorkspaceEntity?,
    allWorkspaces: List<WorkspaceEntity>,
    unreadCounts: Map<String, Int> = emptyMap(),
    onWorkspaceSelected: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxWidth()) {
        // Current Workspace Button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = true }
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Workspace Icon (emoji)
            Text(
                text = currentWorkspace?.icon ?: "🏢",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.size(24.dp)
            )

            Spacer(modifier = Modifier.width(12.dp))

            // Workspace Name
            Text(
                text = currentWorkspace?.name ?: "Select Workspace",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f)
            )

            // Dropdown Icon
            Icon(
                imageVector = Icons.Default.ArrowDropDown,
                contentDescription = "Switch workspace"
            )
        }

        // Dropdown Menu
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            allWorkspaces.forEach { workspace ->
                val unreadCount = unreadCounts[workspace.id] ?: 0
                val isCurrentWorkspace = workspace.id == currentWorkspace?.id

                DropdownMenuItem(
                    text = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            // Workspace Icon (emoji)
                            Text(
                                text = workspace.icon ?: "🏢",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))

                            // Workspace Name
                            Text(
                                text = workspace.name,
                                modifier = Modifier.weight(1f)
                            )

                            // Phase 4 (T058): Unread notification badge for non-active workspaces
                            if (unreadCount > 0 && !isCurrentWorkspace) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Badge(
                                    containerColor = MaterialTheme.colorScheme.error,
                                    contentColor = MaterialTheme.colorScheme.onError
                                ) {
                                    Text(
                                        text = if (unreadCount > 99) "99+" else unreadCount.toString(),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }
                        }
                    },
                    onClick = {
                        onWorkspaceSelected(workspace.id)
                        expanded = false
                    }
                )
            }

            // Show message if no workspaces available
            if (allWorkspaces.isEmpty()) {
                DropdownMenuItem(
                    text = { Text("No workspaces available") },
                    onClick = { expanded = false },
                    enabled = false
                )
            }
        }
    }
}
