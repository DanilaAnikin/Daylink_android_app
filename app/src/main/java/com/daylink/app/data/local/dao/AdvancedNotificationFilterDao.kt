// data/local/dao/AdvancedNotificationFilterDao.kt
package com.daylink.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.daylink.app.data.local.entities.AdvancedNotificationFilterEntity
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object for advanced notification filters.
 *
 * Provides CRUD operations for the sophisticated filtering system with support for:
 * - Priority-based filter ordering (higher priority = evaluated first)
 * - Soft delete functionality (deleted_at column)
 * - Enable/disable toggling without deletion
 * - Reactive updates via Flow
 * - Bulk operations for efficient data management
 *
 * Query Optimization:
 * - Composite index on (workspace_id, priority, created_at) for fast filtering
 * - Soft delete checks in WHERE clauses (deleted_at IS NULL)
 * - ORDER BY priority DESC ensures highest priority filters evaluated first
 *
 * Feature: Advanced Notification Filters
 */
@Dao
interface AdvancedNotificationFilterDao {
    /**
     * Insert new filter
     *
     * Uses REPLACE strategy to handle UUID conflicts during sync.
     *
     * @param filter Filter entity to insert
     * @return Row ID of inserted filter
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(filter: AdvancedNotificationFilterEntity): Long

    /**
     * Insert multiple filters
     *
     * Bulk insert for efficient sync from backend API.
     * Uses REPLACE strategy for idempotent sync operations.
     *
     * @param filters List of filter entities to insert
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(filters: List<AdvancedNotificationFilterEntity>)

    /**
     * Get filter by ID
     *
     * Returns null if filter not found or soft-deleted.
     *
     * @param id Filter UUID
     * @return Filter entity or null
     */
    @Query("SELECT * FROM advanced_notification_filters WHERE id = :id AND deleted_at IS NULL LIMIT 1")
    suspend fun getById(id: String): AdvancedNotificationFilterEntity?

    /**
     * Get all filters for workspace (ordered by priority DESC)
     *
     * Returns filters sorted by:
     * 1. Priority (descending - highest first)
     * 2. Created timestamp (descending - newest first for same priority)
     *
     * Excludes soft-deleted filters.
     *
     * @param workspaceId Workspace UUID
     * @return List of filter entities sorted by priority
     */
    @Query("""
        SELECT * FROM advanced_notification_filters
        WHERE workspace_id = :workspaceId
        AND deleted_at IS NULL
        ORDER BY priority DESC, created_at DESC
    """)
    suspend fun getByWorkspace(workspaceId: String): List<AdvancedNotificationFilterEntity>

    /**
     * Observe filters for workspace (Flow)
     *
     * Returns reactive Flow for UI updates in settings screen.
     * Automatically emits new list when database changes.
     *
     * @param workspaceId Workspace UUID
     * @return Flow of filter list sorted by priority
     */
    @Query("""
        SELECT * FROM advanced_notification_filters
        WHERE workspace_id = :workspaceId
        AND deleted_at IS NULL
        ORDER BY priority DESC, created_at DESC
    """)
    fun observeByWorkspace(workspaceId: String): Flow<List<AdvancedNotificationFilterEntity>>

    /**
     * Get enabled filters for workspace (for real-time evaluation)
     *
     * Returns only filters where is_enabled = true.
     * Used by filter evaluation engine to apply rules to incoming notifications.
     *
     * Performance: Optimized for hot path with composite index.
     *
     * @param workspaceId Workspace UUID
     * @return List of enabled filter entities sorted by priority
     */
    @Query("""
        SELECT * FROM advanced_notification_filters
        WHERE workspace_id = :workspaceId
        AND is_enabled = 1
        AND deleted_at IS NULL
        ORDER BY priority DESC, created_at DESC
    """)
    suspend fun getEnabledByWorkspace(workspaceId: String): List<AdvancedNotificationFilterEntity>

    /**
     * Update filter
     *
     * Updates all fields of existing filter entity.
     * Caller responsible for setting updated_at timestamp.
     *
     * @param filter Filter entity with updated fields
     */
    @Update
    suspend fun update(filter: AdvancedNotificationFilterEntity)

    /**
     * Soft delete filter
     *
     * Sets deleted_at timestamp instead of removing row from database.
     * Enables audit trail and potential undelete functionality.
     *
     * @param id Filter UUID
     * @param deletedAt Deletion timestamp (milliseconds since epoch)
     */
    @Query("""
        UPDATE advanced_notification_filters
        SET deleted_at = :deletedAt, updated_at = :deletedAt
        WHERE id = :id
    """)
    suspend fun softDelete(id: String, deletedAt: Long)

    /**
     * Hard delete filter
     *
     * Permanently removes filter from database.
     * Use sparingly - prefer softDelete for audit trail.
     *
     * @param id Filter UUID
     */
    @Query("DELETE FROM advanced_notification_filters WHERE id = :id")
    suspend fun hardDelete(id: String)

    /**
     * Toggle filter enabled state
     *
     * Efficiently updates only is_enabled and updated_at columns.
     * Used by UI toggle switches in settings screen.
     *
     * @param id Filter UUID
     * @param isEnabled New enabled state
     * @param updatedAt Update timestamp (milliseconds since epoch)
     */
    @Query("""
        UPDATE advanced_notification_filters
        SET is_enabled = :isEnabled, updated_at = :updatedAt
        WHERE id = :id
    """)
    suspend fun toggleEnabled(id: String, isEnabled: Boolean, updatedAt: Long)

    /**
     * Get filter count for workspace
     *
     * Returns total number of non-deleted filters.
     * Used for UI display and quota checking.
     *
     * @param workspaceId Workspace UUID
     * @return Total number of filters (excluding soft-deleted)
     */
    @Query("""
        SELECT COUNT(*) FROM advanced_notification_filters
        WHERE workspace_id = :workspaceId
        AND deleted_at IS NULL
    """)
    suspend fun getFilterCount(workspaceId: String): Int

    /**
     * Delete all filters for workspace (for testing/reset)
     *
     * Hard deletes all filters including soft-deleted ones.
     * Use with caution - typically only for testing or workspace cleanup.
     *
     * @param workspaceId Workspace UUID
     */
    @Query("DELETE FROM advanced_notification_filters WHERE workspace_id = :workspaceId")
    suspend fun deleteAllByWorkspace(workspaceId: String)

    /**
     * Export all filters for workspace (for backup)
     *
     * Returns all non-deleted filters for backup/export functionality.
     * Includes all filter configuration for full restoration.
     *
     * @param workspaceId Workspace UUID
     * @return List of all filter entities (excluding soft-deleted)
     */
    @Query("""
        SELECT * FROM advanced_notification_filters
        WHERE workspace_id = :workspaceId
        AND deleted_at IS NULL
    """)
    suspend fun exportFilters(workspaceId: String): List<AdvancedNotificationFilterEntity>

    /**
     * Delete filters NOT in the provided list of IDs (for backend sync cleanup)
     *
     * Removes local filters that no longer exist on the backend.
     * Used during sync to ensure local database mirrors backend exactly.
     *
     * If keepIds is empty, all filters for workspace will be deleted.
     *
     * @param workspaceId Workspace UUID
     * @param keepIds List of filter IDs to keep (all others will be deleted)
     */
    @Query("""
        DELETE FROM advanced_notification_filters
        WHERE workspace_id = :workspaceId
        AND id NOT IN (:keepIds)
    """)
    suspend fun deleteNotInList(workspaceId: String, keepIds: List<String>)

    /**
     * Delete all filters for workspace when sync returns empty list
     *
     * Used when backend sync returns no filters for a workspace.
     * This ensures local database is cleaned up properly.
     *
     * @param workspaceId Workspace UUID
     */
    @Query("""
        DELETE FROM advanced_notification_filters
        WHERE workspace_id = :workspaceId
    """)
    suspend fun deleteAllForWorkspace(workspaceId: String)
}
