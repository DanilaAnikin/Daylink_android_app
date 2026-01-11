package com.daylink.app.data.local.dao

import androidx.room.*
import com.daylink.app.data.local.entities.WorkspaceEntity
import kotlinx.coroutines.flow.Flow

/**
 * WorkspaceDao - Data Access Object for WorkspaceEntity
 *
 * Provides queries for:
 * - Fetching all workspaces with reactive updates (Flow)
 * - Finding personal workspace by owner ID (FR-016b)
 * - CRUD operations (insert, update, delete)
 * - Workspace member count queries
 *
 * Key Methods:
 * - getPersonalWorkspace(): Finds workspace where ownerId == userId (FR-016b)
 * - observeWorkspaces(): Returns Flow of all workspaces (FR-016a)
 */
@Dao
interface WorkspaceDao {

    /**
     * Get all workspaces ordered by creation date (oldest first)
     * Returns Flow for reactive updates (FR-016a)
     */
    @Query("SELECT * FROM workspaces ORDER BY created_at ASC")
    fun observeWorkspaces(): Flow<List<WorkspaceEntity>>

    /**
     * Get all workspaces as suspend function (one-time fetch)
     */
    @Query("SELECT * FROM workspaces ORDER BY created_at ASC")
    suspend fun getAll(): List<WorkspaceEntity>

    /**
     * Get personal workspace by matching owner_id with user_id (FR-016b)
     * Used to detect personal workspace on app launch after registration
     *
     * @param userId Current user's UUID
     * @return Personal workspace entity or null if not found
     */
    @Query("SELECT * FROM workspaces WHERE owner_id = :userId LIMIT 1")
    suspend fun getPersonalWorkspace(userId: String): WorkspaceEntity?

    /**
     * Get personal workspace by is_personal flag
     * Used by workers and components to directly query for the personal workspace
     *
     * @return Personal workspace entity or null if not found
     */
    @Query("SELECT * FROM workspaces WHERE is_personal = 1 LIMIT 1")
    suspend fun getPersonalWorkspace(): WorkspaceEntity?

    /**
     * Get workspace by ID (suspend for one-time fetch)
     */
    @Query("SELECT * FROM workspaces WHERE id = :workspaceId")
    suspend fun getById(workspaceId: String): WorkspaceEntity?

    /**
     * Get workspace by ID as Flow (reactive updates)
     */
    @Query("SELECT * FROM workspaces WHERE id = :workspaceId")
    fun getByIdFlow(workspaceId: String): Flow<WorkspaceEntity?>

    /**
     * Get active (non-archived) workspaces
     */
    @Query("SELECT * FROM workspaces WHERE is_archived = 0 ORDER BY created_at ASC")
    fun observeActiveWorkspaces(): Flow<List<WorkspaceEntity>>

    /**
     * Get workspaces owned by specific user
     * (Should normally return 1 personal workspace, but handles multiple)
     */
    @Query("SELECT * FROM workspaces WHERE owner_id = :userId ORDER BY created_at ASC")
    fun getByOwner(userId: String): Flow<List<WorkspaceEntity>>

    /**
     * Insert or replace workspace
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(workspace: WorkspaceEntity)

    /**
     * Insert multiple workspaces (for bulk sync from API)
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(workspaces: List<WorkspaceEntity>)

    /**
     * Update existing workspace
     */
    @Update
    suspend fun update(workspace: WorkspaceEntity)

    /**
     * Delete workspace (cascade will delete memberships, projects, issues)
     */
    @Delete
    suspend fun delete(workspace: WorkspaceEntity)

    /**
     * Delete workspace by ID
     */
    @Query("DELETE FROM workspaces WHERE id = :workspaceId")
    suspend fun deleteById(workspaceId: String)

    /**
     * Count total workspaces
     * Used to detect if workspace sync needed on launch
     */
    @Query("SELECT COUNT(*) FROM workspaces")
    suspend fun count(): Int

    /**
     * Count active (non-archived) workspaces
     */
    @Query("SELECT COUNT(*) FROM workspaces WHERE is_archived = 0")
    suspend fun countActive(): Int

    /**
     * Check if workspace exists by ID
     * Used for workspace_id validation before project/issue creation (FR-054)
     */
    @Query("SELECT EXISTS(SELECT 1 FROM workspaces WHERE id = :workspaceId LIMIT 1)")
    suspend fun exists(workspaceId: String): Boolean

    /**
     * Delete all workspaces
     * Used during logout to ensure complete database cleanup
     */
    @Query("DELETE FROM workspaces")
    suspend fun deleteAll()
}
