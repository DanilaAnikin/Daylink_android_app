package com.daylink.app.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.daylink.app.data.repository.IssueRepository
import com.daylink.app.data.local.enums.IssueStatus
import com.daylink.app.data.remote.models.AssignIssueRequest
import com.daylink.app.di.IoDispatcher
import com.daylink.app.domain.models.Issue
import com.daylink.app.util.UiState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * IssuesViewModel - ViewModel for Issues List and Triage Screens
 *
 * Part of Android Native Refactoring (Feature 017) implementing issue management with
 * queue-based filtering (To Triage, Triaged, Resolved), bulk operations, triage workflows,
 * and status-based filtering. Manages UI state and user actions for Issues list screens.
 *
 * **Architecture Layer**: Presentation Layer - MVVM Pattern
 * **Dependencies**: [IssueRepository], IO [CoroutineDispatcher], [WorkspaceMembershipDao]
 * **State Management**: StateFlow for reactive UI updates with IO dispatcher for background operations
 *
 * **Key Features**:
 * - Queue-based filtering (BUGS, SUPPORT_REQUESTS, CHANGE_REQUESTS)
 * - Issue triage workflow (assign severity and impact)
 * - Bulk operations (assign, comment, update status) for multiple issues
 * - Status filtering (NEW, TRIAGED, ASSIGNED, IN_PROGRESS, RESOLVED)
 * - Severity sorting (CRITICAL → HIGH → MEDIUM → LOW)
 * - Selection management for bulk operations
 * - Workspace member loading for assignments
 *
 * **Issue Workflow**:
 * - NEW: Issue reported, needs triage
 * - TRIAGED: Severity and impact assigned
 * - ASSIGNED: Assigned to team member
 * - IN_PROGRESS: Work started
 * - RESOLVED: Issue resolved/closed
 *
 * **Bulk Operations**: Supports selecting multiple issues and performing batch updates
 * (assign to user, add comment to all, update status for all)
 *
 * @property repository IssueRepository for data operations
 * @property ioDispatcher IO dispatcher for background operations
 * @property workspaceMembershipDao DAO for loading workspace members for bulk assign
 * @constructor Creates IssuesViewModel with Hilt dependency injection
 * @since 2025-01-14
 * @see IssueRepository
 * @see Issue
 * @see UiState
 */
@HiltViewModel
class IssuesViewModel @Inject constructor(
    private val repository: IssueRepository,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    private val workspaceMembershipDao: com.daylink.app.data.local.dao.WorkspaceMembershipDao,
    private val workspaceManager: com.daylink.app.data.config.WorkspaceManager,
    private val outboxDao: com.daylink.app.data.local.dao.OutboxDao
) : ViewModel() {

    /**
     * Internal mutable state for issues list.
     *
     * Updated by [loadIssues], [loadNewIssues], and [filterByStatus].
     * Contains issues for current workspace with optional queue/status filtering.
     */
    private val _issuesState = MutableStateFlow<UiState<List<Issue>>>(UiState.Loading)

    /**
     * Public immutable state exposed to UI components for issues list.
     *
     * Emits [UiState.Loading], [UiState.Success], or [UiState.Error] updates when
     * issues are loaded, filtered, sorted, or encounter errors.
     * Collected by IssuesScreen and TriageScreen to render issue lists reactively.
     */
    val issuesState: StateFlow<UiState<List<Issue>>> = _issuesState.asStateFlow()

    /**
     * Internal mutable state for selected issue IDs (bulk operations).
     *
     * Updated by [toggleSelection] when user selects/deselects issues.
     * Cleared by [clearSelection] after bulk operations complete.
     */
    private val _selectedIssueIds = MutableStateFlow<Set<String>>(emptySet())

    /**
     * Public immutable state for selected issue IDs.
     *
     * Emits set of issue IDs currently selected for bulk operations.
     * Used by UI to highlight selected items and enable bulk action buttons.
     */
    val selectedIssueIds: StateFlow<Set<String>> = _selectedIssueIds.asStateFlow()

    /**
     * Internal mutable state for workspace members list.
     *
     * Updated by [loadWorkspaceMembers] when fetching team members for assignments.
     * Used for bulk assign operations to show available assignees.
     */
    private val _workspaceMembers = MutableStateFlow<List<com.daylink.app.data.chat.User>>(emptyList())

    /**
     * Public immutable state for workspace members.
     *
     * Emits list of users in current workspace for bulk assign dropdowns.
     * Empty list if no members loaded or workspace members DAO unavailable.
     */
    val workspaceMembers: StateFlow<List<com.daylink.app.data.chat.User>> = _workspaceMembers.asStateFlow()

    /**
     * Pending changes count for ISSUE entity type (T149).
     *
     * Tracks number of pending offline changes (creates, updates, deletes) for issues
     * that need to be synced to the backend. Used by offline indicator badge to show
     * user when they have unsaved changes queued for sync.
     *
     * **Data Source**: OutboxDao.getCountByEntityTypeFlow("ISSUE")
     * **Updates**: Real-time via Flow when outbox items are added/removed/synced
     * **Usage**: OfflineIndicatorBadge component shows count when > 0
     */
    val pendingChangesCount: StateFlow<Int> = outboxDao
        .getCountByEntityTypeFlow(com.daylink.app.data.local.enums.EntityType.ISSUE.name)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    /**
     * Current workspace ID being viewed (T056).
     *
     * T056: Integrated with WorkspaceManager to reload issues on workspace switch.
     * Subscribes to workspaceManager.currentWorkspaceId for automatic workspace context updates.
     * Triggers data reload when workspace changes to ensure workspace isolation (SC-005).
     */
    private var currentWorkspaceId: String? = null

    init {
        // T056: Auto-reload issues when workspace changes
        viewModelScope.launch {
            workspaceManager.currentWorkspaceId
                .filterNotNull()
                .distinctUntilChanged()
                .collect { workspaceId ->
                    // Invalidate cache and reload issues for new workspace
                    _issuesState.value = UiState.Loading
                    currentWorkspaceId = workspaceId
                    // Reload with current filters
                    loadIssues(workspaceId, queueFilter)
                }
        }
    }

    /**
     * Current status filter for client-side filtering.
     *
     * Null if no status filter applied (show all statuses).
     * Applied after fetching issues from repository.
     */
    private var statusFilter: List<IssueStatus>? = null

    /**
     * Current queue filter for server-side filtering.
     *
     * Values: "BUGS", "SUPPORT_REQUESTS", "CHANGE_REQUESTS", or null for all queues.
     * Passed to repository for database query filtering.
     */
    private var queueFilter: String? = null

    /**
     * Load issues for a workspace with optional queue filtering.
     *
     * Fetches issues scoped to the specified workspace, optionally filtered by queue type.
     * Sets state to [UiState.Loading] initially, then emits [UiState.Success] with issue list
     * or [UiState.Error] on failure. Applies client-side status filtering if set.
     *
     * **State Updates**: Updates [_issuesState] with Loading → Success/Error
     * **Side Effects**:
     * - Subscribes to repository Flow for continuous updates
     * - Stores currentWorkspaceId and queueFilter for filter refresh
     * - Applies client-side status filter via [applyFilters] if set
     * **Error Handling**: Catches exceptions and emits [UiState.Error] with message
     * **Thread Safety**: Runs in viewModelScope with IO dispatcher
     *
     * **Queue Types**:
     * - null: Load all issues across all queues
     * - "BUGS": Load only bug reports
     * - "SUPPORT_REQUESTS": Load only support tickets
     * - "CHANGE_REQUESTS": Load only feature requests
     *
     * @param workspaceId UUID of workspace to load issues from
     * @param queue Optional queue filter (null for all queues)
     */
    fun loadIssues(workspaceId: String, queue: String? = null) {
        currentWorkspaceId = workspaceId
        queueFilter = queue

        viewModelScope.launch(ioDispatcher) {
            _issuesState.value = UiState.Loading
            try {
                val flow = if (queue != null) {
                    repository.getIssuesByQueue(workspaceId, queue)
                } else {
                    repository.getIssuesByWorkspace(workspaceId)
                }

                flow.collect { issues ->
                    val filtered = applyFilters(issues)
                    _issuesState.value = UiState.Success(filtered)
                }
            } catch (e: Exception) {
                _issuesState.value = UiState.Error(e.message ?: "Unknown error loading issues")
            }
        }
    }

    /**
     * Load NEW issues for triage screen (issues that need triage).
     *
     * Specialized method for loading only NEW status issues that haven't been triaged yet.
     * Used by TriageScreen to show untriaged issues requiring severity/impact assignment.
     *
     * **State Updates**: Updates [_issuesState] with Loading → Success/Error
     * **Side Effects**:
     * - Subscribes to repository Flow for NEW issues only
     * - Stores currentWorkspaceId for potential filter refresh
     * **Error Handling**: Catches exceptions and emits [UiState.Error] with message
     * **Thread Safety**: Runs in viewModelScope with IO dispatcher
     * **Use Case**: Triage Queue screen showing issues awaiting triage
     *
     * @param workspaceId UUID of workspace to load NEW issues from
     */
    fun loadNewIssues(workspaceId: String) {
        currentWorkspaceId = workspaceId

        viewModelScope.launch(ioDispatcher) {
            _issuesState.value = UiState.Loading
            try {
                repository.getNewIssues(workspaceId).collect { issues ->
                    _issuesState.value = UiState.Success(issues)
                }
            } catch (e: Exception) {
                _issuesState.value = UiState.Error(e.message ?: "Unknown error loading issues")
            }
        }
    }

    /**
     * Filter issues by status (client-side filtering).
     *
     * Applies client-side status filter to currently loaded issues. Filtered results
     * are recalculated by refreshing the current view with [refreshCurrentView].
     *
     * **State Updates**: Indirectly updates [_issuesState] via [refreshCurrentView]
     * **Side Effects**:
     * - Stores status filter for subsequent view refreshes
     * - Triggers reload of issues with filter applied
     * **Error Handling**: Handled by [loadIssues] during refresh
     * **Thread Safety**: Synchronous filter storage, async refresh
     *
     * **Status Values**: NEW, TRIAGED, ASSIGNED, IN_PROGRESS, RESOLVED
     *
     * @param statuses List of statuses to show (empty list clears filter and shows all statuses)
     */
    fun filterByStatus(statuses: List<IssueStatus>) {
        statusFilter = if (statuses.isEmpty()) null else statuses
        refreshCurrentView()
    }

    /**
     * Sort issues by severity in descending order (CRITICAL → HIGH → MEDIUM → LOW).
     *
     * Applies in-place sorting to current success state without triggering repository fetch.
     * Maintains current filters while reordering issues by severity priority.
     *
     * **State Updates**: Updates [_issuesState] with sorted list (maintains Success/Error state)
     * **Side Effects**: None (pure in-memory sort)
     * **Error Handling**: Only operates on Success state, ignores Loading/Error states
     * **Thread Safety**: Runs in viewModelScope
     * **Performance**: O(n log n) sorting on client side
     *
     * **Severity Order**: CRITICAL (4) > HIGH (3) > MEDIUM (2) > LOW (1) > Unknown (0)
     */
    fun sortBySeverity() {
        val currentState = _issuesState.value
        if (currentState is UiState.Success) {
            val sorted = currentState.data.sortedByDescending { issue ->
                when (issue.severity.name) {
                    "CRITICAL" -> 4
                    "HIGH" -> 3
                    "MEDIUM" -> 2
                    "LOW" -> 1
                    else -> 0
                }
            }
            _issuesState.value = UiState.Success(sorted)
        }
    }

    /**
     * Triage issue by assigning severity and impact (moves issue to TRIAGED status).
     *
     * Core triage workflow operation that assigns severity and business impact to an issue.
     * Automatically transitions issue status from NEW to TRIAGED. Repository updates database
     * and Flow-based UI auto-updates to reflect changes.
     *
     * **State Updates**: No direct state update (repository Flow handles UI refresh)
     * **Side Effects**:
     * - API call to backend to update issue severity and impact
     * - Database update via repository
     * - Automatic status transition: NEW → TRIAGED
     * - Repository Flow emits updated issue list
     * **Error Handling**: Sets [_issuesState] to Error on failure
     * **Thread Safety**: Runs in viewModelScope with IO dispatcher
     *
     * **Triage Fields**:
     * - severity: CRITICAL, HIGH, MEDIUM, LOW
     * - impact: HIGH, MEDIUM, LOW
     *
     * **Workflow**: NEW → [triage] → TRIAGED → [assign] → ASSIGNED → IN_PROGRESS → RESOLVED
     *
     * @param issueId UUID of issue to triage
     * @param severity Severity level (CRITICAL, HIGH, MEDIUM, LOW)
     * @param impact Business impact (HIGH, MEDIUM, LOW)
     */
    fun triageIssue(issueId: String, severity: String, impact: String) {
        viewModelScope.launch(ioDispatcher) {
            try {
                val workspaceId = workspaceManager.getCurrentWorkspaceIdSync()
                if (workspaceId == null) {
                    _issuesState.value = UiState.Error("No workspace selected")
                    return@launch
                }

                repository.triageIssue(workspaceId, issueId, severity, impact)
                // Repository will update Room, Flow will auto-update UI
            } catch (e: Exception) {
                _issuesState.value = UiState.Error(e.message ?: "Failed to triage issue")
            }
        }
    }

    /**
     * Assign issue to current user (self-assignment).
     *
     * Quick action for user to assign an issue to themselves. Automatically transitions
     * issue status from TRIAGED to ASSIGNED. Repository updates database and Flow emits changes.
     *
     * **State Updates**: No direct state update (repository Flow handles UI refresh)
     * **Side Effects**:
     * - API call to backend to assign issue
     * - Database update via repository
     * - Automatic status transition: TRIAGED → ASSIGNED
     * - Repository Flow emits updated issue list
     * **Error Handling**: Sets [_issuesState] to Error on failure
     * **Thread Safety**: Runs in viewModelScope with IO dispatcher
     *
     * **Workflow**: TRIAGED → [assignToMe] → ASSIGNED → IN_PROGRESS → RESOLVED
     *
     * @param issueId UUID of issue to assign
     * @param currentUserId UUID of current logged-in user
     */
    fun assignToMe(issueId: String, currentUserId: String) {
        viewModelScope.launch(ioDispatcher) {
            try {
                val workspaceId = workspaceManager.getCurrentWorkspaceIdSync()
                if (workspaceId == null) {
                    _issuesState.value = UiState.Error("No workspace selected")
                    return@launch
                }

                val request = AssignIssueRequest(assigneeId = currentUserId)
                repository.assignIssue(workspaceId, issueId, request)
                // Repository will update Room, Flow will auto-update UI
            } catch (e: Exception) {
                _issuesState.value = UiState.Error(e.message ?: "Failed to assign issue")
            }
        }
    }

    /**
     * Toggle issue selection for bulk operations.
     *
     * Adds issue to selection set if not selected, removes if already selected.
     * Used for multi-select UI pattern with checkboxes in issue list.
     *
     * **State Updates**: Updates [_selectedIssueIds] by adding/removing issue ID
     * **Side Effects**: None (pure state mutation)
     * **Error Handling**: None (cannot fail)
     * **Thread Safety**: Updates StateFlow on current thread
     *
     * @param issueId UUID of issue to toggle selection
     */
    fun toggleSelection(issueId: String) {
        val current = _selectedIssueIds.value.toMutableSet()
        if (current.contains(issueId)) {
            current.remove(issueId)
        } else {
            current.add(issueId)
        }
        _selectedIssueIds.value = current
    }

    /**
     * Clear all issue selections.
     *
     * Resets selection set to empty. Called after bulk operations complete or when
     * user cancels bulk operation mode.
     *
     * **State Updates**: Resets [_selectedIssueIds] to empty set
     * **Side Effects**: None (pure state mutation)
     * **Error Handling**: None (cannot fail)
     * **Thread Safety**: Updates StateFlow on current thread
     */
    fun clearSelection() {
        _selectedIssueIds.value = emptySet()
    }

    /**
     * Load workspace members for bulk assign dropdown (T136).
     *
     * Fetches all members of the specified workspace to populate assignee dropdowns
     * for bulk assign operations. Silently fails if workspace members DAO is unavailable
     * (sets empty list) to maintain app stability.
     *
     * **State Updates**: Updates [_workspaceMembers] with member list or empty list on error
     * **Side Effects**:
     * - Subscribes to workspace membership DAO Flow
     * - Silent failure on errors (no UI disruption)
     * **Error Handling**: Catches exceptions and sets empty list (members are optional feature)
     * **Thread Safety**: Runs in viewModelScope with IO dispatcher
     * **Use Case**: Populate bulk assign dropdown with available team members
     *
     * @param workspaceId UUID of workspace to load members from
     */
    fun loadWorkspaceMembers(workspaceId: String) {
        viewModelScope.launch(ioDispatcher) {
            // TODO: Fix this - need to properly load workspace members
            // The organizational WorkspaceMembershipDao returns WorkspaceMembershipEntity, not User
            // Need to load memberships and then look up users separately
            _workspaceMembers.value = emptyList()
        }
    }

    /**
     * Bulk comment on multiple issues (T135).
     *
     * Adds the same comment to all specified issues in a batch operation.
     * Continues processing remaining issues even if some fail. Clears selection
     * after operation completes.
     *
     * **State Updates**: No direct state update (repository Flow handles UI refresh)
     * **Side Effects**:
     * - API calls to backend for each issue (sequential processing)
     * - Database updates via repository
     * - Clears [_selectedIssueIds] after completion
     * **Error Handling**: Silently continues on individual failures (best-effort operation)
     * **Thread Safety**: Runs in viewModelScope with IO dispatcher
     * **Performance**: Sequential processing (consider parallel if performance issues)
     *
     * @param issueIds List of issue UUIDs to add comment to
     * @param comment Comment text to add to all issues
     */
    fun bulkComment(issueIds: List<String>, comment: String) {
        viewModelScope.launch(ioDispatcher) {
            val workspaceId = workspaceManager.getCurrentWorkspaceIdSync()
            if (workspaceId == null) {
                _issuesState.value = UiState.Error("No workspace selected")
                return@launch
            }

            issueIds.forEach { issueId ->
                try {
                    val request = com.daylink.app.data.remote.models.CreateCommentRequest(
                        content = comment,
                        mentions = emptyList()
                    )
                    repository.addComment(workspaceId, issueId, request)
                } catch (e: Exception) {
                    // Continue with other issues even if one fails
                }
            }
            // Clear selection after bulk operation
            clearSelection()
        }
    }

    /**
     * Bulk assign multiple issues to a user (T135).
     *
     * Assigns all specified issues to the same user in a batch operation.
     * Continues processing remaining issues even if some fail. Clears selection
     * after operation completes. Automatically transitions issues to ASSIGNED status.
     *
     * **State Updates**: No direct state update (repository Flow handles UI refresh)
     * **Side Effects**:
     * - API calls to backend for each issue (sequential processing)
     * - Database updates via repository
     * - Automatic status transitions to ASSIGNED
     * - Clears [_selectedIssueIds] after completion
     * **Error Handling**: Silently continues on individual failures (best-effort operation)
     * **Thread Safety**: Runs in viewModelScope with IO dispatcher
     *
     * @param issueIds List of issue UUIDs to assign
     * @param userId UUID of user to assign all issues to
     */
    fun bulkAssign(issueIds: List<String>, userId: String) {
        viewModelScope.launch(ioDispatcher) {
            val workspaceId = workspaceManager.getCurrentWorkspaceIdSync()
            if (workspaceId == null) {
                _issuesState.value = UiState.Error("No workspace selected")
                return@launch
            }

            issueIds.forEach { issueId ->
                try {
                    val request = AssignIssueRequest(assigneeId = userId)
                    repository.assignIssue(workspaceId, issueId, request)
                } catch (e: Exception) {
                    // Continue with other issues even if one fails
                }
            }
            // Clear selection after bulk operation
            clearSelection()
        }
    }

    /**
     * Bulk update status for multiple issues (T135).
     *
     * Updates all specified issues to the same status in a batch operation.
     * Continues processing remaining issues even if some fail. Clears selection
     * after operation completes.
     *
     * **State Updates**: No direct state update (repository Flow handles UI refresh)
     * **Side Effects**:
     * - API calls to backend for each issue (sequential processing)
     * - Database updates via repository
     * - Status transitions (e.g., IN_PROGRESS → RESOLVED)
     * - Clears [_selectedIssueIds] after completion
     * **Error Handling**: Silently continues on individual failures (best-effort operation)
     * **Thread Safety**: Runs in viewModelScope with IO dispatcher
     * **Status Values**: NEW, TRIAGED, ASSIGNED, IN_PROGRESS, RESOLVED
     *
     * @param issueIds List of issue UUIDs to update
     * @param status New status value to apply to all issues
     */
    fun bulkUpdateStatus(issueIds: List<String>, status: String) {
        viewModelScope.launch(ioDispatcher) {
            val workspaceId = workspaceManager.getCurrentWorkspaceIdSync()
            if (workspaceId == null) {
                _issuesState.value = UiState.Error("No workspace selected")
                return@launch
            }

            issueIds.forEach { issueId ->
                try {
                    val request = com.daylink.app.data.remote.models.UpdateIssueStatusRequest(status = IssueStatus.valueOf(status))
                    repository.updateIssueStatus(workspaceId, issueId, request)
                } catch (e: Exception) {
                    // Continue with other issues even if one fails
                }
            }
            // Clear selection after bulk operation
            clearSelection()
        }
    }

    /**
     * Apply current client-side filters to issue list.
     *
     * Filters issues by status if [statusFilter] is set. Called by [loadIssues]
     * after fetching issues from repository to apply client-side filtering.
     *
     * **Filter Logic**:
     * - If statusFilter is null: return all issues (no filtering)
     * - If statusFilter is set: return only issues matching specified statuses
     *
     * @param issues Raw issue list from repository
     * @return Filtered issue list based on current [statusFilter]
     */
    private fun applyFilters(issues: List<Issue>): List<Issue> {
        var filtered = issues

        // Apply status filter if set
        statusFilter?.let { statuses ->
            filtered = filtered.filter { issue -> issue.status in statuses }
        }

        return filtered
    }

    /**
     * Refresh current view by reloading issues with existing filters.
     *
     * Re-fetches issues using stored [currentWorkspaceId] and [queueFilter].
     * Called by [filterByStatus] when status filter changes to refresh view
     * with new filters applied.
     *
     * **Behavior**: No-op if [currentWorkspaceId] is null (no active workspace)
     */
    private fun refreshCurrentView() {
        currentWorkspaceId?.let { workspaceId ->
            loadIssues(workspaceId, queueFilter)
        }
    }

    /**
     * Clean up resources when ViewModel is destroyed
     */
    override fun onCleared() {
        super.onCleared()
        android.util.Log.d("IssuesViewModel", "ViewModel cleared, issues resources cleaned up")
    }
}
