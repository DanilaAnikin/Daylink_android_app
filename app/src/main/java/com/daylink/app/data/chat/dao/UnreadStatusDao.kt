// data/chat/dao/UnreadStatusDao.kt
package com.daylink.app.data.chat.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.daylink.app.data.chat.entity.UnreadStatusEntity

/**
 * DAO for UnreadStatusEntity operations
 *
 * Provides database access for unread status tracking and read receipts.
 *
 * ## Feature 096: Android Chat Frontend
 * Matrix-based chat system with workspace scope and offline-first architecture.
 *
 * ## Query Patterns
 * - Simple get/update operations (one row per room)
 * - Used for read receipt tracking
 *
 * ## Performance
 * - Single row per room (efficient lookups)
 * - Indexes on updated_at for sync freshness
 */
@Dao
interface UnreadStatusDao {
    /**
     * Get unread status for a room
     *
     * @param roomId Room UUID (primary key)
     * @return Unread status or null if not found
     */
    @Query("SELECT * FROM chat_unread_status WHERE room_id = :roomId")
    suspend fun getUnreadStatus(roomId: String): UnreadStatusEntity?

    /**
     * Insert or update unread status
     *
     * @param status Unread status to save
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdateUnreadStatus(status: UnreadStatusEntity)

    /**
     * Update last read timestamp for a room
     *
     * @param roomId Room UUID
     * @param lastReadMessageId Last message ID that was read
     * @param lastReadTimestamp Timestamp of last read message (milliseconds)
     * @param updatedAt Update timestamp (milliseconds)
     */
    @Query("""
        UPDATE chat_unread_status
        SET last_read_message_id = :lastReadMessageId,
            last_read_timestamp = :lastReadTimestamp,
            updated_at = :updatedAt
        WHERE room_id = :roomId
    """)
    suspend fun updateLastRead(
        roomId: String,
        lastReadMessageId: String,
        lastReadTimestamp: Long,
        updatedAt: Long
    )

    /**
     * Delete unread status for a room
     *
     * @param roomId Room UUID
     */
    @Query("DELETE FROM chat_unread_status WHERE room_id = :roomId")
    suspend fun deleteUnreadStatus(roomId: String)
}
