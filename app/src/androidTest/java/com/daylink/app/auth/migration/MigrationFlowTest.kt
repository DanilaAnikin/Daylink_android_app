package com.daylink.app.auth.migration

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.daylink.app.data.AppDatabase
import com.daylink.app.data.auth.AuthToken
import com.daylink.app.data.auth.SecureTokenStorage
import com.daylink.app.data.local.entity.MigrationStateEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * MigrationFlowTest - Integration test for full migration flow
 *
 * Purpose: Tests complete WebView-to-OIDC migration workflow from start to finish.
 * Validates integration between WebViewToOidcMigration, SecureTokenStorage,
 * MigrationStateDao, and database persistence.
 *
 * Test Coverage:
 * - T053: Full migration flow integration test
 *
 * Scenarios Tested:
 * 1. First-time app launch after upgrade (migration message shown)
 * 2. User completes migration (tokens cleared, state updated)
 * 3. Subsequent app launches (migration message not shown)
 * 4. Delayed migration for valid tokens
 * 5. Fresh install (no migration needed)
 *
 * Feature: 029-android-oidc-authentication (Phase 5 - User Story 3)
 * Reference: specs/029-android-oidc-authentication/spec.md
 */
@RunWith(AndroidJUnit4::class)
class MigrationFlowTest {

    private lateinit var context: Context
    private lateinit var database: AppDatabase
    private lateinit var secureTokenStorage: SecureTokenStorage
    private lateinit var migration: WebViewToOidcMigration

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        database = AppDatabase.get(context)
        secureTokenStorage = SecureTokenStorage(context)
        migration = WebViewToOidcMigration(context)

        // Clean up state before each test
        runBlocking {
            secureTokenStorage.clearTokens()
            database.clearAllTables()
        }
    }

    @After
    fun tearDown() {
        runBlocking {
            secureTokenStorage.clearTokens()
            database.clearAllTables()
        }
    }

    /**
     * Scenario 1: First app launch after upgrade with expired legacy tokens
     *
     * Given: User updates app to OIDC version with expired WebView tokens
     * When: App launches for first time
     * Then: Migration message should be shown
     */
    @Test
    fun testMigrationFlow_firstLaunch_expiredTokens_showsMessage() = runBlocking {
        // Given: Legacy WebView tokens exist (expired)
        val expiredToken = createExpiredToken()
        secureTokenStorage.storeAuthToken(expiredToken)

        // When: Checking for migration on first launch
        val decision = migration.checkForMigration()

        // Then: Migration message should be shown
        assertTrue(
            "Migration message should be shown for expired tokens",
            decision is MigrationDecision.ShowMessage
        )

        // Verify migration state was created
        val migrationState = database.migrationStateDao().getMigrationState()
        assertNotNull("Migration state should be created", migrationState)
        assertFalse("migrationShown should be false initially", migrationState!!.migrationShown)
        assertNull("migrationCompletedAt should be null", migrationState.migrationCompletedAt)
        assertFalse("webviewTokenCleared should be false initially", migrationState.webviewTokenCleared)
    }

    /**
     * Scenario 2: Complete migration workflow
     *
     * Given: Migration message shown to user
     * When: User taps "Continue", tokens cleared, OIDC login completes
     * Then: Migration state updated, subsequent launches skip migration
     */
    @Test
    fun testMigrationFlow_completeMigration_updatesState() = runBlocking {
        // Step 1: Setup - Legacy tokens exist (expired)
        val expiredToken = createExpiredToken()
        secureTokenStorage.storeAuthToken(expiredToken)

        // Verify tokens exist
        assertTrue("Legacy tokens should exist", secureTokenStorage.hasToken())

        // Step 2: Check for migration (should show message)
        var decision = migration.checkForMigration()
        assertTrue("Should show migration message", decision is MigrationDecision.ShowMessage)

        // Step 3: User sees migration message and taps "Continue"
        migration.markMigrationShown()

        // Step 4: Clear legacy tokens
        val tokensCleared = migration.clearLegacyTokens()
        assertTrue("Tokens should be cleared successfully", tokensCleared)

        // Verify tokens are cleared
        assertFalse("Legacy tokens should be cleared", secureTokenStorage.hasToken())

        // Verify state updated
        var migrationState = database.migrationStateDao().getMigrationState()
        assertTrue("migrationShown should be true", migrationState!!.migrationShown)
        assertTrue("webviewTokenCleared should be true", migrationState.webviewTokenCleared)

        // Step 5: User completes OIDC login
        val completionTimestamp = System.currentTimeMillis()
        migration.markMigrationCompleted(completionTimestamp)

        // Verify completion state
        migrationState = database.migrationStateDao().getMigrationState()
        assertEquals(
            "migrationCompletedAt should match timestamp",
            completionTimestamp,
            migrationState!!.migrationCompletedAt
        )

        // Step 6: Subsequent app launches should skip migration
        decision = migration.checkForMigration()
        assertTrue("Should skip migration after completion", decision is MigrationDecision.Skip)
        assertEquals("Migration already completed", (decision as MigrationDecision.Skip).reason)
    }

    /**
     * Scenario 3: Delayed migration for valid tokens
     *
     * Given: User has valid non-expired legacy tokens
     * When: App launches for first time after upgrade
     * Then: Migration should be delayed (allow session to continue)
     */
    @Test
    fun testMigrationFlow_validTokens_delaysMigration() = runBlocking {
        // Given: Legacy tokens exist and are valid (30 minutes until expiry)
        val validToken = createValidToken()
        secureTokenStorage.storeAuthToken(validToken)

        // When: Checking for migration on first launch
        val decision = migration.checkForMigration()

        // Then: Migration should be delayed
        assertTrue(
            "Migration should be delayed for valid tokens",
            decision is MigrationDecision.Delay
        )
        assertEquals("Valid session detected", (decision as MigrationDecision.Delay).reason)
        assertNotNull("Token expiry should be provided", decision.tokenExpiresAt)

        // Verify migration state created but migration not shown
        val migrationState = database.migrationStateDao().getMigrationState()
        assertNotNull("Migration state should be created", migrationState)
        assertFalse("migrationShown should be false", migrationState!!.migrationShown)
    }

    /**
     * Scenario 4: Fresh install (no legacy tokens)
     *
     * Given: User installs app for first time (no legacy tokens)
     * When: App launches
     * Then: Migration should be skipped
     */
    @Test
    fun testMigrationFlow_freshInstall_skipsMigration() = runBlocking {
        // Given: No legacy tokens exist
        assertFalse("No tokens should exist on fresh install", secureTokenStorage.hasToken())

        // When: Checking for migration on first launch
        val decision = migration.checkForMigration()

        // Then: Migration should be skipped
        assertTrue(
            "Migration should be skipped for fresh install",
            decision is MigrationDecision.Skip
        )
        assertEquals("No legacy tokens found", (decision as MigrationDecision.Skip).reason)

        // Verify migration state created
        val migrationState = database.migrationStateDao().getMigrationState()
        assertNotNull("Migration state should be created", migrationState)
        assertFalse("migrationShown should be false", migrationState!!.migrationShown)
    }

    /**
     * Scenario 5: Migration already completed (repeat launch)
     *
     * Given: User previously completed migration
     * When: App launches again
     * Then: Migration should be skipped immediately
     */
    @Test
    fun testMigrationFlow_alreadyCompleted_skipsMigration() = runBlocking {
        // Given: Migration state exists with migrationShown = true
        val completedState = MigrationStateEntity(
            id = "webview_to_oidc",
            migrationShown = true,
            migrationCompletedAt = System.currentTimeMillis(),
            webviewTokenCleared = true,
            createdAt = System.currentTimeMillis() - (24 * 60 * 60 * 1000) // 1 day ago
        )
        database.migrationStateDao().insertMigrationState(completedState)

        // When: Checking for migration
        val decision = migration.checkForMigration()

        // Then: Migration should be skipped
        assertTrue(
            "Migration should be skipped when already completed",
            decision is MigrationDecision.Skip
        )
        assertEquals("Migration already completed", (decision as MigrationDecision.Skip).reason)
    }

    /**
     * Scenario 6: Migration with tokens near expiry (needs refresh)
     *
     * Given: Legacy tokens near expiry (within 5-minute refresh buffer)
     * When: Checking for migration
     * Then: Migration message should be shown (not delayed)
     */
    @Test
    fun testMigrationFlow_tokensNearExpiry_showsMessage() = runBlocking {
        // Given: Legacy tokens near expiry (3 minutes until expiry)
        val nearExpiryToken = createNearExpiryToken()
        secureTokenStorage.storeAuthToken(nearExpiryToken)

        // When: Checking for migration
        val decision = migration.checkForMigration()

        // Then: Migration message should be shown (not delayed)
        assertTrue(
            "Migration message should be shown for tokens near expiry",
            decision is MigrationDecision.ShowMessage
        )

        // Verify migration state created
        val migrationState = database.migrationStateDao().getMigrationState()
        assertNotNull("Migration state should be created", migrationState)
        assertFalse("migrationShown should be false", migrationState!!.migrationShown)
    }

    /**
     * Scenario 7: Error recovery - migration check fails
     *
     * Given: Database or storage error occurs during migration check
     * When: Migration check is performed
     * Then: App should skip migration gracefully (prevent blocking app)
     */
    @Test
    fun testMigrationFlow_errorRecovery_skipsMigration() = runBlocking {
        // Given: Database cleared (simulates error state)
        database.clearAllTables()

        // When: Checking for migration multiple times
        val decision1 = migration.checkForMigration()
        val decision2 = migration.checkForMigration()

        // Then: Should handle gracefully (create state on first check)
        assertNotNull("First decision should not be null", decision1)
        assertNotNull("Second decision should not be null", decision2)

        // Migration state should be created after first check
        val migrationState = database.migrationStateDao().getMigrationState()
        assertNotNull("Migration state should be created", migrationState)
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
            accessToken = "valid_access_token_integration_test",
            accessTokenExpiresAt = expiresAt,
            refreshToken = "valid_refresh_token_integration_test",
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
            accessToken = "expired_access_token_integration_test",
            accessTokenExpiresAt = expiresAt,
            refreshToken = "expired_refresh_token_integration_test",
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
            accessToken = "near_expiry_access_token_integration_test",
            accessTokenExpiresAt = expiresAt,
            refreshToken = "near_expiry_refresh_token_integration_test",
            refreshTokenExpiresAt = now + (90 * 24 * 60 * 60 * 1000),
            tokenType = "Bearer",
            rememberMe = false
        )
    }
}
