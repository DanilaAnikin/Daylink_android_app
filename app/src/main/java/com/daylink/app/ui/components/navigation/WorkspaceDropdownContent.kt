package com.daylink.app.ui.components.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.daylink.app.data.local.entities.WorkspaceEntity
import com.daylink.app.ui.components.common.WorkspaceAvatar

/**
 * WorkspaceDropdownContent - Content composable for workspace dropdown menu.
 *
 * Part of Feature 019 User Story 1: Workspace Switcher Navigation.
 * Part of Feature 019 Phase 8 User Story 5 (T086): Added "+ New workspace" button.
 * Displays list of user's workspaces with default workspace prioritization.
 *
 * **Features**:
 * - LazyColumn for efficient rendering of workspace list
 * - Max height: 400.dp (prevents oversized dropdown on many workspaces)
 * - Default workspace appears first with "Default" label
 * - Each workspace item shows avatar + name
 * - Click handler for workspace selection
 * - "+ New workspace" button at bottom (T086)
 *
 * **Design**:
 * - Material3 design system
 * - Surface elevation for dropdown appearance
 * - Visual distinction for default workspace
 * - Hover/tap states for workspace items
 *
 * **Acceptance Criteria** (US1-AC1, US1-AC5, US5-AC1):
 * - Shows all user's workspaces
 * - Default workspace appears first with "Default" indicator
 * - Tapping workspace triggers onSelect callback
 * - "+ New workspace" button navigates to creation screen
 *
 * **Usage**:
 * ```
 * WorkspaceDropdownContent(
 *     workspaces = listOf(workspace1, workspace2),
 *     currentWorkspaceId = workspace1.id,
 *     defaultWorkspaceId = workspace1.id,
 *     onSelect = { workspaceId -> viewModel.switchWorkspace(workspaceId) },
 *     onCreateNew = { navController.navigate("workspace/create") }
 * )
 * ```
 *
 * @param workspaces List of all user's workspaces
 * @param currentWorkspaceId ID of currently selected workspace (for highlighting)
 * @param defaultWorkspaceId ID of user's default workspace (personal workspace)
 * @param onSelect Callback when workspace is selected (receives workspace ID)
 * @param onCreateNew Callback when "+ New workspace" button is clicked (T086)
 * @param modifier Optional modifier for layout customization
 *
 * @since 2025-10-18
 */
@Composable
fun WorkspaceDropdownContent(
    workspaces: List<WorkspaceEntity>,
    currentWorkspaceId: String?,
    defaultWorkspaceId: String?,
    onSelect: (String) -> Unit,
    onCreateNew: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    // Sort workspaces: default workspace first, then others by name
    val sortedWorkspaces = workspaces.sortedWith(
        compareBy(
            { it.id != defaultWorkspaceId }, // false (default) comes before true (others)
            { it.name } // alphabetical for non-default workspaces
        )
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(max = 400.dp), // Max height constraint
        shape = RoundedCornerShape(8.dp),
        shadowElevation = 8.dp,
        tonalElevation = 2.dp
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(vertical = 8.dp)
        ) {
            // Workspace items
            items(sortedWorkspaces) { workspace ->
                WorkspaceDropdownItem(
                    workspace = workspace,
                    isDefault = workspace.id == defaultWorkspaceId,
                    isSelected = workspace.id == currentWorkspaceId,
                    onClick = { onSelect(workspace.id) }
                )
            }

            // "+ New workspace" button (T086)
            item {
                CreateWorkspaceButton(onClick = onCreateNew)
            }
        }
    }
}

/**
 * WorkspaceDropdownItem - Individual workspace item in dropdown list.
 *
 * **Features**:
 * - Workspace avatar (32.dp size)
 * - Workspace name with ellipsis overflow
 * - "Default" label for default workspace
 * - Visual selection state (highlighted background)
 *
 * @param workspace Workspace entity to display
 * @param isDefault Whether this is the user's default workspace
 * @param isSelected Whether this workspace is currently selected
 * @param onClick Callback when item is clicked
 */
@Composable
private fun WorkspaceDropdownItem(
    workspace: WorkspaceEntity,
    isDefault: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        color = if (isSelected) {
            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)
        } else {
            MaterialTheme.colorScheme.surface
        }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Workspace avatar
            WorkspaceAvatar(
                workspaceName = workspace.name,
                size = 32.dp
            )

            // Workspace name and default label
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = workspace.name,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                // "Default" label for default workspace
                if (isDefault) {
                    Text(
                        text = "Default",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

/**
 * CreateWorkspaceButton - Button to create new workspace in dropdown.
 *
 * Part of Feature 019 Phase 8 User Story 5 (T086).
 * Displays "+ New workspace" button at bottom of workspace dropdown.
 *
 * **Features**:
 * - Plus icon + "New workspace" label
 * - Material3 design with surface interaction
 * - Divider above button for visual separation
 * - Full-width clickable area
 *
 * **Acceptance Criteria** (US5-AC1):
 * - Button visible at bottom of workspace dropdown
 * - Clicking navigates to CreateWorkspaceScreen
 *
 * @param onClick Callback when button is clicked
 */
@Composable
private fun CreateWorkspaceButton(onClick: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth()) {
        // Divider above button
        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            color = MaterialTheme.colorScheme.outlineVariant
        )

        // "+ New workspace" button
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick),
            color = MaterialTheme.colorScheme.surface
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Plus icon in circular background
                Surface(
                    modifier = Modifier.size(32.dp),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "+",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // "New workspace" label
                Text(
                    text = "New workspace",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}
