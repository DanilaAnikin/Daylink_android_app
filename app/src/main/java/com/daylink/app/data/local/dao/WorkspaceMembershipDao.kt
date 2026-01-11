package com.daylink.app.data.local.dao

import androidx.room.*
import com.daylink.app.data.local.entities.WorkspaceMembershipEntity
import kotlinx.coroutines.flow.Flow

/**
 * WorkspaceMembershipDao - Data Access Object for WorkspaceMembershipEntity
 *
 * Provides queries for:
 * - Fetching user's workspace memberships
 * - Getting user's role in specific workspace (FR-012)
 * - Fetching workspace members
 * - CRUD operations for membership management
 *
 * Key Methods:
 * - getUserRole(): Returns user's role in workspace (FR-012)
 * - getMembershipByWorkspaceAndUser(): Checks membership existence (FR-016c)
 */
@Dao
interface WorkspaceMembershipDao {

    /**
     * Get all workspaces for a user with reactive updates
     */
    @Query("SELECT * FROM workspace_memberships WHERE user_id = :userId ORDER BY joined_at DESC")
    fun observeUserMemberships(userId: String): Flow<List<WorkspaceMembershipEntity>>

    /**
     * Get all members of a workspace
     */
    @Query("SELECT * FROM workspace_memberships WHERE workspace_id = :workspaceId ORDER BY joined_at ASC")
    fun getMembersByWorkspace(workspaceId: String): Flow<List<WorkspaceMembershipEntity>>

    /**
     * Get all members of a workspace as suspend function (one-time fetch)
     */
    @Query("SELECT * FROM workspace_memberships WHERE workspace_id = :workspaceId ORDER BY joined_at ASC")
    suspend fun getMembersByWorkspaceSync(workspaceId: String): List<WorkspaceMembershipEntity>

    /**
     * Get user's membership in specific workspace (FR-016c)
     * Used to check if membership exists before creating
     *
     * @param workspaceId Workspace UUID
     * @param userId User UUID
     * @return Membership entity or null if not a member
     */
    @Query("SELECT * FROM workspace_memberships WHERE workspace_id = :workspaceId AND user_id = :userId")
    suspend fun getMembershipByWorkspaceAndUser(
        workspaceId: String,
        userId: String
    ): WorkspaceMembershipEntity?

    /**
     * Get user's role in specific workspace (FR-012)
     * Used for permission checks
     *
     * @param workspaceId Workspace UUID
     * @param userId User UUID
     * @return Role string ("owner", "admin", "editor", "viewer") or null if not a member
     */
    @Query("SELECT role FROM workspace_memberships WHERE workspace_id = :workspaceId AND user_id = :userId")
    suspend fun getUserRole(workspaceId: String, userId: String): String?

    /**
     * Get user's role as Flow (reactive updates)
     */
    @Query("SELECT role FROM workspace_memberships WHERE workspace_id = :workspaceId AND user_id = :userId")
    fun getUserRoleFlow(workspaceId: String, userId: String): Flow<String?>

    /**
     * Check if user is member of workspace
     */
    @Query("SELECT EXISTS(SELECT 1 FROM workspace_memberships WHERE workspace_id = :workspaceId AND user_id = :userId LIMIT 1)")
    suspend fun isMember(workspaceId: String, userId: String): Boolean

    /**
     * Check if user is owner of workspace
     */
    @Query("SELECT EXISTS(SELECT 1 FROM workspace_memberships WHERE workspace_id = :workspaceId AND user_id = :userId AND role = 'owner' LIMIT 1)")
    suspend fun isOwner(workspaceId: String, userId: String): Boolean

    /**
     * Check if user has admin or owner role
     */
    @Query("SELECT EXISTS(SELECT 1 FROM workspace_memberships WHERE workspace_id = :workspaceId AND user_id = :userId AND role IN ('owner', 'admin') LIMIT 1)")
    suspend fun hasAdminAccess(workspaceId: String, userId: String): Boolean

    /**
     * Check if user has edit permissions (owner, admin, or editor)
     */
    @Query("SELECT EXISTS(SELECT 1 FROM workspace_memberships WHERE workspace_id = :workspaceId AND user_id = :userId AND role IN ('owner', 'admin', 'editor') LIMIT 1)")
    suspend fun canEdit(workspaceId: String, userId: String): Boolean

    /**
     * Get member count for workspace
     */
    @Query("SELECT COUNT(*) FROM workspace_memberships WHERE workspace_id = :workspaceId")
    suspend fun countMembers(workspaceId: String): Int

    /**
     * Get owners of workspace (should be exactly 1)
     */
    @Query("SELECT * FROM workspace_memberships WHERE workspace_id = :workspaceId AND role = 'owner'")
    suspend fun getOwners(workspaceId: String): List<WorkspaceMembershipEntity>

    /**
     * Insert or replace membership
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(membership: WorkspaceMembershipEntity)

    /**
     * Insert multiple memberships (for bulk sync)
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(memberships: List<WorkspaceMembershipEntity>)

    /**
     * Update membership (primarily for role changes)
     */
    @Update
    suspend fun update(membership: WorkspaceMembershipEntity)

    /**
     * Delete membership (remove user from workspace)
     */
    @Delete
    suspend fun delete(membership: WorkspaceMembershipEntity)

    /**
     * Delete membership by composite key
     */
    @Query("DELETE FROM workspace_memberships WHERE workspace_id = :workspaceId AND user_id = :userId")
    suspend fun deleteByWorkspaceAndUser(workspaceId: String, userId: String)

    /**
     * Delete all memberships for a workspace (for workspace cleanup)
     */
    @Query("DELETE FROM workspace_memberships WHERE workspace_id = :workspaceId")
    suspend fun deleteByWorkspace(workspaceId: String)

    /**
     * Delete all memberships for a user (for user cleanup)
     */
    @Query("DELETE FROM workspace_memberships WHERE user_id = :userId")
    suspend fun deleteByUser(userId: String)
}
