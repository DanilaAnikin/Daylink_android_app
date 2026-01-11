package com.daylink.app.ui

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.daylink.app.auth.AuthState
import com.daylink.app.auth.oidc.OidcAuthManager
import com.daylink.app.auth.oidc.OidcTokenStorage
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * T069: UI test for logout
 *
 * Tests the logout flow and verification that login screen shows on app restart.
 *
 * Test Coverage:
 * - Login and store tokens
 * - Perform logout
 * - Verify tokens cleared
 * - Verify login screen shows after restart (authentication required)
 */
@RunWith(AndroidJUnit4::class)
class LogoutTest {

    private lateinit var context: Context
    private lateinit var tokenStorage: OidcTokenStorage
    private lateinit var authManager: OidcAuthManager

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        tokenStorage = OidcTokenStorage(context)
        authManager = OidcAuthManager(context)

        // Clear any existing tokens
        tokenStorage.clearTokens()
    }

    @After
    fun tearDown() {
        tokenStorage.clearTokens()
    }

    @Test
    fun testLogout_ClearsAllTokens() = runBlocking {
        // Given: User is logged in with tokens
        val authState = createTestAuthState()
        tokenStorage.saveAuthState(authState)
        assertTrue("User should be authenticated before logout", tokenStorage.isAuthenticated())

        // When: User logs out
        val logoutSuccess = authManager.revokeTokens()

        // Then: Logout should succeed
        assertTrue("Logout should succeed", logoutSuccess)

        // Verify all tokens cleared
        assertNull("AuthState should be cleared", tokenStorage.loadAuthState())
        assertFalse("User should not be authenticated", tokenStorage.isAuthenticated())
    }

    @Test
    fun testLogout_RequiresLoginOnAppRestart() = runBlocking {
        // Given: User logs in
        val authState = createTestAuthState()
        tokenStorage.saveAuthState(authState)
        assertTrue("User should be authenticated", tokenStorage.isAuthenticated())

        // When: User logs out
        authManager.revokeTokens()

        // Then: Should require login (no tokens)
        assertNull("Should have no tokens after logout", tokenStorage.loadAuthState())

        // Simulate app restart (check if still logged out)
        val isAuthenticatedAfterRestart = tokenStorage.isAuthenticated()
        assertFalse("User should not be authenticated after restart", isAuthenticatedAfterRestart)

        // Verify login screen would be shown (no auth state)
        val authStateAfterRestart = tokenStorage.loadAuthState()
        assertNull("Should have no auth state after restart", authStateAfterRestart)
    }

    @Test
    fun testLogout_ClearsAccessToken() = runBlocking {
        // Given: User with access token
        val authState = createTestAuthState()
        tokenStorage.saveAuthState(authState)

        val accessTokenBefore = tokenStorage.loadAuthState()?.accessToken
        assertNotNull("Access token should exist before logout", accessTokenBefore)

        // When: Logout
        authManager.revokeTokens()

        // Then: Access token should be cleared
        val accessTokenAfter = tokenStorage.loadAuthState()?.accessToken
        assertNull("Access token should be null after logout", accessTokenAfter)
    }

    @Test
    fun testLogout_ClearsRefreshToken() = runBlocking {
        // Given: User with refresh token
        val authState = createTestAuthState()
        tokenStorage.saveAuthState(authState)

        val refreshTokenBefore = tokenStorage.loadAuthState()?.refreshToken
        assertNotNull("Refresh token should exist before logout", refreshTokenBefore)

        // When: Logout
        authManager.revokeTokens()

        // Then: Refresh token should be cleared
        val refreshTokenAfter = tokenStorage.loadAuthState()?.refreshToken
        assertNull("Refresh token should be null after logout", refreshTokenAfter)
    }

    @Test
    fun testLogout_ClearsUserInfo() = runBlocking {
        // Given: User with auth state including user info
        val authState = createTestAuthState()
        tokenStorage.saveAuthState(authState)

        val userIdBefore = tokenStorage.loadAuthState()?.userId
        assertNotNull("User ID should exist before logout", userIdBefore)

        // When: Logout
        authManager.revokeTokens()

        // Then: User info should be cleared
        val authStateAfter = tokenStorage.loadAuthState()
        assertNull("Auth state should be null after logout", authStateAfter)
    }

    @Test
    fun testLogout_PreventsAutoLogin() = runBlocking {
        // Given: User logged in
        val authState = createTestAuthState()
        tokenStorage.saveAuthState(authState)

        // When: Logout
        authManager.revokeTokens()

        // Then: App should NOT auto-login on next startup
        assertFalse("Should not be authenticated for auto-login", tokenStorage.isAuthenticated())

        // Verify no tokens available for auto-login
        val storedState = tokenStorage.loadAuthState()
        assertNull("Should have no stored auth state for auto-login", storedState)
    }

    @Test
    fun testMultipleLogouts_DoNotCauseErrors() = runBlocking {
        // Given: User logged in
        val authState = createTestAuthState()
        tokenStorage.saveAuthState(authState)

        // When: Logout multiple times
        val firstLogout = authManager.revokeTokens()
        val secondLogout = authManager.revokeTokens()
        val thirdLogout = authManager.revokeTokens()

        // Then: All should succeed (idempotent)
        assertTrue("First logout should succeed", firstLogout)
        assertTrue("Second logout should succeed (no-op)", secondLogout)
        assertTrue("Third logout should succeed (no-op)", thirdLogout)

        // Verify still logged out
        assertFalse("Should not be authenticated", tokenStorage.isAuthenticated())
    }

    // Helper: Create test AuthState
    private fun createTestAuthState(): AuthState {
        return AuthState(
            accessToken = "test_access_token",
            accessTokenExpiration = System.currentTimeMillis() + (60 * 60 * 1000), // 1 hour
            refreshToken = "test_refresh_token",
            refreshTokenExpiration = System.currentTimeMillis() + (90 * 24 * 60 * 60 * 1000), // 90 days
            idToken = "test_id_token",
            userId = "user-123",
            userEmail = "test@example.com",
            userName = "Test User"
        )
    }
}
