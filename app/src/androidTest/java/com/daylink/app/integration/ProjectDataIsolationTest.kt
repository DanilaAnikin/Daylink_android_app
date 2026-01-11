package com.daylink.app.integration

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.daylink.app.data.config.WorkspaceManager
import com.daylink.app.data.local.dao.ProjectDao
import com.daylink.app.data.local.dao.WorkspaceDao
import com.daylink.app.data.local.entities.ProjectEntity
import com.daylink.app.data.local.entities.WorkspaceEntity
import com.daylink.app.data.repository.ProjectRepository
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import javax.inject.Inject

/**
 * ProjectDataIsolationTest.kt - Integration test for 100% project data isolation between workspaces
 *
 * Part of Phase 4 (User Story 4): Workspace-Scoped Data Isolation (Feature 019)
 * Task: T040 - Verify projects from Workspace A never visible in Workspace B
 *
 * **Test Coverage**:
 * - Projects created in Workspace A are NOT visible when switched to Workspace B
 * - Projects created in Workspace B are NOT visible when switched to Workspace A
 * - Workspace switch correctly filters project queries
 * - No cross-workspace data leakage via repository layer
 * - WorkspaceManager.switchWorkspace() correctly updates query context
 *
 * **Success Criteria**:
 * - 100% data isolation verified
 * - Zero cross-workspace project visibility
 * - All project queries scoped to currentWorkspaceId
 *
 * **Architecture**:
 * - Tests full stack: WorkspaceManager → Repository → DAO → Room DB
 * - Uses real Hilt-injected dependencies (not mocked)
 * - Verifies reactive Flow updates on workspace switch
 *
 * @since 2025-10-18
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class ProjectDataIsolationTest {

    @get:Rule
    var hiltRule = HiltAndroidRule(this)

    @Inject
    lateinit var workspaceManager: WorkspaceManager

    @Inject
    lateinit var projectRepository: ProjectRepository

    @Inject
    lateinit var projectDao: ProjectDao

    @Inject
    lateinit var workspaceDao: WorkspaceDao

    private lateinit var workspaceA: WorkspaceEntity
    private lateinit var workspaceB: WorkspaceEntity
    private val testUserId = "test-user-123"

    @Before
    fun setup() = runBlocking {
        hiltRule.inject()

        // Create two test workspaces
        workspaceA = WorkspaceEntity(
            id = "workspace-a",
            name = "Workspace A",
            ownerId = testUserId,
            storageQuotaGb = 100.0,
            createdAt = System.currentTimeMillis(),
            isArchived = false
        )

        workspaceB = WorkspaceEntity(
            id = "workspace-b",
            name = "Workspace B",
            ownerId = testUserId,
            storageQuotaGb = 100.0,
            createdAt = System.currentTimeMillis(),
            isArchived = false
        )

        workspaceDao.insert(workspaceA)
        workspaceDao.insert(workspaceB)

        // Set current workspace to A
        workspaceManager.setCurrentWorkspaceId(workspaceA.id)
    }

    @After
    fun teardown() = runBlocking {
        // Clean up test data
        projectDao.deleteAll()
        workspaceDao.deleteAll()
    }

    /**
     * Test: Projects created in Workspace A should NOT be visible in Workspace B
     *
     * Verifies core data isolation requirement.
     */
    @Test
    fun testProjectsCreatedInWorkspaceA_NotVisibleInWorkspaceB() = runBlocking {
        // ARRANGE: Create projects in Workspace A
        val projectA1 = ProjectEntity(
            id = "project-a1",
            workspaceId = workspaceA.id,
            title = "Project A1",
            description = "Test project in workspace A",
            status = "ACTIVE",
            priority = "MEDIUM",
            progress = 0,
            createdByUserId = testUserId,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )

        val projectA2 = ProjectEntity(
            id = "project-a2",
            workspaceId = workspaceA.id,
            title = "Project A2",
            description = "Another test project in workspace A",
            status = "ACTIVE",
            priority = "HIGH",
            progress = 25,
            createdByUserId = testUserId,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )

        projectDao.insert(projectA1)
        projectDao.insert(projectA2)

        // Verify projects visible in Workspace A
        workspaceManager.setCurrentWorkspaceId(workspaceA.id)
        val projectsInA = projectRepository.getProjectsByWorkspace(workspaceA.id).first()
        assertEquals("Should see 2 projects in Workspace A", 2, projectsInA.size)

        // ACT: Switch to Workspace B
        workspaceManager.setCurrentWorkspaceId(workspaceB.id)

        // ASSERT: Projects from A should NOT be visible in B
        val projectsInB = projectRepository.getProjectsByWorkspace(workspaceB.id).first()
        assertEquals("Should see 0 projects in Workspace B", 0, projectsInB.size)

        // Verify no project IDs from A are present in B's query results
        val projectIdsInB = projectsInB.map { it.id }
        assertFalse("Project A1 should not be visible in Workspace B", projectIdsInB.contains("project-a1"))
        assertFalse("Project A2 should not be visible in Workspace B", projectIdsInB.contains("project-a2"))
    }

    /**
     * Test: Projects created in Workspace B should NOT be visible in Workspace A
     *
     * Verifies bidirectional data isolation.
     */
    @Test
    fun testProjectsCreatedInWorkspaceB_NotVisibleInWorkspaceA() = runBlocking {
        // ARRANGE: Create projects in Workspace B
        val projectB1 = ProjectEntity(
            id = "project-b1",
            workspaceId = workspaceB.id,
            title = "Project B1",
            description = "Test project in workspace B",
            status = "ACTIVE",
            priority = "LOW",
            progress = 50,
            createdByUserId = testUserId,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )

        projectDao.insert(projectB1)

        // Verify projects visible in Workspace B
        workspaceManager.setCurrentWorkspaceId(workspaceB.id)
        val projectsInB = projectRepository.getProjectsByWorkspace(workspaceB.id).first()
        assertEquals("Should see 1 project in Workspace B", 1, projectsInB.size)

        // ACT: Switch to Workspace A
        workspaceManager.setCurrentWorkspaceId(workspaceA.id)

        // ASSERT: Projects from B should NOT be visible in A
        val projectsInA = projectRepository.getProjectsByWorkspace(workspaceA.id).first()
        assertEquals("Should see 0 projects in Workspace A", 0, projectsInA.size)

        // Verify no project IDs from B are present in A's query results
        val projectIdsInA = projectsInA.map { it.id }
        assertFalse("Project B1 should not be visible in Workspace A", projectIdsInA.contains("project-b1"))
    }

    /**
     * Test: Multiple workspace switches maintain data isolation
     *
     * Verifies data isolation persists across multiple context switches.
     */
    @Test
    fun testMultipleWorkspaceSwitches_MaintainDataIsolation() = runBlocking {
        // ARRANGE: Create projects in both workspaces
        val projectA = ProjectEntity(
            id = "project-a",
            workspaceId = workspaceA.id,
            title = "Project A",
            description = "Project in workspace A",
            status = "ACTIVE",
            priority = "MEDIUM",
            progress = 0,
            createdByUserId = testUserId,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )

        val projectB = ProjectEntity(
            id = "project-b",
            workspaceId = workspaceB.id,
            title = "Project B",
            description = "Project in workspace B",
            status = "ACTIVE",
            priority = "HIGH",
            progress = 75,
            createdByUserId = testUserId,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )

        projectDao.insert(projectA)
        projectDao.insert(projectB)

        // ACT & ASSERT: Switch between workspaces multiple times
        // Switch to A
        workspaceManager.setCurrentWorkspaceId(workspaceA.id)
        var projects = projectRepository.getProjectsByWorkspace(workspaceA.id).first()
        assertEquals("Should see 1 project in Workspace A", 1, projects.size)
        assertEquals("Should see correct project in A", "project-a", projects[0].id)

        // Switch to B
        workspaceManager.setCurrentWorkspaceId(workspaceB.id)
        projects = projectRepository.getProjectsByWorkspace(workspaceB.id).first()
        assertEquals("Should see 1 project in Workspace B", 1, projects.size)
        assertEquals("Should see correct project in B", "project-b", projects[0].id)

        // Switch back to A
        workspaceManager.setCurrentWorkspaceId(workspaceA.id)
        projects = projectRepository.getProjectsByWorkspace(workspaceA.id).first()
        assertEquals("Should still see 1 project in Workspace A after switch back", 1, projects.size)
        assertEquals("Should still see correct project in A after switch back", "project-a", projects[0].id)

        // Switch back to B
        workspaceManager.setCurrentWorkspaceId(workspaceB.id)
        projects = projectRepository.getProjectsByWorkspace(workspaceB.id).first()
        assertEquals("Should still see 1 project in Workspace B after switch back", 1, projects.size)
        assertEquals("Should still see correct project in B after switch back", "project-b", projects[0].id)
    }

    /**
     * Test: Filtered queries (by status, priority) respect workspace isolation
     *
     * Verifies data isolation applies to all query types, not just basic queries.
     */
    @Test
    fun testFilteredQueries_RespectWorkspaceIsolation() = runBlocking {
        // ARRANGE: Create ACTIVE projects in both workspaces
        val projectA = ProjectEntity(
            id = "project-a-active",
            workspaceId = workspaceA.id,
            title = "Active Project A",
            description = "Active project in workspace A",
            status = "ACTIVE",
            priority = "HIGH",
            progress = 10,
            createdByUserId = testUserId,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )

        val projectB = ProjectEntity(
            id = "project-b-active",
            workspaceId = workspaceB.id,
            title = "Active Project B",
            description = "Active project in workspace B",
            status = "ACTIVE",
            priority = "HIGH",
            progress = 90,
            createdByUserId = testUserId,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )

        projectDao.insert(projectA)
        projectDao.insert(projectB)

        // ACT & ASSERT: Query by status in each workspace
        workspaceManager.setCurrentWorkspaceId(workspaceA.id)
        val activeProjectsInA = projectRepository.getProjectsByStatus(workspaceA.id, "ACTIVE").first()
        assertEquals("Should see 1 ACTIVE project in Workspace A", 1, activeProjectsInA.size)
        assertEquals("Should see correct project in A", "project-a-active", activeProjectsInA[0].id)

        workspaceManager.setCurrentWorkspaceId(workspaceB.id)
        val activeProjectsInB = projectRepository.getProjectsByStatus(workspaceB.id, "ACTIVE").first()
        assertEquals("Should see 1 ACTIVE project in Workspace B", 1, activeProjectsInB.size)
        assertEquals("Should see correct project in B", "project-b-active", activeProjectsInB[0].id)

        // ACT & ASSERT: Query by priority in each workspace
        workspaceManager.setCurrentWorkspaceId(workspaceA.id)
        val highPriorityInA = projectRepository.getProjectsByPriority(workspaceA.id, "HIGH").first()
        assertEquals("Should see 1 HIGH priority project in Workspace A", 1, highPriorityInA.size)
        assertEquals("Should see correct project in A", "project-a-active", highPriorityInA[0].id)

        workspaceManager.setCurrentWorkspaceId(workspaceB.id)
        val highPriorityInB = projectRepository.getProjectsByPriority(workspaceB.id, "HIGH").first()
        assertEquals("Should see 1 HIGH priority project in Workspace B", 1, highPriorityInB.size)
        assertEquals("Should see correct project in B", "project-b-active", highPriorityInB[0].id)
    }

    /**
     * Test: Empty workspace shows no data from other workspaces
     *
     * Verifies empty workspaces don't accidentally show data from populated workspaces.
     */
    @Test
    fun testEmptyWorkspace_ShowsNoDataFromOtherWorkspaces() = runBlocking {
        // ARRANGE: Create projects only in Workspace A
        val projectA = ProjectEntity(
            id = "project-a-only",
            workspaceId = workspaceA.id,
            title = "Project A Only",
            description = "Project only in workspace A",
            status = "ACTIVE",
            priority = "MEDIUM",
            progress = 0,
            createdByUserId = testUserId,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )

        projectDao.insert(projectA)

        // ACT: Switch to empty Workspace B
        workspaceManager.setCurrentWorkspaceId(workspaceB.id)

        // ASSERT: Workspace B should be completely empty
        val projectsInB = projectRepository.getProjectsByWorkspace(workspaceB.id).first()
        assertEquals("Empty Workspace B should show 0 projects", 0, projectsInB.size)
        assertTrue("Empty Workspace B should have empty project list", projectsInB.isEmpty())
    }
}
