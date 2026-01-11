package com.daylink.app.data.chat

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.daylink.app.data.local.entities.GroupEntity
import kotlinx.coroutines.flow.Flow

/**
 * DAO for GroupEntity (group chat conversations)
 *
 * Renamed from WorkspaceConversationDao to GroupConversationDao for clarity.
 * Groups represent collaborative messaging channels (not organizational workspaces).
 *
 * NOTE: Table is "group_conversations" (renamed from workspace_conversations in MIGRATION_13_14)
 */
@Dao
interface GroupConversationDao {
    @Query("SELECT * FROM group_conversations WHERE is_archived = 0 ORDER BY last_message_at DESC")
    fun getAllGroups(): Flow<List<GroupEntity>>

    @Query("SELECT * FROM group_conversations WHERE id = :groupId")
    suspend fun getGroupById(groupId: String): GroupEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGroup(group: GroupEntity)

    @Update
    suspend fun updateGroup(group: GroupEntity)

    @Query("""
        UPDATE group_conversations
        SET last_message_at = :timestamp
        WHERE id = :groupId
    """)
    suspend fun updateLastMessage(groupId: String, timestamp: Long)

    @Query("UPDATE group_conversations SET member_count = :count WHERE id = :groupId")
    suspend fun updateMemberCount(groupId: String, count: Int)

    @Query("DELETE FROM group_conversations WHERE id = :groupId")
    suspend fun deleteGroup(groupId: String)
}
