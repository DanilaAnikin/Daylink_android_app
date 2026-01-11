package com.danila.voiceassistant.ui.screens.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.daylink.app.auth.JwtTokenExtractor
import com.daylink.app.data.chat.DirectConversation
import com.daylink.app.data.chat.User
import com.daylink.app.data.local.entities.GroupEntity
import com.daylink.app.repository.DirectMessagingRepository
import com.daylink.app.repository.GroupRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * ViewModel for ChatListScreen
 *
 * Manages conversation list display, unread counts, and refresh logic
 * Aggregates data from both DirectMessagingRepository and GroupRepository
 *
 * **Phase 9 (T094): Workspace Context Integration**
 * - Injects WorkspaceManager to observe current organizational workspace
 * - Future enhancement: Filter group conversations by workspace_id FK
 * - Currently: Group conversations (WorkspaceConversation) are separate from
 *   organizational workspaces (WorkspaceEntity)
 * - When schema updated with workspace_id FK, enable filtering:
 *   `groupRepository.getWorkspacesByOrganizationalWorkspace(workspaceId)`
 *
 * Requirements: FR-007, FR-013, FR-028, FR-029, FR-031, US6-AC1, US6-AC2
 */
@HiltViewModel
class ChatListViewModel @Inject constructor(
    private val directMessagingRepository: DirectMessagingRepository,
    private val groupRepository: GroupRepository,
    private val userDao: com.daylink.app.data.chat.UserDao,
    private val unreadStatusDao: com.daylink.app.data.chat.UnreadStatusDao,
    private val tokenStorage: com.daylink.app.data.auth.SecureTokenStorage,
    private val workspaceManager: com.daylink.app.data.config.WorkspaceManager
) : ViewModel() {

    // Current user ID from JWT token
    private var currentUserId: String = "1" // Default fallback

    /**
     * T094: Current organizational workspace ID from WorkspaceManager
     *
     * Observes workspace context for future workspace-scoped conversation filtering.
     * When group_conversations table is updated with workspace_id FK, use this to filter.
     */
    val currentWorkspaceId: StateFlow<String?> = workspaceManager.currentWorkspaceId

    /**
     * StateFlow of direct message conversations
     * Sorted by last_message_at DESC (most recent first)
     * Requirement: FR-007 - View direct message conversations
     */
    val directConversations: StateFlow<List<DirectConversation>> =
        directMessagingRepository.getDirectConversations()
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = emptyList()
            )

    /**
     * StateFlow of group conversations (group chats)
     * Sorted by last_message_at DESC
     *
     * **T094: Future Workspace Filtering**
     * Currently returns ALL group conversations.
     * When workspace_id FK is added to group_conversations table:
     * ```kotlin
     * val groups: StateFlow<List<GroupEntity>> =
     *     combine(
     *         currentWorkspaceId,
     *         groupRepository.getGroups()
     *     ) { workspaceId, allConversations ->
     *         if (workspaceId != null) {
     *             allConversations.filter { it.workspaceId == workspaceId }
     *         } else {
     *             allConversations
     *         }
     *     }.stateIn(...)
     * ```
     *
     * Requirement: FR-013 - View group list, US6-AC1, US6-AC2
     */
    val groups: StateFlow<List<GroupEntity>> =
        groupRepository.getGroups()
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = emptyList()
            )

    init {
        // Load current user ID from JWT token and sync conversations
        viewModelScope.launch {
            try {
                val token = tokenStorage.getToken()
                if (token != null) {
                    currentUserId = JwtTokenExtractor.extractUserIdFromToken(token.accessToken).toString()
                    android.util.Log.d("ChatListViewModel", "Loaded user ID from token: $currentUserId")
                } else {
                    android.util.Log.w("ChatListViewModel", "No token found, using fallback user ID")
                }

                // Auto-sync conversations on ViewModel initialization
                // This ensures conversations load on app restart
                android.util.Log.d("ChatListViewModel", "Syncing conversations from backend")
                refreshConversations()
            } catch (e: Exception) {
                android.util.Log.e("ChatListViewModel", "Error loading user ID from token", e)
                // Still try to sync with fallback ID
                refreshConversations()
            }
        }
    }

    /**
     * StateFlow of direct messages unread count
     * Requirement: FR-031 - Separate unread counts per section
     */
    val directMessagesUnreadCount: StateFlow<Int> =
        directMessagingRepository.getDirectMessagesUnreadCount(currentUserId)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = 0
            )

    /**
     * StateFlow of groups unread count
     * Requirement: FR-031 - Separate unread counts per section
     */
    val groupsUnreadCount: StateFlow<Int> =
        groupRepository.getWorkspacesUnreadCount(currentUserId)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = 0
            )

    /**
     * StateFlow of total unread count (direct + groups)
     * Requirement: FR-029 - Display total unread count badge
     */
    val totalUnreadCount: StateFlow<Int> =
        combine(directMessagesUnreadCount, groupsUnreadCount) { direct, groups ->
            direct + groups
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = 0
        )

    /**
     * Refresh conversations from backend
     * Triggers sync in both repositories
     * Requirement: FR-004c - Manual refresh triggers sync
     */
    fun refreshConversations() {
        viewModelScope.launch {
            try {
                // Launch both syncs in parallel
                launch { directMessagingRepository.syncConversations(currentUserId) }
                launch { groupRepository.syncGroups(currentUserId) }
            } catch (e: Exception) {
                // Log error but don't crash
                // UI will continue to show cached data
                android.util.Log.e("ChatListViewModel", "Error refreshing conversations", e)
            }
        }
    }

    /**
     * Check if there are any conversations
     * Used for empty state display
     */
    val hasConversations: StateFlow<Boolean> =
        combine(directConversations, groups) { direct, groupList ->
            direct.isNotEmpty() || groupList.isNotEmpty()
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = false
        )

    /**
     * Loading state for refresh operation
     */
    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    /**
     * Refresh with loading state
     */
    fun refreshWithLoadingState() {
        viewModelScope.launch {
            _isRefreshing.value = true
            try {
                refreshConversations()
            } finally {
                _isRefreshing.value = false
            }
        }
    }

    /**
     * Get the other user in a direct conversation
     * Returns the participant who is NOT the current user
     */
    suspend fun getOtherUser(conversation: DirectConversation): User? {
        // Determine which participant is the "other" user
        val otherUserId = if (conversation.participant1Id == currentUserId) {
            conversation.participant2Id
        } else {
            conversation.participant1Id
        }

        // Fetch from UserDao (cached during sync)
        return userDao.getUserById(otherUserId)
    }

    /**
     * Get unread count for a specific conversation (direct or group)
     * Returns Flow for reactive updates
     *
     * @param conversationId The ID of the conversation
     * @return Flow emitting unread count for this conversation
     */
    fun getUnreadCount(conversationId: String): Flow<Int> {
        return flow {
            // Poll unread status periodically for real-time updates
            while (true) {
                val status = unreadStatusDao.getUnreadStatus(conversationId, currentUserId)
                emit(status?.unreadCount ?: 0)
                kotlinx.coroutines.delay(1000) // Check every second
            }
        }
    }

    /**
     * Clean up resources when ViewModel is destroyed
     */
    override fun onCleared() {
        super.onCleared()
        // viewModelScope is automatically cancelled, but log cleanup for debugging
        android.util.Log.d("ChatListViewModel", "ViewModel cleared, all coroutines cancelled")
    }
}
