// domain/chat/SendMessageUseCase.kt
package com.daylink.app.domain.chat

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.daylink.app.data.chat.entity.ChatMessageEntity
import com.daylink.app.data.chat.repository.ChatMessageRepository
import com.daylink.app.data.chat.repository.ChatRoomRepository
import com.daylink.app.data.chat.repository.OfflineQueueRepository
import com.daylink.app.data.local.enums.MessageDeliveryStatus
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.util.UUID
import javax.inject.Inject

/**
 * Use case for sending chat messages with optimistic updates
 *
 * Handles message sending with optimistic UI updates and delivery status tracking.
 *
 * ## Feature 096: Android Chat Frontend
 * Real-time messaging with offline-first architecture.
 *
 * ## Responsibilities
 * - Create new message entity with PENDING status
 * - Insert message to local database (optimistic update)
 * - Detect offline state and queue messages (T061)
 * - Send message via Matrix SDK when online
 * - Update delivery status (DELIVERED or FAILED)
 * - Update room's last activity
 *
 * ## Optimistic Update Flow
 * 1. Create message entity with PENDING status
 * 2. Insert to local DB (appears in UI immediately)
 * 3. Check network connectivity (T061)
 * 4a. If online: Send via Matrix SDK
 * 4b. If offline: Queue in OutboxMessageDao for later retry
 * 5. Update status to DELIVERED on success or FAILED on error
 * 6. Update room's lastActivity and lastMessagePreview
 *
 * ## Offline Support (T061)
 * - Detects network availability using ConnectivityManager
 * - Queues messages in OutboxMessageDao when offline
 * - OfflineMessageWorker retries queued messages when online
 *
 * ## Error Handling
 * - Network errors: Queue for retry
 * - Validation errors: Don't insert, return error immediately
 *
 * ## Usage
 * ```kotlin
 * val result = sendMessageUseCase(
 *     roomId = roomId,
 *     body = "Hello world",
 *     senderMatrixId = "@user:daylink.local",
 *     senderDisplayName = "User Name"
 * )
 * ```
 *
 * @see ChatMessageRepository
 * @see ChatRoomRepository
 * @see OfflineQueueRepository
 * @see com.daylink.app.data.chat.remote.MatrixClient
 */
class SendMessageUseCase @Inject constructor(
    @ApplicationContext private val context: Context,
    private val chatMessageRepository: ChatMessageRepository,
    private val chatRoomRepository: ChatRoomRepository,
    private val offlineQueueRepository: OfflineQueueRepository,
    private val matrixClient: com.daylink.app.data.chat.remote.MatrixClient
) {
    companion object {
        private const val MAX_MESSAGE_LENGTH = 10_000 // SC-012
    }

    /**
     * Check if device has network connectivity (T061)
     */
    private fun isNetworkAvailable(): Boolean {
        val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = connectivityManager.activeNetwork ?: return false
        val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    /**
     * Send a text message
     *
     * Creates message with optimistic update, sends via Matrix, updates status.
     * Queues message for offline retry if network is unavailable (T061).
     *
     * @param roomId Room UUID
     * @param body Message text content
     * @param senderMatrixId Sender's Matrix user ID (e.g., "@user:daylink.local")
     * @param senderDisplayName Sender's display name
     * @param senderAvatarUrl Sender's avatar URL (optional)
     * @return Result with message ID on success, error on failure
     */
    suspend operator fun invoke(
        roomId: String,
        body: String,
        senderMatrixId: String,
        senderDisplayName: String,
        senderAvatarUrl: String? = null
    ): Result<String> {
        return try {
            // Validate message
            if (body.isBlank()) {
                return Result.failure(IllegalArgumentException("Message body cannot be empty"))
            }
            if (body.length > MAX_MESSAGE_LENGTH) {
                return Result.failure(IllegalArgumentException("Message exceeds maximum length of $MAX_MESSAGE_LENGTH characters"))
            }

            Timber.d("SendMessageUseCase: Sending message to room $roomId")

            val messageId = UUID.randomUUID().toString()
            val now = System.currentTimeMillis()

            // Create message entity with PENDING status (optimistic update)
            val message = ChatMessageEntity(
                id = messageId,
                matrixEventId = "local_$messageId", // Temporary event ID, will be replaced after Matrix send
                roomId = roomId,
                senderMatrixId = senderMatrixId,
                senderDisplayName = senderDisplayName,
                senderAvatarUrl = senderAvatarUrl,
                body = body,
                formattedBody = null,
                timestamp = now,
                deliveryStatus = MessageDeliveryStatus.PENDING,
                isFromMe = true,
                createdAt = now,
                updatedAt = now
            )

            // Insert to database (optimistic update - appears in UI immediately)
            chatMessageRepository.insertMessage(message)

            // Update room's last activity
            chatRoomRepository.updateLastActivity(
                roomId = roomId,
                lastActivity = now,
                preview = body.take(100)
            )

            // T061: Check network connectivity
            if (!isNetworkAvailable()) {
                Timber.w("SendMessageUseCase: No network connection - queueing message for offline retry")

                // Queue message for offline retry
                offlineQueueRepository.queueMessage(roomId, body)

                // Keep message in PENDING state (will be retried by OfflineMessageWorker)
                return Result.success(messageId)
            }

            // Send via Matrix SDK (run on IO dispatcher for network operations)
            try {
                // Get room entity to retrieve Matrix room ID
                val room = chatRoomRepository.getRoomById(roomId)
                if (room == null) {
                    Timber.e("SendMessageUseCase: Room not found: $roomId")
                    chatMessageRepository.updateDeliveryStatus(
                        messageId = messageId,
                        status = MessageDeliveryStatus.FAILED
                    )
                    return Result.failure(Exception("Room not found"))
                }

                val matrixRoomId = room.matrixRoomId
                Timber.d("SendMessageUseCase: Sending message to Matrix room: $matrixRoomId")

                // Call Matrix SDK to send message (run on IO dispatcher)
                val sendResult = withContext(Dispatchers.IO) {
                    matrixClient.sendMessage(
                        roomId = matrixRoomId,
                        body = body,
                        formattedBody = null
                    )
                }

                if (sendResult.isSuccess) {
                    // Get Matrix event ID from response
                    val matrixEventId = sendResult.getOrThrow()
                    Timber.i("SendMessageUseCase: Message sent to Matrix successfully: $matrixEventId")

                    // Update message with real Matrix event ID and DELIVERED status
                    val updatedMessage = message.copy(
                        matrixEventId = matrixEventId,
                        deliveryStatus = MessageDeliveryStatus.DELIVERED,
                        updatedAt = System.currentTimeMillis()
                    )
                    chatMessageRepository.updateMessage(updatedMessage)

                    Timber.d("SendMessageUseCase: Message delivery confirmed: $messageId")
                } else {
                    // Matrix SDK send failed
                    val error = sendResult.exceptionOrNull()
                    Timber.e(error, "SendMessageUseCase: Matrix send failed - queueing for retry")

                    // Queue message for offline retry
                    offlineQueueRepository.queueMessage(roomId, body)

                    // Keep message in PENDING state (will be retried)
                    chatMessageRepository.updateDeliveryStatus(
                        messageId = messageId,
                        status = MessageDeliveryStatus.PENDING
                    )
                }
            } catch (e: Exception) {
                // Network error or other exception - queue for retry
                Timber.e(e, "SendMessageUseCase: Exception during send - queueing for retry")
                offlineQueueRepository.queueMessage(roomId, body)

                // Update status to PENDING (will be retried)
                chatMessageRepository.updateDeliveryStatus(
                    messageId = messageId,
                    status = MessageDeliveryStatus.PENDING
                )
            }

            Result.success(messageId)
        } catch (e: Exception) {
            Timber.e(e, "SendMessageUseCase: Failed to send message")
            Result.failure(e)
        }
    }

    /**
     * Retry sending a failed message
     *
     * Re-attempts sending a message that previously failed.
     *
     * @param messageId Message UUID to retry
     * @return Result with success/failure
     */
    suspend fun retry(messageId: String): Result<Unit> {
        return try {
            Timber.d("SendMessageUseCase: Retrying message $messageId")

            val message = chatMessageRepository.getMessageById(messageId)
                ?: return Result.failure(IllegalArgumentException("Message not found"))

            if (message.deliveryStatus != MessageDeliveryStatus.FAILED) {
                return Result.failure(IllegalStateException("Can only retry failed messages"))
            }

            // Update status to PENDING
            chatMessageRepository.updateDeliveryStatus(
                messageId = messageId,
                status = MessageDeliveryStatus.PENDING
            )

            // Get room to retrieve Matrix room ID
            val room = chatRoomRepository.getRoomById(message.roomId)
            if (room == null) {
                Timber.e("SendMessageUseCase: Room not found for retry: ${message.roomId}")
                chatMessageRepository.updateDeliveryStatus(
                    messageId = messageId,
                    status = MessageDeliveryStatus.FAILED
                )
                return Result.failure(Exception("Room not found"))
            }

            // Retry sending via Matrix SDK (run on IO dispatcher)
            val sendResult = withContext(Dispatchers.IO) {
                matrixClient.sendMessage(
                    roomId = room.matrixRoomId,
                    body = message.body,
                    formattedBody = message.formattedBody
                )
            }

            if (sendResult.isSuccess) {
                // Get Matrix event ID from response
                val matrixEventId = sendResult.getOrThrow()
                Timber.i("SendMessageUseCase: Message retry successful: $matrixEventId")

                // Update message with real Matrix event ID and DELIVERED status
                val updatedMessage = message.copy(
                    matrixEventId = matrixEventId,
                    deliveryStatus = MessageDeliveryStatus.DELIVERED,
                    updatedAt = System.currentTimeMillis()
                )
                chatMessageRepository.updateMessage(updatedMessage)

                Timber.d("SendMessageUseCase: Message retry confirmed: $messageId")
                Result.success(Unit)
            } else {
                // Retry failed - mark as FAILED
                Timber.e(sendResult.exceptionOrNull(), "SendMessageUseCase: Retry failed")
                chatMessageRepository.updateDeliveryStatus(
                    messageId = messageId,
                    status = MessageDeliveryStatus.FAILED
                )
                Result.failure(sendResult.exceptionOrNull() ?: Exception("Retry failed"))
            }
        } catch (e: Exception) {
            Timber.e(e, "SendMessageUseCase: Failed to retry message")

            // Mark as FAILED again
            try {
                chatMessageRepository.updateDeliveryStatus(
                    messageId = messageId,
                    status = MessageDeliveryStatus.FAILED
                )
            } catch (updateError: Exception) {
                Timber.e(updateError, "SendMessageUseCase: Failed to update status to FAILED")
            }

            Result.failure(e)
        }
    }
}
