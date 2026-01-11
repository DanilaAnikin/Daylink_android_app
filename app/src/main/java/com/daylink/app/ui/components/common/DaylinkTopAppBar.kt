/**
 * DaylinkTopAppBar.kt - Primary Top App Bar Component
 *
 * Part of Android Native Refactoring implementing Material3 top app bar.
 * Provides the main top navigation bar for the Daylink app with workspace/space
 * selection, user avatar, and settings menu.
 *
 * **Architecture Layer**: UI Component Layer
 * **Design Pattern**: Stateless Composable with State Hoisting
 * **Key Features**:
 * - Material3 TopAppBar with custom title layout
 * - Workspace and Space dropdowns with "/" separator
 * - User avatar with click handler (for profile/account menu)
 * - Settings menu icon (three vertical dots)
 * - Loading state for spaces during workspace changes
 * - Light/dark theme support
 *
 * **Layout Structure**:
 * ```
 * [User Avatar] [Workspace ▼] / [Space ▼]    [⋮]
 * ```
 *
 * @since 2025-12-18
 * @see WorkspaceDropdown for workspace selection component
 * @see SpaceDropdown for space selection component
 */
package com.daylink.app.ui.components.common

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.daylink.app.data.local.entities.WorkspaceEntity
import com.daylink.app.network.models.SpaceDto

/**
 * Common TopAppBar component for Daylink app.
 *
 * Displays user avatar, workspace/space selectors, and settings menu. The workspace
 * and space dropdowns allow quick switching between contexts. The user avatar opens
 * profile/account menu, and the settings icon opens app settings.
 *
 * **State Management**: This is a stateless composable following the BottomNav pattern.
 * All state (selections, loading states, dropdown visibility) is managed internally
 * or by parent components through callbacks.
 *
 * **Navigation Flow**:
 * 1. User clicks workspace dropdown → selects workspace → spaces load → first space auto-selected
 * 2. User clicks space dropdown → selects space → current context updated
 * 3. User clicks avatar → profile/account menu opens
 * 4. User clicks settings → settings screen opens
 *
 * **Usage Example**:
 * ```kotlin
 * val viewModel: MainViewModel = viewModel()
 * val workspaces by viewModel.workspaces.collectAsState()
 * val currentWorkspace by viewModel.currentWorkspace.collectAsState()
 * val spaces by viewModel.spaces.collectAsState()
 * val currentSpace by viewModel.currentSpace.collectAsState()
 * val isLoadingSpaces by viewModel.isLoadingSpaces.collectAsState()
 * val userInitial by viewModel.userInitial.collectAsState()
 *
 * DaylinkTopAppBar(
 *     userInitial = userInitial,
 *     onUserClick = { navController.navigate("profile") },
 *     workspaces = workspaces,
 *     currentWorkspace = currentWorkspace,
 *     onWorkspaceSelect = { viewModel.selectWorkspace(it) },
 *     spaces = spaces,
 *     currentSpace = currentSpace,
 *     onSpaceSelect = { viewModel.selectSpace(it) },
 *     isLoadingSpaces = isLoadingSpaces,
 *     onSettingsClick = { navController.navigate("settings") }
 * )
 * ```
 *
 * @param userInitial User's initial letter for avatar (e.g., "A" for Alice)
 * @param userName User's username or display name
 * @param userEmail User's email address
 * @param onUserClick Callback invoked when user avatar is clicked
 * @param workspaces List of all available workspaces
 * @param currentWorkspace Currently selected workspace
 * @param onWorkspaceSelect Callback invoked when workspace is selected
 * @param spaces List of all spaces in current workspace
 * @param currentSpace Currently selected space
 * @param onSpaceSelect Callback invoked when space is selected
 * @param isLoadingSpaces Whether spaces are currently being loaded
 * @param onSettingsClick Callback invoked when settings menu is clicked
 * @param modifier Optional modifier for the app bar
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DaylinkTopAppBar(
    // User
    userInitial: String,
    userName: String? = null,
    userEmail: String? = null,
    onUserClick: () -> Unit,

    // Workspace
    workspaces: List<WorkspaceEntity>,
    currentWorkspace: WorkspaceEntity?,
    onWorkspaceSelect: (WorkspaceEntity) -> Unit,

    // Space
    spaces: List<SpaceDto>,
    currentSpace: SpaceDto?,
    onSpaceSelect: (SpaceDto) -> Unit,
    isLoadingSpaces: Boolean,

    // Settings
    onSettingsClick: () -> Unit,

    modifier: Modifier = Modifier
) {
    var workspaceDropdownExpanded by remember { mutableStateOf(false) }
    var spaceDropdownExpanded by remember { mutableStateOf(false) }
    var showUserDropdown by remember { mutableStateOf(false) }

    TopAppBar(
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Start,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Workspace Dropdown
                WorkspaceDropdown(
                    workspaces = workspaces,
                    currentWorkspace = currentWorkspace,
                    expanded = workspaceDropdownExpanded,
                    onExpandedChange = { workspaceDropdownExpanded = it },
                    onWorkspaceSelect = { workspace ->
                        onWorkspaceSelect(workspace)
                        workspaceDropdownExpanded = false
                    }
                )

                // Separator
                Text(
                    text = "/",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 2.dp)
                )

                // Space Dropdown
                SpaceDropdown(
                    spaces = spaces,
                    currentSpace = currentSpace,
                    expanded = spaceDropdownExpanded,
                    onExpandedChange = { spaceDropdownExpanded = it },
                    onSpaceSelect = { space ->
                        onSpaceSelect(space)
                        spaceDropdownExpanded = false
                    },
                    isLoading = isLoadingSpaces
                )
            }
        },
        navigationIcon = {
            // User Avatar with Dropdown
            Box {
                // Avatar box with click handler
                Box(
                    modifier = Modifier
                        .padding(start = 8.dp)
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .clickable { showUserDropdown = !showUserDropdown },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = userInitial,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }

                // User dropdown
                DropdownMenu(
                    expanded = showUserDropdown,
                    onDismissRequest = { showUserDropdown = false },
                    modifier = Modifier.width(200.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp)
                    ) {
                        // User name
                        Text(
                            text = userName ?: "User",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        // User email
                        Text(
                            text = userEmail ?: "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        actions = {
            // Settings (three dots menu)
            IconButton(onClick = onSettingsClick) {
                Icon(
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = "Settings",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        modifier = modifier
    )
}
