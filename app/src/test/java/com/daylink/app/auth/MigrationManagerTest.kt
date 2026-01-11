package com.daylink.app.auth

import android.content.Context
import com.daylink.app.auth.oidc.OidcTokenStorage
import com.daylink.app.data.AppDatabase
import com.daylink.app.data.auth.SecureTokenStorage
import com.daylink.app.data.local.dao.MigrationStateDao
import com.daylink.app.data.local.entity.MigrationStateEntity
import io.mockk.*
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/**
 * T064: Unit test for MigrationManager
 *
 * Tests legacy token detection and clearing during migration from WebView to OIDC authentication.
 *
 * Test Coverage:
 * - Legacy token detection
 * - Legacy token clearing
 * - Migration state tracking
 * - Migration message handling
 * - Handle migration flow
 */
@RunWith(RobolectricTestRunner::class)
class MigrationManagerTest {

    private lateinit var context: Context
    private lateinit var mockLegacyStorage: SecureTokenStorage
    private lateinit var mockOidcStorage: OidcTokenStorage
    private lateinit var mockDatabase: AppDatabase
    private lateinit var mockMigrationDao: MigrationStateDao
    private lateinit var migrationManager: MigrationManager

    @Before
    fun setup() {
        context = RuntimeEnvironment.getApplication()

        // Mock dependencies
        mockLegacyStorage = mockk(relaxed = true)
        mockOidcStorage = mockk(relaxed = true)
        mockDatabase = mockk(relaxed = true)
        mockMigrationDao = mockk(relaxed = true)

        // Mock AppDatabase.get()
        mockkStatic(AppDatabase::class)
        every { AppDatabase.get(any()) } returns mockDatabase
        every { mockDatabase.migrationStateDao() } returns mockMigrationDao

        // Create migration manager
        migrationManager = MigrationManager(
            context = context,
            legacyStorage = mockLegacyStorage,
            oidcStorage = mockOidcStorage
        )
    }

    @After
    fun tearDown() {
        unmockkAll()
    }

    @Test
    fun `test hasLegacyTokens - returns true when legacy tokens exist`() = runBlocking {
        // Given: Legacy tokens exist
        every { mockLegacyStorage.hasToken() } returns true

        // When: Check for legacy tokens
        val hasTokens = migrationManager.hasLegacyTokens()

        // Then: Should return true
        assertTrue("Should detect legacy tokens", hasTokens)
        verify { mockLegacyStorage.hasToken() }
    }

    @Test
    fun `test hasLegacyTokens - returns false when no legacy tokens`() = runBlocking {
        // Given: No legacy tokens
        every { mockLegacyStorage.hasToken() } returns false

        // When: Check for legacy tokens
        val hasTokens = migrationManager.hasLegacyTokens()

        // Then: Should return false
        assertFalse("Should not detect legacy tokens", hasTokens)
    }

    @Test
    fun `test hasLegacyTokens - returns false on exception`() = runBlocking {
        // Given: Exception when checking legacy tokens
        every { mockLegacyStorage.hasToken() } throws IllegalStateException("Storage error")

        // When: Check for legacy tokens
        val hasTokens = migrationManager.hasLegacyTokens()

        // Then: Should return false (safe default)
        assertFalse("Should return false on exception", hasTokens)
    }

    @Test
    fun `test clearLegacyTokens - successfully clears tokens`() = runBlocking {
        // Given: Legacy storage ready
        every { mockLegacyStorage.clearTokens() } just Runs

        // When: Clear legacy tokens
        val success = migrationManager.clearLegacyTokens()

        // Then: Should succeed
        assertTrue("Should successfully clear legacy tokens", success)
        verify { mockLegacyStorage.clearTokens() }
    }

    @Test
    fun `test clearLegacyTokens - returns false on exception`() = runBlocking {
        // Given: Exception when clearing tokens
        every { mockLegacyStorage.clearTokens() } throws IllegalStateException("Storage error")

        // When: Clear legacy tokens
        val success = migrationManager.clearLegacyTokens()

        // Then: Should return false (non-blocking failure)
        assertFalse("Should return false on exception", success)
    }

    @Test
    fun `test isMigrationCompleted - returns true when migration completed`() = runBlocking {
        // Given: Migration state with completion timestamp
        val migrationState = MigrationStateEntity(
            id = "webview_to_oidc",
            migrationShown = true,
            migrationCompletedAt = System.currentTimeMillis(),
            webviewTokenCleared = true
        )
        coEvery { mockMigrationDao.getMigrationState() } returns migrationState

        // When: Check if migration completed
        val completed = migrationManager.isMigrationCompleted()

        // Then: Should return true
        assertTrue("Migration should be completed", completed)
    }

    @Test
    fun `test isMigrationCompleted - returns false when not completed`() = runBlocking {
        // Given: Migration state without completion timestamp
        val migrationState = MigrationStateEntity(
            id = "webview_to_oidc",
            migrationShown = true,
            migrationCompletedAt = null,
            webviewTokenCleared = false
        )
        coEvery { mockMigrationDao.getMigrationState() } returns migrationState

        // When: Check if migration completed
        val completed = migrationManager.isMigrationCompleted()

        // Then: Should return false
        assertFalse("Migration should not be completed", completed)
    }

    @Test
    fun `test isMigrationCompleted - returns false when no migration state`() = runBlocking {
        // Given: No migration state in database
        coEvery { mockMigrationDao.getMigrationState() } returns null

        // When: Check if migration completed
        val completed = migrationManager.isMigrationCompleted()

        // Then: Should return false
        assertFalse("Should return false when no migration state", completed)
    }

    @Test
    fun `test isMigrationMessageShown - returns true when shown`() = runBlocking {
        // Given: Migration state with message shown
        val migrationState = MigrationStateEntity(
            id = "webview_to_oidc",
            migrationShown = true,
            migrationCompletedAt = null,
            webviewTokenCleared = false
        )
        coEvery { mockMigrationDao.getMigrationState() } returns migrationState

        // When: Check if message shown
        val shown = migrationManager.isMigrationMessageShown()

        // Then: Should return true
        assertTrue("Message should be shown", shown)
    }

    @Test
    fun `test isMigrationMessageShown - returns false when not shown`() = runBlocking {
        // Given: Migration state with message not shown
        val migrationState = MigrationStateEntity(
            id = "webview_to_oidc",
            migrationShown = false,
            migrationCompletedAt = null,
            webviewTokenCleared = false
        )
        coEvery { mockMigrationDao.getMigrationState() } returns migrationState

        // When: Check if message shown
        val shown = migrationManager.isMigrationMessageShown()

        // Then: Should return false
        assertFalse("Message should not be shown", shown)
    }

    @Test
    fun `test markMigrationMessageShown - creates new migration state`() = runBlocking {
        // Given: No existing migration state
        coEvery { mockMigrationDao.getMigrationState() } returns null
        coEvery { mockMigrationDao.insertMigrationState(any()) } just Runs

        // When: Mark migration message as shown
        migrationManager.markMigrationMessageShown()

        // Then: Should insert new migration state
        coVerify { mockMigrationDao.insertMigrationState(match { it.migrationShown }) }
    }

    @Test
    fun `test markMigrationMessageShown - updates existing state`() = runBlocking {
        // Given: Existing migration state
        val migrationState = MigrationStateEntity(
            id = "webview_to_oidc",
            migrationShown = false,
            migrationCompletedAt = null,
            webviewTokenCleared = false
        )
        coEvery { mockMigrationDao.getMigrationState() } returns migrationState
        coEvery { mockMigrationDao.markMigrationShown() } just Runs

        // When: Mark migration message as shown
        migrationManager.markMigrationMessageShown()

        // Then: Should update existing state
        coVerify { mockMigrationDao.markMigrationShown() }
    }

    @Test
    fun `test markMigrationCompleted - updates migration state`() = runBlocking {
        // Given: Migration dao ready
        coEvery { mockMigrationDao.markMigrationCompleted(any()) } just Runs

        // When: Mark migration as completed
        migrationManager.markMigrationCompleted()

        // Then: Should update with timestamp
        coVerify { mockMigrationDao.markMigrationCompleted(any()) }
    }

    @Test
    fun `test handleMigration - returns NONE when migration completed`() = runBlocking {
        // Given: Migration already completed
        val migrationState = MigrationStateEntity(
            id = "webview_to_oidc",
            migrationShown = true,
            migrationCompletedAt = System.currentTimeMillis(),
            webviewTokenCleared = true
        )
        coEvery { mockMigrationDao.getMigrationState() } returns migrationState

        // When: Handle migration
        val action = migrationManager.handleMigration()

        // Then: Should return NONE
        assertEquals("Should return NONE when already migrated", MigrationAction.NONE, action)
    }

    @Test
    fun `test handleMigration - returns NONE when message shown but no legacy tokens`() = runBlocking {
        // Given: Message shown, no completion, no legacy tokens
        val migrationState = MigrationStateEntity(
            id = "webview_to_oidc",
            migrationShown = true,
            migrationCompletedAt = null,
            webviewTokenCleared = false
        )
        coEvery { mockMigrationDao.getMigrationState() } returns migrationState
        every { mockLegacyStorage.hasToken() } returns false

        // When: Handle migration
        val action = migrationManager.handleMigration()

        // Then: Should return NONE
        assertEquals("Should return NONE when no legacy tokens", MigrationAction.NONE, action)
    }

    @Test
    fun `test handleMigration - clears tokens when message shown and legacy tokens exist`() = runBlocking {
        // Given: Message shown, no completion, legacy tokens exist
        val migrationState = MigrationStateEntity(
            id = "webview_to_oidc",
            migrationShown = true,
            migrationCompletedAt = null,
            webviewTokenCleared = false
        )
        coEvery { mockMigrationDao.getMigrationState() } returns migrationState
        every { mockLegacyStorage.hasToken() } returns true
        every { mockLegacyStorage.clearTokens() } just Runs

        // When: Handle migration
        val action = migrationManager.handleMigration()

        // Then: Should clear legacy tokens
        verify { mockLegacyStorage.clearTokens() }
        assertEquals("Should return NONE after clearing", MigrationAction.NONE, action)
    }

    @Test
    fun `test handleMigration - returns SHOW_MESSAGE when legacy tokens detected`() = runBlocking {
        // Given: Migration not completed, message not shown, legacy tokens exist
        coEvery { mockMigrationDao.getMigrationState() } returns null
        every { mockLegacyStorage.hasToken() } returns true
        every { mockLegacyStorage.clearTokens() } just Runs

        // When: Handle migration
        val action = migrationManager.handleMigration()

        // Then: Should return SHOW_MESSAGE
        assertEquals("Should return SHOW_MESSAGE", MigrationAction.SHOW_MESSAGE, action)
        verify { mockLegacyStorage.clearTokens() }
    }

    @Test
    fun `test handleMigration - returns NONE when no legacy tokens detected`() = runBlocking {
        // Given: Migration not completed, message not shown, no legacy tokens
        coEvery { mockMigrationDao.getMigrationState() } returns null
        every { mockLegacyStorage.hasToken() } returns false

        // When: Handle migration
        val action = migrationManager.handleMigration()

        // Then: Should return NONE
        assertEquals("Should return NONE when no legacy tokens to migrate", MigrationAction.NONE, action)
        verify(exactly = 0) { mockLegacyStorage.clearTokens() }
    }

    @Test
    fun `test handleMigration - returns NONE on exception`() = runBlocking {
        // Given: Exception when checking migration state
        coEvery { mockMigrationDao.getMigrationState() } throws IllegalStateException("Database error")

        // When: Handle migration
        val action = migrationManager.handleMigration()

        // Then: Should return NONE (safe default)
        assertEquals("Should return NONE on exception", MigrationAction.NONE, action)
    }
}
