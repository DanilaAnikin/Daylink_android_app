package com.daylink.app.ui.screens.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.daylink.app.data.chat.User
import com.daylink.app.network.ChatApiService
import com.daylink.app.repository.GroupRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * ViewModel for WorkspaceCreationScreen
 *
 * Manages workspace name validation, member selection, capacity limits, and creation flow
 * Workspace capacity: max 99 selected members + 1 creator = 100 total
 *
 * Requirements: FR-011, FR-012
 */
@HiltViewModel
class WorkspaceCreationViewModel @Inject constructor(
    private val repository: GroupRepository,
    private val chatApiService: ChatApiService,
    private val authRepository: com.daylink.app.repository.AuthRepository
) : ViewModel() {

    companion object {
        const val MAX_WORKSPACE_NAME_LENGTH = 255
        const val MAX_MEMBERS_SELECTABLE = 99 // Creator is 100th member
        const val TOTAL_CAPACITY = 100
    }

    /**
     * MutableStateFlow for workspace name
     */
    private val _workspaceName = MutableStateFlow("")
    val workspaceName: StateFlow<String> = _workspaceName.asStateFlow()

    /**
     * MutableStateFlow for selected member IDs
     * Max 99 members (creator is implicit 100th)
     */
    private val _selectedMembers = MutableStateFlow<List<String>>(emptyList())
    val selectedMembers: StateFlow<List<String>> = _selectedMembers.asStateFlow()

    /**
     * Workspace name validation error
     */
    private val _nameError = MutableStateFlow<String?>(null)
    val nameError: StateFlow<String?> = _nameError.asStateFlow()

    /**
     * General error message
     */
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    /**
     * Loading state during workspace creation
     */
    private val _isCreating = MutableStateFlow(false)
    val isCreating: StateFlow<Boolean> = _isCreating.asStateFlow()

    /**
     * Workspace name is valid (non-empty after trim, max 255 chars)
     * Requirement: FR-011 - Workspace name validation
     */
    val isWorkspaceNameValid: StateFlow<Boolean> = workspaceName.map { name ->
        val trimmed = name.trim()
        when {
            trimmed.isEmpty() -> {
                _nameError.value = "Workspace name cannot be empty"
                false
            }
            trimmed.length > MAX_WORKSPACE_NAME_LENGTH -> {
                _nameError.value = "Workspace name too long (max $MAX_WORKSPACE_NAME_LENGTH characters)"
                false
            }
            else -> {
                _nameError.value = null
                true
            }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = false
    )

    /**
     * Can add more members (not at capacity)
     * Requirement: FR-012 - Max 100 members (99 + creator)
     */
    val canAddMoreMembers: StateFlow<Boolean> = selectedMembers.map { members ->
        members.size < MAX_MEMBERS_SELECTABLE
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = true
    )

    /**
     * Member count display (includes creator)
     * Shows "X/100 members"
     */
    val memberCountDisplay: StateFlow<String> = selectedMembers.map { members ->
        val total = members.size + 1 // +1 for creator
        "$total/$TOTAL_CAPACITY members"
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = "1/$TOTAL_CAPACITY members"
    )

    /**
     * Create button enabled state
     * Enabled when name is valid
     */
    val isCreateButtonEnabled: StateFlow<Boolean> = isWorkspaceNameValid

    /**
     * Member search query
     */
    private val _memberSearchQuery = MutableStateFlow("")
    val memberSearchQuery: StateFlow<String> = _memberSearchQuery.asStateFlow()

    /**
     * Member search results (filtered from all users)
     */
    private val _memberSearchResults = MutableStateFlow<List<com.daylink.app.data.chat.User>>(emptyList())
    val memberSearchResults: StateFlow<List<com.daylink.app.data.chat.User>> = _memberSearchResults.asStateFlow()

    /**
     * Update workspace name
     */
    fun updateWorkspaceName(name: String) {
        _workspaceName.value = name
    }

    /**
     * Add member to selected list
     * Requirement: FR-012 - Prevent adding beyond capacity
     */
    fun addMember(userId: String) {
        val current = _selectedMembers.value

        // Prevent duplicates
        if (current.contains(userId)) {
            return
        }

        // Check capacity
        if (current.size >= MAX_MEMBERS_SELECTABLE) {
            _error.value = "Workspace at capacity ($TOTAL_CAPACITY members max)"
            return
        }

        _selectedMembers.value = current + userId
        _error.value = null
    }

    /**
     * Remove member from selected list
     */
    fun removeMember(userId: String) {
        _selectedMembers.value = _selectedMembers.value.filter { it != userId }
        _error.value = null // Clear capacity error if removing
    }

    /**
     * Clear all selected members
     */
    fun clearMembers() {
        _selectedMembers.value = emptyList()
        _error.value = null
    }

    /**
     * Create workspace with selected members
     * Requirement: FR-011 - Create workspace
     *
     * @return Workspace ID of created workspace
     */
    suspend fun createWorkspace(): String {
        val name = _workspaceName.value.trim()

        // Validate name
        require(name.isNotEmpty()) { "Workspace name cannot be empty" }
        require(name.length <= MAX_WORKSPACE_NAME_LENGTH) {
            "Workspace name too long (max $MAX_WORKSPACE_NAME_LENGTH characters)"
        }

        _isCreating.value = true
        _error.value = null

        return try {
            // Get current user ID from AuthRepository
            val currentUser = authRepository.getCurrentUser().getOrElse {
                throw IllegalStateException("Not authenticated: ${it.message}")
            }
            val currentUserId = currentUser.id.toString()

            android.util.Log.d("WorkspaceCreationVM", "Creating workspace as user: $currentUserId")
            val result = repository.createWorkspace(name, _selectedMembers.value, currentUserId)
            val workspaceId = result.getOrThrow().id
            android.util.Log.d("WorkspaceCreationVM", "Workspace created: $workspaceId")
            workspaceId
        } catch (e: Exception) {
            val errorMsg = "Failed to create workspace: ${e.message}"
            _error.value = errorMsg
            android.util.Log.e("WorkspaceCreationVM", errorMsg, e)
            throw e
        } finally {
            _isCreating.value = false
        }
    }

    /**
     * Create workspace and navigate (non-suspend version for UI)
     */
    fun createWorkspaceAndNavigate(
        onSuccess: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            try {
                val workspaceId = createWorkspace()
                onSuccess(workspaceId)
            } catch (e: Exception) {
                onError(e.message ?: "Failed to create workspace")
            }
        }
    }

    /**
     * Clear error message
     */
    fun clearError() {
        _error.value = null
    }

    /**
     * Update member search query and perform search
     */
    fun updateMemberSearchQuery(query: String) {
        _memberSearchQuery.value = query

        if (query.isBlank()) {
            _memberSearchResults.value = emptyList()
            return
        }

        viewModelScope.launch {
            try {
                // Search users by query (name, email, username)
                val response = chatApiService.searchUsers(query, limit = 10)
                if (response.isSuccessful && response.body() != null) {
                    val results = response.body()!!.users
                        .filter { userResult ->
                            // Exclude already selected members
                            !_selectedMembers.value.contains(userResult.id.toString())
                        }
                        .map { userResult ->
                            // Convert UserSearchResult to User entity using the provided helper method
                            userResult.toUserEntity()
                        }
                        .take(10) // Limit to 10 results
                    _memberSearchResults.value = results
                } else {
                    _memberSearchResults.value = emptyList()
                }
            } catch (e: Exception) {
                android.util.Log.e("WorkspaceCreationVM", "Error searching users", e)
                _memberSearchResults.value = emptyList()
            }
        }
    }

    /**
     * Reset form to initial state
     */
    fun reset() {
        _workspaceName.value = ""
        _selectedMembers.value = emptyList()
        _nameError.value = null
        _error.value = null
        _isCreating.value = false
        _memberSearchQuery.value = ""
        _memberSearchResults.value = emptyList()
    }
}
