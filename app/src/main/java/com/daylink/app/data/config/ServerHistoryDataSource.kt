package com.daylink.app.data.config

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Server History Data Source
 *
 * Manages a history of server URLs that the user has connected to, using Jetpack DataStore.
 * Stores up to [MAX_HISTORY_SIZE] unique URLs, ordered most recent first.
 *
 * Features:
 * - Persistent storage using DataStore Preferences
 * - Automatic deduplication (moves existing URLs to front)
 * - Size limit enforcement (removes oldest when exceeding max)
 * - Flow-based reactive API
 *
 * @property context Android application context
 *
 * @see OidcLoginViewModel
 */
@Singleton
class ServerHistoryDataSource @Inject constructor(
    private val context: Context
) {
    companion object {
        private const val TAG = "ServerHistoryDataSource"
        private const val MAX_HISTORY_SIZE = 5
        private const val SEPARATOR = "|||" // Separator for storing list as string
        private val KEY_SERVER_HISTORY = stringPreferencesKey("server_history")
    }

    // DataStore instance
    private val dataStore: DataStore<Preferences>
        get() = context.serverHistoryDataStore

    /**
     * Returns a Flow of server URL history, most recent first.
     *
     * Emits empty list if no history exists or on read errors.
     *
     * @return Flow<List<String>> - list of server URLs
     */
    fun getHistory(): Flow<List<String>> = dataStore.data
        .catch { e ->
            Log.e(TAG, "Error reading server history", e)
            emit(androidx.datastore.preferences.core.emptyPreferences())
        }
        .map { preferences ->
            val historyString = preferences[KEY_SERVER_HISTORY] ?: ""
            if (historyString.isEmpty()) {
                emptyList()
            } else {
                historyString.split(SEPARATOR).filter { it.isNotBlank() }
            }
        }

    /**
     * Adds a server URL to history.
     *
     * Behavior:
     * - If URL already exists, moves it to the front (most recent)
     * - If history exceeds [MAX_HISTORY_SIZE], removes the oldest entry
     * - URLs are stored in most-recent-first order
     *
     * Note: This operation uses NonCancellable context to ensure the DataStore write
     * completes even if the calling coroutine is cancelled (e.g., when navigating away
     * after successful login).
     *
     * @param url Server URL to add (e.g., "team.daylink.ai" or "https://api.custom.com")
     */
    suspend fun addServer(url: String) {
        if (url.isBlank()) {
            Log.d(TAG, "Ignoring blank URL")
            return
        }

        val normalizedUrl = url.trim()
        Log.d(TAG, "Adding server to history: $normalizedUrl")

        // Use NonCancellable to ensure the DataStore write completes even if the
        // calling coroutine scope is cancelled (e.g., viewModelScope when navigating away)
        withContext(NonCancellable) {
            dataStore.edit { preferences ->
                val historyString = preferences[KEY_SERVER_HISTORY] ?: ""
                val currentHistory = if (historyString.isEmpty()) {
                    mutableListOf()
                } else {
                    historyString.split(SEPARATOR).filter { it.isNotBlank() }.toMutableList()
                }

                // Remove if already exists (to move to front)
                currentHistory.remove(normalizedUrl)

                // Add to front (most recent)
                currentHistory.add(0, normalizedUrl)

                // Enforce max size
                while (currentHistory.size > MAX_HISTORY_SIZE) {
                    val removed = currentHistory.removeAt(currentHistory.lastIndex)
                    Log.d(TAG, "Removed oldest entry: $removed")
                }

                // Save back
                preferences[KEY_SERVER_HISTORY] = currentHistory.joinToString(SEPARATOR)
                Log.d(TAG, "Server history updated: $currentHistory")
            }
        }
    }

    /**
     * Removes a specific server URL from history.
     *
     * @param url Server URL to remove
     */
    suspend fun removeServer(url: String) {
        if (url.isBlank()) return

        val normalizedUrl = url.trim()
        Log.d(TAG, "Removing server from history: $normalizedUrl")

        dataStore.edit { preferences ->
            val historyString = preferences[KEY_SERVER_HISTORY] ?: ""
            if (historyString.isEmpty()) return@edit

            val currentHistory = historyString.split(SEPARATOR)
                .filter { it.isNotBlank() && it != normalizedUrl }

            preferences[KEY_SERVER_HISTORY] = currentHistory.joinToString(SEPARATOR)
            Log.d(TAG, "Server history after removal: $currentHistory")
        }
    }

    /**
     * Clears all server history.
     */
    suspend fun clearHistory() {
        Log.d(TAG, "Clearing all server history")
        dataStore.edit { preferences ->
            preferences.remove(KEY_SERVER_HISTORY)
        }
    }
}

// Extension property for DataStore - defined at file level
private val Context.serverHistoryDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "server_history"
)
