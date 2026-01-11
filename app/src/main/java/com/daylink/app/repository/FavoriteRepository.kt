package com.daylink.app.repository

import com.daylink.app.data.local.dao.FavoriteDao
import com.daylink.app.data.local.entities.FavoriteEntity
import com.daylink.app.data.local.enums.FavoriteTargetType
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Repository for managing favorites.
 *
 * Provides business logic for:
 * - Adding favorites with validation (max 50, unique constraint)
 * - Removing favorites
 * - Reordering favorites
 * - Fetching favorites with reactive updates
 *
 * Part of Feature 020: Phase 4 - User Story 2 (Search and Quick Access)
 * Task: T051
 *
 * ## Business Rules
 * - Max 50 favorites per workspace (FR-001)
 * - Unique constraint: One favorite per (workspace_id, target_type, target_id) tuple (FR-002)
 * - Sort order management: 0-indexed, sequential (FR-003)
 *
 * ## Error Handling
 * - Throws IllegalStateException if max favorites reached
 * - Throws IllegalStateException if duplicate favorite
 *
 * ## Usage Example
 * ```kotlin
 * // Add favorite
 * try {
 *     repository.addFavorite("ws-123", FavoriteTargetType.PAGE, "page-456")
 * } catch (e: IllegalStateException) {
 *     // Handle max reached or duplicate
 * }
 *
 * // Get favorites
 * repository.getFavorites("ws-123").collect { favorites ->
 *     // Update UI
 * }
 * ```
 */
@Singleton
class FavoriteRepository @Inject constructor(
    private val favoriteDao: FavoriteDao
) {

    companion object {
        /** Maximum number of favorites per workspace (FR-001) */
        private const val MAX_FAVORITES = 50
    }

    /**
     * Get all favorites for a workspace (sorted by sortOrder).
     *
     * Returns reactive Flow for real-time UI updates.
     *
     * @param workspaceId Workspace to fetch favorites from
     * @return Flow of favorites ordered by sortOrder ASC
     */
    fun getFavorites(workspaceId: String): Flow<List<FavoriteEntity>> {
        return favoriteDao.getFavorites(workspaceId)
    }

    /**
     * Add a favorite.
     *
     * Validates:
     * - Max 50 favorites per workspace (FR-001)
     * - Unique constraint (workspace_id, target_type, target_id) (FR-002)
     *
     * @param workspaceId Workspace to add favorite to
     * @param targetType Type of target (PAGE, PROJECT, SPACE)
     * @param targetId ID of target entity
     * @throws IllegalStateException if max favorites reached or duplicate
     */
    suspend fun addFavorite(
        workspaceId: String,
        targetType: FavoriteTargetType,
        targetId: String
    ) {
        // FR-001: Check max favorites
        val count = favoriteDao.countByWorkspace(workspaceId)
        if (count >= MAX_FAVORITES) {
            throw IllegalStateException("Maximum $MAX_FAVORITES favorites reached")
        }

        // FR-002: Check unique constraint
        val existing = favoriteDao.findByTarget(workspaceId, targetType.name, targetId)
        if (existing != null) {
            throw IllegalStateException("Item already in favorites")
        }

        // FR-003: Insert with next sort order
        val favorite = FavoriteEntity(
            id = 0, // Auto-increment
            workspaceId = workspaceId,
            targetType = targetType,
            targetId = targetId,
            sortOrder = count, // Next available position
            addedAt = System.currentTimeMillis()
        )

        favoriteDao.insert(favorite)
    }

    /**
     * Remove a favorite.
     *
     * @param favoriteId Local ID of favorite to remove
     */
    suspend fun removeFavorite(favoriteId: Int) {
        favoriteDao.deleteById(favoriteId)
    }

    /**
     * Remove favorite by target.
     *
     * Convenience method for unfavoriting without knowing favorite ID.
     *
     * @param workspaceId Workspace containing favorite
     * @param targetType Type of target
     * @param targetId ID of target entity
     */
    suspend fun removeFavoriteByTarget(
        workspaceId: String,
        targetType: FavoriteTargetType,
        targetId: String
    ) {
        favoriteDao.deleteByTarget(workspaceId, targetType.name, targetId)
    }

    /**
     * Reorder favorites.
     *
     * Updates sortOrder for multiple favorites to match new order.
     * Useful for drag-and-drop reordering in UI.
     *
     * @param favoriteIds List of favorite IDs in desired order
     */
    suspend fun reorderFavorites(favoriteIds: List<Int>) {
        favoriteIds.forEachIndexed { index, favoriteId ->
            favoriteDao.updateSortOrder(favoriteId, index)
        }
    }

    /**
     * Check if target is favorited.
     *
     * @param workspaceId Workspace to check
     * @param targetType Type of target
     * @param targetId ID of target entity
     * @return true if favorited, false otherwise
     */
    suspend fun isFavorited(
        workspaceId: String,
        targetType: FavoriteTargetType,
        targetId: String
    ): Boolean {
        return favoriteDao.findByTarget(workspaceId, targetType.name, targetId) != null
    }

    /**
     * Get favorite count for workspace.
     *
     * Useful for showing "X/50 favorites" in UI.
     *
     * @param workspaceId Workspace to count favorites in
     * @return Number of favorites (0-50)
     */
    suspend fun getFavoriteCount(workspaceId: String): Int {
        return favoriteDao.countByWorkspace(workspaceId)
    }

    /**
     * Clear all favorites in workspace.
     *
     * Used during workspace deletion or reset.
     *
     * @param workspaceId Workspace to clear favorites from
     */
    suspend fun clearFavorites(workspaceId: String) {
        favoriteDao.deleteByWorkspace(workspaceId)
    }
}
