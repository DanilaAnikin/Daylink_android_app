package com.danila.voiceassistant.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface ChatMessageDao {
    
    @Query("SELECT * FROM chat_messages WHERE userId = :userId ORDER BY timestamp DESC")
    fun getAllMessagesForUser(userId: String): Flow<List<ChatMessage>>
    
    @Query("SELECT * FROM chat_messages WHERE userId = :userId ORDER BY timestamp DESC LIMIT :limit")
    suspend fun getRecentMessagesForUser(userId: String, limit: Int = 50): List<ChatMessage>
    
    @Query("""
        SELECT * FROM chat_messages 
        WHERE userId = :userId 
        AND (userMessage LIKE '%' || :query || '%' OR assistantResponse LIKE '%' || :query || '%')
        ORDER BY timestamp DESC
    """)
    suspend fun searchMessages(userId: String, query: String): List<ChatMessage>
    
    @Query("""
        SELECT * FROM chat_messages 
        WHERE userId = :userId 
        AND timestamp BETWEEN :startTime AND :endTime 
        ORDER BY timestamp DESC
    """)
    suspend fun getMessagesByDateRange(userId: String, startTime: Long, endTime: Long): List<ChatMessage>
    
    @Query("SELECT DISTINCT category FROM chat_messages WHERE userId = :userId AND category IS NOT NULL")
    suspend fun getCategoriesForUser(userId: String): List<String>
    
    @Query("SELECT * FROM chat_messages WHERE userId = :userId AND category = :category ORDER BY timestamp DESC")
    suspend fun getMessagesByCategory(userId: String, category: String): List<ChatMessage>
    
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: ChatMessage)
    
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessages(messages: List<ChatMessage>)
    
    @Update
    suspend fun updateMessage(message: ChatMessage)
    
    @Delete
    suspend fun deleteMessage(message: ChatMessage)
    
    @Query("DELETE FROM chat_messages WHERE userId = :userId")
    suspend fun deleteAllMessagesForUser(userId: String)
    
    @Query("DELETE FROM chat_messages WHERE timestamp < :beforeTime")
    suspend fun deleteOldMessages(beforeTime: Long)
    
    @Query("SELECT COUNT(*) FROM chat_messages WHERE userId = :userId")
    suspend fun getMessageCountForUser(userId: String): Int
}