package com.daylink.app.ui.navigation

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.daylink.app.data.local.entities.SpaceEntity

/**
 * WorkspaceTree - Hierarchical workspace tree with expand/collapse
 *
 * Features:
 * - 40dp row height per TreeNodeItem
 * - 16dp indent per hierarchy level
 * - Max 4 nesting levels (Workspace → Space → Project → Page)
 * - Expand/collapse arrows (▶/▼)
 * - Lazy loading for performance
 *
 * Part of Feature 020: Phase 3 - User Story 1 (Navigate Workspace Hierarchy)
 *
 * ## Hierarchy Structure
 * - Level 0: Workspace (displayed in WorkspaceSwitcher)
 * - Level 1: Space (shown here as top-level nodes)
 * - Level 2: Project (shown when space is expanded)
 * - Level 3: Page (shown when project is expanded)
 * - Level 4: Child Page (shown when page is expanded, MAX)
 *
 * ## Performance
 * - Uses LazyColumn for virtualized scrolling
 * - Only renders visible items + buffer
 * - Stable keys for efficient recomposition
 * - Target: <1s to render 100 spaces
 *
 * ## Usage Example
 * ```kotlin
 * val state by viewModel.navigationState.collectAsState()
 *
 * WorkspaceTree(
 *     spaces = state.spaces,
 *     expandedNodes = state.expandedNodes,
 *     onNodeExpand = viewModel::expandNode,
 *     onNodeCollapse = viewModel::collapseNode,
 *     onNodeClick = { nodeId -> navigateToNode(nodeId) }
 * )
 * ```
 *
 * @param spaces List of top-level spaces in the workspace
 * @param expandedNodes Set of node IDs that are currently expanded
 * @param onNodeExpand Callback when a node is expanded
 * @param onNodeCollapse Callback when a node is collapsed
 * @param onNodeClick Callback when a node is clicked
 * @param modifier Optional modifier for the component
 *
 * @since 2025-10-19
 * @see TreeNodeItem
 * @see com.daylink.app.ui.viewmodel.NavigationViewModel
 */
@Composable
fun WorkspaceTree(
    spaces: List<SpaceEntity>,
    expandedNodes: Set<String>,
    onNodeExpand: (String) -> Unit,
    onNodeCollapse: (String) -> Unit,
    onNodeClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(vertical = 8.dp)
    ) {
        // Render each space
        items(spaces, key = { it.id }) { space ->
            // Level 1: Space
            TreeNodeItem(
                id = space.id,
                name = space.name,
                icon = space.icon ?: "📁",
                nestingLevel = 0,
                isExpanded = expandedNodes.contains(space.id),
                hasChildren = true, // Spaces can have projects
                onExpandToggle = { id, expand ->
                    if (expand) onNodeExpand(id) else onNodeCollapse(id)
                },
                onClick = { onNodeClick(space.id) }
            )

            // TODO: Render child projects/pages when expanded
            // This requires loading projects/pages data from NavigationViewModel
            // For now, only showing spaces (Level 1)
            //
            // Future implementation will:
            // - Load projects for space from NavigationViewModel
            // - Render Level 2 (Projects) with 16dp indent
            // - Load pages for project from NavigationViewModel
            // - Render Level 3 (Pages) with 32dp indent
            // - Load child pages for page from NavigationViewModel
            // - Render Level 4 (Child Pages) with 48dp indent (MAX)
        }
    }
}
