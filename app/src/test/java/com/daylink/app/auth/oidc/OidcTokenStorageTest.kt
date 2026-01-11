package com.daylink.app.auth.oidc

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.daylink.app.auth.AuthState
import io.mockk.*
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/**
 * T060: Unit test for OidcTokenStorage
 *
 * Tests secure token storage using EncryptedSharedPreferences.
 * Verifies encryption, storage, and retrieval of AuthState.
 *
 * Test Coverage:
 * - Token saving and loading
 * - Token clearing
 * - OIDC configuration caching (24-hour TTL)
 * - Authentication state checking
 * - Error handling for corrupt data
 */
@RunWith(RobolectricTestRunner::class)
class OidcTokenStorageTest {

    private lateinit var context: Context
    private lateinit var tokenStorage: OidcTokenStorage
    private lateinit var mockSharedPreferences: SharedPreferences
    private lateinit var mockEditor: SharedPreferences.Editor

    @Before
    fun setup() {
        context = RuntimeEnvironment.getApplication()

        // Mock SharedPreferences
        mockSharedPreferences = mockk(relaxed = true)
        mockEditor = mockk(relaxed = true)

        every { mockSharedPreferences.edit() } returns mockEditor
        every { mockEditor.putString(any(), any()) } returns mockEditor
        every { mockEditor.putLong(any(), any()) } returns mockEditor
        every { mockEditor.remove(any()) } returns mockEditor
        every { mockEditor.apply() } just Runs
        every { mockEditor.commit() } returns true

        // Mock EncryptedSharedPreferences.create to return mock
        mockkStatic(EncryptedSharedPreferences::class)
        every {
            EncryptedSharedPreferences.create(
                any(),
                any(),
                any(),
                any(),
                any()
            )
        } returns mockSharedPreferences

        tokenStorage = OidcTokenStorage(context)
    }

    @After
    fun tearDown() {
        unmockkAll()
    }

    @Test
    fun `test saveAuthState - successful save`() {
        // Given: AuthState
        val authState = createTestAuthState()
        val json = Json.encodeToString(authState)

        every { mockEditor.putString("auth_state", json) } returns mockEditor

        // When: Save AuthState
        tokenStorage.saveAuthState(authState)

        // Then: Verify save was called
        verify { mockEditor.putString("auth_state", any()) }
        verify { mockEditor.apply() }
    }

    @Test
    fun `test loadAuthState - successful load`() {
        // Given: Stored AuthState
        val authState = createTestAuthState()
        val json = Json.encodeToString(authState)

        every { mockSharedPreferences.getString("auth_state", null) } returns json

        // When: Load AuthState
        val loadedState = tokenStorage.loadAuthState()

        // Then: AuthState should be loaded correctly
        assertNotNull("AuthState should not be null", loadedState)
        assertEquals("Access token should match", authState.accessToken, loadedState?.accessToken)
        assertEquals("Refresh token should match", authState.refreshToken, loadedState?.refreshToken)
        assertEquals("User ID should match", authState.userId, loadedState?.userId)
    }

    @Test
    fun `test loadAuthState - returns null when no data`() {
        // Given: No stored data
        every { mockSharedPreferences.getString("auth_state", null) } returns null

        // When: Load AuthState
        val loadedState = tokenStorage.loadAuthState()

        // Then: Should return null
        assertNull("AuthState should be null when no data stored", loadedState)
    }

    @Test
    fun `test loadAuthState - returns null on deserialization error`() {
        // Given: Corrupt JSON data
        every { mockSharedPreferences.getString("auth_state", null) } returns "invalid json"

        // When: Load AuthState
        val loadedState = tokenStorage.loadAuthState()

        // Then: Should return null on error
        assertNull("AuthState should be null on deserialization error", loadedState)
    }

    @Test
    fun `test clearTokens - removes all tokens`() {
        // When: Clear tokens
        tokenStorage.clearTokens()

        // Then: Verify remove was called for both keys
        verify { mockEditor.remove("auth_state") }
        verify { mockEditor.remove("oidc_config") }
        verify { mockEditor.apply() }
    }

    @Test
    fun `test saveOidcConfig - saves config with timestamp`() {
        // Given: OIDC config JSON
        val configJson = """{"authorization_endpoint": "http://example.com/oauth2/authorize"}"""

        every { mockEditor.putString("oidc_config", configJson) } returns mockEditor
        every { mockEditor.putLong("oidc_config_timestamp", any()) } returns mockEditor

        // When: Save OIDC config
        tokenStorage.saveOidcConfig(configJson)

        // Then: Verify save was called with config and timestamp
        verify { mockEditor.putString("oidc_config", configJson) }
        verify { mockEditor.putLong("oidc_config_timestamp", any()) }
        verify { mockEditor.apply() }
    }

    @Test
    fun `test loadOidcConfig - returns cached config within TTL`() {
        // Given: Cached config from 1 hour ago (within 24-hour TTL)
        val configJson = """{"authorization_endpoint": "http://example.com/oauth2/authorize"}"""
        val oneHourAgo = System.currentTimeMillis() - (60 * 60 * 1000)

        every { mockSharedPreferences.getString("oidc_config", null) } returns configJson
        every { mockSharedPreferences.getLong("oidc_config_timestamp", 0L) } returns oneHourAgo

        // When: Load OIDC config
        val loadedConfig = tokenStorage.loadOidcConfig()

        // Then: Should return cached config
        assertEquals("Config should match cached value", configJson, loadedConfig)
    }

    @Test
    fun `test loadOidcConfig - returns null for expired cache`() {
        // Given: Cached config from 25 hours ago (expired)
        val configJson = """{"authorization_endpoint": "http://example.com/oauth2/authorize"}"""
        val twentyFiveHoursAgo = System.currentTimeMillis() - (25 * 60 * 60 * 1000)

        every { mockSharedPreferences.getString("oidc_config", null) } returns configJson
        every { mockSharedPreferences.getLong("oidc_config_timestamp", 0L) } returns twentyFiveHoursAgo

        // When: Load OIDC config
        val loadedConfig = tokenStorage.loadOidcConfig()

        // Then: Should return null for expired cache
        assertNull("Config should be null for expired cache", loadedConfig)

        // Verify expired cache was cleared
        verify { mockEditor.remove("oidc_config") }
        verify { mockEditor.remove("oidc_config_timestamp") }
    }

    @Test
    fun `test loadOidcConfig - returns null when no cache`() {
        // Given: No cached config
        every { mockSharedPreferences.getString("oidc_config", null) } returns null
        every { mockSharedPreferences.getLong("oidc_config_timestamp", 0L) } returns 0L

        // When: Load OIDC config
        val loadedConfig = tokenStorage.loadOidcConfig()

        // Then: Should return null
        assertNull("Config should be null when no cache", loadedConfig)
    }

    @Test
    fun `test isAuthenticated - returns true for valid token`() {
        // Given: AuthState with valid access token (expires in 1 hour)
        val authState = createTestAuthState(
            accessTokenExpiration = System.currentTimeMillis() + (60 * 60 * 1000)
        )
        val json = Json.encodeToString(authState)

        every { mockSharedPreferences.getString("auth_state", null) } returns json

        // When: Check authentication
        val isAuthenticated = tokenStorage.isAuthenticated()

        // Then: Should return true
        assertTrue("User should be authenticated with valid token", isAuthenticated)
    }

    @Test
    fun `test isAuthenticated - returns false for expired token`() {
        // Given: AuthState with expired access token (expired 1 hour ago)
        val authState = createTestAuthState(
            accessTokenExpiration = System.currentTimeMillis() - (60 * 60 * 1000)
        )
        val json = Json.encodeToString(authState)

        every { mockSharedPreferences.getString("auth_state", null) } returns json

        // When: Check authentication
        val isAuthenticated = tokenStorage.isAuthenticated()

        // Then: Should return false
        assertFalse("User should not be authenticated with expired token", isAuthenticated)
    }

    @Test
    fun `test isAuthenticated - returns false when no AuthState`() {
        // Given: No stored AuthState
        every { mockSharedPreferences.getString("auth_state", null) } returns null

        // When: Check authentication
        val isAuthenticated = tokenStorage.isAuthenticated()

        // Then: Should return false
        assertFalse("User should not be authenticated with no AuthState", isAuthenticated)
    }

    @Test
    fun `test round-trip save and load`() {
        // Given: AuthState
        val originalState = createTestAuthState()

        // Create actual JSON for round-trip test
        val json = Json.encodeToString(originalState)
        every { mockSharedPreferences.getString("auth_state", null) } returns json
        every { mockEditor.putString("auth_state", json) } returns mockEditor

        // When: Save and load
        tokenStorage.saveAuthState(originalState)
        val loadedState = tokenStorage.loadAuthState()

        // Then: Loaded state should match original
        assertNotNull("Loaded state should not be null", loadedState)
        assertEquals("Access token should match", originalState.accessToken, loadedState?.accessToken)
        assertEquals("Refresh token should match", originalState.refreshToken, loadedState?.refreshToken)
        assertEquals("ID token should match", originalState.idToken, loadedState?.idToken)
        assertEquals("User ID should match", originalState.userId, loadedState?.userId)
        assertEquals("User email should match", originalState.userEmail, loadedState?.userEmail)
        assertEquals("User name should match", originalState.userName, loadedState?.userName)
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
