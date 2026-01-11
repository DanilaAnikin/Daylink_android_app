// data/chat/repository/ChatRoomRepository.kt
package com.daylink.app.data.chat.repository

import com.daylink.app.data.chat.dao.ChatRoomDao
import com.daylink.app.data.chat.dao.UnreadStatusDao
import com.daylink.app.data.chat.entity.ChatRoomEntity
import com.daylink.app.data.chat.entity.UnreadStatusEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Repository for chat room data access operations
 *
 * Provides access to chat room data with reactive queries and unread tracking.
 *
 * ## Feature 096: Android Chat Frontend
 * Real-time messaging with offline-first architecture.
 *
 * ## Responsibilities
 * - Room list access with activity-based sorting
 * - Room metadata retrieval and updates
 * - Filtering by workspace and space
 * - Unread count calculation using UnreadStatusEntity
 * - Room search and filtering logic
 *
 * ## Query Patterns
 * - Flow-based reactive queries for real-time UI updates
 * - Workspace-scoped isolation
 * - Space-based filtering support
 *
 * ## Performance
 * - Compound indexes for efficient sorting
 * - Reactive flows for automatic UI updates
 *
 * @see ChatRoomDao
 * @see UnreadStatusDao
 */
@Singleton
class ChatRoomRepository @Inject constructor(
    private val chatRoomDao: ChatRoomDao,
    private val unreadStatusDao: UnreadStatusDao
) {
    /**
     * Get all rooms for a workspace, sorted by last activity (T078 - Phase 7)
     *
     * Returns Flow that emits room list whenever data changes.
     * Sorted by lastActivity descending (newest first).
     *
     * @param workspaceId Workspace UUID
     * @param spaceId Optional space UUID to filter by (null for all rooms)
     * @return Flow of room list (reactive)
     */
    fun getRoomsByActivity(workspaceId: String, spaceId: String? = null): Flow<List<ChatRoomEntity>> {
        Timber.d("ChatRoomRepository: Getting rooms for workspace $workspaceId, spaceId=$spaceId")
        return if (spaceId != null) {
            chatRoomDao.getRoomsByActivityAndSpaceFlow(workspaceId, spaceId)
        } else {
            chatRoomDao.getRoomsByActivityFlow(workspaceId)
        }
    }

    /**
     * Get rooms filtered by space
     *
     * Returns Flow that emits room list for a specific space.
     * Sorted by lastActivity descending.
     *
     * @param spaceId Space UUID
     * @return Flow of room list (reactive)
     */
    fun getRoomsBySpace(spaceId: String): Flow<List<ChatRoomEntity>> {
        Timber.d("ChatRoomRepository: Getting rooms for space $spaceId")
        return chatRoomDao.getRoomsBySpaceFlow(spaceId)
    }

    /**
     * Get rooms with unread messages
     *
     * Returns Flow that emits rooms with unreadCount > 0.
     * Sorted by lastActivity descending.
     *
     * @param workspaceId Workspace UUID
     * @return Flow of room list with unread messages
     */
    fun getRoomsWithUnread(workspaceId: String): Flow<List<ChatRoomEntity>> {
        Timber.d("ChatRoomRepository: Getting rooms with unread for workspace $workspaceId")
        return chatRoomDao.getRoomsWithUnreadFlow(workspaceId)
    }

    /**
     * Get a single room by ID
     *
     * @param roomId Room UUID
     * @return Room entity or null if not found
     */
    suspend fun getRoomById(roomId: String): ChatRoomEntity? {
        Timber.d("ChatRoomRepository: Getting room by ID $roomId")
        return chatRoomDao.getRoomById(roomId)
    }

    /**
     * Get a room by Matrix room ID
     *
     * @param matrixRoomId Matrix room identifier (e.g., "!abc123:daylink.local")
     * @return Room entity or null if not found
     */
    suspend fun getRoomByMatrixId(matrixRoomId: String): ChatRoomEntity? {
        Timber.d("ChatRoomRepository: Getting room by Matrix ID $matrixRoomId")
        return chatRoomDao.getRoomByMatrixId(matrixRoomId)
    }

    /**
     * Update room metadata
     *
     * @param room Updated room entity
     */
    suspend fun updateRoom(room: ChatRoomEntity) {
        Timber.d("ChatRoomRepository: Updating room ${room.id}")
        chatRoomDao.updateRoom(room)
    }

    /**
     * Update unread count for a room (T044)
     *
     * Calculates unread count using UnreadStatusEntity and updates ChatRoomEntity.
     * Count = messages with timestamp > lastReadTimestamp.
     *
     * @param roomId Room UUID
     * @return Calculated unread count
     */
    suspend fun updateUnreadCount(roomId: String): Int {
        Timber.d("ChatRoomRepository: Updating unread count for room $roomId")

        val unreadCount = try {
            // Get unread status for this room
            val unreadStatus = unreadStatusDao.getUnreadStatus(roomId)

            if (unreadStatus?.lastReadTimestamp != null) {
                // Count messages after last read timestamp
                // TODO: This would require a DAO method to count messages after timestamp
                // For now, use the count from ChatMessageDao.getUnreadCount()
                val count = 0 // Placeholder - will be implemented in ChatMessageDao integration

                // Update room's unread count
                chatRoomDao.updateUnreadCount(
                    roomId = roomId,
                    count = count,
                    updatedAt = System.currentTimeMillis()
                )
                count
            } else {
                // No read status - all messages are unread
                // Update to 0 for now (proper implementation requires message counting)
                chatRoomDao.updateUnreadCount(
                    roomId = roomId,
                    count = 0,
                    updatedAt = System.currentTimeMillis()
                )
                0
            }
        } catch (e: Exception) {
            Timber.e(e, "ChatRoomRepository: Failed to update unread count for room $roomId")
            0
        }

        return unreadCount
    }

    /**
     * Mark room as read (reset unread count)
     *
     * Updates UnreadStatusEntity with latest timestamp and resets room's unread count.
     *
     * @param roomId Room UUID
     * @param lastReadMessageId Last message ID that was read
     * @param lastReadTimestamp Timestamp of last read message
     */
    suspend fun markRoomAsRead(
        roomId: String,
        lastReadMessageId: String,
        lastReadTimestamp: Long
    ) {
        Timber.d("ChatRoomRepository: Marking room $roomId as read")

        try {
            // Update or insert unread status
            val unreadStatus = UnreadStatusEntity(
                roomId = roomId,
                lastReadMessageId = lastReadMessageId,
                lastReadTimestamp = lastReadTimestamp,
                updatedAt = System.currentTimeMillis()
            )
            unreadStatusDao.insertOrUpdateUnreadStatus(unreadStatus)

            // Reset unread count in room
            chatRoomDao.updateUnreadCount(
                roomId = roomId,
                count = 0,
                updatedAt = System.currentTimeMillis()
            )
        } catch (e: Exception) {
            Timber.e(e, "ChatRoomRepository: Failed to mark room $roomId as read")
        }
    }

    /**
     * Update last activity for a room
     *
     * Called when new message arrives to update sorting order.
     *
     * @param roomId Room UUID
     * @param lastActivity Activity timestamp (milliseconds)
     * @param preview Message preview text
     */
    suspend fun updateLastActivity(
        roomId: String,
        lastActivity: Long,
        preview: String?
    ) {
        Timber.d("ChatRoomRepository: Updating last activity for room $roomId")

        try {
            chatRoomDao.updateLastActivity(
                roomId = roomId,
                lastActivity = lastActivity,
                preview = preview,
                updatedAt = System.currentTimeMillis()
            )
        } catch (e: Exception) {
            Timber.e(e, "ChatRoomRepository: Failed to update last activity for room $roomId")
        }
    }

    /**
     * Get total unread count across all rooms in workspace
     *
     * Used for workspace-level badge.
     *
     * @param workspaceId Workspace UUID
     * @return Total unread count
     */
    suspend fun getTotalUnreadCount(workspaceId: String): Int {
        Timber.d("ChatRoomRepository: Getting total unread count for workspace $workspaceId")
        return chatRoomDao.getTotalUnreadCount(workspaceId) ?: 0
    }

    /**
     * Insert or update a room
     *
     * @param room Room entity to save
     */
    suspend fun insertOrUpdateRoom(room: ChatRoomEntity) {
        Timber.d("ChatRoomRepository: Inserting/updating room ${room.id}")
        chatRoomDao.insertRoom(room)
    }

    /**
     * Delete a room
     *
     * @param roomId Room UUID to delete
     */
    suspend fun deleteRoom(roomId: String) {
        Timber.d("ChatRoomRepository: Deleting room $roomId")
        chatRoomDao.deleteRoom(roomId)
    }
}
