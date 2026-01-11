package com.daylink.app.ui.components.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.DropdownMenu
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.daylink.app.data.local.entities.WorkspaceEntity

/**
 * WorkspaceDropdown - Complete workspace dropdown menu component.
 *
 * Part of Feature 019 User Story 1: Workspace Switcher Navigation.
 * Part of Feature 019 Phase 8 User Story 5 (T086): Added workspace creation support.
 * Combines trigger button and dropdown content with Material3 DropdownMenu.
 *
 * **Features**:
 * - Trigger button showing current workspace
 * - Expandable dropdown menu with workspace list
 * - Default workspace prioritization
 * - State management for expanded/collapsed
 * - Automatic dismissal on selection
 * - "+ New workspace" button (T086)
 *
 * **Design**:
 * - Material3 DropdownMenu for native Android UX
 * - Composable architecture (trigger + content)
 * - State hoisting for expanded state
 *
 * **Acceptance Criteria** (US1-AC1, US1-AC2, US1-AC5, US5-AC1):
 * - Tap trigger to open dropdown menu
 * - Shows all workspaces with avatars and names
 * - Default workspace appears first with "Default" label
 * - Selecting workspace triggers onSelect callback
 * - Menu dismisses after selection
 * - "+ New workspace" button navigates to creation screen
 *
 * **Performance** (SC-004):
 * - <3 seconds for workspace switch (handled by ViewModel)
 * - UI updates immediately on selection
 *
 * **Usage**:
 * ```
 * WorkspaceDropdown(
 *     currentWorkspace = currentWorkspace,
 *     workspaces = allWorkspaces,
 *     defaultWorkspaceId = personalWorkspace.id,
 *     onWorkspaceSelect = { workspaceId ->
 *         viewModel.switchWorkspace(workspaceId)
 *     },
 *     onCreateNew = { navController.navigate("workspace/create") }
 * )
 * ```
 *
 * @param currentWorkspace Currently selected workspace (null if none selected)
 * @param workspaces List of all user's workspaces
 * @param defaultWorkspaceId ID of user's default workspace (personal workspace)
 * @param onWorkspaceSelect Callback when workspace is selected (receives workspace ID)
 * @param onCreateNew Callback when "+ New workspace" button is clicked (T086)
 * @param modifier Optional modifier for layout customization
 *
 * @since 2025-10-18
 */
@Composable
fun WorkspaceDropdown(
    currentWorkspace: WorkspaceEntity?,
    workspaces: List<WorkspaceEntity>,
    defaultWorkspaceId: String?,
    onWorkspaceSelect: (String) -> Unit,
    onCreateNew: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxWidth()) {
        // Trigger button
        WorkspaceDropdownTrigger(
            workspaceName = currentWorkspace?.name ?: "Select Workspace",
            onClick = { expanded = true },
            modifier = Modifier.testTag("workspace_dropdown_trigger")
        )

        // Dropdown menu (Material3 DropdownMenu)
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier
                .fillMaxWidth(0.9f) // 90% of parent width
                .testTag("workspace_dropdown_menu")
        ) {
            WorkspaceDropdownContent(
                workspaces = workspaces,
                currentWorkspaceId = currentWorkspace?.id,
                defaultWorkspaceId = defaultWorkspaceId,
                onSelect = { workspaceId ->
                    onWorkspaceSelect(workspaceId)
                    expanded = false // Dismiss menu after selection
                },
                onCreateNew = {
                    onCreateNew()
                    expanded = false // Dismiss menu after clicking create
                }
            )
        }
    }
}
