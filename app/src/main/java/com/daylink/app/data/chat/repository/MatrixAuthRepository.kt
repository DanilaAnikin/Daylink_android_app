// data/chat/repository/MatrixAuthRepository.kt
package com.daylink.app.data.chat.repository

import android.content.Context
import com.daylink.app.auth.oidc.OidcTokenStorage
import com.daylink.app.data.chat.MatrixCredentialsStorage
import com.daylink.app.data.chat.remote.MatrixApiService
import com.daylink.app.data.chat.remote.MatrixLoginRequest
import com.daylink.app.settings.AppSettings
import dagger.hilt.android.qualifiers.ApplicationContext
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Repository for Matrix authentication operations
 *
 * ## Feature 096: Android Chat Frontend
 * Handles Matrix homeserver authentication using existing Daylink OIDC credentials.
 *
 * ## Authentication Flow
 * 1. Get OIDC ID token from existing Daylink auth session
 * 2. Call Matrix homeserver login endpoint with ID token
 * 3. Matrix validates token with OIDC provider (Daylink auth service)
 * 4. Matrix returns Matrix access token and credentials
 * 5. Store credentials securely for future Matrix API calls
 *
 * ## Login Type
 * Uses `m.login.jwt` (JWT token login) for direct authentication.
 * Falls back to `org.matrix.login.jwt` if the homeserver requires that variant.
 *
 * ## Security
 * - Matrix credentials stored in EncryptedSharedPreferences (AES-256-GCM)
 * - ID token obtained from existing OIDC session
 * - No separate Matrix login UI required
 *
 * ## Usage
 * ```kotlin
 * val authRepo = MatrixAuthRepository(...)
 *
 * // Check if already authenticated
 * if (!authRepo.hasCredentials()) {
 *     // Authenticate with Matrix using OIDC
 *     val result = authRepo.authenticate()
 *     if (result.isSuccess) {
 *         // Matrix credentials now stored, can start sync
 *     }
 * }
 * ```
 *
 * @param context Application context
 * @param matrixApiService Matrix API service for login calls
 * @param credentialsStorage Secure storage for Matrix credentials
 * @param oidcTokenStorage OIDC token storage for getting ID token
 */
@Singleton
class MatrixAuthRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val matrixApiService: MatrixApiService,
    private val credentialsStorage: MatrixCredentialsStorage,
    private val oidcTokenStorage: OidcTokenStorage
) {
    companion object {
        private const val TAG = "MatrixAuthRepository"
        private const val DEFAULT_LOGIN_TYPE = "m.login.jwt"
        private const val DEVICE_DISPLAY_NAME = "Daylink Android"
    }

    /**
     * Exchange Matrix SSO login token for access token
     *
     * After SSO flow completes, Matrix returns a login token.
     * This method exchanges the login token for a Matrix access token
     * by calling POST /_matrix/client/v3/login with type=m.login.token.
     *
     * @param loginToken Login token from SSO callback
     * @param matrixUrl Matrix homeserver URL
     * @return Result.success if token exchange succeeds, Result.failure otherwise
     */
    suspend fun exchangeLoginToken(loginToken: String, matrixUrl: String): Result<Unit> {
        return try {
            Timber.d("$TAG: Exchanging SSO login token for Matrix access token")
            Timber.d("$TAG: Matrix URL: $matrixUrl")

            // Call Matrix login endpoint with login token
            val response = matrixApiService.login(
                MatrixLoginRequest(
                    type = "m.login.token",
                    token = loginToken,
                    device_id = null,
                    initial_device_display_name = DEVICE_DISPLAY_NAME
                )
            )

            if (!response.isSuccessful) {
                val errorBody = response.errorBody()?.string()
                Timber.e("$TAG: Token exchange failed - HTTP ${response.code()}: $errorBody")
                return Result.failure(Exception("Token exchange failed: HTTP ${response.code()} - $errorBody"))
            }

            val loginResponse = response.body()
            if (loginResponse == null) {
                Timber.e("$TAG: Token exchange response body is null")
                return Result.failure(Exception("Token exchange response is empty"))
            }

            // Store credentials securely
            credentialsStorage.saveCredentials(
                homeserverUrl = matrixUrl,
                accessToken = loginResponse.access_token,
                userId = loginResponse.user_id,
                deviceId = loginResponse.device_id
            )

            Timber.i("$TAG: Token exchange successful - user: ${loginResponse.user_id}, device: ${loginResponse.device_id}")
            Result.success(Unit)

        } catch (e: Exception) {
            Timber.e(e, "$TAG: Token exchange failed")
            Result.failure(e)
        }
    }

    /**
     * Get Matrix SSO URL for authentication
     *
     * Builds the Matrix SSO redirect URL for OIDC authentication.
     * This URL should be opened in Chrome Custom Tab.
     *
     * @param callbackUrl App callback URL (e.g., "daylinkapp://matrix-sso-callback")
     * @return Matrix SSO redirect URL
     */
    fun getMatrixSsoUrl(callbackUrl: String): String {
        val backendUrl = AppSettings.getServerUrl(context)
        val matrixUrl = deriveMatrixUrl(backendUrl).trimEnd('/')
        val encodedCallback = android.net.Uri.encode(callbackUrl)
        return "$matrixUrl/_matrix/client/v3/login/sso/redirect?redirectUrl=$encodedCallback"
    }

    /**
     * Get Matrix homeserver URL derived from backend URL
     *
     * @return Matrix homeserver URL
     */
    fun getMatrixHomeserverUrl(): String {
        val backendUrl = AppSettings.getServerUrl(context)
        return deriveMatrixUrl(backendUrl)
    }

    /**
     * Check if valid Matrix credentials exist
     *
     * Returns true if all required credentials are present:
     * - Access token
     * - User ID
     * - Device ID
     * - Homeserver URL
     *
     * @return True if credentials exist, false otherwise
     */
    fun hasCredentials(): Boolean {
        val hasCredentials = credentialsStorage.hasCredentials()
        Timber.d("$TAG: hasCredentials = $hasCredentials")
        return hasCredentials
    }

    /**
     * Clear Matrix credentials
     *
     * Removes all stored credentials from secure storage.
     * Called on logout or when authentication needs to be reset.
     */
    fun clearCredentials() {
        credentialsStorage.clearCredentials()
        Timber.i("$TAG: Credentials cleared")
    }

    /**
     * Derive Matrix homeserver URL from backend API URL
     *
     * Transforms API URL to Matrix URL by replacing subdomain:
     * - https://api.staging.daylink.ai -> https://matrix.staging.daylink.ai
     * - https://api.team.daylink.ai -> https://matrix.team.daylink.ai
     * - http://localhost:8000 -> https://matrix.daylink.local (local dev)
     *
     * Same logic as MatrixModule.deriveMatrixUrl()
     *
     * @param apiUrl The backend API URL
     * @return Matrix homeserver URL
     */
    private fun deriveMatrixUrl(apiUrl: String): String {
        return try {
            val url = java.net.URL(apiUrl)
            val host = url.host

            // Handle localhost case - use .local domain for local dev
            if (host.contains("localhost") || host.contains("127.0.0.1")) {
                return "https://matrix.daylink.local"
            }

            // Handle subdomain pattern: api.X.daylink.ai -> matrix.X.daylink.ai
            if (host.startsWith("api.")) {
                val newHost = "matrix." + host.substring(4)  // Remove 'api.' and prepend 'matrix.'
                return "${url.protocol}://$newHost"
            }

            // If no api. prefix, prepend matrix.
            val newHost = "matrix.$host"
            return "${url.protocol}://$newHost"
        } catch (e: Exception) {
            Timber.e(e, "$TAG: Failed to derive Matrix URL from API URL: $apiUrl, using default")
            // Fallback to .local for local dev
            return "https://matrix.daylink.local"
        }
    }
}
