// domain/chat/usecase/AddMemberUseCase.kt
package com.daylink.app.domain.chat.usecase

import com.daylink.app.data.chat.entity.RoomMembershipEntity
import com.daylink.app.data.chat.remote.MatrixClient
import com.daylink.app.data.chat.repository.RoomMemberRepository
import com.daylink.app.network.ChatApiService
import timber.log.Timber
import javax.inject.Inject

/**
 * Use case for adding members to chat rooms
 *
 * Orchestrates member addition through both Matrix SDK and backend API.
 * Follows the dual-write pattern to ensure data consistency.
 *
 * ## Feature 096: Android Chat Frontend - Phase 6 (T069)
 * Room member management with admin role checks and Matrix sync.
 *
 * ## Flow
 * 1. Validate inputs (roomId, userMatrixId, displayName)
 * 2. Check if user is already a member
 * 3. Call Matrix SDK invite (TODO: awaiting SDK implementation)
 * 4. Call backend API POST /api/v1/applications/chat/rooms/{roomId}/members
 * 5. Save membership to local database via repository
 * 6. Return created membership entity
 *
 * ## Backend API
 * - Endpoint: POST /api/v1/applications/chat/rooms/{roomId}/members
 * - Request: AddMemberRequest(userMatrixId, role)
 * - Response: MemberInfo with membership details
 *
 * ## Validation
 * - roomId: Required UUID
 * - userMatrixId: Required Matrix ID (e.g., "@user:daylink.local")
 * - userDisplayName: Required
 * - role: Must be "admin", "moderator", or "member"
 *
 * @see RoomMemberRepository
 * @see MatrixClient
 * @see ChatApiService
 */
class AddMemberUseCase @Inject constructor(
    private val matrixClient: MatrixClient,
    private val chatApiService: ChatApiService,
    private val roomMemberRepository: RoomMemberRepository
) {
    /**
     * Add a member to a chat room
     *
     * @param roomId Room UUID
     * @param matrixRoomId Matrix room ID (e.g., "!abc123:daylink.local")
     * @param userMatrixId User's Matrix ID to invite (e.g., "@user:daylink.local")
     * @param userDisplayName User's display name
     * @param userAvatarUrl User's avatar URL (optional)
     * @param role Member role ("admin", "moderator", "member")
     * @return Result with created RoomMembershipEntity or error
     */
    suspend operator fun invoke(
        roomId: String,
        matrixRoomId: String,
        userMatrixId: String,
        userDisplayName: String,
        userAvatarUrl: String? = null,
        role: String = "member"
    ): Result<RoomMembershipEntity> {
        return try {
            Timber.d("AddMemberUseCase: Adding member $userMatrixId to room $roomId")

            // Validate input
            require(roomId.isNotBlank()) { "Room ID cannot be empty" }
            require(matrixRoomId.isNotBlank()) { "Matrix room ID cannot be empty" }
            require(userMatrixId.isNotBlank()) { "User Matrix ID cannot be empty" }
            require(userDisplayName.isNotBlank()) { "User display name cannot be empty" }
            require(role in listOf("admin", "moderator", "member")) {
                "Invalid role: $role. Must be 'admin', 'moderator', or 'member'"
            }

            // Check if user is already a member
            val existingMembership = roomMemberRepository.getMemberByUser(roomId, userMatrixId)
            if (existingMembership != null) {
                Timber.w("AddMemberUseCase: User $userMatrixId is already a member of room $roomId")
                return Result.failure(Exception("User is already a member of this room"))
            }

            // Step 1: Invite user via Matrix SDK (placeholder)
            // TODO: Implement Matrix SDK invite when SDK is ready
            // val inviteResult = matrixClient.inviteUser(
            //     roomId = matrixRoomId,
            //     userId = userMatrixId
            // )
            // if (inviteResult.isFailure) {
            //     Timber.e("AddMemberUseCase: Matrix invite failed")
            //     return Result.failure(inviteResult.exceptionOrNull() ?: Exception("Matrix invite failed"))
            // }

            // Step 2: Add member via backend API
            val request = AddMemberRequest(
                userMatrixId = userMatrixId,
                role = role
            )

            val response = chatApiService.addRoomMember(
                roomId = roomId,
                request = request
            )

            if (!response.isSuccessful) {
                val errorBody = response.errorBody()?.string()
                Timber.e("AddMemberUseCase: Backend API failed: ${response.code()} - $errorBody")
                return Result.failure(Exception("Failed to add member: ${response.message()}"))
            }

            val memberInfo = response.body()
                ?: return Result.failure(Exception("Empty response from server"))

            Timber.d("AddMemberUseCase: Backend member added: ${memberInfo.userMatrixId}")

            // Step 3: Save membership to local database
            val membershipResult = roomMemberRepository.addMember(
                roomId = roomId,
                userMatrixId = userMatrixId,
                userDisplayName = userDisplayName,
                userAvatarUrl = userAvatarUrl,
                role = role
            )

            if (membershipResult.isFailure) {
                Timber.e("AddMemberUseCase: Failed to save membership to local database")
                return membershipResult
            }

            val membership = membershipResult.getOrThrow()
            Timber.d("AddMemberUseCase: Member added successfully")

            Result.success(membership)
        } catch (e: Exception) {
            Timber.e(e, "AddMemberUseCase: Failed to add member")
            Result.failure(e)
        }
    }
}

/**
 * Backend API request model for adding room member
 *
 * Maps to AddMemberRequest schema in backend.
 */
@kotlinx.serialization.Serializable
data class AddMemberRequest(
    @kotlinx.serialization.SerialName("user_matrix_id")
    val userMatrixId: String,

    @kotlinx.serialization.SerialName("role")
    val role: String = "member"
)

/**
 * Backend API response model for member info
 *
 * Maps to MemberInfo schema in backend.
 */
@kotlinx.serialization.Serializable
data class MemberInfo(
    @kotlinx.serialization.SerialName("user_matrix_id")
    val userMatrixId: String,

    @kotlinx.serialization.SerialName("user_display_name")
    val userDisplayName: String,

    @kotlinx.serialization.SerialName("user_avatar_url")
    val userAvatarUrl: String?,

    @kotlinx.serialization.SerialName("role")
    val role: String,

    @kotlinx.serialization.SerialName("joined_at")
    val joinedAt: String
)
