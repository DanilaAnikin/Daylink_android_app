package com.daylink.app.ui.viewmodels

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.daylink.app.data.chat.UserDao
import com.daylink.app.data.config.WorkspaceManager
import com.daylink.app.data.local.dao.WorkspaceDao
import com.daylink.app.data.local.dao.WorkspaceMembershipDao
import com.daylink.app.data.local.entities.WorkspaceEntity
import com.daylink.app.data.local.enums.WorkspaceRole
import com.daylink.app.data.repository.WorkspaceRepository
import com.daylink.app.ui.screens.workspace.WorkspaceMemberWithUser
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * T098: WorkspaceMembersViewModel - ViewModel for WorkspaceMembersScreen
 *
 * Manages workspace members list, search/filter, and permission checks.
 * Uses Hilt @HiltViewModel for dependency injection with SavedStateHandle.
 *
 * **Key Features**:
 * - Load all members for workspace with reactive updates
 * - Search/filter members by name or email
 * - Check current user's role for permission gating
 * - Provide canAddMembers() for FAB visibility (US6-AC5)
 *
 * **Acceptance Criteria**:
 * - US6-AC4: Load and display all workspace members
 * - US6-AC5: Only owner/admin can add members
 *
 * **Requirements**: US6-AC4, US6-AC5 from Feature 019 Phase 9
 *
 * @param savedStateHandle SavedStateHandle for navigation arguments
 * @param workspaceRepository Repository for workspace operations
 * @param workspaceMembershipDao DAO for membership queries
 * @param userDao DAO for user details
 * @param workspaceDao DAO for workspace details
 * @param workspaceManager Manager for current workspace context
 */
@HiltViewModel
class WorkspaceMembersViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val workspaceRepository: WorkspaceRepository,
    private val workspaceMembershipDao: WorkspaceMembershipDao,
    private val userDao: UserDao,
    private val workspaceDao: WorkspaceDao,
    private val workspaceManager: WorkspaceManager
) : ViewModel() {

    // Extract workspaceId from navigation arguments
    // Expected route: "workspace/{workspaceId}/members"
    private val workspaceId: String = savedStateHandle["workspaceId"]
        ?: workspaceManager.getCurrentWorkspaceIdSync()
        ?: throw IllegalArgumentException("WorkspaceId is required for WorkspaceMembersScreen")

    private val currentUserId: String = "user-123" // TODO: Get from AuthRepository/TokenStorage

    /**
     * StateFlow of workspace entity
     */
    private val _workspace = MutableStateFlow<WorkspaceEntity?>(null)
    val workspace: StateFlow<WorkspaceEntity?> = _workspace.asStateFlow()

    /**
     * StateFlow of current user's role in workspace
     * Used for permission checks (canAddMembers)
     */
    private val _currentUserRole = MutableStateFlow<String?>(null)
    val currentUserRole: StateFlow<String?> = _currentUserRole.asStateFlow()

    /**
     * Search query for filtering members
     */
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    /**
     * Loading state
     */
    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    /**
     * Error message
     */
    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    /**
     * StateFlow of all members (unfiltered)
     */
    private val _allMembers = MutableStateFlow<List<WorkspaceMemberWithUser>>(emptyList())

    /**
     * StateFlow of filtered members based on search query
     * US6-AC4: Display all workspace members
     */
    val members: StateFlow<List<WorkspaceMemberWithUser>> = combine(
        _allMembers,
        _searchQuery
    ) { allMembers, query ->
        if (query.isEmpty()) {
            allMembers
        } else {
            allMembers.filter { member ->
                member.displayName?.contains(query, ignoreCase = true) == true ||
                    member.email.contains(query, ignoreCase = true)
            }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    init {
        loadWorkspaceData()
        loadCurrentUserRole()
        loadMembers()
    }

    /**
     * Load workspace details
     */
    private fun loadWorkspaceData() {
        viewModelScope.launch {
            try {
                val workspace = workspaceDao.getById(workspaceId)
                _workspace.value = workspace

                if (workspace == null) {
                    _errorMessage.value = "Workspace not found"
                }
            } catch (e: Exception) {
                android.util.Log.e("WorkspaceMembersViewModel", "Error loading workspace", e)
                _errorMessage.value = "Failed to load workspace: ${e.message}"
            }
        }
    }

    /**
     * Load current user's role in workspace
     */
    private fun loadCurrentUserRole() {
        viewModelScope.launch {
            try {
                val role = workspaceMembershipDao.getUserRole(workspaceId, currentUserId)
                _currentUserRole.value = role

                android.util.Log.d("WorkspaceMembersViewModel", "Current user role: $role")
            } catch (e: Exception) {
                android.util.Log.e("WorkspaceMembersViewModel", "Error loading user role", e)
                _currentUserRole.value = null
            }
        }
    }

    /**
     * Load all members for workspace
     * Combines WorkspaceMembershipEntity with User details
     */
    private fun loadMembers() {
        viewModelScope.launch {
            _isLoading.value = true
            try {
                // Get all memberships for workspace
                val memberships = workspaceMembershipDao.getMembersByWorkspaceSync(workspaceId)

                // Join with user details
                val membersWithUsers = memberships.mapNotNull { membership ->
                    val user = userDao.getUserById(membership.userId)
                    if (user != null) {
                        WorkspaceMemberWithUser(
                            workspaceId = membership.workspaceId,
                            userId = membership.userId,
                            role = membership.role,
                            joinedAt = membership.joinedAt,
                            displayName = user.displayName,
                            email = user.email
                        )
                    } else {
                        // User not found in local DB, create placeholder
                        WorkspaceMemberWithUser(
                            workspaceId = membership.workspaceId,
                            userId = membership.userId,
                            role = membership.role,
                            joinedAt = membership.joinedAt,
                            displayName = null,
                            email = "user-${membership.userId}@unknown.com"
                        )
                    }
                }

                // Sort by joined date (oldest first - owners/admins typically joined first)
                val sortedMembers = membersWithUsers.sortedBy { it.joinedAt }

                _allMembers.value = sortedMembers

                android.util.Log.d("WorkspaceMembersViewModel", "Loaded ${sortedMembers.size} members")
            } catch (e: Exception) {
                android.util.Log.e("WorkspaceMembersViewModel", "Error loading members", e)
                _errorMessage.value = "Failed to load members: ${e.message}"
                _allMembers.value = emptyList()
            } finally {
                _isLoading.value = false
            }
        }
    }

    /**
     * Filter members by search query
     * Updates _searchQuery StateFlow which triggers reactive filtering
     *
     * @param query Search query (filters by name or email)
     */
    fun filterMembers(query: String) {
        _searchQuery.value = query
    }

    /**
     * Check if current user can add members to workspace
     *
     * US6-AC5: Only owner/admin can add members
     *
     * @return true if current user is owner or admin, false otherwise
     */
    fun canAddMembers(): Boolean {
        val role = _currentUserRole.value ?: return false
        return role == "owner" || role == "admin"
    }

    /**
     * Refresh members list from API
     * Future enhancement: sync from backend
     */
    fun refreshMembers() {
        loadMembers()
    }

    /**
     * Clear error message
     */
    fun clearError() {
        _errorMessage.value = null
    }

    /**
     * Clean up resources when ViewModel is destroyed
     */
    override fun onCleared() {
        super.onCleared()
        android.util.Log.d("WorkspaceMembersViewModel", "ViewModel cleared, workspace member resources cleaned up")
    }
}
