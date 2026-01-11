package com.daylink.app.auth.oidc

import android.content.Context
import android.util.Log
import com.daylink.app.BuildConfig
import com.daylink.app.auth.AuthState as CustomAuthState
import com.daylink.app.auth.SessionExpiryHandler
import com.daylink.app.auth.SessionExpiryReason
import com.daylink.app.data.config.ServerConfigDataSource
import com.daylink.app.network.models.RefreshTokenRequest
import com.daylink.app.network.models.RefreshTokenResponse
import com.google.firebase.crashlytics.FirebaseCrashlytics
import com.google.gson.Gson
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.UnknownHostException
import kotlin.time.Duration.Companion.seconds

/**
 * OidcTokenRefreshManager - Automatic token refresh manager with Mutex
 *
 * Purpose: Provides automatic access token refresh using refresh tokens with
 * concurrent refresh serialization using Kotlin Mutex.
 *
 * Features:
 * - Automatic token expiration detection (60-second buffer) [T023]
 * - Transparent token refresh before API calls
 * - Refresh token rotation (new refresh token on each refresh) [T024]
 * - Error handling for expired refresh tokens
 * - Thread-safe refresh locking using Mutex (prevents concurrent refresh requests) [T022, T025]
 * - 30-second timeout for refresh operations
 *
 * Performance target: Token refresh < 1s
 *
 * Feature: 032-fix-android-authentication (Phase 5)
 * Reference: specs/032-fix-android-authentication/spec.md (User Story 3)
 *
 * Usage:
 * ```kotlin
 * val refreshManager = OidcTokenRefreshManager(context, serverConfigDataSource)
 *
 * // Perform action with fresh access token
 * val accessToken = refreshManager.performActionWithFreshTokens()
 * // Use accessToken in API call
 * ```
 *
 * Integration with AuthInterceptor:
 * ```kotlin
 * class AuthInterceptor(context: Context, serverConfigDataSource: ServerConfigDataSource) : Interceptor {
 *     private val refreshManager = OidcTokenRefreshManager(context, serverConfigDataSource)
 *
 *     override suspend fun intercept(chain: Interceptor.Chain): Response {
 *         val accessToken = refreshManager.performActionWithFreshTokens()
 *         val request = chain.request().newBuilder()
 *             .header("Authorization", "Bearer $accessToken")
 *             .build()
 *         return chain.proceed(request)
 *     }
 * }
 * ```
 *
 * @param context Application context (not Activity context to avoid memory leaks)
 * @param serverConfigDataSource Data source for server configuration (provides dynamic auth URL)
 */
class OidcTokenRefreshManager(
    context: Context,
    private val serverConfigDataSource: ServerConfigDataSource
) {
    companion object {
        private const val TAG = "OidcTokenRefreshManager"

        // Token expiration buffer: Refresh token if expires within this time [T023]
        private const val EXPIRATION_BUFFER_SECONDS = 60 // 60 seconds buffer

        // Retry configuration for network errors
        private const val MAX_RETRY_ATTEMPTS = 3
        private const val INITIAL_RETRY_DELAY_MS = 1000L // 1 second
        private const val RETRY_BACKOFF_MULTIPLIER = 2.0 // Exponential backoff (1s, 2s, 4s)

        // Network timeout
        private const val REFRESH_TIMEOUT_SECONDS = 30L // 30 seconds timeout [T024]
    }

    private val applicationContext = context.applicationContext
    private val tokenStorage = OidcTokenStorage(applicationContext)
    private val crashlytics = FirebaseCrashlytics.getInstance()
    private val sessionExpiryHandler = SessionExpiryHandler(applicationContext)
    private val gson = Gson()

    // OkHttpClient for direct HTTP calls to token endpoint
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(10, java.util.concurrent.TimeUnit.SECONDS)
        .readTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
        .build()

    // T022: Mutex for concurrent refresh handling
    // Ensures only one refresh operation happens at a time
    private val refreshMutex = Mutex()

    /**
     * Get token endpoint URL from server configuration
     *
     * For instance discovery mode: Uses discovered auth URL (e.g., https://team.daylink.ai)
     * Falls back to BuildConfig.AUTH_SERVICE_URL if configuration unavailable.
     *
     * @return Token endpoint URL
     */
    private fun getTokenEndpointUrl(): String {
        return try {
            val serverConfig = serverConfigDataSource.getConfiguration()

            Log.d(TAG, "ServerConfig retrieved:")
            Log.d(TAG, "  usesInstanceDiscovery = ${serverConfig.usesInstanceDiscovery}")
            Log.d(TAG, "  authUrl = '${serverConfig.authUrl}'")

            // Use configured auth URL if available (instance discovery or legacy mode)
            val authUrl = if (serverConfig.authUrl != null && serverConfig.authUrl.isNotBlank()) {
                Log.d(TAG, "Using configured auth URL: ${serverConfig.authUrl} (instance discovery: ${serverConfig.usesInstanceDiscovery})")
                serverConfig.authUrl
            } else {
                // Fallback to BuildConfig auth URL
                val fallbackUrl = BuildConfig.AUTH_SERVICE_URL.takeIf { it.isNotBlank() }
                    ?: throw IllegalStateException("AUTH_SERVICE_URL not configured in BuildConfig and no configured auth URL available")
                Log.d(TAG, "Using fallback auth URL: $fallbackUrl")
                fallbackUrl
            }

            "$authUrl/oauth2/token"
        } catch (e: Exception) {
            Log.w(TAG, "Failed to read server configuration, using BuildConfig.AUTH_SERVICE_URL", e)
            "${BuildConfig.AUTH_SERVICE_URL}/oauth2/token"
        }
    }

    /**
     * Perform action with fresh access tokens [T025]
     *
     * Ensures access token is valid and not expired before returning it.
     * Automatically refreshes token if expired or expiring soon (within 60-second buffer).
     * Uses Mutex to ensure only one refresh happens at a time for concurrent requests.
     * Returns fresh access token for use in API calls.
     *
     * Flow:
     * 1. Acquire Mutex lock (prevents concurrent refresh)
     * 2. Load AuthState from encrypted storage
     * 3. Check if access token expires within 60 seconds [T023]
     * 4a. If valid: Return access token
     * 4b. If expiring: Refresh token via OIDC /oauth2/token endpoint
     * 5. Store new access token AND new refresh token (rotation) [T024]
     * 6. Release Mutex lock
     * 7. Return new access token
     *
     * Performance target: < 1s for token refresh
     * Total timeout: 30 seconds (Mutex wait + network operation)
     *
     * @return Fresh access token for API calls or null if refresh fails
     */
    suspend fun performActionWithFreshTokens(): String? {
        val startTime = System.currentTimeMillis()

        // T025: Use Mutex.withLock() to ensure single refresh per wave
        return refreshMutex.withLock {
            try {
                // Load AuthState from storage AFTER acquiring Mutex
                // This ensures we get the latest tokens (another coroutine may have just refreshed)
                val authState = tokenStorage.loadAuthState()
                if (authState == null) {
                    Log.e(TAG, "No AuthState found, user not authenticated")
                    crashlytics.log("Token Refresh: User not authenticated (no AuthState)")
                    return null
                }

                // TRACE: Log refresh token from storage (first 20 chars for debugging)
                val refreshTokenPreview = authState.refreshToken.take(20)
                Log.d(TAG, "[TRACE] Loaded AuthState from storage - refresh_token preview: $refreshTokenPreview...")
                Log.d(TAG, "[TRACE] Refresh token full length: ${authState.refreshToken.length} chars")

                // T023: Check if access token expires within 60 seconds
                // CRITICAL: This check happens AFTER acquiring Mutex to detect if another
                // coroutine just refreshed the tokens while we were waiting for the lock
                if (!authState.isAccessTokenExpired(EXPIRATION_BUFFER_SECONDS)) {
                    // Token is still valid (likely just refreshed by another coroutine)
                    Log.d(TAG, "Access token is valid, no refresh needed (may have been refreshed by another request)")
                    return authState.accessToken
                }

                // Also check if refresh token is expired before attempting refresh
                if (authState.isRefreshTokenExpired()) {
                    Log.e(TAG, "Refresh token is expired, cannot refresh - triggering session expiry")
                    crashlytics.log("Token Refresh: Refresh token expired locally")
                    sessionExpiryHandler.handleSessionExpiryAsync(SessionExpiryReason.OidcRefreshTokenExpired)
                    return null
                }

                // Token expired or expiring soon, perform refresh
                Log.d(TAG, "Access token expired or expiring within ${EXPIRATION_BUFFER_SECONDS}s, refreshing...")

                // T024: Implement token refresh with rotation support
                val refreshedState = performTokenRefresh(authState)
                if (refreshedState != null) {
                    // TRACE: Log new refresh token before saving (first 20 chars)
                    val newRefreshTokenPreview = refreshedState.refreshToken.take(20)
                    Log.d(TAG, "[TRACE] Received NEW refresh_token from backend - preview: $newRefreshTokenPreview...")
                    Log.d(TAG, "[TRACE] New refresh token full length: ${refreshedState.refreshToken.length} chars")
                    Log.d(TAG, "[TRACE] Tokens are different: ${authState.refreshToken != refreshedState.refreshToken}")

                    // T025: Update OidcTokenStorage with new access token AND new refresh token (rotation)
                    tokenStorage.saveAuthState(refreshedState)
                    Log.d(TAG, "[TRACE] Saved new AuthState to storage")

                    // TRACE: Verify token was saved correctly by re-loading
                    val verifyState = tokenStorage.loadAuthState()
                    if (verifyState != null) {
                        val verifyRefreshTokenPreview = verifyState.refreshToken.take(20)
                        Log.d(TAG, "[TRACE] Verified saved refresh_token - preview: $verifyRefreshTokenPreview...")
                        Log.d(TAG, "[TRACE] Save verification: ${verifyState.refreshToken == refreshedState.refreshToken}")
                    } else {
                        Log.e(TAG, "[TRACE] ERROR: Failed to verify saved AuthState - loadAuthState returned null!")
                    }

                    val elapsedTime = System.currentTimeMillis() - startTime
                    Log.i(TAG, "Performance: Token refresh completed in ${elapsedTime}ms (target: <1000ms)")

                    if (elapsedTime > 1000) {
                        Log.w(TAG, "Performance: Token refresh exceeded target (${elapsedTime}ms > 1000ms)")
                        crashlytics.log("Performance WARNING: Token refresh exceeded target: ${elapsedTime}ms")
                    }

                    return refreshedState.accessToken
                } else {
                    Log.e(TAG, "Token refresh failed")
                    return null
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to get fresh access token", e)
                crashlytics.log("Token Refresh: Failed to get fresh access token")
                crashlytics.recordException(e)
                return null
            }
        }
    }

    /**
     * Perform token refresh [T024]
     *
     * Calls auth service /oauth2/token endpoint with refresh token.
     * Handles token rotation (new access + refresh tokens).
     * Implements retry logic with exponential backoff for network errors.
     * Has 30-second timeout for network operation.
     *
     * @param authState Current AuthState with refresh token
     * @return New AuthState with refreshed tokens, or null if refresh fails
     */
    private suspend fun performTokenRefresh(authState: CustomAuthState): CustomAuthState? {
        var lastException: Exception? = null
        var attempt = 0

        while (attempt < MAX_RETRY_ATTEMPTS) {
            attempt++

            try {
                Log.d(TAG, "Token refresh attempt $attempt/$MAX_RETRY_ATTEMPTS")

                // TRACE: Log the refresh token being used for this attempt
                val currentRefreshTokenPreview = authState.refreshToken.take(20)
                Log.d(TAG, "[TRACE] performTokenRefresh - using refresh_token: $currentRefreshTokenPreview...")

                // T024: Call auth service /oauth2/token with refresh token, 30-second timeout
                val result = withTimeoutOrNull(REFRESH_TIMEOUT_SECONDS.seconds) {
                    callTokenEndpoint(authState.refreshToken)
                }

                if (result == null) {
                    Log.e(TAG, "Token refresh timed out after ${REFRESH_TIMEOUT_SECONDS}s")
                    throw IOException("Token refresh timed out")
                }

                // TRACE: Log result before creating new AuthState
                val resultRefreshTokenPreview = result.refreshToken.take(20)
                Log.d(TAG, "[TRACE] performTokenRefresh - got response refresh_token: $resultRefreshTokenPreview...")

                // T024: Handle rotation - new access + refresh tokens
                // Use server-provided refresh token expiration, or fallback to 90 days
                val refreshTokenExpiresInSeconds = result.refreshTokenExpiresIn
                    ?: (90L * 24 * 60 * 60) // Fallback to 90 days if not provided
                val newAuthState = authState.withUpdatedTokens(
                    newAccessToken = result.accessToken,
                    newAccessTokenExpiration = CustomAuthState.calculateExpiration(result.expiresIn),
                    newRefreshToken = result.refreshToken, // New refresh token (rotation)
                    newRefreshTokenExpiration = CustomAuthState.calculateExpiration(refreshTokenExpiresInSeconds), // Fresh 360-day expiration
                    newIdToken = null // ID token not returned on refresh
                )

                // TRACE: Verify newAuthState has correct token
                val newStateRefreshTokenPreview = newAuthState.refreshToken.take(20)
                Log.d(TAG, "[TRACE] performTokenRefresh - newAuthState refresh_token: $newStateRefreshTokenPreview...")

                Log.d(TAG, "Token refresh successful, new tokens received")
                Log.d(TAG, "Access token expires in ${result.expiresIn}s")

                return newAuthState

            } catch (e: Exception) {
                lastException = e

                // Check if this is a 401 (refresh token expired)
                if (e is OidcAuthException.RefreshTokenExpiredException) {
                    Log.w(TAG, "Refresh token expired, handling session expiry")
                    crashlytics.log("Token Refresh: Refresh token expired")

                    // T027 + T048: Handle refresh token expiration (async to prevent blocking)
                    // Session expiry is fire-and-forget, safe to launch async
                    sessionExpiryHandler.handleSessionExpiryAsync(SessionExpiryReason.OidcRefreshTokenExpired)
                    return null
                }

                // Check if we should retry
                if (isNetworkError(e) && attempt < MAX_RETRY_ATTEMPTS) {
                    // Calculate exponential backoff delay
                    val delayMs = (INITIAL_RETRY_DELAY_MS * Math.pow(RETRY_BACKOFF_MULTIPLIER, (attempt - 1).toDouble())).toLong()
                    Log.w(TAG, "Token refresh failed (attempt $attempt/$MAX_RETRY_ATTEMPTS), retrying in ${delayMs}ms", e)
                    crashlytics.log("Token Refresh: Retrying after ${delayMs}ms (attempt $attempt)")

                    // Wait before retry
                    delay(delayMs)
                } else {
                    // Non-retryable error or max retries exceeded
                    Log.e(TAG, "Token refresh failed: ${e.message}", e)
                    return null
                }
            }
        }

        // All retries exhausted
        Log.e(TAG, "Token refresh failed after $MAX_RETRY_ATTEMPTS attempts", lastException)
        crashlytics.log("Token Refresh: All $MAX_RETRY_ATTEMPTS attempts failed")
        if (lastException != null) {
            crashlytics.recordException(lastException)
        }
        return null
    }

    /**
     * Call token endpoint to refresh tokens [T024]
     *
     * Makes HTTP POST request to /oauth2/token endpoint with refresh token.
     * Uses grant_type=refresh_token as per OAuth2 spec.
     *
     * @param refreshToken Current refresh token
     * @return RefreshTokenResponse with new tokens
     * @throws OidcAuthException.RefreshTokenExpiredException if refresh token expired (401)
     * @throws IOException for network errors
     */
    private suspend fun callTokenEndpoint(refreshToken: String): RefreshTokenResponse {
        return withContext(kotlinx.coroutines.Dispatchers.IO) {
            try {
                // TRACE: Log the refresh token being sent to backend (first 20 chars)
                val refreshTokenPreview = refreshToken.take(20)
                Log.d(TAG, "[TRACE] callTokenEndpoint - refresh_token parameter preview: $refreshTokenPreview...")
                Log.d(TAG, "[TRACE] callTokenEndpoint - refresh_token parameter length: ${refreshToken.length} chars")

                // Build form body (backend expects application/x-www-form-urlencoded)
                val formBody = FormBody.Builder()
                    .add("grant_type", "refresh_token")
                    .add("refresh_token", refreshToken)
                    .add("client_id", com.daylink.app.BuildConfig.CLIENT_ID)
                    .build()

                // TRACE: Verify token in form body
                Log.d(TAG, "[TRACE] FormBody built - size: ${formBody.size} bytes")

                // Get dynamic token endpoint URL
                val tokenEndpointUrl = getTokenEndpointUrl()

                // Build HTTP request
                val request = Request.Builder()
                    .url(tokenEndpointUrl)
                    .post(formBody)
                    .build()

                Log.d(TAG, "Calling token endpoint: $tokenEndpointUrl")
                Log.d(TAG, "[TRACE] About to send HTTP POST with refresh_token: $refreshTokenPreview...")

                // Execute request
                val response = httpClient.newCall(request).execute()

                when (response.code) {
                    200 -> {
                        // Success - parse response
                        val responseBody = response.body?.string() ?: throw IOException("Empty response body")
                        val tokenResponse = gson.fromJson(responseBody, RefreshTokenResponse::class.java)

                        // TRACE: Log response tokens
                        val responseRefreshTokenPreview = tokenResponse.refreshToken.take(20)
                        Log.d(TAG, "[TRACE] Backend returned NEW refresh_token - preview: $responseRefreshTokenPreview...")
                        Log.d(TAG, "[TRACE] Backend response refresh_token length: ${tokenResponse.refreshToken.length} chars")
                        Log.d(TAG, "[TRACE] Backend returned access_token expires_in: ${tokenResponse.expiresIn}s")

                        Log.d(TAG, "Token refresh successful")
                        tokenResponse
                    }
                    401 -> {
                        // Refresh token expired
                        Log.w(TAG, "Refresh token expired (401)")
                        Log.e(TAG, "[TRACE] Backend rejected refresh_token with 401 - token was: $refreshTokenPreview...")
                        val errorBody = response.body?.string()
                        Log.e(TAG, "[TRACE] 401 error body: $errorBody")
                        throw OidcAuthException.RefreshTokenExpiredException("Refresh token expired")
                    }
                    else -> {
                        val errorBody = response.body?.string()
                        Log.e(TAG, "Token refresh failed: HTTP ${response.code} - $errorBody")
                        Log.e(TAG, "[TRACE] Failed with refresh_token: $refreshTokenPreview...")
                        throw IOException("Token refresh failed: HTTP ${response.code}")
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error calling token endpoint", e)
                throw e
            }
        }
    }

    /**
     * Check if exception is a network error (retryable)
     *
     * Network errors include:
     * - UnknownHostException (no internet connection)
     * - IOException (network I/O error)
     *
     * @param exception Exception to check
     * @return true if network error, false otherwise
     */
    private fun isNetworkError(exception: Throwable): Boolean {
        // Check direct exception type
        if (exception is UnknownHostException || exception is IOException) {
            return true
        }

        // Check cause exception type
        val cause = exception.cause
        if (cause is UnknownHostException || cause is IOException) {
            return true
        }

        // Check if AppAuth exception wraps network error
        if (exception is net.openid.appauth.AuthorizationException) {
            val authException = exception as net.openid.appauth.AuthorizationException
            if (authException.type == net.openid.appauth.AuthorizationException.TYPE_GENERAL_ERROR) {
                val rootCause = authException.cause
                return rootCause is UnknownHostException || rootCause is IOException
            }
        }

        return false
    }


    /**
     * Check if user is authenticated
     *
     * Returns true if user has valid AuthState with access token.
     * Does not check token expiration.
     *
     * @return true if user authenticated, false otherwise
     */
    fun isAuthenticated(): Boolean {
        return tokenStorage.isAuthenticated()
    }

    /**
     * Get access token without refresh
     *
     * Returns current access token from storage without checking expiration or refreshing.
     * Use performActionWithFreshTokens() for automatic refresh.
     *
     * @return Current access token or null if not authenticated
     */
    fun getAccessTokenWithoutRefresh(): String? {
        val authState = tokenStorage.loadAuthState()
        return authState?.accessToken
    }
}
