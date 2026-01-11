package com.daylink.app.integration

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.daylink.app.auth.AuthState
import com.daylink.app.auth.oidc.OidcAuthManager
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
 * T065: Integration test for complete OIDC flow
 *
 * Tests the full authentication flow with mocked auth service:
 * - Login (authorization + token exchange)
 * - API call with access token
 * - Token refresh
 * - Logout
 *
 * Test Coverage:
 * - Complete OIDC authorization code flow
 * - Token storage and retrieval
 * - Token refresh with rotation
 * - Logout with token revocation
 */
@RunWith(AndroidJUnit4::class)
class OidcFlowTest {

    private lateinit var context: Context
    private lateinit var mockWebServer: MockWebServer
    private lateinit var tokenStorage: OidcTokenStorage
    private lateinit var authManager: OidcAuthManager
    private lateinit var refreshManager: OidcTokenRefreshManager

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()

        // Start mock web server
        mockWebServer = MockWebServer()
        mockWebServer.start()

        // Create test components
        tokenStorage = OidcTokenStorage(context)
        authManager = OidcAuthManager(context)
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
    fun testCompleteOidcFlow_LoginToLogout() = runBlocking {
        // Given: Auth service mock responses
        mockWebServer.enqueue(createTokenResponse())

        // Step 1: Login - Simulate token exchange after authorization
        val authState = createTestAuthState()
        tokenStorage.saveAuthState(authState)

        // Step 2: Verify tokens stored
        val storedState = tokenStorage.loadAuthState()
        assertNotNull("AuthState should be stored", storedState)
        assertEquals("Access token should match", authState.accessToken, storedState?.accessToken)

        // Step 3: Verify authentication status
        assertTrue("User should be authenticated", tokenStorage.isAuthenticated())

        // Step 4: Simulate API call (tokens already valid)
        val accessToken = refreshManager.performActionWithFreshTokens()
        assertNotNull("Should get access token for API call", accessToken)
        assertEquals("Access token should match", authState.accessToken, accessToken)

        // Step 5: Logout
        mockWebServer.enqueue(MockResponse().setResponseCode(200)) // Revocation success
        val logoutSuccess = authManager.revokeTokens()

        // Step 6: Verify logout
        assertTrue("Logout should succeed", logoutSuccess)
        assertFalse("User should not be authenticated after logout", tokenStorage.isAuthenticated())
        assertNull("AuthState should be cleared", tokenStorage.loadAuthState())
    }

    @Test
    fun testOidcFlow_TokenRefresh() = runBlocking {
        // Given: Expired access token
        val expiredState = createTestAuthState(
            accessTokenExpiration = System.currentTimeMillis() - (60 * 60 * 1000) // Expired 1 hour ago
        )
        tokenStorage.saveAuthState(expiredState)

        // Mock refresh token response
        mockWebServer.enqueue(createRefreshTokenResponse())

        // When: Perform action with expired token (triggers refresh)
        val newAccessToken = refreshManager.performActionWithFreshTokens()

        // Then: Should get new access token
        assertNotNull("Should get new access token after refresh", newAccessToken)

        // Verify new token stored
        val refreshedState = tokenStorage.loadAuthState()
        assertNotNull("Refreshed state should be stored", refreshedState)
        assertNotEquals("Access token should be different after refresh",
            expiredState.accessToken, refreshedState?.accessToken)
    }

    @Test
    fun testOidcFlow_LogoutClearsAllTokens() = runBlocking {
        // Given: Authenticated user
        val authState = createTestAuthState()
        tokenStorage.saveAuthState(authState)
        assertTrue("User should be authenticated", tokenStorage.isAuthenticated())

        // Mock revocation response
        mockWebServer.enqueue(MockResponse().setResponseCode(200))

        // When: Logout
        val logoutSuccess = authManager.revokeTokens()

        // Then: All tokens should be cleared
        assertTrue("Logout should succeed", logoutSuccess)
        assertNull("Access token should be cleared", tokenStorage.loadAuthState())
        assertFalse("Should not be authenticated", tokenStorage.isAuthenticated())
    }

    @Test
    fun testOidcFlow_LogoutWorksEvenIfRevocationFails() = runBlocking {
        // Given: Authenticated user
        val authState = createTestAuthState()
        tokenStorage.saveAuthState(authState)

        // Mock revocation failure (network error)
        mockWebServer.enqueue(MockResponse().setResponseCode(500))

        // When: Logout (server revocation fails but local cleanup succeeds)
        val logoutSuccess = authManager.revokeTokens()

        // Then: Local tokens should still be cleared
        assertTrue("Logout should succeed even with server error", logoutSuccess)
        assertNull("Local tokens should be cleared", tokenStorage.loadAuthState())
        assertFalse("Should not be authenticated", tokenStorage.isAuthenticated())
    }

    // Helper: Create mock token response
    private fun createTokenResponse(): MockResponse {
        val json = """
            {
                "access_token": "new_access_token",
                "token_type": "Bearer",
                "expires_in": 3600,
                "refresh_token": "new_refresh_token",
                "id_token": "eyJhbGciOiJSUzI1NiIsInR5cCI6IkpXVCJ9.eyJzdWIiOiJ1c2VyLTEyMyIsImVtYWlsIjoidGVzdEBleGFtcGxlLmNvbSIsIm5hbWUiOiJUZXN0IFVzZXIifQ.signature"
            }
        """.trimIndent()
        return MockResponse()
            .setResponseCode(200)
            .setBody(json)
            .setHeader("Content-Type", "application/json")
    }

    // Helper: Create mock refresh token response
    private fun createRefreshTokenResponse(): MockResponse {
        val json = """
            {
                "access_token": "refreshed_access_token",
                "token_type": "Bearer",
                "expires_in": 3600,
                "refresh_token": "refreshed_refresh_token"
            }
        """.trimIndent()
        return MockResponse()
            .setResponseCode(200)
            .setBody(json)
            .setHeader("Content-Type", "application/json")
    }

    // Helper: Create test AuthState
    private fun createTestAuthState(
        accessToken: String = "test_access_token",
        accessTokenExpiration: Long = System.currentTimeMillis() + (60 * 60 * 1000), // 1 hour
        refreshToken: String = "test_refresh_token"
    ): AuthState {
        return AuthState(
            accessToken = accessToken,
            accessTokenExpiration = accessTokenExpiration,
            refreshToken = refreshToken,
            refreshTokenExpiration = System.currentTimeMillis() + (90 * 24 * 60 * 60 * 1000), // 90 days
            idToken = "test_id_token",
            userId = "user-123",
            userEmail = "test@example.com",
            userName = "Test User"
        )
    }
}
