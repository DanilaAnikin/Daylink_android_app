package com.daylink.app.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.daylink.app.data.remote.models.CreateProjectRequest
import com.daylink.app.data.remote.models.UpdateProjectRequest
import com.daylink.app.data.repository.ProjectRepository
import com.daylink.app.domain.models.Project
import com.daylink.app.util.UiState
import com.daylink.app.util.toUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * ProjectsViewModel - ViewModel for Projects List Screen
 *
 * Part of Android Native Refactoring (Feature 017) implementing project management with
 * workspace filtering, status/priority filtering, and CRUD operations.
 * Manages UI state and user actions for the Projects list screen.
 *
 * **Architecture Layer**: Presentation Layer - MVVM Pattern
 * **Dependencies**: [ProjectRepository]
 * **State Management**: StateFlow for reactive UI updates with separate states per operation
 *
 * **Key Features**:
 * - Workspace-scoped project listing with reactive updates
 * - Filtering by status (ACTIVE, ARCHIVED) and priority (HIGH, MEDIUM, LOW)
 * - CRUD operations (Create, Update, Archive, Delete)
 * - Real-time project synchronization from server
 * - Multiple independent StateFlows for operation-specific loading/error handling
 *
 * **T020 Implementation**: Workspace Context Integration
 * - Added currentWorkspaceId StateFlow for workspace tracking
 * - Projects automatically filter by current workspace
 * - Workspace changes trigger project list refresh
 * - For Phase 3: Uses placeholder pattern (will integrate with WorkspaceViewModel in Phase 5)
 *
 * @since 2025-01-14
 * @see ProjectRepository
 * @see Project
 * @see UiState
 */
@HiltViewModel
class ProjectsViewModel @Inject constructor(
    private val projectRepository: ProjectRepository,
    private val workspaceManager: com.daylink.app.data.config.WorkspaceManager
) : ViewModel() {

    /**
     * Current workspace ID for scoping all project operations.
     *
     * T055: Integrated with WorkspaceManager to reload projects on workspace switch.
     * Subscribes to workspaceManager.currentWorkspaceId for automatic workspace context updates.
     */
    val currentWorkspaceId: StateFlow<String?> = workspaceManager.currentWorkspaceId

    /**
     * Internal mutable state for main projects list.
     *
     * Updated by [loadProjects] when workspace projects are fetched.
     * Contains all projects for the current workspace without filters.
     */
    private val _uiState = MutableStateFlow<UiState<List<Project>>>(UiState.Loading)

    /**
     * Public immutable state exposed to UI components for main projects list.
     *
     * Emits [UiState.Loading], [UiState.Success], or [UiState.Error] updates when
     * projects are loaded, filtered, or encounter errors.
     * Collected by ProjectsScreen to render project list reactively.
     */
    val uiState: StateFlow<UiState<List<Project>>> = _uiState.asStateFlow()

    /**
     * Internal mutable state for project creation operations.
     *
     * Updated by [createProject] during project creation flow.
     */
    private val _createProjectState = MutableStateFlow<UiState<Project>>(UiState.Idle)

    /**
     * Public immutable state for project creation result.
     *
     * Emits [UiState.Idle] initially, [UiState.Loading] during creation,
     * [UiState.Success] with newly created project or [UiState.Error] on failure.
     * Used by UI to show creation progress and handle errors.
     */
    val createProjectState: StateFlow<UiState<Project>> = _createProjectState.asStateFlow()

    /**
     * Internal mutable state for project update operations.
     *
     * Updated by [updateProject] during project modification flow.
     */
    private val _updateProjectState = MutableStateFlow<UiState<Project>>(UiState.Idle)

    /**
     * Public immutable state for project update result.
     *
     * Emits [UiState.Idle] initially, [UiState.Loading] during update,
     * [UiState.Success] with updated project or [UiState.Error] on failure.
     * Used by UI to show update progress and handle errors.
     */
    val updateProjectState: StateFlow<UiState<Project>> = _updateProjectState.asStateFlow()

    /**
     * Internal mutable state for project deletion operations.
     *
     * Updated by [deleteProject] during project deletion flow.
     */
    private val _deleteProjectState = MutableStateFlow<UiState<Unit>>(UiState.Idle)

    /**
     * Public immutable state for project deletion result.
     *
     * Emits [UiState.Idle] initially, [UiState.Loading] during deletion,
     * [UiState.Success] with Unit on successful deletion or [UiState.Error] on failure.
     * Used by UI to show deletion progress and handle errors.
     */
    val deleteProjectState: StateFlow<UiState<Unit>> = _deleteProjectState.asStateFlow()

    /**
     * Internal mutable state for project archival operations.
     *
     * Updated by [archiveProject] when archiving projects.
     */
    private val _archiveProjectState = MutableStateFlow<UiState<Project>>(UiState.Idle)

    /**
     * Public immutable state for project archive result.
     *
     * Emits [UiState.Idle] initially, [UiState.Loading] during archive,
     * [UiState.Success] with archived project (status=ARCHIVED) or [UiState.Error] on failure.
     * Used by UI to show archive progress and support undo functionality.
     */
    val archiveProjectState: StateFlow<UiState<Project>> = _archiveProjectState.asStateFlow()

    /**
     * Internal mutable state for filtered project lists.
     *
     * Updated by [filterByStatus] and [filterByPriority] during filtering operations.
     */
    private val _filteredProjectsState = MutableStateFlow<UiState<List<Project>>>(UiState.Loading)

    /**
     * Public immutable state for filtered projects.
     *
     * Emits filtered project lists based on status or priority criteria.
     * Separate from [uiState] to allow simultaneous display of filtered and unfiltered views.
     */
    val filteredProjectsState: StateFlow<UiState<List<Project>>> = _filteredProjectsState.asStateFlow()

    init {
        // T055: Auto-reload projects when workspace changes
        // Projects automatically filter to new workspace
        viewModelScope.launch {
            currentWorkspaceId
                .filterNotNull()  // Skip null workspace ID
                .distinctUntilChanged()  // Only reload when workspace actually changes
                .collect { workspaceId ->
                    // Invalidate cache before reloading
                    _uiState.value = UiState.Loading
                    loadProjects(workspaceId)
                }
        }
    }

    /**
     * Load all projects for a workspace with reactive updates.
     *
     * Fetches projects scoped to the specified workspace and collects repository Flow
     * for real-time updates. Sets state to [UiState.Loading] initially, then emits
     * [UiState.Success] with project list or [UiState.Error] on failure.
     *
     * **State Updates**: Updates [_uiState] with Loading → Success/Error
     * **Side Effects**: Subscribes to repository Flow for continuous updates
     * **Error Handling**: Catches exceptions and emits [UiState.Error] with message
     * **Thread Safety**: Runs in viewModelScope (Main dispatcher with structured concurrency)
     *
     * @param workspaceId UUID of workspace to load projects from
     */
    fun loadProjects(workspaceId: String) {
        viewModelScope.launch {
            _uiState.value = UiState.Loading
            try {
                projectRepository.getProjectsByWorkspace(workspaceId)
                    .catch { e ->
                        _uiState.value = UiState.Error(e.message ?: "Unknown error")
                    }
                    .collect { projects ->
                        _uiState.value = UiState.Success(projects)
                    }
            } catch (e: Exception) {
                _uiState.value = UiState.Error(e.message ?: "Failed to load projects")
            }
        }
    }

    /**
     * Create new project in current workspace.
     *
     * T055: Automatically uses current workspace ID from WorkspaceViewModel.
     * Sends project creation request to repository and updates [_createProjectState] with result.
     * Supports optimistic UI updates by exposing creation state separately from main list.
     *
     * **State Updates**: Updates [_createProjectState] with Loading → Success/Error
     * **Side Effects**: API call to backend via repository, database insertion
     * **Error Handling**: Converts [ApiResult] to [UiState] using [toUiState] extension
     * **Thread Safety**: Runs in viewModelScope
     *
     * @param request [CreateProjectRequest] containing project details (name, description, workspace_id, priority, etc.)
     */
    fun createProject(request: CreateProjectRequest) {
        viewModelScope.launch {
            _createProjectState.value = UiState.Loading

            // T055: Validate workspace is selected
            val workspaceId = currentWorkspaceId.value
            if (workspaceId == null) {
                _createProjectState.value = UiState.Error("No workspace selected")
                return@launch
            }

            // Backend gets workspace_id from current user context
            val result = projectRepository.createProject(request)
            _createProjectState.value = result.toUiState()
        }
    }

    /**
     * Update existing project details.
     *
     * Sends project update request to repository with partial update support (only changed fields).
     * Updates [_updateProjectState] with result for UI feedback.
     *
     * **State Updates**: Updates [_updateProjectState] with Loading → Success/Error
     * **Side Effects**: API PATCH call to backend, database update
     * **Error Handling**: Converts [ApiResult] to [UiState] using [toUiState] extension
     * **Thread Safety**: Runs in viewModelScope
     *
     * @param projectId UUID of project to update
     * @param request [UpdateProjectRequest] with fields to update (nullable fields remain unchanged)
     */
    fun updateProject(projectId: String, request: UpdateProjectRequest) {
        viewModelScope.launch {
            _updateProjectState.value = UiState.Loading
            val result = projectRepository.updateProject(projectId, request)
            _updateProjectState.value = result.toUiState()
        }
    }

    /**
     * Delete project permanently.
     *
     * Sends delete request to repository and updates [_deleteProjectState] with result.
     * Deletion is permanent and cannot be undone. Use [archiveProject] for soft deletion.
     *
     * **State Updates**: Updates [_deleteProjectState] with Loading → Success/Error
     * **Side Effects**: API DELETE call to backend, database deletion
     * **Error Handling**: Converts [ApiResult] to [UiState] using [toUiState] extension
     * **Thread Safety**: Runs in viewModelScope
     * **Warning**: This is a destructive operation. Consider showing confirmation dialog in UI.
     *
     * @param projectId UUID of project to delete permanently
     */
    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            _deleteProjectState.value = UiState.Loading
            val result = projectRepository.deleteProject(projectId)
            _deleteProjectState.value = result.toUiState()
        }
    }

    /**
     * Archive project (soft deletion by changing status to ARCHIVED).
     *
     * Marks project as archived without permanent deletion. Archived projects can be
     * restored by updating status back to ACTIVE. Updates [_archiveProjectState] with result.
     *
     * **State Updates**: Updates [_archiveProjectState] with Loading → Success/Error
     * **Side Effects**: API call to update project status to ARCHIVED
     * **Error Handling**: Converts [ApiResult] to [UiState] using [toUiState] extension
     * **Thread Safety**: Runs in viewModelScope
     * **Undo Support**: Archived project can be restored using [updateProject] with status=ACTIVE
     *
     * @param projectId UUID of project to archive
     */
    fun archiveProject(projectId: String) {
        viewModelScope.launch {
            _archiveProjectState.value = UiState.Loading
            val result = projectRepository.archiveProject(projectId)
            _archiveProjectState.value = result.toUiState()
        }
    }

    /**
     * Filter projects by status (ACTIVE, ARCHIVED, etc.).
     *
     * Fetches projects matching the specified status from repository and updates
     * [_filteredProjectsState] with results. Results are separate from main [uiState]
     * to support simultaneous filtered and unfiltered views.
     *
     * **State Updates**: Updates [_filteredProjectsState] with Loading → Success/Error
     * **Side Effects**: Subscribes to repository Flow for filtered results
     * **Error Handling**: Catches exceptions and emits [UiState.Error] with message
     * **Thread Safety**: Runs in viewModelScope
     *
     * @param workspaceId UUID of workspace to filter projects in
     * @param status Status filter value (e.g., "ACTIVE", "ARCHIVED")
     */
    fun filterByStatus(workspaceId: String, status: String) {
        viewModelScope.launch {
            _filteredProjectsState.value = UiState.Loading
            try {
                projectRepository.getProjectsByStatus(workspaceId, status)
                    .catch { e ->
                        _filteredProjectsState.value = UiState.Error(e.message ?: "Unknown error")
                    }
                    .collect { projects ->
                        _filteredProjectsState.value = UiState.Success(projects)
                    }
            } catch (e: Exception) {
                _filteredProjectsState.value = UiState.Error(e.message ?: "Failed to filter projects")
            }
        }
    }

    /**
     * Filter projects by priority (HIGH, MEDIUM, LOW).
     *
     * Fetches projects matching the specified priority from repository and updates
     * [_filteredProjectsState] with results. Results are separate from main [uiState]
     * to support simultaneous filtered and unfiltered views.
     *
     * **State Updates**: Updates [_filteredProjectsState] with Loading → Success/Error
     * **Side Effects**: Subscribes to repository Flow for filtered results
     * **Error Handling**: Catches exceptions and emits [UiState.Error] with message
     * **Thread Safety**: Runs in viewModelScope
     *
     * @param workspaceId UUID of workspace to filter projects in
     * @param priority Priority filter value (e.g., "HIGH", "MEDIUM", "LOW")
     */
    fun filterByPriority(workspaceId: String, priority: String) {
        viewModelScope.launch {
            _filteredProjectsState.value = UiState.Loading
            try {
                projectRepository.getProjectsByPriority(workspaceId, priority)
                    .catch { e ->
                        _filteredProjectsState.value = UiState.Error(e.message ?: "Unknown error")
                    }
                    .collect { projects ->
                        _filteredProjectsState.value = UiState.Success(projects)
                    }
            } catch (e: Exception) {
                _filteredProjectsState.value = UiState.Error(e.message ?: "Failed to filter projects")
            }
        }
    }

    /**
     * Synchronize projects from server and reload local data.
     *
     * Triggers repository sync operation to fetch latest projects from backend
     * and merge with local database. Automatically reloads projects after sync
     * to refresh UI with latest data.
     *
     * **State Updates**: Indirectly updates [_uiState] via [loadProjects] after sync
     * **Side Effects**:
     * - API call to fetch all workspace projects from server
     * - Database merge operation (insert new, update existing)
     * - Automatic reload after sync completion
     * **Error Handling**: Sync errors handled by repository, reload proceeds regardless
     * **Thread Safety**: Runs in viewModelScope
     * **Use Case**: Pull-to-refresh functionality, manual sync button
     *
     * @param workspaceId UUID of workspace to sync projects for
     */
    fun syncProjects(workspaceId: String) {
        viewModelScope.launch {
            // Sync projects from server (repository handles API call and database merge)
            projectRepository.syncProjects(workspaceId)
            // Reload projects after sync to refresh UI with latest data
            loadProjects(workspaceId)
        }
    }

    /**
     * Clean up resources when ViewModel is destroyed
     */
    override fun onCleared() {
        super.onCleared()
        android.util.Log.d("ProjectsViewModel", "ViewModel cleared, projects resources cleaned up")
    }
}
