package com.daylink.app.repository

import android.util.Log
import com.daylink.app.data.chat.*
import com.daylink.app.network.ChatApiService
import com.daylink.app.network.WebSocketManager
import com.daylink.app.network.models.*
import com.google.gson.Gson
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

/**
 * DirectMessagingRepository (T029 - renamed from ChatRepository to avoid conflict)
 *
 * Repository for direct messaging and message operations
 *
 * Responsibilities:
 * - Direct conversation CRUD (get, create, send messages)
 * - Offline message queue management
 * - WebSocket event handling (new_message, message_read)
 * - Message sync with backend
 * - Unread status tracking
 *
 * Offline-first architecture:
 * - All data cached in Room database
 * - Messages queued in OutboxMessage when offline
 * - Automatic sync on reconnect
 */
class DirectMessagingRepository(
    private val chatApiService: ChatApiService,
    private val webSocketManager: WebSocketManager,
    private val directConversationDao: DirectConversationDao,
    private val chatMessageDao: com.daylink.app.data.chat.ChatMessageDao,
    private val unreadStatusDao: UnreadStatusDao,
    private val outboxMessageDao: OutboxMessageDao,
    private val userDao: com.daylink.app.data.chat.UserDao,
    private val coroutineScope: CoroutineScope,
    private val gson: Gson = Gson()
) {
    companion object {
        private const val TAG = "DirectMessagingRepository"

        // Multiple date formats to handle different ISO 8601 variations
        private val dateFormats = listOf(
            SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSSSS", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            },
            SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            },
            SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            },
            SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            },
            SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSSSS'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            },
            SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
        )
    }

    init {
        // Subscribe to WebSocket events
        observeWebSocketEvents()
    }

    // ============================================================================
    // Direct Conversations
    // ============================================================================

    /**
     * Get all direct conversations (Flow for reactive UI)
     * FR-004, FR-007: List direct message conversations
     */
    fun getDirectConversations(): Flow<List<DirectConversation>> {
        return directConversationDao.getAllConversations()
    }

    /**
     * Get conversation by ID
     */
    suspend fun getConversationById(conversationId: String): DirectConversation? {
        return directConversationDao.getConversationById(conversationId)
    }

    /**
     * Create direct conversation (Feature 009 - T019)
     * FR-005, FR-008: Start direct conversation
     *
     * Offline-first with queue support:
     * - Check local database for existing conversation (deduplication)
     * - If online: call API, save to Room, return success
     * - If offline: queue in OutboxMessage with request_type=CREATE_CONVERSATION
     */
    suspend fun createDirectConversation(otherUserId: String, currentUserId: String): Result<DirectConversation> {
        return try {
            // Step 1: Check if conversation already exists locally (deduplication)
            val existing = directConversationDao.getConversationBetweenUsers(currentUserId, otherUserId)
            if (existing != null) {
                Log.d(TAG, "Conversation already exists locally: ${existing.id}")
                return Result.success(existing)
            }

            // Step 2: Attempt API call
            val response = chatApiService.createDirectThread(CreateDirectThreadRequest(otherUserId))

            if (response.isSuccessful && response.body() != null) {
                val threadResponse = response.body()!!

                // IMPORTANT: Ensure both users exist in local DB to satisfy foreign key constraints
                // If users don't exist, create placeholder records
                ensureUsersExist(listOf(currentUserId, otherUserId))

                // Map to Room entity
                val conversation = DirectConversation(
                    id = threadResponse.id,
                    participant1Id = currentUserId,
                    participant2Id = otherUserId,
                    lastMessageAt = parseTimestamp(threadResponse.lastMessageAt),
                    lastMessagePreview = threadResponse.lastMessagePreview,
                    createdAt = parseTimestamp(threadResponse.createdAt) ?: System.currentTimeMillis(),
                    isArchived = false
                )

                // Cache in Room
                directConversationDao.insertConversation(conversation)

                Log.d(TAG, "Conversation created successfully: ${conversation.id}")
                Result.success(conversation)
            } else {
                // API error: check if retryable
                when (response.code()) {
                    404 -> {
                        // User not found - don't queue for retry
                        Log.e(TAG, "User not found: $otherUserId")
                        Result.failure(Exception("User with ID $otherUserId not found"))
                    }
                    400 -> {
                        // Bad request (e.g., DMing yourself) - don't queue
                        Log.e(TAG, "Invalid request: ${response.code()}")
                        Result.failure(Exception("Cannot create conversation: invalid request"))
                    }
                    else -> {
                        // Network/server error - queue for retry
                        Log.w(TAG, "API error ${response.code()}, queueing conversation creation")
                        queueConversationCreationInOutbox(otherUserId, currentUserId)
                        Result.failure(Exception("You're offline. Conversation will be created when online."))
                    }
                }
            }
        } catch (e: java.io.IOException) {
            // Network error - queue for retry
            Log.w(TAG, "Network error, queueing conversation creation", e)
            queueConversationCreationInOutbox(otherUserId, currentUserId)
            Result.failure(Exception("You're offline. Conversation will be created when online."))
        } catch (e: Exception) {
            Log.e(TAG, "Error creating direct conversation", e)
            // Queue for retry on unexpected errors
            queueConversationCreationInOutbox(otherUserId, currentUserId)
            Result.failure(Exception("Failed to create conversation. Will retry when online."))
        }
    }

    /**
     * Queue conversation creation request in outbox (Feature 009 - T019)
     *
     * Stores request details for retry when network is available
     */
    private suspend fun queueConversationCreationInOutbox(otherUserId: String, currentUserId: String) {
        val requestBody = gson.toJson(mapOf(
            "other_user_id" to otherUserId,
            "current_user_id" to currentUserId
        ))

        val outboxMessage = OutboxMessage(
            conversationId = null,
            workspaceId = null,
            body = requestBody,
            requestType = OutboxMessage.REQUEST_TYPE_CREATE_CONVERSATION,
            targetUserId = otherUserId,
            timestamp = System.currentTimeMillis(),
            retryCount = 0,
            status = OutboxMessage.OutboxStatus.PENDING,
            errorMessage = null
        )

        outboxMessageDao.insert(outboxMessage)
        Log.d(TAG, "Queued conversation creation for user $otherUserId in outbox")
    }

    /**
     * Sync offline conversation creation requests (Feature 009 - T020)
     *
     * Retries pending conversation creation requests with 5-retry logic
     *
     * @return Result with count of successfully synced conversations
     */
    suspend fun syncOfflineConversationCreations(): Result<Int> {
        return try {
            val pendingCreations = outboxMessageDao.getPendingConversationCreations()
            Log.d(TAG, "Syncing ${pendingCreations.size} pending conversation creations")

            var syncedCount = 0

            for (message in pendingCreations) {
                // Parse request body
                val requestData = gson.fromJson(message.body, Map::class.java)
                val otherUserId = requestData["other_user_id"] as String
                val currentUserId = requestData["current_user_id"] as String

                // Update status to SENDING
                outboxMessageDao.update(message.copy(status = OutboxMessage.OutboxStatus.SENDING))

                // Attempt API call
                val response = chatApiService.createDirectThread(CreateDirectThreadRequest(otherUserId))

                if (response.isSuccessful && response.body() != null) {
                    // Success: save conversation and delete from outbox
                    val threadResponse = response.body()!!
                    val conversation = DirectConversation(
                        id = threadResponse.id,
                        participant1Id = currentUserId,
                        participant2Id = otherUserId,
                        lastMessageAt = parseTimestamp(threadResponse.lastMessageAt),
                        lastMessagePreview = threadResponse.lastMessagePreview,
                        createdAt = parseTimestamp(threadResponse.createdAt) ?: System.currentTimeMillis(),
                        isArchived = false
                    )

                    directConversationDao.insertConversation(conversation)
                    outboxMessageDao.delete(message)
                    syncedCount++

                    Log.d(TAG, "Successfully synced conversation creation for user $otherUserId")
                } else {
                    // Failure: increment retry count
                    val newRetryCount = message.retryCount + 1

                    if (newRetryCount >= OutboxMessage.MAX_RETRIES_CONVERSATION) {
                        // 5 retries exhausted - mark as FAILED
                        outboxMessageDao.update(message.copy(
                            retryCount = newRetryCount,
                            status = OutboxMessage.OutboxStatus.FAILED,
                            errorMessage = "Failed to create conversation after multiple attempts. Please try again later."
                        ))
                        Log.e(TAG, "Conversation creation failed after 5 retries for user $otherUserId")
                    } else {
                        // Retry later
                        outboxMessageDao.update(message.copy(
                            retryCount = newRetryCount,
                            status = OutboxMessage.OutboxStatus.PENDING
                        ))
                        Log.w(TAG, "Conversation creation retry $newRetryCount/5 for user $otherUserId")
                    }
                }
            }

            Result.success(syncedCount)
        } catch (e: Exception) {
            Log.e(TAG, "Error syncing offline conversation creations", e)
            Result.failure(e)
        }
    }

    // ============================================================================
    // Messages
    // ============================================================================

    /**
     * Get messages for conversation (Flow for reactive UI)
     * FR-056: Load 50 messages
     */
    fun getConversationMessages(conversationId: String, limit: Int = 50): Flow<List<com.daylink.app.data.chat.ChatMessage>> {
        return chatMessageDao.getConversationMessages(conversationId, limit)
    }

    /**
     * Send message in direct conversation
     * FR-008, FR-009: Send message with real-time delivery <1s
     *
     * Offline handling (FR-004b):
     * - If online: call API + insert to ChatMessage
     * - If offline: insert to OutboxMessage queue
     */
    suspend fun sendMessage(
        conversationId: String,
        body: String,
        mentions: List<MentionRequest> = emptyList(),
        currentUserId: String,
        isOnline: Boolean
    ): Result<com.daylink.app.data.chat.ChatMessage> {
        return try {
            if (isOnline) {
                // Send via API (use direct message endpoint)
                val response = chatApiService.sendDirectMessage(
                    threadId = conversationId,
                    request = SendMessageRequest(body, mentions)
                )

                if (response.isSuccessful && response.body() != null) {
                    val messageResponse = response.body()!!

                    // Insert to Room database
                    val message = mapToRoomMessage(messageResponse, conversationId, currentUserId)
                    chatMessageDao.insertMessage(message)

                    // Update conversation last message
                    directConversationDao.updateLastMessage(
                        conversationId,
                        message.timestamp,
                        body.take(50)
                    )

                    Result.success(message)
                } else {
                    // API failed, queue in outbox
                    queueMessageInOutbox(conversationId, null, body)
                    Result.failure(Exception("Failed to send message: ${response.code()}"))
                }
            } else {
                // Offline, queue in outbox
                queueMessageInOutbox(conversationId, null, body)
                Result.failure(Exception("Offline - message queued"))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error sending message", e)
            // Queue in outbox on error
            queueMessageInOutbox(conversationId, null, body)
            Result.failure(e)
        }
    }

    /**
     * Queue message in OutboxMessage table for later sync
     * FR-004b: Offline message queue
     */
    private suspend fun queueMessageInOutbox(
        conversationId: String?,
        workspaceId: String?,
        body: String
    ) {
        val outboxMessage = OutboxMessage(
            conversationId = conversationId,
            workspaceId = workspaceId,
            body = body,
            timestamp = System.currentTimeMillis(),
            retryCount = 0,
            status = OutboxMessage.OutboxStatus.PENDING,
            errorMessage = null
        )

        outboxMessageDao.insertOutboxMessage(outboxMessage)
        Log.d(TAG, "Message queued in outbox: $body")
    }

    /**
     * Sync offline messages from OutboxMessage queue
     * FR-004c: Retry failed messages (max 3 attempts)
     */
    suspend fun syncOfflineMessages(currentUserId: String): Result<Int> {
        return try {
            val pendingMessages = outboxMessageDao.getPendingMessages()
            var syncedCount = 0

            for (outboxMsg in pendingMessages) {
                // Update status to SENDING
                outboxMessageDao.updateStatus(
                    outboxMsg.id,
                    OutboxMessage.OutboxStatus.SENDING,
                    outboxMsg.retryCount,
                    null
                )

                // Attempt to send (only direct messages, workspaces handled by WorkspaceRepository)
                val result = if (outboxMsg.conversationId != null) {
                    sendMessage(
                        outboxMsg.conversationId,
                        outboxMsg.body,
                        emptyList(),
                        currentUserId,
                        isOnline = true
                    )
                } else {
                    Result.failure(Exception("Workspace messages not supported in DirectMessagingRepository"))
                }

                if (result.isSuccess) {
                    // Delete from outbox
                    outboxMessageDao.deleteOutboxMessage(outboxMsg.id)
                    syncedCount++
                } else {
                    // Update retry count
                    val newRetryCount = outboxMsg.retryCount + 1

                    if (newRetryCount >= 3) {
                        // Mark as FAILED after 3 retries
                        outboxMessageDao.updateStatus(
                            outboxMsg.id,
                            OutboxMessage.OutboxStatus.FAILED,
                            newRetryCount,
                            result.exceptionOrNull()?.message
                        )
                    } else {
                        // Reset to PENDING for next retry
                        outboxMessageDao.updateStatus(
                            outboxMsg.id,
                            OutboxMessage.OutboxStatus.PENDING,
                            newRetryCount,
                            result.exceptionOrNull()?.message
                        )
                    }
                }
            }

            Result.success(syncedCount)
        } catch (e: Exception) {
            Log.e(TAG, "Error syncing offline messages", e)
            Result.failure(e)
        }
    }

    /**
     * Sync messages from backend
     * Pulls latest messages and merges with local cache
     */
    suspend fun syncMessages(conversationId: String, currentUserId: String): Result<Int> {
        return try {
            Log.d(TAG, "syncMessages called: conversationId=$conversationId, currentUserId=$currentUserId")
            val response = chatApiService.getDirectMessages(conversationId, limit = 50)

            Log.d(TAG, "API response: code=${response.code()}, isSuccessful=${response.isSuccessful}")

            if (response.isSuccessful && response.body() != null) {
                val messagesResponse = response.body()!!
                Log.d(TAG, "Received ${messagesResponse.messages.size} messages from API")

                val messages = messagesResponse.messages.map { messageResponse ->
                    Log.d(TAG, "Mapping message: id=${messageResponse.id}, body=${messageResponse.body}, senderId=${messageResponse.senderId}")
                    mapToRoomMessage(messageResponse, conversationId, currentUserId)
                }

                // Insert/update in Room
                chatMessageDao.insertMessages(messages)
                Log.d(TAG, "Inserted ${messages.size} messages into Room database")

                Result.success(messages.size)
            } else {
                val errorBody = response.errorBody()?.string() ?: "No error body"
                Log.e(TAG, "Failed to sync messages: code=${response.code()}, error=$errorBody")
                Result.failure(Exception("Failed to sync messages: ${response.code()} - $errorBody"))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error syncing messages", e)
            Result.failure(e)
        }
    }

    /**
     * Mark message as delivered
     * Called when recipient's device receives the message
     */
    suspend fun markMessageDelivered(
        conversationId: String,
        messageId: String,
        currentUserId: String
    ): Result<Unit> {
        return try {
            // Call backend API
            val response = chatApiService.markMessageDelivered(conversationId, messageId)

            if (response.isSuccessful && response.body() != null) {
                val messageResponse = response.body()!!

                // Update local message with delivered timestamp
                val deliveredAt = parseTimestamp(messageResponse.deliveredAt)
                if (deliveredAt != null) {
                    chatMessageDao.updateMessageDeliveryStatus(messageId, deliveredAt, null)
                }

                Result.success(Unit)
            } else {
                Result.failure(Exception("Failed to mark as delivered: ${response.code()}"))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error marking as delivered", e)
            Result.failure(e)
        }
    }

    /**
     * Mark message as read
     * FR-033: Mark messages as read when conversation opens
     * Automatically marks as delivered if not already
     */
    suspend fun markMessageRead(
        conversationId: String,
        messageId: String,
        userId: String,
        currentUserId: String
    ): Result<Unit> {
        return try {
            // Call backend API
            val response = chatApiService.markMessageAsRead(conversationId, messageId)

            if (response.isSuccessful && response.body() != null) {
                val messageResponse = response.body()!!

                // Update local message with read timestamp
                val deliveredAt = parseTimestamp(messageResponse.deliveredAt)
                val readAt = parseTimestamp(messageResponse.readAt)
                chatMessageDao.updateMessageDeliveryStatus(messageId, deliveredAt, readAt)

                // Update local unread status
                unreadStatusDao.markAsRead(conversationId, userId, System.currentTimeMillis())

                Result.success(Unit)
            } else {
                Result.failure(Exception("Failed to mark as read: ${response.code()}"))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error marking as read", e)
            Result.failure(e)
        }
    }

    /**
     * Mark messages as read (legacy method for backward compatibility)
     * FR-033: Mark messages as read when conversation opens
     */
    suspend fun markAsRead(conversationId: String, userId: String, lastMessageId: String): Result<Unit> {
        // TODO: Get current user ID from auth system
        val currentUserId = ""
        return markMessageRead(conversationId, lastMessageId, userId, currentUserId)
    }

    /**
     * Mark conversation as read (alias for markAsRead for ViewModel compatibility)
     */
    suspend fun markConversationAsRead(conversationId: String, userId: String): Result<Unit> {
        return try {
            // Get last message in conversation
            val messages = chatMessageDao.getConversationMessagesList(conversationId, limit = 1)
            if (messages.isNotEmpty()) {
                markAsRead(conversationId, userId, messages.first().id)
            } else {
                // No messages, just update local status
                unreadStatusDao.markAsRead(conversationId, userId, System.currentTimeMillis())
                Result.success(Unit)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error marking conversation as read", e)
            Result.failure(e)
        }
    }

    /**
     * Get unread count for all direct message conversations
     * FR-037: Unread badge on Direct Messages tab
     */
    fun getDirectMessagesUnreadCount(userId: String): Flow<Int> {
        return unreadStatusDao.getDirectMessagesUnreadCount(userId)
    }

    /**
     * Sync all conversations metadata from backend
     * Also caches user details from members array for proper display
     */
    suspend fun syncConversations(currentUserId: String): Result<Int> {
        return try {
            Log.d(TAG, "[SYNC_DEBUG] Starting sync for user $currentUserId")

            // Fetch all conversations from backend
            val response = chatApiService.getChatThreads()

            if (response.isSuccessful && response.body() != null) {
                val threads = response.body()!!.threads
                Log.d(TAG, "[SYNC_DEBUG] Received ${threads.size} threads from backend")

                // CRITICAL FIX: Insert ALL users FIRST to avoid cascade deletion
                // When REPLACE strategy deletes a user, ON DELETE CASCADE removes conversations
                Log.d(TAG, "[SYNC_DEBUG] Step 1: Caching all users first")
                for ((index, threadResponse) in threads.withIndex()) {
                    for (member in threadResponse.members) {
                        val userEntity = member.toUserEntity()
                        try {
                            userDao.insertUser(userEntity)
                            Log.d(TAG, "[SYNC_DEBUG] Cached user ${userEntity.id}: ${userEntity.firstName} ${userEntity.lastName}")
                        } catch (e: Exception) {
                            Log.e(TAG, "[SYNC_DEBUG] Failed to cache user ${userEntity.id}", e)
                        }
                    }
                }

                // Step 2: Now insert conversations (users won't be replaced again)
                Log.d(TAG, "[SYNC_DEBUG] Step 2: Inserting conversations")
                for ((index, threadResponse) in threads.withIndex()) {
                    Log.d(TAG, "[SYNC_DEBUG] Processing thread ${index + 1}/${threads.size}: ${threadResponse.id}")

                    // Extract both participant IDs from members array
                    // Members array always has exactly 2 users for direct messages
                    val participant1 = threadResponse.members.getOrNull(0)?.userId ?: ""
                    val participant2 = threadResponse.members.getOrNull(1)?.userId ?: ""

                    Log.d(TAG, "[SYNC_DEBUG] Thread ${threadResponse.id}: p1=$participant1, p2=$participant2")

                    // Create conversation record with correct participant order from backend
                    val conversation = DirectConversation(
                        id = threadResponse.id,
                        participant1Id = participant1,
                        participant2Id = participant2,
                        lastMessageAt = parseTimestamp(threadResponse.lastMessageAt),
                        lastMessagePreview = threadResponse.lastMessagePreview,
                        createdAt = parseTimestamp(threadResponse.createdAt) ?: System.currentTimeMillis(),
                        isArchived = false
                    )

                    try {
                        directConversationDao.insertConversation(conversation)
                        Log.d(TAG, "[SYNC_DEBUG] ✅ Successfully inserted conversation ${conversation.id}")
                    } catch (e: Exception) {
                        Log.e(TAG, "[SYNC_DEBUG] ❌ FAILED to insert conversation ${conversation.id}", e)
                    }
                }

                // Verify what's actually in the database
                val allConversations = directConversationDao.getAllConversations().first()
                Log.d(TAG, "[SYNC_DEBUG] Database now contains ${allConversations.size} conversations")
                allConversations.forEach { conv ->
                    Log.d(TAG, "[SYNC_DEBUG] DB: ${conv.id} (p1=${conv.participant1Id}, p2=${conv.participant2Id})")
                }

                Result.success(threads.size)
            } else {
                Log.e(TAG, "[SYNC_DEBUG] API failed with code ${response.code()}")
                Result.failure(Exception("Failed to sync conversations: ${response.code()}"))
            }
        } catch (e: Exception) {
            Log.e(TAG, "[SYNC_DEBUG] Exception during sync", e)
            Result.failure(e)
        }
    }

    /**
     * Check if there are more messages to load for pagination
     */
    suspend fun hasMoreMessages(conversationId: String, currentCount: Int): Boolean {
        // Simple heuristic: if we have loaded messages in multiples of 50, there might be more
        // In production, this would check against a total count from the API
        return currentCount % 50 == 0 && currentCount > 0
    }

    // ============================================================================
    // WebSocket Events
    // ============================================================================

    /**
     * Subscribe to WebSocket events for real-time updates
     */
    private fun observeWebSocketEvents() {
        coroutineScope.launch {
            webSocketManager.events.collect { eventWrapper ->
                when (eventWrapper) {
                    is WebSocketManager.WebSocketEventWrapper.None -> {
                        // No event yet, ignore
                    }
                    is WebSocketManager.WebSocketEventWrapper.Event -> {
                        when (val event = eventWrapper.event) {
                            is WebSocketManager.WebSocketEvent.NewMessage -> {
                                handleNewMessageEvent(event.message, event.threadId)
                            }

                            is WebSocketManager.WebSocketEvent.MessageRead -> {
                                handleMessageReadEvent(event.threadId, event.userId, event.readUntil)
                            }

                            else -> {
                                // Other events handled elsewhere
                            }
                        }
                    }
                }
            }
        }
    }

    /**
     * Handle new_message WebSocket event
     * FR-009: Real-time message delivery <1s
     */
    private suspend fun handleNewMessageEvent(messageJson: com.google.gson.JsonObject, threadId: String) {
        try {
            val messageResponse = gson.fromJson(messageJson, ChatMessageResponse::class.java)

            // TODO: Get current user ID from auth system
            val currentUserId = ""

            // Map to Room message
            val message = mapToRoomMessage(messageResponse, threadId, currentUserId)

            // Insert to database
            chatMessageDao.insertMessage(message)

            // Update conversation last message
            directConversationDao.updateLastMessage(
                threadId,
                message.timestamp,
                message.body.take(50)
            )

            // Auto-mark as delivered when received (if not from current user)
            if (!message.isFromMe) {
                // Mark message as delivered automatically
                coroutineScope.launch {
                    markMessageDelivered(threadId, message.id, currentUserId)
                }

                // Increment unread count (conversation not open)
                unreadStatusDao.incrementUnread(threadId, currentUserId)
            }

            Log.d(TAG, "New message received via WebSocket: ${message.id}")
        } catch (e: Exception) {
            Log.e(TAG, "Error handling new message event", e)
        }
    }

    /**
     * Handle message_read WebSocket event
     * Updates both unread status and individual message read/delivered timestamps
     */
    private suspend fun handleMessageReadEvent(threadId: String, userId: String, readUntil: String) {
        try {
            val timestamp = parseTimestamp(readUntil) ?: return

            // Update unread status
            unreadStatusDao.markAsRead(threadId, userId, timestamp)

            // Update individual messages that were sent by current user and read by the other user
            // Get all messages in this conversation that were sent by me and are older than or equal to readUntil
            val messagesToUpdate = chatMessageDao.getConversationMessagesList(threadId, limit = 500)
                .filter { it.isFromMe && it.timestamp <= timestamp && it.readAt == null }

            for (message in messagesToUpdate) {
                // Mark as delivered and read
                val deliveredAt = message.deliveredAt ?: timestamp
                chatMessageDao.updateMessageDeliveryStatus(message.id, deliveredAt, timestamp)
            }

            Log.d(TAG, "Message read event: threadId=$threadId, userId=$userId, updated ${messagesToUpdate.size} messages")
        } catch (e: Exception) {
            Log.e(TAG, "Error handling message read event", e)
        }
    }

    // ============================================================================
    // Utility Methods
    // ============================================================================

    /**
     * Map API ChatMessageResponse to Room ChatMessage entity
     */
    private fun mapToRoomMessage(
        response: ChatMessageResponse,
        conversationId: String,
        currentUserId: String
    ): com.daylink.app.data.chat.ChatMessage {
        return com.daylink.app.data.chat.ChatMessage(
            id = response.id,
            conversationId = conversationId,
            workspaceId = null,
            senderId = response.senderId,
            body = response.body,
            timestamp = parseTimestamp(response.createdAt) ?: System.currentTimeMillis(),
            isFromMe = response.senderId == currentUserId,
            syncStatus = com.daylink.app.data.chat.ChatMessage.SyncStatus.SYNCED,
            hasMentions = response.mentions.isNotEmpty(),
            deliveredAt = parseTimestamp(response.deliveredAt),
            readAt = parseTimestamp(response.readAt)
        )
    }

    /**
     * Parse ISO 8601 timestamp to milliseconds
     * Handles multiple ISO 8601 formats including:
     * - 2024-10-09T12:34:56.123456 (Python isoformat with microseconds)
     * - 2024-10-09T12:34:56 (without microseconds)
     * - 2024-10-09T12:34:56Z (with Z suffix)
     * - 2024-10-09T12:34:56.123456Z (with microseconds and Z)
     */
    private fun parseTimestamp(timestamp: String?): Long? {
        if (timestamp == null) return null

        // Try each date format until one succeeds
        for (format in dateFormats) {
            try {
                return format.parse(timestamp)?.time
            } catch (e: Exception) {
                // Continue to next format
                continue
            }
        }

        // If all formats fail, log the error and return null
        Log.w(TAG, "Failed to parse timestamp: $timestamp")
        return null
    }

    /**
     * Ensure users exist in local database to satisfy foreign key constraints
     * Creates placeholder User records if they don't exist
     *
     * @param userIds List of user IDs that must exist
     */
    private suspend fun ensureUsersExist(userIds: List<String>) {
        for (userId in userIds) {
            val existingUser = userDao.getUserById(userId)
            if (existingUser == null) {
                // Create placeholder user record
                // Extract last 8 chars of UUID for display
                val shortId = userId.takeLast(8)
                val placeholderUser = com.daylink.app.data.chat.User(
                    id = userId,
                    username = "user_$shortId",
                    email = "user_$shortId@placeholder.local",
                    firstName = "User",
                    lastName = shortId,
                    avatarUrl = null,
                    isActive = true,
                    cachedAt = System.currentTimeMillis()
                )
                userDao.insertUser(placeholderUser)
                Log.d(TAG, "Created placeholder user record for UUID: $userId")
            }
        }
    }
}
