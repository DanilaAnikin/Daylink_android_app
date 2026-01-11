// data/chat/remote/MatrixApiService.kt
package com.daylink.app.data.chat.remote

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import retrofit2.Response
import retrofit2.http.*

/**
 * Matrix Client-Server API v3 Retrofit Interface
 *
 * Direct HTTP API interface to Matrix Synapse homeserver at `/_matrix/client/v3/`.
 * Implements the Matrix Client-Server API specification for chat operations.
 *
 * ## Feature 096: Android Chat Frontend
 * Real Matrix API implementation - NO Matrix Rust SDK dependency.
 * Backend uses direct HTTP calls to Synapse, Android should do the same.
 *
 * ## Matrix Homeserver
 * - Base URL: `https://matrix.daylink.local`
 * - Server Name: `daylink.local`
 * - Authentication: Bearer token in Authorization header
 *
 * ## Reference
 * Backend implementation: `/daylink/apps/backend/src/services/matrix_client.py`
 * Matrix spec: https://spec.matrix.org/v1.11/client-server-api/
 *
 * ## Endpoints Implemented
 * - Room Creation: POST /_matrix/client/v3/createRoom
 * - Room Join: POST /_matrix/client/v3/rooms/{roomId}/join
 * - Room State: GET /_matrix/client/v3/rooms/{roomId}/state/{eventType}
 * - Room Members: GET /_matrix/client/v3/rooms/{roomId}/members
 * - Room Invite: POST /_matrix/client/v3/rooms/{roomId}/invite
 * - Room Kick: POST /_matrix/client/v3/rooms/{roomId}/kick
 * - Room Update: PUT /_matrix/client/v3/rooms/{roomId}/state/{eventType}
 * - Send Message: PUT /_matrix/client/v3/rooms/{roomId}/send/m.room.message/{txnId}
 * - Get Messages: GET /_matrix/client/v3/rooms/{roomId}/messages
 * - Sync: GET /_matrix/client/v3/sync
 * - Joined Rooms: GET /_matrix/client/v3/joined_rooms
 */
interface MatrixApiService {

    // ============================================================================
    // Authentication
    // ============================================================================

    /**
     * Login to Matrix homeserver with JWT/OIDC token
     *
     * POST /_matrix/client/v3/login
     *
     * ## Request Body
     * ```json
     * {
     *   "type": "m.login.jwt",
     *   "token": "eyJhbGciOiJSUzI1NiIsInR5cCI6IkpXVCJ9...",
     *   "device_id": "ANDROID_DEVICE_123",
     *   "initial_device_display_name": "Daylink Android"
     * }
     * ```
     *
     * ## Response
     * ```json
     * {
     *   "user_id": "@user:daylink.local",
     *   "access_token": "syt_abc123...",
     *   "device_id": "ANDROID_DEVICE_123",
     *   "home_server": "daylink.local"
     * }
     * ```
     *
     * @param request Login request with JWT token
     * @return Response with Matrix credentials
     */
    @POST("/_matrix/client/v3/login")
    @Headers("Content-Type: application/json")
    suspend fun login(
        @Body request: MatrixLoginRequest
    ): Response<MatrixLoginResponse>

    // ============================================================================
    // Room Management
    // ============================================================================

    /**
     * Create a new Matrix room
     *
     * POST /_matrix/client/v3/createRoom
     *
     * ## Request Body
     * ```json
     * {
     *   "name": "Room Name",
     *   "topic": "Room Topic",
     *   "preset": "private_chat",
     *   "visibility": "private",
     *   "invite": ["@user:daylink.local"],
     *   "power_level_content_override": { ... },
     *   "initial_state": [ ... ]
     * }
     * ```
     *
     * ## Response
     * ```json
     * {
     *   "room_id": "!abc123:daylink.local"
     * }
     * ```
     *
     * @param body Room creation parameters
     * @return Response with room_id
     */
    @POST("/_matrix/client/v3/createRoom")
    @Headers("Content-Type: application/json")
    suspend fun createRoom(
        @Body body: MatrixCreateRoomRequest
    ): Response<MatrixCreateRoomResponse>

    /**
     * Join a Matrix room
     *
     * POST /_matrix/client/v3/rooms/{roomId}/join
     *
     * @param roomId Matrix room ID (e.g., "!abc123:daylink.local")
     * @return Response (empty body on success)
     */
    @POST("/_matrix/client/v3/rooms/{roomId}/join")
    suspend fun joinRoom(
        @Path("roomId") roomId: String
    ): Response<Unit>

    /**
     * List all rooms the user has joined
     *
     * GET /_matrix/client/v3/joined_rooms
     *
     * ## Response
     * ```json
     * {
     *   "joined_rooms": ["!room1:daylink.local", "!room2:daylink.local"]
     * }
     * ```
     *
     * @return Response with list of joined room IDs
     */
    @GET("/_matrix/client/v3/joined_rooms")
    suspend fun getJoinedRooms(): Response<MatrixJoinedRoomsResponse>

    /**
     * Get room state events
     *
     * GET /_matrix/client/v3/rooms/{roomId}/state/{eventType}
     *
     * ## Examples
     * - Room name: GET /rooms/{roomId}/state/m.room.name
     * - Room topic: GET /rooms/{roomId}/state/m.room.topic
     * - Room avatar: GET /rooms/{roomId}/state/m.room.avatar
     *
     * @param roomId Matrix room ID
     * @param eventType State event type (e.g., "m.room.name")
     * @param stateKey Optional state key (empty string for default)
     * @return Response with state event content (generic map)
     */
    @GET("/_matrix/client/v3/rooms/{roomId}/state/{eventType}")
    suspend fun getRoomState(
        @Path("roomId") roomId: String,
        @Path("eventType") eventType: String,
        @Query("state_key") stateKey: String? = null
    ): Response<Map<String, Any>>

    /**
     * Get all state events for a room
     *
     * GET /_matrix/client/v3/rooms/{roomId}/state
     *
     * @param roomId Matrix room ID
     * @return Response with list of state events
     */
    @GET("/_matrix/client/v3/rooms/{roomId}/state")
    suspend fun getAllRoomState(
        @Path("roomId") roomId: String
    ): Response<List<Map<String, Any>>>

    /**
     * Update room name
     *
     * PUT /_matrix/client/v3/rooms/{roomId}/state/m.room.name
     *
     * @param roomId Matrix room ID
     * @param body Request body with "name" field
     * @return Response with event_id
     */
    @PUT("/_matrix/client/v3/rooms/{roomId}/state/m.room.name")
    @Headers("Content-Type: application/json")
    suspend fun updateRoomName(
        @Path("roomId") roomId: String,
        @Body body: Map<String, String>
    ): Response<MatrixEventIdResponse>

    /**
     * Update room topic
     *
     * PUT /_matrix/client/v3/rooms/{roomId}/state/m.room.topic
     *
     * @param roomId Matrix room ID
     * @param body Request body with "topic" field
     * @return Response with event_id
     */
    @PUT("/_matrix/client/v3/rooms/{roomId}/state/m.room.topic")
    @Headers("Content-Type: application/json")
    suspend fun updateRoomTopic(
        @Path("roomId") roomId: String,
        @Body body: Map<String, String>
    ): Response<MatrixEventIdResponse>

    // ============================================================================
    // Room Membership
    // ============================================================================

    /**
     * Get room members
     *
     * GET /_matrix/client/v3/rooms/{roomId}/members
     *
     * ## Response
     * ```json
     * {
     *   "chunk": [
     *     {
     *       "type": "m.room.member",
     *       "state_key": "@user:daylink.local",
     *       "content": {
     *         "membership": "join",
     *         "displayname": "User Name"
     *       }
     *     }
     *   ]
     * }
     * ```
     *
     * @param roomId Matrix room ID
     * @return Response with list of member events
     */
    @GET("/_matrix/client/v3/rooms/{roomId}/members")
    suspend fun getRoomMembers(
        @Path("roomId") roomId: String
    ): Response<MatrixChunkResponse>

    /**
     * Invite user to room
     *
     * POST /_matrix/client/v3/rooms/{roomId}/invite
     *
     * @param roomId Matrix room ID
     * @param body Request body with "user_id" field
     * @return Response (empty body on success)
     */
    @POST("/_matrix/client/v3/rooms/{roomId}/invite")
    @Headers("Content-Type: application/json")
    suspend fun inviteUser(
        @Path("roomId") roomId: String,
        @Body body: MatrixInviteRequest
    ): Response<Unit>

    /**
     * Kick user from room
     *
     * POST /_matrix/client/v3/rooms/{roomId}/kick
     *
     * @param roomId Matrix room ID
     * @param body Request body with "user_id" and optional "reason"
     * @return Response (empty body on success)
     */
    @POST("/_matrix/client/v3/rooms/{roomId}/kick")
    @Headers("Content-Type: application/json")
    suspend fun kickUser(
        @Path("roomId") roomId: String,
        @Body body: MatrixKickRequest
    ): Response<Unit>

    // ============================================================================
    // Messaging
    // ============================================================================

    /**
     * Send a message to a room
     *
     * PUT /_matrix/client/v3/rooms/{roomId}/send/m.room.message/{txnId}
     *
     * ## Request Body
     * ```json
     * {
     *   "msgtype": "m.text",
     *   "body": "Message text",
     *   "format": "org.matrix.custom.html",
     *   "formatted_body": "<p>Message HTML</p>"
     * }
     * ```
     *
     * ## Response
     * ```json
     * {
     *   "event_id": "$event123:daylink.local"
     * }
     * ```
     *
     * @param roomId Matrix room ID
     * @param txnId Transaction ID (unique per message for idempotency)
     * @param body Message content
     * @return Response with event_id
     */
    @PUT("/_matrix/client/v3/rooms/{roomId}/send/m.room.message/{txnId}")
    @Headers("Content-Type: application/json")
    suspend fun sendMessage(
        @Path("roomId") roomId: String,
        @Path("txnId") txnId: String,
        @Body body: MatrixMessageContent
    ): Response<MatrixEventIdResponse>

    /**
     * Get message history for a room
     *
     * GET /_matrix/client/v3/rooms/{roomId}/messages
     *
     * ## Query Parameters
     * - `from`: Pagination token (from previous response's `end` field)
     * - `to`: Optional end token
     * - `dir`: Direction (`b` = backwards/older, `f` = forwards/newer)
     * - `limit`: Max messages to return (default 50)
     *
     * ## Response
     * ```json
     * {
     *   "start": "token1",
     *   "end": "token2",
     *   "chunk": [
     *     {
     *       "type": "m.room.message",
     *       "event_id": "$event1",
     *       "sender": "@user:daylink.local",
     *       "content": {
     *         "msgtype": "m.text",
     *         "body": "Hello"
     *       },
     *       "origin_server_ts": 1234567890000
     *     }
     *   ]
     * }
     * ```
     *
     * @param roomId Matrix room ID
     * @param from Pagination token (required)
     * @param dir Direction (b=backwards, f=forwards)
     * @param limit Max messages to return
     * @param to Optional end token
     * @return Response with message events and pagination tokens
     */
    @GET("/_matrix/client/v3/rooms/{roomId}/messages")
    suspend fun getRoomMessages(
        @Path("roomId") roomId: String,
        @Query("from") from: String,
        @Query("dir") dir: String = "b",
        @Query("limit") limit: Int = 50,
        @Query("to") to: String? = null
    ): Response<MatrixMessagesResponse>

    // ============================================================================
    // Sync
    // ============================================================================

    /**
     * Sync with homeserver (long polling)
     *
     * GET /_matrix/client/v3/sync
     *
     * ## Query Parameters
     * - `since`: Sync token from previous response (omit for initial sync)
     * - `timeout`: Long polling timeout in milliseconds (default 30000)
     * - `filter`: Optional filter ID
     * - `full_state`: Return full state (default false)
     * - `set_presence`: Set user presence (online, offline, unavailable)
     *
     * ## Response
     * ```json
     * {
     *   "next_batch": "s123_456_...",
     *   "rooms": {
     *     "join": {
     *       "!roomId:daylink.local": {
     *         "timeline": {
     *           "events": [...],
     *           "limited": false,
     *           "prev_batch": "t123_456_..."
     *         },
     *         "state": {
     *           "events": [...]
     *         },
     *         "ephemeral": {
     *           "events": [...]
     *         }
     *       }
     *     },
     *     "invite": { ... },
     *     "leave": { ... }
     *   }
     * }
     * ```
     *
     * @param since Sync token from previous response (null for initial sync)
     * @param timeout Long polling timeout in milliseconds
     * @param filter Optional filter ID
     * @param fullState Return full state (default false)
     * @param setPresence Set user presence (online, offline, unavailable)
     * @return Response with sync data
     */
    @GET("/_matrix/client/v3/sync")
    suspend fun sync(
        @Query("since") since: String? = null,
        @Query("timeout") timeout: Long = 30000,
        @Query("filter") filter: String? = null,
        @Query("full_state") fullState: Boolean = false,
        @Query("set_presence") setPresence: String? = null
    ): Response<MatrixSyncResponse>
}

// ============================================================================
// Request/Response Data Classes
// ============================================================================

/**
 * Matrix login request body
 */
@Serializable
data class MatrixLoginRequest(
    val type: String, // "m.login.jwt", "m.login.token", "org.matrix.login.jwt"
    val token: String, // OIDC ID token
    val device_id: String? = null,
    val initial_device_display_name: String? = null
)

/**
 * Matrix login response
 */
@Serializable
data class MatrixLoginResponse(
    val user_id: String,
    val access_token: String,
    val device_id: String,
    val home_server: String? = null
)

/**
 * Matrix createRoom request body
 */
@Serializable
data class MatrixCreateRoomRequest(
    val name: String,
    val topic: String? = null,
    val preset: String = "private_chat", // private_chat, public_chat, trusted_private_chat
    val visibility: String = "private", // private, public
    val invite: List<String>? = null,
    val power_level_content_override: JsonElement? = null,
    val initial_state: List<JsonElement>? = null,
    val creation_content: Map<String, String>? = null // For spaces: {"type": "m.space"}
)

/**
 * Matrix createRoom response
 */
@Serializable
data class MatrixCreateRoomResponse(
    val room_id: String
)

/**
 * Matrix joined_rooms response
 */
@Serializable
data class MatrixJoinedRoomsResponse(
    val joined_rooms: List<String>
)

/**
 * Generic response with event_id
 */
@Serializable
data class MatrixEventIdResponse(
    val event_id: String
)

/**
 * Matrix invite request
 */
@Serializable
data class MatrixInviteRequest(
    val user_id: String
)

/**
 * Matrix kick request
 */
@Serializable
data class MatrixKickRequest(
    val user_id: String,
    val reason: String? = null
)

/**
 * Matrix message content
 */
@Serializable
data class MatrixMessageContent(
    val msgtype: String = "m.text", // m.text, m.image, m.file, etc.
    val body: String,
    val format: String? = null, // org.matrix.custom.html
    val formatted_body: String? = null
)

/**
 * Matrix messages response (pagination)
 */
@Serializable
data class MatrixMessagesResponse(
    val start: String,
    val end: String?,
    val chunk: List<MatrixEvent>
)

/**
 * Matrix chunk response (used for members, etc.)
 */
@Serializable
data class MatrixChunkResponse(
    val chunk: List<MatrixEvent>
)

/**
 * Generic Matrix event
 */
@Serializable
data class MatrixEvent(
    val type: String,
    val event_id: String? = null,
    val sender: String? = null,
    val state_key: String? = null,
    val content: JsonElement,
    val origin_server_ts: Long? = null,
    val unsigned: JsonElement? = null
)

/**
 * Matrix sync response
 */
@Serializable
data class MatrixSyncResponse(
    val next_batch: String,
    val rooms: MatrixRooms? = null,
    val presence: MatrixPresence? = null,
    val account_data: MatrixAccountData? = null,
    val to_device: MatrixToDevice? = null,
    val device_lists: MatrixDeviceLists? = null,
    val device_one_time_keys_count: Map<String, Int>? = null
)

/**
 * Matrix rooms in sync response
 */
@Serializable
data class MatrixRooms(
    val join: Map<String, MatrixJoinedRoom>? = null,
    val invite: Map<String, MatrixInvitedRoom>? = null,
    val leave: Map<String, MatrixLeftRoom>? = null
)

/**
 * Joined room data in sync response
 */
@Serializable
data class MatrixJoinedRoom(
    val timeline: MatrixTimeline? = null,
    val state: MatrixState? = null,
    val ephemeral: MatrixEphemeral? = null,
    val account_data: MatrixAccountData? = null,
    val unread_notifications: MatrixUnreadNotifications? = null,
    val summary: MatrixRoomSummary? = null
)

/**
 * Invited room data in sync response
 */
@Serializable
data class MatrixInvitedRoom(
    val invite_state: MatrixInviteState? = null
)

/**
 * Left room data in sync response
 */
@Serializable
data class MatrixLeftRoom(
    val timeline: MatrixTimeline? = null,
    val state: MatrixState? = null
)

/**
 * Timeline events
 */
@Serializable
data class MatrixTimeline(
    val events: List<MatrixEvent>,
    val limited: Boolean = false,
    val prev_batch: String? = null
)

/**
 * State events
 */
@Serializable
data class MatrixState(
    val events: List<MatrixEvent>
)

/**
 * Ephemeral events (typing, receipts)
 */
@Serializable
data class MatrixEphemeral(
    val events: List<MatrixEvent>
)

/**
 * Invite state events
 */
@Serializable
data class MatrixInviteState(
    val events: List<MatrixEvent>
)

/**
 * Presence events
 */
@Serializable
data class MatrixPresence(
    val events: List<MatrixEvent>
)

/**
 * Account data events
 */
@Serializable
data class MatrixAccountData(
    val events: List<MatrixEvent>
)

/**
 * To-device events
 */
@Serializable
data class MatrixToDevice(
    val events: List<MatrixEvent>
)

/**
 * Device lists (for E2EE)
 */
@Serializable
data class MatrixDeviceLists(
    val changed: List<String>? = null,
    val left: List<String>? = null
)

/**
 * Unread notification counts
 */
@Serializable
data class MatrixUnreadNotifications(
    val highlight_count: Int? = null,
    val notification_count: Int? = null
)

/**
 * Room summary (heroes for display name calculation)
 */
@Serializable
data class MatrixRoomSummary(
    val m_heroes: List<String>? = null,
    val m_joined_member_count: Int? = null,
    val m_invited_member_count: Int? = null
)
