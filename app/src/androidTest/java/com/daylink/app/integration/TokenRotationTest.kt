package com.daylink.app.integration

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.daylink.app.auth.AuthState
import com.daylink.app.auth.oidc.OidcTokenRefreshManager
import com.daylink.app.auth.oidc.OidcTokenStorage
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * T066: Integration test for token rotation
 *
 * Verifies that refresh token rotation works correctly:
 * - Old refresh token is invalidated after use
 * - New refresh token is returned and stored
 * - Second use of old token fails with 401
 *
 * Test Coverage:
 * - Token rotation on refresh
 * - Old token invalidation
 * - Reuse detection
 */
@RunWith(AndroidJUnit4::class)
class TokenRotationTest {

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
    fun testTokenRotation_OldRefreshTokenInvalidatedAfterRefresh() = runBlocking {
        // Given: Expired access token
        val originalRefreshToken = "original_refresh_token"
        val expiredState = AuthState(
            accessToken = "expired_access_token",
            accessTokenExpiration = System.currentTimeMillis() - (60 * 60 * 1000), // Expired
            refreshToken = originalRefreshToken,
            refreshTokenExpiration = System.currentTimeMillis() + (90 * 24 * 60 * 60 * 1000),
            idToken = "id_token",
            userId = "user-123",
            userEmail = "test@example.com",
            userName = "Test User"
        )
        tokenStorage.saveAuthState(expiredState)

        // Mock refresh response with NEW refresh token (rotation)
        val newRefreshToken = "rotated_refresh_token"
        mockWebServer.enqueue(MockResponse()
            .setResponseCode(200)
            .setBody("""
                {
                    "access_token": "new_access_token",
                    "token_type": "Bearer",
                    "expires_in": 3600,
                    "refresh_token": "$newRefreshToken"
                }
            """.trimIndent())
            .setHeader("Content-Type", "application/json"))

        // When: Perform token refresh
        val accessToken = refreshManager.performActionWithFreshTokens()

        // Then: Should get new access token
        assertNotNull("Should get new access token", accessToken)

        // Verify NEW refresh token is stored (rotation completed)
        val refreshedState = tokenStorage.loadAuthState()
        assertNotNull("Refreshed state should be stored", refreshedState)
        assertEquals("Refresh token should be rotated", newRefreshToken, refreshedState?.refreshToken)
        assertNotEquals("Refresh token should be different", originalRefreshToken, refreshedState?.refreshToken)
    }

    @Test
    fun testTokenRotation_SecondUseOfOldTokenFails() = runBlocking {
        // Given: Expired access token with old refresh token
        val oldRefreshToken = "old_refresh_token"
        val expiredState = AuthState(
            accessToken = "expired_access_token",
            accessTokenExpiration = System.currentTimeMillis() - (60 * 60 * 1000),
            refreshToken = oldRefreshToken,
            refreshTokenExpiration = System.currentTimeMillis() + (90 * 24 * 60 * 60 * 1000),
            idToken = "id_token",
            userId = "user-123",
            userEmail = "test@example.com",
            userName = "Test User"
        )
        tokenStorage.saveAuthState(expiredState)

        // First refresh: Success with new token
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

        // When: First refresh (old token used)
        val firstAccessToken = refreshManager.performActionWithFreshTokens()
        assertNotNull("First refresh should succeed", firstAccessToken)

        // Manually restore old refresh token (simulating token reuse attack)
        val stateWithOldToken = AuthState(
            accessToken = "another_expired_token",
            accessTokenExpiration = System.currentTimeMillis() - (60 * 60 * 1000), // Force refresh
            refreshToken = oldRefreshToken, // OLD token
            refreshTokenExpiration = System.currentTimeMillis() + (90 * 24 * 60 * 60 * 1000),
            idToken = "id_token",
            userId = "user-123",
            userEmail = "test@example.com",
            userName = "Test User"
        )
        tokenStorage.saveAuthState(stateWithOldToken)

        // Second refresh attempt with OLD token: Should fail with 401
        mockWebServer.enqueue(MockResponse()
            .setResponseCode(401)
            .setBody("""{"error": "invalid_grant", "error_description": "Refresh token already used"}""")
            .setHeader("Content-Type", "application/json"))

        // When: Second refresh attempt (old token reused)
        val secondAccessToken = refreshManager.performActionWithFreshTokens()

        // Then: Should fail (return null)
        assertNull("Second refresh with old token should fail", secondAccessToken)
    }

    @Test
    fun testTokenRotation_NewTokenStored() = runBlocking {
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
        val newAccessToken = "refreshed_access_token"
        val newRefreshToken = "refreshed_refresh_token"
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

        // When: Perform token refresh
        refreshManager.performActionWithFreshTokens()

        // Then: Both new tokens should be stored
        val refreshedState = tokenStorage.loadAuthState()
        assertNotNull("Refreshed state should be stored", refreshedState)
        assertEquals("New access token should be stored", newAccessToken, refreshedState?.accessToken)
        assertEquals("New refresh token should be stored", newRefreshToken, refreshedState?.refreshToken)

        // Verify old tokens NOT stored
        assertNotEquals("Access token should be different", expiredState.accessToken, refreshedState?.accessToken)
        assertNotEquals("Refresh token should be different", expiredState.refreshToken, refreshedState?.refreshToken)
    }
}
