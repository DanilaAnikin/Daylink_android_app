/**
 * WorkspaceDropdown.kt - Workspace Selector Component
 *
 * Part of Android TopAppBar components implementing workspace selection.
 * Provides a dropdown menu for switching between user workspaces with Material3 styling.
 *
 * **Architecture Layer**: UI Component Layer
 * **Design Pattern**: Stateless Composable with State Hoisting
 * **Key Features**:
 * - Material3 DropdownMenu with workspace list
 * - Visual indicator for selected workspace
 * - Personal workspace badge
 * - Empty state handling
 * - Light/dark theme support
 *
 * @since 2025-12-18
 */
package com.daylink.app.ui.components.common

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.daylink.app.data.local.entities.WorkspaceEntity

/**
 * Workspace dropdown selector component.
 *
 * Displays current workspace name with dropdown icon. When clicked, shows a menu
 * with all available workspaces. Each workspace shows a folder icon, name, and
 * "Personal" badge if applicable. The selected workspace is highlighted with a
 * checkmark and primary color.
 *
 * **State Management**: This is a stateless composable. All state (expanded, selection)
 * is managed by parent component and passed via parameters.
 *
 * **Usage Example**:
 * ```kotlin
 * var expanded by remember { mutableStateOf(false) }
 * WorkspaceDropdown(
 *     workspaces = workspaceList,
 *     currentWorkspace = selectedWorkspace,
 *     expanded = expanded,
 *     onExpandedChange = { expanded = it },
 *     onWorkspaceSelect = { workspace ->
 *         viewModel.selectWorkspace(workspace)
 *     }
 * )
 * ```
 *
 * @param workspaces List of all available workspaces
 * @param currentWorkspace Currently selected workspace (null if none selected)
 * @param expanded Whether dropdown menu is currently visible
 * @param onExpandedChange Callback to update expanded state
 * @param onWorkspaceSelect Callback invoked when workspace is selected
 * @param modifier Optional modifier for the component
 */
@Composable
fun WorkspaceDropdown(
    workspaces: List<WorkspaceEntity>,
    currentWorkspace: WorkspaceEntity?,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onWorkspaceSelect: (WorkspaceEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier) {
        // Trigger button
        TextButton(
            onClick = { onExpandedChange(!expanded) },
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Folder,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = currentWorkspace?.name ?: "Workspace",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurface
            )
            Icon(
                imageVector = Icons.Default.KeyboardArrowDown,
                contentDescription = "Expand",
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Dropdown menu
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { onExpandedChange(false) }
        ) {
            if (workspaces.isEmpty()) {
                DropdownMenuItem(
                    text = { Text("No workspaces") },
                    onClick = { },
                    enabled = false
                )
            } else {
                workspaces.forEach { workspace ->
                    val isSelected = workspace.id == currentWorkspace?.id
                    DropdownMenuItem(
                        text = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Folder,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                    tint = if (isSelected) MaterialTheme.colorScheme.primary
                                           else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = workspace.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                    )
                                    if (workspace.isPersonal) {
                                        Text(
                                            text = "Personal",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        },
                        onClick = { onWorkspaceSelect(workspace) },
                        trailingIcon = if (isSelected) {
                            {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = "Selected",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        } else null
                    )
                }
            }
        }
    }
}
