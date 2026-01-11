// data/chat/dao/ChatMessageDao.kt
package com.daylink.app.data.chat.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.daylink.app.data.chat.entity.ChatMessageEntity
import com.daylink.app.data.local.enums.MessageDeliveryStatus
import kotlinx.coroutines.flow.Flow

/**
 * DAO for ChatMessageEntity operations
 *
 * Provides database access for chat messages with pagination and delivery status tracking.
 *
 * ## Feature 096: Android Chat Frontend
 * Matrix-based chat system with workspace scope and offline-first architecture.
 *
 * ## Query Patterns
 * - Flow-based reactive queries for real-time message updates
 * - Pagination support with timestamp-based cursor
 * - Delivery status updates for sent messages
 *
 * ## Performance
 * - idx_chat_messages_room_timestamp: Supports chronological ordering
 * - idx_chat_messages_room_status: Supports delivery status filtering
 * - Batch inserts for sync efficiency
 */
@Dao
interface ChatMessageDao {
    /**
     * Insert or replace a message
     *
     * @param message Message to insert/update
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: ChatMessageEntity)

    /**
     * Insert or replace multiple messages
     *
     * Used during Matrix sync to batch insert messages.
     *
     * @param messages List of messages to insert/update
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessages(messages: List<ChatMessageEntity>)

    /**
     * Update an existing message
     *
     * @param message Message to update
     */
    @Update
    suspend fun updateMessage(message: ChatMessageEntity)

    /**
     * Delete a message by ID
     *
     * @param messageId Message UUID to delete
     */
    @Query("DELETE FROM matrix_chat_messages WHERE id = :messageId")
    suspend fun deleteMessage(messageId: String)

    /**
     * Get a message by ID
     *
     * @param messageId Message UUID
     * @return Message entity or null if not found
     */
    @Query("SELECT * FROM matrix_chat_messages WHERE id = :messageId")
    suspend fun getMessageById(messageId: String): ChatMessageEntity?

    /**
     * Get a message by Matrix event ID
     *
     * @param eventId Matrix event identifier
     * @return Message entity or null if not found
     */
    @Query("SELECT * FROM matrix_chat_messages WHERE matrix_event_id = :eventId")
    suspend fun getMessageByEventId(eventId: String): ChatMessageEntity?

    /**
     * Get messages for a room, ordered chronologically (reactive)
     *
     * Uses compound index: idx_chat_messages_room_timestamp
     *
     * @param roomId Room UUID
     * @param limit Maximum number of messages to return
     * @return Flow of message list (reactive, newest first)
     */
    @Query("""
        SELECT * FROM matrix_chat_messages
        WHERE room_id = :roomId
        ORDER BY timestamp DESC
        LIMIT :limit
    """)
    fun getMessagesFlow(roomId: String, limit: Int = 100): Flow<List<ChatMessageEntity>>

    /**
     * Get messages before a specific timestamp (pagination)
     *
     * Used for infinite scroll in conversation view.
     * Uses compound index: idx_chat_messages_room_timestamp
     *
     * @param roomId Room UUID
     * @param beforeTimestamp Cursor timestamp (milliseconds)
     * @param limit Page size
     * @return List of messages (newest first)
     */
    @Query("""
        SELECT * FROM matrix_chat_messages
        WHERE room_id = :roomId AND timestamp < :beforeTimestamp
        ORDER BY timestamp DESC
        LIMIT :limit
    """)
    suspend fun getMessagesBefore(
        roomId: String,
        beforeTimestamp: Long,
        limit: Int = 50
    ): List<ChatMessageEntity>

    /**
     * Get the latest message in a room
     *
     * @param roomId Room UUID
     * @return Latest message or null if room is empty
     */
    @Query("""
        SELECT * FROM matrix_chat_messages
        WHERE room_id = :roomId
        ORDER BY timestamp DESC
        LIMIT 1
    """)
    suspend fun getLatestMessage(roomId: String): ChatMessageEntity?

    /**
     * Get unread message count for a room
     *
     * Counts messages newer than the last read timestamp.
     * Joins with chat_unread_status table.
     *
     * @param roomId Room UUID
     * @return Number of unread messages
     */
    @Query("""
        SELECT COUNT(*) FROM matrix_chat_messages cm
        LEFT JOIN chat_unread_status us ON cm.room_id = us.room_id
        WHERE cm.room_id = :roomId
          AND (us.last_read_timestamp IS NULL OR cm.timestamp > us.last_read_timestamp)
    """)
    suspend fun getUnreadCount(roomId: String): Int

    /**
     * Update delivery status for a message
     *
     * Used when message send completes or fails.
     * Uses index: idx_chat_messages_room_status
     *
     * @param messageId Message UUID
     * @param status New delivery status
     * @param updatedAt Update timestamp (milliseconds)
     */
    @Query("""
        UPDATE matrix_chat_messages
        SET delivery_status = :status, updated_at = :updatedAt
        WHERE id = :messageId
    """)
    suspend fun updateDeliveryStatus(
        messageId: String,
        status: MessageDeliveryStatus,
        updatedAt: Long
    )

    /**
     * Get messages with specific delivery status
     *
     * Used to find failed messages for retry.
     * Uses compound index: idx_chat_messages_room_status
     *
     * @param roomId Room UUID
     * @param status Delivery status to filter by
     * @return List of messages with matching status
     */
    @Query("""
        SELECT * FROM matrix_chat_messages
        WHERE room_id = :roomId AND delivery_status = :status
        ORDER BY timestamp ASC
    """)
    suspend fun getMessagesByStatus(
        roomId: String,
        status: MessageDeliveryStatus
    ): List<ChatMessageEntity>

    /**
     * Get messages sent by a specific user
     *
     * Uses index: idx_chat_messages_sender
     *
     * @param senderMatrixId Sender's Matrix user ID
     * @return List of messages from sender
     */
    @Query("""
        SELECT * FROM matrix_chat_messages
        WHERE sender_matrix_id = :senderMatrixId
        ORDER BY timestamp DESC
    """)
    suspend fun getMessagesBySender(senderMatrixId: String): List<ChatMessageEntity>

    /**
     * Get message count for a room
     *
     * @param roomId Room UUID
     * @return Total number of messages
     */
    @Query("SELECT COUNT(*) FROM matrix_chat_messages WHERE room_id = :roomId")
    suspend fun getMessageCount(roomId: String): Int

    /**
     * Delete all messages in a room
     *
     * Used when room is deleted (cascade).
     *
     * @param roomId Room UUID
     */
    @Query("DELETE FROM matrix_chat_messages WHERE room_id = :roomId")
    suspend fun deleteMessagesByRoom(roomId: String)

    /**
     * Delete messages older than a timestamp
     *
     * Used for message retention policies.
     *
     * @param roomId Room UUID
     * @param beforeTimestamp Cutoff timestamp (milliseconds)
     */
    @Query("""
        DELETE FROM matrix_chat_messages
        WHERE room_id = :roomId AND timestamp < :beforeTimestamp
    """)
    suspend fun deleteMessagesOlderThan(roomId: String, beforeTimestamp: Long)
}
