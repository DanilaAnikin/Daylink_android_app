package com.daylink.app.ui.viewmodels

import android.content.Context
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Chat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.daylink.app.data.local.entities.WorkspaceEntity
import com.daylink.app.data.repository.WorkspaceRepository
import com.daylink.app.network.models.WorkspaceRole
import com.daylink.app.repository.AuthRepository
import com.daylink.app.util.ApiResult
import com.daylink.app.util.UiState
import com.daylink.app.util.toUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * WorkspaceViewModel - ViewModel for Workspace Management
 *
 * Part of Phase 5: User Story 3 (Feature 018-fix-android-app) implementing personal workspace
 * auto-creation and multi-workspace management. This ViewModel manages workspace state, switching,
 * and provides workspace context to other ViewModels (Projects, Issues, etc.).
 *
 * **Architecture Layer**: Presentation Layer - MVVM Pattern
 * **Dependencies**: [WorkspaceRepository], [AuthRepository]
 * **State Management**: StateFlow for reactive UI updates with separate states per operation
 *
 * **Key Features**:
 * - Personal workspace detection and sync on app launch (FR-016a through FR-016d)
 * - Multi-workspace switching with data isolation
 * - Reactive workspace list with role-based permissions
 * - Current workspace context for other ViewModels
 * - Workspace CRUD operations (Create, Update, Delete)
 * - Member management (Add, Remove)
 *
 * **Integration Points**:
 * - ProjectsViewModel subscribes to currentWorkspaceId for project filtering
 * - IssuesViewModel subscribes to currentWorkspaceId for issue filtering
 * - DaylinkApplication calls syncPersonalWorkspace() on app launch
 *
 * **Usage Example**:
 * ```kotlin
 * // In ProjectsViewModel.init
 * workspaceViewModel.currentWorkspaceId
 *     .filterNotNull()
 *     .distinctUntilChanged()
 *     .onEach { workspaceId ->
 *         loadProjects(workspaceId)
 *     }
 *     .launchIn(viewModelScope)
 * ```
 *
 * @since 2025-10-16
 * @see WorkspaceRepository
 * @see WorkspaceEntity
 * @see UiState
 */
@HiltViewModel
class WorkspaceViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val workspaceRepository: WorkspaceRepository,
    private val authRepository: AuthRepository,
    private val workspaceManager: com.daylink.app.data.config.WorkspaceManager,
    private val advancedNotificationFilterRepository: com.daylink.app.data.repository.AdvancedNotificationFilterRepository
) : ViewModel() {

    companion object {
        private const val TAG = "WorkspaceViewModel"
    }

    /**
     * Current navigation route for tracking active sidebar item.
     *
     * Part of Feature 019 Phase 6 User Story 3 (T063): Sidebar state management.
     * Tracks the current route to highlight the active sidebar item.
     *
     * **Updates**: Set by updateActiveRoute() when navigation occurs
     * **Default**: "native_chat_list" (home screen)
     */
    private val _currentRoute = MutableStateFlow<String>("native_chat_list")
    val currentRoute: StateFlow<String> = _currentRoute.asStateFlow()

    /**
     * Current workspace ID for scoping all project/issue operations.
     *
     * This StateFlow is the single source of truth for workspace context across the app.
     * Delegated to WorkspaceManager for shared access across ViewModels.
     *
     * **Initialization**: Set by syncPersonalWorkspace() on app launch (FR-016d)
     * **Updates**: Changed by switchWorkspace() when user switches contexts
     * **Null State**: null means no workspace is selected (shouldn't happen after sync)
     */
    val currentWorkspaceId: StateFlow<String?> = workspaceManager.currentWorkspaceId

    /**
     * All workspaces for the authenticated user with reactive updates.
     *
     * This Flow automatically updates when workspaces are added, modified, or deleted
     * via repository operations. Sourced from Room database for offline-first access.
     *
     * **Source**: Room database via WorkspaceDao.observeWorkspaces()
     * **Updates**: Automatic when database changes (insert, update, delete)
     * **Filtering**: None - includes all workspaces (active and archived)
     */
    val workspaces: StateFlow<List<WorkspaceEntity>> = workspaceRepository
        .observeWorkspaces()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    /**
     * Current user's role in the active workspace.
     *
     * Derived from currentWorkspaceId + authenticated user + WorkspaceMembershipDao.
     * Used for permission checks in UI (show/hide edit buttons, admin features, etc.).
     *
     * **Roles**: "owner", "admin", "editor", "viewer"
     * **Null State**: null means no workspace selected or user not a member
     * **Updates**: Automatic when currentWorkspaceId changes or membership changes
     *
     * **Implementation** (T059):
     * - Observes currentWorkspaceId for workspace switches
     * - Fetches authenticated userId from AuthRepository
     * - Calls workspaceRepository.getUserRoleFlow() for reactive updates
     * - Converts role string to WorkspaceRole enum
     * - Updates automatically when workspace switches or role changes
     */
    val currentUserRole: StateFlow<WorkspaceRole?> = currentWorkspaceId
        .flatMapLatest { workspaceId ->
            if (workspaceId != null) {
                // Get current user ID
                val userResult = authRepository.getCurrentUser()
                val userId = userResult.getOrNull()?.id?.toString()

                if (userId != null) {
                    // Observe user's role in this workspace via repository
                    workspaceRepository.getUserRoleFlow(workspaceId, userId)
                        .map { roleString ->
                            // Convert role string to WorkspaceRole enum
                            roleString?.let { WorkspaceRole.fromString(it) }
                        }
                } else {
                    flowOf(null)
                }
            } else {
                flowOf(null)
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = null
        )

    // Note: Spaces are UI-only sections (hardcoded "Personal" and "Work") in the frontend.
    // They are NOT database entities or organizational units in the Android app.
    // Removed currentSpaceId, spaces, and createSpaceState StateFlows.

    /**
     * Personal workspace sync state.
     *
     * Updated by syncPersonalWorkspace() during app launch. Used to show loading
     * indicators and error messages in UI during initial workspace detection.
     *
     * **States**:
     * - Idle: Not syncing
     * - Loading: Syncing personal workspace from server
     * - Success: Personal workspace detected and set as active
     * - Error: Sync failed (network, auth, or no personal workspace found)
     */
    private val _syncState = MutableStateFlow<UiState<WorkspaceEntity>>(UiState.Idle)
    val syncState: StateFlow<UiState<WorkspaceEntity>> = _syncState.asStateFlow()

    /**
     * Default workspace ID for UI (personal workspace indicator).
     *
     * Part of Feature 019 User Story 1: Used to show "Default" label in workspace dropdown.
     * Derived from workspaces list by identifying workspace where ownerId matches current user.
     *
     * **Updates**: Automatic when workspaces list changes or user changes
     */
    val defaultWorkspaceId: StateFlow<String?> = workspaces
        .flatMapLatest { workspaceList ->
            val userResult = authRepository.getCurrentUser()
            val userId = userResult.getOrNull()?.id?.toString()

            if (userId != null) {
                val defaultWorkspace = workspaceManager.identifyDefaultWorkspace(workspaceList, userId)
                flowOf(defaultWorkspace?.id)
            } else {
                flowOf(null)
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = null
        )

    // =========================================================================
    // Sidebar Navigation State (Feature 019 Phase 6 - T064, T065)
    // =========================================================================

    /**
     * Sidebar items with reactive active state based on current route.
     *
     * Part of Feature 019 Phase 6 User Story 3 (T064): Sidebar state logic.
     * Combines currentWorkspaceId, currentSpaceId, and currentRoute to create
     * sidebar navigation items with proper active state highlighting.
     *
     * **Items**:
     * - Projects (route: "projects", icon: Folder)
     * - Issues (route: "issues", icon: BugReport)
     * - Notes (route: "notes", icon: Description)
     *
     * **Active State Logic**:
     * - Item is active if currentRoute starts with item.route
     * - Example: currentRoute = "projects/123" → Projects item is active
     *
     * **Updates**: Automatic when currentRoute, currentWorkspaceId, or currentSpaceId changes
     */
    val sidebarItems: StateFlow<List<com.daylink.app.ui.models.SidebarItem>> = combine(
        currentRoute,
        currentWorkspaceId
    ) { route, workspaceId ->
        // Create sidebar items with active state based on current route
        listOf(
            com.daylink.app.ui.models.SidebarItem(
                id = "projects",
                label = "Projects",
                icon = Icons.Default.Folder,
                route = "projects",
                isActive = route.startsWith("projects")
            ),
            com.daylink.app.ui.models.SidebarItem(
                id = "issues",
                label = "Issues",
                icon = Icons.Default.BugReport,
                route = "issues",
                isActive = route.startsWith("issues")
            ),
            com.daylink.app.ui.models.SidebarItem(
                id = "notes",
                label = "Notes",
                icon = Icons.Default.Description,
                route = "notes",
                isActive = route.startsWith("notes")
            ),
            com.daylink.app.ui.models.SidebarItem(
                id = "chat",
                label = "Chat",
                icon = Icons.Default.Chat,
                route = "chat",
                isActive = route.startsWith("chat")
            )
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    /**
     * Update the current active route for sidebar highlighting.
     *
     * Part of Feature 019 Phase 6 User Story 3 (T065): Navigation handling.
     * Called when navigation occurs to update the active sidebar item.
     *
     * **Side Effects**:
     * - Updates currentRoute StateFlow
     * - Triggers sidebarItems recalculation with new active state
     * - UI automatically updates to highlight new active item
     *
     * **Usage**:
     * ```
     * // Call from NavHost or navigation callback
     * workspaceViewModel.updateActiveRoute("projects")
     * ```
     *
     * @param route New navigation route (e.g., "projects", "issues", "tasks/123")
     */
    fun updateActiveRoute(route: String) {
        Log.d(TAG, "Updating active route to: $route")
        _currentRoute.value = route
    }

    init {
        // Initialize workspace selection on ViewModel creation
        // Part of Feature 019 User Story 1 (T030): Auto-select default workspace if no stored selection
        viewModelScope.launch {
            workspaces
                .combine(flowOf(authRepository.getCurrentUser())) { workspaceList, userResult ->
                    Pair(workspaceList, userResult.getOrNull()?.id?.toString())
                }
                .collect { (workspaceList, userId) ->
                    if (workspaceList.isNotEmpty() && userId != null) {
                        // Only initialize once when workspaces first load
                        if (currentWorkspaceId.value == null) {
                            Log.d(TAG, "Initializing workspace selection with ${workspaceList.size} workspaces")
                            val success = workspaceManager.initializeWorkspaceSelection(workspaceList, userId)
                            if (success) {
                                Log.d(TAG, "Workspace selection initialized successfully")
                            } else {
                                Log.e(TAG, "Failed to initialize workspace selection")
                            }
                        }
                    }
                }
        }

        // Note: Space preservation logic removed - spaces are UI-only, not database entities
    }

    /**
     * Workspace creation state.
     *
     * Updated by createWorkspace() during new workspace creation. Used to show
     * creation progress and errors in UI.
     */
    private val _createWorkspaceState = MutableStateFlow<UiState<WorkspaceEntity>>(UiState.Idle)
    val createWorkspaceState: StateFlow<UiState<WorkspaceEntity>> = _createWorkspaceState.asStateFlow()

    /**
     * Synchronize personal workspace from server on app launch (FR-016a through FR-016d).
     *
     * **Implementation Flow**:
     * 1. Set syncState to Loading
     * 2. Call repository.syncPersonalWorkspace() to fetch and detect personal workspace
     * 3. On success: Set currentWorkspaceId to personal workspace ID (FR-016d)
     * 4. On failure: Set syncState to Error
     *
     * **When to Call**: Called by DaylinkApplication.onCreate() if local workspaces are empty
     *
     * **Error Handling**:
     * - NetworkError: User can retry manually or continue in offline mode
     * - No personal workspace: Log error, prompt user to contact support
     *
     * **Thread Safety**: Runs in viewModelScope (Main dispatcher)
     */
    fun syncPersonalWorkspace() {
        viewModelScope.launch {
            _syncState.value = UiState.Loading

            Log.d(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
            Log.d(TAG, "🔄 SYNCING PERSONAL WORKSPACE FROM SERVER")
            Log.d(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")

            // Log current server configuration before making API call
            try {
                val dataSource = com.daylink.app.data.config.ServerConfigDataSource(context)
                val config = dataSource.getConfiguration()
                Log.d(TAG, "Current server config:")
                Log.d(TAG, "  Server IP: '${config.serverIp}'")
                Log.d(TAG, "  Backend URL: '${config.backendUrl}'")
                Log.d(TAG, "  Frontend URL: '${config.frontendUrl}'")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to read server config before API call", e)
            }

            when (val result = workspaceRepository.syncPersonalWorkspace()) {
                is ApiResult.Success -> {
                    val workspace = result.data
                    Log.d(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
                    Log.i(TAG, "✅ PERSONAL WORKSPACE SYNCED SUCCESSFULLY")
                    Log.d(TAG, "Workspace name: ${workspace.name}")
                    Log.d(TAG, "Workspace ID: ${workspace.id}")
                    Log.d(TAG, "Owner ID: ${workspace.ownerId}")
                    Log.d(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")

                    // Set as active workspace (FR-016d) via WorkspaceManager
                    workspaceManager.setCurrentWorkspaceId(workspace.id)

                    // Cache personal workspace ID for notification system (Feature 033)
                    // This is a safety net in case repository didn't cache it
                    com.daylink.app.services.NotificationListenerService.cachePersonalWorkspaceId(
                        context = context,
                        workspaceId = workspace.id
                    )
                    Log.d(TAG, "Cached personal workspace ID in ViewModel: ${workspace.id}")

                    _syncState.value = UiState.Success(workspace)
                }
                is ApiResult.Error -> {
                    val errorMsg = result.message ?: "Unknown error"
                    Log.d(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
                    Log.e(TAG, "❌ FAILED TO SYNC PERSONAL WORKSPACE")
                    Log.e(TAG, "Error message: $errorMsg")
                    Log.e(TAG, "Error type: ${result.javaClass.simpleName}")
                    Log.d(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
                    _syncState.value = UiState.Error(errorMsg)
                }
                is ApiResult.NetworkError -> {
                    Log.d(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
                    Log.e(TAG, "❌ NETWORK ERROR SYNCING PERSONAL WORKSPACE")
                    Log.e(TAG, "Check your internet connection and server IP")
                    Log.d(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
                    _syncState.value = UiState.Error("Network error. Please check your connection.")
                }
            }
        }
    }

    /**
     * Switch to a different workspace.
     *
     * Updates currentWorkspaceId to trigger data reload in dependent ViewModels
     * (Projects, Issues, etc.). Provides instant workspace switching with data isolation.
     *
     * **Acceptance Criteria** (T041):
     * - Updates currentWorkspaceId StateFlow
     * - Persists selection to EncryptedSharedPreferences
     * - Invalidates cached project/issue data (calls repository.clearCache())
     * - Triggers data reload for new workspace
     * - Completes within 3 seconds (SC-004)
     * - Performance: Pre-loads workspace data when dropdown opened
     *
     * **Side Effects**:
     * - currentWorkspaceId updates
     * - ProjectsViewModel reloads projects for new workspace
     * - IssuesViewModel reloads issues for new workspace
     * - UI updates to show new workspace name/context
     * - Selection persisted to EncryptedSharedPreferences
     *
     * **Performance** (SC-004):
     * - Target: <3 seconds for 95% of switches
     * - Measured with measureTimeMillis {}
     * - Logged to Crashlytics if exceeds 3s
     *
     * **Validation**: No validation - assumes workspaceId exists (checked by UI)
     * **Thread Safety**: Main-safe (just updates StateFlow)
     *
     * @param workspaceId UUID of workspace to switch to
     */
    fun switchWorkspace(workspaceId: String) {
        viewModelScope.launch {
            val startTime = System.currentTimeMillis()
            Log.d(TAG, "Switching to workspace: $workspaceId")

            // Update current workspace ID via WorkspaceManager (triggers reactive data reload in other ViewModels)
            val persistSuccess = workspaceManager.setCurrentWorkspaceId(workspaceId)
            if (!persistSuccess) {
                Log.e(TAG, "Failed to persist workspace selection to SharedPreferences")
                com.google.firebase.crashlytics.FirebaseCrashlytics.getInstance().apply {
                    setCustomKey("workspace_switch_event", "persist_failed")
                    setCustomKey("workspace_id", workspaceId)
                }
            }

            // Sync advanced notification filters from backend for new workspace
            try {
                val syncedCount = advancedNotificationFilterRepository.syncFiltersFromBackend(workspaceId)
                Log.i(TAG, "✅ Synced $syncedCount advanced notification filters after workspace switch")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to sync advanced notification filters after workspace switch: ${e.message}", e)
                // Don't fail the workspace switch if filter sync fails
            }

            // Measure switch time for performance monitoring (SC-004)
            val switchTime = System.currentTimeMillis() - startTime
            Log.d(TAG, "Workspace switch completed in ${switchTime}ms")

            // Log to Crashlytics if switch time exceeds 3 seconds (SC-004)
            if (switchTime > 3000) {
                Log.w(TAG, "Workspace switch took longer than 3 seconds: ${switchTime}ms")
                com.google.firebase.crashlytics.FirebaseCrashlytics.getInstance().apply {
                    setCustomKey("workspace_switch_event", "slow_switch")
                    setCustomKey("workspace_id", workspaceId)
                    setCustomKey("switch_time_ms", switchTime)
                }
            }
        }
    }

    /**
     * Create new workspace with members.
     *
     * Creates a new organizational workspace and automatically sets creator as owner.
     * Optionally adds initial members with specified roles.
     *
     * **State Updates**: Updates createWorkspaceState with Loading → Success/Error
     * **Side Effects**: API call to backend, database insertion, user becomes owner
     * **Error Handling**: Converts ApiResult to UiState
     *
     * @param name Workspace name (1-255 characters)
     * @param memberIds Optional list of member UUIDs to add initially
     */
    fun createWorkspace(name: String, memberIds: List<String>? = null) {
        viewModelScope.launch {
            _createWorkspaceState.value = UiState.Loading
            Log.d(TAG, "Creating workspace: $name")

            val result = workspaceRepository.createWorkspace(name, memberIds)
            _createWorkspaceState.value = result.toUiState()

            // If creation succeeded, switch to new workspace
            if (result is ApiResult.Success) {
                Log.d(TAG, "Workspace created, switching to: ${result.data.id}")
                workspaceManager.setCurrentWorkspaceId(result.data.id)
            }
        }
    }

    /**
     * Update workspace properties (owner only).
     *
     * Updates workspace name or archive status. Only workspace owner can perform this operation.
     *
     * @param workspaceId UUID of workspace to update
     * @param name New name (optional)
     * @param isArchived Archive/unarchive status (optional)
     */
    fun updateWorkspace(workspaceId: String, name: String? = null, isArchived: Boolean? = null) {
        viewModelScope.launch {
            Log.d(TAG, "Updating workspace: $workspaceId")
            val result = workspaceRepository.updateWorkspace(workspaceId, name, isArchived)

            when (result) {
                is ApiResult.Success -> {
                    Log.d(TAG, "Workspace updated successfully")
                }
                is ApiResult.Error -> {
                    Log.e(TAG, "Failed to update workspace: ${result.message}")
                }
                is ApiResult.NetworkError -> {
                    Log.e(TAG, "Network error updating workspace")
                }
            }
        }
    }

    /**
     * Delete workspace (owner only).
     *
     * Permanently deletes workspace and all associated data (projects, issues, etc.).
     * This is a destructive operation that should show confirmation dialog in UI.
     *
     * @param workspaceId UUID of workspace to delete
     */
    fun deleteWorkspace(workspaceId: String) {
        viewModelScope.launch {
            Log.d(TAG, "Deleting workspace: $workspaceId")
            val result = workspaceRepository.deleteWorkspace(workspaceId)

            when (result) {
                is ApiResult.Success -> {
                    Log.d(TAG, "Workspace deleted successfully")

                    // If deleted workspace was active, switch to first available workspace
                    if (currentWorkspaceId.value == workspaceId) {
                        val firstWorkspace = workspaces.value.firstOrNull { it.id != workspaceId }
                        workspaceManager.setCurrentWorkspaceId(firstWorkspace?.id)
                    }
                }
                is ApiResult.Error -> {
                    Log.e(TAG, "Failed to delete workspace: ${result.message}")
                }
                is ApiResult.NetworkError -> {
                    Log.e(TAG, "Network error deleting workspace")
                }
            }
        }
    }

    /**
     * Add member to workspace (owner/admin only).
     *
     * Adds a user to workspace with specified role. Only owner and admin can perform this.
     *
     * @param workspaceId UUID of workspace
     * @param userId UUID of user to add
     * @param role Role to assign ("admin", "editor", "viewer")
     */
    fun addMember(workspaceId: String, userId: String, role: String) {
        viewModelScope.launch {
            Log.d(TAG, "Adding member $userId to workspace $workspaceId with role $role")
            val result = workspaceRepository.addMember(workspaceId, userId, role)

            when (result) {
                is ApiResult.Success -> {
                    Log.d(TAG, "Member added successfully")
                }
                is ApiResult.Error -> {
                    Log.e(TAG, "Failed to add member: ${result.message}")
                }
                is ApiResult.NetworkError -> {
                    Log.e(TAG, "Network error adding member")
                }
            }
        }
    }

    /**
     * Remove member from workspace (owner/admin only).
     *
     * Removes a user from workspace. Cannot remove workspace owner.
     *
     * @param workspaceId UUID of workspace
     * @param userId UUID of user to remove
     */
    fun removeMember(workspaceId: String, userId: String) {
        viewModelScope.launch {
            Log.d(TAG, "Removing member $userId from workspace $workspaceId")
            val result = workspaceRepository.removeMember(workspaceId, userId)

            when (result) {
                is ApiResult.Success -> {
                    Log.d(TAG, "Member removed successfully")
                }
                is ApiResult.Error -> {
                    Log.e(TAG, "Failed to remove member: ${result.message}")
                }
                is ApiResult.NetworkError -> {
                    Log.e(TAG, "Network error removing member")
                }
            }
        }
    }

    /**
     * Get current user ID from AuthRepository.
     *
     * Helper method to get authenticated user ID for permission checks.
     *
     * @return User ID or null if not authenticated
     */
    suspend fun getCurrentUserId(): String? {
        val userResult = authRepository.getCurrentUser()
        return userResult.getOrNull()?.id?.toString()
    }

    /**
     * Check if user can edit in current workspace.
     *
     * Checks if user has owner, admin, or editor role in active workspace.
     *
     * @return true if user can edit, false otherwise
     */
    suspend fun canEditInCurrentWorkspace(): Boolean {
        val workspaceId = currentWorkspaceId.value ?: return false
        val userId = getCurrentUserId() ?: return false
        return workspaceRepository.canEdit(workspaceId, userId)
    }

    // Note: All space management functions removed (switchSpace, createSpace, preserveSpaceSelection)
    // Spaces are UI-only sections in the frontend, not database entities
}
