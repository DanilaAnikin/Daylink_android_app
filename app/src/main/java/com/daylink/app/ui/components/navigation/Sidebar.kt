package com.daylink.app.ui.components.navigation

import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.daylink.app.ui.models.SidebarSection

/**
 * Sidebar - Main sidebar navigation component with three-level hierarchy.
 *
 * Part of Feature 019 Phase 6: User Story 3 (T062).
 * Implements WORKSPACE → SPACE → APPS navigation hierarchy.
 *
 * **Features**:
 * - Three-level vertical hierarchy
 * - WorkspaceSection at top (workspace name + settings)
 * - SpaceSection in middle (space name + new space)
 * - AppsSection at bottom (navigation items)
 * - Dividers between sections
 * - Scrollable when content overflows
 *
 * **Design**:
 * - Material3 surface background
 * - Vertical Column layout
 * - Fixed width (240.dp recommended for sidebar)
 * - Full height with scroll support
 *
 * **Acceptance Criteria**:
 * - Renders all three sections in order
 * - Sections separated by dividers
 * - Callbacks fire correctly for all interactions
 * - Scrollable when content exceeds viewport
 * - Updates reactively when sections change
 *
 * **Usage Example**:
 * ```
 * Sidebar(
 *     workspaceSection = SidebarSection.WorkspaceSection("Engineering Team", "workspace-123"),
 *     spaceSection = SidebarSection.SpaceSection("Personal", "space-456"),
 *     appsSection = SidebarSection.AppsSection(items = listOf(...)),
 *     onWorkspaceClick = { /* Open workspace dropdown */ },
 *     onSpaceClick = { /* Open space dropdown */ },
 *     onSettingsClick = { /* Navigate to settings */ },
 *     onNewSpaceClick = { /* Show create space dialog */ },
 *     onAppClick = { route -> navController.navigate(route) }
 * )
 * ```
 *
 * @param workspaceSection Workspace section data (name, ID)
 * @param spaceSection Space section data (name, ID, or null)
 * @param appsSection Apps section data (list of navigation items)
 * @param onWorkspaceClick Callback when workspace dropdown trigger is clicked
 * @param onSpaceClick Callback when space dropdown trigger is clicked
 * @param onSettingsClick Callback when Settings button is clicked
 * @param onNewSpaceClick Callback when New space button is clicked
 * @param onAppClick Callback when app item is clicked (receives route)
 * @param modifier Optional modifier for layout customization
 *
 * @since 2025-10-18
 * @see SidebarSection
 * @see WorkspaceSidebarSection
 * @see SpaceSidebarSection
 * @see AppsSidebarSection
 */
@Composable
fun Sidebar(
    workspaceSection: SidebarSection.WorkspaceSection,
    spaceSection: SidebarSection.SpaceSection,
    appsSection: SidebarSection.AppsSection,
    onWorkspaceClick: () -> Unit,
    onSpaceClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onNewSpaceClick: () -> Unit,
    onAppClick: (String) -> Unit,
    isCollapsed: Boolean = false,
    onToggleCollapse: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    // T103: Performance logging - measure sidebar recomposition time
    val startTime = remember { System.currentTimeMillis() }

    // Log recomposition completion
    LaunchedEffect(workspaceSection, spaceSection, appsSection) {
        val elapsedTime = System.currentTimeMillis() - startTime
        Log.i("Sidebar", "Sidebar recomposition completed in ${elapsedTime}ms")

        // Performance verification against target (<100ms)
        if (elapsedTime > 100) {
            Log.w("Sidebar", "Performance warning: Sidebar recomposition took ${elapsedTime}ms, exceeding 100ms target")
        }
    }

    Surface(
        modifier = modifier
            .fillMaxHeight()
            .width(if (isCollapsed) 60.dp else 240.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize(),
            horizontalAlignment = if (isCollapsed) Alignment.CenterHorizontally else Alignment.Start
        ) {
            // Toggle button at top
            IconButton(
                onClick = onToggleCollapse,
                modifier = Modifier.padding(8.dp)
            ) {
                Icon(
                    imageVector = if (isCollapsed) Icons.Filled.ChevronRight else Icons.Filled.ChevronLeft,
                    contentDescription = if (isCollapsed) "Expand sidebar" else "Collapse sidebar",
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }

            if (!isCollapsed) {
                // Show full sidebar content when expanded
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                ) {
                    // Workspace Section (top)
                    WorkspaceSidebarSection(
                        workspaceName = workspaceSection.workspaceName,
                        workspaceId = workspaceSection.workspaceId,
                        onWorkspaceClick = onWorkspaceClick,
                        onSettingsClick = onSettingsClick
                    )

                    // Space Section (middle)
                    SpaceSidebarSection(
                        spaceName = spaceSection.spaceName,
                        spaceId = spaceSection.spaceId,
                        onSpaceClick = onSpaceClick,
                        onNewSpaceClick = onNewSpaceClick
                    )

                    // Apps Section (bottom)
                    AppsSidebarSection(
                        items = appsSection.items,
                        onItemClick = onAppClick
                    )
                }
            }
        }
    }
}
