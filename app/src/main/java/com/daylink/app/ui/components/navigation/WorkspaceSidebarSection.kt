package com.daylink.app.ui.components.navigation

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * WorkspaceSidebarSection - Workspace section in sidebar navigation.
 *
 * Part of Feature 019 Phase 6: User Story 3 (T059).
 * Top section of sidebar showing current workspace with settings button.
 *
 * **Features**:
 * - Displays workspace name + avatar using WorkspaceDropdownTrigger
 * - Settings button with gear icon (navigates to workspace settings)
 * - Click on workspace name opens workspace dropdown
 * - Horizontal divider below section
 *
 * **Design**:
 * - Layout: [WorkspaceDropdownTrigger] [Settings Icon]
 * - Material3 colors and spacing
 * - 16dp horizontal padding, 12dp vertical padding
 *
 * **Acceptance Criteria**:
 * - Renders workspace name and avatar
 * - Clicking workspace opens dropdown (callback)
 * - Clicking settings navigates to settings (callback)
 * - Visual separation from space section below
 *
 * **Usage Example**:
 * ```
 * WorkspaceSidebarSection(
 *     workspaceName = "Engineering Team",
 *     workspaceId = "workspace-123",
 *     onWorkspaceClick = { /* Open workspace dropdown */ },
 *     onSettingsClick = { /* Navigate to settings */ }
 * )
 * ```
 *
 * @param workspaceName Display name of current workspace
 * @param workspaceId UUID of current workspace
 * @param onWorkspaceClick Callback when workspace dropdown trigger is clicked
 * @param onSettingsClick Callback when Settings button is clicked
 * @param modifier Optional modifier for layout customization
 *
 * @since 2025-10-18
 * @see WorkspaceDropdownTrigger
 * @see com.daylink.app.ui.models.SidebarSection.WorkspaceSection
 */
@Composable
fun WorkspaceSidebarSection(
    workspaceName: String,
    workspaceId: String,
    onWorkspaceClick: () -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Workspace dropdown trigger (name + avatar + chevron)
            WorkspaceDropdownTrigger(
                workspaceName = workspaceName,
                onClick = onWorkspaceClick,
                modifier = Modifier.weight(1f)
            )

            // Settings button (gear icon)
            IconButton(
                onClick = onSettingsClick,
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = "Settings",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Divider below workspace section
        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 16.dp),
            color = MaterialTheme.colorScheme.outlineVariant
        )
    }
}
