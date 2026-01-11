// data/local/dao/SpaceDao.kt
package com.daylink.app.data.local.dao

import androidx.room.*
import com.daylink.app.data.local.entities.SpaceEntity
import kotlinx.coroutines.flow.Flow

/**
 * SpaceDao - Data Access Object for SpaceEntity
 *
 * Provides queries for:
 * - Fetching spaces by workspace with reactive updates (Flow)
 * - Fetching single space by ID
 * - Toggling expand/collapse state
 * - CRUD operations (insert, update, delete)
 *
 * ## Feature 020: Notion-Inspired UI Refactoring
 * Supports hierarchical navigation with expand/collapse state management.
 */
@Dao
interface SpaceDao {

    /**
     * Get all spaces in a workspace, ordered by sortOrder
     * Returns Flow for reactive updates in navigation UI
     */
    @Query("SELECT * FROM spaces WHERE workspace_id = :workspaceId ORDER BY sort_order ASC")
    fun getByWorkspace(workspaceId: String): Flow<List<SpaceEntity>>

    /**
     * Get a single space by ID (suspend for one-time fetch)
     */
    @Query("SELECT * FROM spaces WHERE id = :spaceId")
    suspend fun getById(spaceId: String): SpaceEntity?

    /**
     * Get a single space by ID as Flow (reactive updates)
     */
    @Query("SELECT * FROM spaces WHERE id = :spaceId")
    fun getByIdFlow(spaceId: String): Flow<SpaceEntity?>

    /**
     * Toggle expand/collapse state for a space
     * Used in navigation tree to persist UI state
     */
    @Query("UPDATE spaces SET is_expanded = NOT is_expanded WHERE id = :spaceId")
    suspend fun toggleExpansion(spaceId: String)

    /**
     * Set expand state explicitly
     */
    @Query("UPDATE spaces SET is_expanded = :isExpanded WHERE id = :spaceId")
    suspend fun setExpanded(spaceId: String, isExpanded: Boolean)

    /**
     * Get maximum sort order for workspace (for inserting new spaces)
     */
    @Query("SELECT MAX(sort_order) FROM spaces WHERE workspace_id = :workspaceId")
    suspend fun getMaxSortOrder(workspaceId: String): Int?

    /**
     * Insert or replace space
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(space: SpaceEntity)

    /**
     * Insert multiple spaces (for bulk sync)
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(spaces: List<SpaceEntity>)

    /**
     * Update existing space
     */
    @Update
    suspend fun update(space: SpaceEntity)

    /**
     * Delete space (cascades to projects and pages)
     */
    @Delete
    suspend fun delete(space: SpaceEntity)

    /**
     * Delete space by ID
     */
    @Query("DELETE FROM spaces WHERE id = :spaceId")
    suspend fun deleteById(spaceId: String)

    /**
     * Delete all spaces in a workspace
     */
    @Query("DELETE FROM spaces WHERE workspace_id = :workspaceId")
    suspend fun deleteByWorkspace(workspaceId: String)

    /**
     * Update sync status for a space
     */
    @Query("UPDATE spaces SET sync_status = :status WHERE id = :spaceId")
    suspend fun updateSyncStatus(spaceId: String, status: String)

    /**
     * Get count of spaces in workspace
     */
    @Query("SELECT COUNT(*) FROM spaces WHERE workspace_id = :workspaceId")
    suspend fun countByWorkspace(workspaceId: String): Int

    /**
     * Delete all spaces
     * Used during logout to ensure complete database cleanup
     */
    @Query("DELETE FROM spaces")
    suspend fun deleteAll()
}
