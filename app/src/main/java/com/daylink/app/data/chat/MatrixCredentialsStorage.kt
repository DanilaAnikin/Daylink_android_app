// data/chat/MatrixCredentialsStorage.kt
package com.daylink.app.data.chat

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Secure storage for Matrix authentication credentials
 *
 * Stores Matrix session data using EncryptedSharedPreferences with AES-256-GCM encryption.
 * All credentials are encrypted at rest using Android Keystore.
 *
 * ## Feature 096: Android Chat Frontend
 * Matrix-based chat system with workspace scope and offline-first architecture.
 *
 * ## Stored Credentials
 * - accessToken: Matrix access token from OIDC login
 * - userId: Matrix user ID (e.g., "@user:daylink.local")
 * - deviceId: Unique device identifier for this client
 * - homeserverUrl: Matrix homeserver URL
 * - syncToken: Matrix sync token for incremental sync
 *
 * ## Security
 * - AES-256-GCM encryption at rest
 * - Key stored in Android Keystore (hardware-backed when available)
 * - Automatic key generation via MasterKey.Builder
 *
 * ## Usage
 * ```kotlin
 * val storage = MatrixCredentialsStorage(context)
 * storage.saveCredentials(
 *     accessToken = "token",
 *     userId = "@user:daylink.local",
 *     deviceId = "device123",
 *     homeserverUrl = "https://matrix.daylink.local"
 * )
 * val token = storage.getAccessToken()
 * ```
 */
@Singleton
class MatrixCredentialsStorage @Inject constructor(
    private val context: Context
) {
    companion object {
        private const val PREFS_NAME = "matrix_credentials"
        private const val KEY_ACCESS_TOKEN = "access_token"
        private const val KEY_USER_ID = "user_id"
        private const val KEY_DEVICE_ID = "device_id"
        private const val KEY_HOMESERVER_URL = "homeserver_url"
        private const val KEY_SYNC_TOKEN = "sync_token"
    }

    private val masterKey: MasterKey by lazy {
        MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
    }

    private val sharedPreferences: SharedPreferences by lazy {
        EncryptedSharedPreferences.create(
            context,
            PREFS_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    /**
     * Save Matrix credentials to encrypted storage
     *
     * @param accessToken Matrix access token
     * @param userId Matrix user ID
     * @param deviceId Matrix device ID
     * @param homeserverUrl Matrix homeserver URL
     */
    fun saveCredentials(
        accessToken: String,
        userId: String,
        deviceId: String,
        homeserverUrl: String
    ) {
        sharedPreferences.edit().apply {
            putString(KEY_ACCESS_TOKEN, accessToken)
            putString(KEY_USER_ID, userId)
            putString(KEY_DEVICE_ID, deviceId)
            putString(KEY_HOMESERVER_URL, homeserverUrl)
            apply()
        }
    }

    /**
     * Get Matrix access token
     *
     * @return Access token or null if not stored
     */
    fun getAccessToken(): String? {
        return sharedPreferences.getString(KEY_ACCESS_TOKEN, null)
    }

    /**
     * Get Matrix user ID
     *
     * @return User ID or null if not stored
     */
    fun getUserId(): String? {
        return sharedPreferences.getString(KEY_USER_ID, null)
    }

    /**
     * Get Matrix device ID
     *
     * @return Device ID or null if not stored
     */
    fun getDeviceId(): String? {
        return sharedPreferences.getString(KEY_DEVICE_ID, null)
    }

    /**
     * Get Matrix homeserver URL
     *
     * @return Homeserver URL or null if not stored
     */
    fun getHomeserverUrl(): String? {
        return sharedPreferences.getString(KEY_HOMESERVER_URL, null)
    }

    /**
     * Save Matrix sync token
     *
     * Called after successful sync to enable incremental sync on next app start.
     *
     * @param syncToken Matrix sync token
     */
    fun saveSyncToken(syncToken: String) {
        sharedPreferences.edit().putString(KEY_SYNC_TOKEN, syncToken).apply()
    }

    /**
     * Get Matrix sync token
     *
     * @return Sync token or null if not stored
     */
    fun getSyncToken(): String? {
        return sharedPreferences.getString(KEY_SYNC_TOKEN, null)
    }

    /**
     * Check if valid Matrix credentials exist
     *
     * @return True if all required credentials are present
     */
    fun hasCredentials(): Boolean {
        return !getAccessToken().isNullOrBlank() &&
                !getUserId().isNullOrBlank() &&
                !getDeviceId().isNullOrBlank() &&
                !getHomeserverUrl().isNullOrBlank()
    }

    /**
     * Clear all Matrix credentials
     *
     * Called on logout or when session expires.
     */
    fun clearCredentials() {
        sharedPreferences.edit().clear().apply()
    }
}
