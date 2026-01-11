package com.daylink.app.repository

import android.util.Log
import com.daylink.app.data.modules.Module
import com.daylink.app.data.preferences.ModulePreferences
import com.daylink.app.network.ModuleApiService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Repository for pluggable modules.
 *
 * Coordinates module data fetching from API and local visibility preferences.
 * Implements offline-first strategy with 24-hour cache TTL.
 */
@Singleton
class ModuleRepository @Inject constructor(
    private val apiService: ModuleApiService,
    private val preferences: ModulePreferences
) {

    companion object {
        private const val TAG = "ModuleRepository"
    }

    /**
     * Fetch modules from backend with optional cache fallback.
     *
     * @param forceRefresh If true, always fetch from API even if cache is fresh
     * @return Result containing list of modules or error
     */
    suspend fun fetchModules(forceRefresh: Boolean = false): Result<List<Module>> = withContext(Dispatchers.IO) {
        Log.d(TAG, "fetchModules called: forceRefresh=$forceRefresh, cacheStale=${preferences.isCacheStale()}")

        // If not forcing refresh and cache is fresh, return cached data
        if (!forceRefresh && !preferences.isCacheStale()) {
            val cached = preferences.getModulesCache()
            if (cached.isNotEmpty()) {
                Log.d(TAG, "Using fresh cached modules (${cached.size} items): ${cached.map { it.identifier }}")
                return@withContext Result.success(cached)
            }
        }

        try {
            Log.d(TAG, "Fetching modules from backend...")
            val response = apiService.getModules()

            if (response.isSuccessful && response.body() != null) {
                val modules = response.body()!!.modules
                    .filter { it.enabled } // Only include enabled modules
                    .filter { it.scope == "application" } // Only include application-scoped modules (exclude workspace-scoped like chat, notifications)
                Log.d(TAG, "Fetched ${modules.size} application-scoped modules from backend: ${modules.map { it.identifier }}")

                // Save to cache
                preferences.saveModulesCache(modules)
                Log.d(TAG, "Cached modules successfully")

                Result.success(modules)
            } else {
                Log.e(TAG, "API error: ${response.code()} ${response.message()}")

                // Fallback to cache
                val cachedModules = preferences.getModulesCache()
                if (cachedModules.isNotEmpty()) {
                    Log.w(TAG, "Using cached modules (${cachedModules.size} items)")
                    Result.success(cachedModules)
                } else {
                    Result.failure(Exception("Failed to fetch modules: ${response.message()}"))
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Network error fetching modules", e)

            // Fallback to cache
            val cachedModules = preferences.getModulesCache()
            if (cachedModules.isNotEmpty()) {
                Log.w(TAG, "Network error, using cached modules (${cachedModules.size} items)")
                Result.success(cachedModules)
            } else {
                Result.failure(e)
            }
        }
    }

    /**
     * Get visible modules for navigation.
     *
     * Filters modules where:
     * - enabled=true (backend-controlled) - already filtered in fetchModules
     * - scope="application" (backend-controlled) - already filtered in fetchModules
     * - user visibility preference=true (local)
     *
     * Sorts by nav_order ascending.
     *
     * @return List of visible modules
     */
    fun getVisibleModules(): List<Module> {
        val allModules = preferences.getModulesCache()

        val visibleModules = allModules
            .filter { preferences.isModuleVisible(it.identifier) } // Only user-visible modules
            .sortedBy { it.navOrder } // Sort by navigation order

        Log.d(TAG, "getVisibleModules: Returning ${visibleModules.size} modules: ${visibleModules.map { it.identifier }}")
        return visibleModules
    }

    /**
     * Check if module is visible in navigation.
     *
     * @param identifier Module identifier
     * @return true if module is visible
     */
    fun isModuleVisible(identifier: String): Boolean {
        return preferences.isModuleVisible(identifier)
    }

    /**
     * Set module visibility preference.
     *
     * @param identifier Module identifier
     * @param visible Whether module should be shown in navigation
     */
    fun setModuleVisible(identifier: String, visible: Boolean) {
        Log.d(TAG, "Setting module $identifier visibility to $visible")
        preferences.setModuleVisible(identifier, visible)
        val actualVisibility = preferences.isModuleVisible(identifier)
        Log.d(TAG, "Module $identifier visibility set to $visible, verified: $actualVisibility")
    }

    /**
     * Get cached modules list.
     *
     * @return List of cached modules
     */
    fun getCachedModules(): List<Module> {
        return preferences.getModulesCache()
    }

    /**
     * Check if cache is stale (> 24 hours old).
     *
     * @return true if refresh recommended
     */
    fun isCacheStale(): Boolean {
        return preferences.isCacheStale()
    }

    /**
     * Get last sync timestamp.
     *
     * @return Timestamp in milliseconds or 0 if never synced
     */
    fun getLastSyncTimestamp(): Long {
        return preferences.getLastSyncTimestamp()
    }
}
