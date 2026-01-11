package com.daylink.app.auth.migration

import android.content.Context
import com.daylink.app.data.AppDatabase
import com.daylink.app.data.auth.AuthToken
import com.daylink.app.data.auth.SecureTokenStorage
import com.daylink.app.data.local.dao.MigrationStateDao
import com.daylink.app.data.local.entity.MigrationStateEntity
import io.mockk.*
import io.mockk.impl.annotations.MockK
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * WebViewToOidcMigrationTest - Unit tests for WebViewToOidcMigration coordinator
 *
 * Purpose: Tests migration logic for WebView-to-OIDC authentication transition.
 * Covers token detection, migration state transitions, legacy token cleanup, and delayed migration.
 *
 * Test Coverage:
 * - T050: WebView token detection
 * - T051: Migration state transitions
 * - T052: Legacy token cleanup
 *
 * Feature: 029-android-oidc-authentication (Phase 5 - User Story 3)
 * Reference: specs/029-android-oidc-authentication/spec.md
 */
@ExperimentalCoroutinesApi
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class WebViewToOidcMigrationTest {

    @MockK
    private lateinit var context: Context

    @MockK
    private lateinit var database: AppDatabase

    @MockK
    private lateinit var migrationStateDao: MigrationStateDao

    @MockK
    private lateinit var secureTokenStorage: SecureTokenStorage

    private lateinit var migration: WebViewToOidcMigration

    @Before
    fun setup() {
        MockKAnnotations.init(this, relaxed = true)

        // Mock AppDatabase.get() static method
        mockkObject(AppDatabase)
        every { AppDatabase.get(any()) } returns database
        every { database.migrationStateDao() } returns migrationStateDao

        // Mock SecureTokenStorage
        mockkConstructor(SecureTokenStorage::class)
        coEvery { anyConstructed<SecureTokenStorage>().hasToken() } returns false
        coEvery { anyConstructed<SecureTokenStorage>().getAuthToken() } returns null
        coJustRun { anyConstructed<SecureTokenStorage>().clearTokens() }

        migration = WebViewToOidcMigration(context)
    }

    @After
    fun tearDown() {
        unmockkAll()
    }

    // =============================
    // T050: WebView Token Detection
    // =============================

    @Test
    fun `checkForLegacyTokens returns true when tokens exist`() = runTest {
        // Given: Legacy WebView tokens exist
        coEvery { anyConstructed<SecureTokenStorage>().hasToken() } returns true

        // When: Checking for legacy tokens
        val hasTokens = migration.checkForLegacyTokens()

        // Then: Returns true
        assertTrue("Should detect legacy WebView tokens", hasTokens)
    }

    @Test
    fun `checkForLegacyTokens returns false when no tokens exist`() = runTest {
        // Given: No legacy tokens
        coEvery { anyConstructed<SecureTokenStorage>().hasToken() } returns false

        // When: Checking for legacy tokens
        val hasTokens = migration.checkForLegacyTokens()

        // Then: Returns false
        assertFalse("Should not detect tokens when none exist", hasTokens)
    }

    @Test
    fun `checkForLegacyTokens handles storage exceptions gracefully`() = runTest {
        // Given: SecureTokenStorage throws exception
        coEvery { anyConstructed<SecureTokenStorage>().hasToken() } throws RuntimeException("Storage error")

        // When: Checking for legacy tokens
        val hasTokens = migration.checkForLegacyTokens()

        // Then: Returns false (safe fallback)
        assertFalse("Should return false on storage exception", hasTokens)
    }

    // =============================
    // T051: Migration State Transitions
    // =============================

    @Test
    fun `checkForMigration shows message when migration not shown and tokens exist`() = runTest {
        // Given: First launch after upgrade, legacy tokens exist
        coEvery { migrationStateDao.getMigrationState() } returns null
        coEvery { anyConstructed<SecureTokenStorage>().hasToken() } returns true
        coEvery { anyConstructed<SecureTokenStorage>().getAuthToken() } returns createExpiredToken()
        coJustRun { migrationStateDao.insertMigrationState(any()) }

        // When: Checking for migration
        val decision = migration.checkForMigration()

        // Then: Should show migration message
        assertTrue("Should show migration message", decision is MigrationDecision.ShowMessage)
        coVerify { migrationStateDao.insertMigrationState(any()) }
    }

    @Test
    fun `checkForMigration skips when migration already shown`() = runTest {
        // Given: Migration message already shown
        val existingState = MigrationStateEntity(
            id = "webview_to_oidc",
            migrationShown = true,
            migrationCompletedAt = null,
            webviewTokenCleared = false,
            createdAt = System.currentTimeMillis()
        )
        coEvery { migrationStateDao.getMigrationState() } returns existingState

        // When: Checking for migration
        val decision = migration.checkForMigration()

        // Then: Should skip migration
        assertTrue("Should skip migration when already shown", decision is MigrationDecision.Skip)
        assertEquals("Migration already completed", (decision as MigrationDecision.Skip).reason)
    }

    @Test
    fun `checkForMigration skips when no legacy tokens found`() = runTest {
        // Given: Fresh install (no migration state, no legacy tokens)
        coEvery { migrationStateDao.getMigrationState() } returns null
        coEvery { anyConstructed<SecureTokenStorage>().hasToken() } returns false
        coJustRun { migrationStateDao.insertMigrationState(any()) }

        // When: Checking for migration
        val decision = migration.checkForMigration()

        // Then: Should skip migration
        assertTrue("Should skip migration when no tokens", decision is MigrationDecision.Skip)
        assertEquals("No legacy tokens found", (decision as MigrationDecision.Skip).reason)
    }

    @Test
    fun `checkForMigration delays when tokens are valid`() = runTest {
        // Given: Legacy tokens exist and are still valid
        coEvery { migrationStateDao.getMigrationState() } returns null
        coEvery { anyConstructed<SecureTokenStorage>().hasToken() } returns true
        coEvery { anyConstructed<SecureTokenStorage>().getAuthToken() } returns createValidToken()
        coJustRun { migrationStateDao.insertMigrationState(any()) }

        // When: Checking for migration
        val decision = migration.checkForMigration()

        // Then: Should delay migration
        assertTrue("Should delay migration when tokens valid", decision is MigrationDecision.Delay)
        assertEquals("Valid session detected", (decision as MigrationDecision.Delay).reason)
    }

    @Test
    fun `markMigrationShown updates state correctly`() = runTest {
        // Given: Migration state exists
        coJustRun { migrationStateDao.markMigrationShown() }

        // When: Marking migration as shown
        val success = migration.markMigrationShown()

        // Then: Returns true and updates state
        assertTrue("Should mark migration as shown successfully", success)
        coVerify { migrationStateDao.markMigrationShown() }
    }

    @Test
    fun `markMigrationCompleted updates state correctly`() = runTest {
        // Given: Migration state exists
        val timestamp = System.currentTimeMillis()
        coJustRun { migrationStateDao.markMigrationCompleted(timestamp) }

        // When: Marking migration as completed
        val success = migration.markMigrationCompleted(timestamp)

        // Then: Returns true and updates state
        assertTrue("Should mark migration as completed successfully", success)
        coVerify { migrationStateDao.markMigrationCompleted(timestamp) }
    }

    // =============================
    // T052: Legacy Token Cleanup
    // =============================

    @Test
    fun `clearLegacyTokens removes tokens and updates state`() = runTest {
        // Given: Legacy tokens exist
        val existingState = MigrationStateEntity(
            id = "webview_to_oidc",
            migrationShown = true,
            migrationCompletedAt = null,
            webviewTokenCleared = false,
            createdAt = System.currentTimeMillis()
        )
        coEvery { migrationStateDao.getMigrationState() } returns existingState
        coJustRun { anyConstructed<SecureTokenStorage>().clearTokens() }
        coJustRun { migrationStateDao.insertMigrationState(any()) }

        // When: Clearing legacy tokens
        val success = migration.clearLegacyTokens()

        // Then: Tokens cleared and state updated
        assertTrue("Should clear tokens successfully", success)
        coVerify { anyConstructed<SecureTokenStorage>().clearTokens() }
        coVerify {
            migrationStateDao.insertMigrationState(
                withArg { state ->
                    assertTrue("webviewTokenCleared should be true", state.webviewTokenCleared)
                }
            )
        }
    }

    @Test
    fun `clearLegacyTokens handles storage exceptions gracefully`() = runTest {
        // Given: SecureTokenStorage throws exception
        coEvery { anyConstructed<SecureTokenStorage>().clearTokens() } throws RuntimeException("Storage error")

        // When: Clearing legacy tokens
        val success = migration.clearLegacyTokens()

        // Then: Returns false (error handled)
        assertFalse("Should return false on storage exception", success)
    }

    @Test
    fun `clearLegacyTokens handles null migration state`() = runTest {
        // Given: No migration state exists
        coEvery { migrationStateDao.getMigrationState() } returns null
        coJustRun { anyConstructed<SecureTokenStorage>().clearTokens() }

        // When: Clearing legacy tokens
        val success = migration.clearLegacyTokens()

        // Then: Tokens cleared but state not updated (no state exists)
        assertTrue("Should clear tokens even without migration state", success)
        coVerify { anyConstructed<SecureTokenStorage>().clearTokens() }
        coVerify(exactly = 0) { migrationStateDao.insertMigrationState(any()) }
    }

    // =============================
    // Delayed Migration Logic
    // =============================

    @Test
    fun `shouldDelayMigration returns true for valid tokens`() = runTest {
        // Given: Valid access token (not expired, not near expiry)
        val validToken = createValidToken()
        coEvery { anyConstructed<SecureTokenStorage>().getAuthToken() } returns validToken

        // When: Checking if migration should be delayed
        val shouldDelay = migration.shouldDelayMigration()

        // Then: Returns true
        assertTrue("Should delay migration for valid tokens", shouldDelay)
    }

    @Test
    fun `shouldDelayMigration returns false for expired tokens`() = runTest {
        // Given: Expired access token
        val expiredToken = createExpiredToken()
        coEvery { anyConstructed<SecureTokenStorage>().getAuthToken() } returns expiredToken

        // When: Checking if migration should be delayed
        val shouldDelay = migration.shouldDelayMigration()

        // Then: Returns false
        assertFalse("Should not delay migration for expired tokens", shouldDelay)
    }

    @Test
    fun `shouldDelayMigration returns false for tokens needing refresh`() = runTest {
        // Given: Token near expiry (needs refresh within 5 minutes)
        val nearExpiryToken = createNearExpiryToken()
        coEvery { anyConstructed<SecureTokenStorage>().getAuthToken() } returns nearExpiryToken

        // When: Checking if migration should be delayed
        val shouldDelay = migration.shouldDelayMigration()

        // Then: Returns false
        assertFalse("Should not delay migration for tokens needing refresh", shouldDelay)
    }

    @Test
    fun `shouldDelayMigration returns false when no token exists`() = runTest {
        // Given: No token exists
        coEvery { anyConstructed<SecureTokenStorage>().getAuthToken() } returns null

        // When: Checking if migration should be delayed
        val shouldDelay = migration.shouldDelayMigration()

        // Then: Returns false
        assertFalse("Should not delay migration when no token exists", shouldDelay)
    }

    // =============================
    // Helper Methods
    // =============================

    /**
     * Create a valid token (expires in 30 minutes)
     */
    private fun createValidToken(): AuthToken {
        val now = System.currentTimeMillis()
        val expiresAt = now + (30 * 60 * 1000) // 30 minutes from now
        return AuthToken(
            accessToken = "valid_access_token",
            accessTokenExpiresAt = expiresAt,
            refreshToken = "valid_refresh_token",
            refreshTokenExpiresAt = now + (90 * 24 * 60 * 60 * 1000), // 90 days
            tokenType = "Bearer",
            rememberMe = false
        )
    }

    /**
     * Create an expired token (expired 5 minutes ago)
     */
    private fun createExpiredToken(): AuthToken {
        val now = System.currentTimeMillis()
        val expiresAt = now - (5 * 60 * 1000) // 5 minutes ago
        return AuthToken(
            accessToken = "expired_access_token",
            accessTokenExpiresAt = expiresAt,
            refreshToken = "expired_refresh_token",
            refreshTokenExpiresAt = now + (90 * 24 * 60 * 60 * 1000),
            tokenType = "Bearer",
            rememberMe = false
        )
    }

    /**
     * Create a token near expiry (expires in 3 minutes, needs refresh)
     */
    private fun createNearExpiryToken(): AuthToken {
        val now = System.currentTimeMillis()
        val expiresAt = now + (3 * 60 * 1000) // 3 minutes from now (within 5-min refresh buffer)
        return AuthToken(
            accessToken = "near_expiry_access_token",
            accessTokenExpiresAt = expiresAt,
            refreshToken = "near_expiry_refresh_token",
            refreshTokenExpiresAt = now + (90 * 24 * 60 * 60 * 1000),
            tokenType = "Bearer",
            rememberMe = false
        )
    }
}
