// data/chat/repository/ChatMessageRepository.kt
package com.daylink.app.data.chat.repository

import com.daylink.app.data.chat.dao.ChatMessageDao
import com.daylink.app.data.chat.entity.ChatMessageEntity
import com.daylink.app.data.local.enums.MessageDeliveryStatus
import kotlinx.coroutines.flow.Flow
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Repository for chat message data access operations
 *
 * Provides access to chat messages with pagination and delivery status tracking.
 *
 * ## Feature 096: Android Chat Frontend
 * Real-time messaging with offline-first architecture.
 *
 * ## Responsibilities
 * - Message CRUD operations
 * - Paginated message retrieval (20 messages initial, 50 per page)
 * - Delivery status updates
 * - Message search by sender
 * - Unread count calculation
 * - Offline cache support (T067)
 *
 * ## Query Patterns
 * - Flow-based reactive queries for real-time UI updates
 * - Timestamp-based cursor pagination
 * - Chronological ordering (newest first)
 *
 * ## Offline Cache (T067)
 * - All messages stored in local Room database
 * - Read operations always work offline
 * - Write operations queue when offline (via OutboxMessageDao)
 * - Sync reconciles local and server state
 *
 * ## Performance
 * - Compound indexes for efficient pagination
 * - Batch operations for sync efficiency
 *
 * @see ChatMessageDao
 */
@Singleton
class ChatMessageRepository @Inject constructor(
    private val chatMessageDao: ChatMessageDao
) {
    companion object {
        const val INITIAL_MESSAGE_COUNT = 20
        const val PAGE_SIZE = 50
    }

    /**
     * Get messages for a room (reactive) - T027, T067
     *
     * Returns Flow that emits message list whenever data changes.
     * Sorted chronologically (newest first).
     *
     * ## Offline Cache (T067)
     * - Always reads from local Room database
     * - Works offline without network connection
     * - Reactively updates when new messages arrive from sync
     *
     * @param roomId Room UUID
     * @param limit Maximum number of messages (default: 100)
     * @return Flow of message list (reactive)
     */
    fun getMessages(roomId: String, limit: Int = 100): Flow<List<ChatMessageEntity>> {
        Timber.d("ChatMessageRepository: Getting messages for room $roomId (limit: $limit) - offline cache enabled")
        return chatMessageDao.getMessagesFlow(roomId, limit)
    }

    /**
     * Get initial messages for room - T029, T067
     *
     * Loads first 20 messages for conversation screen.
     * Used when opening a conversation.
     *
     * ## Offline Cache (T067)
     * - Reads from local cache, works offline
     * - Returns cached messages even without network
     *
     * @param roomId Room UUID
     * @return Flow of initial message list
     */
    fun getInitialMessages(roomId: String): Flow<List<ChatMessageEntity>> {
        Timber.d("ChatMessageRepository: Getting initial messages for room $roomId - offline cache enabled")
        return chatMessageDao.getMessagesFlow(roomId, INITIAL_MESSAGE_COUNT)
    }

    /**
     * Load more messages (pagination) - T029, T067
     *
     * Loads next page of messages before the given timestamp.
     * Used for infinite scroll in conversation view.
     *
     * ## Offline Cache (T067)
     * - Pagination works offline from local cache
     * - No network required for scrolling through history
     *
     * @param roomId Room UUID
     * @param beforeTimestamp Cursor timestamp (milliseconds)
     * @param limit Page size (default: 50)
     * @return List of messages (newest first)
     */
    suspend fun loadMessagesBefore(
        roomId: String,
        beforeTimestamp: Long,
        limit: Int = PAGE_SIZE
    ): List<ChatMessageEntity> {
        Timber.d("ChatMessageRepository: Loading messages before $beforeTimestamp (limit: $limit) - offline cache enabled")
        return chatMessageDao.getMessagesBefore(roomId, beforeTimestamp, limit)
    }

    /**
     * Get a single message by ID
     *
     * @param messageId Message UUID
     * @return Message entity or null if not found
     */
    suspend fun getMessageById(messageId: String): ChatMessageEntity? {
        Timber.d("ChatMessageRepository: Getting message by ID $messageId")
        return chatMessageDao.getMessageById(messageId)
    }

    /**
     * Get message by Matrix event ID
     *
     * @param eventId Matrix event identifier
     * @return Message entity or null if not found
     */
    suspend fun getMessageByEventId(eventId: String): ChatMessageEntity? {
        Timber.d("ChatMessageRepository: Getting message by event ID $eventId")
        return chatMessageDao.getMessageByEventId(eventId)
    }

    /**
     * Get latest message in a room
     *
     * Used for room list preview.
     *
     * @param roomId Room UUID
     * @return Latest message or null if room is empty
     */
    suspend fun getLatestMessage(roomId: String): ChatMessageEntity? {
        Timber.d("ChatMessageRepository: Getting latest message for room $roomId")
        return chatMessageDao.getLatestMessage(roomId)
    }

    /**
     * Insert a new message - T027
     *
     * Used when sending messages or receiving from Matrix sync.
     *
     * @param message Message entity to insert
     */
    suspend fun insertMessage(message: ChatMessageEntity) {
        Timber.d("ChatMessageRepository: Inserting message ${message.id}")
        chatMessageDao.insertMessage(message)
    }

    /**
     * Insert multiple messages - T027
     *
     * Used during Matrix sync to batch insert messages.
     *
     * @param messages List of messages to insert
     */
    suspend fun insertMessages(messages: List<ChatMessageEntity>) {
        Timber.d("ChatMessageRepository: Inserting ${messages.size} messages")
        chatMessageDao.insertMessages(messages)
    }

    /**
     * Update message - T027
     *
     * Used for delivery status updates.
     *
     * @param message Message entity to update
     */
    suspend fun updateMessage(message: ChatMessageEntity) {
        Timber.d("ChatMessageRepository: Updating message ${message.id}")
        chatMessageDao.updateMessage(message)
    }

    /**
     * Update delivery status - T030
     *
     * Updates delivery status for sent messages.
     * Used in optimistic update flow.
     *
     * @param messageId Message UUID
     * @param status New delivery status
     */
    suspend fun updateDeliveryStatus(
        messageId: String,
        status: MessageDeliveryStatus
    ) {
        Timber.d("ChatMessageRepository: Updating delivery status for message $messageId to $status")
        chatMessageDao.updateDeliveryStatus(
            messageId = messageId,
            status = status,
            updatedAt = System.currentTimeMillis()
        )
    }

    /**
     * Get messages by delivery status
     *
     * Used to find failed messages for retry.
     *
     * @param roomId Room UUID
     * @param status Delivery status to filter by
     * @return List of messages with matching status
     */
    suspend fun getMessagesByStatus(
        roomId: String,
        status: MessageDeliveryStatus
    ): List<ChatMessageEntity> {
        Timber.d("ChatMessageRepository: Getting messages by status $status for room $roomId")
        return chatMessageDao.getMessagesByStatus(roomId, status)
    }

    /**
     * Get unread count for a room - T044
     *
     * Counts messages newer than last read timestamp.
     * Joins with UnreadStatusEntity.
     *
     * @param roomId Room UUID
     * @return Number of unread messages
     */
    suspend fun getUnreadCount(roomId: String): Int {
        Timber.d("ChatMessageRepository: Getting unread count for room $roomId")
        return chatMessageDao.getUnreadCount(roomId)
    }

    /**
     * Get message count for a room
     *
     * @param roomId Room UUID
     * @return Total number of messages
     */
    suspend fun getMessageCount(roomId: String): Int {
        Timber.d("ChatMessageRepository: Getting message count for room $roomId")
        return chatMessageDao.getMessageCount(roomId)
    }

    /**
     * Delete a message
     *
     * @param messageId Message UUID to delete
     */
    suspend fun deleteMessage(messageId: String) {
        Timber.d("ChatMessageRepository: Deleting message $messageId")
        chatMessageDao.deleteMessage(messageId)
    }

    /**
     * Delete all messages in a room
     *
     * @param roomId Room UUID
     */
    suspend fun deleteMessagesByRoom(roomId: String) {
        Timber.d("ChatMessageRepository: Deleting all messages for room $roomId")
        chatMessageDao.deleteMessagesByRoom(roomId)
    }
}
