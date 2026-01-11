// data/local/dao/FavoriteDao.kt
package com.daylink.app.data.local.dao

import androidx.room.*
import com.daylink.app.data.local.entities.FavoriteEntity
import kotlinx.coroutines.flow.Flow

/**
 * FavoriteDao - Data Access Object for FavoriteEntity
 *
 * Provides queries for:
 * - Fetching favorites by workspace
 * - Finding existing favorites (unique constraint validation)
 * - Managing max 50 favorites per workspace
 * - CRUD operations
 *
 * ## Feature 020: Notion-Inspired UI Refactoring
 * Manages quick access favorites in navigation sidebar.
 *
 * ## Constraints
 * - Max 50 favorites per workspace (enforced in business logic)
 * - Unique: (workspace_id, target_type, target_id)
 */
@Dao
interface FavoriteDao {

    /**
     * Get all favorites in workspace, ordered by sortOrder
     * Returns Flow for reactive updates in favorites section
     */
    @Query("SELECT * FROM favorites WHERE workspace_id = :workspaceId ORDER BY sort_order ASC")
    fun getFavorites(workspaceId: String): Flow<List<FavoriteEntity>>

    /**
     * Find favorite by target (for duplicate checking)
     * Returns null if not found (item not favorited)
     */
    @Query("""
        SELECT * FROM favorites
        WHERE workspace_id = :workspaceId
            AND target_type = :targetType
            AND target_id = :targetId
        LIMIT 1
    """)
    suspend fun findByTarget(workspaceId: String, targetType: String, targetId: String): FavoriteEntity?

    /**
     * Count favorites in workspace (for max 50 limit enforcement)
     */
    @Query("SELECT COUNT(*) FROM favorites WHERE workspace_id = :workspaceId")
    suspend fun countByWorkspace(workspaceId: String): Int

    /**
     * Get maximum sort order for workspace (for inserting new favorites)
     */
    @Query("SELECT MAX(sort_order) FROM favorites WHERE workspace_id = :workspaceId")
    suspend fun getMaxSortOrder(workspaceId: String): Int?

    /**
     * Insert favorite
     * Will fail if unique constraint violated (workspace_id, target_type, target_id)
     */
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(favorite: FavoriteEntity)

    /**
     * Insert or replace favorite (for sync operations)
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrReplace(favorite: FavoriteEntity)

    /**
     * Update existing favorite (e.g., reorder)
     */
    @Update
    suspend fun update(favorite: FavoriteEntity)

    /**
     * Update multiple favorites (for bulk reordering)
     */
    @Update
    suspend fun updateAll(favorites: List<FavoriteEntity>)

    /**
     * Delete favorite
     */
    @Delete
    suspend fun delete(favorite: FavoriteEntity)

    /**
     * Delete favorite by ID
     */
    @Query("DELETE FROM favorites WHERE id = :favoriteId")
    suspend fun deleteById(favoriteId: Int)

    /**
     * Delete favorite by target
     * Used when unfavoriting an item
     */
    @Query("""
        DELETE FROM favorites
        WHERE workspace_id = :workspaceId
            AND target_type = :targetType
            AND target_id = :targetId
    """)
    suspend fun deleteByTarget(workspaceId: String, targetType: String, targetId: String)

    /**
     * Delete all favorites in workspace
     */
    @Query("DELETE FROM favorites WHERE workspace_id = :workspaceId")
    suspend fun deleteByWorkspace(workspaceId: String)

    /**
     * Reorder favorite within workspace
     * Updates sortOrder to move favorite to new position
     */
    @Query("UPDATE favorites SET sort_order = :newSortOrder WHERE id = :favoriteId")
    suspend fun updateSortOrder(favoriteId: Int, newSortOrder: Int)

    /**
     * Get favorites in sort order range (for efficient reordering)
     */
    @Query("""
        SELECT * FROM favorites
        WHERE workspace_id = :workspaceId
            AND sort_order >= :startOrder
            AND sort_order <= :endOrder
        ORDER BY sort_order ASC
    """)
    suspend fun getFavoritesInRange(workspaceId: String, startOrder: Int, endOrder: Int): List<FavoriteEntity>
}
