package com.daylink.app.data.chat

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * DAO for UnreadStatus entity (T018)
 */
@Dao
interface UnreadStatusDao {
    @Query("SELECT * FROM unread_status WHERE conversation_id = :conversationId AND user_id = :userId")
    suspend fun getUnreadStatus(conversationId: String, userId: String): UnreadStatus?

    @Query("""
        SELECT COALESCE(SUM(unread_count), 0)
        FROM unread_status
        WHERE user_id = :userId AND is_muted = 0
    """)
    fun getTotalUnreadCount(userId: String): Flow<Int>

    @Query("""
        SELECT COALESCE(SUM(unread_count), 0)
        FROM unread_status
        WHERE user_id = :userId
        AND conversation_id IN (SELECT id FROM direct_conversations)
        AND is_muted = 0
    """)
    fun getDirectMessagesUnreadCount(userId: String): Flow<Int>

    @Query("""
        SELECT COALESCE(SUM(unread_count), 0)
        FROM unread_status
        WHERE user_id = :userId
        AND conversation_id IN (SELECT id FROM group_conversations)
        AND is_muted = 0
    """)
    fun getWorkspacesUnreadCount(userId: String): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertUnreadStatus(status: UnreadStatus)

    @Query("""
        UPDATE unread_status
        SET unread_count = 0, last_read_timestamp = :timestamp
        WHERE conversation_id = :conversationId AND user_id = :userId
    """)
    suspend fun markAsRead(conversationId: String, userId: String, timestamp: Long)

    @Query("""
        UPDATE unread_status
        SET unread_count = unread_count + 1
        WHERE conversation_id = :conversationId AND user_id = :userId
    """)
    suspend fun incrementUnread(conversationId: String, userId: String)

    @Query("""
        UPDATE unread_status
        SET is_muted = :isMuted
        WHERE conversation_id = :conversationId AND user_id = :userId
    """)
    suspend fun setMuted(conversationId: String, userId: String, isMuted: Boolean)
}
