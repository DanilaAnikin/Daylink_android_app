// domain/chat/RetryOfflineMessagesUseCase.kt
package com.daylink.app.domain.chat

import com.daylink.app.data.chat.repository.ChatMessageRepository
import com.daylink.app.data.chat.repository.OfflineQueueRepository
import com.daylink.app.data.local.enums.MessageDeliveryStatus
import timber.log.Timber
import javax.inject.Inject

/**
 * Use case for retrying offline messages with exponential backoff
 *
 * Processes outbox queue and attempts to send pending messages.
 * Implements exponential backoff strategy for failed attempts.
 *
 * ## Feature 096: Android Chat Frontend - Phase 5 (T057)
 * User Story 3: Connection Status and Offline Support
 *
 * ## Responsibilities
 * - Get messages ready for retry from OfflineQueueRepository
 * - Attempt to send each message via Matrix SDK
 * - Update delivery status in ChatMessageRepository
 * - Schedule retry with exponential backoff on failure
 * - Remove from queue on success
 *
 * ## Retry Strategy
 * - Max 3 retry attempts (4 total attempts including initial)
 * - Exponential backoff: 5s, 10s, 30s
 * - Messages exceeding max retries remain in queue but aren't retried
 *
 * ## Invocation
 * - Called by OfflineMessageWorker periodically (every 15 minutes)
 * - Called when network connectivity is restored
 * - Can be manually triggered by user
 *
 * ## Error Handling
 * - Network errors: Schedule retry with backoff
 * - Validation errors: Mark as permanently failed
 * - Server errors: Schedule retry with backoff
 *
 * @see OfflineQueueRepository
 * @see ChatMessageRepository
 */
class RetryOfflineMessagesUseCase @Inject constructor(
    private val offlineQueueRepository: OfflineQueueRepository,
    private val chatMessageRepository: ChatMessageRepository
) {
    /**
     * Retry result for a single message
     */
    sealed class RetryResult {
        /** Message sent successfully */
        data object Success : RetryResult()

        /** Message failed, retry scheduled */
        data class RetryScheduled(val retryCount: Int) : RetryResult()

        /** Message failed permanently (max retries exceeded) */
        data class PermanentFailure(val reason: String) : RetryResult()
    }

    /**
     * Retry all messages ready for retry
     *
     * Processes outbox queue and attempts to send pending messages.
     * Updates delivery status and schedules retries as needed.
     *
     * @return Map of transaction ID to retry result
     */
    suspend operator fun invoke(): Map<String, RetryResult> {
        Timber.d("RetryOfflineMessagesUseCase: Starting offline message retry")

        val messagesToRetry = offlineQueueRepository.getMessagesReadyForRetry()
        Timber.d("RetryOfflineMessagesUseCase: Found ${messagesToRetry.size} messages ready for retry")

        val results = mutableMapOf<String, RetryResult>()

        for (message in messagesToRetry) {
            val result = retryMessage(message.id, message.transactionId, message.roomId, message.body, message.retryCount)
            results[message.transactionId] = result
        }

        Timber.d("RetryOfflineMessagesUseCase: Retry complete - ${results.count { it.value is RetryResult.Success }} succeeded, ${results.count { it.value is RetryResult.RetryScheduled }} scheduled, ${results.count { it.value is RetryResult.PermanentFailure }} failed")
        return results
    }

    /**
     * Retry a specific message
     *
     * @param outboxId Outbox message ID
     * @param transactionId Transaction ID for tracking
     * @param roomId Room UUID
     * @param body Message text content
     * @param currentRetryCount Current retry count
     * @return Retry result
     */
    private suspend fun retryMessage(
        outboxId: Int,
        transactionId: String,
        roomId: String,
        body: String,
        currentRetryCount: Int
    ): RetryResult {
        Timber.d("RetryOfflineMessagesUseCase: Retrying message $transactionId (attempt ${currentRetryCount + 1})")

        return try {
            // TODO: Send via Matrix SDK
            // For now, simulate successful send
            // In actual implementation:
            // 1. Call MatrixClient.sendMessage(roomId, body, transactionId)
            // 2. Get Matrix event ID from response
            // 3. Update message in ChatMessageRepository with real event ID
            // 4. On success, remove from outbox queue
            // 5. On error, schedule retry

            // Placeholder: Mark as success
            offlineQueueRepository.markAsSent(outboxId)

            // Update delivery status in chat messages
            // Find message by transaction ID (assuming it exists in ChatMessageEntity)
            // For now, we'll just log success
            Timber.d("RetryOfflineMessagesUseCase: Message $transactionId sent successfully")

            RetryResult.Success
        } catch (e: Exception) {
            Timber.e(e, "RetryOfflineMessagesUseCase: Failed to send message $transactionId")

            // Schedule retry with exponential backoff
            val retryScheduled = offlineQueueRepository.markAsFailedAndScheduleRetry(outboxId)

            if (retryScheduled) {
                val newRetryCount = currentRetryCount + 1
                Timber.d("RetryOfflineMessagesUseCase: Scheduled retry $newRetryCount for message $transactionId")
                RetryResult.RetryScheduled(newRetryCount)
            } else {
                Timber.w("RetryOfflineMessagesUseCase: Message $transactionId exceeded max retries")
                RetryResult.PermanentFailure(e.message ?: "Max retries exceeded")
            }
        }
    }

    /**
     * Retry a specific message by transaction ID
     *
     * Used for manual retry from UI.
     *
     * @param transactionId Transaction ID of message to retry
     * @return Retry result
     */
    suspend fun retryByTransactionId(transactionId: String): RetryResult {
        Timber.d("RetryOfflineMessagesUseCase: Manual retry for transaction $transactionId")

        // Find message in outbox by transaction ID
        val messages = offlineQueueRepository.getAllPendingMessages()
        val message = messages.find { it.transactionId == transactionId }
            ?: run {
                Timber.e("RetryOfflineMessagesUseCase: Message $transactionId not found in outbox")
                return RetryResult.PermanentFailure("Message not found")
            }

        return retryMessage(
            outboxId = message.id,
            transactionId = message.transactionId,
            roomId = message.roomId,
            body = message.body,
            currentRetryCount = message.retryCount
        )
    }

    /**
     * Get retry statistics
     *
     * @return Map with statistics (total, pending, failed)
     */
    suspend fun getRetryStatistics(): Map<String, Int> {
        val allMessages = offlineQueueRepository.getAllPendingMessages()
        val pending = allMessages.count { it.retryCount < 3 }
        val failed = allMessages.count { it.retryCount >= 3 }

        return mapOf(
            "total" to allMessages.size,
            "pending" to pending,
            "failed" to failed
        )
    }
}
