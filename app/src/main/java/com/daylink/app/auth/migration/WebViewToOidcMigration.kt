package com.daylink.app.auth.migration

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import com.daylink.app.data.AppDatabase
import com.daylink.app.data.auth.SecureTokenStorage
import com.daylink.app.data.local.entity.MigrationStateEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * WebViewToOidcMigration - Coordinator for WebView-to-OIDC migration
 *
 * Purpose: Manages the migration process from legacy WebView-based authentication
 * to AppAuth OIDC authentication. Handles migration message display, token cleanup,
 * and state tracking to ensure seamless user experience during transition.
 *
 * Key Responsibilities:
 * - Detect legacy WebView tokens in SharedPreferences
 * - Display migration message with benefits explanation (one-time only)
 * - Clear legacy tokens before OIDC login
 * - Track migration state across app restarts
 * - Implement delayed migration (allow valid tokens to continue)
 *
 * Migration Flow:
 * 1. checkForMigration() - Determine if migration message should be shown
 * 2. shouldShowMigration() - Check migration state and token validity
 * 3. clearLegacyTokens() - Remove WebView tokens from storage
 * 4. markMigrationCompleted() - Update migration state after OIDC login
 *
 * Feature: 029-android-oidc-authentication
 * Reference: specs/029-android-oidc-authentication/spec.md (User Story 3)
 *
 * @property context Android context for SharedPreferences and database access
 */
class WebViewToOidcMigration(private val context: Context) {

    private val database = AppDatabase.get(context)
    private val migrationStateDao = database.migrationStateDao()
    private val secureTokenStorage = SecureTokenStorage(context)

    companion object {
        private const val TAG = "WebViewToOidcMigration"

        // Legacy SharedPreferences locations
        // Based on existing SecureTokenStorage implementation
        private const val LEGACY_PREFS_NAME = "daylink_secure_storage"
        private const val LEGACY_PREFS_FALLBACK = "daylink_storage_fallback"

        // Legacy token keys (from SecureTokenStorage.kt)
        private const val KEY_ACCESS_TOKEN = "access_token"
        private const val KEY_REFRESH_TOKEN = "refresh_token"
        private const val KEY_ACCESS_TOKEN_EXPIRES_AT = "access_token_expires_at"

        // Migration state ID
        private const val MIGRATION_ID = "webview_to_oidc"
    }

    /**
     * Check if migration is needed and should be shown to user.
     *
     * This method implements the core migration logic:
     * 1. Check if migration message has already been shown (migrationShown = true)
     * 2. Detect legacy WebView tokens in SharedPreferences
     * 3. Implement delayed migration (allow valid tokens to continue)
     * 4. Return decision on whether to show migration message
     *
     * Delayed Migration Logic:
     * - If user has valid non-expired WebView tokens, allow app to continue
     * - Only show migration message when tokens expire or on next login
     * - Prevents interrupting active sessions unnecessarily
     *
     * State Transitions:
     * - First launch after upgrade: Create migration state entry
     * - Migration message not shown + legacy tokens exist → Show migration message
     * - Migration message already shown → Skip migration message
     * - No legacy tokens → Skip migration message (fresh install)
     *
     * @return MigrationDecision indicating whether to show migration message
     */
    suspend fun checkForMigration(): MigrationDecision = withContext(Dispatchers.IO) {
        try {
            Log.d(TAG, "Checking for migration necessity")

            // Step 1: Get or create migration state
            var migrationState = migrationStateDao.getMigrationState()

            if (migrationState == null) {
                // First launch after upgrade - create initial migration state
                Log.i(TAG, "First launch after upgrade, creating migration state")
                migrationState = MigrationStateEntity(
                    id = MIGRATION_ID,
                    migrationShown = false,
                    migrationCompletedAt = null,
                    webviewTokenCleared = false,
                    createdAt = System.currentTimeMillis()
                )
                migrationStateDao.insertMigrationState(migrationState)
            }

            // Step 2: Check if migration already completed or message shown
            if (migrationState.migrationShown) {
                Log.d(TAG, "Migration message already shown, skipping")
                return@withContext MigrationDecision.Skip("Migration already completed")
            }

            // Step 3: Check for legacy WebView tokens
            val hasLegacyTokens = checkForLegacyTokens()

            if (!hasLegacyTokens) {
                Log.d(TAG, "No legacy tokens found, skipping migration (fresh install)")
                return@withContext MigrationDecision.Skip("No legacy tokens found")
            }

            // Step 4: Implement delayed migration - check if tokens are still valid
            if (shouldDelayMigration()) {
                Log.i(TAG, "Legacy tokens still valid, delaying migration to maintain session")
                return@withContext MigrationDecision.Delay(
                    reason = "Valid session detected",
                    tokenExpiresAt = getLegacyTokenExpiry()
                )
            }

            // Step 5: Migration message should be shown
            Log.i(TAG, "Migration message should be shown: legacy tokens expired or invalid")
            MigrationDecision.ShowMessage(
                hasLegacyTokens = true,
                legacyTokensValid = false
            )

        } catch (e: Exception) {
            Log.e(TAG, "Error checking migration state", e)
            // On error, skip migration to prevent blocking app launch
            MigrationDecision.Skip("Error during migration check: ${e.message}")
        }
    }

    /**
     * Detect legacy WebView tokens in SharedPreferences.
     *
     * Checks both encrypted and fallback SharedPreferences locations
     * for legacy authentication tokens from WebView-based auth.
     *
     * Legacy token locations:
     * - EncryptedSharedPreferences: "daylink_secure_storage"
     * - Fallback SharedPreferences: "daylink_storage_fallback"
     *
     * Token detection criteria:
     * - access_token key exists AND has non-empty value
     * - OR refresh_token key exists AND has non-empty value
     *
     * @return true if legacy tokens detected, false otherwise
     */
    suspend fun checkForLegacyTokens(): Boolean = withContext(Dispatchers.IO) {
        try {
            // Check if SecureTokenStorage has tokens
            // This uses the existing WebView token storage mechanism
            val hasToken = secureTokenStorage.hasToken()

            if (hasToken) {
                Log.d(TAG, "Legacy WebView tokens detected via SecureTokenStorage")
            }

            hasToken
        } catch (e: Exception) {
            Log.e(TAG, "Error checking for legacy tokens", e)
            false
        }
    }

    /**
     * Determine if migration should be delayed (valid tokens exist).
     *
     * Implements delayed migration logic:
     * - If legacy tokens are valid and not expired, allow session to continue
     * - Only trigger migration when tokens expire or become invalid
     * - Prevents unnecessary interruption of active user sessions
     *
     * Validation criteria:
     * - Access token exists and is not expired
     * - Expiration time is in the future (with 5-minute buffer)
     *
     * @return true if migration should be delayed, false if should proceed
     */
    suspend fun shouldDelayMigration(): Boolean = withContext(Dispatchers.IO) {
        try {
            val authToken = secureTokenStorage.getAuthToken()

            if (authToken == null) {
                Log.d(TAG, "No auth token found, cannot delay migration")
                return@withContext false
            }

            // Check if access token is still valid (not expired)
            val isExpired = authToken.isAccessTokenExpired()
            val needsRefresh = authToken.needsRefresh()

            if (isExpired) {
                Log.d(TAG, "Access token expired, migration should proceed")
                return@withContext false
            }

            if (needsRefresh) {
                Log.i(TAG, "Access token near expiry (needs refresh), migration should proceed")
                return@withContext false
            }

            Log.i(TAG, "Access token valid, migration delayed to maintain session")
            true

        } catch (e: Exception) {
            Log.e(TAG, "Error checking token validity for delayed migration", e)
            false
        }
    }

    /**
     * Get legacy token expiration timestamp.
     *
     * Used for logging and migration decision tracking.
     *
     * @return Expiration timestamp in milliseconds, or null if not available
     */
    private suspend fun getLegacyTokenExpiry(): Long? = withContext(Dispatchers.IO) {
        try {
            val authToken = secureTokenStorage.getAuthToken()
            authToken?.accessTokenExpiresAt
        } catch (e: Exception) {
            Log.e(TAG, "Error getting legacy token expiry", e)
            null
        }
    }

    /**
     * Clear legacy WebView tokens from SharedPreferences.
     *
     * Called after user taps "Continue" on migration message and before
     * launching OIDC authentication flow.
     *
     * Cleanup steps:
     * 1. Call SecureTokenStorage.clearTokens() to remove all legacy tokens
     * 2. Update migration state: webviewTokenCleared = true
     * 3. Log cleanup completion
     *
     * Security consideration:
     * - Legacy tokens must be cleared before OIDC login to prevent token confusion
     * - Ensures clean transition to new authentication system
     *
     * @return true if cleanup successful, false on error
     */
    suspend fun clearLegacyTokens(): Boolean = withContext(Dispatchers.IO) {
        try {
            Log.i(TAG, "Clearing legacy WebView tokens")

            // Step 1: Clear tokens via SecureTokenStorage
            secureTokenStorage.clearTokens()

            // Step 2: Update migration state
            migrationStateDao.getMigrationState()?.let { state ->
                migrationStateDao.insertMigrationState(
                    state.copy(webviewTokenCleared = true)
                )
            }

            Log.i(TAG, "Legacy WebView tokens cleared successfully")
            true

        } catch (e: Exception) {
            Log.e(TAG, "Error clearing legacy tokens", e)
            false
        }
    }

    /**
     * Mark migration message as shown.
     *
     * Called after migration message dialog is displayed to user.
     * Updates migration state to prevent showing message again.
     *
     * State update:
     * - migrationShown = true
     *
     * @return true if update successful, false on error
     */
    suspend fun markMigrationShown(): Boolean = withContext(Dispatchers.IO) {
        try {
            Log.d(TAG, "Marking migration message as shown")
            migrationStateDao.markMigrationShown()
            Log.i(TAG, "Migration message marked as shown")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Error marking migration as shown", e)
            false
        }
    }

    /**
     * Mark migration as completed.
     *
     * Called after user successfully completes OIDC authentication
     * following migration message.
     *
     * State updates:
     * - migrationCompletedAt = current timestamp
     * - webviewTokenCleared = true (if not already cleared)
     *
     * @param timestamp Optional timestamp (defaults to current time)
     * @return true if update successful, false on error
     */
    suspend fun markMigrationCompleted(timestamp: Long = System.currentTimeMillis()): Boolean =
        withContext(Dispatchers.IO) {
            try {
                Log.i(TAG, "Marking migration as completed at timestamp: $timestamp")
                migrationStateDao.markMigrationCompleted(timestamp)
                Log.i(TAG, "Migration marked as completed successfully")
                true
            } catch (e: Exception) {
                Log.e(TAG, "Error marking migration as completed", e)
                false
            }
        }

    /**
     * Get current migration state.
     *
     * Used for debugging and logging migration progress.
     *
     * @return MigrationStateEntity or null if not exists
     */
    suspend fun getMigrationState(): MigrationStateEntity? = withContext(Dispatchers.IO) {
        try {
            migrationStateDao.getMigrationState()
        } catch (e: Exception) {
            Log.e(TAG, "Error getting migration state", e)
            null
        }
    }
}

/**
 * MigrationDecision - Sealed class representing migration decision outcomes
 *
 * Provides type-safe representation of migration logic outcomes.
 */
sealed class MigrationDecision {
    /**
     * Migration message should be shown to user.
     *
     * @property hasLegacyTokens Whether legacy WebView tokens were detected
     * @property legacyTokensValid Whether legacy tokens are still valid
     */
    data class ShowMessage(
        val hasLegacyTokens: Boolean,
        val legacyTokensValid: Boolean
    ) : MigrationDecision()

    /**
     * Migration should be delayed (valid session exists).
     *
     * @property reason Reason for delaying migration
     * @property tokenExpiresAt When current token expires (null if unknown)
     */
    data class Delay(
        val reason: String,
        val tokenExpiresAt: Long? = null
    ) : MigrationDecision()

    /**
     * Migration should be skipped.
     *
     * @property reason Reason for skipping migration
     */
    data class Skip(
        val reason: String
    ) : MigrationDecision()
}
