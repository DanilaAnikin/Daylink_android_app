// data/local/dao/DatabaseViewDao.kt
package com.daylink.app.data.local.dao

import androidx.room.*
import com.daylink.app.data.local.entities.DatabaseViewEntity
import kotlinx.coroutines.flow.Flow

/**
 * DatabaseViewDao - Data Access Object for DatabaseViewEntity
 *
 * Provides queries for:
 * - Fetching database views by page or project
 * - CRUD operations
 *
 * ## Feature 020: Notion-Inspired UI Refactoring
 * Manages configurable database views (Table, Board, Calendar, Gallery, List).
 */
@Dao
interface DatabaseViewDao {

    /**
     * Get all database views for a page
     */
    @Query("SELECT * FROM database_views WHERE page_id = :pageId ORDER BY created_at DESC")
    fun getByPage(pageId: String): Flow<List<DatabaseViewEntity>>

    /**
     * Get all database views for a project
     */
    @Query("SELECT * FROM database_views WHERE project_id = :projectId ORDER BY created_at DESC")
    fun getByProject(projectId: String): Flow<List<DatabaseViewEntity>>

    /**
     * Get a single database view by ID (suspend for one-time fetch)
     */
    @Query("SELECT * FROM database_views WHERE id = :viewId")
    suspend fun getById(viewId: String): DatabaseViewEntity?

    /**
     * Get a single database view by ID as Flow (reactive updates)
     */
    @Query("SELECT * FROM database_views WHERE id = :viewId")
    fun getByIdFlow(viewId: String): Flow<DatabaseViewEntity?>

    /**
     * Get database views by type for a page
     */
    @Query("SELECT * FROM database_views WHERE page_id = :pageId AND view_type = :viewType")
    fun getByPageAndType(pageId: String, viewType: String): Flow<List<DatabaseViewEntity>>

    /**
     * Get database views by type for a project
     */
    @Query("SELECT * FROM database_views WHERE project_id = :projectId AND view_type = :viewType")
    fun getByProjectAndType(projectId: String, viewType: String): Flow<List<DatabaseViewEntity>>

    /**
     * Insert or replace database view
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(view: DatabaseViewEntity)

    /**
     * Insert multiple database views (for bulk sync)
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(views: List<DatabaseViewEntity>)

    /**
     * Update existing database view
     */
    @Update
    suspend fun update(view: DatabaseViewEntity)

    /**
     * Delete database view
     */
    @Delete
    suspend fun delete(view: DatabaseViewEntity)

    /**
     * Delete database view by ID
     */
    @Query("DELETE FROM database_views WHERE id = :viewId")
    suspend fun deleteById(viewId: String)

    /**
     * Delete all database views for a page
     */
    @Query("DELETE FROM database_views WHERE page_id = :pageId")
    suspend fun deleteByPage(pageId: String)

    /**
     * Delete all database views for a project
     */
    @Query("DELETE FROM database_views WHERE project_id = :projectId")
    suspend fun deleteByProject(projectId: String)

    /**
     * Get count of database views for a page
     */
    @Query("SELECT COUNT(*) FROM database_views WHERE page_id = :pageId")
    suspend fun countByPage(pageId: String): Int

    /**
     * Get count of database views for a project
     */
    @Query("SELECT COUNT(*) FROM database_views WHERE project_id = :projectId")
    suspend fun countByProject(projectId: String): Int
}
