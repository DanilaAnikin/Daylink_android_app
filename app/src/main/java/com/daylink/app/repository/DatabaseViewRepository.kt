/**
 * DatabaseViewRepository.kt - Database view data access abstraction layer
 *
 * Part of Feature 020: Phase 6 - User Story 4 (Manage Projects and Issues)
 * Implements Repository Pattern for database view CRUD operations with offline-first support.
 *
 * Architecture Layer: Data Layer - Repository Pattern
 * Dependencies: Room (local), SharedPreferences (view selection persistence)
 *
 * Key Features:
 * - Database view CRUD operations
 * - View selection persistence (last selected view per project)
 * - Filter/sort configuration management
 * - LRU cache for view configurations (20 views max)
 *
 * @since 2025-10-19
 * @see DatabaseViewRepositoryImpl for concrete implementation
 * @see com.daylink.app.data.local.dao.DatabaseViewDao for local data access
 */
package com.daylink.app.repository

import com.daylink.app.data.local.entities.DatabaseViewEntity
import com.daylink.app.data.local.enums.DatabaseViewType
import com.daylink.app.util.ApiResult
import kotlinx.coroutines.flow.Flow

/**
 * Repository interface for database view operations.
 *
 * Implements offline-first pattern with the following guarantees:
 * - All query methods return Flow for reactive UI updates
 * - View selection persists across app restarts
 * - LRU cache prevents memory bloat (20 views max)
 *
 * **Offline-First Pattern**:
 * 1. Query operations: Read from Room database (always available offline)
 * 2. Mutation operations: Write to Room database (no network dependency)
 * 3. Persistence: SharedPreferences for last selected view per project
 *
 * **Thread Safety**: All suspend functions are safe to call from any coroutine context.
 * Flow emissions occur on the database query dispatcher.
 *
 * @since 2025-10-19
 */
interface DatabaseViewRepository {

    /**
     * Retrieves all database views for a project with reactive updates.
     *
     * Returns Flow that emits whenever views change in the database.
     * Views are sorted by created_at DESC (newest first).
     *
     * **Offline Behavior**: Always succeeds, returns cached data from Room database.
     *
     * @param projectId UUID of the project
     * @return Flow emitting List of database views, updates when database changes
     */
    fun getViewsForProject(projectId: String): Flow<List<DatabaseViewEntity>>

    /**
     * Retrieves all database views for a page with reactive updates.
     *
     * Returns Flow that emits whenever views change in the database.
     * Views are sorted by created_at DESC (newest first).
     *
     * **Offline Behavior**: Always succeeds, returns cached data from Room database.
     *
     * @param pageId UUID of the page
     * @return Flow emitting List of database views, updates when database changes
     */
    fun getViewsForPage(pageId: String): Flow<List<DatabaseViewEntity>>

    /**
     * Retrieves a single database view by ID with reactive updates.
     *
     * Returns Flow that emits the view whenever it changes in the database.
     * Emits null if the view does not exist or has been deleted.
     *
     * **Offline Behavior**: Always succeeds, returns cached data.
     *
     * @param viewId UUID of the database view
     * @return Flow emitting DatabaseViewEntity or null, updates on database changes
     */
    fun getViewById(viewId: String): Flow<DatabaseViewEntity?>

    /**
     * Retrieves views filtered by type for a project.
     *
     * Returns Flow for reactive updates when views change.
     *
     * **Offline Behavior**: Always succeeds with cached data.
     *
     * @param projectId UUID of the project
     * @param viewType The database view type to filter by
     * @return Flow emitting filtered list of database views
     */
    fun getViewsByType(projectId: String, viewType: DatabaseViewType): Flow<List<DatabaseViewEntity>>

    /**
     * Gets the last selected view for a project.
     *
     * Retrieves the viewId from SharedPreferences and returns the view entity.
     * Returns null if no view was previously selected.
     *
     * **Persistence**: Reads from SharedPreferences for cross-session persistence.
     *
     * @param projectId UUID of the project
     * @return Flow emitting last selected DatabaseViewEntity or null
     */
    fun getLastSelectedView(projectId: String): Flow<DatabaseViewEntity?>

    /**
     * Creates a new database view.
     *
     * Inserts the view into Room database. No network call required.
     *
     * **Offline Behavior**: Always succeeds, writes to local database.
     * **Cache Impact**: LRU cache automatically manages eviction if over 20 views.
     *
     * @param view The database view entity to create
     * @return ApiResult.Success with created DatabaseViewEntity, or Error on validation failure
     */
    suspend fun createView(view: DatabaseViewEntity): ApiResult<DatabaseViewEntity>

    /**
     * Updates an existing database view.
     *
     * Updates the view in Room database by ID.
     *
     * **Offline Behavior**: Always succeeds, writes to local database.
     * **Validation**: Ensures view exists before updating.
     *
     * @param viewId UUID of the view to update
     * @param updates Updated database view entity
     * @return ApiResult.Success with updated DatabaseViewEntity, or Error if view not found
     */
    suspend fun updateView(viewId: String, updates: DatabaseViewEntity): ApiResult<DatabaseViewEntity>

    /**
     * Updates the last selected view for a project.
     *
     * Persists the viewId to SharedPreferences for cross-session retention.
     * Used when user switches between database views.
     *
     * **Persistence**: Writes to SharedPreferences (survives app restarts).
     * **Performance**: <100ms write operation.
     *
     * @param projectId UUID of the project
     * @param viewId UUID of the selected database view
     */
    suspend fun updateLastSelectedView(projectId: String, viewId: String)

    /**
     * Deletes a database view.
     *
     * Removes the view from Room database by ID.
     * If this was the last selected view, clears the selection.
     *
     * **Offline Behavior**: Always succeeds, removes from local database.
     * **Side Effects**: Clears last selected view if deleted view was selected.
     *
     * @param viewId UUID of the view to delete
     * @return ApiResult.Success on deletion, or Error if view not found
     */
    suspend fun deleteView(viewId: String): ApiResult<Unit>

    /**
     * Counts database views for a project.
     *
     * Used for statistics and LRU cache size management.
     *
     * @param projectId UUID of the project
     * @return Number of database views for the project
     */
    suspend fun countViewsForProject(projectId: String): Int

    /**
     * Clears the LRU cache.
     *
     * Removes all cached view configurations from memory.
     * Database entries remain intact.
     *
     * **Use Case**: Memory pressure, testing, or manual cache invalidation.
     */
    suspend fun clearCache()
}
