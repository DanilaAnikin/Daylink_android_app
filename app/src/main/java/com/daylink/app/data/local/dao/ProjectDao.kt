package com.daylink.app.data.local.dao

import androidx.room.*
import com.daylink.app.data.local.entities.ProjectEntity
import kotlinx.coroutines.flow.Flow

/**
 * ProjectDao - Data Access Object for ProjectEntity
 *
 * Provides queries for:
 * - Fetching projects by workspace with reactive updates (Flow)
 * - Fetching single project by ID
 * - CRUD operations (insert, update, delete)
 * - Pagination support via cursor-based queries
 */
@Dao
interface ProjectDao {

    /**
     * Get all projects in a workspace, ordered by most recently updated
     * Returns Flow for reactive updates
     */
    @Query("SELECT * FROM projects WHERE workspace_id = :workspaceId ORDER BY updated_at DESC")
    fun getByWorkspace(workspaceId: String): Flow<List<ProjectEntity>>

    /**
     * Get a single project by ID (suspend for one-time fetch)
     */
    @Query("SELECT * FROM projects WHERE id = :projectId")
    suspend fun getById(projectId: String): ProjectEntity?

    /**
     * Get a single project by ID as Flow (reactive updates)
     */
    @Query("SELECT * FROM projects WHERE id = :projectId")
    fun getByIdFlow(projectId: String): Flow<ProjectEntity?>

    /**
     * Get projects by status filter
     */
    @Query("SELECT * FROM projects WHERE workspace_id = :workspaceId AND status = :status ORDER BY updated_at DESC")
    fun getByWorkspaceAndStatus(workspaceId: String, status: String): Flow<List<ProjectEntity>>

    /**
     * Get projects by priority filter
     */
    @Query("SELECT * FROM projects WHERE workspace_id = :workspaceId AND priority = :priority ORDER BY updated_at DESC")
    fun getByWorkspaceAndPriority(workspaceId: String, priority: String): Flow<List<ProjectEntity>>

    /**
     * Insert or replace project
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(project: ProjectEntity)

    /**
     * Insert multiple projects (for bulk sync)
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(projects: List<ProjectEntity>)

    /**
     * Update existing project
     */
    @Update
    suspend fun update(project: ProjectEntity)

    /**
     * Delete project (cascade will delete tasks)
     */
    @Delete
    suspend fun delete(project: ProjectEntity)

    /**
     * Delete project by ID
     */
    @Query("DELETE FROM projects WHERE id = :projectId")
    suspend fun deleteById(projectId: String)

    /**
     * Delete all projects in workspace (for workspace cleanup)
     */
    @Query("DELETE FROM projects WHERE workspace_id = :workspaceId")
    suspend fun deleteByWorkspace(workspaceId: String)

    /**
     * Count projects in workspace
     */
    @Query("SELECT COUNT(*) FROM projects WHERE workspace_id = :workspaceId")
    suspend fun countByWorkspace(workspaceId: String): Int
}
