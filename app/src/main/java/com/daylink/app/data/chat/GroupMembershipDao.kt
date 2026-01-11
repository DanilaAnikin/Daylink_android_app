package com.daylink.app.data.chat

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.daylink.app.data.local.entities.GroupMembershipEntity
import kotlinx.coroutines.flow.Flow

/**
 * DAO for GroupMembershipEntity (group chat membership)
 *
 * Renamed from WorkspaceMembershipDao to GroupMembershipDao for clarity.
 * Manages membership in group chat conversations (not organizational workspaces).
 *
 * NOTE: Table is "group_memberships" (renamed from workspace_memberships in MIGRATION_13_14)
 */
@Dao
interface GroupMembershipDao {
    @Query("""
        SELECT u.* FROM chat_users u
        INNER JOIN group_memberships gm ON u.id = gm.user_id
        WHERE gm.group_id = :groupId
        ORDER BY gm.joined_at ASC
    """)
    fun getGroupMembers(groupId: String): Flow<List<User>>

    @Query("""
        SELECT u.* FROM chat_users u
        INNER JOIN group_memberships gm ON u.id = gm.user_id
        WHERE gm.group_id = :groupId
        AND (u.username LIKE '%' || :query || '%' OR u.email LIKE '%' || :query || '%')
        ORDER BY u.username ASC
        LIMIT 5
    """)
    suspend fun searchGroupMembers(groupId: String, query: String): List<User>

    @Query("SELECT COUNT(*) FROM group_memberships WHERE group_id = :groupId")
    suspend fun getMemberCount(groupId: String): Int

    @Query("SELECT role FROM group_memberships WHERE group_id = :groupId AND user_id = :userId")
    suspend fun getUserRole(groupId: String, userId: String): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMembership(membership: GroupMembershipEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMemberships(memberships: List<GroupMembershipEntity>)

    @Query("DELETE FROM group_memberships WHERE group_id = :groupId AND user_id = :userId")
    suspend fun removeMembership(groupId: String, userId: String)
}
