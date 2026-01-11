package com.daylink.app.data.chat

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update

/**
 * DAO for OutboxMessage entity (T019 + T022)
 *
 * Handles both message queue and conversation creation queue
 */
@Dao
interface OutboxMessageDao {
    // ============================================================================
    // General Queue Methods
    // ============================================================================

    @Query("""
        SELECT * FROM outbox_messages
        WHERE status = 'PENDING'
        ORDER BY timestamp ASC
    """)
    suspend fun getPendingMessages(): List<OutboxMessage>

    @Query("""
        SELECT * FROM outbox_messages
        WHERE status = 'FAILED'
        ORDER BY timestamp ASC
    """)
    suspend fun getFailedMessages(): List<OutboxMessage>

    @Insert
    suspend fun insert(message: OutboxMessage): Long

    @Insert
    suspend fun insertOutboxMessage(message: OutboxMessage): Long

    @Update
    suspend fun update(message: OutboxMessage)

    @Update
    suspend fun updateOutboxMessage(message: OutboxMessage)

    @Delete
    suspend fun delete(message: OutboxMessage)

    @Query("""
        UPDATE outbox_messages
        SET status = :status, retry_count = :retryCount, error_message = :error
        WHERE id = :id
    """)
    suspend fun updateStatus(id: Long, status: OutboxMessage.OutboxStatus, retryCount: Int, error: String?)

    @Query("DELETE FROM outbox_messages WHERE id = :id")
    suspend fun deleteOutboxMessage(id: Long)

    // ============================================================================
    // Conversation Creation Queue Methods (Feature 009 - T022)
    // ============================================================================

    /**
     * Get pending conversation creation requests
     *
     * Used by syncOfflineConversationCreations() to retry failed creations
     */
    @Query("""
        SELECT * FROM outbox_messages
        WHERE request_type = 'CREATE_CONVERSATION'
        AND status = 'PENDING'
        ORDER BY timestamp ASC
    """)
    suspend fun getPendingConversationCreations(): List<OutboxMessage>

    /**
     * Get failed conversation creation requests
     *
     * Used for UI display of permanently failed creations
     */
    @Query("""
        SELECT * FROM outbox_messages
        WHERE request_type = 'CREATE_CONVERSATION'
        AND status = 'FAILED'
        ORDER BY timestamp ASC
    """)
    suspend fun getFailedConversationCreations(): List<OutboxMessage>

    /**
     * Get conversation creation request by target user ID
     *
     * Used to check if creation request already queued for a user
     */
    @Query("""
        SELECT * FROM outbox_messages
        WHERE request_type = 'CREATE_CONVERSATION'
        AND target_user_id = :userId
        AND status IN ('PENDING', 'SENDING')
        LIMIT 1
    """)
    suspend fun getConversationCreationByUserId(userId: Int): OutboxMessage?
}
