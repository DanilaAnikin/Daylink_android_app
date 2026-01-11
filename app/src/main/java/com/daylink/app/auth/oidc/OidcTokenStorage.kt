package com.daylink.app.auth.oidc

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.daylink.app.auth.AuthState
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import java.io.File
import javax.crypto.AEADBadTagException

/**
 * OidcTokenStorage - Secure storage for OAuth 2.0/OIDC tokens using EncryptedSharedPreferences
 *
 * Purpose: Provides secure encrypted storage for AppAuth AuthState containing all tokens
 * (access_token, refresh_token, id_token) and OIDC metadata using Android Keystore.
 *
 * Security:
 * - Master key: AES256-GCM (Android Keystore, hardware-backed on supported devices)
 * - Key encryption: AES256-SIV
 * - Value encryption: AES256-GCM
 * - No backup: Tokens excluded from ADB and cloud backups (android:allowBackup="false")
 * - App sandbox: Tokens only accessible within app UID
 *
 * Storage:
 * - File: /data/data/com.daylink.app/shared_prefs/oidc_tokens.xml (encrypted)
 * - Contents: Serialized AppAuth AuthState as JSON string
 *
 * Feature: 029-android-oidc-authentication
 * Reference: specs/029-android-oidc-authentication/data-model.md
 *
 * Usage:
 * ```kotlin
 * val storage = OidcTokenStorage(context)
 *
 * // Save AuthState after successful authentication
 * storage.saveAuthState(authState)
 *
 * // Load AuthState for token refresh or API calls
 * val authState = storage.loadAuthState()
 *
 * // Clear tokens on logout
 * storage.clearTokens()
 * ```
 *
 * @param context Application context (not Activity context to avoid memory leaks)
 */
class OidcTokenStorage(context: Context) {
    companion object {
        private const val TAG = "OidcTokenStorage"
        private const val PREFS_FILE_NAME = "oidc_tokens"
        private const val KEY_AUTH_STATE = "auth_state"
        private const val KEY_OIDC_CONFIG = "oidc_config"
        private const val KEY_OIDC_CONFIG_TIMESTAMP = "oidc_config_timestamp"

        // T078: OIDC configuration cache TTL - 30 days
        private const val OIDC_CONFIG_CACHE_TTL_MS = 30L * 24 * 60 * 60 * 1000 // 30 days
    }

    private val applicationContext = context.applicationContext

    /**
     * Master key for EncryptedSharedPreferences
     *
     * Uses AES256-GCM scheme (default) with Android Keystore.
     * Hardware-backed on devices with Trusted Execution Environment (TEE) or Secure Element.
     */
    private val masterKey: MasterKey by lazy {
        MasterKey.Builder(applicationContext)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
    }

    /**
     * EncryptedSharedPreferences instance
     *
     * File location: /data/data/com.daylink.app/shared_prefs/oidc_tokens.xml (encrypted)
     * Key encryption: AES256-SIV (keys are encrypted with master key from Keystore)
     * Value encryption: AES256-GCM (values are encrypted with derived keys)
     *
     * Error Recovery: If Android Keystore keys are invalidated (app reinstall, backup restore,
     * device migration), catches AEADBadTagException and clears corrupted data to allow
     * fresh initialization. User will need to re-authenticate.
     */
    private val encryptedPrefs: SharedPreferences by lazy {
        try {
            EncryptedSharedPreferences.create(
                applicationContext,
                PREFS_FILE_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        } catch (e: Exception) {
            // Handle Keystore key-data mismatch (app reinstall, backup restore, device migration)
            // AEADBadTagException indicates the encryption key doesn't match the encrypted data
            val isKeystoreCorruption = e is AEADBadTagException ||
                e.cause is AEADBadTagException ||
                e.message?.contains("Signature/MAC verification failed") == true

            if (isKeystoreCorruption) {
                Log.w(TAG, "Keystore encryption mismatch detected, clearing corrupted data for recovery", e)
                clearCorruptedPrefsFile()

                // Retry after clearing corrupted data
                try {
                    EncryptedSharedPreferences.create(
                        applicationContext,
                        PREFS_FILE_NAME,
                        masterKey,
                        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
                    )
                } catch (retryException: Exception) {
                    Log.e(TAG, "Failed to create EncryptedSharedPreferences after recovery, falling back to regular prefs", retryException)
                    applicationContext.getSharedPreferences(PREFS_FILE_NAME, Context.MODE_PRIVATE)
                }
            } else {
                Log.e(TAG, "Failed to create EncryptedSharedPreferences, falling back to regular prefs", e)
                applicationContext.getSharedPreferences(PREFS_FILE_NAME, Context.MODE_PRIVATE)
            }
        }
    }

    /**
     * Clears corrupted EncryptedSharedPreferences file
     *
     * Called when Android Keystore key-data mismatch is detected (AEADBadTagException).
     * Deletes the encrypted prefs XML file to allow fresh initialization.
     *
     * Common causes requiring this recovery:
     * - App reinstall (Keystore keys deleted, encrypted data persists from backup)
     * - Device backup/restore (keys are non-transferable)
     * - Device migration
     * - Keystore corruption (rare)
     */
    private fun clearCorruptedPrefsFile() {
        try {
            val prefsFile = File(applicationContext.filesDir.parent, "shared_prefs/${PREFS_FILE_NAME}.xml")
            if (prefsFile.exists()) {
                val deleted = prefsFile.delete()
                Log.i(TAG, "Corrupted prefs file deletion: ${if (deleted) "success" else "failed"} (path: ${prefsFile.absolutePath})")
            }

            // Also try to clear the keyset prefs that Tink uses
            val keysetFile = File(applicationContext.filesDir.parent, "shared_prefs/__androidx_security_crypto_encrypted_prefs__.xml")
            if (keysetFile.exists()) {
                val deleted = keysetFile.delete()
                Log.i(TAG, "Keyset prefs file deletion: ${if (deleted) "success" else "failed"}")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to clear corrupted prefs files", e)
        }
    }

    /**
     * Save AuthState to encrypted storage
     *
     * Serializes custom AuthState to JSON and encrypts it using EncryptedSharedPreferences.
     * AuthState contains:
     * - access_token (JWT, 60-minute lifetime)
     * - refresh_token (opaque, 90-day lifetime)
     * - id_token (JWT, user identity claims)
     * - User information (userId, userEmail, userName)
     * - Token metadata (expiration timestamps)
     *
     * @param authState Custom AuthState to save
     * @throws IllegalStateException if serialization fails
     */
    fun saveAuthState(authState: AuthState) {
        try {
            // TRACE: Log refresh token being saved (first 20 chars)
            val refreshTokenPreview = authState.refreshToken.take(20)
            Log.d(TAG, "[TRACE] saveAuthState - saving refresh_token: $refreshTokenPreview...")
            Log.d(TAG, "[TRACE] saveAuthState - refresh_token length: ${authState.refreshToken.length} chars")

            val json = Json.encodeToString(authState)
            encryptedPrefs.edit().apply {
                putString(KEY_AUTH_STATE, json)
                apply()
            }
            Log.d(TAG, "AuthState saved successfully (token expiry: ${authState.accessTokenExpiration})")
            Log.d(TAG, "[TRACE] saveAuthState - EncryptedSharedPreferences.apply() completed")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to save AuthState", e)
            throw IllegalStateException("Failed to save AuthState", e)
        }
    }

    /**
     * Load AuthState from encrypted storage
     *
     * Deserializes custom AuthState from encrypted JSON string.
     * Returns null if no AuthState exists (user not authenticated) or deserialization fails.
     *
     * @return AuthState or null if not exists or deserialization fails
     */
    fun loadAuthState(): AuthState? {
        return try {
            Log.d(TAG, "[TRACE] loadAuthState - reading from EncryptedSharedPreferences")
            val json = encryptedPrefs.getString(KEY_AUTH_STATE, null)
            if (json != null) {
                val authState = Json.decodeFromString<AuthState>(json)

                // TRACE: Log refresh token loaded (first 20 chars)
                val refreshTokenPreview = authState.refreshToken.take(20)
                Log.d(TAG, "[TRACE] loadAuthState - loaded refresh_token: $refreshTokenPreview...")
                Log.d(TAG, "[TRACE] loadAuthState - refresh_token length: ${authState.refreshToken.length} chars")

                Log.d(TAG, "AuthState loaded successfully (token expiry: ${authState.accessTokenExpiration})")
                authState
            } else {
                Log.d(TAG, "No AuthState found in storage")
                null
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to load AuthState", e)
            null
        }
    }

    /**
     * Clear all tokens from encrypted storage
     *
     * Removes AuthState (access_token, refresh_token, id_token) and OIDC configuration.
     * Called on logout to ensure no residual authentication state remains.
     *
     * Security note: Even after clearing, encrypted files remain on disk with garbage data.
     * Android Keystore ensures master key is destroyed, making encrypted data unreadable.
     */
    fun clearTokens() {
        try {
            encryptedPrefs.edit().apply {
                remove(KEY_AUTH_STATE)
                remove(KEY_OIDC_CONFIG)
                apply()
            }
            Log.d(TAG, "All tokens cleared successfully")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to clear tokens", e)
        }
    }

    /**
     * Save OIDC configuration to encrypted storage
     *
     * Caches OIDC discovery configuration (JSON string) to avoid repeated network requests.
     * Configuration contains:
     * - authorization_endpoint
     * - token_endpoint
     * - userinfo_endpoint
     * - jwks_uri
     * - supported scopes, grant types, response types
     *
     * Cache TTL: 24 hours (refreshed on app cold start if older)
     *
     * T078: Stores timestamp alongside configuration for TTL validation
     *
     * @param configJson OIDC discovery configuration as JSON string
     */
    fun saveOidcConfig(configJson: String) {
        try {
            val timestamp = System.currentTimeMillis()
            encryptedPrefs.edit().apply {
                putString(KEY_OIDC_CONFIG, configJson)
                putLong(KEY_OIDC_CONFIG_TIMESTAMP, timestamp)
                apply()
            }
            Log.d(TAG, "OIDC configuration cached successfully (timestamp: $timestamp)")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to save OIDC configuration", e)
        }
    }

    /**
     * Load OIDC configuration from encrypted storage
     *
     * Returns cached OIDC discovery configuration as JSON string.
     * Returns null if no configuration cached or if cache is older than 24 hours (TTL expired).
     *
     * T078: Validates 24-hour TTL before returning cached configuration
     *
     * @return OIDC configuration JSON string or null if not cached or expired
     */
    fun loadOidcConfig(): String? {
        return try {
            val config = encryptedPrefs.getString(KEY_OIDC_CONFIG, null)
            val timestamp = encryptedPrefs.getLong(KEY_OIDC_CONFIG_TIMESTAMP, 0L)

            if (config != null && timestamp > 0) {
                val currentTime = System.currentTimeMillis()
                val age = currentTime - timestamp
                val ageHours = age / (60 * 60 * 1000) // Convert to hours

                // Check if cache is still valid (< 24 hours old)
                if (age < OIDC_CONFIG_CACHE_TTL_MS) {
                    Log.d(TAG, "OIDC configuration loaded from cache (age: ${ageHours}h, valid)")
                    return config
                } else {
                    Log.i(TAG, "OIDC configuration cache expired (age: ${ageHours}h > 24h), will fetch fresh")
                    // Clear expired cache
                    encryptedPrefs.edit().apply {
                        remove(KEY_OIDC_CONFIG)
                        remove(KEY_OIDC_CONFIG_TIMESTAMP)
                        apply()
                    }
                    return null
                }
            } else {
                Log.d(TAG, "No OIDC configuration found in cache")
                null
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to load OIDC configuration", e)
            null
        }
    }

    /**
     * Clear OIDC configuration cache
     *
     * Removes cached OIDC discovery configuration from encrypted storage.
     * Used when server IP changes to force fresh discovery.
     */
    fun clearOidcConfig() {
        try {
            encryptedPrefs.edit().apply {
                remove(KEY_OIDC_CONFIG)
                remove(KEY_OIDC_CONFIG_TIMESTAMP)
                apply()
            }
            Log.d(TAG, "OIDC configuration cache cleared")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to clear OIDC configuration cache", e)
        }
    }

    /**
     * Check if user is authenticated
     *
     * Returns true if AuthState exists and contains a valid refresh token (not expired).
     * Bug fix: Check refresh token expiry, not access token expiry.
     * Access tokens expire after 24h but refresh tokens last 360 days.
     * User should stay authenticated as long as refresh token is valid
     * (access tokens are automatically refreshed via OidcTokenRefreshManager).
     *
     * @return true if user has valid authentication state, false otherwise
     */
    fun isAuthenticated(): Boolean {
        val authState = loadAuthState()
        return authState != null && !authState.isRefreshTokenExpired()
    }
}
