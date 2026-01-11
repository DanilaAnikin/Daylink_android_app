package com.daylink.app.ui.viewmodels

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.daylink.app.data.local.entities.WorkspaceEntity
import com.daylink.app.data.repository.WorkspaceRepository
import com.daylink.app.repository.AuthRepository
import com.daylink.app.util.ApiResult
import com.daylink.app.util.UiState
import com.daylink.app.util.toUiState
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

/**
 * WorkspaceSettingsViewModel - ViewModel for workspace settings management.
 *
 * Part of Feature 019 Phase 8: User Story 5 (T088).
 * Manages workspace settings UI state including name updates and archive functionality.
 *
 * **Architecture Layer**: Presentation Layer - MVVM Pattern
 * **Dependencies**: [WorkspaceRepository], [AuthRepository], [WorkspaceManager]
 * **State Management**: StateFlow for reactive UI updates
 * **Injection**: Uses AssistedInject for workspaceId parameter
 *
 * **Key Features**:
 * - Display current workspace details
 * - Update workspace name (owner only)
 * - Archive workspace (owner only)
 * - Permission checks for owner-only operations
 * - Read-only view for non-owners
 *
 * **Permission Model**:
 * - Owner: Can edit name, archive workspace
 * - Admin/Editor/Viewer: Read-only view
 *
 * **Usage Example**:
 * ```kotlin
 * val viewModel: WorkspaceSettingsViewModel = viewModel(
 *     factory = WorkspaceSettingsViewModel.provideFactory(
 *         workspaceSettingsViewModelFactory,
 *         workspaceId = "workspace-123"
 *     )
 * )
 * val workspace by viewModel.currentWorkspace.collectAsState()
 * val isOwner by viewModel.isOwner.collectAsState()
 *
 * if (isOwner) {
 *     Button(onClick = { viewModel.updateWorkspaceName("New Name") }) {
 *         Text("Save")
 *     }
 * }
 * ```
 *
 * @param workspaceRepository Repository for workspace data access
 * @param authRepository Repository for authentication state
 * @param workspaceManager Manager for current workspace context
 * @param workspaceId ID of workspace to manage settings for (injected via AssistedInject)
 *
 * @since 2025-10-18
 * @see WorkspaceRepository
 * @see WorkspaceEntity
 * @see UiState
 */
class WorkspaceSettingsViewModel @AssistedInject constructor(
    private val workspaceRepository: WorkspaceRepository,
    private val authRepository: AuthRepository,
    private val workspaceManager: com.daylink.app.data.config.WorkspaceManager,
    @Assisted val workspaceId: String
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(workspaceId: String): WorkspaceSettingsViewModel
    }

    companion object {
        private const val TAG = "WorkspaceSettingsViewModel"

        fun provideFactory(
            factory: Factory,
            workspaceId: String
        ): androidx.lifecycle.ViewModelProvider.Factory = object : androidx.lifecycle.ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return factory.create(workspaceId) as T
            }
        }
    }

    /**
     * Current workspace being edited with reactive updates.
     *
     * Automatically updates when workspace properties change (name, archive status, etc.).
     * Sourced from Room database for offline-first access.
     *
     * **Source**: WorkspaceDao.getWorkspaceByIdFlow()
     * **Updates**: Automatic when workspace is modified
     * **Null State**: null if workspace not found (invalid ID)
     */
    val currentWorkspace: StateFlow<WorkspaceEntity?> = workspaceRepository
        .getWorkspaceByIdFlow(workspaceId)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = null
        )

    /**
     * Current user ID for permission checks.
     *
     * Fetched from AuthRepository on ViewModel initialization.
     * Used to determine if user is workspace owner.
     *
     * **Null State**: null if user not authenticated (shouldn't happen in normal flow)
     */
    private val currentUserId: Flow<String?> = flow {
        val userResult = authRepository.getCurrentUser()
        emit(userResult.getOrNull()?.id?.toString())
    }

    /**
     * Whether current user is workspace owner.
     *
     * Derived from currentWorkspace.ownerId == currentUserId.
     * Used to show/hide owner-only UI elements (Save button, Archive button).
     *
     * **True**: User can edit workspace name and archive
     * **False**: User sees read-only view
     * **Null**: Workspace or user not loaded yet
     */
    val isOwner: StateFlow<Boolean> = combine(
        currentWorkspace,
        currentUserId
    ) { workspace, userId ->
        if (workspace != null && userId != null) {
            workspace.ownerId == userId
        } else {
            false
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = false
    )

    /**
     * Workspace name being edited in UI.
     *
     * Initialized from currentWorkspace.name.
     * Updates when user types in text field.
     */
    private val _workspaceName = MutableStateFlow("")
    val workspaceName: StateFlow<String> = _workspaceName.asStateFlow()

    /**
     * Update state for workspace name change operation.
     *
     * **States**:
     * - Idle: No operation in progress
     * - Loading: Updating workspace name via API
     * - Success: Name updated successfully
     * - Error: Update failed (network, validation, permissions)
     */
    private val _updateState = MutableStateFlow<UiState<WorkspaceEntity>>(UiState.Idle)
    val updateState: StateFlow<UiState<WorkspaceEntity>> = _updateState.asStateFlow()

    /**
     * Archive state for workspace archive operation.
     *
     * **States**:
     * - Idle: No operation in progress
     * - Loading: Archiving workspace via API
     * - Success: Workspace archived successfully
     * - Error: Archive failed (network, permissions)
     */
    private val _archiveState = MutableStateFlow<UiState<WorkspaceEntity>>(UiState.Idle)
    val archiveState: StateFlow<UiState<WorkspaceEntity>> = _archiveState.asStateFlow()

    init {
        // Initialize workspace name from current workspace
        viewModelScope.launch {
            currentWorkspace
                .filterNotNull()
                .first()
                .let { workspace ->
                    _workspaceName.value = workspace.name
                    Log.d(TAG, "Initialized workspace name: ${workspace.name}")
                }
        }
    }

    /**
     * Update workspace name text as user types.
     *
     * Updates the _workspaceName StateFlow for UI reactivity.
     * Does NOT persist to database until updateWorkspaceName() is called.
     *
     * @param newName New workspace name (not yet validated)
     */
    fun onNameChange(newName: String) {
        _workspaceName.value = newName
    }

    /**
     * Validate workspace name meets requirements.
     *
     * **Validation Rules**:
     * - Not empty (trim() must have length > 0)
     * - Max 255 characters (after trim)
     * - Cannot contain only whitespace
     *
     * @param name Workspace name to validate
     * @return null if valid, error message string if invalid
     */
    fun validateName(name: String): String? {
        val trimmedName = name.trim()
        return when {
            trimmedName.isEmpty() -> "Workspace name cannot be empty"
            trimmedName.length > 255 -> "Workspace name must be 255 characters or less"
            name.trim().isEmpty() -> "Workspace name cannot contain only whitespace"
            else -> null
        }
    }

    /**
     * Update workspace name (owner only).
     *
     * **Implementation Flow**:
     * 1. Validate workspace name
     * 2. Set updateState to Loading
     * 3. Call repository.updateWorkspace() with new name
     * 4. On success: Set updateState to Success, Room updates currentWorkspace
     * 5. On failure: Set updateState to Error with message
     *
     * **Validation**: Name cannot be empty, max 255 characters
     * **Permission Check**: Only owner can update (enforced by repository)
     * **Offline Behavior**: Queues to outbox if offline
     *
     * **Side Effects**:
     * - updateState updates with Loading → Success/Error
     * - currentWorkspace updates automatically via Flow
     * - UI can show snackbar on success/error
     *
     * @param newName New workspace name (will be trimmed)
     */
    fun updateWorkspaceName(newName: String) {
        viewModelScope.launch {
            val trimmedName = newName.trim()

            // Validate name
            val validationError = validateName(trimmedName)
            if (validationError != null) {
                _updateState.value = UiState.Error(validationError)
                return@launch
            }

            _updateState.value = UiState.Loading
            Log.d(TAG, "Updating workspace name to: $trimmedName")

            val result = workspaceRepository.updateWorkspace(
                workspaceId = workspaceId,
                name = trimmedName,
                isArchived = null
            )

            _updateState.value = result.toUiState()

            when (result) {
                is ApiResult.Success -> {
                    Log.d(TAG, "Workspace name updated successfully")
                }
                is ApiResult.Error -> {
                    Log.e(TAG, "Failed to update workspace name: ${result.message}")
                }
                is ApiResult.NetworkError -> {
                    Log.e(TAG, "Network error updating workspace name")
                }
            }
        }
    }

    /**
     * Archive workspace (owner only).
     *
     * **Implementation Flow**:
     * 1. Set archiveState to Loading
     * 2. Call repository.updateWorkspace() with isArchived=true
     * 3. On success: Set archiveState to Success, workspace hidden from dropdown
     * 4. On failure: Set archiveState to Error with message
     *
     * **Permission Check**: Only owner can archive (enforced by repository)
     * **Offline Behavior**: Queues to outbox if offline
     * **Navigation**: UI should navigate back after successful archive
     *
     * **Side Effects**:
     * - archiveState updates with Loading → Success/Error
     * - currentWorkspace.isArchived becomes true
     * - Workspace hidden from observeActiveWorkspaces()
     * - If this is active workspace, app should switch to different workspace
     *
     * **Note**: This is a soft delete. Workspace data still accessible via direct ID.
     */
    fun archiveWorkspace() {
        viewModelScope.launch {
            _archiveState.value = UiState.Loading
            Log.d(TAG, "Archiving workspace: $workspaceId")

            val result = workspaceRepository.updateWorkspace(
                workspaceId = workspaceId,
                name = null,
                isArchived = true
            )

            _archiveState.value = result.toUiState()

            when (result) {
                is ApiResult.Success -> {
                    Log.d(TAG, "Workspace archived successfully")

                    // If this is the current workspace, we should switch away from it
                    if (workspaceManager.currentWorkspaceId.value == workspaceId) {
                        Log.d(TAG, "Archived workspace was active, switching away")
                        // Get first non-archived workspace
                        val activeWorkspaces = workspaceRepository.observeActiveWorkspaces().first()
                        val firstActive = activeWorkspaces.firstOrNull()
                        if (firstActive != null) {
                            workspaceManager.setCurrentWorkspaceId(firstActive.id)
                            Log.d(TAG, "Switched to workspace: ${firstActive.name}")
                        } else {
                            // No active workspaces left - this shouldn't happen (personal workspace)
                            Log.w(TAG, "No active workspaces remaining after archive")
                            workspaceManager.setCurrentWorkspaceId(null)
                        }
                    }
                }
                is ApiResult.Error -> {
                    Log.e(TAG, "Failed to archive workspace: ${result.message}")
                }
                is ApiResult.NetworkError -> {
                    Log.e(TAG, "Network error archiving workspace")
                }
            }
        }
    }

    /**
     * Reset update state to Idle.
     *
     * Called after error message is shown to user to clear error state.
     */
    fun resetUpdateState() {
        _updateState.value = UiState.Idle
    }

    /**
     * Reset archive state to Idle.
     *
     * Called after error message is shown to user to clear error state.
     */
    fun resetArchiveState() {
        _archiveState.value = UiState.Idle
    }
}
