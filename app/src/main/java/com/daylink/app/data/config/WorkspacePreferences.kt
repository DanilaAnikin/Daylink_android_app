package com.daylink.app.data.config

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.daylink.app.BuildConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * WorkspacePreferences - Persistent storage for workspace and space selection state.
 *
 * Part of Feature 018/019 implementing workspace and space switching with persistence.
 * Stores current workspace ID and space ID across app restarts using EncryptedSharedPreferences.
 *
 * **Features**:
 * - Encrypted storage via Android Keystore
 * - Thread-safe read/write operations
 * - Fallback to regular SharedPreferences on API < 23
 * - Workspace and space context persistence
 *
 * **Acceptance Criteria** (T041, Feature 019):
 * - Persists currentWorkspaceId and currentSpaceId to EncryptedSharedPreferences
 * - Restores workspace/space selection on app restart
 * - Thread-safe access
 *
 * @param context Android application context
 */
@Singleton
class WorkspacePreferences @Inject constructor(
    @ApplicationContext private val context: Context
) {

    companion object {
        private const val PREFS_FILENAME = "workspace_prefs"
        private const val KEY_CURRENT_WORKSPACE_ID = "pref_current_workspace_id"
        private const val KEY_CURRENT_SPACE_ID = "pref_current_space_id"  // Feature 019
    }

    /** Encrypted SharedPreferences instance */
    private val sharedPreferences: SharedPreferences by lazy {
        try {
            // Create MasterKey for encryption
            val masterKey = MasterKey.Builder(context.applicationContext)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()

            // Create EncryptedSharedPreferences
            EncryptedSharedPreferences.create(
                context.applicationContext,
                PREFS_FILENAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        } catch (e: Exception) {
            // Fallback to regular SharedPreferences if encryption fails (API < 23)
            context.getSharedPreferences(PREFS_FILENAME, Context.MODE_PRIVATE)
        }
    }

    /**
     * Get current workspace ID from persistent storage.
     *
     * Returns null if no workspace is selected or if storage is empty.
     *
     * @return Current workspace ID or null
     */
    fun getCurrentWorkspaceId(): String? {
        val workspaceId = sharedPreferences.getString(KEY_CURRENT_WORKSPACE_ID, null)
        if (BuildConfig.DEBUG) {
            android.util.Log.d("DAYLINK_DEBUG", "WorkspacePreferences.getCurrentWorkspaceId() -> $workspaceId (from EncryptedSharedPreferences)")
        }
        return workspaceId
    }

    /**
     * Save current workspace ID to persistent storage.
     *
     * Uses commit() for immediate persistence and error reporting.
     *
     * @param workspaceId Workspace ID to save (or null to clear)
     * @return true if save succeeded, false otherwise
     */
    fun setCurrentWorkspaceId(workspaceId: String?): Boolean {
        if (BuildConfig.DEBUG) {
            android.util.Log.d("DAYLINK_DEBUG", "WorkspacePreferences.setCurrentWorkspaceId($workspaceId)")
            android.util.Log.d("DAYLINK_DEBUG", "  Previous value: ${sharedPreferences.getString(KEY_CURRENT_WORKSPACE_ID, null)}")
        }

        return try {
            val result = sharedPreferences.edit().apply {
                if (workspaceId != null) {
                    putString(KEY_CURRENT_WORKSPACE_ID, workspaceId)
                } else {
                    remove(KEY_CURRENT_WORKSPACE_ID)
                }
            }.commit() // Use commit() for immediate persistence

            if (BuildConfig.DEBUG) {
                android.util.Log.d("DAYLINK_DEBUG", "  After set: ${sharedPreferences.getString(KEY_CURRENT_WORKSPACE_ID, null)}")
                android.util.Log.d("DAYLINK_DEBUG", "  Commit result: $result")
            }

            result
        } catch (e: Exception) {
            if (BuildConfig.DEBUG) {
                android.util.Log.e("DAYLINK_DEBUG", "  Failed to set workspace ID", e)
            }
            false
        }
    }

    /**
     * Clear current workspace selection.
     *
     * Removes workspace ID from persistent storage.
     *
     * @return true if clear succeeded, false otherwise
     */
    fun clearCurrentWorkspaceId(): Boolean {
        return setCurrentWorkspaceId(null)
    }

    /**
     * Get current space ID from persistent storage.
     *
     * Feature 019: Returns the selected space within the current workspace.
     * Returns null if no space is selected (show all spaces).
     *
     * @return Current space ID or null
     */
    fun getCurrentSpaceId(): String? {
        return sharedPreferences.getString(KEY_CURRENT_SPACE_ID, null)
    }

    /**
     * Save current space ID to persistent storage.
     *
     * Feature 019: Persists space selection across app restarts.
     * Uses commit() for immediate persistence and error reporting.
     *
     * @param spaceId Space ID to save (or null to clear)
     * @return true if save succeeded, false otherwise
     */
    fun setCurrentSpaceId(spaceId: String?): Boolean {
        return try {
            sharedPreferences.edit().apply {
                if (spaceId != null) {
                    putString(KEY_CURRENT_SPACE_ID, spaceId)
                } else {
                    remove(KEY_CURRENT_SPACE_ID)
                }
            }.commit() // Use commit() for immediate persistence
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Clear current space selection.
     *
     * Feature 019: Removes space ID from persistent storage to show all spaces.
     *
     * @return true if clear succeeded, false otherwise
     */
    fun clearCurrentSpaceId(): Boolean {
        return setCurrentSpaceId(null)
    }

    /**
     * Clear ALL workspace preferences data.
     *
     * Used during logout to ensure complete data wipe.
     * Clears both workspace and space IDs from encrypted storage.
     *
     * @return true if clear succeeded, false otherwise
     */
    fun clearAllData(): Boolean {
        android.util.Log.d("WorkspacePreferences", "Clearing all workspace preferences")
        if (BuildConfig.DEBUG) {
            android.util.Log.d("DAYLINK_DEBUG", "WorkspacePreferences.clearAllData()")
            android.util.Log.d("DAYLINK_DEBUG", "  Before clear workspace ID: ${sharedPreferences.getString(KEY_CURRENT_WORKSPACE_ID, null)}")
            android.util.Log.d("DAYLINK_DEBUG", "  Before clear space ID: ${sharedPreferences.getString(KEY_CURRENT_SPACE_ID, null)}")
        }

        return try {
            val result = sharedPreferences.edit().clear().commit()

            if (BuildConfig.DEBUG) {
                android.util.Log.d("DAYLINK_DEBUG", "  After clear workspace ID: ${sharedPreferences.getString(KEY_CURRENT_WORKSPACE_ID, null)}")
                android.util.Log.d("DAYLINK_DEBUG", "  After clear space ID: ${sharedPreferences.getString(KEY_CURRENT_SPACE_ID, null)}")
                android.util.Log.d("DAYLINK_DEBUG", "  Clear result: $result")
            }

            result
        } catch (e: Exception) {
            android.util.Log.e("WorkspacePreferences", "Failed to clear workspace preferences", e)
            if (BuildConfig.DEBUG) {
                android.util.Log.e("DAYLINK_DEBUG", "  Clear exception", e)
            }
            false
        }
    }
}

