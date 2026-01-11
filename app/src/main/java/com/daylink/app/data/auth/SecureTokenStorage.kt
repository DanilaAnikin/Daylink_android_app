package com.daylink.app.data.auth

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Secure token storage using Android Keystore
 *
 * Stores authentication tokens using EncryptedSharedPreferences backed by
 * Android Keystore for hardware-backed encryption when available.
 *
 * Performance target: <100ms for store/retrieve operations
 */
class SecureTokenStorage(private val context: Context) {

    private val prefs: SharedPreferences by lazy {
        try {
            // Use Android Keystore via MasterKey for hardware-backed encryption
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()

            EncryptedSharedPreferences.create(
                context,
                PREFS_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to create EncryptedSharedPreferences, falling back to standard", e)
            // Fallback to standard SharedPreferences (not recommended for production)
            context.getSharedPreferences(PREFS_NAME_FALLBACK, Context.MODE_PRIVATE)
        }
    }

    /**
     * Store authentication token securely
     * @param token AuthToken to store
     */
    suspend fun storeAuthToken(token: AuthToken) = withContext(Dispatchers.IO) {
        try {
            prefs.edit().apply {
                putString(KEY_ACCESS_TOKEN, token.accessToken)
                putLong(KEY_ACCESS_TOKEN_EXPIRES_AT, token.accessTokenExpiresAt)
                token.refreshToken?.let { putString(KEY_REFRESH_TOKEN, it) }
                token.refreshTokenExpiresAt?.let { putLong(KEY_REFRESH_TOKEN_EXPIRES_AT, it) }
                putString(KEY_TOKEN_TYPE, token.tokenType)
                putBoolean(KEY_REMEMBER_ME, token.rememberMe)
                apply()
            }
            Log.d(TAG, "Token stored successfully")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to store token", e)
            throw TokenStorageException("Failed to store token: ${e.message}")
        }
    }

    /**
     * Retrieve stored authentication token
     * @return AuthToken if exists and valid, null otherwise
     */
    suspend fun getAuthToken(): AuthToken? = withContext(Dispatchers.IO) {
        try {
            val accessToken = prefs.getString(KEY_ACCESS_TOKEN, null) ?: return@withContext null
            val accessTokenExpiresAt = prefs.getLong(KEY_ACCESS_TOKEN_EXPIRES_AT, 0)
            val refreshToken = prefs.getString(KEY_REFRESH_TOKEN, null)
            val refreshTokenExpiresAt = prefs.getLong(KEY_REFRESH_TOKEN_EXPIRES_AT, 0)
            val tokenType = prefs.getString(KEY_TOKEN_TYPE, "Bearer") ?: "Bearer"
            val rememberMe = prefs.getBoolean(KEY_REMEMBER_ME, false)

            if (accessTokenExpiresAt == 0L) {
                Log.w(TAG, "Invalid token metadata, clearing storage")
                clearTokens()
                return@withContext null
            }

            AuthToken(
                accessToken = accessToken,
                accessTokenExpiresAt = accessTokenExpiresAt,
                refreshToken = refreshToken,
                refreshTokenExpiresAt = if (refreshTokenExpiresAt == 0L) null else refreshTokenExpiresAt,
                tokenType = tokenType,
                rememberMe = rememberMe
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to retrieve token", e)
            null
        }
    }

    /**
     * Update access token with new token and expiry
     * Used during token refresh
     */
    suspend fun updateAccessToken(newToken: String, expiresAt: Long) = withContext(Dispatchers.IO) {
        try {
            prefs.edit().apply {
                putString(KEY_ACCESS_TOKEN, newToken)
                putLong(KEY_ACCESS_TOKEN_EXPIRES_AT, expiresAt)
                apply()
            }
            Log.d(TAG, "Access token updated successfully")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to update access token", e)
            throw TokenStorageException("Failed to update access token: ${e.message}")
        }
    }

    /**
     * Clear stored authentication tokens
     */
    suspend fun clearTokens() = withContext(Dispatchers.IO) {
        try {
            prefs.edit().apply {
                remove(KEY_ACCESS_TOKEN)
                remove(KEY_ACCESS_TOKEN_EXPIRES_AT)
                remove(KEY_REFRESH_TOKEN)
                remove(KEY_REFRESH_TOKEN_EXPIRES_AT)
                remove(KEY_TOKEN_TYPE)
                remove(KEY_REMEMBER_ME)
                apply()
            }
            Log.d(TAG, "Tokens cleared successfully")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to clear tokens", e)
        }
    }

    /**
     * Check if a token exists in storage (without reading it)
     * @return true if token exists
     */
    suspend fun hasToken(): Boolean = withContext(Dispatchers.IO) {
        prefs.contains(KEY_ACCESS_TOKEN)
    }

    // Legacy method for backward compatibility
    @Deprecated("Use getAuthToken() instead", ReplaceWith("getAuthToken()"))
    suspend fun getToken(): AuthToken? = getAuthToken()

    // Legacy method for backward compatibility
    @Deprecated("Use storeAuthToken() instead", ReplaceWith("storeAuthToken(token)"))
    suspend fun storeToken(token: AuthToken) = storeAuthToken(token)

    // Legacy method for backward compatibility
    @Deprecated("Use clearTokens() instead", ReplaceWith("clearTokens()"))
    suspend fun clearToken() = clearTokens()

    companion object {
        private const val TAG = "SecureTokenStorage"
        private const val PREFS_NAME = "daylink_secure_storage"
        private const val PREFS_NAME_FALLBACK = "daylink_storage_fallback"

        private const val KEY_ACCESS_TOKEN = "access_token"
        private const val KEY_ACCESS_TOKEN_EXPIRES_AT = "access_token_expires_at"
        private const val KEY_REFRESH_TOKEN = "refresh_token"
        private const val KEY_REFRESH_TOKEN_EXPIRES_AT = "refresh_token_expires_at"
        private const val KEY_TOKEN_TYPE = "token_type"
        private const val KEY_REMEMBER_ME = "remember_me"
    }
}

/**
 * Exception thrown when token storage operations fail
 */
class TokenStorageException(message: String) : Exception(message)
