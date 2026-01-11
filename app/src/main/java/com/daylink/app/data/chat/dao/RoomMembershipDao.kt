// data/chat/dao/RoomMembershipDao.kt
package com.daylink.app.data.chat.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.daylink.app.data.chat.entity.RoomMembershipEntity
import kotlinx.coroutines.flow.Flow

/**
 * DAO for RoomMembershipEntity operations
 *
 * Provides database access for room memberships with reactive queries.
 *
 * ## Feature 096: Android Chat Frontend - Phase 6
 * Room member management with admin role checks and Matrix sync.
 *
 * ## Query Patterns
 * - Flow-based reactive queries for real-time UI updates
 * - Compound indexes for efficient filtering by room and role
 * - REPLACE conflict strategy for upsert operations
 *
 * ## Performance
 * - idx_room_memberships_room_id: Supports getMembersByRoomFlow()
 * - idx_room_memberships_room_role: Supports getAdminsByRoomFlow()
 * - idx_room_memberships_user_matrix_id: Supports getMemberByUserFlow()
 */
@Dao
interface RoomMembershipDao {
    /**
     * Insert or replace a room membership
     *
     * @param membership Membership to insert/update
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMembership(membership: RoomMembershipEntity)

    /**
     * Insert or replace multiple room memberships
     *
     * @param memberships List of memberships to insert/update
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMemberships(memberships: List<RoomMembershipEntity>)

    /**
     * Update an existing room membership
     *
     * @param membership Membership to update
     */
    @Update
    suspend fun updateMembership(membership: RoomMembershipEntity)

    /**
     * Delete a room membership by ID
     *
     * @param membershipId Membership UUID to delete
     */
    @Query("DELETE FROM room_memberships WHERE id = :membershipId")
    suspend fun deleteMembership(membershipId: String)

    /**
     * Delete a room membership by room and user
     *
     * @param roomId Room UUID
     * @param userMatrixId User's Matrix ID
     */
    @Query("DELETE FROM room_memberships WHERE room_id = :roomId AND user_matrix_id = :userMatrixId")
    suspend fun deleteMembershipByRoomAndUser(roomId: String, userMatrixId: String)

    /**
     * Get all members in a room (reactive)
     *
     * Uses index: idx_room_memberships_room_id
     *
     * @param roomId Room UUID
     * @return Flow of membership list (reactive, updates when data changes)
     */
    @Query("""
        SELECT * FROM room_memberships
        WHERE room_id = :roomId
        ORDER BY joined_at ASC
    """)
    fun getMembersByRoomFlow(roomId: String): Flow<List<RoomMembershipEntity>>

    /**
     * Get all members in a room (non-reactive)
     *
     * @param roomId Room UUID
     * @return List of memberships
     */
    @Query("""
        SELECT * FROM room_memberships
        WHERE room_id = :roomId
        ORDER BY joined_at ASC
    """)
    suspend fun getMembersByRoom(roomId: String): List<RoomMembershipEntity>

    /**
     * Get admins/moderators in a room (reactive)
     *
     * Uses compound index: idx_room_memberships_room_role
     *
     * @param roomId Room UUID
     * @return Flow of admin/moderator memberships
     */
    @Query("""
        SELECT * FROM room_memberships
        WHERE room_id = :roomId AND (role = 'admin' OR role = 'moderator')
        ORDER BY joined_at ASC
    """)
    fun getAdminsByRoomFlow(roomId: String): Flow<List<RoomMembershipEntity>>

    /**
     * Get a specific membership by room and user (reactive)
     *
     * Used for checking current user's role in room.
     *
     * @param roomId Room UUID
     * @param userMatrixId User's Matrix ID
     * @return Flow of membership or null if not found
     */
    @Query("""
        SELECT * FROM room_memberships
        WHERE room_id = :roomId AND user_matrix_id = :userMatrixId
        LIMIT 1
    """)
    fun getMemberByUserFlow(roomId: String, userMatrixId: String): Flow<RoomMembershipEntity?>

    /**
     * Get a specific membership by room and user (non-reactive)
     *
     * @param roomId Room UUID
     * @param userMatrixId User's Matrix ID
     * @return Membership or null if not found
     */
    @Query("""
        SELECT * FROM room_memberships
        WHERE room_id = :roomId AND user_matrix_id = :userMatrixId
        LIMIT 1
    """)
    suspend fun getMemberByUser(roomId: String, userMatrixId: String): RoomMembershipEntity?

    /**
     * Get membership count for a room
     *
     * @param roomId Room UUID
     * @return Number of members
     */
    @Query("SELECT COUNT(*) FROM room_memberships WHERE room_id = :roomId")
    suspend fun getMemberCount(roomId: String): Int

    /**
     * Get all rooms where user is a member (reactive)
     *
     * Used for listing user's rooms.
     *
     * @param userMatrixId User's Matrix ID
     * @return Flow of room IDs
     */
    @Query("""
        SELECT room_id FROM room_memberships
        WHERE user_matrix_id = :userMatrixId
        ORDER BY joined_at DESC
    """)
    fun getRoomIdsByUserFlow(userMatrixId: String): Flow<List<String>>

    /**
     * Delete all memberships for a room
     *
     * Called when room is deleted (cascade should handle this via FK).
     *
     * @param roomId Room UUID
     */
    @Query("DELETE FROM room_memberships WHERE room_id = :roomId")
    suspend fun deleteMembershipsByRoom(roomId: String)

    /**
     * Update member role
     *
     * @param roomId Room UUID
     * @param userMatrixId User's Matrix ID
     * @param role New role ("admin", "moderator", "member")
     * @param updatedAt Update timestamp (milliseconds)
     */
    @Query("""
        UPDATE room_memberships
        SET role = :role, updated_at = :updatedAt
        WHERE room_id = :roomId AND user_matrix_id = :userMatrixId
    """)
    suspend fun updateMemberRole(
        roomId: String,
        userMatrixId: String,
        role: String,
        updatedAt: Long
    )
}
