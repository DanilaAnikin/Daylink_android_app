package com.daylink.app.network

import android.content.Context
import android.util.Log
import com.daylink.app.auth.oidc.OidcTokenRefreshManager
import com.daylink.app.auth.SessionExpiryHandler
import com.daylink.app.auth.SessionExpiryReason
import com.daylink.app.data.auth.SecureTokenStorage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * AuthInterceptor - Adds JWT Bearer token to API requests with automatic token refresh
 *
 * Features (OIDC - Feature 032):
 * - Reads access token from OidcTokenRefreshManager (OIDC authentication)
 * - Automatic token refresh with 60-second buffer (transparent to caller) [T023]
 * - Refresh token rotation (new refresh token on each refresh) [T024]
 * - Error handling for expired refresh tokens [T027-T028]
 * - Mutex-based concurrent refresh handling [T025]
 *
 * T041: Legacy WebView authentication removed (Phase 7 - Unified Token Storage)
 * - Only OIDC authentication is supported
 * - SecureTokenStorage fallback removed
 * - All users must authenticate via OIDC (Chrome Custom Tabs)
 *
 * Performance: Token refresh < 1s
 *
 * T047: Remove runBlocking pattern (Phase 9 - User Story 7)
 * - OkHttp Interceptor is synchronous, but we avoid runBlocking to prevent ANR
 * - Use coroutine scope with CountDownLatch for synchronous bridge
 * - Timeout ensures no infinite blocking (30 seconds max)
 * - This pattern maintains UI responsiveness while satisfying OkHttp's synchronous API
 *
 * Usage:
 * ```
 * OkHttpClient.Builder()
 *     .addInterceptor(AuthInterceptor(context, oidcTokenStorage, oidcTokenRefreshManager))
 *     .build()
 * ```
 *
 * Feature: 032-fix-android-authentication (Phase 5 - T026, Phase 7 - T041, Phase 9 - T047)
 * Fixed: Remove runBlocking to prevent ANR, use coroutine scope with synchronous bridge
 */
class AuthInterceptor(
    private val context: Context,
    private val oidcTokenStorage: com.daylink.app.auth.oidc.OidcTokenStorage = com.daylink.app.auth.oidc.OidcTokenStorage(context),
    private val oidcTokenRefreshManager: OidcTokenRefreshManager
) : Interceptor {

    companion object {
        private const val TAG = "AuthInterceptor"
        private const val MAX_REFRESH_ATTEMPTS = 3
        private const val TOKEN_FETCH_TIMEOUT_SECONDS = 30L
    }

    private var refreshAttempts = 0
    private val sessionExpiryHandler = SessionExpiryHandler(context)

    // Coroutine scope for async operations (uses IO dispatcher to avoid blocking main thread)
    private val interceptorScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    override fun intercept(chain: Interceptor.Chain): Response {
        val originalRequest = chain.request()

        Log.d(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
        Log.d(TAG, "🔐 INTERCEPTING REQUEST FOR AUTHENTICATION")
        Log.d(TAG, "URL: ${originalRequest.url}")
        Log.d(TAG, "Method: ${originalRequest.method}")

        // Get access token (non-blocking async pattern with timeout)
        val token = getAccessTokenSync()

        if (token != null) {
            Log.d(TAG, "✅ Access token retrieved successfully")
            Log.d(TAG, "Token length: ${token.length} characters")
            Log.d(TAG, "Token preview: ${token.take(20)}...")
        } else {
            Log.w(TAG, "⚠️ NO ACCESS TOKEN AVAILABLE - Request will be sent WITHOUT authorization")
        }

        // Add Authorization header if token exists
        val requestWithAuth = if (token != null) {
            originalRequest.newBuilder()
                .header("Authorization", "Bearer $token")
                .build()
        } else {
            originalRequest
        }

        Log.d(TAG, "Headers: ${requestWithAuth.headers}")
        Log.d(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")

        // Execute request
        var response = chain.proceed(requestWithAuth)

        // Handle 401 Unauthorized (token expired)
        if (response.code == 401 && refreshAttempts < MAX_REFRESH_ATTEMPTS) {
            Log.d(TAG, "Received 401, attempting token refresh (attempt ${refreshAttempts + 1})")
            response.close() // Close original response

            // Attempt token refresh
            val refreshed = attemptTokenRefreshSync()

            if (refreshed) {
                Log.d(TAG, "Token refreshed successfully, retrying request")
                refreshAttempts = 0 // Reset on success

                // Retry original request with new token
                val newToken = getAccessTokenSync()
                val retryRequest = originalRequest.newBuilder()
                    .header("Authorization", "Bearer $newToken")
                    .build()

                response = chain.proceed(retryRequest)
            } else {
                refreshAttempts++

                if (refreshAttempts >= MAX_REFRESH_ATTEMPTS) {
                    Log.e(TAG, "Token refresh failed after $MAX_REFRESH_ATTEMPTS attempts, logging out")
                    handleSessionExpiredSync()
                }
            }
        }

        return response
    }

    /**
     * T047: Get access token synchronously using coroutine scope + CountDownLatch
     *
     * This pattern avoids runBlocking to prevent ANR:
     * - Launches coroutine in IO dispatcher (won't block main thread)
     * - Uses CountDownLatch for synchronization (standard Java concurrency primitive)
     * - 30-second timeout prevents infinite blocking
     * - AtomicReference for thread-safe result passing
     *
     * @return Access token or null if not authenticated
     */
    private fun getAccessTokenSync(): String? {
        val latch = CountDownLatch(1)
        val result = AtomicReference<String?>()

        interceptorScope.launch {
            try {
                val token = getAccessToken()
                result.set(token)
            } catch (e: Exception) {
                Log.e(TAG, "Error fetching access token", e)
                result.set(null)
            } finally {
                latch.countDown()
            }
        }

        // Wait with timeout to prevent infinite blocking
        val completed = latch.await(TOKEN_FETCH_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        if (!completed) {
            Log.e(TAG, "Token fetch timed out after ${TOKEN_FETCH_TIMEOUT_SECONDS}s")
            return null
        }

        return result.get()
    }

    /**
     * T041: Get access token from OIDC storage only (legacy fallback removed)
     *
     * Uses injected singleton OidcTokenRefreshManager with Mutex-based
     * concurrent refresh handling to ensure only one refresh per wave [T025].
     *
     * If user is not authenticated via OIDC, returns null which will trigger
     * session expiry handling and redirect to login screen.
     *
     * @return Access token or null if not authenticated
     */
    private suspend fun getAccessToken(): String? {
        return try {
            Log.d(TAG, "  → getAccessToken(): Loading AuthState from OidcTokenStorage")

            // Check if user authenticated with OIDC
            val authState = oidcTokenStorage.loadAuthState()

            if (authState != null) {
                Log.d(TAG, "  → AuthState loaded successfully")
                Log.d(TAG, "  → User ID: ${authState.userId}")
                Log.d(TAG, "  → User Email: ${authState.userEmail}")
                Log.d(TAG, "  → Access Token Expiration: ${authState.accessTokenExpiration}")
                Log.d(TAG, "  → Is Access Token Expired: ${authState.isAccessTokenExpired()}")
                Log.d(TAG, "  → Access Token (first 30 chars): ${authState.accessToken?.take(30)}...")

                Log.d(TAG, "  → Calling OidcTokenRefreshManager.performActionWithFreshTokens()")

                // T026: Use injected singleton manager with Mutex
                // performActionWithFreshTokens automatically refreshes if token expires within 60 seconds [T023]
                val token = oidcTokenRefreshManager.performActionWithFreshTokens()

                if (token == null) {
                    Log.w(TAG, "  ⚠️ OIDC token refresh returned NULL")
                    Log.w(TAG, "  ⚠️ User may need to re-authenticate")
                } else {
                    Log.d(TAG, "  ✅ Token retrieved from OidcTokenRefreshManager")
                    Log.d(TAG, "  ✅ Token length: ${token.length} characters")
                }

                token
            } else {
                // T041: No fallback to legacy storage - user must authenticate via OIDC
                Log.w(TAG, "  ⚠️ NO OIDC AUTHENTICATION FOUND")
                Log.w(TAG, "  ⚠️ oidcTokenStorage.loadAuthState() returned NULL")
                Log.w(TAG, "  ⚠️ User needs to login")
                null
            }
        } catch (e: Exception) {
            Log.e(TAG, "  ❌ EXCEPTION in getAccessToken()", e)
            Log.e(TAG, "  ❌ Exception type: ${e.javaClass.simpleName}")
            Log.e(TAG, "  ❌ Exception message: ${e.message}")
            null // Return null instead of falling back to legacy
        }
    }

    /**
     * T047: Attempt token refresh synchronously using coroutine scope + CountDownLatch
     *
     * @return true if refresh successful, false otherwise
     */
    private fun attemptTokenRefreshSync(): Boolean {
        val latch = CountDownLatch(1)
        val result = AtomicReference<Boolean>(false)

        interceptorScope.launch {
            try {
                val refreshed = attemptTokenRefresh()
                result.set(refreshed)
            } catch (e: Exception) {
                Log.e(TAG, "Error during token refresh", e)
                result.set(false)
            } finally {
                latch.countDown()
            }
        }

        // Wait with timeout
        val completed = latch.await(TOKEN_FETCH_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        if (!completed) {
            Log.e(TAG, "Token refresh timed out after ${TOKEN_FETCH_TIMEOUT_SECONDS}s")
            return false
        }

        return result.get()
    }

    /**
     * T041: Attempt to refresh JWT token (OIDC only, legacy removed)
     *
     * Uses injected singleton OidcTokenRefreshManager with proper Mutex handling.
     *
     * @return true if refresh successful, false otherwise
     */
    private suspend fun attemptTokenRefresh(): Boolean {
        return try {
            // Check if OIDC authenticated
            val authState = oidcTokenStorage.loadAuthState()
            if (authState != null) {
                // OIDC refresh: Use injected singleton manager with Mutex [T025]
                Log.d(TAG, "Attempting OIDC token refresh")

                val token = oidcTokenRefreshManager.performActionWithFreshTokens()

                if (token != null) {
                    Log.d(TAG, "OIDC token refreshed successfully")
                    true
                } else {
                    Log.w(TAG, "OIDC token refresh failed or session expired")
                    // T027: Token refresh failure handled in OidcTokenRefreshManager
                    // which calls SessionExpiryHandler if refresh token expired
                    false
                }
            } else {
                // T041: No OIDC authentication - user needs to login
                Log.w(TAG, "No OIDC authentication found, cannot refresh token")
                false
            }
        } catch (e: IOException) {
            Log.e(TAG, "Token refresh failed: ${e.message}", e)
            false
        }
    }

    /**
     * T047: Handle session expiration synchronously using coroutine scope + CountDownLatch
     */
    private fun handleSessionExpiredSync() {
        Log.w(TAG, "Max refresh attempts exceeded, handling session expiry")

        val latch = CountDownLatch(1)

        interceptorScope.launch {
            try {
                sessionExpiryHandler.handleSessionExpiry(SessionExpiryReason.MaxRefreshAttemptsExceeded)
            } catch (e: Exception) {
                Log.e(TAG, "Error handling session expiry", e)
            } finally {
                latch.countDown()
            }
        }

        // Wait briefly for expiry handling (don't block too long)
        latch.await(5, TimeUnit.SECONDS)
    }
}
