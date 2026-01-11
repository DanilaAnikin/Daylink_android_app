// domain/chat/usecase/CreateRoomUseCase.kt
package com.daylink.app.domain.chat.usecase

import androidx.annotation.Keep
import com.daylink.app.data.chat.entity.ChatRoomEntity
import com.daylink.app.data.chat.remote.MatrixClient
import com.daylink.app.data.chat.repository.ChatRoomRepository
import com.daylink.app.network.ChatApiService
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerialName
import timber.log.Timber
import java.util.UUID
import javax.inject.Inject

/**
 * Use case for creating chat rooms
 *
 * Orchestrates room creation through both Matrix SDK and backend API.
 * Follows the dual-write pattern to ensure data consistency.
 *
 * ## Feature 096: Android Chat Frontend - Phase 4
 * Room creation and management with workspace scope.
 *
 * ## Flow
 * 1. Validate input (name required, topic optional)
 * 2. Call Matrix SDK createRoom (TODO: awaiting SDK implementation)
 * 3. Call backend API POST /api/v1/applications/chat/rooms
 * 4. Save room to local database via repository
 * 5. Return created room entity
 *
 * ## Backend API
 * - Endpoint: POST /api/v1/applications/chat/rooms
 * - Headers: X-Workspace-Id
 * - Request: CreateRoomRequest(name, topic, spaceId)
 * - Response: RoomInfo with Matrix room ID
 *
 * ## Validation
 * - name: Required, max 200 characters
 * - topic: Optional, max 500 characters
 * - workspaceId: Required UUID
 * - spaceId: Optional UUID
 *
 * @see ChatRoomRepository
 * @see MatrixClient
 * @see ChatApiService
 */
class CreateRoomUseCase @Inject constructor(
    private val matrixClient: MatrixClient,
    private val chatApiService: ChatApiService,
    private val chatRoomRepository: ChatRoomRepository
) {

    /**
     * Create a new chat room with optimistic update (T055)
     *
     * Optimistic update flow:
     * 1. Generate temporary UUID and create local room entity
     * 2. Insert to database immediately (UI updates instantly)
     * 3. Call Matrix SDK (placeholder)
     * 4. Call backend API to get real room ID
     * 5. Update local entity with real IDs from server
     *
     * @param workspaceId Workspace UUID
     * @param name Room name (required, max 200 chars)
     * @param topic Room topic (optional, max 500 chars)
     * @param spaceId Optional space UUID for room organization
     * @param retentionPolicyDays Message retention in days (optional)
     * @return Result with created ChatRoomEntity or error
     */
    suspend operator fun invoke(
        workspaceId: String,
        name: String,
        topic: String? = null,
        spaceId: String? = null,
        retentionPolicyDays: Int? = null
    ): Result<ChatRoomEntity> {
        return try {
            Timber.d("CreateRoomUseCase: Creating room '$name' in workspace $workspaceId")

            // Validate input
            require(name.isNotBlank()) { "Room name cannot be empty" }
            require(name.length <= 200) { "Room name max 200 characters" }
            topic?.let { require(it.length <= 500) { "Room topic max 500 characters" } }

            // Optimistic update (T055): Create temporary room entity
            val now = System.currentTimeMillis()
            val tempRoomId = UUID.randomUUID().toString()
            val tempMatrixRoomId = "!temp_${UUID.randomUUID()}:daylink.local"

            val optimisticRoom = ChatRoomEntity(
                id = tempRoomId,
                matrixRoomId = tempMatrixRoomId,
                workspaceId = workspaceId,
                spaceId = spaceId,
                name = name,
                topic = topic,
                roomType = if (spaceId != null) "space" else "workspace",
                memberCount = 1, // Creator is first member
                unreadCount = 0,
                lastActivity = now,
                lastMessagePreview = null,
                createdAt = now,
                updatedAt = now,
                lastSyncedAt = null // null indicates pending server confirmation
            )

            // Insert optimistic entity (UI updates immediately)
            chatRoomRepository.insertOrUpdateRoom(optimisticRoom)
            Timber.d("CreateRoomUseCase: Optimistic room inserted: $tempRoomId")

            // Step 1: Create room in Matrix (placeholder - T048)
            // TODO: Implement Matrix SDK room creation when SDK is ready
            // val matrixRoomId = matrixClient.createRoom(
            //     name = name,
            //     topic = topic
            // ).getOrThrow()

            // Step 2: Create room via backend API
            val request = CreateRoomRequest(
                name = name,
                topic = topic,
                spaceId = spaceId,
                retentionPolicyDays = retentionPolicyDays
            )

            val response = chatApiService.createRoom(
                workspaceId = workspaceId,
                request = request
            )

            if (!response.isSuccessful) {
                val errorBody = response.errorBody()?.string()
                Timber.e("CreateRoomUseCase: Backend API failed: ${response.code()} - $errorBody")

                // Rollback optimistic update on failure
                chatRoomRepository.deleteRoom(tempRoomId)
                Timber.d("CreateRoomUseCase: Rolled back optimistic room")

                return Result.failure(Exception("Failed to create room: ${response.message()}"))
            }

            val roomInfo = response.body()
                ?: return Result.failure(Exception("Empty response from server"))

            // Debug: Log all fields to understand what the backend is returning
            Timber.d("CreateRoomUseCase: Raw response fields - id=${roomInfo.id}, roomIdSnakeCase=${roomInfo.roomIdSnakeCase}, matrixRoomIdLegacy=${roomInfo.matrixRoomIdLegacy}, matrixRoomIdCamel=${roomInfo.matrixRoomIdCamel}, roomIdCamel=${roomInfo.roomIdCamel}, name=${roomInfo.name}")

            Timber.d("CreateRoomUseCase: Backend room created: ${roomInfo.getOrGenerateId()}")

            // Step 3: Delete temporary room and insert real room
            chatRoomRepository.deleteRoom(tempRoomId)

            val realRoom = ChatRoomEntity(
                id = roomInfo.getOrGenerateId(), // Use backend ID or generate from Matrix room ID
                matrixRoomId = roomInfo.matrixRoomId,
                workspaceId = workspaceId,
                spaceId = spaceId,
                name = name,
                topic = topic,
                roomType = if (spaceId != null) "space" else "workspace",
                memberCount = 1,
                unreadCount = 0,
                lastActivity = now,
                lastMessagePreview = null,
                createdAt = now,
                updatedAt = now,
                lastSyncedAt = now // Confirmed by server
            )

            chatRoomRepository.insertOrUpdateRoom(realRoom)
            Timber.d("CreateRoomUseCase: Real room saved to local database")

            Result.success(realRoom)
        } catch (e: Exception) {
            Timber.e(e, "CreateRoomUseCase: Failed to create room")
            Result.failure(e)
        }
    }
}

/**
 * Backend API request model for room creation
 *
 * Maps to CreateRoomRequest schema in backend.
 */
@Serializable
data class CreateRoomRequest(
    @SerialName("name")
    val name: String,

    @SerialName("topic")
    val topic: String? = null,

    @SerialName("space_id")
    val spaceId: String? = null,

    @SerialName("retention_policy_days")
    val retentionPolicyDays: Int? = null
)

/**
 * Backend API response model for room creation
 *
 * Maps to RoomInfo schema in backend.
 * Handles multiple backend formats by trying all possible Matrix room ID field names.
 *
 * IMPORTANT: If all fields are null, check the raw JSON response - the backend
 * may be using a different field name that isn't mapped here.
 */
@Keep
@Serializable
data class RoomInfo(
    @SerialName("id")
    val id: String? = null,

    // Try all possible room_id variations
    @SerialName("room_id")
    val roomIdSnakeCase: String? = null,

    @SerialName("matrix_room_id")
    val matrixRoomIdLegacy: String? = null,

    @SerialName("matrixRoomId")
    val matrixRoomIdCamel: String? = null,

    @SerialName("roomId")
    val roomIdCamel: String? = null,

    // Workspace and space IDs
    @SerialName("workspace_id")
    val workspaceIdSnakeCase: String? = null,

    @SerialName("workspaceId")
    val workspaceIdCamel: String? = null,

    @SerialName("space_id")
    val spaceIdSnakeCase: String? = null,

    @SerialName("spaceId")
    val spaceIdCamel: String? = null,

    // Room metadata
    @SerialName("name")
    val name: String,

    @SerialName("topic")
    val topic: String? = null,

    @SerialName("member_count")
    val memberCountSnakeCase: Int? = null,

    @SerialName("memberCount")
    val memberCountCamel: Int? = null,

    @SerialName("created_at")
    val createdAtSnakeCase: String? = null,

    @SerialName("createdAt")
    val createdAtCamel: String? = null
) {
    /**
     * Get workspace ID from either snake_case or camelCase
     */
    val workspaceId: String
        get() = workspaceIdSnakeCase ?: workspaceIdCamel ?: ""

    /**
     * Get space ID from either snake_case or camelCase
     */
    val spaceId: String?
        get() = spaceIdSnakeCase ?: spaceIdCamel

    /**
     * Get member count from either snake_case or camelCase
     */
    val memberCount: Int
        get() = memberCountSnakeCase ?: memberCountCamel ?: 0

    /**
     * Get created_at timestamp from either snake_case or camelCase
     */
    val createdAt: String
        get() = createdAtSnakeCase ?: createdAtCamel ?: ""

    /**
     * Get Matrix room ID from any of the possible field name variations
     */
    val matrixRoomId: String
        get() = roomIdSnakeCase
            ?: matrixRoomIdLegacy
            ?: matrixRoomIdCamel
            ?: roomIdCamel
            ?: throw IllegalStateException(
                "No Matrix room ID in response. Available fields: " +
                "id=$id, roomIdSnakeCase=$roomIdSnakeCase, matrixRoomIdLegacy=$matrixRoomIdLegacy, " +
                "matrixRoomIdCamel=$matrixRoomIdCamel, roomIdCamel=$roomIdCamel, name=$name"
            )

    /**
     * Get or generate room UUID
     *
     * Uses backend-provided id if available (new format),
     * otherwise generates a deterministic UUID from the Matrix room ID.
     */
    fun getOrGenerateId(): String {
        return id ?: java.util.UUID.nameUUIDFromBytes(matrixRoomId.toByteArray()).toString()
    }
}
