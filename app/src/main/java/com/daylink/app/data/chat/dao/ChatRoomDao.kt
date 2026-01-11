// data/chat/dao/ChatRoomDao.kt
package com.daylink.app.data.chat.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RawQuery
import androidx.room.Transaction
import androidx.room.Update
import androidx.sqlite.db.SupportSQLiteQuery
import com.daylink.app.data.chat.entity.ChatRoomEntity
import kotlinx.coroutines.flow.Flow

/**
 * DAO for ChatRoomEntity operations
 *
 * Provides database access for chat rooms with reactive queries and batch operations.
 *
 * ## Feature 096: Android Chat Frontend
 * Matrix-based chat system with workspace scope and offline-first architecture.
 *
 * ## Query Patterns
 * - Flow-based reactive queries for real-time UI updates
 * - Compound indexes for efficient sorting and filtering
 * - Specialized update methods for frequently changed fields
 *
 * ## Performance
 * - idx_chat_rooms_workspace_activity: Supports getRoomsByActivityFlow()
 * - idx_chat_rooms_space_id: Supports getRoomsBySpaceFlow()
 * - Batch operations use REPLACE conflict strategy
 */
@Dao
interface ChatRoomDao {
    /**
     * Insert or replace a chat room
     *
     * @param room Room to insert/update
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRoom(room: ChatRoomEntity)

    /**
     * Insert or replace multiple chat rooms
     *
     * @param rooms List of rooms to insert/update
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRooms(rooms: List<ChatRoomEntity>)

    /**
     * Update an existing chat room
     *
     * @param room Room to update
     */
    @Update
    suspend fun updateRoom(room: ChatRoomEntity)

    /**
     * Delete a chat room by ID
     *
     * @param roomId Room UUID to delete
     */
    @Query("DELETE FROM chat_rooms WHERE id = :roomId")
    suspend fun deleteRoom(roomId: String)

    /**
     * Get a room by ID
     *
     * @param roomId Room UUID
     * @return Room entity or null if not found
     */
    @Query("SELECT * FROM chat_rooms WHERE id = :roomId")
    suspend fun getRoomById(roomId: String): ChatRoomEntity?

    /**
     * Get a room by Matrix room ID
     *
     * @param matrixRoomId Matrix room identifier
     * @return Room entity or null if not found
     */
    @Query("SELECT * FROM chat_rooms WHERE matrix_room_id = :matrixRoomId")
    suspend fun getRoomByMatrixId(matrixRoomId: String): ChatRoomEntity?

    /**
     * Get all rooms in a workspace, ordered by last activity (reactive)
     *
     * Uses compound index: idx_chat_rooms_workspace_activity
     *
     * @param workspaceId Workspace UUID
     * @return Flow of room list (reactive, updates when data changes)
     */
    @Query("""
        SELECT * FROM chat_rooms
        WHERE workspace_id = :workspaceId
        ORDER BY last_activity DESC
    """)
    fun getRoomsByActivityFlow(workspaceId: String): Flow<List<ChatRoomEntity>>

    /**
     * Get all rooms in a workspace filtered by space, ordered by last activity (reactive) (T078 - Phase 7)
     *
     * Joins with space_associations table to filter rooms by space membership.
     * Uses LEFT JOIN to support multi-space room associations.
     *
     * @param workspaceId Workspace UUID
     * @param spaceId Space UUID filter
     * @return Flow of room list (reactive, updates when data changes)
     */
    @Query("""
        SELECT DISTINCT cr.* FROM chat_rooms cr
        LEFT JOIN space_associations sa ON cr.id = sa.room_id
        WHERE cr.workspace_id = :workspaceId AND sa.space_id = :spaceId
        ORDER BY cr.last_activity DESC
    """)
    fun getRoomsByActivityAndSpaceFlow(workspaceId: String, spaceId: String): Flow<List<ChatRoomEntity>>

    /**
     * Get all rooms in a space, ordered by last activity (reactive)
     *
     * Uses index: idx_chat_rooms_space_id
     *
     * @param spaceId Space UUID
     * @return Flow of room list (reactive)
     */
    @Query("""
        SELECT * FROM chat_rooms
        WHERE space_id = :spaceId
        ORDER BY last_activity DESC
    """)
    fun getRoomsBySpaceFlow(spaceId: String): Flow<List<ChatRoomEntity>>

    /**
     * Get rooms with unread messages in a workspace (reactive)
     *
     * Uses compound index: idx_chat_rooms_workspace_unread
     *
     * @param workspaceId Workspace UUID
     * @return Flow of room list with unread > 0
     */
    @Query("""
        SELECT * FROM chat_rooms
        WHERE workspace_id = :workspaceId AND unread_count > 0
        ORDER BY last_activity DESC
    """)
    fun getRoomsWithUnreadFlow(workspaceId: String): Flow<List<ChatRoomEntity>>

    /**
     * Update unread count for a room
     *
     * Specialized update method for frequently changed field.
     *
     * @param roomId Room UUID
     * @param count New unread count
     * @param updatedAt Update timestamp (milliseconds)
     */
    @Query("""
        UPDATE chat_rooms
        SET unread_count = :count, updated_at = :updatedAt
        WHERE id = :roomId
    """)
    suspend fun updateUnreadCount(roomId: String, count: Int, updatedAt: Long)

    /**
     * Update last activity and message preview for a room
     *
     * Called when new message arrives.
     *
     * @param roomId Room UUID
     * @param lastActivity Activity timestamp (milliseconds)
     * @param preview Message preview text
     * @param updatedAt Update timestamp (milliseconds)
     */
    @Query("""
        UPDATE chat_rooms
        SET last_activity = :lastActivity,
            last_message_preview = :preview,
            updated_at = :updatedAt
        WHERE id = :roomId
    """)
    suspend fun updateLastActivity(
        roomId: String,
        lastActivity: Long,
        preview: String?,
        updatedAt: Long
    )

    /**
     * Update member count for a room
     *
     * Called when members join/leave.
     *
     * @param roomId Room UUID
     * @param count New member count
     * @param updatedAt Update timestamp (milliseconds)
     */
    @Query("""
        UPDATE chat_rooms
        SET member_count = :count, updated_at = :updatedAt
        WHERE id = :roomId
    """)
    suspend fun updateMemberCount(roomId: String, count: Int, updatedAt: Long)

    /**
     * Update last synced timestamp for a room
     *
     * Tracks Matrix sync status.
     *
     * @param roomId Room UUID
     * @param syncedAt Sync timestamp (milliseconds)
     */
    @Query("""
        UPDATE chat_rooms
        SET last_synced_at = :syncedAt
        WHERE id = :roomId
    """)
    suspend fun updateLastSyncedAt(roomId: String, syncedAt: Long)

    /**
     * Get count of rooms in a workspace
     *
     * @param workspaceId Workspace UUID
     * @return Number of rooms
     */
    @Query("SELECT COUNT(*) FROM chat_rooms WHERE workspace_id = :workspaceId")
    suspend fun getRoomCount(workspaceId: String): Int

    /**
     * Get total unread count across all rooms in a workspace
     *
     * Uses compound index: idx_chat_rooms_workspace_unread
     *
     * @param workspaceId Workspace UUID
     * @return Sum of all unread counts
     */
    @Query("SELECT SUM(unread_count) FROM chat_rooms WHERE workspace_id = :workspaceId")
    suspend fun getTotalUnreadCount(workspaceId: String): Int?

    /**
     * Delete all rooms in a workspace
     *
     * Used when workspace is deleted (cascade).
     *
     * @param workspaceId Workspace UUID
     */
    @Query("DELETE FROM chat_rooms WHERE workspace_id = :workspaceId")
    suspend fun deleteRoomsByWorkspace(workspaceId: String)

    /**
     * Delete all rooms in a space
     *
     * Sets space_id to NULL instead of deleting (FK is SET NULL).
     *
     * @param spaceId Space UUID
     */
    @Query("UPDATE chat_rooms SET space_id = NULL WHERE space_id = :spaceId")
    suspend fun unlinkRoomsFromSpace(spaceId: String)

    /**
     * Validate database indexes performance (T094 - Phase 9)
     *
     * Executes a raw query to measure index effectiveness.
     * Used for performance testing to ensure queries meet SC-002 (<1s for 1,000 messages).
     *
     * This method allows executing EXPLAIN QUERY PLAN or performance test queries
     * to validate that indexes are being used correctly.
     *
     * Example usage:
     * ```kotlin
     * val query = SimpleSQLiteQuery(
     *     "SELECT * FROM chat_rooms WHERE workspace_id = ? ORDER BY last_activity DESC LIMIT 1000",
     *     arrayOf(workspaceId)
     * )
     * val startTime = System.currentTimeMillis()
     * val results = validateIndexes(query)
     * val executionTime = System.currentTimeMillis() - startTime
     * // executionTime should be < 1000ms per SC-002
     * ```
     *
     * @param query Raw SQL query to execute
     * @return List of results (can be used to verify query executed correctly)
     */
    @RawQuery
    suspend fun validateIndexes(query: SupportSQLiteQuery): List<ChatRoomEntity>
}
