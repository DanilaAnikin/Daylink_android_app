package com.daylink.app.ui.viewmodels

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.daylink.app.data.config.WorkspaceManager
import com.daylink.app.repository.SpaceRepository
import com.daylink.app.network.models.SpaceDto
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * SpaceViewModel - ViewModel for Space Selection and Management
 *
 * Part of Android navigation refactoring implementing space selection and management.
 * This ViewModel manages space list, selection state, and sync with backend.
 *
 * **Architecture Layer**: Presentation Layer - MVVM Pattern
 * **Dependencies**: [SpaceRepository], [WorkspaceManager]
 * **State Management**: StateFlow for reactive UI updates with separate states per operation
 *
 * **Key Features**:
 * - Space list loading for current workspace
 * - Space selection with backend sync
 * - Reactive space list with workspace context
 * - Current space context for other ViewModels
 * - Automatic space loading on workspace changes
 * - Optimistic UI updates for better UX
 *
 * **Integration Points**:
 * - WorkspaceManager provides workspace context and space ID persistence
 * - SpaceRepository handles API calls to backend
 * - Other ViewModels can subscribe to currentSpaceId for space filtering
 *
 * **Usage Example**:
 * ```kotlin
 * // In a ViewModel or Composable
 * spaceViewModel.currentSpaceId
 *     .filterNotNull()
 *     .distinctUntilChanged()
 *     .onEach { spaceId ->
 *         // Filter data by space
 *         loadDataForSpace(spaceId)
 *     }
 *     .launchIn(viewModelScope)
 * ```
 *
 * @since 2025-12-18
 * @see SpaceRepository
 * @see WorkspaceManager
 * @see SpaceDto
 */
@HiltViewModel
class SpaceViewModel @Inject constructor(
    private val spaceRepository: SpaceRepository,
    private val workspaceManager: WorkspaceManager
) : ViewModel() {

    companion object {
        private const val TAG = "SpaceViewModel"
    }

    /**
     * Spaces list for current workspace.
     *
     * This StateFlow contains all spaces for the active workspace.
     * Automatically updates when workspace switches.
     *
     * **Source**: Backend API via SpaceRepository
     * **Updates**: Manual reload via loadSpaces() or refresh()
     * **Empty State**: Empty list means no spaces in workspace or not loaded yet
     */
    private val _spaces = MutableStateFlow<List<SpaceDto>>(emptyList())
    val spaces: StateFlow<List<SpaceDto>> = _spaces.asStateFlow()

    /**
     * Currently selected space for the active workspace.
     *
     * This StateFlow contains the user's selected space within the current workspace.
     * Used for UI highlighting and space context display.
     *
     * **Source**: Backend API via SpaceRepository
     * **Updates**: Automatic on workspace change, manual on selectSpace()
     * **Null State**: null means no space selected or loading
     */
    private val _selectedSpace = MutableStateFlow<SpaceDto?>(null)
    val selectedSpace: StateFlow<SpaceDto?> = _selectedSpace.asStateFlow()

    /**
     * Loading state for space operations.
     *
     * Indicates when space list or selection is being loaded from backend.
     * Used to show loading indicators in UI.
     *
     * **Updates**: Set to true at operation start, false at completion
     * **Initial State**: false
     */
    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    /**
     * Error state for space operations.
     *
     * Contains error message when space operations fail.
     * Used to show error messages in UI.
     *
     * **Updates**: Set on operation failure, cleared by clearError()
     * **Null State**: null means no error
     */
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    /**
     * Current space ID for scoping space-filtered operations.
     *
     * This StateFlow is delegated to WorkspaceManager for shared access across ViewModels
     * and persistence to EncryptedSharedPreferences.
     *
     * **Source**: WorkspaceManager (single source of truth)
     * **Updates**: Changed via selectSpace() when user switches space
     * **Null State**: null means no space selected (all spaces visible)
     */
    val currentSpaceId: StateFlow<String?> = workspaceManager.currentSpaceId

    init {
        // Observe workspace changes and reload spaces
        // This ensures space list stays in sync with workspace context
        viewModelScope.launch {
            workspaceManager.currentWorkspaceId
                .filterNotNull()
                .distinctUntilChanged()
                .collect { workspaceId ->
                    Log.d(TAG, "Workspace changed to: $workspaceId, loading spaces")
                    loadSpaces(workspaceId)
                }
        }
    }

    /**
     * Load spaces for a workspace from backend.
     *
     * Fetches all spaces for the given workspace and loads the user's selected space.
     * Updates spaces list and selectedSpace StateFlows.
     *
     * **Implementation Flow**:
     * 1. Set isLoading to true
     * 2. Clear previous error
     * 3. Call SpaceRepository.getSpaces(workspaceId)
     * 4. On success: Update spaces list, load selected space
     * 5. On failure: Set error message, stop loading
     *
     * **Error Handling**:
     * - Network errors: Shows user-friendly error message
     * - No spaces: Shows empty list (valid state)
     * - API errors: Logs details and shows generic error
     *
     * @param workspaceId UUID of workspace to load spaces for
     */
    fun loadSpaces(workspaceId: String) {
        viewModelScope.launch {
            _isLoading.value = true
            _error.value = null

            Log.d(TAG, "Loading spaces for workspace: $workspaceId")

            // Fetch spaces list from backend
            spaceRepository.getSpaces(workspaceId).fold(
                onSuccess = { spacesList ->
                    _spaces.value = spacesList
                    Log.d(TAG, "Loaded ${spacesList.size} spaces")

                    // Load selected space for this workspace
                    loadSelectedSpace(workspaceId)
                },
                onFailure = { e ->
                    _error.value = e.message ?: "Failed to load spaces"
                    Log.e(TAG, "Error loading spaces: ${e.message}", e)
                    _isLoading.value = false
                }
            )
        }
    }

    /**
     * Load the user's selected space for the workspace.
     *
     * Private helper that loads the backend's record of which space the user
     * has selected in this workspace. Updates WorkspaceManager with space ID.
     *
     * **Implementation Flow**:
     * 1. Call SpaceRepository.getSelectedSpace(workspaceId)
     * 2. On success: Update selectedSpace, sync to WorkspaceManager
     * 3. On failure: Fallback to first space in list
     * 4. Set isLoading to false
     *
     * **Fallback Logic**:
     * If no selected space on backend (404 or error), automatically select
     * first space in list for better UX. This prevents empty space state.
     *
     * @param workspaceId UUID of workspace to load selected space for
     */
    private suspend fun loadSelectedSpace(workspaceId: String) {
        spaceRepository.getSelectedSpace(workspaceId).fold(
            onSuccess = { space ->
                _selectedSpace.value = space
                workspaceManager.setCurrentSpaceId(space.id)
                Log.d(TAG, "Selected space: ${space.name} (${space.id})")
                _isLoading.value = false
            },
            onFailure = { e ->
                Log.e(TAG, "Error loading selected space: ${e.message}", e)

                // Fallback to first space if no selection
                // This provides better UX than leaving space unselected
                val firstSpace = _spaces.value.firstOrNull()
                if (firstSpace != null) {
                    Log.d(TAG, "Fallback: selecting first space: ${firstSpace.name}")
                    selectSpace(firstSpace.id)
                } else {
                    Log.w(TAG, "No spaces available to fallback to")
                    _isLoading.value = false
                }
            }
        )
    }

    /**
     * Select a space (updates backend and local state).
     *
     * Updates the user's space selection on the backend and in local state.
     * Provides optimistic UI updates for instant feedback.
     *
     * **Implementation Flow**:
     * 1. Find space in local list
     * 2. Optimistically update selectedSpace StateFlow
     * 3. Update WorkspaceManager (triggers persistence)
     * 4. Sync selection to backend
     * 5. Keep local selection even if sync fails (offline support)
     *
     * **Optimistic Update**:
     * UI updates immediately before backend confirms. This provides instant
     * feedback to user and works offline with background sync.
     *
     * **Offline Support**:
     * If backend sync fails (network error), selection is kept locally.
     * WorkspaceManager handles queueing for background sync when network returns.
     *
     * **Side Effects**:
     * - Updates selectedSpace StateFlow
     * - Updates WorkspaceManager.currentSpaceId (persisted to SharedPreferences)
     * - Triggers backend API call
     * - May queue for offline sync
     *
     * @param spaceId UUID of space to select
     */
    fun selectSpace(spaceId: String) {
        viewModelScope.launch {
            Log.d(TAG, "Selecting space: $spaceId")

            // Optimistic UI update - find space in list
            val space = _spaces.value.find { it.id == spaceId }
            if (space != null) {
                _selectedSpace.value = space
            } else {
                Log.w(TAG, "Space $spaceId not found in current spaces list")
            }

            // Update WorkspaceManager (triggers persistence and reactive updates)
            workspaceManager.setCurrentSpaceId(spaceId)

            // Sync to backend (may fail in offline mode)
            spaceRepository.selectSpace(spaceId).fold(
                onSuccess = {
                    Log.d(TAG, "Space selection synced to backend")
                },
                onFailure = { e ->
                    Log.e(TAG, "Failed to sync space selection: ${e.message}", e)
                    // Keep local selection even if sync fails (offline support)
                    // WorkspaceManager handles queueing for background sync
                }
            )
        }
    }

    /**
     * Refresh spaces list from backend.
     *
     * Reloads spaces for the current workspace. Called by pull-to-refresh or
     * when user wants to check for new spaces.
     *
     * **Implementation**:
     * - Gets current workspace ID from WorkspaceManager
     * - Calls loadSpaces() to fetch fresh data
     * - No-op if no workspace selected
     *
     * **Usage**: Call from UI pull-to-refresh gesture
     */
    fun refresh() {
        val workspaceId = workspaceManager.currentWorkspaceId.value
        if (workspaceId != null) {
            Log.d(TAG, "Refreshing spaces for workspace: $workspaceId")
            loadSpaces(workspaceId)
        } else {
            Log.w(TAG, "Cannot refresh spaces: no workspace selected")
        }
    }

    /**
     * Clear error state.
     *
     * Clears the error message from UI. Called when user dismisses error dialog
     * or when starting a new operation.
     */
    fun clearError() {
        _error.value = null
    }
}
