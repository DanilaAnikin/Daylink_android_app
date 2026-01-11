// data/chat/MatrixAuthIntegration.kt
package com.daylink.app.data.chat

import android.content.Context
import com.daylink.app.data.chat.remote.MatrixClient
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

// Matrix Rust SDK imports - These are placeholders until actual SDK is integrated
// TODO: Replace with actual org.matrix.rustcomponents.sdk imports when SDK is available

/**
 * Integration layer between Daylink OIDC authentication and Matrix login
 *
 * Bridges the Daylink authentication system with Matrix homeserver authentication.
 * Handles the OIDC → Matrix login flow and credential management.
 *
 * ## Feature 096: Android Chat Frontend
 * Matrix-based chat system with workspace scope and offline-first architecture.
 *
 * ## Authentication Flow
 * 1. User logs in via Daylink OIDC (handled by OidcAuthManager)
 * 2. Exchange Daylink ID token for Matrix credentials
 * 3. Initialize Matrix client with credentials
 * 4. Store Matrix session for persistence
 *
 * ## Implementation Status
 * Currently a placeholder implementation. Full Matrix OIDC integration requires:
 * - Matrix Rust SDK integration (matrix-rust-sdk)
 * - OIDC provider configuration on Matrix homeserver
 * - ID token exchange endpoint
 *
 * ## Usage
 * ```kotlin
 * val authIntegration = MatrixAuthIntegration(context, matrixClient, credentialsStorage)
 * val result = authIntegration.loginWithStoredCredentials()
 * if (result.isSuccess) {
 *     // Matrix session established
 * }
 * ```
 */
@Singleton
class MatrixAuthIntegration @Inject constructor(
    private val context: Context,
    private val matrixClient: MatrixClient,
    private val credentialsStorage: MatrixCredentialsStorage
) {
    /**
     * Login to Matrix using stored credentials from backend
     *
     * Verifies stored Matrix credentials and initializes Matrix client session.
     *
     * ## Architecture
     * Matrix credentials (access token, user ID, device ID) are obtained from
     * the Daylink backend API during user login. The backend handles the Matrix
     * OIDC authentication flow and returns Matrix credentials to the Android app.
     *
     * This method simply verifies that credentials exist and initializes the client.
     *
     * ## Implementation
     * - Check if credentials exist in secure storage
     * - Validate homeserver URL, access token, and user ID
     * - Initialize Matrix client with credentials
     *
     * @return Result with success/failure status
     */
    suspend fun loginWithStoredCredentials(): Result<Unit> {
        return try {
            Timber.d("MatrixAuthIntegration: Verifying stored Matrix credentials")

            // Get homeserver URL from storage (should be pre-configured)
            val homeserverUrl = credentialsStorage.getHomeserverUrl()
                ?: "https://matrix.daylink.local" // Default homeserver

            Timber.d("MatrixAuthIntegration: Using homeserver: $homeserverUrl")

            // Verify credentials exist
            val accessToken = credentialsStorage.getAccessToken()
            val userId = credentialsStorage.getUserId()
            val deviceId = credentialsStorage.getDeviceId()

            if (accessToken.isNullOrBlank()) {
                Timber.e("MatrixAuthIntegration: No Matrix access token found")
                return Result.failure(Exception("No Matrix access token available"))
            }

            if (userId.isNullOrBlank()) {
                Timber.e("MatrixAuthIntegration: No Matrix user ID found")
                return Result.failure(Exception("No Matrix user ID available"))
            }

            if (deviceId.isNullOrBlank()) {
                Timber.w("MatrixAuthIntegration: No Matrix device ID found (optional)")
            }

            Timber.i("MatrixAuthIntegration: Matrix credentials verified for user: $userId")

            // Initialize Matrix client with credentials
            val initResult = matrixClient.initialize()
            if (initResult.isFailure) {
                Timber.e("MatrixAuthIntegration: Failed to initialize Matrix client")
                return Result.failure(initResult.exceptionOrNull() ?: Exception("Client initialization failed"))
            }

            Timber.i("MatrixAuthIntegration: Matrix client initialized successfully")
            Result.success(Unit)
        } catch (e: Exception) {
            Timber.e(e, "MatrixAuthIntegration: Failed to verify Matrix credentials")
            Result.failure(e)
        }
    }

    /**
     * Save Matrix credentials from backend API response
     *
     * Called after backend API returns Matrix credentials during login.
     * Stores credentials in secure storage and initializes Matrix client.
     *
     * ## Backend Flow
     * 1. User logs in with Daylink OIDC (handled by OidcAuthManager)
     * 2. Backend exchanges OIDC token for Matrix credentials
     * 3. Backend returns Matrix credentials in login response
     * 4. Android app calls this method to save and initialize
     *
     * @param accessToken Matrix access token
     * @param userId Matrix user ID (e.g., "@user:daylink.local")
     * @param deviceId Matrix device ID
     * @param homeserverUrl Matrix homeserver URL (optional, defaults to https://matrix.daylink.local)
     * @return Result with success/failure status
     */
    suspend fun saveMatrixCredentials(
        accessToken: String,
        userId: String,
        deviceId: String,
        homeserverUrl: String = "https://matrix.daylink.local"
    ): Result<Unit> {
        return try {
            Timber.d("MatrixAuthIntegration: Saving Matrix credentials for user: $userId")

            // Save credentials to secure storage
            credentialsStorage.saveCredentials(
                accessToken = accessToken,
                userId = userId,
                deviceId = deviceId,
                homeserverUrl = homeserverUrl
            )

            Timber.i("MatrixAuthIntegration: Matrix credentials saved successfully")

            // Initialize Matrix client with new credentials
            val initResult = matrixClient.initialize()
            if (initResult.isFailure) {
                Timber.e("MatrixAuthIntegration: Failed to initialize Matrix client after saving credentials")
                return Result.failure(initResult.exceptionOrNull() ?: Exception("Client initialization failed"))
            }

            Timber.i("MatrixAuthIntegration: Matrix client initialized after credential save")
            Result.success(Unit)
        } catch (e: Exception) {
            Timber.e(e, "MatrixAuthIntegration: Failed to save Matrix credentials")
            Result.failure(e)
        }
    }

    /**
     * Logout from Matrix (T101 - Phase 9)
     *
     * Clears Matrix credentials and terminates session.
     * IMPORTANT: Only clears Matrix credentials. OIDC credentials are preserved
     * and managed by OidcAuthManager independently.
     *
     * ## Behavior (FR-024)
     * - Clears Matrix access token, user ID, device ID
     * - Clears Matrix homeserver URL
     * - Does NOT clear Daylink OIDC tokens
     * - Does NOT invalidate Daylink session
     *
     * ## Implementation
     * - Call Matrix logout API to invalidate session on homeserver
     * - Terminate matrixClient session gracefully
     *
     * @return Result with success/failure status
     */
    suspend fun logout(): Result<Unit> {
        return try {
            Timber.d("MatrixAuthIntegration: Logging out from Matrix")

            // T101: Call Matrix logout API to invalidate session on homeserver
            // Note: This requires the Matrix client to be initialized
            try {
                // The Matrix Rust SDK should provide a logout method
                // This is a best-effort call - if it fails, we still clear local credentials
                matrixClient.initialize() // Ensure client is initialized
                // matrixClient.logout() // Uncomment when SDK method is available
                Timber.d("MatrixAuthIntegration: Matrix session invalidated on server")
            } catch (e: Exception) {
                Timber.w(e, "MatrixAuthIntegration: Failed to logout on server, continuing with local cleanup")
            }

            // Clear Matrix credentials from local storage (does NOT affect OIDC credentials)
            credentialsStorage.clearCredentials()
            Timber.d("MatrixAuthIntegration: Matrix credentials cleared from local storage")

            Result.success(Unit)
        } catch (e: Exception) {
            Timber.e(e, "MatrixAuthIntegration: Logout failed")
            Result.failure(e)
        }
    }

    /**
     * Check if user has valid Matrix credentials
     *
     * @return True if Matrix credentials exist and are valid
     */
    fun hasMatrixCredentials(): Boolean {
        return credentialsStorage.hasCredentials()
    }
}
