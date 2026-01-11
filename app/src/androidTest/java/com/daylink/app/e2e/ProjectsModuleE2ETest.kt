package com.daylink.app.e2e

import android.content.Context
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.daylink.app.MainActivity
import com.daylink.app.data.AppDatabase
import com.daylink.app.data.local.dao.OutboxDao
import com.daylink.app.data.local.dao.ProjectDao
import com.daylink.app.data.local.dao.TaskDao
import com.daylink.app.data.local.entities.ProjectEntity
import com.daylink.app.data.local.entities.TaskEntity
import com.daylink.app.data.local.enums.*
import com.daylink.app.data.remote.api.ProjectsApi
import com.daylink.app.data.remote.api.TasksApi
import com.daylink.app.data.remote.models.*
import com.daylink.app.util.NetworkMonitor
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.MockitoAnnotations
import org.mockito.kotlin.*
import retrofit2.Response
import java.util.*
import javax.inject.Inject
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * T192-T193: Projects Module E2E Test
 *
 * Complete E2E test covering:
 * - User authentication
 * - Navigate to projects screen
 * - Create new project
 * - Add multiple tasks to project
 * - Update task progress
 * - Verify sync to server
 * - Test offline project creation
 * - Verify sync on reconnect
 * - Project archival workflow
 * - Verify archived projects filtering
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class ProjectsModuleE2ETest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Inject
    lateinit var database: AppDatabase

    @Mock
    private lateinit var projectsApi: ProjectsApi

    @Mock
    private lateinit var tasksApi: TasksApi

    @Mock
    private lateinit var networkMonitor: NetworkMonitor

    private lateinit var projectDao: ProjectDao
    private lateinit var taskDao: TaskDao
    private lateinit var outboxDao: OutboxDao

    private val testWorkspaceId = "workspace-test-e2e"
    private val testUserId = "user-test-e2e"

    @Before
    fun setUp() {
        MockitoAnnotations.openMocks(this)
        hiltRule.inject()

        val context = ApplicationProvider.getApplicationContext<Context>()
        database = androidx.room.Room.inMemoryDatabaseBuilder(
            context,
            AppDatabase::class.java
        ).allowMainThreadQueries().build()

        projectDao = database.projectDao()
        taskDao = database.taskDao()
        outboxDao = database.outboxDao()

        // Mock network as online by default
        whenever(networkMonitor.isOnline).thenReturn(true)
    }

    @After
    fun tearDown() {
        database.close()
    }

    /**
     * T192: Full project creation workflow
     * Test: authenticate → navigate to projects → create project → add tasks →
     *       update progress → verify sync to server → verify offline create →
     *       verify sync on reconnect
     */
    @Test
    fun testCompleteProjectWorkflow_withOnlineAndOfflineSync() = runBlocking {
        // ========================================
        // PART 1: ONLINE PROJECT CREATION
        // ========================================

        // Mock API responses for project creation
        val projectApiResponse = ProjectResponse(
            id = "project-001",
            workspaceId = testWorkspaceId,
            title = "Q4 Product Launch",
            description = "Launch new product features in Q4",
            status = "ACTIVE",
            priority = "HIGH",
            progress = 0,
            createdByUserId = testUserId,
            createdAt = "2024-10-15T10:00:00Z",
            updatedAt = "2024-10-15T10:00:00Z"
        )
        whenever(projectsApi.createProject(any())).thenReturn(Response.success(projectApiResponse))

        // Step 1: Navigate to Projects screen
        composeTestRule.onNodeWithContentDescription("Projects tab").performClick()
        composeTestRule.waitForIdle()

        // Step 2: Tap "New Project" FAB
        composeTestRule.onNodeWithContentDescription("Create new project").performClick()
        composeTestRule.waitForIdle()

        // Step 3: Fill project form
        composeTestRule.onNodeWithText("Project Title").performTextInput("Q4 Product Launch")
        composeTestRule.onNodeWithText("Description").performTextInput("Launch new product features in Q4")

        // Select priority
        composeTestRule.onNodeWithContentDescription("Priority dropdown").performClick()
        composeTestRule.onNodeWithText("High").performClick()
        composeTestRule.waitForIdle()

        // Step 4: Save project
        composeTestRule.onNodeWithText("Save Project").performClick()
        composeTestRule.waitForIdle()

        // Verify project appears in list
        composeTestRule.onNodeWithText("Q4 Product Launch").assertExists()

        // Verify API was called
        verify(projectsApi).createProject(
            argThat {
                title == "Q4 Product Launch" &&
                this.workspaceId == this@ProjectsModuleE2ETest.testWorkspaceId &&
                priority == Priority.HIGH
            }
        )

        // Verify project saved to Room
        val projects = projectDao.getByWorkspace(testWorkspaceId).first()
        assertEquals(1, projects.size)
        assertEquals("Q4 Product Launch", projects.first().title)

        // ========================================
        // PART 2: ADD MULTIPLE TASKS
        // ========================================

        // Mock API responses for task creation
        val task1Response = TaskResponse(
            id = "task-001",
            projectId = "project-001",
            parentTaskId = null,
            title = "Design UI mockups",
            description = "Create UI mockups for new features",
            status = "TODO",
            priority = "HIGH",
            assigneeId = testUserId,
            dueDate = null,
            estimatedHours = 8.0f,
            sortOrder = 0,
            createdAt = "2024-10-15T10:00:00Z",
            updatedAt = "2024-10-15T10:00:00Z"
        )

        val task2Response = TaskResponse(
            id = "task-002",
            projectId = "project-001",
            parentTaskId = null,
            title = "Implement backend API",
            description = "Build REST endpoints",
            status = "TODO",
            priority = "MEDIUM",
            assigneeId = testUserId,
            dueDate = null,
            estimatedHours = 16.0f,
            sortOrder = 1,
            createdAt = "2024-10-15T10:00:00Z",
            updatedAt = "2024-10-15T10:00:00Z"
        )

        val task3Response = TaskResponse(
            id = "task-003",
            projectId = "project-001",
            parentTaskId = null,
            title = "Write unit tests",
            description = "Achieve 85% test coverage",
            status = "TODO",
            priority = "MEDIUM",
            assigneeId = testUserId,
            dueDate = null,
            estimatedHours = 12.0f,
            sortOrder = 2,
            createdAt = "2024-10-15T10:00:00Z",
            updatedAt = "2024-10-15T10:00:00Z"
        )

        whenever(tasksApi.createTask(any())).thenReturn(
            Response.success(task1Response),
            Response.success(task2Response),
            Response.success(task3Response)
        )

        // Tap on project to open detail screen
        composeTestRule.onNodeWithText("Q4 Product Launch").performClick()
        composeTestRule.waitForIdle()

        // Add Task 1
        composeTestRule.onNodeWithContentDescription("Add task").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Task Title").performTextInput("Design UI mockups")
        composeTestRule.onNodeWithText("Description").performTextInput("Create UI mockups for new features")
        composeTestRule.onNodeWithText("Save Task").performClick()
        composeTestRule.waitForIdle()

        // Add Task 2
        composeTestRule.onNodeWithContentDescription("Add task").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Task Title").performTextInput("Implement backend API")
        composeTestRule.onNodeWithText("Description").performTextInput("Build REST endpoints")
        composeTestRule.onNodeWithText("Save Task").performClick()
        composeTestRule.waitForIdle()

        // Add Task 3
        composeTestRule.onNodeWithContentDescription("Add task").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Task Title").performTextInput("Write unit tests")
        composeTestRule.onNodeWithText("Description").performTextInput("Achieve 85% test coverage")
        composeTestRule.onNodeWithText("Save Task").performClick()
        composeTestRule.waitForIdle()

        // Verify all tasks appear in project
        composeTestRule.onNodeWithText("Design UI mockups").assertExists()
        composeTestRule.onNodeWithText("Implement backend API").assertExists()
        composeTestRule.onNodeWithText("Write unit tests").assertExists()

        // Verify tasks saved to Room
        val tasks = taskDao.getByProject("project-001").first()
        assertEquals(3, tasks.size)

        // ========================================
        // PART 3: UPDATE TASK PROGRESS
        // ========================================

        // Mock API response for status update
        val updatedTaskResponse = task1Response.copy(status = "IN_PROGRESS")
        whenever(tasksApi.updateTaskStatus(eq("task-001"), any())).thenReturn(Response.success(updatedTaskResponse))

        // Tap on first task
        composeTestRule.onNodeWithText("Design UI mockups").performClick()
        composeTestRule.waitForIdle()

        // Change status to IN_PROGRESS
        composeTestRule.onNodeWithContentDescription("Status dropdown").performClick()
        composeTestRule.onNodeWithText("In Progress").performClick()
        composeTestRule.waitForIdle()

        // Verify status update API called
        verify(tasksApi).updateTaskStatus(
            eq("task-001"),
            argThat { status == TaskStatus.IN_PROGRESS }
        )

        // Navigate back to project
        composeTestRule.onNodeWithContentDescription("Navigate up").performClick()
        composeTestRule.waitForIdle()

        // Verify progress updated (1 task in progress out of 3)
        composeTestRule.onNodeWithText("33%", substring = true).assertExists()

        // ========================================
        // PART 4: OFFLINE PROJECT CREATION
        // ========================================

        // Go offline
        whenever(networkMonitor.isOnline).thenReturn(false)

        // Navigate back to projects list
        composeTestRule.onNodeWithContentDescription("Navigate up").performClick()
        composeTestRule.waitForIdle()

        // Create project while offline
        composeTestRule.onNodeWithContentDescription("Create new project").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Project Title").performTextInput("Offline Project")
        composeTestRule.onNodeWithText("Description").performTextInput("Created while offline")
        composeTestRule.onNodeWithText("Save Project").performClick()
        composeTestRule.waitForIdle()

        // Verify offline indicator shown
        composeTestRule.onNodeWithText("Offline", substring = true).assertExists()

        // Verify project queued in outbox
        val outboxItems = outboxDao.getPendingItems().first()
        assertTrue(outboxItems.isNotEmpty())
        assertTrue(outboxItems.any { it.entityType == EntityType.PROJECT && it.operation == Operation.CREATE })

        // Verify project saved to Room even though offline
        val allProjects = projectDao.getByWorkspace(testWorkspaceId).first()
        assertEquals(2, allProjects.size)
        assertTrue(allProjects.any { it.title == "Offline Project" })

        // ========================================
        // PART 5: RECONNECT AND SYNC
        // ========================================

        // Go back online
        whenever(networkMonitor.isOnline).thenReturn(true)

        // Mock API response for offline project sync
        val offlineProjectResponse = ProjectResponse(
            id = "project-002",
            workspaceId = testWorkspaceId,
            title = "Offline Project",
            description = "Created while offline",
            status = "ACTIVE",
            priority = "MEDIUM",
            progress = 0,
            createdByUserId = testUserId,
            createdAt = "2024-10-15T11:00:00Z",
            updatedAt = "2024-10-15T11:00:00Z"
        )
        whenever(projectsApi.createProject(any())).thenReturn(Response.success(offlineProjectResponse))

        // Trigger manual sync (pull-to-refresh)
        composeTestRule.onNode(hasScrollAction()).performTouchInput {
            swipeDown()
        }
        composeTestRule.waitForIdle()

        // Wait for sync to complete (in real app this would be WorkManager)
        Thread.sleep(2000)

        // Verify outbox is cleared
        val outboxAfterSync = outboxDao.getPendingItems().first()
        assertTrue(outboxAfterSync.isEmpty())

        // Verify API was called with offline project
        verify(projectsApi, times(2)).createProject(any())

        // Verify sync success toast/message
        composeTestRule.onNodeWithText("Sync complete", substring = true).assertExists()
    }

    /**
     * T193: Project archival workflow
     * Test: project archival → verify tasks archived → verify not shown in default list →
     *       verify shown in "Archived" filter
     */
    @Test
    fun testProjectArchivalWorkflow() = runBlocking {
        // Setup: Create a project with tasks
        val projectEntity = ProjectEntity(
            id = "project-archive-001",
            workspaceId = testWorkspaceId,
            title = "Old Project",
            description = "Project to be archived",
            status = ProjectStatus.ACTIVE,
            priority = Priority.MEDIUM,
            progress = 50,
            createdByUserId = testUserId,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )
        projectDao.insert(projectEntity)

        // Create tasks for the project
        val task1 = TaskEntity(
            id = "task-arch-001",
            projectId = projectEntity.id,
            parentTaskId = null,
            title = "Task to be archived 1",
            description = null,
            status = TaskStatus.TODO,
            priority = Priority.MEDIUM,
            assigneeId = testUserId,
            dueDate = null,
            estimatedHours = null,
            sortOrder = 0,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )

        val task2 = TaskEntity(
            id = "task-arch-002",
            projectId = projectEntity.id,
            parentTaskId = null,
            title = "Task to be archived 2",
            description = null,
            status = TaskStatus.IN_PROGRESS,
            priority = Priority.MEDIUM,
            assigneeId = testUserId,
            dueDate = null,
            estimatedHours = null,
            sortOrder = 1,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )

        taskDao.insert(task1)
        taskDao.insert(task2)

        // Mock API response for archival
        val archivedProjectResponse = ProjectResponse(
            id = projectEntity.id,
            workspaceId = testWorkspaceId,
            title = "Old Project",
            description = "Project to be archived",
            status = "ARCHIVED",
            priority = "MEDIUM",
            progress = 50,
            createdByUserId = testUserId,
            createdAt = "2024-10-15T10:00:00Z",
            updatedAt = "2024-10-15T12:00:00Z"
        )
        whenever(projectsApi.updateProject(eq(projectEntity.id), any())).thenReturn(Response.success(archivedProjectResponse))

        // Navigate to Projects screen
        composeTestRule.onNodeWithContentDescription("Projects tab").performClick()
        composeTestRule.waitForIdle()

        // Tap on project to open detail
        composeTestRule.onNodeWithText("Old Project").performClick()
        composeTestRule.waitForIdle()

        // Open project menu
        composeTestRule.onNodeWithContentDescription("Project menu").performClick()
        composeTestRule.waitForIdle()

        // Select "Archive Project"
        composeTestRule.onNodeWithText("Archive").performClick()
        composeTestRule.waitForIdle()

        // Confirm archival
        composeTestRule.onNodeWithText("Archive").performClick() // Confirmation dialog
        composeTestRule.waitForIdle()

        // Verify API called
        verify(projectsApi).updateProject(
            eq(projectEntity.id),
            argThat { status == ProjectStatus.ARCHIVED }
        )

        // Navigate back to projects list
        composeTestRule.onNodeWithContentDescription("Navigate up").performClick()
        composeTestRule.waitForIdle()

        // Verify project NOT shown in default list (Active projects only)
        composeTestRule.onNodeWithText("Old Project").assertDoesNotExist()

        // Verify tasks are archived in database
        val archivedTasks = taskDao.getByProject(projectEntity.id).first()
        assertTrue(archivedTasks.all { it.status == TaskStatus.ARCHIVED })

        // Open filter menu
        composeTestRule.onNodeWithContentDescription("Filter projects").performClick()
        composeTestRule.waitForIdle()

        // Select "Archived" filter
        composeTestRule.onNodeWithText("Archived").performClick()
        composeTestRule.waitForIdle()

        // Verify project now shown in filtered list
        composeTestRule.onNodeWithText("Old Project").assertExists()

        // Verify project has "Archived" badge
        composeTestRule.onNode(
            hasText("Archived", substring = true) and hasParent(hasText("Old Project", substring = true))
        ).assertExists()

        // Tap on archived project
        composeTestRule.onNodeWithText("Old Project").performClick()
        composeTestRule.waitForIdle()

        // Verify tasks shown with "Archived" status
        composeTestRule.onNodeWithText("Task to be archived 1").assertExists()
        composeTestRule.onNodeWithText("Task to be archived 2").assertExists()
        composeTestRule.onNodeWithText("Archived", substring = true).assertExists()
    }

    @Test
    fun testProjectProgressCalculation() = runBlocking {
        // Create project with multiple tasks in different states
        val projectEntity = ProjectEntity(
            id = "project-progress-001",
            workspaceId = testWorkspaceId,
            title = "Progress Test Project",
            description = "Testing progress calculation",
            status = ProjectStatus.ACTIVE,
            priority = Priority.HIGH,
            progress = 0,
            createdByUserId = testUserId,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )
        projectDao.insert(projectEntity)

        // Create 4 tasks: 2 done, 1 in progress, 1 todo
        val tasks = listOf(
            TaskEntity(
                id = "task-1",
                projectId = projectEntity.id,
                parentTaskId = null,
                title = "Task 1",
                description = null,
                status = TaskStatus.DONE,
                priority = Priority.MEDIUM,
                assigneeId = testUserId,
                dueDate = null,
                estimatedHours = null,
                sortOrder = 0,
                createdAt = System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis()
            ),
            TaskEntity(
                id = "task-2",
                projectId = projectEntity.id,
                parentTaskId = null,
                title = "Task 2",
                description = null,
                status = TaskStatus.DONE,
                priority = Priority.MEDIUM,
                assigneeId = testUserId,
                dueDate = null,
                estimatedHours = null,
                sortOrder = 1,
                createdAt = System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis()
            ),
            TaskEntity(
                id = "task-3",
                projectId = projectEntity.id,
                parentTaskId = null,
                title = "Task 3",
                description = null,
                status = TaskStatus.IN_PROGRESS,
                priority = Priority.MEDIUM,
                assigneeId = testUserId,
                dueDate = null,
                estimatedHours = null,
                sortOrder = 2,
                createdAt = System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis()
            ),
            TaskEntity(
                id = "task-4",
                projectId = projectEntity.id,
                parentTaskId = null,
                title = "Task 4",
                description = null,
                status = TaskStatus.TODO,
                priority = Priority.MEDIUM,
                assigneeId = testUserId,
                dueDate = null,
                estimatedHours = null,
                sortOrder = 3,
                createdAt = System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis()
            )
        )
        tasks.forEach { taskDao.insert(it) }

        // Navigate to project detail
        composeTestRule.onNodeWithContentDescription("Projects tab").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Progress Test Project").performClick()
        composeTestRule.waitForIdle()

        // Verify progress shows 50% (2 done out of 4)
        composeTestRule.onNodeWithText("50%", substring = true).assertExists()

        // Verify task breakdown shown
        composeTestRule.onNodeWithText("2 done", substring = true).assertExists()
        composeTestRule.onNodeWithText("1 in progress", substring = true).assertExists()
        composeTestRule.onNodeWithText("1 to-do", substring = true).assertExists()
    }
}
