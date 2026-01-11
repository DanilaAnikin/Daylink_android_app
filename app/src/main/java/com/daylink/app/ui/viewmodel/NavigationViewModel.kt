package com.daylink.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.daylink.app.data.local.entities.SpaceEntity
import com.daylink.app.data.local.entities.WorkspaceEntity
import com.daylink.app.data.repository.WorkspaceRepositoryNavigation
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Navigation state for workspace hierarchy.
 *
 * Immutable data class representing the current navigation state.
 *
 * @property currentWorkspace The currently selected workspace (null if none)
 * @property spaces List of top-level spaces in the current workspace
 * @property expandedNodes Set of node IDs that are currently expanded
 * @property isLoading True if loading workspace hierarchy
 * @property error Error message if loading failed (null if no error)
 */
data class NavigationState(
    val currentWorkspace: WorkspaceEntity? = null,
    val spaces: List<SpaceEntity> = emptyList(),
    val expandedNodes: Set<String> = emptySet(),
    val isLoading: Boolean = false,
    val error: String? = null
)

/**
 * NavigationViewModel - ViewModel for workspace navigation hierarchy
 *
 * Manages:
 * - Workspace hierarchy state (workspace, spaces, projects, pages)
 * - Expand/collapse state for tree nodes
 * - Workspace switching
 * - State persistence (TODO: implement in T045)
 *
 * Part of Feature 020: Phase 3 - User Story 1 (Navigate Workspace Hierarchy)
 *
 * ## Architecture
 * - Uses StateFlow for reactive UI updates
 * - Persists expand/collapse state to Room database via repository
 * - Lifecycle-aware (survives configuration changes)
 *
 * ## Usage Example
 * ```kotlin
 * @Composable
 * fun NavigationScreen(viewModel: NavigationViewModel = hiltViewModel()) {
 *     val state by viewModel.navigationState.collectAsState()
 *
 *     WorkspaceTree(
 *         spaces = state.spaces,
 *         expandedNodes = state.expandedNodes,
 *         onNodeExpand = viewModel::expandNode,
 *         onNodeCollapse = viewModel::collapseNode,
 *         onNodeClick = { /* navigate */ }
 *     )
 * }
 * ```
 *
 * @property workspaceRepository Repository for navigation hierarchy queries
 *
 * @since 2025-10-19
 * @see NavigationState
 * @see com.daylink.app.ui.navigation.WorkspaceTree
 */
@HiltViewModel
class NavigationViewModel @Inject constructor(
    private val workspaceRepository: WorkspaceRepositoryNavigation
) : ViewModel() {

    private val _navigationState = MutableStateFlow(NavigationState())
    val navigationState: StateFlow<NavigationState> = _navigationState.asStateFlow()

    /**
     * Load workspace hierarchy.
     *
     * Fetches workspace and top-level spaces from repository.
     * Subscribes to Flow for automatic updates when data changes.
     *
     * @param workspaceId The workspace to load
     */
    fun loadWorkspaceHierarchy(workspaceId: String) {
        viewModelScope.launch {
            _navigationState.value = _navigationState.value.copy(isLoading = true)

            try {
                workspaceRepository.getWorkspaceHierarchy(workspaceId).collect { (workspace, spaces) ->
                    _navigationState.value = _navigationState.value.copy(
                        currentWorkspace = workspace,
                        spaces = spaces,
                        isLoading = false,
                        error = null
                    )
                }
            } catch (e: Exception) {
                _navigationState.value = _navigationState.value.copy(
                    isLoading = false,
                    error = e.message ?: "Failed to load workspace"
                )
            }
        }
    }

    /**
     * Expand a node in the hierarchy.
     *
     * Adds node to expandedNodes set and persists state to Room database.
     * UI will automatically update via StateFlow.
     *
     * @param nodeId The space/project/page ID to expand
     */
    fun expandNode(nodeId: String) {
        val currentExpanded = _navigationState.value.expandedNodes.toMutableSet()
        currentExpanded.add(nodeId)
        _navigationState.value = _navigationState.value.copy(expandedNodes = currentExpanded)

        // Persist to Room database
        viewModelScope.launch {
            workspaceRepository.toggleNodeExpansion(nodeId, true)
        }
    }

    /**
     * Collapse a node in the hierarchy.
     *
     * Removes node from expandedNodes set and persists state to Room database.
     * UI will automatically update via StateFlow.
     *
     * @param nodeId The space/project/page ID to collapse
     */
    fun collapseNode(nodeId: String) {
        val currentExpanded = _navigationState.value.expandedNodes.toMutableSet()
        currentExpanded.remove(nodeId)
        _navigationState.value = _navigationState.value.copy(expandedNodes = currentExpanded)

        // Persist to Room database
        viewModelScope.launch {
            workspaceRepository.toggleNodeExpansion(nodeId, false)
        }
    }

    /**
     * Select a different workspace.
     *
     * Loads hierarchy for the selected workspace.
     * Clears expand/collapse state when switching workspaces.
     *
     * @param workspaceId The workspace to switch to
     */
    fun selectWorkspace(workspaceId: String) {
        // Clear expanded nodes when switching workspaces
        _navigationState.value = _navigationState.value.copy(expandedNodes = emptySet())
        loadWorkspaceHierarchy(workspaceId)
    }

    /**
     * Restore expanded state from persistence.
     *
     * TODO: Implement in T045 with SharedPreferences
     * Will load previously expanded node IDs from local storage
     * and restore navigation tree state.
     */
    fun restoreExpandedState() {
        // TODO: Load from SharedPreferences in T045
        // val expandedNodesJson = sharedPreferences.getString(PREF_EXPANDED_NODES, null)
        // if (expandedNodesJson != null) {
        //     val expandedNodes = expandedNodesJson.split(",").toSet()
        //     _navigationState.value = _navigationState.value.copy(expandedNodes = expandedNodes)
        // }
    }
}
