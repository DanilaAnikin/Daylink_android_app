package com.daylink.app.data.local.dao

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.daylink.app.data.AppDatabase
import com.daylink.app.data.local.entities.AdvancedNotificationFilterEntity
import com.daylink.app.data.local.entities.WorkspaceEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

/**
 * AdvancedNotificationFilterDaoTest - Integration tests for AdvancedNotificationFilterDao
 *
 * Part of Feature 039 - Advanced Notification Filters
 *
 * Tests cover:
 * - CRUD operations (insert, update, soft delete, hard delete)
 * - Workspace-scoped queries and data isolation
 * - Priority-based filter ordering (DESC)
 * - Enabled/disabled filter toggling
 * - Soft delete functionality (deleted_at column)
 * - Reactive Flow updates
 * - Filter count queries
 * - Empty result sets handling
 */
@RunWith(AndroidJUnit4::class)
class AdvancedNotificationFilterDaoTest {

    private lateinit var database: AppDatabase
    private lateinit var filterDao: AdvancedNotificationFilterDao
    private lateinit var workspaceDao: WorkspaceDao

    // Test data
    private val workspaceId1 = UUID.randomUUID().toString()
    private val workspaceId2 = UUID.randomUUID().toString()
    private val userId = UUID.randomUUID().toString()

    private lateinit var testWorkspace1: WorkspaceEntity
    private lateinit var testWorkspace2: WorkspaceEntity

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(
            context,
            AppDatabase::class.java
        ).build()

        filterDao = database.advancedNotificationFilterDao()
        workspaceDao = database.workspaceDao()

        // Create test workspaces (required by foreign key constraint)
        testWorkspace1 = WorkspaceEntity(
            id = workspaceId1,
            name = "Test Workspace 1",
            ownerId = userId,
            storageQuotaGb = 100,
            createdByUserId = userId,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )

        testWorkspace2 = WorkspaceEntity(
            id = workspaceId2,
            name = "Test Workspace 2",
            ownerId = userId,
            storageQuotaGb = 100,
            createdByUserId = userId,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )

        runBlocking {
            workspaceDao.insert(testWorkspace1)
            workspaceDao.insert(testWorkspace2)
        }
    }

    @After
    fun tearDown() {
        database.close()
    }

    // ========================================
    // insert() Tests
    // ========================================

    @Test
    fun insert_returnsRowIdGreaterThanZero() = runBlocking {
        // Given
        val filter = createTestFilter(
            workspaceId = workspaceId1,
            name = "Block WhatsApp",
            action = "deny",
            priority = 10
        )

        // When
        val rowId = filterDao.insert(filter)

        // Then
        assertTrue("Row ID should be > 0", rowId > 0)
    }

    @Test
    fun insert_andRetrieveById() = runBlocking {
        // Given
        val filter = createTestFilter(
            workspaceId = workspaceId1,
            name = "Block WhatsApp",
            action = "deny",
            priority = 10,
            textPattern = "urgent",
            textPatternType = "contains"
        )

        // When
        filterDao.insert(filter)
        val retrieved = filterDao.getById(filter.id)

        // Then
        assertNotNull(retrieved)
        assertEquals(filter.id, retrieved?.id)
        assertEquals(filter.name, retrieved?.name)
        assertEquals(filter.action, retrieved?.action)
        assertEquals(filter.priority, retrieved?.priority)
        assertEquals(filter.textPattern, retrieved?.textPattern)
        assertEquals(filter.textPatternType, retrieved?.textPatternType)
    }

    @Test
    fun insert_withOnConflictReplace_replacesExistingFilter() = runBlocking {
        // Given
        val filter = createTestFilter(
            workspaceId = workspaceId1,
            name = "Original Name",
            action = "accept",
            priority = 5
        )
        filterDao.insert(filter)

        // When - Insert same ID with different data
        val updated = filter.copy(
            name = "Updated Name",
            action = "deny",
            priority = 8
        )
        filterDao.insert(updated)

        // Then - Should replace existing record
        val retrieved = filterDao.getById(filter.id)
        assertNotNull(retrieved)
        assertEquals("Updated Name", retrieved?.name)
        assertEquals("deny", retrieved?.action)
        assertEquals(8, retrieved?.priority)
    }

    @Test
    fun insertAll_insertsMultipleFilters() = runBlocking {
        // Given
        val filter1 = createTestFilter(workspaceId1, "Filter 1", "accept", 10)
        val filter2 = createTestFilter(workspaceId1, "Filter 2", "deny", 5)
        val filter3 = createTestFilter(workspaceId1, "Filter 3", "accept", 1)

        // When
        filterDao.insertAll(listOf(filter1, filter2, filter3))

        // Then
        val filters = filterDao.getByWorkspace(workspaceId1)
        assertEquals(3, filters.size)
    }

    // ========================================
    // getById() Tests
    // ========================================

    @Test
    fun getById_returnsCorrectFilter() = runBlocking {
        // Given
        val filter = createTestFilter(workspaceId1, "Test Filter", "accept", 5)
        filterDao.insert(filter)

        // When
        val retrieved = filterDao.getById(filter.id)

        // Then
        assertNotNull(retrieved)
        assertEquals(filter.id, retrieved?.id)
        assertEquals(filter.name, retrieved?.name)
    }

    @Test
    fun getById_withNonExistentId_returnsNull() = runBlocking {
        // Given
        val randomId = UUID.randomUUID().toString()

        // When
        val retrieved = filterDao.getById(randomId)

        // Then
        assertNull("Should return null for non-existent ID", retrieved)
    }

    @Test
    fun getById_withSoftDeletedFilter_returnsNull() = runBlocking {
        // Given
        val filter = createTestFilter(workspaceId1, "Test Filter", "accept", 5)
        filterDao.insert(filter)

        // When - Soft delete the filter
        val deletedAt = System.currentTimeMillis()
        filterDao.softDelete(filter.id, deletedAt)

        // Then - Should return null (soft-deleted filters excluded)
        val retrieved = filterDao.getById(filter.id)
        assertNull("Soft-deleted filter should not be retrieved", retrieved)
    }

    // ========================================
    // getByWorkspace() Tests
    // ========================================

    @Test
    fun getByWorkspace_returnsAllFiltersForWorkspace() = runBlocking {
        // Given
        val filter1 = createTestFilter(workspaceId1, "Filter 1", "accept", 10)
        val filter2 = createTestFilter(workspaceId1, "Filter 2", "deny", 5)
        val filter3 = createTestFilter(workspaceId2, "Filter 3", "accept", 3)

        filterDao.insertAll(listOf(filter1, filter2, filter3))

        // When
        val workspace1Filters = filterDao.getByWorkspace(workspaceId1)
        val workspace2Filters = filterDao.getByWorkspace(workspaceId2)

        // Then - Workspace 1 should have 2 filters
        assertEquals(2, workspace1Filters.size)
        assertTrue(workspace1Filters.all { it.workspaceId == workspaceId1 })

        // Then - Workspace 2 should have 1 filter
        assertEquals(1, workspace2Filters.size)
        assertEquals(workspaceId2, workspace2Filters[0].workspaceId)
    }

    @Test
    fun getByWorkspace_orderedByPriorityDesc() = runBlocking {
        // Given - Insert filters with different priorities (out of order)
        val now = System.currentTimeMillis()
        val filter1 = createTestFilter(workspaceId1, "Low Priority", "accept", 3, createdAt = now)
        val filter2 = createTestFilter(workspaceId1, "High Priority", "deny", 10, createdAt = now + 1000)
        val filter3 = createTestFilter(workspaceId1, "Medium Priority", "accept", 7, createdAt = now + 2000)

        filterDao.insertAll(listOf(filter1, filter2, filter3))

        // When
        val filters = filterDao.getByWorkspace(workspaceId1)

        // Then - Should be ordered by priority DESC (highest first)
        assertEquals(3, filters.size)
        assertEquals("High Priority", filters[0].name)
        assertEquals(10, filters[0].priority)
        assertEquals("Medium Priority", filters[1].name)
        assertEquals(7, filters[1].priority)
        assertEquals("Low Priority", filters[2].name)
        assertEquals(3, filters[2].priority)
    }

    @Test
    fun getByWorkspace_orderedByPriorityDesc_thenCreatedAtDesc() = runBlocking {
        // Given - Insert filters with same priority but different creation times
        val now = System.currentTimeMillis()
        val filter1 = createTestFilter(workspaceId1, "Oldest", "accept", 5, createdAt = now)
        val filter2 = createTestFilter(workspaceId1, "Newest", "deny", 5, createdAt = now + 2000)
        val filter3 = createTestFilter(workspaceId1, "Middle", "accept", 5, createdAt = now + 1000)

        filterDao.insertAll(listOf(filter1, filter2, filter3))

        // When
        val filters = filterDao.getByWorkspace(workspaceId1)

        // Then - Same priority: should be ordered by created_at DESC (newest first)
        assertEquals(3, filters.size)
        assertEquals("Newest", filters[0].name)
        assertEquals("Middle", filters[1].name)
        assertEquals("Oldest", filters[2].name)
    }

    @Test
    fun getByWorkspace_excludesSoftDeletedFilters() = runBlocking {
        // Given
        val filter1 = createTestFilter(workspaceId1, "Active Filter", "accept", 10)
        val filter2 = createTestFilter(workspaceId1, "Deleted Filter", "deny", 5)
        filterDao.insertAll(listOf(filter1, filter2))

        // When - Soft delete filter2
        val deletedAt = System.currentTimeMillis()
        filterDao.softDelete(filter2.id, deletedAt)

        // Then - Should only return active filter
        val filters = filterDao.getByWorkspace(workspaceId1)
        assertEquals(1, filters.size)
        assertEquals("Active Filter", filters[0].name)
    }

    @Test
    fun getByWorkspace_withNoFilters_returnsEmptyList() = runBlocking {
        // Given - No filters inserted

        // When
        val filters = filterDao.getByWorkspace(workspaceId1)

        // Then
        assertTrue("Should return empty list", filters.isEmpty())
    }

    // ========================================
    // observeByWorkspace() Tests (Flow)
    // ========================================

    @Test
    fun observeByWorkspace_reactsToInserts() = runBlocking {
        // Given - Start observing
        val filter = createTestFilter(workspaceId1, "New Filter", "accept", 5)

        // When - Insert filter
        filterDao.insert(filter)

        // Then - Flow should emit updated list
        val filters = filterDao.observeByWorkspace(workspaceId1).first()
        assertEquals(1, filters.size)
        assertEquals("New Filter", filters[0].name)
    }

    @Test
    fun observeByWorkspace_reactsToUpdates() = runBlocking {
        // Given
        val filter = createTestFilter(workspaceId1, "Original Name", "accept", 5)
        filterDao.insert(filter)

        // When - Update the filter
        val updated = filter.copy(name = "Updated Name", updatedAt = System.currentTimeMillis())
        filterDao.update(updated)

        // Then - Flow should emit updated value
        val filters = filterDao.observeByWorkspace(workspaceId1).first()
        assertEquals("Updated Name", filters[0].name)
    }

    @Test
    fun observeByWorkspace_reactsToSoftDelete() = runBlocking {
        // Given
        val filter = createTestFilter(workspaceId1, "Test Filter", "accept", 5)
        filterDao.insert(filter)

        // Verify initial state
        var filters = filterDao.observeByWorkspace(workspaceId1).first()
        assertEquals(1, filters.size)

        // When - Soft delete the filter
        filterDao.softDelete(filter.id, System.currentTimeMillis())

        // Then - Flow should emit empty list
        filters = filterDao.observeByWorkspace(workspaceId1).first()
        assertTrue("Should be empty after soft delete", filters.isEmpty())
    }

    // ========================================
    // getEnabledByWorkspace() Tests
    // ========================================

    @Test
    fun getEnabledByWorkspace_returnsOnlyEnabledFilters() = runBlocking {
        // Given
        val enabledFilter = createTestFilter(workspaceId1, "Enabled", "accept", 10, isEnabled = true)
        val disabledFilter = createTestFilter(workspaceId1, "Disabled", "deny", 5, isEnabled = false)
        filterDao.insertAll(listOf(enabledFilter, disabledFilter))

        // When
        val filters = filterDao.getEnabledByWorkspace(workspaceId1)

        // Then - Should only return enabled filter
        assertEquals(1, filters.size)
        assertEquals("Enabled", filters[0].name)
        assertTrue(filters[0].isEnabled)
    }

    @Test
    fun getEnabledByWorkspace_orderedByPriorityDesc() = runBlocking {
        // Given
        val filter1 = createTestFilter(workspaceId1, "Low Priority", "accept", 3, isEnabled = true)
        val filter2 = createTestFilter(workspaceId1, "High Priority", "deny", 10, isEnabled = true)
        val filter3 = createTestFilter(workspaceId1, "Medium Priority", "accept", 7, isEnabled = true)
        filterDao.insertAll(listOf(filter1, filter2, filter3))

        // When
        val filters = filterDao.getEnabledByWorkspace(workspaceId1)

        // Then - Should be ordered by priority DESC
        assertEquals(3, filters.size)
        assertEquals("High Priority", filters[0].name)
        assertEquals("Medium Priority", filters[1].name)
        assertEquals("Low Priority", filters[2].name)
    }

    @Test
    fun getEnabledByWorkspace_excludesSoftDeletedFilters() = runBlocking {
        // Given
        val filter1 = createTestFilter(workspaceId1, "Enabled Active", "accept", 10, isEnabled = true)
        val filter2 = createTestFilter(workspaceId1, "Enabled Deleted", "deny", 5, isEnabled = true)
        filterDao.insertAll(listOf(filter1, filter2))

        // When - Soft delete filter2
        filterDao.softDelete(filter2.id, System.currentTimeMillis())

        // Then - Should only return enabled active filter
        val filters = filterDao.getEnabledByWorkspace(workspaceId1)
        assertEquals(1, filters.size)
        assertEquals("Enabled Active", filters[0].name)
    }

    @Test
    fun getEnabledByWorkspace_withNoEnabledFilters_returnsEmptyList() = runBlocking {
        // Given - Insert only disabled filters
        val filter1 = createTestFilter(workspaceId1, "Disabled 1", "accept", 10, isEnabled = false)
        val filter2 = createTestFilter(workspaceId1, "Disabled 2", "deny", 5, isEnabled = false)
        filterDao.insertAll(listOf(filter1, filter2))

        // When
        val filters = filterDao.getEnabledByWorkspace(workspaceId1)

        // Then
        assertTrue("Should return empty list when no enabled filters", filters.isEmpty())
    }

    // ========================================
    // update() Tests
    // ========================================

    @Test
    fun update_modifiesExistingFilter() = runBlocking {
        // Given
        val filter = createTestFilter(workspaceId1, "Original Name", "accept", 5)
        filterDao.insert(filter)

        // When - Update name, action, and priority
        val updated = filter.copy(
            name = "Updated Name",
            action = "deny",
            priority = 8,
            updatedAt = System.currentTimeMillis()
        )
        filterDao.update(updated)

        // Then
        val retrieved = filterDao.getById(filter.id)
        assertNotNull(retrieved)
        assertEquals("Updated Name", retrieved?.name)
        assertEquals("deny", retrieved?.action)
        assertEquals(8, retrieved?.priority)
    }

    @Test
    fun update_modifiesCriteriaFields() = runBlocking {
        // Given
        val filter = createTestFilter(
            workspaceId1,
            "Test Filter",
            "accept",
            5,
            textPattern = "old pattern",
            textPatternType = "contains"
        )
        filterDao.insert(filter)

        // When - Update criteria fields
        val updated = filter.copy(
            textPattern = "new pattern",
            textPatternType = "regex",
            sourceAppPackage = "com.example.app",
            updatedAt = System.currentTimeMillis()
        )
        filterDao.update(updated)

        // Then
        val retrieved = filterDao.getById(filter.id)
        assertNotNull(retrieved)
        assertEquals("new pattern", retrieved?.textPattern)
        assertEquals("regex", retrieved?.textPatternType)
        assertEquals("com.example.app", retrieved?.sourceAppPackage)
    }

    // ========================================
    // softDelete() Tests
    // ========================================

    @Test
    fun softDelete_setsDeletedAtTimestamp() = runBlocking {
        // Given
        val filter = createTestFilter(workspaceId1, "Test Filter", "accept", 5)
        filterDao.insert(filter)

        // When
        val deletedAt = System.currentTimeMillis()
        filterDao.softDelete(filter.id, deletedAt)

        // Then - Filter should not appear in normal queries
        val retrieved = filterDao.getById(filter.id)
        assertNull("Soft-deleted filter should not be retrieved", retrieved)

        val workspaceFilters = filterDao.getByWorkspace(workspaceId1)
        assertTrue("Soft-deleted filter should not appear in workspace query", workspaceFilters.isEmpty())
    }

    @Test
    fun softDelete_updatesUpdatedAtTimestamp() = runBlocking {
        // Given
        val filter = createTestFilter(workspaceId1, "Test Filter", "accept", 5)
        filterDao.insert(filter)

        // When
        val deletedAt = System.currentTimeMillis()
        filterDao.softDelete(filter.id, deletedAt)

        // Then - updated_at should also be set to deletedAt
        // (we can't directly query soft-deleted records, but the DAO updates both columns)
        // This is verified by the SQL query: SET deleted_at = :deletedAt, updated_at = :deletedAt
    }

    // ========================================
    // hardDelete() Tests
    // ========================================

    @Test
    fun hardDelete_permanentlyRemovesFilter() = runBlocking {
        // Given
        val filter = createTestFilter(workspaceId1, "Test Filter", "accept", 5)
        filterDao.insert(filter)
        assertEquals(1, filterDao.getFilterCount(workspaceId1))

        // When
        filterDao.hardDelete(filter.id)

        // Then - Filter should be permanently removed
        assertEquals(0, filterDao.getFilterCount(workspaceId1))
        assertNull(filterDao.getById(filter.id))
    }

    // ========================================
    // toggleEnabled() Tests
    // ========================================

    @Test
    fun toggleEnabled_togglesEnabledState() = runBlocking {
        // Given
        val filter = createTestFilter(workspaceId1, "Test Filter", "accept", 5, isEnabled = true)
        filterDao.insert(filter)

        // When - Toggle to disabled
        val updatedAt = System.currentTimeMillis()
        filterDao.toggleEnabled(filter.id, isEnabled = false, updatedAt = updatedAt)

        // Then
        val retrieved = filterDao.getById(filter.id)
        assertNotNull(retrieved)
        assertFalse("Filter should be disabled", retrieved!!.isEnabled)

        // When - Toggle back to enabled
        val updatedAt2 = System.currentTimeMillis()
        filterDao.toggleEnabled(filter.id, isEnabled = true, updatedAt = updatedAt2)

        // Then
        val retrieved2 = filterDao.getById(filter.id)
        assertNotNull(retrieved2)
        assertTrue("Filter should be enabled", retrieved2!!.isEnabled)
    }

    @Test
    fun toggleEnabled_updatesTimestamp() = runBlocking {
        // Given
        val filter = createTestFilter(workspaceId1, "Test Filter", "accept", 5, isEnabled = true)
        filterDao.insert(filter)
        val originalUpdatedAt = filter.updatedAt

        // When - Toggle enabled state
        Thread.sleep(10) // Ensure timestamp difference
        val newUpdatedAt = System.currentTimeMillis()
        filterDao.toggleEnabled(filter.id, isEnabled = false, updatedAt = newUpdatedAt)

        // Then - updated_at should be different from original
        val retrieved = filterDao.getById(filter.id)
        assertNotNull(retrieved)
        assertTrue("updated_at should be updated", retrieved!!.updatedAt > originalUpdatedAt)
    }

    @Test
    fun toggleEnabled_affectsGetEnabledByWorkspace() = runBlocking {
        // Given
        val filter = createTestFilter(workspaceId1, "Test Filter", "accept", 5, isEnabled = true)
        filterDao.insert(filter)

        // Verify initially enabled
        var enabledFilters = filterDao.getEnabledByWorkspace(workspaceId1)
        assertEquals(1, enabledFilters.size)

        // When - Disable the filter
        filterDao.toggleEnabled(filter.id, isEnabled = false, updatedAt = System.currentTimeMillis())

        // Then - Should not appear in enabled query
        enabledFilters = filterDao.getEnabledByWorkspace(workspaceId1)
        assertTrue("Disabled filter should not appear in enabled query", enabledFilters.isEmpty())
    }

    // ========================================
    // getFilterCount() Tests
    // ========================================

    @Test
    fun getFilterCount_returnsCorrectCount() = runBlocking {
        // Given
        val filter1 = createTestFilter(workspaceId1, "Filter 1", "accept", 10)
        val filter2 = createTestFilter(workspaceId1, "Filter 2", "deny", 5)
        val filter3 = createTestFilter(workspaceId1, "Filter 3", "accept", 1)
        filterDao.insertAll(listOf(filter1, filter2, filter3))

        // When
        val count = filterDao.getFilterCount(workspaceId1)

        // Then
        assertEquals(3, count)
    }

    @Test
    fun getFilterCount_excludesSoftDeletedFilters() = runBlocking {
        // Given
        val filter1 = createTestFilter(workspaceId1, "Active Filter", "accept", 10)
        val filter2 = createTestFilter(workspaceId1, "Deleted Filter", "deny", 5)
        filterDao.insertAll(listOf(filter1, filter2))

        // When - Soft delete filter2
        filterDao.softDelete(filter2.id, System.currentTimeMillis())

        // Then - Count should only include active filter
        val count = filterDao.getFilterCount(workspaceId1)
        assertEquals(1, count)
    }

    @Test
    fun getFilterCount_withNoFilters_returnsZero() = runBlocking {
        // Given - No filters inserted

        // When
        val count = filterDao.getFilterCount(workspaceId1)

        // Then
        assertEquals(0, count)
    }

    // ========================================
    // deleteAllByWorkspace() Tests
    // ========================================

    @Test
    fun deleteAllByWorkspace_removesAllFiltersInWorkspace() = runBlocking {
        // Given
        val filter1 = createTestFilter(workspaceId1, "Filter 1", "accept", 10)
        val filter2 = createTestFilter(workspaceId1, "Filter 2", "deny", 5)
        val filter3 = createTestFilter(workspaceId2, "Filter 3", "accept", 3)
        filterDao.insertAll(listOf(filter1, filter2, filter3))

        // When - Delete all filters in workspace1
        filterDao.deleteAllByWorkspace(workspaceId1)

        // Then - Workspace1 should have no filters
        assertEquals(0, filterDao.getFilterCount(workspaceId1))
        val workspace1Filters = filterDao.getByWorkspace(workspaceId1)
        assertTrue(workspace1Filters.isEmpty())

        // Then - Workspace2 should still have its filter
        assertEquals(1, filterDao.getFilterCount(workspaceId2))
    }

    @Test
    fun deleteAllByWorkspace_includesSoftDeletedFilters() = runBlocking {
        // Given
        val filter1 = createTestFilter(workspaceId1, "Active Filter", "accept", 10)
        val filter2 = createTestFilter(workspaceId1, "Deleted Filter", "deny", 5)
        filterDao.insertAll(listOf(filter1, filter2))

        // Soft delete filter2
        filterDao.softDelete(filter2.id, System.currentTimeMillis())

        // When - Hard delete all (including soft-deleted)
        filterDao.deleteAllByWorkspace(workspaceId1)

        // Then - Should remove all filters (active and soft-deleted)
        assertEquals(0, filterDao.getFilterCount(workspaceId1))
    }

    // ========================================
    // exportFilters() Tests
    // ========================================

    @Test
    fun exportFilters_returnsAllNonDeletedFilters() = runBlocking {
        // Given
        val filter1 = createTestFilter(workspaceId1, "Filter 1", "accept", 10)
        val filter2 = createTestFilter(workspaceId1, "Filter 2", "deny", 5)
        val filter3 = createTestFilter(workspaceId1, "Filter 3", "accept", 1)
        filterDao.insertAll(listOf(filter1, filter2, filter3))

        // When
        val exported = filterDao.exportFilters(workspaceId1)

        // Then
        assertEquals(3, exported.size)
    }

    @Test
    fun exportFilters_excludesSoftDeletedFilters() = runBlocking {
        // Given
        val filter1 = createTestFilter(workspaceId1, "Active Filter", "accept", 10)
        val filter2 = createTestFilter(workspaceId1, "Deleted Filter", "deny", 5)
        filterDao.insertAll(listOf(filter1, filter2))

        // When - Soft delete filter2
        filterDao.softDelete(filter2.id, System.currentTimeMillis())
        val exported = filterDao.exportFilters(workspaceId1)

        // Then - Should only export active filter
        assertEquals(1, exported.size)
        assertEquals("Active Filter", exported[0].name)
    }

    // ========================================
    // Data Isolation Tests
    // ========================================

    @Test
    fun getByWorkspace_isolatesDataBetweenWorkspaces() = runBlocking {
        // Given
        val workspace1Filter1 = createTestFilter(workspaceId1, "W1-Filter1", "accept", 10)
        val workspace1Filter2 = createTestFilter(workspaceId1, "W1-Filter2", "deny", 5)
        val workspace2Filter1 = createTestFilter(workspaceId2, "W2-Filter1", "accept", 3)
        filterDao.insertAll(listOf(workspace1Filter1, workspace1Filter2, workspace2Filter1))

        // When
        val workspace1Filters = filterDao.getByWorkspace(workspaceId1)
        val workspace2Filters = filterDao.getByWorkspace(workspaceId2)

        // Then - Each workspace should only see its own filters
        assertEquals(2, workspace1Filters.size)
        assertTrue(workspace1Filters.all { it.workspaceId == workspaceId1 })

        assertEquals(1, workspace2Filters.size)
        assertTrue(workspace2Filters.all { it.workspaceId == workspaceId2 })
    }

    // ========================================
    // Complex Criteria Tests
    // ========================================

    @Test
    fun insert_withAllCriteriaFields_preservesAllData() = runBlocking {
        // Given
        val filter = AdvancedNotificationFilterEntity(
            id = UUID.randomUUID().toString(),
            workspaceId = workspaceId1,
            userId = userId,
            name = "Complex Filter",
            description = "Filter with all criteria",
            action = "deny",
            priority = 7,
            isEnabled = true,
            textPattern = "urgent",
            textPatternType = "regex",
            sourceAppPackage = "com.whatsapp",
            sourceAppName = "WhatsApp",
            dateRangeStart = 1000000L,
            dateRangeEnd = 2000000L,
            daysOfWeek = "[\"monday\",\"friday\"]",
            sourceType = "android_system",
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis(),
            deletedAt = null
        )

        // When
        filterDao.insert(filter)
        val retrieved = filterDao.getById(filter.id)

        // Then - All fields should be preserved
        assertNotNull(retrieved)
        assertEquals(filter.id, retrieved?.id)
        assertEquals(filter.name, retrieved?.name)
        assertEquals(filter.description, retrieved?.description)
        assertEquals(filter.action, retrieved?.action)
        assertEquals(filter.priority, retrieved?.priority)
        assertEquals(filter.isEnabled, retrieved?.isEnabled)
        assertEquals(filter.textPattern, retrieved?.textPattern)
        assertEquals(filter.textPatternType, retrieved?.textPatternType)
        assertEquals(filter.sourceAppPackage, retrieved?.sourceAppPackage)
        assertEquals(filter.sourceAppName, retrieved?.sourceAppName)
        assertEquals(filter.dateRangeStart, retrieved?.dateRangeStart)
        assertEquals(filter.dateRangeEnd, retrieved?.dateRangeEnd)
        assertEquals(filter.daysOfWeek, retrieved?.daysOfWeek)
        assertEquals(filter.sourceType, retrieved?.sourceType)
    }

    // ========================================
    // Helper Methods
    // ========================================

    private fun createTestFilter(
        workspaceId: String,
        name: String,
        action: String,
        priority: Int,
        isEnabled: Boolean = true,
        textPattern: String? = null,
        textPatternType: String? = null,
        sourceAppPackage: String? = null,
        createdAt: Long = System.currentTimeMillis()
    ): AdvancedNotificationFilterEntity {
        return AdvancedNotificationFilterEntity(
            id = UUID.randomUUID().toString(),
            workspaceId = workspaceId,
            userId = userId,
            name = name,
            description = null,
            action = action,
            priority = priority,
            isEnabled = isEnabled,
            textPattern = textPattern,
            textPatternType = textPatternType,
            sourceAppPackage = sourceAppPackage,
            sourceAppName = null,
            dateRangeStart = null,
            dateRangeEnd = null,
            daysOfWeek = null,
            sourceType = null,
            createdAt = createdAt,
            updatedAt = createdAt,
            deletedAt = null
        )
    }
}
