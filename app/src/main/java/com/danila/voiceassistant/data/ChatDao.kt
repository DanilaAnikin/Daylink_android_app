package com.danila.voiceassistant.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface ChatDao {
    
    @Query("SELECT * FROM chats WHERE isActive = 1 ORDER BY lastMessageAt DESC")
    fun getAllActiveChats(): Flow<List<Chat>>
    
    @Query("SELECT * FROM chats WHERE id = :chatId")
    suspend fun getChatById(chatId: String): Chat?
    
    @Query("SELECT * FROM chats WHERE id = :chatId")
    fun getChatByIdFlow(chatId: String): Flow<Chat?>
    
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChat(chat: Chat): Long
    
    @Update
    suspend fun updateChat(chat: Chat)
    
    @Query("UPDATE chats SET lastMessageAt = :timestamp, messageCount = messageCount + 1 WHERE id = :chatId")
    suspend fun updateChatActivity(chatId: String, timestamp: Long = System.currentTimeMillis())
    
    @Query("UPDATE chats SET isActive = 0 WHERE id = :chatId")
    suspend fun softDeleteChat(chatId: String)
    
    @Query("DELETE FROM chats WHERE id = :chatId")
    suspend fun hardDeleteChat(chatId: String)
    
    @Query("SELECT COUNT(*) FROM chats WHERE isActive = 1")
    suspend fun getActiveChatCount(): Int
    
    @Query("SELECT * FROM chats WHERE isActive = 1 ORDER BY createdAt ASC LIMIT 1")
    suspend fun getOldestActiveChat(): Chat?
    
    @Query("UPDATE chats SET name = :name WHERE id = :chatId")
    suspend fun updateChatName(chatId: String, name: String)
    
    @Query("UPDATE chats SET description = :description WHERE id = :chatId")
    suspend fun updateChatDescription(chatId: String, description: String)
    
    @Query("UPDATE chats SET color = :color WHERE id = :chatId")
    suspend fun updateChatColor(chatId: String, color: String)
    
    @Query("UPDATE chats SET emoji = :emoji WHERE id = :chatId")
    suspend fun updateChatEmoji(chatId: String, emoji: String)
    
    @Query("""
        UPDATE chats 
        SET messageCount = (SELECT COUNT(*) FROM messages WHERE chatId = chats.id)
        WHERE id = :chatId
    """)
    suspend fun updateChatMessageCount(chatId: String)
    
    @Query("""
        UPDATE chats 
        SET messageCount = (SELECT COUNT(*) FROM messages WHERE chatId = chats.id)
    """)
    suspend fun updateAllChatMessageCounts()
}
