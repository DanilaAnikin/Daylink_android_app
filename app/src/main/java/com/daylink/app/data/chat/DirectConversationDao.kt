package com.daylink.app.data.chat

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/**
 * DAO for DirectConversation entity (T013)
 *
 * Reactive queries using Flow for UI updates
 */
@Dao
interface DirectConversationDao {
    /**
     * Get all non-archived conversations, sorted by most recent
     * Uses COALESCE to handle NULL last_message_at (treats as created_at for new conversations)
     */
    @Query("""
        SELECT * FROM direct_conversations
        WHERE is_archived = 0
        ORDER BY COALESCE(last_message_at, created_at) DESC
    """)
    fun getAllConversations(): Flow<List<DirectConversation>>

    /**
     * Get conversation by ID
     */
    @Query("SELECT * FROM direct_conversations WHERE id = :conversationId")
    suspend fun getConversationById(conversationId: String): DirectConversation?

    /**
     * Find conversation between two users (order-independent)
     */
    @Query("""
        SELECT * FROM direct_conversations
        WHERE (participant1_id = :userId1 AND participant2_id = :userId2)
           OR (participant1_id = :userId2 AND participant2_id = :userId1)
        LIMIT 1
    """)
    suspend fun getConversationBetweenUsers(userId1: String, userId2: String): DirectConversation?

    /**
     * Insert or replace conversation
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertConversation(conversation: DirectConversation)

    /**
     * Update conversation
     */
    @Update
    suspend fun updateConversation(conversation: DirectConversation)

    /**
     * Update last message metadata
     */
    @Query("""
        UPDATE direct_conversations
        SET last_message_at = :timestamp, last_message_preview = :preview
        WHERE id = :conversationId
    """)
    suspend fun updateLastMessage(conversationId: String, timestamp: Long, preview: String)

    /**
     * Delete conversation
     */
    @Query("DELETE FROM direct_conversations WHERE id = :conversationId")
    suspend fun deleteConversation(conversationId: String)
}
