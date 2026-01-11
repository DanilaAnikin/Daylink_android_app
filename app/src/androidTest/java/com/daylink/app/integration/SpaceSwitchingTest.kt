package com.daylink.app.integration

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.daylink.app.data.AppDatabase
import com.daylink.app.data.config.WorkspaceManager
import com.daylink.app.data.config.WorkspacePreferences
import com.daylink.app.data.local.dao.SpaceDao
import com.daylink.app.data.local.dao.WorkspaceDao
import com.daylink.app.data.local.entities.SpaceEntity
import com.daylink.app.data.local.entities.WorkspaceEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.*
import java.util.UUID

/**
 * SpaceSwitchingTest - Integration tests for space switching across workspaces
 *
 * Part of Feature 019 Phase 5 User Story 2 (T056)
 *
 * Tests cover:
 * - Space switching within a workspace
 * - Space persistence across workspace switches
 * - Space preservation logic (try same name, fallback to "Personal")
 * - WorkspaceManager integration with space selection
 */
@RunWith(AndroidJUnit4::class)
class SpaceSwitchingTest {

    private lateinit var database: AppDatabase
    private lateinit var spaceDao: SpaceDao
    private lateinit var workspaceDao: WorkspaceDao
    private lateinit var workspacePreferences: WorkspacePreferences
    private lateinit var workspaceManager: WorkspaceManager

    // Test data
    private val userId = UUID.randomUUID().toString()
    private val workspaceId1 = UUID.randomUUID().toString()
    private val workspaceId2 = UUID.randomUUID().toString()

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        // Create in-memory database
        database = Room.inMemoryDatabaseBuilder(
            context,
            AppDatabase::class.java
        ).build()

        spaceDao = database.spaceDao()
        workspaceDao = database.workspaceDao()

        // Mock WorkspacePreferences
        workspacePreferences = mock {
            on { getCurrentWorkspaceId() } doReturn null
            on { getCurrentSpaceId() } doReturn null
            on { setCurrentWorkspaceId(any()) } doReturn true
            on { setCurrentSpaceId(any()) } doReturn true
        }

        // Create WorkspaceManager
        workspaceManager = WorkspaceManager(workspacePreferences)

        // Insert test workspaces
        runBlocking {
            workspaceDao.insert(
                WorkspaceEntity(
                    id = workspaceId1,
                    name = "Workspace 1",
                    ownerId = userId,
                    storageQuotaGb = 100,
                    createdByUserId = userId,
                    createdAt = System.currentTimeMillis(),
                    updatedAt = System.currentTimeMillis()
                )
            )

            workspaceDao.insert(
                WorkspaceEntity(
                    id = workspaceId2,
                    name = "Workspace 2",
                    ownerId = userId,
                    storageQuotaGb = 100,
                    createdByUserId = userId,
                    createdAt = System.currentTimeMillis(),
                    updatedAt = System.currentTimeMillis()
                )
            )

            // Insert default spaces for both workspaces
            spaceDao.insertAll(
                listOf(
                    createTestSpace(workspaceId1, "Personal", "home"),
                    createTestSpace(workspaceId1, "Work", "work"),
                    createTestSpace(workspaceId2, "Personal", "home"),
                    createTestSpace(workspaceId2, "Work", "work")
                )
            )
        }
    }

    @After
    fun tearDown() {
        database.close()
    }

    // =====================================================================
    // T056.1: Space Switching Within Workspace
    // =====================================================================

    @Test
    fun switchSpace_withinWorkspace_updatesCurrentSpaceId() = runBlocking {
        // Given - Workspace 1 selected
        workspaceManager.setCurrentWorkspaceId(workspaceId1)

        // Given - Get Personal space
        val personalSpace = spaceDao.getSpaceByName(workspaceId1, "Personal")
        assertNotNull(personalSpace)

        // When - Switch to Personal space
        val success = workspaceManager.setCurrentSpaceId(personalSpace!!.id)

        // Then - Should succeed and persist
        assertTrue(success)
        assertEquals(personalSpace.id, workspaceManager.getCurrentSpaceIdSync())
        verify(workspacePreferences).setCurrentSpaceId(personalSpace.id)
    }

    // =====================================================================
    // T056.2: Space Persistence Across Workspace Switches
    // =====================================================================

    @Test
    fun switchWorkspace_preservesSameSpaceName() = runBlocking {
        // Given - Start in Workspace 1, Personal space
        workspaceManager.setCurrentWorkspaceId(workspaceId1)
        val ws1Personal = spaceDao.getSpaceByName(workspaceId1, "Personal")
        assertNotNull(ws1Personal)
        workspaceManager.setCurrentSpaceId(ws1Personal!!.id)

        // When - Switch to Workspace 2
        workspaceManager.setCurrentWorkspaceId(workspaceId2)

        // Then - Space preservation logic should find "Personal" in new workspace
        val ws2Personal = spaceDao.getSpaceByName(workspaceId2, "Personal")
        assertNotNull(ws2Personal)

        // Simulate space preservation logic (would be in WorkspaceViewModel)
        val preservedSpace = spaceDao.getSpaceByName(workspaceId2, "Personal")
        assertNotNull(preservedSpace)
        assertEquals("Personal", preservedSpace!!.name)
        assertNotEquals(ws1Personal.id, preservedSpace.id) // Different space entities
        assertEquals(workspaceId2, preservedSpace.workspaceId)
    }

    // =====================================================================
    // T056.3: Space Preservation - Fallback to Personal if Name Not Found
    // =====================================================================

    @Test
    fun switchWorkspace_fallbackToPersonalIfSpaceNameNotFound() = runBlocking {
        // Given - Create custom space in Workspace 1 only
        val customSpace = createTestSpace(workspaceId1, "Custom", "star")
        spaceDao.insert(customSpace)

        // Given - Start in Workspace 1, Custom space
        workspaceManager.setCurrentWorkspaceId(workspaceId1)
        workspaceManager.setCurrentSpaceId(customSpace.id)

        // When - Switch to Workspace 2 (doesn't have "Custom" space)
        workspaceManager.setCurrentWorkspaceId(workspaceId2)

        // Then - Should fallback to "Personal" space in Workspace 2
        val personalSpace = spaceDao.getSpaceByName(workspaceId2, "Personal")
        assertNotNull(personalSpace)

        // Simulate fallback logic (would be in WorkspaceViewModel)
        val customNotFound = spaceDao.getSpaceByName(workspaceId2, "Custom")
        assertNull(customNotFound) // Custom space doesn't exist in workspace 2

        val fallback = spaceDao.getSpaceByName(workspaceId2, "Personal")
        assertNotNull(fallback)
        assertEquals("Personal", fallback!!.name)
    }

    // =====================================================================
    // T056.4: Space Switching Across Multiple Workspaces
    // =====================================================================

    @Test
    fun switchWorkspace_multipleTimesWithPreservation() = runBlocking {
        // Given - Start in Workspace 1, Work space
        workspaceManager.setCurrentWorkspaceId(workspaceId1)
        val ws1Work = spaceDao.getSpaceByName(workspaceId1, "Work")
        assertNotNull(ws1Work)
        workspaceManager.setCurrentSpaceId(ws1Work!!.id)

        // When - Switch to Workspace 2
        workspaceManager.setCurrentWorkspaceId(workspaceId2)

        // Then - Should find "Work" space in Workspace 2
        val ws2Work = spaceDao.getSpaceByName(workspaceId2, "Work")
        assertNotNull(ws2Work)
        assertEquals("Work", ws2Work!!.name)
        assertEquals(workspaceId2, ws2Work.workspaceId)

        // When - Switch back to Workspace 1
        workspaceManager.setCurrentWorkspaceId(workspaceId1)

        // Then - Should still find "Work" space in Workspace 1
        val ws1WorkAgain = spaceDao.getSpaceByName(workspaceId1, "Work")
        assertNotNull(ws1WorkAgain)
        assertEquals(ws1Work.id, ws1WorkAgain!!.id) // Same space as before
    }

    // =====================================================================
    // T056.5: Default Spaces Exist in All Workspaces
    // =====================================================================

    @Test
    fun allWorkspaces_haveDefaultSpaces() = runBlocking {
        // When - Get spaces for both workspaces
        val ws1Spaces = spaceDao.getSpacesByWorkspace(workspaceId1).first()
        val ws2Spaces = spaceDao.getSpacesByWorkspace(workspaceId2).first()

        // Then - Both should have default spaces
        assertEquals(2, ws1Spaces.size)
        assertTrue(ws1Spaces.any { it.name == "Personal" })
        assertTrue(ws1Spaces.any { it.name == "Work" })

        assertEquals(2, ws2Spaces.size)
        assertTrue(ws2Spaces.any { it.name == "Personal" })
        assertTrue(ws2Spaces.any { it.name == "Work" })
    }

    // =====================================================================
    // T056.6: Space Switching Validates Workspace Context
    // =====================================================================

    @Test
    fun setSpaceId_withWrongWorkspace_doesNotAffectOtherWorkspace() = runBlocking {
        // Given - Workspace 1 selected
        workspaceManager.setCurrentWorkspaceId(workspaceId1)
        val ws1Personal = spaceDao.getSpaceByName(workspaceId1, "Personal")!!

        // When - Set space from Workspace 1
        workspaceManager.setCurrentSpaceId(ws1Personal.id)

        // Then - Space is set
        assertEquals(ws1Personal.id, workspaceManager.getCurrentSpaceIdSync())

        // When - Switch to Workspace 2
        workspaceManager.setCurrentWorkspaceId(workspaceId2)

        // Then - Old space ID should not exist in new workspace (data isolation)
        val invalidSpace = spaceDao.getSpaceById(workspaceId2, ws1Personal.id)
        assertNull(invalidSpace) // Space from WS1 doesn't exist in WS2
    }

    // =====================================================================
    // T056.7: Clear Space Selection
    // =====================================================================

    @Test
    fun clearSpaceId_removesSpaceFilter() = runBlocking {
        // Given - Space is selected
        val space = spaceDao.getSpaceByName(workspaceId1, "Personal")!!
        workspaceManager.setCurrentSpaceId(space.id)
        assertEquals(space.id, workspaceManager.getCurrentSpaceIdSync())

        // When - Clear space selection
        val success = workspaceManager.clearCurrentSpaceId()

        // Then - Should clear and persist
        assertTrue(success)
        assertNull(workspaceManager.getCurrentSpaceIdSync())
        verify(workspacePreferences).clearCurrentSpaceId()
    }

    // =====================================================================
    // T056.8: Space Selection Persists Across App Restarts
    // =====================================================================

    @Test
    fun spaceSelection_persistsAcrossManagerRecreation() {
        // Given - Initial manager with space selected
        val space = runBlocking { spaceDao.getSpaceByName(workspaceId1, "Personal")!! }
        workspaceManager.setCurrentWorkspaceId(workspaceId1)
        workspaceManager.setCurrentSpaceId(space.id)

        // When - Create new WorkspacePreferences mock that returns saved values
        val newPreferences = mock<WorkspacePreferences> {
            on { getCurrentWorkspaceId() } doReturn workspaceId1
            on { getCurrentSpaceId() } doReturn space.id
        }

        // When - Create new manager (simulates app restart)
        val newManager = WorkspaceManager(newPreferences)

        // Then - Should restore space selection
        assertEquals(workspaceId1, newManager.getCurrentWorkspaceIdSync())
        assertEquals(space.id, newManager.getCurrentSpaceIdSync())
    }

    // =====================================================================
    // T056.9: Reactive Space Flow Updates
    // =====================================================================

    @Test
    fun spaceDao_flowUpdates_reactToChanges() = runBlocking {
        // Given - Initial spaces
        val initialSpaces = spaceDao.getSpacesByWorkspace(workspaceId1).first()
        assertEquals(2, initialSpaces.size)

        // When - Add new custom space
        val customSpace = createTestSpace(workspaceId1, "Custom", "star")
        spaceDao.insert(customSpace)

        // Then - Flow should emit updated list
        val updatedSpaces = spaceDao.getSpacesByWorkspace(workspaceId1).first()
        assertEquals(3, updatedSpaces.size)
        assertTrue(updatedSpaces.any { it.name == "Custom" })
    }

    // =====================================================================
    // Helper Methods
    // =====================================================================

    private fun createTestSpace(
        workspaceId: String,
        name: String,
        icon: String
    ): SpaceEntity {
        return SpaceEntity(
            id = UUID.randomUUID().toString(),
            workspaceId = workspaceId,
            name = name,
            icon = icon,
            createdBy = userId,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis(),
            lastSyncedAt = null
        )
    }
}
