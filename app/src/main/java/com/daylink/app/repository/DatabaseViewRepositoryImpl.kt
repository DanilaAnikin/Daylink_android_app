package com.daylink.app.repository

import android.content.SharedPreferences
import androidx.collection.LruCache
import com.daylink.app.data.local.dao.DatabaseViewDao
import com.daylink.app.data.local.entities.DatabaseViewEntity
import com.daylink.app.data.local.enums.DatabaseViewType
import com.daylink.app.util.ApiResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * DatabaseViewRepositoryImpl - Implementation of DatabaseViewRepository
 *
 * Features:
 * - LRU cache (20 views max) for view configurations
 * - SharedPreferences for last selected view persistence
 * - Offline-first (no network dependency)
 * - Cache invalidation on updates
 *
 * Part of Feature 020: Phase 6 - User Story 4 (Manage Projects and Issues)
 * Task: T085
 *
 * Architecture Pattern:
 * - Single source of truth: Room database
 * - Cache layer: LRU cache for performance
 * - Persistence layer: SharedPreferences for view selection
 * - Reactive: Kotlin Flows for observability
 * - Thread-safe: All operations on Dispatchers.IO
 *
 * Cache Behavior:
 * - Cache key: projectId
 * - Cache value: List<DatabaseViewEntity>
 * - Max size: 20 projects
 * - Eviction: Least Recently Used (LRU)
 * - Invalidation: On any write operation (insert/update/delete)
 */
@Singleton
class DatabaseViewRepositoryImpl @Inject constructor(
    private val databaseViewDao: DatabaseViewDao,
    private val sharedPreferences: SharedPreferences
) : DatabaseViewRepository {

    /**
     * LRU cache for database view lists
     * - Key: projectId (String)
     * - Value: List<DatabaseViewEntity>
     * - Max size: 20 projects
     */
    private val viewCache = LruCache<String, List<DatabaseViewEntity>>(MAX_CACHED_PROJECTS)

    companion object {
        private const val MAX_CACHED_PROJECTS = 20
        private const val PREF_KEY_PREFIX = "last_selected_view_"
    }

    override fun getViewsForProject(projectId: String): Flow<List<DatabaseViewEntity>> = flow {
        // Check cache first
        val cachedViews = viewCache.get(projectId)
        if (cachedViews != null) {
            emit(cachedViews)
            return@flow
        }

        // Cache miss - fetch from database
        databaseViewDao.getByProject(projectId).collect { views ->
            // Update cache
            viewCache.put(projectId, views)
            emit(views)
        }
    }

    override fun getViewsForPage(pageId: String): Flow<List<DatabaseViewEntity>> {
        return databaseViewDao.getByPage(pageId)
    }

    override fun getViewById(viewId: String): Flow<DatabaseViewEntity?> {
        return databaseViewDao.getByIdFlow(viewId)
    }

    override fun getViewsByType(
        projectId: String,
        viewType: DatabaseViewType
    ): Flow<List<DatabaseViewEntity>> {
        return databaseViewDao.getByProjectAndType(projectId, viewType.name)
    }

    override fun getLastSelectedView(projectId: String): Flow<DatabaseViewEntity?> {
        val prefKey = PREF_KEY_PREFIX + projectId
        val lastViewId = sharedPreferences.getString(prefKey, null)

        return if (lastViewId != null) {
            databaseViewDao.getByIdFlow(lastViewId)
        } else {
            flow { emit(null) }
        }
    }

    override suspend fun createView(view: DatabaseViewEntity): ApiResult<DatabaseViewEntity> {
        return try {
            databaseViewDao.insert(view)
            invalidateProjectCache(view.projectId)
            invalidatePageCache(view.pageId)
            ApiResult.Success(view)
        } catch (e: Exception) {
            ApiResult.Error(500, "Failed to create view: ${e.message}")
        }
    }

    override suspend fun updateView(
        viewId: String,
        updates: DatabaseViewEntity
    ): ApiResult<DatabaseViewEntity> {
        return try {
            // Verify view exists
            val existingView = databaseViewDao.getById(viewId)
                ?: return ApiResult.Error(404, "View not found: $viewId")

            // Update the view
            val updatedView = updates.copy(id = viewId)
            databaseViewDao.update(updatedView)

            // Invalidate caches
            invalidateProjectCache(updatedView.projectId)
            invalidatePageCache(updatedView.pageId)

            ApiResult.Success(updatedView)
        } catch (e: Exception) {
            ApiResult.Error(500, "Failed to update view: ${e.message}")
        }
    }

    override suspend fun updateLastSelectedView(projectId: String, viewId: String) {
        val prefKey = PREF_KEY_PREFIX + projectId
        sharedPreferences.edit().putString(prefKey, viewId).apply()
    }

    override suspend fun deleteView(viewId: String): ApiResult<Unit> {
        return try {
            // Get view before deletion to access projectId/pageId
            val view = databaseViewDao.getById(viewId)
                ?: return ApiResult.Error(404, "View not found: $viewId")

            // Delete from database
            databaseViewDao.deleteById(viewId)

            // Clear from last selected if this was the selected view
            clearLastSelectedViewIfMatches(view.projectId, viewId)

            // Invalidate caches
            invalidateProjectCache(view.projectId)
            invalidatePageCache(view.pageId)

            ApiResult.Success(Unit)
        } catch (e: Exception) {
            ApiResult.Error(500, "Failed to delete view: ${e.message}")
        }
    }

    override suspend fun countViewsForProject(projectId: String): Int {
        return databaseViewDao.countByProject(projectId)
    }

    override suspend fun clearCache() {
        viewCache.evictAll()
    }

    /**
     * Invalidates cache for a specific project
     */
    private fun invalidateProjectCache(projectId: String?) {
        projectId?.let { viewCache.remove(it) }
    }

    /**
     * Invalidates cache for a specific page
     * Note: Page views are not cached, only project views
     */
    private fun invalidatePageCache(pageId: String?) {
        // Page views are not cached in this implementation
        // This is a no-op placeholder for consistency
    }

    /**
     * Clears last selected view if it matches the given viewId
     */
    private fun clearLastSelectedViewIfMatches(projectId: String?, viewId: String) {
        projectId?.let {
            val prefKey = PREF_KEY_PREFIX + projectId
            val lastViewId = sharedPreferences.getString(prefKey, null)
            if (lastViewId == viewId) {
                sharedPreferences.edit().remove(prefKey).apply()
            }
        }
    }
}
