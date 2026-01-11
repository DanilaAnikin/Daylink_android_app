// domain/chat/LoadMessagesUseCase.kt
package com.daylink.app.domain.chat

import com.daylink.app.data.chat.entity.ChatMessageEntity
import com.daylink.app.data.chat.repository.ChatMessageRepository
import kotlinx.coroutines.flow.Flow
import timber.log.Timber
import javax.inject.Inject

/**
 * Use case for loading chat messages with pagination
 *
 * Handles initial message load (20 messages) and pagination (50 per page).
 *
 * ## Feature 096: Android Chat Frontend
 * Real-time messaging with offline-first architecture.
 *
 * ## Responsibilities
 * - Load initial 20 messages for conversation
 * - Load additional pages (50 messages per page)
 * - Cursor-based pagination using timestamps
 *
 * ## Pagination Strategy
 * - Initial load: 20 most recent messages
 * - Subsequent loads: 50 messages before cursor timestamp
 * - Chronological ordering (newest first)
 *
 * ## Usage
 * ```kotlin
 * // Initial load
 * loadMessagesUseCase.loadInitial(roomId).collect { messages ->
 *     // Display initial messages
 * }
 *
 * // Load more (pagination)
 * val olderMessages = loadMessagesUseCase.loadMore(roomId, oldestTimestamp)
 * ```
 *
 * @see ChatMessageRepository
 */
class LoadMessagesUseCase @Inject constructor(
    private val chatMessageRepository: ChatMessageRepository
) {
    /**
     * Load initial messages for a room
     *
     * Loads 20 most recent messages for conversation screen.
     * Returns reactive Flow that updates when new messages arrive.
     *
     * @param roomId Room UUID
     * @return Flow of message list (reactive, newest first)
     */
    fun loadInitial(roomId: String): Flow<List<ChatMessageEntity>> {
        Timber.d("LoadMessagesUseCase: Loading initial messages for room $roomId")
        return chatMessageRepository.getInitialMessages(roomId)
    }

    /**
     * Load more messages (pagination)
     *
     * Loads next page of messages before the given timestamp.
     * Used for infinite scroll in conversation view.
     *
     * @param roomId Room UUID
     * @param beforeTimestamp Cursor timestamp (milliseconds) - load messages before this
     * @return List of messages (newest first, up to 50 messages)
     */
    suspend fun loadMore(
        roomId: String,
        beforeTimestamp: Long
    ): List<ChatMessageEntity> {
        Timber.d("LoadMessagesUseCase: Loading more messages for room $roomId before $beforeTimestamp")
        return chatMessageRepository.loadMessagesBefore(roomId, beforeTimestamp)
    }

    /**
     * Get message count for a room
     *
     * Used to determine if pagination is needed.
     *
     * @param roomId Room UUID
     * @return Total number of messages
     */
    suspend fun getMessageCount(roomId: String): Int {
        Timber.d("LoadMessagesUseCase: Getting message count for room $roomId")
        return chatMessageRepository.getMessageCount(roomId)
    }
}
