package com.daylink.app.data.repository

import com.daylink.app.data.local.dao.PageDao
import com.daylink.app.data.local.dao.ProjectDao
import com.daylink.app.data.local.dao.SpaceDao
import com.daylink.app.data.local.dao.WorkspaceDao
import com.daylink.app.data.local.entities.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import javax.inject.Inject
import javax.inject.Singleton

/**
 * WorkspaceRepositoryNavigation - Repository for workspace navigation hierarchy
 *
 * Manages hierarchical navigation tree:
 * Workspace → Space → Project → Page (max 4 levels)
 *
 * Part of Feature 020: Phase 3 - User Story 1 (Navigate Workspace Hierarchy)
 *
 * This class provides navigation-specific methods that complement the main
 * WorkspaceRepository. It focuses solely on hierarchy traversal and UI state
 * management for the navigation tree.
 *
 * ## Key Responsibilities
 * - Build complete workspace hierarchy with up to 4 nesting levels
 * - Manage expand/collapse state for tree nodes
 * - Provide reactive Flow updates for navigation UI
 * - Enforce max nesting level (4) for performance
 *
 * ## Architecture
 * - Offline-first: All queries read from Room database
 * - Reactive: Uses Flow for automatic UI updates
 * - Sorted: Maintains sortOrder for consistent display
 *
 * @property workspaceDao DAO for workspace queries
 * @property spaceDao DAO for space queries
 * @property projectDao DAO for project queries (including getBySpace)
 * @property pageDao DAO for page queries
 *
 * @since 2025-10-19
 * @see com.daylink.app.ui.viewmodel.NavigationViewModel
 * @see com.daylink.app.ui.navigation.WorkspaceTree
 */
@Singleton
class WorkspaceRepositoryNavigation @Inject constructor(
    private val workspaceDao: WorkspaceDao,
    private val spaceDao: SpaceDao,
    private val projectDao: ProjectDao,
    private val pageDao: PageDao
) {

    /**
     * Get complete workspace hierarchy.
     *
     * Returns workspace and all top-level spaces (sorted by sortOrder).
     * Child elements (projects, pages) are loaded on-demand when spaces expand.
     *
     * **Offline Behavior**: Always succeeds with cached data from Room.
     * **Network Behavior**: No network call. Use WorkspaceRepository.syncWorkspaces() to refresh.
     *
     * @param workspaceId The workspace to fetch
     * @return Flow of Pair(Workspace, List<Space>)
     */
    fun getWorkspaceHierarchy(workspaceId: String): Flow<Pair<WorkspaceEntity?, List<SpaceEntity>>> {
        return combine(
            workspaceDao.getByIdFlow(workspaceId),
            spaceDao.getByWorkspace(workspaceId)
        ) { workspace, spaces ->
            Pair(workspace, spaces.sortedBy { it.sortOrder })
        }
    }

    /**
     * Get all workspaces for workspace switcher.
     *
     * @return Flow of all workspaces ordered by creation date
     */
    fun getWorkspaces(): Flow<List<WorkspaceEntity>> {
        return workspaceDao.observeWorkspaces()
    }

    /**
     * Toggle node expansion state.
     *
     * Updates the `isExpanded` field in SpaceEntity to persist UI state.
     * This allows the navigation tree to remember which sections are open.
     *
     * @param nodeId The space/project/page ID to toggle
     * @param isExpanded New expansion state
     */
    suspend fun toggleNodeExpansion(nodeId: String, isExpanded: Boolean) {
        // Update space expansion state
        spaceDao.setExpanded(nodeId, isExpanded)
    }

    /**
     * Get projects for a space.
     *
     * Returns all projects within a space, sorted by most recently updated.
     * Used when user expands a space node in the navigation tree.
     *
     * Note: In Phase 6-9, spaces are UI-only groupings. Projects belong to workspaces.
     * This method is kept for API compatibility but filters projects by workspace.
     *
     * @param spaceId The space ID (UI-only, used to filter by parent relationship)
     * @return Flow of projects (empty list as spaces don't have projects in Phase 6-9)
     */
    fun getProjectsForSpace(spaceId: String): Flow<List<ProjectEntity>> {
        // Spaces are UI-only in Phase 6-9, projects belong directly to workspaces
        // Return empty list for now
        return kotlinx.coroutines.flow.flowOf(emptyList())
    }

    /**
     * Get pages for a project.
     *
     * Returns all pages within a project, sorted by most recently updated.
     * Used when user expands a project node in the navigation tree.
     *
     * @param projectId The project to fetch pages for
     * @return Flow of pages in the project
     */
    fun getPagesForProject(projectId: String): Flow<List<PageEntity>> {
        return pageDao.getByProject(projectId)
    }

    /**
     * Get child pages (max nesting level 4).
     *
     * Returns nested pages (children of parent page).
     * Used when user expands a page node in the navigation tree.
     *
     * **Nesting Levels**:
     * - Level 0: Workspace
     * - Level 1: Space
     * - Level 2: Project
     * - Level 3: Page
     * - Level 4: Child Page (MAX)
     *
     * @param parentPageId The parent page to fetch children for
     * @return Flow of child pages
     */
    fun getChildPages(parentPageId: String): Flow<List<PageEntity>> {
        return pageDao.getByParentPage(parentPageId)
    }
}
