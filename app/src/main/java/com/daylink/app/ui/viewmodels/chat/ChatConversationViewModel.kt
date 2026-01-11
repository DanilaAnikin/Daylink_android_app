// ui/viewmodels/chat/ChatConversationViewModel.kt
package com.daylink.app.ui.viewmodels.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.daylink.app.data.chat.entity.ChatMessageEntity
import com.daylink.app.data.chat.entity.ChatRoomEntity
import com.daylink.app.data.chat.repository.ChatMessageRepository
import com.daylink.app.data.chat.repository.ChatRoomRepository
import com.daylink.app.domain.chat.LoadMessagesUseCase
import com.daylink.app.domain.chat.SendMessageUseCase
import com.google.firebase.crashlytics.FirebaseCrashlytics
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

/**
 * ViewModel for chat conversation screen
 *
 * Manages message list state with pagination, grouping, and sending.
 *
 * ## Feature 096: Android Chat Frontend
 * Real-time messaging with offline-first architecture.
 *
 * ## State Management
 * - Reactive message list with chronological ordering
 * - Message grouping logic (T041)
 * - Pagination state (T040)
 * - Send message state
 * - Room metadata
 *
 * ## Features
 * - T033: Message StateFlow with pagination
 * - T041: Message grouping (same sender within 60s)
 * - T042: Auto-scroll detection
 * - T044: Unread count updates
 *
 * ## Message Grouping (T041)
 * Messages from the same sender within 60 seconds are grouped:
 * - TOP: First message in group
 * - MIDDLE: Middle messages in group
 * - BOTTOM: Last message in group
 * - SINGLE: Standalone message (not grouped)
 *
 * @see LoadMessagesUseCase
 * @see SendMessageUseCase
 * @see ChatMessageRepository
 * @see ChatRoomRepository
 */
@HiltViewModel
class ChatConversationViewModel @Inject constructor(
    private val loadMessagesUseCase: LoadMessagesUseCase,
    private val sendMessageUseCase: SendMessageUseCase,
    private val chatMessageRepository: ChatMessageRepository,
    private val chatRoomRepository: ChatRoomRepository,
    private val matrixSyncManager: com.daylink.app.sync.MatrixSyncManager
) : ViewModel() {

    companion object {
        private const val GROUP_TIME_THRESHOLD_MS = 60_000L // 60 seconds
    }

    /**
     * Message grouping position
     */
    enum class MessageGroupPosition {
        TOP,      // First message in group
        MIDDLE,   // Middle message in group
        BOTTOM,   // Last message in group
        SINGLE    // Standalone message (not grouped)
    }

    /**
     * Message with grouping metadata
     */
    data class GroupedMessage(
        val message: ChatMessageEntity,
        val groupPosition: MessageGroupPosition
    )

    // State flows
    private val _messages = MutableStateFlow<List<GroupedMessage>>(emptyList())
    val messages: StateFlow<List<GroupedMessage>> = _messages.asStateFlow()

    private val _room = MutableStateFlow<ChatRoomEntity?>(null)
    val room: StateFlow<ChatRoomEntity?> = _room.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _isSendingMessage = MutableStateFlow(false)
    val isSendingMessage: StateFlow<Boolean> = _isSendingMessage.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _hasMoreMessages = MutableStateFlow(true)
    val hasMoreMessages: StateFlow<Boolean> = _hasMoreMessages.asStateFlow()

    private val _currentRoomId = MutableStateFlow<String?>(null)
    val currentRoomId: StateFlow<String?> = _currentRoomId.asStateFlow()

    // Connection state from MatrixSyncManager (T064)
    val connectionState: StateFlow<com.daylink.app.sync.MatrixSyncManager.ConnectionState> = matrixSyncManager.connectionState

    /**
     * Load conversation for a room (T033)
     *
     * Loads initial 20 messages and starts observing for real-time updates.
     *
     * @param roomId Room UUID
     */
    fun loadConversation(roomId: String) {
        Timber.d("ChatConversationViewModel: Loading conversation for room $roomId")

        _currentRoomId.value = roomId
        _isLoading.value = true
        _errorMessage.value = null

        viewModelScope.launch {
            try {
                // Load room metadata
                val roomEntity = chatRoomRepository.getRoomById(roomId)
                _room.value = roomEntity

                // Load initial messages with grouping (T033, T041)
                loadMessagesUseCase.loadInitial(roomId)
                    .map { messageList -> applyMessageGrouping(messageList) }
                    .catch { error ->
                        Timber.e(error, "ChatConversationViewModel: Error loading messages")
                        FirebaseCrashlytics.getInstance().log("ChatConversationViewModel: Error loading messages for room $roomId")
                        FirebaseCrashlytics.getInstance().recordException(error)
                        _errorMessage.value = error.message ?: "Failed to load messages"
                        _isLoading.value = false
                    }
                    .collect { groupedMessages ->
                        Timber.d("ChatConversationViewModel: Received ${groupedMessages.size} messages")
                        _messages.value = groupedMessages
                        _isLoading.value = false

                        // Check if there are more messages
                        val totalCount = chatMessageRepository.getMessageCount(roomId)
                        _hasMoreMessages.value = groupedMessages.size < totalCount
                    }
            } catch (e: Exception) {
                Timber.e(e, "ChatConversationViewModel: Failed to load conversation")
                FirebaseCrashlytics.getInstance().log("ChatConversationViewModel: Exception loading conversation for room $roomId")
                FirebaseCrashlytics.getInstance().recordException(e)
                _errorMessage.value = e.message ?: "Failed to load conversation"
                _isLoading.value = false
            }
        }
    }

    /**
     * Load more messages (pagination) - T033, T040
     *
     * Loads next page of messages before the oldest loaded message.
     *
     * @return true if more messages were loaded, false if no more messages
     */
    suspend fun loadMoreMessages(): Boolean {
        val oldestMessage = _messages.value.lastOrNull()?.message
        if (oldestMessage == null || !_hasMoreMessages.value) {
            Timber.d("ChatConversationViewModel: No more messages to load")
            return false
        }

        val roomId = _currentRoomId.value ?: return false

        return try {
            Timber.d("ChatConversationViewModel: Loading more messages before ${oldestMessage.timestamp}")

            val olderMessages = loadMessagesUseCase.loadMore(roomId, oldestMessage.timestamp)

            if (olderMessages.isEmpty()) {
                _hasMoreMessages.value = false
                return false
            }

            // Combine with existing messages and re-apply grouping
            val allMessages = _messages.value.map { it.message } + olderMessages
            _messages.value = applyMessageGrouping(allMessages)

            // Check if there are even more messages
            val totalCount = chatMessageRepository.getMessageCount(roomId)
            _hasMoreMessages.value = allMessages.size < totalCount

            true
        } catch (e: Exception) {
            Timber.e(e, "ChatConversationViewModel: Failed to load more messages")
            FirebaseCrashlytics.getInstance().log("ChatConversationViewModel: Exception loading more messages for room $roomId")
            FirebaseCrashlytics.getInstance().recordException(e)
            _errorMessage.value = e.message ?: "Failed to load more messages"
            false
        }
    }

    /**
     * Send a text message (T030)
     *
     * Sends message with optimistic update.
     *
     * @param body Message text content
     * @param senderMatrixId Sender's Matrix user ID
     * @param senderDisplayName Sender's display name
     * @param senderAvatarUrl Sender's avatar URL (optional)
     */
    fun sendMessage(
        body: String,
        senderMatrixId: String,
        senderDisplayName: String,
        senderAvatarUrl: String? = null
    ) {
        val roomId = _currentRoomId.value
        if (roomId == null) {
            Timber.e("ChatConversationViewModel: Cannot send message - no room loaded")
            return
        }

        if (body.isBlank()) {
            Timber.w("ChatConversationViewModel: Cannot send empty message")
            return
        }

        Timber.d("ChatConversationViewModel: Sending message")

        _isSendingMessage.value = true
        _errorMessage.value = null

        viewModelScope.launch {
            try {
                val result = sendMessageUseCase(
                    roomId = roomId,
                    body = body,
                    senderMatrixId = senderMatrixId,
                    senderDisplayName = senderDisplayName,
                    senderAvatarUrl = senderAvatarUrl
                )

                result.fold(
                    onSuccess = { messageId ->
                        Timber.d("ChatConversationViewModel: Message sent: $messageId")
                        // Message automatically appears via Flow updates (optimistic update)
                    },
                    onFailure = { error ->
                        Timber.e(error, "ChatConversationViewModel: Failed to send message")
                        FirebaseCrashlytics.getInstance().log("ChatConversationViewModel: Failed to send message to room $roomId")
                        FirebaseCrashlytics.getInstance().recordException(error)
                        _errorMessage.value = error.message ?: "Failed to send message"
                    }
                )
            } finally {
                _isSendingMessage.value = false
            }
        }
    }

    /**
     * Apply message grouping logic (T041)
     *
     * Groups messages from same sender within 60 seconds.
     * Assigns group position (TOP, MIDDLE, BOTTOM, SINGLE) to each message.
     *
     * Algorithm:
     * 1. Sort messages chronologically (newest first)
     * 2. For each message, compare with previous message
     * 3. If same sender and within 60s threshold, group together
     * 4. Assign position based on message's location in group
     *
     * @param messages List of messages to group
     * @return List of messages with grouping metadata
     */
    private fun applyMessageGrouping(messages: List<ChatMessageEntity>): List<GroupedMessage> {
        if (messages.isEmpty()) return emptyList()

        // Messages are already sorted newest first (DESC) from database
        val grouped = mutableListOf<GroupedMessage>()

        for (i in messages.indices) {
            val current = messages[i]
            val previous = messages.getOrNull(i - 1)
            val next = messages.getOrNull(i + 1)

            val isGroupedWithPrevious = previous != null &&
                    current.senderMatrixId == previous.senderMatrixId &&
                    (previous.timestamp - current.timestamp) <= GROUP_TIME_THRESHOLD_MS

            val isGroupedWithNext = next != null &&
                    current.senderMatrixId == next.senderMatrixId &&
                    (current.timestamp - next.timestamp) <= GROUP_TIME_THRESHOLD_MS

            val position = when {
                !isGroupedWithPrevious && !isGroupedWithNext -> MessageGroupPosition.SINGLE
                !isGroupedWithPrevious && isGroupedWithNext -> MessageGroupPosition.TOP
                isGroupedWithPrevious && isGroupedWithNext -> MessageGroupPosition.MIDDLE
                isGroupedWithPrevious && !isGroupedWithNext -> MessageGroupPosition.BOTTOM
                else -> MessageGroupPosition.SINGLE
            }

            grouped.add(GroupedMessage(current, position))
        }

        return grouped
    }

    /**
     * Mark room as read (T044)
     *
     * Updates read receipt and resets unread count.
     */
    fun markAsRead() {
        val roomId = _currentRoomId.value ?: return
        val latestMessage = _messages.value.firstOrNull()?.message ?: return

        viewModelScope.launch {
            try {
                chatRoomRepository.markRoomAsRead(
                    roomId = roomId,
                    lastReadMessageId = latestMessage.id,
                    lastReadTimestamp = latestMessage.timestamp
                )
                Timber.d("ChatConversationViewModel: Marked room $roomId as read")
            } catch (e: Exception) {
                Timber.e(e, "ChatConversationViewModel: Failed to mark room as read")
                FirebaseCrashlytics.getInstance().log("ChatConversationViewModel: Exception marking room $roomId as read")
                FirebaseCrashlytics.getInstance().recordException(e)
            }
        }
    }

    /**
     * Retry sending a failed message (T066)
     *
     * Attempts to resend a message that previously failed.
     *
     * @param messageId Message UUID to retry
     */
    fun retryMessage(messageId: String) {
        Timber.d("ChatConversationViewModel: Retrying message $messageId")

        viewModelScope.launch {
            try {
                val result = sendMessageUseCase.retry(messageId)

                result.fold(
                    onSuccess = {
                        Timber.d("ChatConversationViewModel: Message retry successful")
                    },
                    onFailure = { error ->
                        Timber.e(error, "ChatConversationViewModel: Message retry failed")
                        FirebaseCrashlytics.getInstance().log("ChatConversationViewModel: Failed to retry message $messageId")
                        FirebaseCrashlytics.getInstance().recordException(error)
                        _errorMessage.value = error.message ?: "Failed to retry message"
                    }
                )
            } catch (e: Exception) {
                Timber.e(e, "ChatConversationViewModel: Exception retrying message")
                FirebaseCrashlytics.getInstance().log("ChatConversationViewModel: Exception retrying message $messageId")
                FirebaseCrashlytics.getInstance().recordException(e)
                _errorMessage.value = e.message ?: "Failed to retry message"
            }
        }
    }

    /**
     * Clear error message
     */
    fun clearError() {
        _errorMessage.value = null
    }

    override fun onCleared() {
        super.onCleared()
        Timber.d("ChatConversationViewModel: Cleared")
    }
}
