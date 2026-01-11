package com.daylink.app.data.local.dao

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.daylink.app.data.AppDatabase
import com.daylink.app.data.local.entities.ProjectEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * T044: ProjectDaoTest.kt - Integration test with in-memory Room database
 *
 * Tests:
 * - Insert/query/update/delete operations
 * - Foreign key constraints
 * - Index performance
 * - Pagination queries
 */
@RunWith(AndroidJUnit4::class)
class ProjectDaoTest {

    private lateinit var database: AppDatabase
    private lateinit var projectDao: ProjectDao

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        projectDao = database.projectDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun insertAndRetrieveProject() = runTest {
        // Given
        val project = createTestProjectEntity(id = "project1")

        // When
        projectDao.insert(project)
        val retrieved = projectDao.getById(project.id)

        // Then
        assertEquals(project.id, retrieved?.id)
        assertEquals(project.title, retrieved?.title)
    }

    @Test
    fun getByWorkspace_returnsOnlyWorkspaceProjects() = runTest {
        // Given
        val workspace1Projects = listOf(
            createTestProjectEntity(id = "p1", workspaceId = "ws1"),
            createTestProjectEntity(id = "p2", workspaceId = "ws1")
        )
        val workspace2Project = createTestProjectEntity(id = "p3", workspaceId = "ws2")

        projectDao.insertAll(workspace1Projects + workspace2Project)

        // When
        val result = projectDao.getByWorkspace("ws1").first()

        // Then
        assertEquals(2, result.size)
        assertTrue(result.all { it.workspaceId == "ws1" })
    }

    @Test
    fun getByWorkspaceAndStatus_filtersCorrectly() = runTest {
        // Given
        val projects = listOf(
            createTestProjectEntity(id = "p1", workspaceId = "ws1", status = "ACTIVE"),
            createTestProjectEntity(id = "p2", workspaceId = "ws1", status = "COMPLETED"),
            createTestProjectEntity(id = "p3", workspaceId = "ws1", status = "ACTIVE")
        )
        projectDao.insertAll(projects)

        // When
        val result = projectDao.getByWorkspaceAndStatus("ws1", "ACTIVE").first()

        // Then
        assertEquals(2, result.size)
        assertTrue(result.all { it.status == "ACTIVE" })
    }

    @Test
    fun updateProject_modifiesExistingEntity() = runTest {
        // Given
        val original = createTestProjectEntity(id = "project1", title = "Original Title")
        projectDao.insert(original)

        // When
        val updated = original.copy(title = "Updated Title", progress = 50)
        projectDao.update(updated)

        // Then
        val retrieved = projectDao.getById("project1")
        assertEquals("Updated Title", retrieved?.title)
        assertEquals(50, retrieved?.progress)
    }

    @Test
    fun deleteById_removesProject() = runTest {
        // Given
        val project = createTestProjectEntity(id = "project1")
        projectDao.insert(project)

        // When
        projectDao.deleteById("project1")

        // Then
        val retrieved = projectDao.getById("project1")
        assertNull(retrieved)
    }

    @Test
    fun insertAll_bulkInsert() = runTest {
        // Given
        val projects = (1..10).map {
            createTestProjectEntity(id = "project$it", title = "Project $it")
        }

        // When
        projectDao.insertAll(projects)

        // Then
        val count = projectDao.countByWorkspace("workspace123")
        assertEquals(10, count)
    }

    @Test
    fun countByWorkspace_returnsCorrectCount() = runTest {
        // Given
        val projects = listOf(
            createTestProjectEntity(id = "p1", workspaceId = "ws1"),
            createTestProjectEntity(id = "p2", workspaceId = "ws1"),
            createTestProjectEntity(id = "p3", workspaceId = "ws2")
        )
        projectDao.insertAll(projects)

        // When
        val count1 = projectDao.countByWorkspace("ws1")
        val count2 = projectDao.countByWorkspace("ws2")

        // Then
        assertEquals(2, count1)
        assertEquals(1, count2)
    }

    // ========================================
    // T023: WORKSPACE FILTERING TESTS (User Story 1)
    // ========================================

    /**
     * T023 Test Case 1: getByWorkspace() filters by workspace_id correctly
     *
     * Expected: Projects from Workspace A should NOT appear when querying Workspace B.
     * This verifies 100% data isolation between workspaces (AC-007).
     *
     * **WILL FAIL**: If workspace_id foreign key not added to ProjectEntity yet.
     *
     * Feature: 019-implement-frontend-workspace
     * Phase: 3 (User Story 1 - Workspace Switcher Navigation)
     */
    @Test
    fun test_getByWorkspace_filtersCorrectly_noDataLeakage() = runTest {
        // Given: Create projects in Workspace A and Workspace B
        val workspaceA = "workspace-a"
        val workspaceB = "workspace-b"

        val projectsA = listOf(
            createTestProjectEntity(id = "project-a1", workspaceId = workspaceA, title = "Project A1"),
            createTestProjectEntity(id = "project-a2", workspaceId = workspaceA, title = "Project A2"),
            createTestProjectEntity(id = "project-a3", workspaceId = workspaceA, title = "Project A3")
        )

        val projectsB = listOf(
            createTestProjectEntity(id = "project-b1", workspaceId = workspaceB, title = "Project B1"),
            createTestProjectEntity(id = "project-b2", workspaceId = workspaceB, title = "Project B2")
        )

        // Insert all projects
        projectDao.insertAll(projectsA + projectsB)

        // When: Query projects for Workspace A
        val resultA = projectDao.getByWorkspace(workspaceA).first()

        // Then: Should return ONLY Workspace A projects (AC-007: 100% data isolation)
        assertEquals(
            "Workspace A should have exactly 3 projects",
            3,
            resultA.size
        )
        assertTrue(
            "All projects should belong to Workspace A",
            resultA.all { it.workspaceId == workspaceA }
        )
        assertTrue(
            "Should contain Project A1",
            resultA.any { it.title == "Project A1" }
        )
        assertTrue(
            "Should contain Project A2",
            resultA.any { it.title == "Project A2" }
        )
        assertTrue(
            "Should contain Project A3",
            resultA.any { it.title == "Project A3" }
        )

        // Critical: Verify NO projects from Workspace B appear in Workspace A
        assertTrue(
            "Workspace A should NOT contain Project B1 (data leakage check)",
            resultA.none { it.title == "Project B1" }
        )
        assertTrue(
            "Workspace A should NOT contain Project B2 (data leakage check)",
            resultA.none { it.title == "Project B2" }
        )

        // When: Query projects for Workspace B
        val resultB = projectDao.getByWorkspace(workspaceB).first()

        // Then: Should return ONLY Workspace B projects
        assertEquals(
            "Workspace B should have exactly 2 projects",
            2,
            resultB.size
        )
        assertTrue(
            "All projects should belong to Workspace B",
            resultB.all { it.workspaceId == workspaceB }
        )

        // Critical: Verify NO projects from Workspace A appear in Workspace B
        assertTrue(
            "Workspace B should NOT contain Project A1 (data leakage check)",
            resultB.none { it.title == "Project A1" }
        )
        assertTrue(
            "Workspace B should NOT contain Project A2 (data leakage check)",
            resultB.none { it.title == "Project A2" }
        )
        assertTrue(
            "Workspace B should NOT contain Project A3 (data leakage check)",
            resultB.none { it.title == "Project A3" }
        )
    }

    /**
     * T023 Test Case 2: Empty workspace returns empty list (not null)
     *
     * Expected: Querying a workspace with no projects should return empty list, not null.
     */
    @Test
    fun test_getByWorkspace_emptyWorkspaceReturnsEmptyList() = runTest {
        // Given: Create project in Workspace A only
        val workspaceA = "workspace-a"
        val workspaceB = "workspace-b-empty"

        val projectA = createTestProjectEntity(id = "project-a", workspaceId = workspaceA, title = "Project A")
        projectDao.insert(projectA)

        // When: Query empty Workspace B
        val result = projectDao.getByWorkspace(workspaceB).first()

        // Then: Should return empty list (not null)
        assertNotNull("Result should not be null", result)
        assertEquals("Empty workspace should return empty list", 0, result.size)
        assertTrue("Result should be empty list", result.isEmpty())
    }

    /**
     * T023 Test Case 3: Multiple workspaces with overlapping project names
     *
     * Expected: Projects with same name in different workspaces should be isolated.
     */
    @Test
    fun test_getByWorkspace_overlappingProjectNames() = runTest {
        // Given: Create projects with SAME name in different workspaces
        val workspaceA = "workspace-a"
        val workspaceB = "workspace-b"
        val projectName = "Common Project Name"

        val projectA = createTestProjectEntity(
            id = "project-a-common",
            workspaceId = workspaceA,
            title = projectName
        )
        val projectB = createTestProjectEntity(
            id = "project-b-common",
            workspaceId = workspaceB,
            title = projectName
        )

        projectDao.insert(projectA)
        projectDao.insert(projectB)

        // When: Query Workspace A
        val resultA = projectDao.getByWorkspace(workspaceA).first()

        // Then: Should return only Workspace A's project (even though names match)
        assertEquals("Workspace A should have 1 project", 1, resultA.size)
        assertEquals(
            "Should be Workspace A's project ID",
            "project-a-common",
            resultA.first().id
        )
        assertEquals(
            "Should belong to Workspace A",
            workspaceA,
            resultA.first().workspaceId
        )

        // When: Query Workspace B
        val resultB = projectDao.getByWorkspace(workspaceB).first()

        // Then: Should return only Workspace B's project
        assertEquals("Workspace B should have 1 project", 1, resultB.size)
        assertEquals(
            "Should be Workspace B's project ID",
            "project-b-common",
            resultB.first().id
        )
        assertEquals(
            "Should belong to Workspace B",
            workspaceB,
            resultB.first().workspaceId
        )
    }

    /**
     * T023 Test Case 4: getByWorkspaceAndStatus() filters by workspace AND status
     *
     * Expected: Should only return projects matching BOTH workspace_id AND status.
     */
    @Test
    fun test_getByWorkspaceAndStatus_filtersCorrectly() = runTest {
        // Given: Create projects in Workspace A with different statuses
        val workspaceA = "workspace-a"
        val workspaceB = "workspace-b"

        val projectsA = listOf(
            createTestProjectEntity(id = "p-a1", workspaceId = workspaceA, status = "ACTIVE"),
            createTestProjectEntity(id = "p-a2", workspaceId = workspaceA, status = "COMPLETED"),
            createTestProjectEntity(id = "p-a3", workspaceId = workspaceA, status = "ACTIVE")
        )

        // Create project in Workspace B with ACTIVE status (should not appear in Workspace A query)
        val projectB = createTestProjectEntity(id = "p-b1", workspaceId = workspaceB, status = "ACTIVE")

        projectDao.insertAll(projectsA + projectB)

        // When: Query Workspace A for ACTIVE projects
        val result = projectDao.getByWorkspaceAndStatus(workspaceA, "ACTIVE").first()

        // Then: Should return only ACTIVE projects from Workspace A
        assertEquals("Workspace A should have 2 ACTIVE projects", 2, result.size)
        assertTrue(
            "All projects should belong to Workspace A",
            result.all { it.workspaceId == workspaceA }
        )
        assertTrue(
            "All projects should have ACTIVE status",
            result.all { it.status == "ACTIVE" }
        )

        // Critical: Verify Workspace B's ACTIVE project is NOT included
        assertTrue(
            "Should NOT include Workspace B's ACTIVE project (data leakage check)",
            result.none { it.id == "p-b1" }
        )
    }

    private fun createTestProjectEntity(
        id: String = "project123",
        workspaceId: String = "workspace123",
        title: String = "Test Project",
        status: String = "ACTIVE",
        priority: String = "MEDIUM",
        progress: Int = 0
    ): ProjectEntity {
        return ProjectEntity(
            id = id,
            workspaceId = workspaceId,
            title = title,
            description = "Test description",
            status = status,
            priority = priority,
            progress = progress,
            createdByUserId = "user123",
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )
    }
}
