package com.daylink.app.data.config

import android.util.Log
import com.daylink.app.BuildConfig
import com.daylink.app.data.local.entities.WorkspaceEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * WorkspaceManager - Shared workspace and space context manager.
 *
 * Part of Feature 018/019 implementing workspace and space switching with shared state across ViewModels.
 * Provides a single source of truth for the current workspace ID and space ID that can be injected into
 * any ViewModel without violating Hilt's ViewModel injection rules.
 *
 * **Purpose**:
 * Hilt prohibits direct ViewModel-to-ViewModel injection. This manager provides a shared
 * workspace/space context that can be injected into multiple ViewModels (WorkspaceViewModel,
 * ProjectsViewModel, IssuesViewModel) without violating Hilt architecture rules.
 *
 * **Features**:
 * - Singleton instance shared across app
 * - Reactive StateFlow for workspace and space changes
 * - Thread-safe updates
 * - Persists workspace and space selection via WorkspacePreferences
 * - Default workspace identification and auto-selection
 *
 * **Integration Points**:
 * - WorkspaceViewModel: Updates workspace/space ID when user switches contexts
 * - ProjectsViewModel: Observes workspace/space ID to reload projects
 * - IssuesViewModel: Observes workspace/space ID to reload issues
 *
 * @param workspacePreferences Persistent storage for workspace/space selection
 */
@Singleton
class WorkspaceManager @Inject constructor(
    private val workspacePreferences: WorkspacePreferences,
    private val networkMonitor: com.daylink.app.util.NetworkMonitor,
    private val workspaceSwitchQueueDao: com.daylink.app.data.local.dao.WorkspaceSwitchQueueDao,
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: android.content.Context
) {

    companion object {
        private const val TAG = "WorkspaceManager"
    }

    /**
     * Current workspace ID for scoping all project/issue operations.
     *
     * This StateFlow is the single source of truth for workspace context across the app.
     * ViewModels subscribe to this to filter their data by workspace.
     *
     * **Initialization**: Restored from WorkspacePreferences on app launch
     * **Updates**: Changed via setCurrentWorkspaceId() when user switches contexts
     * **Null State**: null means no workspace is selected
     */
    private val _currentWorkspaceId = MutableStateFlow<String?>(workspacePreferences.getCurrentWorkspaceId())
    val currentWorkspaceId: StateFlow<String?> = _currentWorkspaceId.asStateFlow()

    /**
     * Current space ID for organizing projects/issues within a workspace.
     *
     * Feature 019: Space selection for mid-level organization (Personal, Work, etc.)
     * Spaces are scoped to a workspace and provide additional categorization.
     *
     * **Initialization**: Restored from WorkspacePreferences on app launch
     * **Updates**: Changed via setCurrentSpaceId() when user switches space
     * **Null State**: null means all spaces visible (no space filtering)
     */
    private val _currentSpaceId = MutableStateFlow<String?>(workspacePreferences.getCurrentSpaceId())
    val currentSpaceId: StateFlow<String?> = _currentSpaceId.asStateFlow()

    /**
     * Set current workspace ID and persist to storage.
     *
     * Updates the reactive StateFlow and saves to EncryptedSharedPreferences.
     * All ViewModels observing currentWorkspaceId will receive the update.
     *
     * **Bug Fix**: Also syncs to AppSettings for WorkManager workers (InstalledAppsSyncWorker, etc.)
     * Workers use AppSettings.getCurrentWorkspaceId() to get workspace context.
     *
     * @param workspaceId Workspace ID to set as current (or null to clear)
     * @return true if persistence succeeded, false otherwise
     */
    fun setCurrentWorkspaceId(workspaceId: String?): Boolean {
        if (BuildConfig.DEBUG) {
            Log.d("DAYLINK_DEBUG", "WorkspaceManager.setCurrentWorkspaceId($workspaceId)")
            Log.d("DAYLINK_DEBUG", "  Previous in-memory value: ${_currentWorkspaceId.value}")
            Log.d("DAYLINK_DEBUG", "  Previous persistent value: ${workspacePreferences.getCurrentWorkspaceId()}")
            Log.d("DAYLINK_DEBUG", "  Previous AppSettings value: ${com.daylink.app.settings.AppSettings.getCurrentWorkspaceId(context)}")
        }

        _currentWorkspaceId.value = workspaceId

        // Sync to AppSettings for WorkManager workers
        com.daylink.app.settings.AppSettings.setCurrentWorkspaceId(context, workspaceId)
        Log.d(TAG, "Synced workspace ID to AppSettings for workers: $workspaceId")

        val result = workspacePreferences.setCurrentWorkspaceId(workspaceId)

        if (BuildConfig.DEBUG) {
            Log.d("DAYLINK_DEBUG", "  After setCurrentWorkspaceId:")
            Log.d("DAYLINK_DEBUG", "    In-memory value: ${_currentWorkspaceId.value}")
            Log.d("DAYLINK_DEBUG", "    Persistent value: ${workspacePreferences.getCurrentWorkspaceId()}")
            Log.d("DAYLINK_DEBUG", "    AppSettings value: ${com.daylink.app.settings.AppSettings.getCurrentWorkspaceId(context)}")
            Log.d("DAYLINK_DEBUG", "    Persist result: $result")
        }

        return result
    }

    /**
     * Get current workspace ID synchronously.
     *
     * @return Current workspace ID or null
     */
    fun getCurrentWorkspaceIdSync(): String? {
        val workspaceId = _currentWorkspaceId.value
        if (BuildConfig.DEBUG) {
            Log.d("DAYLINK_DEBUG", "WorkspaceManager.getCurrentWorkspaceIdSync() -> $workspaceId (from in-memory StateFlow)")
            Log.d("DAYLINK_DEBUG", "  Persistent storage value: ${workspacePreferences.getCurrentWorkspaceId()}")
            Log.d("DAYLINK_DEBUG", "  AppSettings value: ${com.daylink.app.settings.AppSettings.getCurrentWorkspaceId(context)}")
        }
        return workspaceId
    }

    /**
     * Clear current workspace selection.
     *
     * **Bug Fix**: Also clears from AppSettings for WorkManager workers.
     *
     * @return true if clear succeeded, false otherwise
     */
    fun clearCurrentWorkspaceId(): Boolean {
        _currentWorkspaceId.value = null

        // Clear from AppSettings for WorkManager workers
        com.daylink.app.settings.AppSettings.setCurrentWorkspaceId(context, null)
        Log.d(TAG, "Cleared workspace ID from AppSettings")

        return workspacePreferences.clearCurrentWorkspaceId()
    }

    /**
     * Set current space ID and persist to storage.
     *
     * Feature 019: Updates the reactive StateFlow and saves to EncryptedSharedPreferences.
     * All ViewModels observing currentSpaceId will receive the update.
     *
     * **Implementation** (Updated Phase 7 - T076):
     * 1. Update currentSpaceId StateFlow (instant UI feedback)
     * 2. Persist to EncryptedSharedPreferences
     * 3. **NEW (T076)**: If offline, queue switch for background sync
     * 4. **NEW (T076)**: If online, update local state immediately (sync in background)
     *
     * **Offline Support** (NFR-002):
     * - Target: <500ms for offline space switches
     * - Local state updated immediately for instant UI feedback
     * - Queue item created for background sync when network returns
     * - Space switch persists across app restarts via Room queue
     *
     * @param spaceId Space ID to set as current (or null to show all spaces)
     * @return true if persistence succeeded, false otherwise
     */
    suspend fun setCurrentSpaceId(spaceId: String?): Boolean {
        _currentSpaceId.value = spaceId

        // Persist to EncryptedSharedPreferences
        val persistSuccess = workspacePreferences.setCurrentSpaceId(spaceId)
        if (!persistSuccess) {
            Log.e(TAG, "Failed to persist space selection to SharedPreferences")
            return false
        }

        // T076: Offline support - queue space switch for background sync
        // Only queue if we have both workspace and space IDs
        val currentWorkspace = _currentWorkspaceId.value
        if (spaceId != null && currentWorkspace != null) {
            if (!networkMonitor.isOnline) {
                // Offline: Queue switch for background sync
                Log.d(TAG, "Offline - queueing space switch for background sync")
                val queueItem = com.daylink.app.data.local.entities.WorkspaceSwitchQueueItem(
                    workspaceId = currentWorkspace,
                    spaceId = spaceId,
                    timestamp = System.currentTimeMillis(),
                    retryCount = 0,
                    nextRetryAt = 0L
                )
                workspaceSwitchQueueDao.insert(queueItem)
                Log.d(TAG, "Space switch queued: ${queueItem.id}")
            } else {
                // Online: Local state already updated, sync happens in background
                Log.d(TAG, "Online - space switch applied immediately (background sync optional)")
                /**
                 * Immediate Server Sync (Future Enhancement)
                 *
                 * Goal: When online, immediately sync workspace/space context to server
                 * without waiting for background WorkManager worker.
                 *
                 * Benefits:
                 * - Faster cross-device sync (<3s vs potential minutes with background worker)
                 * - Reduced queue growth (fewer items in workspace_switch_queue)
                 * - Better user experience (context available on other devices sooner)
                 *
                 * Implementation:
                 * - Option 1: Trigger WorkManager OneTimeWorkRequest immediately
                 *   WorkManager.getInstance(context).enqueueUniqueWork(
                 *       "workspace_switch_sync_immediate",
                 *       ExistingWorkPolicy.REPLACE,
                 *       OneTimeWorkRequestBuilder<WorkspaceSwitchSyncWorker>()
                 *           .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                 *           .build()
                 *   )
                 *
                 * - Option 2: Direct API call in coroutine (bypassing WorkManager)
                 *   viewModelScope.launch(Dispatchers.IO) {
                 *       try {
                 *           workspaceApi.updateUserContext(UpdateContextRequest(
                 *               workspaceId = currentWorkspace,
                 *               spaceId = spaceId,
                 *               timestamp = System.currentTimeMillis()
                 *           ))
                 *       } catch (e: Exception) {
                 *           // Fall back to queue-based sync
                 *           Log.w(TAG, "Immediate sync failed, will retry via queue: ${e.message}")
                 *       }
                 *   }
                 *
                 * Prerequisites:
                 * - Backend API endpoint must exist (POST /api/v1/users/me/context)
                 * - WorkspaceApiService must define updateUserContext() method
                 * - Error handling for network failures (fall back to queue-based sync)
                 *
                 * Trade-offs:
                 * - Option 1 (WorkManager): Respects system constraints (battery, doze mode)
                 * - Option 2 (Direct call): Faster but bypasses Android power optimization
                 * - Recommendation: Option 1 with expedited work for best balance
                 *
                 * Current Behavior: Queue-based sync only (no immediate sync)
                 */
            }
        }

        return true
    }

    /**
     * Get current space ID synchronously.
     *
     * Feature 019: Returns current space selection
     * @return Current space ID or null (all spaces)
     */
    fun getCurrentSpaceIdSync(): String? {
        return _currentSpaceId.value
    }

    /**
     * Clear current space selection.
     *
     * Feature 019: Clears space filter to show all spaces in workspace
     * @return true if clear succeeded, false otherwise
     */
    fun clearCurrentSpaceId(): Boolean {
        _currentSpaceId.value = null
        return workspacePreferences.clearCurrentSpaceId()
    }

    /**
     * Event flow for workspace switch events.
     *
     * Part of Phase 4 (T049): Navigation invalidation on workspace switch.
     * Emits an event when workspace switches, allowing MainActivity (or any observer)
     * to react by clearing navigation back stack.
     *
     * **Architecture**: Event-driven pattern
     * - WorkspaceManager emits event on switchWorkspace()
     * - MainActivity observes and clears navigation
     * - Decouples WorkspaceManager from Android navigation framework
     *
     * **Usage in MainActivity**:
     * ```
     * lifecycleScope.launch {
     *     workspaceManager.workspaceSwitchEvents
     *         .collect { workspaceId ->
     *             navController.navigate(Screen.Home.route) {
     *                 popUpTo(0) { inclusive = true }
     *             }
     *         }
     * }
     * ```
     */
    private val _workspaceSwitchEvents = MutableSharedFlow<String>(
        replay = 0,  // No replay, only live events
        extraBufferCapacity = 1,  // Buffer 1 event if collector is slow
        onBufferOverflow = kotlinx.coroutines.channels.BufferOverflow.DROP_OLDEST
    )

    /**
     * Public read-only flow of workspace switch events.
     *
     * Emits the new workspaceId whenever workspace switches successfully.
     * Collect in MainActivity to trigger navigation reset.
     */
    val workspaceSwitchEvents: SharedFlow<String> = _workspaceSwitchEvents

    /**
     * Switch to a different workspace with validation and cache invalidation.
     *
     * Part of Feature 019 User Story 1 (T028): Workspace switching implementation.
     *
     * **Implementation** (Updated Phase 7 - T075):
     * 1. Validate workspace ID is not empty
     * 2. Validate workspace exists in workspace list (if provided)
     * 3. Update currentWorkspaceId StateFlow (instant UI feedback)
     * 4. Persist to EncryptedSharedPreferences
     * 5. **NEW (T075)**: If offline, queue switch for background sync
     * 6. **NEW (T075)**: If online, update local state immediately (sync in background)
     * 7. Emit navigation reset event (T049)
     *
     * **Offline Support** (NFR-002):
     * - Target: <500ms for offline switches
     * - Local state updated immediately for instant UI feedback
     * - Queue item created for background sync when network returns
     * - Workspace switch persists across app restarts via Room queue
     *
     * **Performance** (SC-004):
     * - Target: <3 seconds for online switches, <500ms for offline
     * - Cache invalidation is implicit (Room queries re-collect when StateFlow changes)
     * - Navigation reset is synchronous and fast (<50ms)
     *
     * **Validation**:
     * - Empty workspace ID → returns false
     * - If workspace list provided, validates workspace exists in list
     *
     * **Navigation Reset** (T049):
     * - Prevents stale detail views from previous workspace
     * - Clears navigation back stack to prevent invalid back navigation
     * - User lands on home/list screen after switch (safe view)
     *
     * @param workspaceId UUID of workspace to switch to (non-empty)
     * @param workspaceList Optional list of workspaces for validation
     * @return true if switch succeeded, false if validation failed or persistence failed
     */
    suspend fun switchWorkspace(workspaceId: String, workspaceList: List<WorkspaceEntity>? = null): Boolean {
        // T102: Performance logging - measure workspace switch time
        val startTime = System.currentTimeMillis()

        if (workspaceId.isEmpty()) {
            Log.e(TAG, "Cannot switch to empty workspace ID")
            return false
        }

        // Validate workspace exists in list (if provided)
        if (workspaceList != null && workspaceList.none { it.id == workspaceId }) {
            Log.e(TAG, "Workspace ID $workspaceId not found in workspace list")
            return false
        }

        Log.d(TAG, "Switching to workspace: $workspaceId")

        // Update StateFlow (triggers reactive data reload in ViewModels)
        _currentWorkspaceId.value = workspaceId

        // Persist to EncryptedSharedPreferences
        val persistSuccess = workspacePreferences.setCurrentWorkspaceId(workspaceId)
        if (!persistSuccess) {
            Log.e(TAG, "Failed to persist workspace selection to SharedPreferences")
            return false
        }

        // T075: Offline support - queue switch for background sync
        val isOffline = !networkMonitor.isOnline
        if (isOffline) {
            // Offline: Queue switch for background sync
            Log.d(TAG, "Offline - queueing workspace switch for background sync")
            val queueItem = com.daylink.app.data.local.entities.WorkspaceSwitchQueueItem(
                workspaceId = workspaceId,
                spaceId = null, // Workspace-only switch (no space change)
                timestamp = System.currentTimeMillis(),
                retryCount = 0,
                nextRetryAt = 0L
            )
            workspaceSwitchQueueDao.insert(queueItem)
            Log.d(TAG, "Workspace switch queued: ${queueItem.id}")
        } else {
            // Online: Local state already updated, sync happens in background
            Log.d(TAG, "Online - workspace switch applied immediately (background sync optional)")
            /**
             * Immediate Server Sync (Future Enhancement)
             *
             * Same documentation as setCurrentSpaceId() - see line 159 for full details.
             *
             * Key difference: Workspace switches are higher priority than space switches
             * because they affect all downstream data (projects, issues, spaces).
             * Consider implementing workspace sync before space sync.
             *
             * Current Behavior: Queue-based sync only (no immediate sync)
             */
        }

        // T049: Emit workspace switch event to trigger navigation reset
        // This prevents showing stale detail views from previous workspace
        // MainActivity observes this event and clears navigation back stack
        _workspaceSwitchEvents.tryEmit(workspaceId)
        Log.d(TAG, "Workspace switch event emitted: $workspaceId")

        // T102: Log performance - workspace switch completion time
        val elapsedTime = System.currentTimeMillis() - startTime
        val mode = if (isOffline) "offline" else "online"
        Log.i(TAG, "Workspace switch completed in ${elapsedTime}ms ($mode mode)")

        // Performance verification against targets
        val target = if (isOffline) 500L else 3000L
        if (elapsedTime > target) {
            Log.w(TAG, "Performance warning: Workspace switch took ${elapsedTime}ms, exceeding ${target}ms target for $mode mode")
        }

        return true
    }

    /**
     * Identify default workspace from workspace list.
     *
     * Part of Feature 019 User Story 1 (T029): Default workspace identification.
     *
     * **Implementation**:
     * The default workspace is the user's personal workspace, identified by:
     * `workspace.ownerId == currentUserId`
     *
     * **Usage**:
     * ```
     * val defaultWorkspace = workspaceManager.identifyDefaultWorkspace(
     *     workspaceList = workspaces,
     *     currentUserId = authRepository.getCurrentUser().id
     * )
     * ```
     *
     * @param workspaceList List of all user's workspaces
     * @param currentUserId UUID of authenticated user
     * @return Default workspace (personal workspace) or null if not found
     */
    fun identifyDefaultWorkspace(
        workspaceList: List<WorkspaceEntity>,
        currentUserId: String
    ): WorkspaceEntity? {
        // First, try to find personal workspace using is_personal flag (authoritative from backend)
        val personalWorkspace = workspaceList.firstOrNull { it.isPersonal }

        // Fallback: try to find an owned workspace if is_personal not set
        val ownedWorkspace = personalWorkspace ?: workspaceList.firstOrNull { it.ownerId == currentUserId }

        // Last resort: use first workspace the user is a member of
        val defaultWorkspace = ownedWorkspace ?: workspaceList.firstOrNull()

        if (defaultWorkspace != null) {
            when {
                personalWorkspace != null -> Log.d(TAG, "Identified personal workspace as default: ${defaultWorkspace.name} (ID: ${defaultWorkspace.id})")
                ownedWorkspace != null -> Log.d(TAG, "Identified owned workspace as default: ${defaultWorkspace.name} (ID: ${defaultWorkspace.id})")
                else -> Log.d(TAG, "Using member workspace as default: ${defaultWorkspace.name} (ID: ${defaultWorkspace.id})")
            }
        } else {
            Log.w(TAG, "No workspaces found for user: $currentUserId")
        }

        return defaultWorkspace
    }

    /**
     * Initialize workspace selection on app start.
     *
     * Part of Feature 019 User Story 1 (T030): Auto-select default workspace if no stored selection.
     *
     * **Implementation Flow**:
     * 1. Check if currentWorkspaceId is already set (from WorkspacePreferences)
     * 2. If not set, identify default workspace from list
     * 3. Auto-select default workspace if found
     * 4. Persist selection to SharedPreferences
     *
     * **When to Call**: Called by WorkspaceViewModel after workspace list loads
     *
     * **Acceptance Criteria** (US1-AC4):
     * - If no stored workspace, auto-select personal workspace (default workspace)
     * - Personal workspace identified by ownerId matching current user
     * - Persist selection for future app launches
     *
     * @param workspaceList List of all user's workspaces
     * @param currentUserId UUID of authenticated user
     * @return true if initialization succeeded, false if failed
     */
    suspend fun initializeWorkspaceSelection(
        workspaceList: List<WorkspaceEntity>,
        currentUserId: String
    ): Boolean {
        val currentWorkspace = _currentWorkspaceId.value

        // Already have a workspace selected
        if (!currentWorkspace.isNullOrEmpty()) {
            Log.d(TAG, "Workspace already selected: $currentWorkspace")

            // Validate current workspace still exists in list
            if (workspaceList.any { it.id == currentWorkspace }) {
                return true
            } else {
                Log.w(TAG, "Current workspace $currentWorkspace not found in list, will auto-select default")
            }
        }

        // No workspace selected or current workspace invalid → auto-select default
        val defaultWorkspace = identifyDefaultWorkspace(workspaceList, currentUserId)

        if (defaultWorkspace != null) {
            Log.d(TAG, "Auto-selecting default workspace: ${defaultWorkspace.name}")
            return switchWorkspace(defaultWorkspace.id, workspaceList)
        } else {
            Log.e(TAG, "Failed to initialize workspace selection: no default workspace found")
            return false
        }
    }

    /**
     * Clear all workspace data during logout.
     *
     * Used during logout to ensure complete workspace state wipe.
     * Clears in-memory StateFlows and persistent storage.
     *
     * @return true if all clears succeeded, false if any failed
     */
    fun clearAllData(): Boolean {
        Log.d(TAG, "Clearing all workspace data")

        if (BuildConfig.DEBUG) {
            Log.d("DAYLINK_DEBUG", "WorkspaceManager.clearAllData()")
            Log.d("DAYLINK_DEBUG", "  Before clear:")
            Log.d("DAYLINK_DEBUG", "    In-memory workspace: ${_currentWorkspaceId.value}")
            Log.d("DAYLINK_DEBUG", "    In-memory space: ${_currentSpaceId.value}")
            Log.d("DAYLINK_DEBUG", "    Persistent workspace: ${workspacePreferences.getCurrentWorkspaceId()}")
            Log.d("DAYLINK_DEBUG", "    Persistent space: ${workspacePreferences.getCurrentSpaceId()}")
            Log.d("DAYLINK_DEBUG", "    AppSettings workspace: ${com.daylink.app.settings.AppSettings.getCurrentWorkspaceId(context)}")
        }

        // Clear in-memory state
        _currentWorkspaceId.value = null
        _currentSpaceId.value = null

        // Clear from AppSettings for WorkManager workers
        com.daylink.app.settings.AppSettings.setCurrentWorkspaceId(context, null)

        // Clear persistent storage
        val result = workspacePreferences.clearAllData()

        if (BuildConfig.DEBUG) {
            Log.d("DAYLINK_DEBUG", "  After clear:")
            Log.d("DAYLINK_DEBUG", "    In-memory workspace: ${_currentWorkspaceId.value}")
            Log.d("DAYLINK_DEBUG", "    In-memory space: ${_currentSpaceId.value}")
            Log.d("DAYLINK_DEBUG", "    Persistent workspace: ${workspacePreferences.getCurrentWorkspaceId()}")
            Log.d("DAYLINK_DEBUG", "    Persistent space: ${workspacePreferences.getCurrentSpaceId()}")
            Log.d("DAYLINK_DEBUG", "    AppSettings workspace: ${com.daylink.app.settings.AppSettings.getCurrentWorkspaceId(context)}")
            Log.d("DAYLINK_DEBUG", "    Clear result: $result")
        }

        return result
    }
}

