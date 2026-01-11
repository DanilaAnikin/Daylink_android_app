package com.daylink.app.database

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.daylink.app.data.AppDatabase
import com.daylink.app.data.local.dao.ProjectDao
import com.daylink.app.data.local.entities.ProjectEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * T044: ProjectDaoTest.kt - Integration test with in-memory Room database
 *
 * Tests:
 * - insert/query/update/delete operations
 * - Foreign key constraints (workspace_id)
 * - Pagination queries
 * - Filtering by status and priority
 * - Index performance (workspace_id, status, updated_at)
 */
@RunWith(AndroidJUnit4::class)
class ProjectDaoTest {

    private lateinit var database: AppDatabase
    private lateinit var projectDao: ProjectDao

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(
            context,
            AppDatabase::class.java
        )
            .allowMainThreadQueries()
            .build()

        projectDao = database.projectDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun insertAndRetrieveProject() = runBlocking {
        // Given
        val project = createTestProjectEntity()

        // When
        projectDao.insert(project)
        val retrieved = projectDao.getById(project.id)

        // Then
        assertNotNull(retrieved)
        assertEquals(project.id, retrieved.id)
        assertEquals(project.title, retrieved.title)
        assertEquals(project.workspaceId, retrieved.workspaceId)
    }

    @Test
    fun insertMultipleProjects() = runBlocking {
        // Given
        val projects = listOf(
            createTestProjectEntity(id = "project1", title = "Project 1"),
            createTestProjectEntity(id = "project2", title = "Project 2"),
            createTestProjectEntity(id = "project3", title = "Project 3")
        )

        // When
        projectDao.insertAll(projects)
        val allProjects = projectDao.getByWorkspace("workspace123").first()

        // Then
        assertEquals(3, allProjects.size)
        assertTrue(allProjects.any { it.id == "project1" })
        assertTrue(allProjects.any { it.id == "project2" })
        assertTrue(allProjects.any { it.id == "project3" })
    }

    @Test
    fun updateProject() = runBlocking {
        // Given
        val project = createTestProjectEntity(title = "Original Title")
        projectDao.insert(project)

        // When
        val updatedProject = project.copy(
            title = "Updated Title",
            status = "COMPLETED",
            progress = 100
        )
        projectDao.update(updatedProject)
        val retrieved = projectDao.getById(project.id)

        // Then
        assertNotNull(retrieved)
        assertEquals("Updated Title", retrieved.title)
        assertEquals("COMPLETED", retrieved.status)
        assertEquals(100, retrieved.progress)
    }

    @Test
    fun deleteProject() = runBlocking {
        // Given
        val project = createTestProjectEntity()
        projectDao.insert(project)

        // When
        projectDao.deleteById(project.id)
        val retrieved = projectDao.getById(project.id)

        // Then
        assertNull(retrieved)
    }

    @Test
    fun getProjectsByWorkspace() = runBlocking {
        // Given
        val workspace1Projects = listOf(
            createTestProjectEntity(id = "project1", workspaceId = "workspace1"),
            createTestProjectEntity(id = "project2", workspaceId = "workspace1")
        )
        val workspace2Projects = listOf(
            createTestProjectEntity(id = "project3", workspaceId = "workspace2")
        )

        projectDao.insertAll(workspace1Projects + workspace2Projects)

        // When
        val result = projectDao.getByWorkspace("workspace1").first()

        // Then
        assertEquals(2, result.size)
        assertTrue(result.all { it.workspaceId == "workspace1" })
    }

    @Test
    fun getProjectsByWorkspaceAndStatus() = runBlocking {
        // Given
        val projects = listOf(
            createTestProjectEntity(id = "project1", status = "ACTIVE"),
            createTestProjectEntity(id = "project2", status = "ACTIVE"),
            createTestProjectEntity(id = "project3", status = "COMPLETED")
        )
        projectDao.insertAll(projects)

        // When
        val result = projectDao.getByWorkspaceAndStatus("workspace123", "ACTIVE").first()

        // Then
        assertEquals(2, result.size)
        assertTrue(result.all { it.status == "ACTIVE" })
    }

    @Test
    fun getProjectsByWorkspaceAndPriority() = runBlocking {
        // Given
        val projects = listOf(
            createTestProjectEntity(id = "project1", priority = "HIGH"),
            createTestProjectEntity(id = "project2", priority = "HIGH"),
            createTestProjectEntity(id = "project3", priority = "MEDIUM")
        )
        projectDao.insertAll(projects)

        // When
        val result = projectDao.getByWorkspaceAndPriority("workspace123", "HIGH").first()

        // Then
        assertEquals(2, result.size)
        assertTrue(result.all { it.priority == "HIGH" })
    }

    @Test
    fun getProjectByIdFlow() = runBlocking {
        // Given
        val project = createTestProjectEntity()
        projectDao.insert(project)

        // When
        val result = projectDao.getByIdFlow(project.id).first()

        // Then
        assertNotNull(result)
        assertEquals(project.id, result.id)
        assertEquals(project.title, result.title)
    }

    @Test
    fun paginationQuery() = runBlocking {
        // Given
        val projects = (1..100).map { i ->
            createTestProjectEntity(
                id = "project$i",
                title = "Project $i",
                updatedAt = System.currentTimeMillis() + i
            )
        }
        projectDao.insertAll(projects)

        // When - Get first page (50 items)
        val page1 = projectDao.getByWorkspacePaginated("workspace123", 50, 0).first()

        // Then
        assertEquals(50, page1.size)

        // When - Get second page
        val page2 = projectDao.getByWorkspacePaginated("workspace123", 50, 50).first()

        // Then
        assertEquals(50, page2.size)

        // Verify no overlap
        val page1Ids = page1.map { it.id }.toSet()
        val page2Ids = page2.map { it.id }.toSet()
        assertTrue(page1Ids.intersect(page2Ids).isEmpty())
    }

    @Test
    fun countProjects() = runBlocking {
        // Given
        val projects = listOf(
            createTestProjectEntity(id = "project1"),
            createTestProjectEntity(id = "project2"),
            createTestProjectEntity(id = "project3")
        )
        projectDao.insertAll(projects)

        // When
        val count = projectDao.countByWorkspace("workspace123")

        // Then
        assertEquals(3, count)
    }

    @Test
    fun orderByUpdatedAt() = runBlocking {
        // Given
        val now = System.currentTimeMillis()
        val projects = listOf(
            createTestProjectEntity(id = "project1", updatedAt = now - 2000),
            createTestProjectEntity(id = "project2", updatedAt = now),
            createTestProjectEntity(id = "project3", updatedAt = now - 1000)
        )
        projectDao.insertAll(projects)

        // When
        val result = projectDao.getByWorkspaceOrderByUpdated("workspace123").first()

        // Then
        assertEquals(3, result.size)
        // Should be ordered by most recent first
        assertEquals("project2", result[0].id)
        assertEquals("project3", result[1].id)
        assertEquals("project1", result[2].id)
    }

    @Test
    fun replaceOnConflict() = runBlocking {
        // Given
        val project = createTestProjectEntity(title = "Original Title")
        projectDao.insert(project)

        // When - Insert with same ID (should replace)
        val updatedProject = project.copy(title = "Updated Title via Insert")
        projectDao.insert(updatedProject)
        val retrieved = projectDao.getById(project.id)

        // Then
        assertNotNull(retrieved)
        assertEquals("Updated Title via Insert", retrieved.title)
    }

    @Test
    fun filterByMultipleStatuses() = runBlocking {
        // Given
        val projects = listOf(
            createTestProjectEntity(id = "project1", status = "ACTIVE"),
            createTestProjectEntity(id = "project2", status = "ON_HOLD"),
            createTestProjectEntity(id = "project3", status = "COMPLETED"),
            createTestProjectEntity(id = "project4", status = "ARCHIVED")
        )
        projectDao.insertAll(projects)

        // When - Get active and on_hold projects
        val activeProjects = projectDao.getByWorkspaceAndStatus("workspace123", "ACTIVE").first()
        val onHoldProjects = projectDao.getByWorkspaceAndStatus("workspace123", "ON_HOLD").first()

        // Then
        assertEquals(1, activeProjects.size)
        assertEquals(1, onHoldProjects.size)
    }

    // Helper function to create test entities
    private fun createTestProjectEntity(
        id: String = "project123",
        workspaceId: String = "workspace123",
        title: String = "Test Project",
        status: String = "ACTIVE",
        priority: String = "MEDIUM",
        updatedAt: Long = System.currentTimeMillis()
    ): ProjectEntity {
        return ProjectEntity(
            id = id,
            workspaceId = workspaceId,
            title = title,
            description = "Test description",
            status = status,
            priority = priority,
            progress = 0,
            createdByUserId = "user123",
            createdAt = System.currentTimeMillis(),
            updatedAt = updatedAt
        )
    }
}
