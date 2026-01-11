/**
 * AuthRepository.kt - Authentication data access layer
 *
 * Part of the Android Native Refactoring (Feature 017) implementing authentication
 * management with secure token storage and JWT-based authentication flow.
 * This repository coordinates between AuthApiService (network) and SecureTokenStorage
 * (Android Keystore-backed local storage) for secure credential management.
 *
 * Architecture Layer: Data Layer - Repository Pattern
 * Dependencies:
 * - AuthApiService (Retrofit) for authentication API calls
 * - SecureTokenStorage (Android Keystore) for secure token persistence
 * - NetworkMonitor (implicit via API calls)
 *
 * Key Features:
 * - JWT token management (access token + refresh token)
 * - OTP-based passwordless authentication
 * - Secure token storage using Android Keystore
 * - Token rotation on refresh (family-based)
 * - User registration and profile management
 * - Password change and username update
 *
 * @since 2025-01-14
 * @see com.daylink.app.network.AuthApiService
 * @see com.daylink.app.data.auth.SecureTokenStorage
 */
package com.daylink.app.repository

import android.content.Context
import android.util.Log
import com.daylink.app.data.auth.AuthToken
import com.daylink.app.data.auth.SecureTokenStorage
import com.daylink.app.network.AuthApiService
import com.daylink.app.network.RetrofitClient
import com.daylink.app.network.models.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Repository for authentication operations.
 *
 * Coordinates between AuthApiService (network) and SecureTokenStorage (local storage)
 * for secure authentication management. All authentication operations follow a pattern
 * of API call → token storage → error handling.
 *
 * **Authentication Flow**:
 * 1. Check user's auth config (password-based, OTP-only, or both)
 * 2. Authenticate with email + password or email + OTP code
 * 3. Store JWT tokens securely in Android Keystore
 * 4. Auto-refresh access token when expired (using refresh token)
 * 5. Logout revokes refresh token server-side and clears local storage
 *
 * **Token Management**:
 * - Access Token: Short-lived (30min default), used for API authentication
 * - Refresh Token: Long-lived (7 days or 730 days for "remember me")
 * - Token Family Rotation: Each refresh invalidates old refresh token (security)
 * - Secure Storage: Tokens encrypted in Android Keystore (hardware-backed if available)
 *
 * **OTP Authentication**:
 * - Passwordless authentication via email OTP codes
 * - OTP codes expire after 10 minutes
 * - Rate limiting prevents abuse (max 3 OTP requests per hour)
 * - OTP can be used for login, 2FA, or email verification
 *
 * **Thread Safety**: All methods use withContext(Dispatchers.IO) for IO-safe execution.
 *
 * **Usage Example**:
 * ```kotlin
 * val authRepository = AuthRepository(context)
 *
 * // Check auth config
 * val config = authRepository.checkAuthConfig("user@example.com").getOrNull()
 *
 * // Login with password
 * val loginResult = authRepository.login(LoginRequest(email, password = "secret"))
 *
 * // Or login with OTP
 * authRepository.requestOtp(email)
 * val otpResult = authRepository.verifyOtp(OtpVerificationRequest(email, code, "LOGIN"))
 *
 * // Get current user
 * val user = authRepository.getCurrentUser().getOrNull()
 *
 * // Logout
 * authRepository.logout()
 * ```
 *
 * **Error Handling**:
 * All methods return Result<T> for type-safe error handling. Errors are converted
 * to ApiError types with detailed error messages.
 *
 * @property context Android application context for Keystore access
 * @constructor Creates repository with Android context for secure storage
 */
class AuthRepository(private val context: Context) {

    private val apiService: AuthApiService by lazy {
        RetrofitClient.getAuthApiService(context)
    }

    private val tokenStorage: SecureTokenStorage by lazy {
        SecureTokenStorage(context)
    }

    companion object {
        private const val TAG = "AuthRepository"
    }

    /**
     * Check user's authentication configuration.
     * Determines which authentication flow to use (password, OTP, or both).
     *
     * @param email User's email address
     * @return Result containing UserAuthConfig or ApiError
     */
    suspend fun checkAuthConfig(email: String): Result<UserAuthConfig> = withContext(Dispatchers.IO) {
        try {
            Log.d(TAG, "Checking auth config for: $email")
            val request = com.daylink.app.network.models.EmailCheckRequest(email)
            val response = apiService.checkAuthConfig(request)
            Log.d(TAG, "Auth config retrieved: ${response.authenticationMethod}")
            Result.success(response)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to check auth config", e)
            Result.failure(e.toApiError())
        }
    }

    /**
     * Authenticate user with password or OTP code.
     *
     * @param request Login request with email and credentials
     * @return Result containing LoginResponse or ApiError
     */
    suspend fun login(request: LoginRequest): Result<LoginResponse> = withContext(Dispatchers.IO) {
        try {
            Log.d(TAG, "Attempting login for: ${request.email}")
            val response = apiService.login(request)

            // Store tokens if authentication is complete (next_step is null)
            if (response.nextStep == null && response.accessToken != null && response.refreshToken != null) {
                storeTokens(response)
                Log.d(TAG, "Login successful, tokens stored")
            } else {
                Log.d(TAG, "Login requires next step: ${response.nextStep}")
            }

            Result.success(response)
        } catch (e: Exception) {
            Log.e(TAG, "Login failed", e)
            Result.failure(e.toApiError())
        }
    }

    /**
     * Request OTP code delivery via email.
     *
     * @param email User's email address
     * @return Result containing OtpRequestResponse or ApiError
     */
    suspend fun requestOtp(email: String): Result<OtpRequestResponse> = withContext(Dispatchers.IO) {
        try {
            Log.d(TAG, "Requesting OTP for: $email")
            val response = apiService.requestLoginOtp(email)
            Log.d(TAG, "OTP requested, expires at: ${response.expiresAt}")
            Result.success(response)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to request OTP", e)
            Result.failure(e.toApiError())
        }
    }

    /**
     * Verify OTP code for login, 2FA, or email verification.
     *
     * @param request OTP verification request
     * @return Result containing OtpVerificationResponse or ApiError
     */
    suspend fun verifyOtp(request: OtpVerificationRequest): Result<OtpVerificationResponse> = withContext(Dispatchers.IO) {
        try {
            Log.d(TAG, "Verifying OTP for: ${request.email}, purpose: ${request.purpose}")
            val response = apiService.verifyOtp(request)

            // Store tokens if verification provides them (login/2FA purposes)
            if (response.success && response.accessToken != null && response.refreshToken != null) {
                storeTokensFromOtpResponse(response)
                Log.d(TAG, "OTP verified, tokens stored")
            } else {
                Log.d(TAG, "OTP verified: ${response.message}")
            }

            Result.success(response)
        } catch (e: Exception) {
            Log.e(TAG, "OTP verification failed", e)
            Result.failure(e.toApiError())
        }
    }

    /**
     * Refresh access token using refresh token.
     * Implements token family rotation - old refresh token is invalidated.
     *
     * @deprecated Use OIDC authentication with OidcTokenRefreshManager instead.
     * This legacy method is for WebView authentication only and will be removed in a future version.
     * For OIDC users, token refresh is handled automatically by OidcTokenRefreshManager
     * via AuthInterceptor. No manual refresh is needed.
     *
     * Migration path:
     * - If using OIDC: Remove calls to this method, use OidcTokenRefreshManager
     * - If using legacy WebView: This method still works but is deprecated
     *
     * @return Result containing RefreshTokenResponse or ApiError
     */
    @Deprecated(
        message = "Use OidcTokenRefreshManager for OIDC authentication instead",
        replaceWith = ReplaceWith(
            expression = "oidcTokenRefreshManager.performActionWithFreshTokens()",
            imports = ["com.daylink.app.auth.oidc.OidcTokenRefreshManager"]
        ),
        level = DeprecationLevel.WARNING
    )
    suspend fun refreshToken(): Result<com.daylink.app.network.models.RefreshTokenResponse> = withContext(Dispatchers.IO) {
        try {
            val currentToken = tokenStorage.getAuthToken()
                ?: return@withContext Result.failure(ApiError.UnauthorizedError("No refresh token available", shouldClearTokens = true))

            val refreshToken = currentToken.refreshToken
                ?: return@withContext Result.failure(ApiError.UnauthorizedError("No refresh token available", shouldClearTokens = true))

            Log.d(TAG, "Refreshing access token")
            val request = com.daylink.app.network.models.RefreshTokenRequest(refreshToken)
            val response = apiService.refreshToken(request)

            // Update stored tokens with new ones (token rotation)
            updateStoredTokens(response, currentToken.rememberMe)
            Log.d(TAG, "Tokens refreshed successfully")

            Result.success(response)
        } catch (e: Exception) {
            Log.e(TAG, "Token refresh failed", e)
            // Clear tokens if refresh fails (invalid/expired refresh token)
            tokenStorage.clearTokens()
            Result.failure(e.toApiError())
        }
    }

    /**
     * Get current authenticated user's information.
     * Also validates the access token.
     *
     * **OIDC Support** (Feature 029): Supports both OIDC and legacy authentication.
     * - For OIDC users: Fetches user info from ID token (local decoding, no API call)
     * - For legacy users: Fetches user info from backend /auth/me endpoint
     *
     * @return Result containing User or ApiError
     */
    suspend fun getCurrentUser(): Result<User> = withContext(Dispatchers.IO) {
        try {
            // Check if OIDC authenticated (Feature 029) by checking for AuthState
            val oidcTokenStorage = com.daylink.app.auth.oidc.OidcTokenStorage(context)
            val authState = oidcTokenStorage.loadAuthState()

            // Bug fix: Check refresh token expiry, not access token expiry
            // Access tokens expire after 24h but refresh tokens last 360 days
            // User should stay authenticated as long as refresh token is valid
            // (access tokens are automatically refreshed via OidcTokenRefreshManager)
            if (authState != null && !authState.isRefreshTokenExpired()) {
                // OIDC authentication: Get user info from ID token
                Log.d(TAG, "Fetching OIDC user info from ID token")
                return@withContext getUserFromOidcIdToken(authState)
            } else {
                // Legacy authentication: Call backend /auth/me endpoint
                Log.d(TAG, "Fetching current user from legacy endpoint")
                val user = apiService.getCurrentUser()
                Log.d(TAG, "Current user: ${user.email}")
                Result.success(user)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to get current user", e)
            Result.failure(e.toApiError())
        }
    }

    /**
     * Extract user information from OIDC ID token.
     *
     * The ID token contains user claims in JWT format:
     * - sub: User ID (UUID)
     * - email: User email
     * - email_verified: Email verification status
     * - name: Full name (optional)
     * - given_name: First name (optional)
     * - family_name: Last name (optional)
     *
     * @param authState OIDC AuthState containing the ID token
     * @return Result containing User object constructed from ID token claims
     */
    private suspend fun getUserFromOidcIdToken(authState: com.daylink.app.auth.AuthState): Result<User> = withContext(Dispatchers.IO) {
        try {
            val idToken = authState.idToken
            if (idToken.isEmpty()) {
                return@withContext Result.failure(ApiError.UnauthorizedError("No ID token available", shouldClearTokens = false))
            }

            // Decode ID token to extract user claims
            // ID tokens are JWTs in format: header.payload.signature
            // We only need the payload (claims) - it's Base64URL encoded JSON
            val parts = idToken.split(".")
            if (parts.size != 3) {
                return@withContext Result.failure(ApiError.UnauthorizedError("Invalid ID token format", shouldClearTokens = true))
            }

            val payloadJson = String(android.util.Base64.decode(parts[1], android.util.Base64.URL_SAFE or android.util.Base64.NO_PADDING))
            Log.d(TAG, "ID token payload: $payloadJson")

            // Parse JSON to extract claims
            val jsonObject = org.json.JSONObject(payloadJson)

            // Extract user claims from ID token
            val sub = jsonObject.optString("sub", "")  // Subject (user ID) - UUID
            val email = jsonObject.optString("email", "")
            val emailVerified = jsonObject.optBoolean("email_verified", false)
            val name = if (jsonObject.has("name")) jsonObject.getString("name") else null
            val givenName = if (jsonObject.has("given_name")) jsonObject.getString("given_name") else null
            val familyName = if (jsonObject.has("family_name")) jsonObject.getString("family_name") else null

            // Use UUID string directly (no longer need integer hash)
            val userId = sub

            // Create User object from ID token claims
            val user = User(
                id = userId,
                email = email,
                username = email.substringBefore("@"), // Use email prefix as username
                firstName = givenName ?: name?.split(" ")?.firstOrNull(),
                lastName = familyName ?: name?.split(" ")?.getOrNull(1),
                isEmailVerified = emailVerified,
                authenticationMethod = "OIDC",
                isAdmin = false, // ID token doesn't contain admin info
                createdAt = java.time.Instant.now().toString(), // Not available in ID token
                lastLoginAt = java.time.Instant.now().toString()
            )

            Log.d(TAG, "OIDC user extracted from ID token: ${user.email} (ID: $userId)")
            Result.success(user)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to extract user from OIDC ID token", e)
            Result.failure(ApiError.UnauthorizedError("Failed to parse ID token: ${e.message}", shouldClearTokens = false))
        }
    }

    /**
     * Logout user and revoke refresh token.
     * Clears local token storage after successful logout.
     *
     * @return Result containing Unit or ApiError
     */
    suspend fun logout(): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val currentToken = tokenStorage.getAuthToken()
            val refreshToken = currentToken?.refreshToken

            if (refreshToken != null) {
                Log.d(TAG, "Logging out, revoking refresh token")
                val request = com.daylink.app.network.models.LogoutRequest(refreshToken)
                apiService.logout(request)
                Log.d(TAG, "Logout successful")
            } else {
                Log.d(TAG, "No refresh token, skipping API logout")
            }

            // Clear local tokens regardless of API call success
            tokenStorage.clearTokens()
            Log.d(TAG, "Local tokens cleared")

            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Logout failed", e)
            // Still clear local tokens even if API call fails
            tokenStorage.clearTokens()
            Result.failure(e.toApiError())
        }
    }

    /**
     * Get stored authentication token.
     *
     * @return AuthToken if available, null otherwise
     */
    suspend fun getStoredToken(): AuthToken? {
        return tokenStorage.getAuthToken()
    }

    /**
     * Clear stored authentication tokens.
     * Used for local logout without API call.
     */
    suspend fun clearStoredTokens() {
        tokenStorage.clearTokens()
        Log.d(TAG, "Stored tokens cleared")
    }

    /**
     * Store tokens from login response.
     * Calculates expiry timestamps from expires_in value.
     */
    private suspend fun storeTokens(response: LoginResponse) {
        val currentTime = System.currentTimeMillis()
        val accessTokenExpiresAt = currentTime + (response.expiresIn * 1000) // Convert seconds to milliseconds

        // Refresh token expiry: 7 days (default) or 730 days (remember me)
        // Note: Actual expiry is managed by backend, this is for client-side validation
        val refreshTokenExpiryDays = if (response.nextStep == null) 7 else 730 // Simplified logic
        val refreshTokenExpiresAt = currentTime + (refreshTokenExpiryDays * 24 * 60 * 60 * 1000L)

        val authToken = AuthToken(
            accessToken = response.accessToken ?: "",
            accessTokenExpiresAt = accessTokenExpiresAt,
            refreshToken = response.refreshToken,
            refreshTokenExpiresAt = refreshTokenExpiresAt,
            tokenType = response.tokenType,
            rememberMe = false // TODO: Pass from login request
        )

        tokenStorage.storeAuthToken(authToken)
    }

    /**
     * Store tokens from OTP verification response.
     */
    private suspend fun storeTokensFromOtpResponse(response: OtpVerificationResponse) {
        if (response.accessToken == null || response.refreshToken == null) return

        val currentTime = System.currentTimeMillis()
        val accessTokenExpiresAt = currentTime + ((response.expiresIn ?: 1800) * 1000)
        val refreshTokenExpiresAt = currentTime + (7 * 24 * 60 * 60 * 1000L) // 7 days default

        val authToken = AuthToken(
            accessToken = response.accessToken,
            accessTokenExpiresAt = accessTokenExpiresAt,
            refreshToken = response.refreshToken,
            refreshTokenExpiresAt = refreshTokenExpiresAt,
            tokenType = response.tokenType ?: "Bearer",
            rememberMe = false
        )

        tokenStorage.storeAuthToken(authToken)
    }

    /**
     * Update stored tokens after refresh.
     * Preserves rememberMe preference from original token.
     */
    private suspend fun updateStoredTokens(response: com.daylink.app.network.models.RefreshTokenResponse, rememberMe: Boolean) {
        val currentTime = System.currentTimeMillis()
        val accessTokenExpiresAt = currentTime + (response.expiresIn * 1000)

        // Calculate refresh token expiry based on rememberMe preference
        val refreshTokenExpiryDays = if (rememberMe) 730 else 7
        val refreshTokenExpiresAt = currentTime + (refreshTokenExpiryDays * 24 * 60 * 60 * 1000L)

        val authToken = AuthToken(
            accessToken = response.accessToken,
            accessTokenExpiresAt = accessTokenExpiresAt,
            refreshToken = response.refreshToken,
            refreshTokenExpiresAt = refreshTokenExpiresAt,
            tokenType = response.tokenType,
            rememberMe = rememberMe
        )

        tokenStorage.storeAuthToken(authToken)
    }

    /**
     * Change user's password.
     *
     * @param currentPassword Current password
     * @param newPassword New password
     * @param confirmNewPassword Confirmation of new password
     * @return Result containing ChangePasswordResponse or ApiError
     */
    suspend fun changePassword(
        currentPassword: String,
        newPassword: String,
        confirmNewPassword: String
    ): Result<ChangePasswordResponse> = withContext(Dispatchers.IO) {
        try {
            Log.d(TAG, "Changing password")
            val request = ChangePasswordRequest(currentPassword, newPassword, confirmNewPassword)
            val response = apiService.changePassword(request)
            Log.d(TAG, "Password changed successfully")
            Result.success(response)
        } catch (e: Exception) {
            Log.e(TAG, "Password change failed", e)
            Result.failure(e.toApiError())
        }
    }

    /**
     * Update user's username.
     *
     * @param newUsername New username
     * @return Result containing UpdateUsernameResponse or ApiError
     */
    suspend fun updateUsername(newUsername: String): Result<UpdateUsernameResponse> = withContext(Dispatchers.IO) {
        try {
            Log.d(TAG, "Updating username to: $newUsername")
            val request = UpdateUsernameRequest(newUsername)
            val response = apiService.updateUsername(request)
            Log.d(TAG, "Username updated successfully: ${response.newUsername}")
            Result.success(response)
        } catch (e: Exception) {
            Log.e(TAG, "Username update failed", e)
            Result.failure(e.toApiError())
        }
    }

    /**
     * Register new user with OTP authentication.
     *
     * @param email User's email address
     * @param firstName User's first name
     * @param lastName User's last name
     * @return Result containing RegistrationResponse or ApiError
     */
    suspend fun register(
        email: String,
        firstName: String,
        lastName: String
    ): Result<RegistrationResponse> = withContext(Dispatchers.IO) {
        try {
            Log.d(TAG, "Registering new user: $email")
            // Backend determines auth method automatically: password=null means OTP-only
            val request = RegistrationRequest(
                email = email,
                firstName = firstName,
                lastName = lastName,
                password = null, // OTP-only authentication (passwordless)
                confirmPassword = null
            )
            Log.d(TAG, "Registration request: email=$email, firstName=$firstName, lastName=$lastName, password=null (OTP-only)")
            val response = apiService.register(request)
            Log.d(TAG, "Registration successful, user_id: ${response.userId}, OTP sent: ${response.otpSent}")
            Result.success(response)
        } catch (e: Exception) {
            // Log detailed error information
            if (e is retrofit2.HttpException) {
                val errorBody = e.response()?.errorBody()?.string()
                Log.e(TAG, "Registration failed with HTTP ${e.code()}: ${e.message()}")
                Log.e(TAG, "Error body: $errorBody")
            } else {
                Log.e(TAG, "Registration failed: ${e.javaClass.simpleName} - ${e.message}", e)
            }
            Result.failure(e.toApiError())
        }
    }
}
