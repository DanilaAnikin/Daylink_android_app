// data/chat/dao/OutboxMessageDao.kt
package com.daylink.app.data.chat.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.daylink.app.data.chat.entity.OutboxMessageEntity
import kotlinx.coroutines.flow.Flow

/**
 * DAO for OutboxMessageEntity operations
 *
 * Provides database access for outbound message queue with retry logic.
 *
 * ## Feature 096: Android Chat Frontend
 * Matrix-based chat system with workspace scope and offline-first architecture.
 *
 * ## Queue Management
 * - FIFO ordering by createdAt timestamp
 * - Retry logic with exponential backoff
 * - Automatic cleanup after successful send
 *
 * ## Retry Strategy
 * - Max 5 retry attempts
 * - Exponential backoff: 5s, 10s, 30s, 1m, 5m
 * - nextRetryAt tracks when to retry
 *
 * ## Performance
 * - idx_chat_outbox_created_at: FIFO ordering
 * - idx_chat_outbox_retry_count: Find failed messages
 * - idx_chat_outbox_next_retry_at: Find messages ready for retry
 */
@Dao
interface OutboxMessageDao {
    /**
     * Insert a new outbox message
     *
     * @param message Message to queue for sending
     * @return Row ID of inserted message
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: OutboxMessageEntity): Long

    /**
     * Update an existing outbox message
     *
     * @param message Message to update
     */
    @Update
    suspend fun updateMessage(message: OutboxMessageEntity)

    /**
     * Delete an outbox message by ID
     *
     * Called after successful send.
     *
     * @param id Message row ID
     */
    @Query("DELETE FROM chat_outbox WHERE id = :id")
    suspend fun deleteMessage(id: Int)

    /**
     * Get an outbox message by ID
     *
     * @param id Message row ID
     * @return Outbox message or null if not found
     */
    @Query("SELECT * FROM chat_outbox WHERE id = :id")
    suspend fun getMessageById(id: Int): OutboxMessageEntity?

    /**
     * Get pending messages for a room in FIFO order (reactive)
     *
     * Uses index: idx_chat_outbox_created_at
     *
     * @param roomId Room UUID
     * @return Flow of pending messages (oldest first)
     */
    @Query("""
        SELECT * FROM chat_outbox
        WHERE room_id = :roomId
        ORDER BY created_at ASC
    """)
    fun getPendingMessagesFlow(roomId: String): Flow<List<OutboxMessageEntity>>

    /**
     * Get all pending messages across all rooms in FIFO order
     *
     * Used by background worker to send queued messages.
     * Uses index: idx_chat_outbox_created_at
     *
     * @return List of all pending messages (oldest first)
     */
    @Query("""
        SELECT * FROM chat_outbox
        ORDER BY created_at ASC
    """)
    suspend fun getAllPendingMessages(): List<OutboxMessageEntity>

    /**
     * Get messages ready for retry
     *
     * Returns messages where:
     * - retryCount < 5 (max retries not exceeded)
     * - nextRetryAt <= now (retry time has arrived)
     * - OR nextRetryAt IS NULL (first send attempt)
     *
     * Uses indexes: idx_chat_outbox_retry_count, idx_chat_outbox_next_retry_at
     *
     * @param now Current timestamp (milliseconds)
     * @return List of messages ready to retry
     */
    @Query("""
        SELECT * FROM chat_outbox
        WHERE retry_count < 5
          AND (next_retry_at IS NULL OR next_retry_at <= :now)
        ORDER BY created_at ASC
    """)
    suspend fun getMessagesReadyForRetry(now: Long): List<OutboxMessageEntity>

    /**
     * Increment retry count and schedule next retry
     *
     * Implements exponential backoff:
     * - Retry 1: +5s
     * - Retry 2: +10s
     * - Retry 3: +30s
     * - Retry 4: +1m
     * - Retry 5: +5m
     *
     * @param id Message row ID
     * @param newRetryCount New retry count value
     * @param nextRetryAt Timestamp for next retry attempt (milliseconds)
     */
    @Query("""
        UPDATE chat_outbox
        SET retry_count = :newRetryCount,
            next_retry_at = :nextRetryAt
        WHERE id = :id
    """)
    suspend fun incrementRetryCount(id: Int, newRetryCount: Int, nextRetryAt: Long)

    /**
     * Get failed messages (retry count >= 5)
     *
     * Used to show failed messages in UI.
     * Uses index: idx_chat_outbox_retry_count
     *
     * @param roomId Room UUID
     * @return List of permanently failed messages
     */
    @Query("""
        SELECT * FROM chat_outbox
        WHERE room_id = :roomId AND retry_count >= 5
        ORDER BY created_at DESC
    """)
    suspend fun getFailedMessages(roomId: String): List<OutboxMessageEntity>

    /**
     * Get pending message count for a room
     *
     * @param roomId Room UUID
     * @return Number of queued messages
     */
    @Query("SELECT COUNT(*) FROM chat_outbox WHERE room_id = :roomId")
    suspend fun getPendingMessageCount(roomId: String): Int

    /**
     * Delete all messages for a room
     *
     * Used when room is deleted (cascade).
     *
     * @param roomId Room UUID
     */
    @Query("DELETE FROM chat_outbox WHERE room_id = :roomId")
    suspend fun deleteMessagesByRoom(roomId: String)

    /**
     * Delete failed messages (retry count >= 5)
     *
     * Used to clear permanently failed messages.
     *
     * @param roomId Room UUID
     */
    @Query("DELETE FROM chat_outbox WHERE room_id = :roomId AND retry_count >= 5")
    suspend fun deleteFailedMessages(roomId: String)

    /**
     * Clear all outbox messages
     *
     * Used for testing or reset operations.
     */
    @Query("DELETE FROM chat_outbox")
    suspend fun deleteAllMessages()
}
