// domain/chat/usecase/RemoveMemberUseCase.kt
package com.daylink.app.domain.chat.usecase

import com.daylink.app.data.chat.remote.MatrixClient
import com.daylink.app.data.chat.repository.RoomMemberRepository
import com.daylink.app.network.ChatApiService
import timber.log.Timber
import javax.inject.Inject

/**
 * Use case for removing members from chat rooms
 *
 * Orchestrates member removal through both Matrix SDK and backend API.
 * Follows the dual-write pattern to ensure data consistency.
 *
 * ## Feature 096: Android Chat Frontend - Phase 6 (T070)
 * Room member management with admin role checks and Matrix sync.
 *
 * ## Flow
 * 1. Validate inputs (roomId, userMatrixId)
 * 2. Check if user is a member
 * 3. Call Matrix SDK kick (TODO: awaiting SDK implementation)
 * 4. Call backend API DELETE /api/v1/applications/chat/rooms/{roomId}/members/{userId}
 * 5. Delete membership from local database via repository
 * 6. Return success result
 *
 * ## Backend API
 * - Endpoint: DELETE /api/v1/applications/chat/rooms/{roomId}/members/{userId}
 * - Response: 204 No Content on success
 *
 * ## Validation
 * - roomId: Required UUID
 * - userMatrixId: Required Matrix ID (e.g., "@user:daylink.local")
 * - User must be a member of the room
 *
 * ## Permissions
 * - Only admins/moderators can remove other members
 * - Any member can remove themselves (leave room)
 *
 * @see RoomMemberRepository
 * @see MatrixClient
 * @see ChatApiService
 */
class RemoveMemberUseCase @Inject constructor(
    private val matrixClient: MatrixClient,
    private val chatApiService: ChatApiService,
    private val roomMemberRepository: RoomMemberRepository
) {
    /**
     * Remove a member from a chat room
     *
     * @param roomId Room UUID
     * @param matrixRoomId Matrix room ID (e.g., "!abc123:daylink.local")
     * @param userMatrixId User's Matrix ID to remove (e.g., "@user:daylink.local")
     * @param currentUserMatrixId Current user's Matrix ID (for permission check)
     * @return Result with success/failure
     */
    suspend operator fun invoke(
        roomId: String,
        matrixRoomId: String,
        userMatrixId: String,
        currentUserMatrixId: String
    ): Result<Unit> {
        return try {
            Timber.d("RemoveMemberUseCase: Removing member $userMatrixId from room $roomId")

            // Validate input
            require(roomId.isNotBlank()) { "Room ID cannot be empty" }
            require(matrixRoomId.isNotBlank()) { "Matrix room ID cannot be empty" }
            require(userMatrixId.isNotBlank()) { "User Matrix ID cannot be empty" }
            require(currentUserMatrixId.isNotBlank()) { "Current user Matrix ID cannot be empty" }

            // Check if user is a member
            val existingMembership = roomMemberRepository.getMemberByUser(roomId, userMatrixId)
            if (existingMembership == null) {
                Timber.w("RemoveMemberUseCase: User $userMatrixId is not a member of room $roomId")
                return Result.failure(Exception("User is not a member of this room"))
            }

            // Permission check: Only allow if current user is admin/moderator OR removing self
            val isSelf = currentUserMatrixId == userMatrixId
            if (!isSelf) {
                val isCurrentUserAdmin = roomMemberRepository.isUserAdmin(roomId, currentUserMatrixId)
                if (!isCurrentUserAdmin) {
                    Timber.w("RemoveMemberUseCase: Current user $currentUserMatrixId is not authorized to remove members")
                    return Result.failure(Exception("Only admins and moderators can remove other members"))
                }
            }

            // Step 1: Kick user via Matrix SDK (placeholder)
            // TODO: Implement Matrix SDK kick when SDK is ready
            // val kickResult = matrixClient.kickUser(
            //     roomId = matrixRoomId,
            //     userId = userMatrixId,
            //     reason = if (isSelf) "Left room" else "Removed by admin"
            // )
            // if (kickResult.isFailure) {
            //     Timber.e("RemoveMemberUseCase: Matrix kick failed")
            //     return Result.failure(kickResult.exceptionOrNull() ?: Exception("Matrix kick failed"))
            // }

            // Step 2: Remove member via backend API
            val response = chatApiService.removeRoomMember(
                roomId = roomId,
                userMatrixId = userMatrixId
            )

            if (!response.isSuccessful) {
                val errorBody = response.errorBody()?.string()
                Timber.e("RemoveMemberUseCase: Backend API failed: ${response.code()} - $errorBody")
                return Result.failure(Exception("Failed to remove member: ${response.message()}"))
            }

            Timber.d("RemoveMemberUseCase: Backend member removed successfully")

            // Step 3: Delete membership from local database
            val deleteResult = roomMemberRepository.removeMember(roomId, userMatrixId)
            if (deleteResult.isFailure) {
                Timber.e("RemoveMemberUseCase: Failed to delete membership from local database")
                return deleteResult
            }

            Timber.d("RemoveMemberUseCase: Member removed successfully")

            Result.success(Unit)
        } catch (e: Exception) {
            Timber.e(e, "RemoveMemberUseCase: Failed to remove member")
            Result.failure(e)
        }
    }
}
