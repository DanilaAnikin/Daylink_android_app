// data/chat/repository/OfflineQueueRepository.kt
package com.daylink.app.data.chat.repository

import com.daylink.app.data.chat.dao.OutboxMessageDao
import com.daylink.app.data.chat.entity.OutboxMessageEntity
import kotlinx.coroutines.flow.Flow
import timber.log.Timber
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Repository for offline message queue operations
 *
 * Manages OutboxMessageEntity with retry logic and exponential backoff.
 *
 * ## Feature 096: Android Chat Frontend - Phase 5 (T056)
 * User Story 3: Connection Status and Offline Support
 *
 * ## Responsibilities
 * - Queue messages when offline
 * - Retry failed messages with exponential backoff
 * - Track retry attempts (max 3 attempts)
 * - Calculate next retry timestamp
 * - Clean up after successful send
 *
 * ## Retry Strategy
 * - Attempt 1: Immediate
 * - Attempt 2: +5s
 * - Attempt 3: +10s
 * - Attempt 4 (final): +30s
 * - Max 3 retries (4 total attempts)
 *
 * ## Exponential Backoff
 * - Retry 1: 5 seconds
 * - Retry 2: 10 seconds
 * - Retry 3: 30 seconds
 *
 * @see OutboxMessageDao
 * @see OutboxMessageEntity
 */
@Singleton
class OfflineQueueRepository @Inject constructor(
    private val outboxMessageDao: OutboxMessageDao
) {
    companion object {
        private const val MAX_RETRY_COUNT = 3
        private const val RETRY_BACKOFF_1 = 5_000L   // 5 seconds
        private const val RETRY_BACKOFF_2 = 10_000L  // 10 seconds
        private const val RETRY_BACKOFF_3 = 30_000L  // 30 seconds
    }

    /**
     * Queue a message for offline sending
     *
     * Creates OutboxMessageEntity with transaction ID for idempotency.
     * Message will be picked up by OfflineMessageWorker.
     *
     * @param roomId Room UUID
     * @param body Message text content
     * @return Transaction ID for tracking
     */
    suspend fun queueMessage(roomId: String, body: String): String {
        val transactionId = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()

        val outboxMessage = OutboxMessageEntity(
            roomId = roomId,
            body = body,
            transactionId = transactionId,
            retryCount = 0,
            createdAt = now,
            nextRetryAt = null // Immediate first attempt
        )

        outboxMessageDao.insertMessage(outboxMessage)
        Timber.d("OfflineQueueRepository: Queued message $transactionId for room $roomId")

        return transactionId
    }

    /**
     * Get pending messages for a room (reactive)
     *
     * Returns Flow that emits message list whenever data changes.
     *
     * @param roomId Room UUID
     * @return Flow of pending messages in FIFO order
     */
    fun getPendingMessages(roomId: String): Flow<List<OutboxMessageEntity>> {
        return outboxMessageDao.getPendingMessagesFlow(roomId)
    }

    /**
     * Get all pending messages across all rooms
     *
     * Used by OfflineMessageWorker to process queue.
     *
     * @return List of all pending messages in FIFO order
     */
    suspend fun getAllPendingMessages(): List<OutboxMessageEntity> {
        return outboxMessageDao.getAllPendingMessages()
    }

    /**
     * Get messages ready for retry
     *
     * Returns messages that:
     * - Have not exceeded max retry count
     * - Have reached their retry timestamp
     *
     * @return List of messages ready to retry
     */
    suspend fun getMessagesReadyForRetry(): List<OutboxMessageEntity> {
        val now = System.currentTimeMillis()
        return outboxMessageDao.getMessagesReadyForRetry(now)
    }

    /**
     * Mark message as sent successfully
     *
     * Removes message from outbox queue.
     *
     * @param messageId Outbox message ID
     */
    suspend fun markAsSent(messageId: Int) {
        outboxMessageDao.deleteMessage(messageId)
        Timber.d("OfflineQueueRepository: Marked message $messageId as sent")
    }

    /**
     * Mark message as failed and schedule retry
     *
     * Implements exponential backoff:
     * - Retry 1: +5s
     * - Retry 2: +10s
     * - Retry 3: +30s
     *
     * If max retries exceeded, message remains in queue but won't be retried.
     *
     * @param messageId Outbox message ID
     * @return true if retry scheduled, false if max retries exceeded
     */
    suspend fun markAsFailedAndScheduleRetry(messageId: Int): Boolean {
        val message = outboxMessageDao.getMessageById(messageId)
            ?: run {
                Timber.e("OfflineQueueRepository: Message $messageId not found")
                return false
            }

        val newRetryCount = message.retryCount + 1

        if (newRetryCount > MAX_RETRY_COUNT) {
            Timber.w("OfflineQueueRepository: Message $messageId exceeded max retries ($MAX_RETRY_COUNT)")
            return false
        }

        val backoffDelay = when (newRetryCount) {
            1 -> RETRY_BACKOFF_1
            2 -> RETRY_BACKOFF_2
            3 -> RETRY_BACKOFF_3
            else -> RETRY_BACKOFF_3 // Fallback
        }

        val nextRetryAt = System.currentTimeMillis() + backoffDelay

        outboxMessageDao.incrementRetryCount(
            id = messageId,
            newRetryCount = newRetryCount,
            nextRetryAt = nextRetryAt
        )

        Timber.d("OfflineQueueRepository: Scheduled retry $newRetryCount/$MAX_RETRY_COUNT for message $messageId in ${backoffDelay / 1000}s")
        return true
    }

    /**
     * Get failed messages for a room
     *
     * Returns messages that have exceeded max retry count.
     *
     * @param roomId Room UUID
     * @return List of permanently failed messages
     */
    suspend fun getFailedMessages(roomId: String): List<OutboxMessageEntity> {
        return outboxMessageDao.getFailedMessages(roomId)
    }

    /**
     * Get pending message count for a room
     *
     * @param roomId Room UUID
     * @return Number of queued messages
     */
    suspend fun getPendingMessageCount(roomId: String): Int {
        return outboxMessageDao.getPendingMessageCount(roomId)
    }

    /**
     * Delete a failed message
     *
     * Removes message from outbox queue after user acknowledges failure.
     *
     * @param messageId Outbox message ID
     */
    suspend fun deleteFailedMessage(messageId: Int) {
        outboxMessageDao.deleteMessage(messageId)
        Timber.d("OfflineQueueRepository: Deleted failed message $messageId")
    }

    /**
     * Clear all failed messages for a room
     *
     * @param roomId Room UUID
     */
    suspend fun clearFailedMessages(roomId: String) {
        outboxMessageDao.deleteFailedMessages(roomId)
        Timber.d("OfflineQueueRepository: Cleared failed messages for room $roomId")
    }

    /**
     * Clear all messages for a room
     *
     * Used when room is deleted.
     *
     * @param roomId Room UUID
     */
    suspend fun clearRoom(roomId: String) {
        outboxMessageDao.deleteMessagesByRoom(roomId)
        Timber.d("OfflineQueueRepository: Cleared outbox for room $roomId")
    }
}
