package com.daylink.app.auth

import org.junit.Assert.*
import org.junit.Test

/**
 * T061: Unit test for AuthState
 *
 * Tests token expiration checks and state transitions.
 *
 * Test Coverage:
 * - Access token expiration checks
 * - Refresh token expiration checks
 * - Remaining time calculations
 * - Token update operations
 * - Factory methods
 * - Debug string generation
 */
class AuthStateTest {

    @Test
    fun `test isAccessTokenExpired - token not expired`() {
        // Given: AuthState with valid access token (expires in 2 hours)
        val authState = createTestAuthState(
            accessTokenExpiration = System.currentTimeMillis() + (2 * 60 * 60 * 1000)
        )

        // When: Check expiration
        val isExpired = authState.isAccessTokenExpired()

        // Then: Should not be expired
        assertFalse("Access token should not be expired", isExpired)
    }

    @Test
    fun `test isAccessTokenExpired - token expired`() {
        // Given: AuthState with expired access token (expired 1 hour ago)
        val authState = createTestAuthState(
            accessTokenExpiration = System.currentTimeMillis() - (60 * 60 * 1000)
        )

        // When: Check expiration
        val isExpired = authState.isAccessTokenExpired()

        // Then: Should be expired
        assertTrue("Access token should be expired", isExpired)
    }

    @Test
    fun `test isAccessTokenExpired - token expires within buffer period`() {
        // Given: AuthState with token expiring in 30 seconds (within 60-second buffer)
        val authState = createTestAuthState(
            accessTokenExpiration = System.currentTimeMillis() + (30 * 1000)
        )

        // When: Check expiration with default 60-second buffer
        val isExpired = authState.isAccessTokenExpired(bufferSeconds = 60)

        // Then: Should be considered expired (within buffer)
        assertTrue("Access token should be expired within buffer period", isExpired)
    }

    @Test
    fun `test isAccessTokenExpired - custom buffer`() {
        // Given: AuthState with token expiring in 90 seconds
        val authState = createTestAuthState(
            accessTokenExpiration = System.currentTimeMillis() + (90 * 1000)
        )

        // When: Check expiration with 120-second buffer
        val isExpired = authState.isAccessTokenExpired(bufferSeconds = 120)

        // Then: Should be considered expired with larger buffer
        assertTrue("Access token should be expired with 120-second buffer", isExpired)
    }

    @Test
    fun `test isRefreshTokenExpired - token not expired`() {
        // Given: AuthState with valid refresh token (expires in 30 days)
        val authState = createTestAuthState(
            refreshTokenExpiration = System.currentTimeMillis() + (30 * 24 * 60 * 60 * 1000)
        )

        // When: Check expiration
        val isExpired = authState.isRefreshTokenExpired()

        // Then: Should not be expired
        assertFalse("Refresh token should not be expired", isExpired)
    }

    @Test
    fun `test isRefreshTokenExpired - token expired`() {
        // Given: AuthState with expired refresh token (expired 1 day ago)
        val authState = createTestAuthState(
            refreshTokenExpiration = System.currentTimeMillis() - (24 * 60 * 60 * 1000)
        )

        // When: Check expiration
        val isExpired = authState.isRefreshTokenExpired()

        // Then: Should be expired
        assertTrue("Refresh token should be expired", isExpired)
    }

    @Test
    fun `test getAccessTokenRemainingTime - positive remaining time`() {
        // Given: AuthState with token expiring in 1 hour
        val oneHourMs = 60 * 60 * 1000L
        val authState = createTestAuthState(
            accessTokenExpiration = System.currentTimeMillis() + oneHourMs
        )

        // When: Get remaining time
        val remainingTime = authState.getAccessTokenRemainingTime()

        // Then: Should have approximately 1 hour remaining (allow 1-second tolerance)
        assertTrue("Remaining time should be approximately 1 hour",
            remainingTime >= oneHourMs - 1000 && remainingTime <= oneHourMs + 1000)
    }

    @Test
    fun `test getAccessTokenRemainingTime - expired token returns zero`() {
        // Given: AuthState with expired token
        val authState = createTestAuthState(
            accessTokenExpiration = System.currentTimeMillis() - (60 * 60 * 1000)
        )

        // When: Get remaining time
        val remainingTime = authState.getAccessTokenRemainingTime()

        // Then: Should return 0
        assertEquals("Expired token should have 0 remaining time", 0L, remainingTime)
    }

    @Test
    fun `test getRefreshTokenRemainingTime - positive remaining time`() {
        // Given: AuthState with refresh token expiring in 30 days
        val thirtyDaysMs = 30 * 24 * 60 * 60 * 1000L
        val authState = createTestAuthState(
            refreshTokenExpiration = System.currentTimeMillis() + thirtyDaysMs
        )

        // When: Get remaining time
        val remainingTime = authState.getRefreshTokenRemainingTime()

        // Then: Should have approximately 30 days remaining (allow 1-second tolerance)
        assertTrue("Remaining time should be approximately 30 days",
            remainingTime >= thirtyDaysMs - 1000 && remainingTime <= thirtyDaysMs + 1000)
    }

    @Test
    fun `test withUpdatedTokens - updates access token`() {
        // Given: Original AuthState
        val originalState = createTestAuthState()
        val newAccessToken = "new_access_token"
        val newExpiration = System.currentTimeMillis() + (2 * 60 * 60 * 1000)

        // When: Update tokens
        val updatedState = originalState.withUpdatedTokens(
            newAccessToken = newAccessToken,
            newAccessTokenExpiration = newExpiration
        )

        // Then: Access token should be updated
        assertEquals("Access token should be updated", newAccessToken, updatedState.accessToken)
        assertEquals("Access token expiration should be updated", newExpiration, updatedState.accessTokenExpiration)

        // Other tokens should remain unchanged
        assertEquals("Refresh token should remain unchanged", originalState.refreshToken, updatedState.refreshToken)
        assertEquals("ID token should remain unchanged", originalState.idToken, updatedState.idToken)
        assertEquals("User ID should remain unchanged", originalState.userId, updatedState.userId)
    }

    @Test
    fun `test withUpdatedTokens - updates refresh token`() {
        // Given: Original AuthState
        val originalState = createTestAuthState()
        val newAccessToken = "new_access_token"
        val newExpiration = System.currentTimeMillis() + (2 * 60 * 60 * 1000)
        val newRefreshToken = "new_refresh_token"

        // When: Update tokens including refresh token
        val updatedState = originalState.withUpdatedTokens(
            newAccessToken = newAccessToken,
            newAccessTokenExpiration = newExpiration,
            newRefreshToken = newRefreshToken
        )

        // Then: Both tokens should be updated
        assertEquals("Access token should be updated", newAccessToken, updatedState.accessToken)
        assertEquals("Refresh token should be updated", newRefreshToken, updatedState.refreshToken)
    }

    @Test
    fun `test calculateExpiration - correct calculation`() {
        // Given: Current time and expires_in value
        val startTime = System.currentTimeMillis()
        val expiresIn = 3600L // 1 hour in seconds

        // When: Calculate expiration
        val expiration = AuthState.calculateExpiration(expiresIn)

        // Then: Expiration should be approximately current time + 1 hour
        val expectedExpiration = startTime + (expiresIn * 1000)
        assertTrue("Expiration should be approximately 1 hour from now",
            expiration >= expectedExpiration - 1000 && expiration <= expectedExpiration + 1000)
    }

    @Test
    fun `test fromTokenResponse - creates AuthState correctly`() {
        // Given: Token response data
        val accessToken = "test_access_token"
        val expiresIn = 3600L
        val refreshToken = "test_refresh_token"
        val idToken = "test_id_token"
        val userId = "user-123"
        val userEmail = "test@example.com"
        val userName = "Test User"

        // When: Create AuthState from token response
        val authState = AuthState.fromTokenResponse(
            accessToken = accessToken,
            expiresIn = expiresIn,
            refreshToken = refreshToken,
            idToken = idToken,
            userId = userId,
            userEmail = userEmail,
            userName = userName
        )

        // Then: AuthState should be created correctly
        assertEquals("Access token should match", accessToken, authState.accessToken)
        assertEquals("Refresh token should match", refreshToken, authState.refreshToken)
        assertEquals("ID token should match", idToken, authState.idToken)
        assertEquals("User ID should match", userId, authState.userId)
        assertEquals("User email should match", userEmail, authState.userEmail)
        assertEquals("User name should match", userName, authState.userName)

        // Check expiration calculations
        assertTrue("Access token should not be expired", !authState.isAccessTokenExpired())
        assertTrue("Refresh token should not be expired", !authState.isRefreshTokenExpired())
    }

    @Test
    fun `test toDebugString - excludes sensitive data`() {
        // Given: AuthState
        val authState = createTestAuthState()

        // When: Generate debug string
        val debugString = authState.toDebugString()

        // Then: Should contain user info but not token values
        assertTrue("Debug string should contain user ID", debugString.contains(authState.userId))
        assertTrue("Debug string should contain user email", debugString.contains(authState.userEmail))
        assertTrue("Debug string should contain user name", debugString.contains(authState.userName))

        // Should NOT contain actual token values
        assertFalse("Debug string should not contain access token", debugString.contains(authState.accessToken))
        assertFalse("Debug string should not contain refresh token", debugString.contains(authState.refreshToken))
        assertFalse("Debug string should not contain ID token", debugString.contains(authState.idToken))
    }

    @Test
    fun `test data class copy functionality`() {
        // Given: AuthState
        val originalState = createTestAuthState()

        // When: Copy with modified field
        val copiedState = originalState.copy(accessToken = "modified_token")

        // Then: Only specified field should be modified
        assertEquals("Access token should be modified", "modified_token", copiedState.accessToken)
        assertEquals("Refresh token should remain unchanged", originalState.refreshToken, copiedState.refreshToken)
        assertEquals("User ID should remain unchanged", originalState.userId, copiedState.userId)
    }

    @Test
    fun `test equality - identical states are equal`() {
        // Given: Two identical AuthState instances
        val state1 = createTestAuthState()
        val state2 = createTestAuthState()

        // Then: Should be equal
        assertEquals("Identical states should be equal", state1, state2)
    }

    @Test
    fun `test equality - different access tokens are not equal`() {
        // Given: Two AuthState instances with different access tokens
        val state1 = createTestAuthState(accessToken = "token1")
        val state2 = createTestAuthState(accessToken = "token2")

        // Then: Should not be equal
        assertNotEquals("Different access tokens should not be equal", state1, state2)
    }

    // Helper: Create test AuthState
    private fun createTestAuthState(
        accessToken: String = "test_access_token",
        accessTokenExpiration: Long = System.currentTimeMillis() + (60 * 60 * 1000), // 1 hour
        refreshToken: String = "test_refresh_token",
        refreshTokenExpiration: Long = System.currentTimeMillis() + (90 * 24 * 60 * 60 * 1000), // 90 days
        idToken: String = "test_id_token",
        userId: String = "user-123",
        userEmail: String = "test@example.com",
        userName: String = "Test User"
    ): AuthState {
        return AuthState(
            accessToken = accessToken,
            accessTokenExpiration = accessTokenExpiration,
            refreshToken = refreshToken,
            refreshTokenExpiration = refreshTokenExpiration,
            idToken = idToken,
            userId = userId,
            userEmail = userEmail,
            userName = userName
        )
    }
}
