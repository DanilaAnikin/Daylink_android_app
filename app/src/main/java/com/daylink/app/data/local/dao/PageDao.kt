// data/local/dao/PageDao.kt
package com.daylink.app.data.local.dao

import androidx.room.*
import com.daylink.app.data.local.entities.PageEntity
import kotlinx.coroutines.flow.Flow

/**
 * PageDao - Data Access Object for PageEntity
 *
 * Provides queries for:
 * - Fetching pages by workspace, space, project, or parent page
 * - Full-text search with LIKE operator (upgrade to FTS5 for >1000 pages)
 * - Favorites management
 * - Sync status tracking
 * - CRUD operations
 *
 * ## Feature 020: Notion-Inspired UI Refactoring
 * Core DAO for block-based content management and hierarchical navigation.
 *
 * ## Performance
 * - Search: <1s for 1000 pages (LIKE operator)
 * - Pagination: LIMIT 50 for search results
 * - Indexes: workspace_id, space_id, project_id, parent_page_id, title
 */
@Dao
interface PageDao {

    /**
     * Get all pages in a workspace, ordered by most recently updated
     */
    @Query("SELECT * FROM pages WHERE workspace_id = :workspaceId ORDER BY updated_at DESC")
    fun getByWorkspace(workspaceId: String): Flow<List<PageEntity>>

    /**
     * Get all pages in a space
     */
    @Query("SELECT * FROM pages WHERE space_id = :spaceId ORDER BY updated_at DESC")
    fun getBySpace(spaceId: String): Flow<List<PageEntity>>

    /**
     * Get all pages in a project
     */
    @Query("SELECT * FROM pages WHERE project_id = :projectId ORDER BY updated_at DESC")
    fun getByProject(projectId: String): Flow<List<PageEntity>>

    /**
     * Get nested pages (children of parent page)
     */
    @Query("SELECT * FROM pages WHERE parent_page_id = :parentPageId ORDER BY updated_at DESC")
    fun getByParentPage(parentPageId: String): Flow<List<PageEntity>>

    /**
     * Get favorite pages in workspace
     */
    @Query("SELECT * FROM pages WHERE workspace_id = :workspaceId AND is_favorite = 1 ORDER BY updated_at DESC")
    fun getFavorites(workspaceId: String): Flow<List<PageEntity>>

    /**
     * Search pages by title with prefix match priority.
     *
     * Uses LIKE operator for simple full-text search (suitable for <1000 pages).
     * For larger workspaces, migrate to FTS5 virtual table.
     *
     * Ranking:
     * 1. Prefix matches (title LIKE 'query%') - highest priority
     * 2. Contains matches (title LIKE '%query%') - lower priority
     *
     * Performance: <1s for 1000 pages with proper indexes
     * LIMIT: 50 results to prevent UI performance issues
     *
     * @param workspaceId Scope search to workspace
     * @param query Search term (case-insensitive)
     * @return Pages ordered by relevance (prefix match first, then contains)
     */
    @Query("""
        SELECT * FROM pages
        WHERE workspace_id = :workspaceId
            AND title LIKE '%' || :query || '%'
        ORDER BY
            CASE
                WHEN title LIKE :query || '%' THEN 0
                ELSE 1
            END,
            title ASC
        LIMIT 50
    """)
    fun searchPages(workspaceId: String, query: String): Flow<List<PageEntity>>

    /**
     * Get a single page by ID (suspend for one-time fetch)
     */
    @Query("SELECT * FROM pages WHERE id = :pageId")
    suspend fun getById(pageId: String): PageEntity?

    /**
     * Get a single page by ID as Flow (reactive updates)
     */
    @Query("SELECT * FROM pages WHERE id = :pageId")
    fun getByIdFlow(pageId: String): Flow<PageEntity?>

    /**
     * Insert or replace page
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(page: PageEntity)

    /**
     * Insert multiple pages (for bulk sync)
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(pages: List<PageEntity>)

    /**
     * Update existing page
     */
    @Update
    suspend fun update(page: PageEntity)

    /**
     * Delete page (cascades to nested pages and blocks)
     */
    @Delete
    suspend fun delete(page: PageEntity)

    /**
     * Delete page by ID
     */
    @Query("DELETE FROM pages WHERE id = :pageId")
    suspend fun deleteById(pageId: String)

    /**
     * Update sync status for a page
     */
    @Query("UPDATE pages SET sync_status = :status WHERE id = :pageId")
    suspend fun updateSyncStatus(pageId: String, status: String)

    /**
     * Toggle favorite status
     */
    @Query("UPDATE pages SET is_favorite = NOT is_favorite WHERE id = :pageId")
    suspend fun toggleFavorite(pageId: String)

    /**
     * Set favorite status explicitly
     */
    @Query("UPDATE pages SET is_favorite = :isFavorite WHERE id = :pageId")
    suspend fun setFavorite(pageId: String, isFavorite: Boolean)

    /**
     * Get count of pages in workspace
     */
    @Query("SELECT COUNT(*) FROM pages WHERE workspace_id = :workspaceId")
    suspend fun countByWorkspace(workspaceId: String): Int

    /**
     * Get count of pages in space
     */
    @Query("SELECT COUNT(*) FROM pages WHERE space_id = :spaceId")
    suspend fun countBySpace(spaceId: String): Int

    /**
     * Get count of pages in project
     */
    @Query("SELECT COUNT(*) FROM pages WHERE project_id = :projectId")
    suspend fun countByProject(projectId: String): Int

    /**
     * Get pages pending sync
     */
    @Query("SELECT * FROM pages WHERE sync_status = 'PENDING_SYNC' ORDER BY updated_at ASC")
    suspend fun getPendingSync(): List<PageEntity>

    /**
     * Delete all pages in workspace
     */
    @Query("DELETE FROM pages WHERE workspace_id = :workspaceId")
    suspend fun deleteByWorkspace(workspaceId: String)
}
