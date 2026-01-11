// data/repository/WorkspaceSettingsRepositoryTest.kt
package com.daylink.app.data.repository

import com.daylink.app.data.local.dao.WorkspaceSettingsDao
import com.daylink.app.data.local.entities.FilteringRulesEntity
import com.daylink.app.domain.models.FilteringRules
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.Mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.mockito.MockitoAnnotations
import org.mockito.kotlin.any
import org.mockito.kotlin.never

/**
 * Unit tests for WorkspaceSettingsRepository
 *
 * **Feature**: 033 - Android Notifications System
 * **Phase**: 5 - User Story 3 - Configure Notification Filtering Rules (T062)
 *
 * **Test Coverage**:
 * - getFilteringRules: Fetch from local DAO, return domain model
 * - updateFilteringRules: Save to local DAO, sync to backend API
 * - Default rules when workspace has no configuration
 * - Entity to domain model conversion
 * - Error handling for DAO/API failures
 *
 * **Test-First Development**: This test MUST FAIL initially, then PASS after implementation
 */
class WorkspaceSettingsRepositoryTest {

    @Mock
    private lateinit var workspaceSettingsDao: WorkspaceSettingsDao

    // Note: API service is deferred to later phases, so mocked as nullable
    // @Mock
    // private lateinit var workspaceSettingsApiService: WorkspaceSettingsApiService

    private lateinit var repository: WorkspaceSettingsRepository

    private val testWorkspaceId = "workspace-test-123"
    private val testTimestamp = System.currentTimeMillis()

    @Before
    fun setup() {
        MockitoAnnotations.openMocks(this)

        // Repository will be created with DAO only (API service deferred)
        repository = WorkspaceSettingsRepository(
            workspaceSettingsDao = workspaceSettingsDao
            // workspaceSettingsApiService = workspaceSettingsApiService // Deferred
        )
    }

    // ============================================================
    // Test: Get Filtering Rules
    // ============================================================

    @Test
    fun `getFilteringRules returns domain model when entity exists`() = runTest {
        // Given: Entity exists in database
        val entity = FilteringRulesEntity(
            workspaceId = testWorkspaceId,
            filteringEnabled = true,
            appWhitelist = """["com.whatsapp", "com.slack"]""",
            appBlacklist = """["com.facebook.katana"]""",
            textWhitelist = """["urgent", "password reset"]""",
            textBlacklist = """["promotional"]""",
            updatedAt = testTimestamp
        )
        `when`(workspaceSettingsDao.getFilteringRules(testWorkspaceId)).thenReturn(entity)

        // When: Get filtering rules
        val result = repository.getFilteringRules(testWorkspaceId)

        // Then: Should return domain model with parsed lists
        assertNotNull(result)
        assertEquals(testWorkspaceId, result!!.workspaceId)
        assertTrue(result.filteringEnabled)
        assertEquals(listOf("com.whatsapp", "com.slack"), result.appWhitelist)
        assertEquals(listOf("com.facebook.katana"), result.appBlacklist)
        assertEquals(listOf("urgent", "password reset"), result.textWhitelist)
        assertEquals(listOf("promotional"), result.textBlacklist)
        assertEquals(testTimestamp, result.updatedAt)

        verify(workspaceSettingsDao).getFilteringRules(testWorkspaceId)
    }

    @Test
    fun `getFilteringRules returns default rules when entity does not exist`() = runTest {
        // Given: No entity exists in database
        `when`(workspaceSettingsDao.getFilteringRules(testWorkspaceId)).thenReturn(null)

        // When: Get filtering rules
        val result = repository.getFilteringRules(testWorkspaceId)

        // Then: Should return default rules (filtering disabled, empty lists)
        assertNotNull(result)
        assertEquals(testWorkspaceId, result!!.workspaceId)
        assertFalse(result.filteringEnabled)
        assertTrue(result.appWhitelist.isEmpty())
        assertTrue(result.appBlacklist.isEmpty())
        assertTrue(result.textWhitelist.isEmpty())
        assertTrue(result.textBlacklist.isEmpty())

        verify(workspaceSettingsDao).getFilteringRules(testWorkspaceId)
    }

    @Test
    fun `getFilteringRules handles empty JSON arrays correctly`() = runTest {
        // Given: Entity with empty JSON arrays
        val entity = FilteringRulesEntity(
            workspaceId = testWorkspaceId,
            filteringEnabled = false,
            appWhitelist = "[]",
            appBlacklist = "[]",
            textWhitelist = "[]",
            textBlacklist = "[]",
            updatedAt = testTimestamp
        )
        `when`(workspaceSettingsDao.getFilteringRules(testWorkspaceId)).thenReturn(entity)

        // When: Get filtering rules
        val result = repository.getFilteringRules(testWorkspaceId)

        // Then: Should return domain model with empty lists
        assertNotNull(result)
        assertTrue(result!!.appWhitelist.isEmpty())
        assertTrue(result.appBlacklist.isEmpty())
        assertTrue(result.textWhitelist.isEmpty())
        assertTrue(result.textBlacklist.isEmpty())
    }

    @Test
    fun `getFilteringRules returns null when DAO throws exception`() = runTest {
        // Given: DAO throws exception
        `when`(workspaceSettingsDao.getFilteringRules(testWorkspaceId))
            .thenThrow(RuntimeException("Database error"))

        // When: Get filtering rules
        val result = repository.getFilteringRules(testWorkspaceId)

        // Then: Should return null (error handled gracefully)
        assertNull(result)
    }

    // ============================================================
    // Test: Update Filtering Rules
    // ============================================================

    @Test
    fun `updateFilteringRules saves to local DAO successfully`() = runTest {
        // Given: Domain model to update
        val rules = FilteringRules(
            workspaceId = testWorkspaceId,
            filteringEnabled = true,
            appWhitelist = listOf("com.whatsapp"),
            appBlacklist = listOf("com.facebook.katana"),
            textWhitelist = listOf("urgent"),
            textBlacklist = listOf("promotional"),
            updatedAt = testTimestamp
        )

        // When: Update filtering rules
        val result = repository.updateFilteringRules(rules)

        // Then: Should save entity to DAO
        verify(workspaceSettingsDao).insertFilteringRules(any())
        assertTrue(result.isSuccess)
    }

    @Test
    fun `updateFilteringRules converts domain model to entity correctly`() = runTest {
        // Given: Domain model with specific values
        val rules = FilteringRules(
            workspaceId = testWorkspaceId,
            filteringEnabled = true,
            appWhitelist = listOf("com.whatsapp", "com.slack"),
            appBlacklist = listOf("com.facebook.katana", "com.twitter.android"),
            textWhitelist = listOf("urgent", "password reset"),
            textBlacklist = listOf("promotional", "sale"),
            updatedAt = testTimestamp
        )

        // When: Update filtering rules
        repository.updateFilteringRules(rules)

        // Then: Should insert entity with JSON-encoded lists
        verify(workspaceSettingsDao).insertFilteringRules(
            org.mockito.kotlin.argThat { entity ->
                entity.workspaceId == testWorkspaceId &&
                entity.filteringEnabled == true &&
                entity.appWhitelist.contains("com.whatsapp") &&
                entity.appBlacklist.contains("com.facebook.katana") &&
                entity.textWhitelist.contains("urgent") &&
                entity.textBlacklist.contains("promotional")
            }
        )
    }

    @Test
    fun `updateFilteringRules handles empty lists correctly`() = runTest {
        // Given: Domain model with empty lists
        val rules = FilteringRules(
            workspaceId = testWorkspaceId,
            filteringEnabled = false,
            appWhitelist = emptyList(),
            appBlacklist = emptyList(),
            textWhitelist = emptyList(),
            textBlacklist = emptyList(),
            updatedAt = testTimestamp
        )

        // When: Update filtering rules
        val result = repository.updateFilteringRules(rules)

        // Then: Should save entity with empty JSON arrays
        verify(workspaceSettingsDao).insertFilteringRules(
            org.mockito.kotlin.argThat { entity ->
                entity.appWhitelist == "[]" &&
                entity.appBlacklist == "[]" &&
                entity.textWhitelist == "[]" &&
                entity.textBlacklist == "[]"
            }
        )
        assertTrue(result.isSuccess)
    }

    @Test
    fun `updateFilteringRules returns failure when DAO throws exception`() = runTest {
        // Given: DAO throws exception
        val rules = FilteringRules(
            workspaceId = testWorkspaceId,
            filteringEnabled = true,
            updatedAt = testTimestamp
        )
        `when`(workspaceSettingsDao.insertFilteringRules(any()))
            .thenThrow(RuntimeException("Database write error"))

        // When: Update filtering rules
        val result = repository.updateFilteringRules(rules)

        // Then: Should return failure result
        assertTrue(result.isFailure)
        assertNotNull(result.exceptionOrNull())
    }

    // ============================================================
    // Test: Backend API Sync (Deferred - Placeholder Tests)
    // ============================================================

    // Note: Backend API sync is deferred to later tasks (T073)
    // These tests are placeholders for when API service is integrated

    @Test
    fun `updateFilteringRules does not sync to backend when API service unavailable`() = runTest {
        // Given: Repository without API service
        val rules = FilteringRules(
            workspaceId = testWorkspaceId,
            filteringEnabled = true,
            updatedAt = testTimestamp
        )

        // When: Update filtering rules
        val result = repository.updateFilteringRules(rules)

        // Then: Should still succeed (local-only update)
        assertTrue(result.isSuccess)
        // API service not called (would be verified here if service was injected)
    }

    // TODO: Add test for backend sync when API service is integrated in T073
    // @Test
    // fun `updateFilteringRules syncs to backend API when available`() = runTest {
    //     // Test will be added in T073 when WorkspaceSettingsApiService is created
    // }

    // ============================================================
    // Test: Edge Cases
    // ============================================================

    @Test
    fun `getFilteringRules handles malformed JSON gracefully`() = runTest {
        // Given: Entity with malformed JSON
        val entity = FilteringRulesEntity(
            workspaceId = testWorkspaceId,
            filteringEnabled = true,
            appWhitelist = "not-valid-json",
            appBlacklist = "[]",
            textWhitelist = "[]",
            textBlacklist = "[]",
            updatedAt = testTimestamp
        )
        `when`(workspaceSettingsDao.getFilteringRules(testWorkspaceId)).thenReturn(entity)

        // When: Get filtering rules
        val result = repository.getFilteringRules(testWorkspaceId)

        // Then: Should handle error gracefully (return null or default)
        // Implementation should catch JSON parsing errors
        // Either return null or return entity with empty list for malformed field
        assertNotNull(result)
    }

    @Test
    fun `updateFilteringRules handles special characters in patterns`() = runTest {
        // Given: Domain model with special characters
        val rules = FilteringRules(
            workspaceId = testWorkspaceId,
            filteringEnabled = true,
            textWhitelist = listOf("[URGENT]", "password: reset", "alert!"),
            updatedAt = testTimestamp
        )

        // When: Update filtering rules
        val result = repository.updateFilteringRules(rules)

        // Then: Should encode special characters correctly in JSON
        assertTrue(result.isSuccess)
        verify(workspaceSettingsDao).insertFilteringRules(any())
    }

    @Test
    fun `updateFilteringRules handles very long pattern lists`() = runTest {
        // Given: Domain model with many patterns
        val longList = (1..100).map { "pattern$it" }
        val rules = FilteringRules(
            workspaceId = testWorkspaceId,
            filteringEnabled = true,
            appWhitelist = longList,
            updatedAt = testTimestamp
        )

        // When: Update filtering rules
        val result = repository.updateFilteringRules(rules)

        // Then: Should handle long lists
        assertTrue(result.isSuccess)
        verify(workspaceSettingsDao).insertFilteringRules(
            org.mockito.kotlin.argThat { entity ->
                // JSON should contain all patterns
                entity.appWhitelist.contains("pattern1") &&
                entity.appWhitelist.contains("pattern100")
            }
        )
    }
}
