package com.daylink.app.data.local.dao

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.daylink.app.data.AppDatabase
import com.daylink.app.data.local.entities.SpaceEntity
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
 * SpaceDaoTest - Integration tests for SpaceDao
 *
 * Part of Feature 019 Phase 5 User Story 2 (T054)
 *
 * Tests cover:
 * - CRUD operations (insert, update, delete)
 * - Workspace-scoped queries and data isolation
 * - Reactive Flow updates
 * - Default space lookup by name
 * - Validation methods (exists, count)
 */
@RunWith(AndroidJUnit4::class)
class SpaceDaoTest {

    private lateinit var database: AppDatabase
    private lateinit var spaceDao: SpaceDao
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

        spaceDao = database.spaceDao()
        workspaceDao = database.workspaceDao()

        // Create test workspaces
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

    @Test
    fun insertSpace_andRetrieveByWorkspace() = runBlocking {
        // Given
        val space = createTestSpace(
            workspaceId = workspaceId1,
            name = "Personal",
            icon = "home"
        )

        // When
        spaceDao.insert(space)
        val spaces = spaceDao.getSpacesByWorkspace(workspaceId1).first()

        // Then
        assertEquals(1, spaces.size)
        assertEquals(space.id, spaces[0].id)
        assertEquals(space.name, spaces[0].name)
        assertEquals(space.icon, spaces[0].icon)
        assertEquals(workspaceId1, spaces[0].workspaceId)
    }

    @Test
    fun getSpacesByWorkspace_returnsOnlySpacesFromThatWorkspace() = runBlocking {
        // Given
        val space1 = createTestSpace(workspaceId1, "Personal", "home")
        val space2 = createTestSpace(workspaceId1, "Work", "work")
        val space3 = createTestSpace(workspaceId2, "Personal", "home")

        spaceDao.insertAll(listOf(space1, space2, space3))

        // When
        val spacesWorkspace1 = spaceDao.getSpacesByWorkspace(workspaceId1).first()
        val spacesWorkspace2 = spaceDao.getSpacesByWorkspace(workspaceId2).first()

        // Then - Workspace 1 should have 2 spaces
        assertEquals(2, spacesWorkspace1.size)
        assertTrue(spacesWorkspace1.all { it.workspaceId == workspaceId1 })

        // Then - Workspace 2 should have 1 space
        assertEquals(1, spacesWorkspace2.size)
        assertEquals(workspaceId2, spacesWorkspace2[0].workspaceId)
    }

    @Test
    fun getSpacesByWorkspace_orderedByCreatedAt() = runBlocking {
        // Given - Insert spaces with different timestamps
        val now = System.currentTimeMillis()
        val space1 = createTestSpace(workspaceId1, "Personal", "home", createdAt = now)
        val space2 = createTestSpace(workspaceId1, "Work", "work", createdAt = now + 1000)
        val space3 = createTestSpace(workspaceId1, "Custom", "star", createdAt = now + 2000)

        spaceDao.insertAll(listOf(space3, space1, space2)) // Insert out of order

        // When
        val spaces = spaceDao.getSpacesByWorkspace(workspaceId1).first()

        // Then - Should be ordered by createdAt ascending (oldest first)
        assertEquals(3, spaces.size)
        assertEquals("Personal", spaces[0].name)
        assertEquals("Work", spaces[1].name)
        assertEquals("Custom", spaces[2].name)
    }

    @Test
    fun getSpaceById_returnsCorrectSpace() = runBlocking {
        // Given
        val space = createTestSpace(workspaceId1, "Personal", "home")
        spaceDao.insert(space)

        // When
        val retrieved = spaceDao.getSpaceById(workspaceId1, space.id)

        // Then
        assertNotNull(retrieved)
        assertEquals(space.id, retrieved?.id)
        assertEquals(space.name, retrieved?.name)
    }

    @Test
    fun getSpaceById_withWrongWorkspace_returnsNull() = runBlocking {
        // Given
        val space = createTestSpace(workspaceId1, "Personal", "home")
        spaceDao.insert(space)

        // When - Try to get with different workspace ID (data isolation)
        val retrieved = spaceDao.getSpaceById(workspaceId2, space.id)

        // Then - Should return null (data isolation enforced)
        assertNull(retrieved)
    }

    @Test
    fun getSpaceByIdFlow_reactsToUpdates() = runBlocking {
        // Given
        val space = createTestSpace(workspaceId1, "Personal", "home")
        spaceDao.insert(space)

        // When - Get initial value
        val initial = spaceDao.getSpaceByIdFlow(workspaceId1, space.id).first()

        // Then - Should exist
        assertNotNull(initial)
        assertEquals("Personal", initial?.name)

        // When - Update the space
        val updated = space.copy(name = "Personal Updated", updatedAt = System.currentTimeMillis())
        spaceDao.update(updated)

        // Then - Flow should emit updated value
        val afterUpdate = spaceDao.getSpaceByIdFlow(workspaceId1, space.id).first()
        assertEquals("Personal Updated", afterUpdate?.name)
    }

    @Test
    fun getSpaceByName_findsDefaultSpace() = runBlocking {
        // Given
        val personalSpace = createTestSpace(workspaceId1, "Personal", "home")
        val workSpace = createTestSpace(workspaceId1, "Work", "work")
        spaceDao.insertAll(listOf(personalSpace, workSpace))

        // When
        val found = spaceDao.getSpaceByName(workspaceId1, "Personal")

        // Then
        assertNotNull(found)
        assertEquals(personalSpace.id, found?.id)
        assertEquals("Personal", found?.name)
    }

    @Test
    fun getSpaceByName_withWrongWorkspace_returnsNull() = runBlocking {
        // Given
        val space = createTestSpace(workspaceId1, "Personal", "home")
        spaceDao.insert(space)

        // When - Try to find in different workspace
        val found = spaceDao.getSpaceByName(workspaceId2, "Personal")

        // Then - Should return null (data isolation)
        assertNull(found)
    }

    @Test
    fun updateSpace_modifiesExistingRecord() = runBlocking {
        // Given
        val space = createTestSpace(workspaceId1, "Personal", "home")
        spaceDao.insert(space)

        // When - Update name and icon
        val updated = space.copy(
            name = "Personal Updated",
            icon = "star",
            updatedAt = System.currentTimeMillis()
        )
        spaceDao.update(updated)

        // Then
        val retrieved = spaceDao.getSpaceById(workspaceId1, space.id)
        assertEquals("Personal Updated", retrieved?.name)
        assertEquals("star", retrieved?.icon)
    }

    @Test
    fun insertWithOnConflictReplace_updatesExistingRecord() = runBlocking {
        // Given
        val space = createTestSpace(workspaceId1, "Personal", "home")
        spaceDao.insert(space)

        // When - Insert same ID with different data
        val updated = space.copy(name = "Personal Updated", icon = "star")
        spaceDao.insert(updated)

        // Then - Should replace existing record
        val spaces = spaceDao.getSpacesByWorkspace(workspaceId1).first()
        assertEquals(1, spaces.size)
        assertEquals("Personal Updated", spaces[0].name)
        assertEquals("star", spaces[0].icon)
    }

    @Test
    fun deleteSpace_removesRecord() = runBlocking {
        // Given
        val space = createTestSpace(workspaceId1, "Custom", "star")
        spaceDao.insert(space)
        assertEquals(1, spaceDao.countByWorkspace(workspaceId1))

        // When
        spaceDao.delete(space)

        // Then
        assertEquals(0, spaceDao.countByWorkspace(workspaceId1))
    }

    @Test
    fun deleteById_removesCorrectSpace() = runBlocking {
        // Given
        val space1 = createTestSpace(workspaceId1, "Personal", "home")
        val space2 = createTestSpace(workspaceId1, "Work", "work")
        spaceDao.insertAll(listOf(space1, space2))

        // When - Delete space1
        spaceDao.deleteById(workspaceId1, space1.id)

        // Then - Only space2 should remain
        val spaces = spaceDao.getSpacesByWorkspace(workspaceId1).first()
        assertEquals(1, spaces.size)
        assertEquals(space2.id, spaces[0].id)
    }

    @Test
    fun deleteByWorkspace_removesAllSpacesInWorkspace() = runBlocking {
        // Given
        val space1 = createTestSpace(workspaceId1, "Personal", "home")
        val space2 = createTestSpace(workspaceId1, "Work", "work")
        val space3 = createTestSpace(workspaceId2, "Personal", "home")
        spaceDao.insertAll(listOf(space1, space2, space3))

        // When - Delete all spaces in workspace1
        spaceDao.deleteByWorkspace(workspaceId1)

        // Then - Workspace1 should have no spaces
        assertEquals(0, spaceDao.countByWorkspace(workspaceId1))

        // Then - Workspace2 should still have its space
        assertEquals(1, spaceDao.countByWorkspace(workspaceId2))
    }

    @Test
    fun countByWorkspace_returnsCorrectCount() = runBlocking {
        // Given
        val space1 = createTestSpace(workspaceId1, "Personal", "home")
        val space2 = createTestSpace(workspaceId1, "Work", "work")
        val space3 = createTestSpace(workspaceId1, "Custom", "star")
        spaceDao.insertAll(listOf(space1, space2, space3))

        // When
        val count = spaceDao.countByWorkspace(workspaceId1)

        // Then
        assertEquals(3, count)
    }

    @Test
    fun exists_returnsTrueForExistingSpace() = runBlocking {
        // Given
        val space = createTestSpace(workspaceId1, "Personal", "home")
        spaceDao.insert(space)

        // When
        val exists = spaceDao.exists(workspaceId1, space.id)

        // Then
        assertTrue(exists)
    }

    @Test
    fun exists_returnsFalseForNonExistingSpace() = runBlocking {
        // Given - No spaces inserted
        val randomId = UUID.randomUUID().toString()

        // When
        val exists = spaceDao.exists(workspaceId1, randomId)

        // Then
        assertFalse(exists)
    }

    @Test
    fun exists_returnsFalseForWrongWorkspace() = runBlocking {
        // Given
        val space = createTestSpace(workspaceId1, "Personal", "home")
        spaceDao.insert(space)

        // When - Check existence in different workspace
        val exists = spaceDao.exists(workspaceId2, space.id)

        // Then - Should return false (data isolation)
        assertFalse(exists)
    }

    @Test
    fun foreignKey_cascade_deletesSpacesWhenWorkspaceDeleted() = runBlocking {
        // Given
        val space = createTestSpace(workspaceId1, "Personal", "home")
        spaceDao.insert(space)
        assertEquals(1, spaceDao.countByWorkspace(workspaceId1))

        // When - Delete workspace (cascade should delete spaces)
        workspaceDao.delete(testWorkspace1)

        // Then - Spaces should be deleted by cascade
        assertEquals(0, spaceDao.countByWorkspace(workspaceId1))
    }

    // Helper method to create test spaces
    private fun createTestSpace(
        workspaceId: String,
        name: String,
        icon: String,
        createdAt: Long = System.currentTimeMillis()
    ): SpaceEntity {
        return SpaceEntity(
            id = UUID.randomUUID().toString(),
            workspaceId = workspaceId,
            name = name,
            icon = icon,
            createdBy = userId,
            createdAt = createdAt,
            updatedAt = createdAt,
            lastSyncedAt = null
        )
    }
}
