package com.daylink.app.data.preferences

import android.content.Context
import android.content.SharedPreferences
import com.daylink.app.data.modules.Module
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

/**
 * Manages local storage for module preferences.
 *
 * Uses SharedPreferences to store:
 * - Full module list cache (JSON, 24-hour TTL)
 * - Per-module visibility preferences (independent of backend)
 * - Last sync timestamp
 */
class ModulePreferences(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences(
        "module_preferences",
        Context.MODE_PRIVATE
    )

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    companion object {
        private const val KEY_MODULES_CACHE = "modules_cache_json"
        private const val KEY_LAST_SYNC = "modules_last_sync_timestamp"
        private const val KEY_VISIBLE_PREFIX = "module_visible_" // + identifier
        private const val CACHE_TTL_MS = 24 * 60 * 60 * 1000L // 24 hours
    }

    /**
     * Save full module list to cache.
     *
     * @param modules List of modules from backend
     */
    fun saveModulesCache(modules: List<Module>) {
        val jsonString = json.encodeToString(modules)
        prefs.edit()
            .putString(KEY_MODULES_CACHE, jsonString)
            .putLong(KEY_LAST_SYNC, System.currentTimeMillis())
            .apply()
    }

    /**
     * Get cached module list.
     *
     * @return List of modules or empty list if cache missing
     */
    fun getModulesCache(): List<Module> {
        val jsonString = prefs.getString(KEY_MODULES_CACHE, null) ?: return emptyList()
        return try {
            json.decodeFromString<List<Module>>(jsonString)
        } catch (e: Exception) {
            emptyList()
        }
    }

    /**
     * Check if cache is stale (> 24 hours old).
     *
     * @return true if cache needs refresh
     */
    fun isCacheStale(): Boolean {
        val lastSync = prefs.getLong(KEY_LAST_SYNC, 0L)
        return System.currentTimeMillis() - lastSync > CACHE_TTL_MS
    }

    /**
     * Get last sync timestamp in milliseconds.
     *
     * @return Timestamp or 0 if never synced
     */
    fun getLastSyncTimestamp(): Long {
        return prefs.getLong(KEY_LAST_SYNC, 0L)
    }

    /**
     * Set module visibility preference.
     *
     * @param identifier Module identifier
     * @param visible Whether module should be shown in navigation
     */
    fun setModuleVisible(identifier: String, visible: Boolean) {
        prefs.edit()
            .putBoolean("$KEY_VISIBLE_PREFIX$identifier", visible)
            .commit() // Use commit() instead of apply() for synchronous write
    }

    /**
     * Get module visibility preference.
     *
     * @param identifier Module identifier
     * @return true if module should be shown (default true for newly discovered modules)
     */
    fun isModuleVisible(identifier: String): Boolean {
        return prefs.getBoolean("$KEY_VISIBLE_PREFIX$identifier", true) // Default: visible
    }

    /**
     * Get visibility status for all modules.
     *
     * @return Map of identifier to visibility
     */
    fun getAllVisibilityPreferences(): Map<String, Boolean> {
        return prefs.all
            .filterKeys { it.startsWith(KEY_VISIBLE_PREFIX) }
            .mapKeys { it.key.removePrefix(KEY_VISIBLE_PREFIX) }
            .mapValues { it.value as Boolean }
    }

    /**
     * Clear all cached data (useful for troubleshooting).
     */
    fun clearCache() {
        prefs.edit()
            .remove(KEY_MODULES_CACHE)
            .remove(KEY_LAST_SYNC)
            .apply()
    }
}
