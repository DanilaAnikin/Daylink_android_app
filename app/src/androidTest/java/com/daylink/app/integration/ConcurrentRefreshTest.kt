package com.daylink.app.integration

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.daylink.app.auth.AuthState
import com.daylink.app.auth.oidc.OidcTokenRefreshManager
import com.daylink.app.auth.oidc.OidcTokenStorage
import kotlinx.coroutines.*
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * T067: Integration test for concurrent refresh
 *
 * Verifies that Mutex ensures only single refresh request when multiple
 * API calls happen simultaneously with expired token.
 *
 * Test Coverage:
 * - Concurrent API calls with expired token
 * - Mutex serialization (only 1 refresh request)
 * - All calls succeed with same refreshed token
 * - Token refresh state consistency
 */
@RunWith(AndroidJUnit4::class)
class ConcurrentRefreshTest {

    private lateinit var context: Context
    private lateinit var mockWebServer: MockWebServer
    private lateinit var tokenStorage: OidcTokenStorage
    private lateinit var refreshManager: OidcTokenRefreshManager

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()

        // Start mock web server
        mockWebServer = MockWebServer()
        mockWebServer.start()

        // Create test components
        tokenStorage = OidcTokenStorage(context)
        refreshManager = OidcTokenRefreshManager(context)

        // Clear any existing tokens
        tokenStorage.clearTokens()
    }

    @After
    fun tearDown() {
        mockWebServer.shutdown()
        tokenStorage.clearTokens()
    }

    @Test
    fun testConcurrentRefresh_OnlyOneRefreshRequest() = runBlocking {
        // Given: Expired access token
        val expiredState = AuthState(
            accessToken = "expired_access_token",
            accessTokenExpiration = System.currentTimeMillis() - (60 * 60 * 1000), // Expired 1 hour ago
            refreshToken = "refresh_token",
            refreshTokenExpiration = System.currentTimeMillis() + (90 * 24 * 60 * 60 * 1000),
            idToken = "id_token",
            userId = "user-123",
            userEmail = "test@example.com",
            userName = "Test User"
        )
        tokenStorage.saveAuthState(expiredState)

        // Mock ONLY ONE refresh response (if more than one request, test fails)
        mockWebServer.enqueue(MockResponse()
            .setResponseCode(200)
            .setBody("""
                {
                    "access_token": "new_access_token",
                    "token_type": "Bearer",
                    "expires_in": 3600,
                    "refresh_token": "new_refresh_token"
                }
            """.trimIndent())
            .setHeader("Content-Type", "application/json"))

        // When: Trigger 5 simultaneous API calls (all need tokens)
        val results = (1..5).map {
            async(Dispatchers.IO) {
                refreshManager.performActionWithFreshTokens()
            }
        }.awaitAll()

        // Then: All 5 calls should succeed
        results.forEach { token ->
            assertNotNull("All calls should get access token", token)
        }

        // All calls should get SAME token (not 5 different tokens)
        val uniqueTokens = results.filterNotNull().toSet()
        assertEquals("All calls should get same token", 1, uniqueTokens.size)
        assertEquals("Token should be the new refreshed token", "new_access_token", uniqueTokens.first())

        // Verify ONLY ONE refresh request was made
        assertEquals("Only one refresh request should be made", 1, mockWebServer.requestCount)
    }

    @Test
    fun testConcurrentRefresh_AllCallsSucceedWithRefreshedToken() = runBlocking {
        // Given: Expired access token
        val expiredState = AuthState(
            accessToken = "expired_access_token",
            accessTokenExpiration = System.currentTimeMillis() - (60 * 60 * 1000),
            refreshToken = "refresh_token",
            refreshTokenExpiration = System.currentTimeMillis() + (90 * 24 * 60 * 60 * 1000),
            idToken = "id_token",
            userId = "user-123",
            userEmail = "test@example.com",
            userName = "Test User"
        )
        tokenStorage.saveAuthState(expiredState)

        // Mock refresh response
        val newAccessToken = "concurrent_refreshed_token"
        mockWebServer.enqueue(MockResponse()
            .setResponseCode(200)
            .setBody("""
                {
                    "access_token": "$newAccessToken",
                    "token_type": "Bearer",
                    "expires_in": 3600,
                    "refresh_token": "new_refresh_token"
                }
            """.trimIndent())
            .setHeader("Content-Type", "application/json"))

        // When: Trigger 10 concurrent API calls
        val results = (1..10).map {
            async(Dispatchers.IO) {
                delay(it.toLong() * 10) // Stagger slightly to simulate realistic timing
                refreshManager.performActionWithFreshTokens()
            }
        }.awaitAll()

        // Then: All calls should succeed
        assertEquals("All 10 calls should succeed", 10, results.size)
        results.forEach { token ->
            assertNotNull("Token should not be null", token)
            assertEquals("All tokens should match", newAccessToken, token)
        }
    }

    @Test
    fun testConcurrentRefresh_TokenConsistencyAfterRefresh() = runBlocking {
        // Given: Expired access token
        val expiredState = AuthState(
            accessToken = "expired_access_token",
            accessTokenExpiration = System.currentTimeMillis() - (60 * 60 * 1000),
            refreshToken = "original_refresh_token",
            refreshTokenExpiration = System.currentTimeMillis() + (90 * 24 * 60 * 60 * 1000),
            idToken = "id_token",
            userId = "user-123",
            userEmail = "test@example.com",
            userName = "Test User"
        )
        tokenStorage.saveAuthState(expiredState)

        // Mock refresh response
        val newAccessToken = "consistent_access_token"
        val newRefreshToken = "consistent_refresh_token"
        mockWebServer.enqueue(MockResponse()
            .setResponseCode(200)
            .setBody("""
                {
                    "access_token": "$newAccessToken",
                    "token_type": "Bearer",
                    "expires_in": 3600,
                    "refresh_token": "$newRefreshToken"
                }
            """.trimIndent())
            .setHeader("Content-Type", "application/json"))

        // When: Trigger concurrent API calls
        val results = (1..5).map {
            async(Dispatchers.IO) {
                refreshManager.performActionWithFreshTokens()
            }
        }.awaitAll()

        // Then: Verify token consistency in storage
        val storedState = tokenStorage.loadAuthState()
        assertNotNull("Stored state should not be null", storedState)
        assertEquals("Stored access token should match", newAccessToken, storedState?.accessToken)
        assertEquals("Stored refresh token should match", newRefreshToken, storedState?.refreshToken)

        // Verify all returned tokens match storage
        results.forEach { token ->
            assertEquals("Returned token should match storage", newAccessToken, token)
        }
    }

    @Test
    fun testConcurrentRefresh_NoRaceConditions() = runBlocking {
        // Given: Expired access token
        val expiredState = AuthState(
            accessToken = "expired_access_token",
            accessTokenExpiration = System.currentTimeMillis() - (60 * 60 * 1000),
            refreshToken = "refresh_token",
            refreshTokenExpiration = System.currentTimeMillis() + (90 * 24 * 60 * 60 * 1000),
            idToken = "id_token",
            userId = "user-123",
            userEmail = "test@example.com",
            userName = "Test User"
        )
        tokenStorage.saveAuthState(expiredState)

        // Mock refresh response
        mockWebServer.enqueue(MockResponse()
            .setResponseCode(200)
            .setBody("""
                {
                    "access_token": "race_free_token",
                    "token_type": "Bearer",
                    "expires_in": 3600,
                    "refresh_token": "race_free_refresh"
                }
            """.trimIndent())
            .setHeader("Content-Type", "application/json"))

        // When: Trigger concurrent calls from different coroutine contexts
        val results = listOf(
            async(Dispatchers.IO) { refreshManager.performActionWithFreshTokens() },
            async(Dispatchers.Default) { refreshManager.performActionWithFreshTokens() },
            async(Dispatchers.IO) { refreshManager.performActionWithFreshTokens() },
            async(Dispatchers.Default) { refreshManager.performActionWithFreshTokens() },
            async(Dispatchers.IO) { refreshManager.performActionWithFreshTokens() }
        ).awaitAll()

        // Then: All should succeed without race conditions
        assertEquals("All calls should complete", 5, results.size)
        results.forEach { token ->
            assertNotNull("Token should not be null", token)
            assertEquals("All tokens should match (no race)", "race_free_token", token)
        }

        // Verify only one refresh request
        assertEquals("Only one refresh request should be made", 1, mockWebServer.requestCount)
    }
}
