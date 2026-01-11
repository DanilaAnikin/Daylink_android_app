// data/chat/repository/RoomMemberRepository.kt
package com.daylink.app.data.chat.repository

import com.daylink.app.data.chat.dao.RoomMembershipDao
import com.daylink.app.data.chat.entity.RoomMembershipEntity
import kotlinx.coroutines.flow.Flow
import timber.log.Timber
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Repository for room membership operations
 *
 * Provides high-level interface for managing room memberships with reactive queries.
 * Handles CRUD operations and role management.
 *
 * ## Feature 096: Android Chat Frontend - Phase 6 (T068)
 * Room member management with admin role checks and Matrix sync.
 *
 * ## Responsibilities
 * - Insert/update/delete room memberships
 * - Query members by room with reactive Flow
 * - Check user roles and permissions
 * - Manage member counts for rooms
 *
 * ## Usage
 * ```kotlin
 * // Get members for a room
 * repository.getMembersByRoomFlow(roomId).collect { members ->
 *     // Update UI with member list
 * }
 *
 * // Check if user is admin
 * val isAdmin = repository.isUserAdmin(roomId, userId)
 *
 * // Add a new member
 * repository.addMember(roomId, userMatrixId, displayName, role)
 * ```
 *
 * @see RoomMembershipDao
 * @see RoomMembershipEntity
 */
@Singleton
class RoomMemberRepository @Inject constructor(
    private val roomMembershipDao: RoomMembershipDao
) {
    /**
     * Get all members in a room (reactive)
     *
     * Returns Flow that emits updated member list whenever data changes.
     *
     * @param roomId Room UUID
     * @return Flow of member list
     */
    fun getMembersByRoomFlow(roomId: String): Flow<List<RoomMembershipEntity>> {
        Timber.d("RoomMemberRepository: Getting members for room $roomId (reactive)")
        return roomMembershipDao.getMembersByRoomFlow(roomId)
    }

    /**
     * Get all members in a room (non-reactive)
     *
     * @param roomId Room UUID
     * @return List of members
     */
    suspend fun getMembersByRoom(roomId: String): List<RoomMembershipEntity> {
        Timber.d("RoomMemberRepository: Getting members for room $roomId")
        return roomMembershipDao.getMembersByRoom(roomId)
    }

    /**
     * Get admins/moderators in a room (reactive)
     *
     * @param roomId Room UUID
     * @return Flow of admin/moderator members
     */
    fun getAdminsByRoomFlow(roomId: String): Flow<List<RoomMembershipEntity>> {
        Timber.d("RoomMemberRepository: Getting admins for room $roomId (reactive)")
        return roomMembershipDao.getAdminsByRoomFlow(roomId)
    }

    /**
     * Get a specific membership by room and user (reactive)
     *
     * @param roomId Room UUID
     * @param userMatrixId User's Matrix ID
     * @return Flow of membership or null
     */
    fun getMemberByUserFlow(roomId: String, userMatrixId: String): Flow<RoomMembershipEntity?> {
        Timber.d("RoomMemberRepository: Getting membership for user $userMatrixId in room $roomId (reactive)")
        return roomMembershipDao.getMemberByUserFlow(roomId, userMatrixId)
    }

    /**
     * Get a specific membership by room and user (non-reactive)
     *
     * @param roomId Room UUID
     * @param userMatrixId User's Matrix ID
     * @return Membership or null
     */
    suspend fun getMemberByUser(roomId: String, userMatrixId: String): RoomMembershipEntity? {
        Timber.d("RoomMemberRepository: Getting membership for user $userMatrixId in room $roomId")
        return roomMembershipDao.getMemberByUser(roomId, userMatrixId)
    }

    /**
     * Check if user is admin or moderator in a room
     *
     * @param roomId Room UUID
     * @param userMatrixId User's Matrix ID
     * @return true if user is admin or moderator
     */
    suspend fun isUserAdmin(roomId: String, userMatrixId: String): Boolean {
        Timber.d("RoomMemberRepository: Checking if user $userMatrixId is admin in room $roomId")
        val membership = roomMembershipDao.getMemberByUser(roomId, userMatrixId)
        val isAdmin = membership?.role in listOf("admin", "moderator")
        Timber.d("RoomMemberRepository: User is admin: $isAdmin (role: ${membership?.role})")
        return isAdmin
    }

    /**
     * Check if user has a specific role in a room
     *
     * @param roomId Room UUID
     * @param userMatrixId User's Matrix ID
     * @param role Role to check ("admin", "moderator", "member")
     * @return true if user has the specified role
     */
    suspend fun hasRole(roomId: String, userMatrixId: String, role: String): Boolean {
        val membership = roomMembershipDao.getMemberByUser(roomId, userMatrixId)
        return membership?.role == role
    }

    /**
     * Add a new member to a room
     *
     * Creates membership with specified role and timestamps.
     *
     * @param roomId Room UUID
     * @param userMatrixId User's Matrix ID
     * @param userDisplayName User's display name
     * @param userAvatarUrl User's avatar URL (optional)
     * @param role Member role ("admin", "moderator", "member")
     * @return Result with created membership or error
     */
    suspend fun addMember(
        roomId: String,
        userMatrixId: String,
        userDisplayName: String,
        userAvatarUrl: String? = null,
        role: String = "member"
    ): Result<RoomMembershipEntity> {
        return try {
            require(role in listOf("admin", "moderator", "member")) {
                "Invalid role: $role"
            }

            Timber.d("RoomMemberRepository: Adding member $userMatrixId to room $roomId with role $role")

            val now = System.currentTimeMillis()
            val membership = RoomMembershipEntity(
                id = UUID.randomUUID().toString(),
                roomId = roomId,
                userMatrixId = userMatrixId,
                userDisplayName = userDisplayName,
                userAvatarUrl = userAvatarUrl,
                role = role,
                joinedAt = now,
                updatedAt = now
            )

            roomMembershipDao.insertMembership(membership)
            Timber.d("RoomMemberRepository: Member added successfully")

            Result.success(membership)
        } catch (e: Exception) {
            Timber.e(e, "RoomMemberRepository: Failed to add member")
            Result.failure(e)
        }
    }

    /**
     * Remove a member from a room
     *
     * @param roomId Room UUID
     * @param userMatrixId User's Matrix ID to remove
     * @return Result with success/failure
     */
    suspend fun removeMember(roomId: String, userMatrixId: String): Result<Unit> {
        return try {
            Timber.d("RoomMemberRepository: Removing member $userMatrixId from room $roomId")
            roomMembershipDao.deleteMembershipByRoomAndUser(roomId, userMatrixId)
            Timber.d("RoomMemberRepository: Member removed successfully")
            Result.success(Unit)
        } catch (e: Exception) {
            Timber.e(e, "RoomMemberRepository: Failed to remove member")
            Result.failure(e)
        }
    }

    /**
     * Update member role
     *
     * @param roomId Room UUID
     * @param userMatrixId User's Matrix ID
     * @param newRole New role ("admin", "moderator", "member")
     * @return Result with success/failure
     */
    suspend fun updateMemberRole(
        roomId: String,
        userMatrixId: String,
        newRole: String
    ): Result<Unit> {
        return try {
            require(newRole in listOf("admin", "moderator", "member")) {
                "Invalid role: $newRole"
            }

            Timber.d("RoomMemberRepository: Updating role for $userMatrixId in room $roomId to $newRole")
            val now = System.currentTimeMillis()
            roomMembershipDao.updateMemberRole(roomId, userMatrixId, newRole, now)
            Timber.d("RoomMemberRepository: Role updated successfully")

            Result.success(Unit)
        } catch (e: Exception) {
            Timber.e(e, "RoomMemberRepository: Failed to update role")
            Result.failure(e)
        }
    }

    /**
     * Insert or update a membership (upsert)
     *
     * Used by sync operations to update membership state.
     *
     * @param membership Membership to insert/update
     */
    suspend fun insertOrUpdateMembership(membership: RoomMembershipEntity) {
        Timber.d("RoomMemberRepository: Upserting membership ${membership.id}")
        roomMembershipDao.insertMembership(membership)
    }

    /**
     * Insert or update multiple memberships (bulk upsert)
     *
     * Used by sync operations for batch updates.
     *
     * @param memberships List of memberships to insert/update
     */
    suspend fun insertOrUpdateMemberships(memberships: List<RoomMembershipEntity>) {
        Timber.d("RoomMemberRepository: Upserting ${memberships.size} memberships")
        roomMembershipDao.insertMemberships(memberships)
    }

    /**
     * Get member count for a room
     *
     * @param roomId Room UUID
     * @return Number of members
     */
    suspend fun getMemberCount(roomId: String): Int {
        return roomMembershipDao.getMemberCount(roomId)
    }

    /**
     * Get all rooms where user is a member (reactive)
     *
     * @param userMatrixId User's Matrix ID
     * @return Flow of room IDs
     */
    fun getRoomIdsByUserFlow(userMatrixId: String): Flow<List<String>> {
        Timber.d("RoomMemberRepository: Getting rooms for user $userMatrixId (reactive)")
        return roomMembershipDao.getRoomIdsByUserFlow(userMatrixId)
    }

    /**
     * Delete all memberships for a room
     *
     * Called when room is deleted.
     *
     * @param roomId Room UUID
     */
    suspend fun deleteMembershipsByRoom(roomId: String) {
        Timber.d("RoomMemberRepository: Deleting all memberships for room $roomId")
        roomMembershipDao.deleteMembershipsByRoom(roomId)
    }
}
