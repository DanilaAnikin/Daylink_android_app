package com.daylink.app.auth

import android.content.Context
import android.util.Log
import com.daylink.app.auth.oidc.OidcTokenStorage
import com.daylink.app.data.AppDatabase
import com.daylink.app.data.auth.SecureTokenStorage
import com.daylink.app.data.local.entity.MigrationStateEntity
import javax.inject.Inject
import javax.inject.Singleton

/**
 * MigrationManager - Handles migration from legacy WebView authentication to OIDC
 *
 * Purpose: Detects legacy tokens from WebView-based authentication and clears them
 * to ensure only OIDC tokens are used. Tracks migration state to avoid repeated operations.
 *
 * Feature: 032-fix-android-authentication
 * Phase: 7 - User Story 5 - Unified Token Storage
 * Tasks: T035-T037
 *
 * Lifecycle:
 * 1. Check migration state in database on app startup
 * 2. If not migrated, detect legacy tokens
 * 3. If legacy tokens found, show migration message to user
 * 4. Clear legacy tokens immediately
 * 5. Track migration completion in database
 *
 * Security:
 * - Non-blocking: Migration happens in background, doesn't prevent app usage
 * - One-time operation: Migration tracked in database to avoid repeated checks
 * - Graceful failure: If migration fails, app continues with OIDC (safe default)
 *
 * @param context Application context (not Activity context)
 * @param legacyStorage SecureTokenStorage instance (legacy WebView tokens)
 * @param oidcStorage OidcTokenStorage instance (new OIDC tokens)
 */
@Singleton
class MigrationManager @Inject constructor(
    private val context: Context,
    private val legacyStorage: SecureTokenStorage,
    private val oidcStorage: OidcTokenStorage
) {
    companion object {
        private const val TAG = "MigrationManager"
        private const val MIGRATION_ID = "webview_to_oidc"
    }

    private val database by lazy { AppDatabase.get(context) }
    private val migrationDao by lazy { database.migrationStateDao() }

    /**
     * T036: Detect if legacy tokens exist in SecureTokenStorage
     *
     * Returns true if user has tokens from old WebView-based authentication.
     * These tokens need to be cleared to prevent conflicts with OIDC.
     *
     * @return true if legacy tokens detected, false otherwise
     */
    suspend fun hasLegacyTokens(): Boolean {
        return try {
            val hasTokens = legacyStorage.hasToken()
            if (hasTokens) {
                Log.i(TAG, "Legacy WebView tokens detected - migration needed")
            } else {
                Log.d(TAG, "No legacy tokens found")
            }
            hasTokens
        } catch (e: Exception) {
            Log.e(TAG, "Failed to check for legacy tokens", e)
            false // Safe default: assume no legacy tokens
        }
    }

    /**
     * T037: Clear all legacy tokens from SecureTokenStorage
     *
     * Immediately clears access token, refresh token, and all metadata.
     * Logs migration event with timestamp for audit purposes.
     *
     * @return true if tokens cleared successfully, false on error
     */
    suspend fun clearLegacyTokens(): Boolean {
        return try {
            Log.i(TAG, "Clearing legacy WebView tokens (timestamp: ${System.currentTimeMillis()})")
            legacyStorage.clearTokens()
            Log.i(TAG, "Legacy tokens cleared successfully")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to clear legacy tokens", e)
            false // Return false but don't throw - migration should be non-blocking
        }
    }

    /**
     * Check if migration has been completed
     *
     * Queries Room database to check if user has completed migration.
     * Returns true if migration_state exists with migrationCompletedAt set.
     *
     * @return true if migration completed, false otherwise
     */
    suspend fun isMigrationCompleted(): Boolean {
        return try {
            val state = migrationDao.getMigrationState()
            val completed = state?.migrationCompletedAt != null
            Log.d(TAG, "Migration completed: $completed")
            completed
        } catch (e: Exception) {
            Log.e(TAG, "Failed to check migration state", e)
            false // Safe default: assume not migrated
        }
    }

    /**
     * Check if migration message has been shown to user
     *
     * @return true if message shown, false otherwise
     */
    suspend fun isMigrationMessageShown(): Boolean {
        return try {
            val state = migrationDao.getMigrationState()
            state?.migrationShown ?: false
        } catch (e: Exception) {
            Log.e(TAG, "Failed to check migration message state", e)
            false
        }
    }

    /**
     * Mark migration message as shown (to prevent showing again)
     */
    suspend fun markMigrationMessageShown() {
        try {
            // Ensure migration state entity exists
            var state = migrationDao.getMigrationState()
            if (state == null) {
                // Create initial state
                state = MigrationStateEntity(
                    id = MIGRATION_ID,
                    migrationShown = true,
                    migrationCompletedAt = null,
                    webviewTokenCleared = false
                )
                migrationDao.insertMigrationState(state)
                Log.d(TAG, "Created migration state entity with migrationShown=true")
            } else {
                // Update existing state
                migrationDao.markMigrationShown()
                Log.d(TAG, "Marked migration message as shown")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to mark migration message shown", e)
        }
    }

    /**
     * Mark migration as completed
     *
     * Called after user successfully completes OIDC login.
     * Updates migration_state table with completion timestamp.
     */
    suspend fun markMigrationCompleted() {
        try {
            migrationDao.markMigrationCompleted(System.currentTimeMillis())
            Log.i(TAG, "Migration marked as completed (timestamp: ${System.currentTimeMillis()})")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to mark migration completed", e)
        }
    }

    /**
     * T040: Handle migration on app startup
     *
     * Main entry point called by AuthViewModel.
     * Returns MigrationAction to indicate what UI should do.
     *
     * Migration flow:
     * 1. Check if migration already completed → NONE (do nothing)
     * 2. Check if legacy tokens exist → SHOW_MESSAGE (prompt user)
     * 3. No legacy tokens → NONE (already using OIDC)
     *
     * @return MigrationAction indicating what action to take
     */
    suspend fun handleMigration(): MigrationAction {
        return try {
            // Step 1: Check if migration already completed
            if (isMigrationCompleted()) {
                Log.d(TAG, "Migration already completed, skipping checks")
                return MigrationAction.NONE
            }

            // Step 2: Check if migration message already shown
            if (isMigrationMessageShown()) {
                // Message shown but migration not completed - user dismissed dialog
                // Don't show again, but clear legacy tokens if they exist
                if (hasLegacyTokens()) {
                    clearLegacyTokens()
                }
                return MigrationAction.NONE
            }

            // Step 3: Check for legacy tokens
            if (hasLegacyTokens()) {
                Log.i(TAG, "Legacy tokens detected - showing migration message")

                // Clear tokens immediately (don't wait for user action)
                clearLegacyTokens()

                // Return action to show migration message
                MigrationAction.SHOW_MESSAGE
            } else {
                Log.d(TAG, "No legacy tokens detected - no migration needed")

                // Create migration state to indicate check completed
                val state = MigrationStateEntity(
                    id = MIGRATION_ID,
                    migrationShown = false,
                    migrationCompletedAt = System.currentTimeMillis(),
                    webviewTokenCleared = false
                )
                migrationDao.insertMigrationState(state)

                MigrationAction.NONE
            }
        } catch (e: Exception) {
            Log.e(TAG, "Migration check failed", e)
            MigrationAction.NONE // Safe default: don't block app if migration fails
        }
    }
}

/**
 * Migration action to be taken by UI
 */
enum class MigrationAction {
    /**
     * No action needed - migration already completed or no legacy tokens
     */
    NONE,

    /**
     * Show migration message to user explaining security improvements
     */
    SHOW_MESSAGE
}
