package com.daylink.app.ui.screens.chat

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.daylink.app.auth.JwtTokenExtractor
import com.daylink.app.data.chat.ChatMessage
import com.daylink.app.repository.DirectMessagingRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * ViewModel for ConversationScreen
 *
 * Manages message display, pagination, sending, and real-time updates
 * Handles both direct conversations and workspace conversations
 *
 * **Phase 9 (T100, T101): AI Integration with Workspace Context**
 * - When sending messages in workspace conversations, workspace context is available
 * - Future AI integration should include workspace name in prompts:
 *   "You are assisting in workspace: ${workspace.name}"
 * - AI can suggest workspace-specific content:
 *   - Related workspace projects/issues
 *   - Relevant workspace members to @ mention
 *   - Workspace-specific knowledge and context
 *
 * **AI Context Format (Future)**:
 * ```
 * if (isWorkspaceConversation) {
 *     val aiContext = buildString {
 *         append("Workspace: ${workspace.name}\n")
 *         append("Members: ${workspaceMembers.size} members\n")
 *         append("User message: $messageBody")
 *     }
 *     // Send to AI API with workspace context
 * }
 * ```
 *
 * Requirements: FR-008, FR-009, FR-033, FR-056, FR-057, US6-AC6
 */
@HiltViewModel
class ConversationViewModel @Inject constructor(
    private val repository: DirectMessagingRepository,
    private val workspaceRepository: com.daylink.app.data.repository.WorkspaceRepository,
    private val userDao: com.daylink.app.data.chat.UserDao,
    private val conversationDao: com.daylink.app.data.chat.DirectConversationDao,
    private val tokenStorage: com.daylink.app.data.auth.SecureTokenStorage,
    private val networkMonitor: com.daylink.app.util.NetworkMonitor,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    // For direct messages, conversationId is used. For workspaces, workspaceId is used.
    private val conversationId: String? = savedStateHandle["conversationId"]

    // Workspace ID if this is a workspace conversation (null for direct messages)
    private val workspaceId: String? = savedStateHandle["workspaceId"]

    private var currentOffset = 0
    private val messagesPerPage = 50

    /**
     * StateFlow of messages in conversation
     * Loads last 50 messages on init, supports pagination
     * Requirement: FR-056 - Load 50 most recent messages
     *
     * Note: Workspace conversations removed - backend does not support workspace chat.
     * Only direct message conversations are supported.
     */
    val messages: StateFlow<List<ChatMessage>> = if (conversationId != null) {
        // Direct message conversation
        repository.getConversationMessages(conversationId, messagesPerPage)
            .onEach { messagesList ->
                android.util.Log.d("ConversationViewModel", "Messages Flow emitted ${messagesList.size} messages for conversationId=$conversationId")
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = emptyList()
            )
    } else {
        // No conversation ID - return empty flow
        android.util.Log.w("ConversationViewModel", "No conversationId or workspaceId provided")
        MutableStateFlow(emptyList())
    }

    /**
     * Check if there are more messages to load
     * Requirement: FR-057 - Infinite scroll pagination
     */
    private val _hasMoreMessages = MutableStateFlow(true)
    val hasMoreMessages: StateFlow<Boolean> = _hasMoreMessages.asStateFlow()

    /**
     * Loading state for pagination
     */
    private val _isLoadingMore = MutableStateFlow(false)
    val isLoadingMore: StateFlow<Boolean> = _isLoadingMore.asStateFlow()

    /**
     * Error state
     */
    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    /**
     * Check if current user is removed from workspace
     * Requirement: FR-062 - Removed member UI enforcement
     */
    private val _isRemovedFromWorkspace = MutableStateFlow(false)
    val isRemovedFromWorkspace: StateFlow<Boolean> = _isRemovedFromWorkspace.asStateFlow()

    /**
     * Workspace members for mention autocomplete
     * Only populated for workspace conversations
     */
    private val _workspaceMembers = MutableStateFlow<List<com.daylink.app.data.chat.User>>(emptyList())
    val workspaceMembers: StateFlow<List<com.daylink.app.data.chat.User>> = _workspaceMembers.asStateFlow()

    /**
     * Check if this is a workspace conversation (vs direct message)
     */
    private val _isWorkspaceConversation = MutableStateFlow(workspaceId != null)
    val isWorkspaceConversation: StateFlow<Boolean> = _isWorkspaceConversation.asStateFlow()

    /**
     * Check if workspace is active (not archived)
     * Requirement: FR-018c - Inactive workspace handling
     */
    private val _isWorkspaceActive = MutableStateFlow(true)
    val isWorkspaceActive: StateFlow<Boolean> = _isWorkspaceActive.asStateFlow()

    // Current user ID from JWT token
    private var currentUserId: String = "1" // Default fallback

    /**
     * StateFlow of other user in direct conversation
     * Used to display conversation title
     */
    private val _otherUser = MutableStateFlow<com.daylink.app.data.chat.User?>(null)
    val otherUser: StateFlow<com.daylink.app.data.chat.User?> = _otherUser.asStateFlow()

    /**
     * StateFlow of workspace (if this is a workspace conversation)
     */
    private val _workspace = MutableStateFlow<com.daylink.app.data.local.entities.WorkspaceEntity?>(null)
    val workspace: StateFlow<com.daylink.app.data.local.entities.WorkspaceEntity?> = _workspace.asStateFlow()

    /**
     * Conversation title (workspace name or other user's name)
     */
    val conversationTitle: StateFlow<String> = if (workspaceId != null) {
        _workspace.map { ws ->
            ws?.name ?: "Workspace"
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = "Workspace"
        )
    } else {
        _otherUser.map { user ->
            user?.displayName ?: "Conversation"
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = "Conversation"
        )
    }

    init {
        android.util.Log.d("ConversationViewModel", "INIT: conversationId=$conversationId, workspaceId=$workspaceId")

        // Load current user ID from JWT token, then initialize conversation
        viewModelScope.launch {
            try {
                val token = tokenStorage.getToken()
                if (token != null) {
                    currentUserId = JwtTokenExtractor.extractUserIdFromToken(token.accessToken).toString()
                    android.util.Log.d("ConversationViewModel", "Loaded user ID from token: $currentUserId")
                } else {
                    android.util.Log.w("ConversationViewModel", "No token found, using fallback user ID")
                }

                // Now that we have the correct user ID, initialize conversation
                initializeConversation()
            } catch (e: Exception) {
                android.util.Log.e("ConversationViewModel", "Error loading user ID from token", e)
                // Still try to initialize with fallback ID
                initializeConversation()
            }
        }
    }

    /**
     * Initialize conversation after user ID is loaded
     */
    private fun initializeConversation() {
        if (workspaceId != null) {
            // Workspace conversation
            loadWorkspaceData()
            loadWorkspaceMembers()
            checkWorkspaceActiveStatus()
            checkRemovedMemberStatus()
            syncWorkspaceMessagesFromApi()  // CRITICAL: Load messages from backend!
        } else {
            // Direct message conversation
            syncMessagesFromApi()
            loadOtherUser()
            markAsRead()
        }

        // Subscribe to real-time WebSocket updates
        subscribeToWebSocketUpdates()
    }

    /**
     * Sync messages from API to Room database
     * Called on init to ensure messages are loaded (direct messages only)
     */
    private fun syncMessagesFromApi() {
        viewModelScope.launch {
            try {
                android.util.Log.d("ConversationViewModel", "Syncing messages for conversation $conversationId")
                repository.syncMessages(conversationId!!, currentUserId)
            } catch (e: Exception) {
                android.util.Log.e("ConversationViewModel", "Error syncing messages from API", e)
                _errorMessage.value = "Failed to load messages: ${e.message}"
            }
        }
    }

    /**
     * Load other user details for direct conversations
     * Used to display conversation title with user's name
     */
    private fun loadOtherUser() {
        viewModelScope.launch {
            try {
                val conversation = conversationDao.getConversationById(conversationId!!)
                if (conversation != null) {
                    val otherUserId = if (conversation.participant1Id == currentUserId) {
                        conversation.participant2Id
                    } else {
                        conversation.participant1Id
                    }
                    val user = userDao.getUserById(otherUserId)
                    _otherUser.value = user
                    android.util.Log.d("ConversationViewModel", "Loaded other user: ${user?.displayName}")
                }
            } catch (e: Exception) {
                android.util.Log.e("ConversationViewModel", "Error loading other user", e)
            }
        }
    }

    /**
     * Load workspace details for workspace conversations
     * Used to display workspace name and info
     */
    private fun loadWorkspaceData() {
        viewModelScope.launch {
            try {
                val ws = workspaceRepository.getWorkspaceById(workspaceId!!)
                _workspace.value = ws
                android.util.Log.d("ConversationViewModel", "Loaded workspace: ${ws?.name}")
            } catch (e: Exception) {
                android.util.Log.e("ConversationViewModel", "Error loading workspace", e)
                _errorMessage.value = "Failed to load workspace: ${e.message}"
            }
        }
    }

    /**
     * Sync workspace messages from API to Room database
     * Called on init to ensure messages are loaded (workspace only)
     *
     * REMOVED: Workspace chat not supported by backend. Use direct conversations instead.
     */
    private fun syncWorkspaceMessagesFromApi() {
        android.util.Log.w("ConversationViewModel", "Workspace chat not supported - backend has no workspace message endpoints")
        _errorMessage.value = "Workspace chat is not available. Please use direct conversations."
    }

    /**
     * Send a message in this conversation
     *
     * **T100: AI Integration with Workspace Context**
     * When sending workspace messages, workspace context is logged for future AI integration.
     *
     * Requirement: FR-008 - Send message in conversation
     * Requirement: FR-009 - Real-time delivery <1s via WebSocket
     * Requirement: US6-AC6 - AI chat includes workspace context
     *
     * Fixed: Use NetworkMonitor to get current online status instead of hardcoded value
     */
    fun sendMessage(body: String, mentions: List<com.daylink.app.network.models.MentionRequest> = emptyList()) {
        // Validate message body
        require(body.isNotBlank()) { "Message body cannot be empty" }
        require(body.length <= 10000) { "Message too long (max 10,000 characters)" }

        viewModelScope.launch {
            try {
                // Get current online status from NetworkMonitor
                val isOnline = networkMonitor.isOnline

                // T100: Build AI context for workspace conversations
                if (workspaceId != null && _workspace.value != null) {
                    val aiContext = buildAIContext(body)
                    android.util.Log.d("ConversationViewModel", "AI Context (T100): $aiContext")
                    // Future: Send aiContext to AI API for workspace-aware responses
                }

                if (workspaceId != null) {
                    // Workspace messages not supported
                    android.util.Log.w("ConversationViewModel", "Workspace chat not supported by backend")
                    _errorMessage.value = "Workspace chat is not available. Please use direct conversations."
                } else {
                    // Send direct message
                    repository.sendMessage(conversationId!!, body.trim(), mentions, currentUserId, isOnline)
                }
                _errorMessage.value = null
            } catch (e: Exception) {
                _errorMessage.value = "Failed to send message: ${e.message}"
                android.util.Log.e("ConversationViewModel", "Error sending message", e)
            }
        }
    }

    /**
     * T100: Build AI context string for workspace conversations
     *
     * Includes workspace name, member count, and user message.
     * Future AI integration will use this context for workspace-aware responses.
     *
     * @param messageBody User's message body
     * @return AI context string with workspace information
     */
    private fun buildAIContext(messageBody: String): String {
        val workspace = _workspace.value
        val members = _workspaceMembers.value

        return buildString {
            append("Workspace Context:\n")
            append("- Workspace: ${workspace?.name ?: "Unknown"}\n")
            append("- Members: ${members.size} members\n")
            append("- User message: \"$messageBody\"\n")
            append("\n")
            append("AI Suggestions (T101):\n")
            append("- Available members for @ mention: ${members.take(5).joinToString { it.displayName }}\n")
            // Future: Add workspace-specific projects, issues, documents
        }
    }

    /**
     * Load older messages (pagination)
     * Requirement: FR-057 - Infinite scroll for message history
     */
    fun loadOlderMessages() {
        if (_isLoadingMore.value || !_hasMoreMessages.value) {
            return // Already loading or no more messages
        }

        viewModelScope.launch {
            _isLoadingMore.value = true
            try {
                currentOffset += messagesPerPage
                val hasMore = if (conversationId != null) {
                    repository.hasMoreMessages(conversationId, messages.value.size)
                } else {
                    false // Workspace pagination not implemented yet
                }
                _hasMoreMessages.value = hasMore

                if (!hasMore) {
                    android.util.Log.d("ConversationViewModel", "No more messages to load")
                }
            } catch (e: Exception) {
                _errorMessage.value = "Failed to load older messages: ${e.message}"
                android.util.Log.e("ConversationViewModel", "Error loading older messages", e)
            } finally {
                _isLoadingMore.value = false
            }
        }
    }

    /**
     * Mark all messages in conversation as read
     * Requirement: FR-033 - Mark messages as read when conversation opened
     */
    private fun markAsRead() {
        viewModelScope.launch {
            try {
                if (conversationId != null) {
                    repository.markConversationAsRead(conversationId, currentUserId)
                }
            } catch (e: Exception) {
                android.util.Log.e("ConversationViewModel", "Error marking as read", e)
                // Don't show error to user - non-critical operation
            }
        }
    }

    /**
     * Mark all unread messages as read
     * This is called when new messages arrive while the conversation is visible
     */
    fun markMessagesAsRead() {
        // Only mark as read for direct messages (not workspaces)
        if (conversationId == null) return

        viewModelScope.launch {
            try {
                // Get all messages that are not from current user and mark them as read
                val unreadMessages = messages.value.filter {
                    !it.isFromMe && it.readAt == null
                }

                for (message in unreadMessages) {
                    repository.markMessageRead(
                        conversationId = conversationId,
                        messageId = message.id,
                        userId = currentUserId,
                        currentUserId = currentUserId
                    )
                }
            } catch (e: Exception) {
                android.util.Log.e("ConversationViewModel", "Error marking messages as read", e)
                // Don't show error to user - non-critical operation
            }
        }
    }

    /**
     * Subscribe to WebSocket real-time message updates
     * Requirement: FR-009 - Real-time message delivery
     */
    private fun subscribeToWebSocketUpdates() {
        viewModelScope.launch {
            try {
                // Repository handles WebSocket subscription
                // Messages flow will update automatically via Room Flow
                android.util.Log.d("ConversationViewModel", "Subscribed to WebSocket updates for $conversationId")
            } catch (e: Exception) {
                android.util.Log.e("ConversationViewModel", "Error subscribing to WebSocket", e)
            }
        }
    }

    /**
     * Helper to check if more messages exist
     */
    fun hasMoreMessages(): Boolean {
        return _hasMoreMessages.value
    }

    /**
     * Clear error message
     */
    fun clearError() {
        _errorMessage.value = null
    }

    /**
     * Check if user is removed from workspace
     * Requirement: FR-062 - Removed member detection and UI enforcement
     *
     * REMOVED: Workspace chat not supported. Always returns false.
     */
    private fun checkRemovedMemberStatus() {
        // Workspace chat not supported - always false
        _isRemovedFromWorkspace.value = false
        android.util.Log.d("ConversationViewModel", "Workspace chat not supported - skipping removed member check")
    }

    /**
     * Load workspace members for mention autocomplete
     *
     * REMOVED: Workspace chat not supported. Returns empty list.
     */
    private fun loadWorkspaceMembers() {
        if (workspaceId == null) return

        android.util.Log.d("ConversationViewModel", "Workspace chat not supported - no members to load")
        _workspaceMembers.value = emptyList()
    }

    /**
     * Check if workspace is active (not archived)
     * Requirement: FR-018c - Inactive workspace handling
     */
    private fun checkWorkspaceActiveStatus() {
        if (workspaceId == null) return

        viewModelScope.launch {
            try {
                val workspace = workspaceRepository.getWorkspaceById(workspaceId)
                _isWorkspaceActive.value = workspace?.let { !it.isArchived } ?: true

                if (workspace?.isArchived == true) {
                    android.util.Log.d("ConversationViewModel", "Workspace $workspaceId is archived")
                }
            } catch (e: Exception) {
                android.util.Log.e("ConversationViewModel", "Error checking workspace active status", e)
                // Assume active on error
                _isWorkspaceActive.value = true
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        // Repository will handle WebSocket unsubscribe
        android.util.Log.d("ConversationViewModel", "ConversationViewModel cleared")
    }
}
