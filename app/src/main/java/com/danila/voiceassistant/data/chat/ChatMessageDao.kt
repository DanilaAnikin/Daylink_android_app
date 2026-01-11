package com.danila.voiceassistant.data.chat

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/**
 * DAO for ChatMessage entity (T016)
 */
@Dao
interface ChatMessageDao {
    @Query("""
        SELECT * FROM chat_thread_messages
        WHERE conversation_id = :conversationId
        ORDER BY timestamp ASC
        LIMIT :limit OFFSET :offset
    """)
    fun getConversationMessages(
        conversationId: String,
        limit: Int = 50,
        offset: Int = 0
    ): Flow<List<ChatMessage>>

    @Query("""
        SELECT * FROM chat_thread_messages
        WHERE conversation_id = :conversationId
        ORDER BY timestamp DESC
        LIMIT :limit
    """)
    suspend fun getConversationMessagesList(
        conversationId: String,
        limit: Int = 50
    ): List<ChatMessage>

    @Query("""
        SELECT * FROM chat_thread_messages
        WHERE workspace_id = :workspaceId
        ORDER BY timestamp ASC
        LIMIT :limit OFFSET :offset
    """)
    fun getWorkspaceMessages(
        workspaceId: String,
        limit: Int = 50,
        offset: Int = 0
    ): Flow<List<ChatMessage>>

    @Query("SELECT * FROM chat_thread_messages WHERE id = :messageId")
    suspend fun getMessageById(messageId: String): ChatMessage?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: ChatMessage)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessages(messages: List<ChatMessage>)

    @Update
    suspend fun updateMessage(message: ChatMessage)

    @Query("UPDATE chat_thread_messages SET sync_status = :status WHERE id = :messageId")
    suspend fun updateSyncStatus(messageId: String, status: ChatMessage.SyncStatus)

    @Query("""
        UPDATE chat_thread_messages
        SET delivered_at = :deliveredAt, read_at = :readAt
        WHERE id = :messageId
    """)
    suspend fun updateMessageDeliveryStatus(messageId: String, deliveredAt: Long?, readAt: Long?)

    @Query("""
        SELECT * FROM chat_thread_messages
        WHERE sync_status = 'PENDING' OR sync_status = 'FAILED'
        ORDER BY timestamp ASC
    """)
    suspend fun getUnsyncedMessages(): List<ChatMessage>

    @Query("DELETE FROM chat_thread_messages WHERE id = :messageId")
    suspend fun deleteMessage(messageId: String)
}
