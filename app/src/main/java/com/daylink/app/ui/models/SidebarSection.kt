package com.daylink.app.ui.models

/**
 * SidebarSection - Sealed class representing sections in the sidebar navigation.
 *
 * Part of Feature 019 Phase 6: User Story 3 (T058).
 * Defines the three-level hierarchy: WORKSPACE → SPACE → APPS.
 *
 * **Purpose**:
 * - Organize sidebar into distinct sections with type safety
 * - Enable different rendering logic per section
 * - Track state for each section independently
 *
 * **Hierarchy**:
 * 1. WorkspaceSection (top) - Shows current workspace + settings
 * 2. SpaceSection (middle) - Shows current space + new space button
 * 3. AppsSection (bottom) - Shows navigation items (Projects, Issues, etc.)
 *
 * **Usage Example**:
 * ```
 * val workspaceSection = SidebarSection.WorkspaceSection(
 *     workspaceName = "Engineering Team",
 *     workspaceId = "workspace-123"
 * )
 *
 * val spaceSection = SidebarSection.SpaceSection(
 *     spaceName = "Personal",
 *     spaceId = "space-456"
 * )
 *
 * val appsSection = SidebarSection.AppsSection(
 *     items = listOf(
 *         SidebarItem(id = "projects", label = "Projects", icon = Icons.Default.Folder, route = "projects"),
 *         SidebarItem(id = "issues", label = "Issues", icon = Icons.Default.BugReport, route = "issues")
 *     )
 * )
 * ```
 *
 * **Integration**:
 * - WorkspaceViewModel creates sections from state
 * - Sidebar composable renders each section
 * - Each section has dedicated UI component
 *
 * @since 2025-10-18
 * @see SidebarItem
 * @see com.daylink.app.ui.components.navigation.Sidebar
 * @see com.daylink.app.ui.viewmodels.WorkspaceViewModel
 */
sealed class SidebarSection {
    /**
     * WorkspaceSection - Top section showing current workspace.
     *
     * **Features**:
     * - Workspace name + avatar (from WorkspaceDropdownTrigger)
     * - Settings button (gear icon)
     * - Click opens workspace dropdown
     *
     * **Rendered By**: WorkspaceSidebarSection composable
     *
     * @param workspaceName Display name of current workspace
     * @param workspaceId UUID of current workspace
     */
    data class WorkspaceSection(
        val workspaceName: String,
        val workspaceId: String
    ) : SidebarSection()

    /**
     * SpaceSection - Middle section showing current space.
     *
     * **Features**:
     * - Space name + icon (from SpaceDropdownTrigger)
     * - New space button (plus icon)
     * - Click opens space dropdown
     *
     * **Null Handling**:
     * - spaceName = null → shows "All Spaces"
     * - spaceId = null → no space filter active
     *
     * **Rendered By**: SpaceSidebarSection composable
     *
     * @param spaceName Display name of current space (or null for "All Spaces")
     * @param spaceId UUID of current space (or null for no filter)
     */
    data class SpaceSection(
        val spaceName: String?,
        val spaceId: String?
    ) : SidebarSection()

    /**
     * AppsSection - Bottom section showing navigation items.
     *
     * **Features**:
     * - List of app items (Projects, Issues, etc.)
     * - Highlight active item based on route
     * - Click navigates to route
     *
     * **Rendered By**: AppsSidebarSection composable
     *
     * @param items List of navigation items to display
     */
    data class AppsSection(
        val items: List<SidebarItem>
    ) : SidebarSection()
}
