package com.daylink.app.ui.models

import androidx.compose.ui.graphics.vector.ImageVector

/**
 * SidebarItem - Data class representing a navigation item in the sidebar.
 *
 * Part of Feature 019 Phase 6: User Story 3 (T057).
 * Represents individual app items (Projects, Issues, etc.) in the sidebar navigation.
 *
 * **Purpose**:
 * - Define structure for sidebar navigation items
 * - Track active state for visual highlighting
 * - Associate icon and route with each item
 *
 * **Usage Example**:
 * ```
 * val projectsItem = SidebarItem(
 *     id = "projects",
 *     label = "Projects",
 *     icon = Icons.Default.Folder,
 *     route = "projects",
 *     isActive = true
 * )
 * ```
 *
 * **Integration**:
 * - Used by AppsSidebarSection to render navigation items
 * - Created by WorkspaceViewModel based on current route
 * - Active state updates when route changes
 *
 * @param id Unique identifier for this sidebar item (e.g., "projects", "issues")
 * @param label Display text shown in sidebar (e.g., "Projects", "Issues")
 * @param icon Material icon displayed next to label
 * @param route Navigation route to navigate to when clicked (e.g., "projects", "issues")
 * @param isActive Whether this item is currently active (shown with highlight)
 *
 * @since 2025-10-18
 * @see SidebarSection.AppsSection
 * @see com.daylink.app.ui.components.navigation.AppsSidebarSection
 */
data class SidebarItem(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val route: String,
    val isActive: Boolean = false
)
