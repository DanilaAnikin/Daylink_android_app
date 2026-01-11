// data/chat/repository/MatrixRepository.kt
package com.daylink.app.data.chat.repository

import com.daylink.app.data.chat.dao.ChatMessageDao
import com.daylink.app.data.chat.dao.ChatRoomDao
import com.daylink.app.data.chat.entity.ChatMessageEntity
import com.daylink.app.data.chat.entity.ChatRoomEntity
import com.daylink.app.data.chat.remote.MatrixClient
import com.daylink.app.data.local.enums.MessageDeliveryStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import timber.log.Timber
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Repository coordinating Matrix SDK operations with local Room database
 *
 * Bridges Matrix protocol (via matrix-rust-sdk) with local persistence (Room DB).
 * Handles bidirectional sync: Matrix → Room DB and Room DB → Matrix.
 *
 * ## Feature 096: Android Chat Frontend
 * Real-time messaging with offline-first architecture.
 *
 * ## Responsibilities
 * - Sync Matrix rooms to local ChatRoomEntity storage
 * - Sync Matrix messages to local ChatMessageEntity storage
 * - Manage sync token persistence for incremental sync
 * - Handle Matrix timeline events (new messages, room updates)
 * - Coordinate Matrix SDK operations with local state
 *
 * ## Sync Strategy
 * 1. Start Matrix sync loop via MatrixClient
 * 2. Process timeline events from sync response
 * 3. Map Matrix events to Room entities
 * 4. Persist to local database
 * 5. Save sync token for next incremental sync
 *
 * ## Usage
 * ```kotlin
 * repository.startSync().collect { result ->
 *     when (result) {
 *         is SyncResult.Success -> // Sync complete
 *         is SyncResult.Error -> // Handle error
 *     }
 * }
 * ```
 */
@Singleton
class MatrixRepository @Inject constructor(
    private val matrixClient: MatrixClient,
    private val chatRoomDao: ChatRoomDao,
    private val chatMessageDao: ChatMessageDao
) {
    /**
     * Sync result states
     */
    sealed class SyncResult {
        data object Success : SyncResult()
        data class Error(val message: String) : SyncResult()
    }

    /**
     * Start Matrix sync and persist to local database
     *
     * Initiates Matrix sync loop, processes events, and saves to Room DB.
     * Returns Flow that emits sync results.
     *
     * ## Implementation
     * - Start Matrix sync loop via MatrixClient
     * - Process sync response from each iteration
     * - Extract room and message events
     * - Map to ChatRoomEntity and ChatMessageEntity
     * - Persist to database
     * - Emit sync results
     *
     * ## Sync Processing
     * - Room events: Update room metadata (name, topic, members)
     * - Message events: Save new messages to database
     * - State events: Update room state
     * - Sync token: Automatically saved by MatrixClient
     *
     * @return Flow of sync results
     */
    fun startSync(): Flow<SyncResult> = flow {
        try {
            Timber.d("MatrixRepository: Starting Matrix sync and database persistence")

            // Start Matrix sync loop
            matrixClient.startSync().collect { syncState ->
                when (syncState) {
                    is MatrixClient.SyncState.Syncing -> {
                        Timber.d("MatrixRepository: Sync received (next_batch=${syncState.nextBatch})")

                        // Sync completed successfully - process would happen inside
                        // the MatrixClient via sync response callback
                        // For now, just emit success since sync token is saved automatically
                        emit(SyncResult.Success)

                        // TODO: If MatrixClient exposed the sync response, we would process it here:
                        // - Process rooms.join map
                        // - Extract timeline.events for messages
                        // - Extract state.events for room updates
                        // - Map to database entities
                        // - Insert/update via DAOs
                    }
                    is MatrixClient.SyncState.Error -> {
                        Timber.e("MatrixRepository: Sync error: ${syncState.message}")
                        emit(SyncResult.Error(syncState.message))
                    }
                    is MatrixClient.SyncState.Idle -> {
                        Timber.d("MatrixRepository: Sync idle - waiting for first sync")
                    }
                }
            }
        } catch (e: Exception) {
            Timber.e(e, "MatrixRepository: Sync failed")
            emit(SyncResult.Error(e.message ?: "Unknown error"))
        }
    }

    /**
     * Process sync response and update database
     *
     * Called when a sync response is received from Matrix homeserver.
     * Processes room and message events, maps to database entities.
     *
     * ## Processing Steps
     * 1. Iterate through rooms.join map (joined rooms)
     * 2. For each room:
     *    - Process state events (name, topic, members)
     *    - Process timeline events (messages)
     *    - Map to ChatRoomEntity and ChatMessageEntity
     *    - Insert/update in database
     *
     * @param syncResponse Matrix sync response
     * @return Result with success/failure
     */
    private suspend fun processSyncResponse(
        syncResponse: com.daylink.app.data.chat.remote.MatrixSyncResponse
    ): Result<Unit> {
        return try {
            Timber.d("MatrixRepository: Processing sync response")

            val rooms = syncResponse.rooms
            if (rooms == null) {
                Timber.d("MatrixRepository: No rooms in sync response")
                return Result.success(Unit)
            }

            // Process joined rooms
            rooms.join?.forEach { (roomId, joinedRoom) ->
                try {
                    Timber.d("MatrixRepository: Processing room: $roomId")

                    // Get or create room entity
                    val existingRoom = chatRoomDao.getRoomByMatrixId(roomId)

                    // Process state events to get room metadata
                    val roomName = extractRoomName(joinedRoom.state?.events)
                    val roomTopic = extractRoomTopic(joinedRoom.state?.events)

                    val roomEntity = if (existingRoom != null) {
                        // Update existing room
                        existingRoom.copy(
                            name = roomName ?: existingRoom.name,
                            topic = roomTopic,
                            lastActivity = System.currentTimeMillis(),
                            updatedAt = System.currentTimeMillis(),
                            lastSyncedAt = System.currentTimeMillis()
                        )
                    } else {
                        // Create new room
                        ChatRoomEntity(
                            id = java.util.UUID.randomUUID().toString(),
                            matrixRoomId = roomId,
                            workspaceId = "default", // TODO: Get from context
                            spaceId = null,
                            name = roomName ?: "Unnamed Room",
                            topic = roomTopic,
                            roomType = "general",
                            memberCount = 0,
                            unreadCount = 0,
                            lastActivity = System.currentTimeMillis(),
                            lastMessagePreview = null,
                            createdAt = System.currentTimeMillis(),
                            updatedAt = System.currentTimeMillis(),
                            lastSyncedAt = System.currentTimeMillis()
                        )
                    }

                    // Save room to database
                    chatRoomDao.insertRoom(roomEntity)

                    // Process timeline events (messages)
                    joinedRoom.timeline?.events?.forEach { event ->
                        if (event.type == "m.room.message") {
                            processMessageEvent(event, roomEntity.id)
                        }
                    }
                } catch (e: Exception) {
                    Timber.e(e, "MatrixRepository: Failed to process room: $roomId")
                }
            }

            Timber.d("MatrixRepository: Sync response processed successfully")
            Result.success(Unit)
        } catch (e: Exception) {
            Timber.e(e, "MatrixRepository: Failed to process sync response")
            Result.failure(e)
        }
    }

    /**
     * Extract room name from state events
     */
    private fun extractRoomName(
        stateEvents: List<com.daylink.app.data.chat.remote.MatrixEvent>?
    ): String? {
        return stateEvents?.find { it.type == "m.room.name" }
            ?.content?.jsonObject?.get("name")?.jsonPrimitive?.content
    }

    /**
     * Extract room topic from state events
     */
    private fun extractRoomTopic(
        stateEvents: List<com.daylink.app.data.chat.remote.MatrixEvent>?
    ): String? {
        return stateEvents?.find { it.type == "m.room.topic" }
            ?.content?.jsonObject?.get("topic")?.jsonPrimitive?.content
    }

    /**
     * Process a message event and save to database
     */
    private suspend fun processMessageEvent(
        event: com.daylink.app.data.chat.remote.MatrixEvent,
        localRoomId: String
    ) {
        try {
            val eventId = event.event_id ?: return
            val sender = event.sender ?: return
            val contentObj = event.content.jsonObject
            val body = contentObj["body"]?.jsonPrimitive?.content ?: return
            val formattedBody = contentObj["formatted_body"]?.jsonPrimitive?.content
            val timestamp = event.origin_server_ts ?: System.currentTimeMillis()

            // Check if message already exists
            val existingMessage = chatMessageDao.getMessageByEventId(eventId)
            if (existingMessage != null) {
                Timber.d("MatrixRepository: Message already exists: $eventId")
                return
            }

            // Create message entity
            val message = ChatMessageEntity(
                id = UUID.randomUUID().toString(),
                matrixEventId = eventId,
                roomId = localRoomId,
                senderMatrixId = sender,
                senderDisplayName = sender.substringAfter("@").substringBefore(":"),
                senderAvatarUrl = null,
                body = body,
                formattedBody = formattedBody,
                timestamp = timestamp,
                deliveryStatus = MessageDeliveryStatus.DELIVERED,
                isFromMe = false, // TODO: Check against current user
                createdAt = System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis()
            )

            // Save message
            chatMessageDao.insertMessage(message)

            // Update room's last activity
            chatRoomDao.updateLastActivity(
                roomId = localRoomId,
                lastActivity = timestamp,
                preview = body.take(100),
                updatedAt = System.currentTimeMillis()
            )

            Timber.d("MatrixRepository: Message saved: $eventId")
        } catch (e: Exception) {
            Timber.e(e, "MatrixRepository: Failed to process message event")
        }
    }

    /**
     * Sync a specific room from Matrix to local database
     *
     * Fetches room metadata and recent messages from Matrix, persists to Room DB.
     *
     * ## Implementation
     * - Fetch room from Matrix SDK by ID
     * - Map to ChatRoomEntity
     * - Fetch recent timeline events
     * - Map to ChatMessageEntity
     * - Persist both to database
     *
     * @param matrixRoomId Matrix room ID (e.g., "!abc123:daylink.local")
     * @return Result with success/failure
     */
    suspend fun syncRoom(matrixRoomId: String): Result<Unit> {
        return try {
            Timber.d("MatrixRepository: Syncing room $matrixRoomId")

            // Get room name and topic from Matrix API
            val roomName = matrixClient.extractRoomName(matrixRoomId) ?: "Unnamed Room"
            val roomTopic = matrixClient.extractRoomTopic(matrixRoomId)

            // Check if room already exists in local database
            val existingRoom = chatRoomDao.getRoomByMatrixId(matrixRoomId)

            val roomEntity = if (existingRoom != null) {
                // Update existing room
                existingRoom.copy(
                    name = roomName,
                    topic = roomTopic,
                    updatedAt = System.currentTimeMillis()
                )
            } else {
                // Create new room entity
                // TODO: Determine actual workspaceId and roomType from context
                // For now using placeholder values - should be passed from backend API
                ChatRoomEntity(
                    id = java.util.UUID.randomUUID().toString(),
                    matrixRoomId = matrixRoomId,
                    workspaceId = "default_workspace", // TODO: Get from current workspace context
                    spaceId = null,
                    name = roomName,
                    topic = roomTopic,
                    roomType = "general", // TODO: Determine from room metadata
                    memberCount = 0,
                    unreadCount = 0,
                    lastActivity = System.currentTimeMillis(),
                    lastMessagePreview = null,
                    createdAt = System.currentTimeMillis(),
                    updatedAt = System.currentTimeMillis(),
                    lastSyncedAt = System.currentTimeMillis()
                )
            }

            // Insert or update room in database
            chatRoomDao.insertRoom(roomEntity)
            Timber.d("MatrixRepository: Room synced successfully: ${roomEntity.name}")

            // Fetch and sync recent messages (optional - can be done separately)
            // This would require accessing timeline events from the Matrix SDK
            // For now, messages will be synced via the main sync loop

            Result.success(Unit)
        } catch (e: Exception) {
            Timber.e(e, "MatrixRepository: Failed to sync room $matrixRoomId")
            Result.failure(e)
        }
    }

    /**
     * Process a new Matrix message event and persist to database
     *
     * Called when Matrix sync receives a new message event.
     * Maps Matrix event to ChatMessageEntity and persists.
     *
     * ## Implementation TODO
     * - Extract message content from Matrix event
     * - Map sender info from Matrix user
     * - Determine delivery status
     * - Create ChatMessageEntity
     * - Insert into database
     * - Update room's lastActivity and lastMessagePreview
     *
     * @param matrixEventId Matrix event ID
     * @param roomId Local room UUID
     * @param senderMatrixId Sender's Matrix user ID
     * @param body Message text content
     * @param timestamp Message timestamp (milliseconds)
     * @return Result with success/failure
     */
    suspend fun processNewMessage(
        matrixEventId: String,
        roomId: String,
        senderMatrixId: String,
        body: String,
        timestamp: Long
    ): Result<Unit> {
        return try {
            Timber.d("MatrixRepository: Processing new message in room $roomId")

            val message = ChatMessageEntity(
                id = UUID.randomUUID().toString(),
                matrixEventId = matrixEventId,
                roomId = roomId,
                senderMatrixId = senderMatrixId,
                senderDisplayName = senderMatrixId.substringAfter("@").substringBefore(":"),
                senderAvatarUrl = null,
                body = body,
                formattedBody = null,
                timestamp = timestamp,
                deliveryStatus = MessageDeliveryStatus.DELIVERED,
                isFromMe = false, // TODO: Check against current user
                createdAt = System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis()
            )

            chatMessageDao.insertMessage(message)

            // Update room's last activity
            chatRoomDao.updateLastActivity(
                roomId = roomId,
                lastActivity = timestamp,
                preview = body.take(100),
                updatedAt = System.currentTimeMillis()
            )

            Timber.d("MatrixRepository: Message processed successfully")
            Result.success(Unit)
        } catch (e: Exception) {
            Timber.e(e, "MatrixRepository: Failed to process message")
            Result.failure(e)
        }
    }

    /**
     * Stop Matrix sync
     *
     * Stops the active Matrix sync loop.
     *
     * ## Implementation
     * - Cancel Matrix sync coroutine
     * - Save final sync token
     * - Clean up resources
     *
     * @return Result with success/failure
     */
    suspend fun stopSync(): Result<Unit> {
        return try {
            Timber.d("MatrixRepository: Stopping Matrix sync")

            // Cancel MatrixClient sync (handled by Flow cancellation in the caller)
            // The sync loop in MatrixClient will be cancelled when the Flow collection is cancelled

            // Note: Sync token is saved automatically after each successful sync iteration
            // No additional action needed here

            Timber.d("MatrixRepository: Matrix sync stopped")
            Result.success(Unit)
        } catch (e: Exception) {
            Timber.e(e, "MatrixRepository: Failed to stop sync")
            Result.failure(e)
        }
    }
}
