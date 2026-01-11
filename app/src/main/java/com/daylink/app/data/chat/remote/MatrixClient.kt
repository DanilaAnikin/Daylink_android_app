// data/chat/remote/MatrixClient.kt
package com.daylink.app.data.chat.remote

import android.content.Context
import com.daylink.app.data.chat.MatrixCredentialsStorage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.delay
import timber.log.Timber
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Matrix HTTP API Client for chat operations
 *
 * Direct HTTP client implementation using MatrixApiService (Retrofit).
 * NO Matrix Rust SDK dependency - uses direct HTTP calls to Synapse homeserver.
 *
 * ## Feature 096: Android Chat Frontend
 * Matrix-based chat system with workspace scope and offline-first architecture.
 *
 * ## Supported Operations
 * - Client initialization and session management
 * - Real-time sync with Matrix homeserver via long polling
 * - Room creation and management
 * - Message sending and receiving
 * - Room membership operations
 *
 * ## Architecture
 * - MatrixApiService: Retrofit interface for Matrix Client-Server API v3
 * - MatrixCredentialsStorage: Secure storage for access tokens
 * - Bearer token authentication via OkHttp interceptor
 *
 * ## Backend Reference
 * Implementation mirrors backend logic in:
 * `/daylink/apps/backend/src/services/matrix_client.py`
 *
 * ## Usage
 * ```kotlin
 * val client = MatrixClient(context, matrixApiService, credentialsStorage)
 * client.initialize()
 * client.startSync().collect { state ->
 *     when (state) {
 *         is SyncState.Syncing -> // Handle sync
 *         is SyncState.Error -> // Handle error
 *     }
 * }
 * ```
 */
@Singleton
class MatrixClient @Inject constructor(
    private val context: Context,
    private val matrixApiService: MatrixApiService,
    private val credentialsStorage: MatrixCredentialsStorage
) {
    /**
     * Sync state for real-time updates
     */
    sealed class SyncState {
        data object Idle : SyncState()
        data class Syncing(val nextBatch: String) : SyncState()
        data class Error(val message: String) : SyncState()
    }

    /**
     * Initialize Matrix client with stored credentials
     *
     * Verifies that credentials exist and are valid.
     * No separate initialization needed for HTTP client (handled by Retrofit).
     *
     * @return Result with success/failure status
     */
    suspend fun initialize(): Result<Unit> {
        return try {
            Timber.d("MatrixClient: Initializing Matrix HTTP client")

            // Check if credentials exist
            val homeserverUrl = credentialsStorage.getHomeserverUrl()
            val accessToken = credentialsStorage.getAccessToken()
            val userId = credentialsStorage.getUserId()

            if (homeserverUrl.isNullOrBlank()) {
                Timber.w("MatrixClient: No homeserver URL found")
                return Result.failure(Exception("No homeserver URL configured"))
            }

            if (accessToken.isNullOrBlank()) {
                Timber.w("MatrixClient: No access token found")
                return Result.failure(Exception("No Matrix access token available"))
            }

            if (userId.isNullOrBlank()) {
                Timber.w("MatrixClient: No user ID found")
                return Result.failure(Exception("No Matrix user ID available"))
            }

            Timber.i("MatrixClient: Initialized successfully for user: $userId")
            Result.success(Unit)
        } catch (e: Exception) {
            Timber.e(e, "MatrixClient: Failed to initialize client")
            Result.failure(e)
        }
    }

    /**
     * Start Matrix sync loop via long polling
     *
     * Begins real-time synchronization with Matrix homeserver using the /sync endpoint.
     * Uses long polling with 30-second timeout. Returns Flow that emits sync state updates.
     *
     * ## Implementation
     * - Retrieves sync token from credentials storage (null for initial sync)
     * - Calls GET /_matrix/client/v3/sync with timeout=30000ms
     * - Processes sync response and emits state updates
     * - Saves next_batch token for incremental sync
     * - Repeats indefinitely until Flow is cancelled
     *
     * ## Error Handling
     * - Network errors: Emit Error state, retry after delay
     * - Auth errors: Emit Error state, stop sync
     * - Transient errors: Emit Error state, retry
     *
     * @return Flow of sync state updates
     */
    fun startSync(): Flow<SyncState> = flow {
        try {
            Timber.d("MatrixClient: Starting Matrix sync loop")

            // Get initial sync token (null for first sync)
            var syncToken = credentialsStorage.getSyncToken()
            Timber.d("MatrixClient: Initial sync token: ${syncToken ?: "null (full sync)"}")

            emit(SyncState.Idle)

            // Infinite sync loop (until Flow is cancelled)
            while (true) {
                try {
                    Timber.d("MatrixClient: Calling /sync endpoint (since=$syncToken)")

                    // Call Matrix sync API with long polling
                    val response = matrixApiService.sync(
                        since = syncToken,
                        timeout = 30000, // 30 second long poll
                        setPresence = "online"
                    )

                    if (response.isSuccessful) {
                        val syncResponse = response.body()
                        if (syncResponse != null) {
                            // Save next_batch token for incremental sync
                            val nextBatch = syncResponse.next_batch
                            credentialsStorage.saveSyncToken(nextBatch)
                            syncToken = nextBatch

                            Timber.d("MatrixClient: Sync successful, next_batch=$nextBatch")
                            emit(SyncState.Syncing(nextBatch))

                            // No delay - immediately start next long poll
                        } else {
                            Timber.w("MatrixClient: Sync response body is null")
                            emit(SyncState.Error("Empty sync response"))
                            delay(5000) // Wait before retry
                        }
                    } else {
                        val errorCode = response.code()
                        val errorBody = response.errorBody()?.string() ?: "Unknown error"

                        Timber.e("MatrixClient: Sync failed with HTTP $errorCode: $errorBody")

                        // Check for auth errors (401, 403)
                        if (errorCode == 401 || errorCode == 403) {
                            Timber.e("MatrixClient: Authentication failed - stopping sync")
                            emit(SyncState.Error("Authentication failed: $errorBody"))
                            break // Stop sync loop on auth failure
                        } else {
                            // Transient error - retry after delay
                            emit(SyncState.Error("HTTP $errorCode: $errorBody"))
                            delay(5000) // Wait before retry
                        }
                    }
                } catch (e: Exception) {
                    Timber.e(e, "MatrixClient: Sync request failed")
                    emit(SyncState.Error(e.message ?: "Network error"))
                    delay(5000) // Wait before retry
                }
            }
        } catch (e: Exception) {
            Timber.e(e, "MatrixClient: Sync loop failed")
            emit(SyncState.Error(e.message ?: "Sync initialization failed"))
        }
    }

    /**
     * Send a text message to a room
     *
     * PUT /_matrix/client/v3/rooms/{roomId}/send/m.room.message/{txnId}
     *
     * ## Implementation
     * - Generate unique transaction ID for idempotency
     * - Call Matrix send message API
     * - Return event ID on success
     *
     * @param roomId Matrix room ID
     * @param body Message text content
     * @param formattedBody Optional HTML formatted body
     * @return Result with event ID on success
     */
    suspend fun sendMessage(
        roomId: String,
        body: String,
        formattedBody: String? = null
    ): Result<String> {
        return try {
            Timber.d("MatrixClient: Sending message to room $roomId")

            // Generate transaction ID for idempotency
            val txnId = "m${System.currentTimeMillis()}_${UUID.randomUUID()}"

            // Build message content
            val messageContent = MatrixMessageContent(
                msgtype = "m.text",
                body = body,
                format = if (formattedBody != null) "org.matrix.custom.html" else null,
                formatted_body = formattedBody
            )

            // Call Matrix API
            val response = matrixApiService.sendMessage(
                roomId = roomId,
                txnId = txnId,
                body = messageContent
            )

            if (response.isSuccessful) {
                val eventId = response.body()?.event_id
                if (eventId != null) {
                    Timber.i("MatrixClient: Message sent successfully: $eventId")
                    Result.success(eventId)
                } else {
                    Timber.e("MatrixClient: Send message response missing event_id")
                    Result.failure(Exception("No event_id in response"))
                }
            } else {
                val errorBody = response.errorBody()?.string() ?: "Unknown error"
                Timber.e("MatrixClient: Failed to send message: HTTP ${response.code()}: $errorBody")
                Result.failure(Exception("HTTP ${response.code()}: $errorBody"))
            }
        } catch (e: Exception) {
            Timber.e(e, "MatrixClient: Failed to send message")
            Result.failure(e)
        }
    }

    /**
     * Create a new Matrix room
     *
     * POST /_matrix/client/v3/createRoom
     *
     * ## Implementation
     * - Build room creation request with name, topic, preset
     * - Call Matrix createRoom API
     * - Return room ID on success
     *
     * @param name Room name
     * @param topic Room topic (optional)
     * @param isPublic Whether room is public (default: false)
     * @param invite List of user IDs to invite (optional)
     * @return Result with room ID on success
     */
    suspend fun createRoom(
        name: String,
        topic: String? = null,
        isPublic: Boolean = false,
        invite: List<String>? = null
    ): Result<String> {
        return try {
            Timber.d("MatrixClient: Creating room: $name")

            // Build room creation request
            val request = MatrixCreateRoomRequest(
                name = name,
                topic = topic,
                preset = if (isPublic) "public_chat" else "private_chat",
                visibility = if (isPublic) "public" else "private",
                invite = invite
            )

            // Call Matrix API
            val response = matrixApiService.createRoom(request)

            if (response.isSuccessful) {
                val roomId = response.body()?.room_id
                if (roomId != null) {
                    Timber.i("MatrixClient: Room created successfully: $roomId")
                    Result.success(roomId)
                } else {
                    Timber.e("MatrixClient: Create room response missing room_id")
                    Result.failure(Exception("No room_id in response"))
                }
            } else {
                val errorBody = response.errorBody()?.string() ?: "Unknown error"
                Timber.e("MatrixClient: Failed to create room: HTTP ${response.code()}: $errorBody")
                Result.failure(Exception("HTTP ${response.code()}: $errorBody"))
            }
        } catch (e: Exception) {
            Timber.e(e, "MatrixClient: Failed to create room")
            Result.failure(e)
        }
    }

    /**
     * Join a Matrix room by ID
     *
     * POST /_matrix/client/v3/rooms/{roomId}/join
     *
     * @param roomId Matrix room ID to join
     * @return Result with success/failure status
     */
    suspend fun joinRoom(roomId: String): Result<Unit> {
        return try {
            Timber.d("MatrixClient: Joining room: $roomId")

            val response = matrixApiService.joinRoom(roomId)

            if (response.isSuccessful) {
                Timber.i("MatrixClient: Joined room successfully: $roomId")
                Result.success(Unit)
            } else {
                val errorBody = response.errorBody()?.string() ?: "Unknown error"
                Timber.e("MatrixClient: Failed to join room: HTTP ${response.code()}: $errorBody")
                Result.failure(Exception("HTTP ${response.code()}: $errorBody"))
            }
        } catch (e: Exception) {
            Timber.e(e, "MatrixClient: Failed to join room")
            Result.failure(e)
        }
    }

    /**
     * Get room state by event type
     *
     * GET /_matrix/client/v3/rooms/{roomId}/state/{eventType}
     *
     * Common event types:
     * - m.room.name: Room name
     * - m.room.topic: Room topic
     * - m.room.avatar: Room avatar
     * - m.room.canonical_alias: Room alias
     *
     * @param roomId Matrix room ID
     * @param eventType State event type
     * @return Result with state content map
     */
    suspend fun getRoomState(roomId: String, eventType: String): Result<Map<String, Any>> {
        return try {
            Timber.d("MatrixClient: Getting room state: $roomId/$eventType")

            val response = matrixApiService.getRoomState(roomId, eventType)

            if (response.isSuccessful) {
                val state = response.body()
                if (state != null) {
                    Timber.d("MatrixClient: Room state retrieved: $eventType")
                    Result.success(state)
                } else {
                    Timber.w("MatrixClient: Room state is null: $eventType")
                    Result.failure(Exception("Empty state response"))
                }
            } else {
                val errorBody = response.errorBody()?.string() ?: "Unknown error"
                Timber.e("MatrixClient: Failed to get room state: HTTP ${response.code()}: $errorBody")
                Result.failure(Exception("HTTP ${response.code()}: $errorBody"))
            }
        } catch (e: Exception) {
            Timber.e(e, "MatrixClient: Failed to get room state")
            Result.failure(e)
        }
    }

    /**
     * Get room name from state
     *
     * Helper method to retrieve room name from m.room.name state event.
     *
     * @param roomId Matrix room ID
     * @return Room name or null if not found
     */
    suspend fun getRoomName(roomId: String): String? {
        return try {
            val stateResult = getRoomState(roomId, "m.room.name")
            if (stateResult.isSuccess) {
                stateResult.getOrNull()?.get("name") as? String
            } else {
                null
            }
        } catch (e: Exception) {
            Timber.w(e, "MatrixClient: Failed to get room name")
            null
        }
    }

    /**
     * Get room by ID (checks if user has joined)
     *
     * Verifies if the user is a member of the room by checking joined_rooms.
     *
     * @param roomId Matrix room ID
     * @return Room ID if user is joined, null otherwise
     */
    suspend fun getRoom(roomId: String): String? {
        return try {
            Timber.d("MatrixClient: Checking if user is in room: $roomId")

            val response = matrixApiService.getJoinedRooms()

            if (response.isSuccessful) {
                val joinedRooms = response.body()?.joined_rooms ?: emptyList()
                if (joinedRooms.contains(roomId)) {
                    Timber.d("MatrixClient: User is member of room: $roomId")
                    roomId
                } else {
                    Timber.w("MatrixClient: User is not member of room: $roomId")
                    null
                }
            } else {
                Timber.e("MatrixClient: Failed to get joined rooms: HTTP ${response.code()}")
                null
            }
        } catch (e: Exception) {
            Timber.e(e, "MatrixClient: Failed to check room membership")
            null
        }
    }

    /**
     * Invite a user to a room
     *
     * POST /_matrix/client/v3/rooms/{roomId}/invite
     *
     * @param roomId Matrix room ID
     * @param userId User's Matrix ID to invite (e.g., "@user:daylink.local")
     * @return Result with success/failure status
     */
    suspend fun inviteUser(roomId: String, userId: String): Result<Unit> {
        return try {
            Timber.d("MatrixClient: Inviting user $userId to room $roomId")

            val request = MatrixInviteRequest(user_id = userId)
            val response = matrixApiService.inviteUser(roomId, request)

            if (response.isSuccessful) {
                Timber.i("MatrixClient: User invited successfully")
                Result.success(Unit)
            } else {
                val errorBody = response.errorBody()?.string() ?: "Unknown error"
                Timber.e("MatrixClient: Failed to invite user: HTTP ${response.code()}: $errorBody")
                Result.failure(Exception("HTTP ${response.code()}: $errorBody"))
            }
        } catch (e: Exception) {
            Timber.e(e, "MatrixClient: Failed to invite user")
            Result.failure(e)
        }
    }

    /**
     * Kick a user from a room
     *
     * POST /_matrix/client/v3/rooms/{roomId}/kick
     *
     * @param roomId Matrix room ID
     * @param userId User's Matrix ID to kick
     * @param reason Reason for kicking (optional)
     * @return Result with success/failure status
     */
    suspend fun kickUser(roomId: String, userId: String, reason: String? = null): Result<Unit> {
        return try {
            Timber.d("MatrixClient: Kicking user $userId from room $roomId")

            val request = MatrixKickRequest(user_id = userId, reason = reason)
            val response = matrixApiService.kickUser(roomId, request)

            if (response.isSuccessful) {
                Timber.i("MatrixClient: User kicked successfully")
                Result.success(Unit)
            } else {
                val errorBody = response.errorBody()?.string() ?: "Unknown error"
                Timber.e("MatrixClient: Failed to kick user: HTTP ${response.code()}: $errorBody")
                Result.failure(Exception("HTTP ${response.code()}: $errorBody"))
            }
        } catch (e: Exception) {
            Timber.e(e, "MatrixClient: Failed to kick user")
            Result.failure(e)
        }
    }

    /**
     * Get room members
     *
     * GET /_matrix/client/v3/rooms/{roomId}/members
     *
     * @param roomId Matrix room ID
     * @return List of member events
     */
    suspend fun getRoomMembers(roomId: String): Result<List<MatrixEvent>> {
        return try {
            Timber.d("MatrixClient: Getting room members: $roomId")

            val response = matrixApiService.getRoomMembers(roomId)

            if (response.isSuccessful) {
                val members = response.body()?.chunk ?: emptyList()
                Timber.d("MatrixClient: Retrieved ${members.size} members")
                Result.success(members)
            } else {
                val errorBody = response.errorBody()?.string() ?: "Unknown error"
                Timber.e("MatrixClient: Failed to get room members: HTTP ${response.code()}: $errorBody")
                Result.failure(Exception("HTTP ${response.code()}: $errorBody"))
            }
        } catch (e: Exception) {
            Timber.e(e, "MatrixClient: Failed to get room members")
            Result.failure(e)
        }
    }

    /**
     * Get room messages (paginated)
     *
     * GET /_matrix/client/v3/rooms/{roomId}/messages
     *
     * @param roomId Matrix room ID
     * @param from Pagination token (required)
     * @param limit Max messages to return
     * @param dir Direction (b=backwards/older, f=forwards/newer)
     * @return Result with messages response
     */
    suspend fun getRoomMessages(
        roomId: String,
        from: String,
        limit: Int = 50,
        dir: String = "b"
    ): Result<MatrixMessagesResponse> {
        return try {
            Timber.d("MatrixClient: Getting room messages: $roomId (from=$from, limit=$limit, dir=$dir)")

            val response = matrixApiService.getRoomMessages(roomId, from, dir, limit)

            if (response.isSuccessful) {
                val messages = response.body()
                if (messages != null) {
                    Timber.d("MatrixClient: Retrieved ${messages.chunk.size} messages")
                    Result.success(messages)
                } else {
                    Timber.w("MatrixClient: Messages response is null")
                    Result.failure(Exception("Empty messages response"))
                }
            } else {
                val errorBody = response.errorBody()?.string() ?: "Unknown error"
                Timber.e("MatrixClient: Failed to get messages: HTTP ${response.code()}: $errorBody")
                Result.failure(Exception("HTTP ${response.code()}: $errorBody"))
            }
        } catch (e: Exception) {
            Timber.e(e, "MatrixClient: Failed to get room messages")
            Result.failure(e)
        }
    }

    /**
     * Update room name
     *
     * PUT /_matrix/client/v3/rooms/{roomId}/state/m.room.name
     *
     * @param roomId Matrix room ID
     * @param name New room name
     * @return Result with event ID
     */
    suspend fun updateRoomName(roomId: String, name: String): Result<String> {
        return try {
            Timber.d("MatrixClient: Updating room name: $roomId -> $name")

            val body = mapOf("name" to name)
            val response = matrixApiService.updateRoomName(roomId, body)

            if (response.isSuccessful) {
                val eventId = response.body()?.event_id
                if (eventId != null) {
                    Timber.i("MatrixClient: Room name updated: $eventId")
                    Result.success(eventId)
                } else {
                    Result.failure(Exception("No event_id in response"))
                }
            } else {
                val errorBody = response.errorBody()?.string() ?: "Unknown error"
                Timber.e("MatrixClient: Failed to update room name: HTTP ${response.code()}: $errorBody")
                Result.failure(Exception("HTTP ${response.code()}: $errorBody"))
            }
        } catch (e: Exception) {
            Timber.e(e, "MatrixClient: Failed to update room name")
            Result.failure(e)
        }
    }

    /**
     * Update room topic
     *
     * PUT /_matrix/client/v3/rooms/{roomId}/state/m.room.topic
     *
     * @param roomId Matrix room ID
     * @param topic New room topic
     * @return Result with event ID
     */
    suspend fun updateRoomTopic(roomId: String, topic: String): Result<String> {
        return try {
            Timber.d("MatrixClient: Updating room topic: $roomId")

            val body = mapOf("topic" to topic)
            val response = matrixApiService.updateRoomTopic(roomId, body)

            if (response.isSuccessful) {
                val eventId = response.body()?.event_id
                if (eventId != null) {
                    Timber.i("MatrixClient: Room topic updated: $eventId")
                    Result.success(eventId)
                } else {
                    Result.failure(Exception("No event_id in response"))
                }
            } else {
                val errorBody = response.errorBody()?.string() ?: "Unknown error"
                Timber.e("MatrixClient: Failed to update room topic: HTTP ${response.code()}: $errorBody")
                Result.failure(Exception("HTTP ${response.code()}: $errorBody"))
            }
        } catch (e: Exception) {
            Timber.e(e, "MatrixClient: Failed to update room topic")
            Result.failure(e)
        }
    }

    /**
     * Extract room name from Matrix state
     *
     * Helper method to retrieve room name with fallback.
     *
     * @param roomId Matrix room ID
     * @return Room name or null if not found
     */
    suspend fun extractRoomName(roomId: String): String? {
        return try {
            getRoomName(roomId)
        } catch (e: Exception) {
            Timber.w(e, "MatrixClient: Failed to extract room name")
            null
        }
    }

    /**
     * Extract room topic from Matrix state
     *
     * Helper method to retrieve room topic.
     *
     * @param roomId Matrix room ID
     * @return Room topic or null if not found
     */
    suspend fun extractRoomTopic(roomId: String): String? {
        return try {
            val stateResult = getRoomState(roomId, "m.room.topic")
            if (stateResult.isSuccess) {
                stateResult.getOrNull()?.get("topic") as? String
            } else {
                null
            }
        } catch (e: Exception) {
            Timber.w(e, "MatrixClient: Failed to extract room topic")
            null
        }
    }
}
