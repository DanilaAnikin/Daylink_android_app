package com.daylink.app.ui.components.navigation

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.daylink.app.ui.viewmodels.WorkspaceViewModel

/**
 * WorkspaceDropdownExample - Example integration of WorkspaceDropdown into app UI.
 *
 * Part of Feature 019 User Story 1: Workspace Switcher Navigation.
 * This composable demonstrates how to integrate the WorkspaceDropdown component
 * into an app's navigation structure (Sidebar, TopBar, etc.).
 *
 * **Integration Points**:
 * - Observes WorkspaceViewModel for workspace state
 * - Handles workspace selection via ViewModel
 * - Manages UI state reactively
 *
 * **Usage in Sidebar**:
 * ```kotlin
 * @Composable
 * fun AppSidebar() {
 *     Column(modifier = Modifier.fillMaxWidth()) {
 *         // WORKSPACE category
 *         Text(
 *             text = "WORKSPACE",
 *             style = MaterialTheme.typography.labelSmall,
 *             modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
 *         )
 *
 *         // Workspace dropdown
 *         WorkspaceDropdownExample()
 *
 *         Divider(modifier = Modifier.padding(vertical = 8.dp))
 *
 *         // SPACE category
 *         Text(
 *             text = "SPACE",
 *             style = MaterialTheme.typography.labelSmall,
 *             modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
 *         )
 *         // ... space navigation items
 *
 *         // APPS category
 *         Text(
 *             text = "APPS",
 *             style = MaterialTheme.typography.labelSmall,
 *             modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
 *         )
 *         // ... app navigation items (Projects, Issues, etc.)
 *     }
 * }
 * ```
 *
 * **Acceptance Criteria** (US1):
 * - Shows current workspace name and avatar
 * - Dropdown opens on tap
 * - Shows all workspaces with default workspace first
 * - Switching workspace updates UI within 3 seconds
 *
 * @param viewModel WorkspaceViewModel injected via Hilt
 * @param modifier Optional modifier for layout customization
 *
 * @since 2025-10-18
 */
@Composable
fun WorkspaceDropdownExample(
    viewModel: WorkspaceViewModel = hiltViewModel(),
    modifier: Modifier = Modifier
) {
    // Observe workspace state from ViewModel
    val workspaces by viewModel.workspaces.collectAsState()
    val currentWorkspaceId by viewModel.currentWorkspaceId.collectAsState()
    val defaultWorkspaceId by viewModel.defaultWorkspaceId.collectAsState()

    // Find current workspace entity
    val currentWorkspace = workspaces.firstOrNull { it.id == currentWorkspaceId }

    // Render workspace dropdown
    WorkspaceDropdown(
        currentWorkspace = currentWorkspace,
        workspaces = workspaces,
        defaultWorkspaceId = defaultWorkspaceId,
        onWorkspaceSelect = { workspaceId ->
            viewModel.switchWorkspace(workspaceId)
        },
        modifier = modifier
    )
}
