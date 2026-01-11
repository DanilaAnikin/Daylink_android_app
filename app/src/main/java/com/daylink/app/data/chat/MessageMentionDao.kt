package com.daylink.app.data.chat

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

/**
 * DAO for MessageMention entity (T017)
 */
@Dao
interface MessageMentionDao {
    @Query("SELECT * FROM message_mentions WHERE message_id = :messageId")
    suspend fun getMentionsForMessage(messageId: String): List<MessageMention>

    @Query("""
        SELECT m.* FROM message_mentions m
        WHERE m.mentioned_user_id = :userId
        ORDER BY m.message_id DESC
    """)
    suspend fun getMentionsForUser(userId: Int): List<MessageMention>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMention(mention: MessageMention)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMentions(mentions: List<MessageMention>)

    @Query("DELETE FROM message_mentions WHERE message_id = :messageId")
    suspend fun deleteMentionsForMessage(messageId: String)
}
