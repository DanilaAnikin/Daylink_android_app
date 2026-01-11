package com.daylink.app.ui.navigation

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.daylink.app.data.local.entities.SpaceEntity
import com.daylink.app.data.local.entities.WorkspaceEntity
import com.daylink.app.data.local.entities.FavoriteEntity

/**
 * HamburgerMenuScreen - Hamburger menu sidebar (280dp width)
 *
 * Layout:
 * 1. Workspace Switcher (top)
 * 2. FAVORITES section (horizontal scroll) - Feature 020: Phase 4 (T057)
 * 3. SPACES section (hierarchical tree)
 * 4. PRIVATE section
 * 5. Footer links (Templates, Trash, Settings)
 *
 * Part of Feature 020: Phase 3 - User Story 1 (Navigate Workspace Hierarchy)
 *
 * ## Dimensions
 * - Width: 280dp (Material Design standard for navigation drawer)
 * - Full height
 * - ScrollableColumn for overflow content
 *
 * ## Performance Targets
 * - Sidebar open: <200ms
 * - Workspace hierarchy load: <1s for 100 spaces
 * - Favorites load: <500ms
 *
 * ## Usage Example
 * ```kotlin
 * val drawerState = rememberDrawerState(DrawerValue.Closed)
 * val scope = rememberCoroutineScope()
 *
 * ModalNavigationDrawer(
 *     drawerState = drawerState,
 *     drawerContent = {
 *         HamburgerMenuScreen(
 *             currentWorkspace = state.currentWorkspace,
 *             allWorkspaces = workspaces,
 *             spaces = state.spaces,
 *             favorites = favorites,
 *             expandedNodes = state.expandedNodes,
 *             onWorkspaceSelected = viewModel::selectWorkspace,
 *             onNodeExpand = viewModel::expandNode,
 *             onNodeCollapse = viewModel::collapseNode,
 *             onNodeClick = { navigateToNode(it) },
 *             onFavoriteClick = { navigateToFavorite(it) },
 *             onFavoriteRemove = viewModel::removeFavorite,
 *             onSettingsClick = { navigateToSettings() }
 *         )
 *     }
 * ) {
 *     // Main content
 * }
 * ```
 *
 * @param currentWorkspace The currently selected workspace
 * @param allWorkspaces List of all available workspaces
 * @param spaces List of top-level spaces in current workspace
 * @param favorites List of favorites (Feature 020: Phase 4 - T057)
 * @param expandedNodes Set of expanded node IDs
 * @param onWorkspaceSelected Callback when workspace is selected
 * @param onNodeExpand Callback when node is expanded
 * @param onNodeCollapse Callback when node is collapsed
 * @param onNodeClick Callback when node is clicked
 * @param onFavoriteClick Callback when favorite is clicked (Feature 020: Phase 4 - T057)
 * @param onFavoriteRemove Callback when favorite is removed (Feature 020: Phase 4 - T057)
 * @param onSettingsClick Callback when Settings is clicked
 * @param modifier Optional modifier for the component
 *
 * @since 2025-10-19
 * @see WorkspaceSwitcher
 * @see WorkspaceTree
 * @see FavoritesSection
 */
@Composable
fun HamburgerMenuScreen(
    currentWorkspace: WorkspaceEntity?,
    allWorkspaces: List<WorkspaceEntity>,
    spaces: List<SpaceEntity>,
    favorites: List<FavoriteEntity> = emptyList(), // Feature 020: Phase 4 - T057
    expandedNodes: Set<String>,
    onWorkspaceSelected: (String) -> Unit,
    onNodeExpand: (String) -> Unit,
    onNodeCollapse: (String) -> Unit,
    onNodeClick: (String) -> Unit,
    onFavoriteClick: (FavoriteEntity) -> Unit = {}, // Feature 020: Phase 4 - T057
    onFavoriteRemove: (Int) -> Unit = {}, // Feature 020: Phase 4 - T057
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .width(280.dp)
            .fillMaxHeight()
    ) {
        // Workspace Switcher (top)
        WorkspaceSwitcher(
            currentWorkspace = currentWorkspace,
            allWorkspaces = allWorkspaces,
            onWorkspaceSelected = onWorkspaceSelected
        )

        HorizontalDivider()

        // Scrollable Content
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(vertical = 8.dp)
        ) {
            // FAVORITES Section (Feature 020: Phase 4 - T057)
            item {
                FavoritesSection(
                    favorites = favorites,
                    onFavoriteClick = onFavoriteClick,
                    onFavoriteRemove = onFavoriteRemove,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            }

            // SPACES Section Header
            item {
                SectionHeader(title = "SPACES")
            }

            // Workspace Tree - render items directly (not nested LazyColumn)
            items(spaces, key = { it.id }) { space ->
                TreeNodeItem(
                    id = space.id,
                    name = space.name,
                    icon = space.icon ?: "📁",
                    nestingLevel = 0,
                    isExpanded = expandedNodes.contains(space.id),
                    hasChildren = true,
                    onExpandToggle = { id, expand ->
                        if (expand) onNodeExpand(id) else onNodeCollapse(id)
                    },
                    onClick = { onNodeClick(space.id) }
                )
                // TODO: Render child projects/pages when expanded
            }

            // PRIVATE Section Header
            item {
                SectionHeader(title = "PRIVATE")
            }

            // TODO: Add private pages
            // This will display user's personal pages not in any workspace
        }

        HorizontalDivider()

        // Footer Links
        FooterLinks(
            onSettingsClick = onSettingsClick
        )
    }
}

/**
 * Section header with label (e.g., "FAVORITES", "SPACES", "PRIVATE")
 */
@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
    )
}

/**
 * Footer links (Templates, Trash, Settings)
 */
@Composable
private fun FooterLinks(onSettingsClick: () -> Unit) {
    Column(modifier = Modifier.padding(vertical = 8.dp)) {
        TextButton(
            onClick = { /* TODO: Navigate to Templates */ },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp)
        ) {
            Text("Templates", modifier = Modifier.fillMaxWidth())
        }

        TextButton(
            onClick = { /* TODO: Navigate to Trash */ },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp)
        ) {
            Text("Trash", modifier = Modifier.fillMaxWidth())
        }

        TextButton(
            onClick = onSettingsClick,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp)
        ) {
            Text("Settings", modifier = Modifier.fillMaxWidth())
        }
    }
}
