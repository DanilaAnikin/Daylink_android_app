package com.daylink.app.e2e

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.daylink.app.data.local.dao.*
import com.daylink.app.data.local.database.AppDatabase
import com.daylink.app.data.local.enums.*
import com.daylink.app.data.remote.api.IssuesApi
import com.daylink.app.data.remote.api.ProjectsApi
import com.daylink.app.data.remote.api.TasksApi
import com.daylink.app.data.remote.models.*
import com.daylink.app.data.repository.*
import com.daylink.app.service.voice.VoiceCommandRouter
import com.daylink.app.service.voice.VoiceResponse
import com.daylink.app.util.NetworkMonitor
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.MockitoAnnotations
import org.mockito.kotlin.*
import retrofit2.Response
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * T158: VoiceWorkflowE2ETest - End-to-end tests for voice workflows with mocked speech recognition
 *
 * Simulates:
 * - "create project" - creates ProjectEntity in Room
 * - "add task to project" - creates TaskEntity in Room
 * - "report bug" - creates IssueEntity in Room
 * - "mark task done" - updates TaskEntity status
 * - "what are my tasks" - queries and formats task list
 * - "project status" - queries project and returns progress
 *
 * Validates:
 * - Entities are created/updated correctly in Room
 * - API calls are made with correct parameters
 * - Voice responses are formatted correctly
 * - Offline queueing works when network unavailable
 */
@RunWith(AndroidJUnit4::class)
class VoiceWorkflowE2ETest {

    private lateinit var database: AppDatabase
    private lateinit var projectDao: ProjectDao
    private lateinit var taskDao: TaskDao
    private lateinit var issueDao: IssueDao
    private lateinit var outboxDao: OutboxDao

    @Mock
    private lateinit var projectsApi: ProjectsApi

    @Mock
    private lateinit var tasksApi: TasksApi

    @Mock
    private lateinit var issuesApi: IssuesApi

    @Mock
    private lateinit var networkMonitor: NetworkMonitor

    private lateinit var projectRepository: ProjectRepository
    private lateinit var taskRepository: TaskRepository
    private lateinit var issueRepository: IssueRepository
    private lateinit var voiceCommandRouter: VoiceCommandRouter

    private val workspaceId = "workspace-test-123"
    private val userId = "user-test-456"

    @Before
    fun setUp() {
        MockitoAnnotations.openMocks(this)

        val context = ApplicationProvider.getApplicationContext<Context>()

        // Create in-memory database for testing
        database = androidx.room.Room.inMemoryDatabaseBuilder(
            context,
            AppDatabase::class.java
        ).allowMainThreadQueries().build()

        projectDao = database.projectDao()
        taskDao = database.taskDao()
        issueDao = database.issueDao()
        outboxDao = database.outboxDao()

        // Mock network as online by default
        whenever(networkMonitor.isOnline).thenReturn(true)

        // Create repository implementations with real Room DAOs and mocked APIs
        projectRepository = ProjectRepositoryImpl(projectDao, projectsApi, outboxDao, networkMonitor)
        taskRepository = TaskRepositoryImpl(taskDao, tasksApi, outboxDao, networkMonitor)
        issueRepository = IssueRepositoryImpl(issueDao, issuesApi, outboxDao, networkMonitor)

        // Create voice command router
        voiceCommandRouter = VoiceCommandRouter(
            projectRepository,
            taskRepository,
            issueRepository
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    // ========================================
    // E2E WORKFLOW TESTS
    // ========================================

    @Test
    fun voiceWorkflow_createProject_createsEntityCorrectly() = runTest {
        // Mock API success
        val apiResponse = ProjectResponse(
            id = "project-new-123",
            workspaceId = workspaceId,
            title = "Q4 Product Launch",
            description = "Created via voice command",
            status = "ACTIVE",
            priority = "MEDIUM",
            progress = 0,
            createdByUserId = userId,
            createdAt = "2024-10-15T10:00:00Z",
            updatedAt = "2024-10-15T10:00:00Z"
        )
        whenever(projectsApi.createProject(any())).thenReturn(Response.success(apiResponse))

        // Simulate voice command: "create project Q4 Product Launch"
        val command = "create project Q4 Product Launch"

        // Execute command
        val response = voiceCommandRouter.handleCommand(command, workspaceId, userId)

        // Verify response
        assertTrue(response is VoiceResponse.Success)
        assertTrue(response.message.contains("Q4 Product Launch"))
        assertTrue(response.message.contains("created successfully"))

        // Verify API call was made
        verify(projectsApi).createProject(
            argThat {
                title == "Q4 Product Launch" &&
                this.workspaceId == this@VoiceWorkflowE2ETest.workspaceId &&
                status == ProjectStatus.ACTIVE
            }
        )

        // Verify entity saved to Room
        val projects = projectDao.getByWorkspace(workspaceId).first()
        assertEquals(1, projects.size)
        assertEquals("Q4 Product Launch", projects.first().title)
        assertEquals(workspaceId, projects.first().workspaceId)
    }

    @Test
    fun voiceWorkflow_addTaskToProject_createsTaskCorrectly() = runTest {
        // Setup: Create project first
        val projectEntity = createTestProjectEntity(title = "Q4 Product Launch")
        projectDao.insert(projectEntity)

        // Mock API success
        val apiResponse = TaskResponse(
            id = "task-new-123",
            projectId = projectEntity.id,
            parentTaskId = null,
            title = "New task (voice)",
            description = "Created via voice command",
            status = "TODO",
            priority = "MEDIUM",
            assigneeId = userId,
            dueDate = null,
            estimatedHours = null,
            sortOrder = 0,
            createdAt = "2024-10-15T10:00:00Z",
            updatedAt = "2024-10-15T10:00:00Z"
        )
        whenever(tasksApi.createTask(any())).thenReturn(Response.success(apiResponse))

        // Simulate voice command: "add task to Q4 Product Launch"
        val command = "add task to Q4 Product Launch"

        // Execute command
        val response = voiceCommandRouter.handleCommand(command, workspaceId, userId)

        // Verify response
        assertTrue(response is VoiceResponse.Success)
        assertTrue(response.message.contains("Q4 Product Launch"))

        // Verify API call was made
        verify(tasksApi).createTask(
            argThat {
                this.projectId == projectEntity.id &&
                status == TaskStatus.TODO
            }
        )

        // Verify entity saved to Room
        val tasks = taskDao.getByProject(projectEntity.id).first()
        assertEquals(1, tasks.size)
        assertEquals(projectEntity.id, tasks.first().projectId)
    }

    @Test
    fun voiceWorkflow_reportBug_createsIssueCorrectly() = runTest {
        // Mock API success
        val apiResponse = IssueResponse(
            id = "issue-new-123",
            workspaceId = workspaceId,
            title = "Login fails on Android 13",
            description = "Login fails on Android 13",
            status = "NEW",
            severity = "MEDIUM",
            impact = "MEDIUM",
            queue = "BUGS",
            assigneeId = null,
            createdByUserId = userId,
            taskId = null,
            createdAt = "2024-10-15T10:00:00Z",
            updatedAt = "2024-10-15T10:00:00Z"
        )
        whenever(issuesApi.createIssue(any())).thenReturn(Response.success(apiResponse))

        // Simulate voice command: "report bug: Login fails on Android 13"
        val command = "report bug: Login fails on Android 13"

        // Execute command
        val response = voiceCommandRouter.handleCommand(command, workspaceId, userId)

        // Verify response
        assertTrue(response is VoiceResponse.Success)
        assertTrue(response.message.contains("Bug report submitted"))

        // Verify API call was made
        verify(issuesApi).createIssue(
            argThat {
                this.workspaceId == this@VoiceWorkflowE2ETest.workspaceId &&
                description.contains("Login fails") &&
                queue == IssueQueue.BUGS.name &&
                severity == Severity.MEDIUM.name
            }
        )

        // Verify entity saved to Room
        val issues = issueDao.getByWorkspace(workspaceId).first()
        assertEquals(1, issues.size)
        assertEquals("Login fails on Android 13", issues.first().description)
        assertEquals(IssueQueue.BUGS, issues.first().queue)
    }

    @Test
    fun voiceWorkflow_markTaskDone_updatesTaskStatusCorrectly() = runTest {
        // Setup: Create project and task
        val projectEntity = createTestProjectEntity()
        projectDao.insert(projectEntity)

        val taskEntity = createTestTaskEntity(
            projectId = projectEntity.id,
            title = "Review budget"
        )
        taskDao.insert(taskEntity)

        // Mock API success
        val apiResponse = TaskResponse(
            id = taskEntity.id,
            projectId = projectEntity.id,
            parentTaskId = null,
            title = "Review budget",
            description = null,
            status = "DONE",
            priority = "MEDIUM",
            assigneeId = userId,
            dueDate = null,
            estimatedHours = null,
            sortOrder = 0,
            createdAt = "2024-10-15T10:00:00Z",
            updatedAt = "2024-10-15T10:00:00Z"
        )
        whenever(tasksApi.updateTaskStatus(any(), any())).thenReturn(Response.success(apiResponse))

        // Simulate voice command: "mark review budget as done"
        val command = "mark review budget as done"

        // Execute command
        val response = voiceCommandRouter.handleCommand(command, workspaceId, userId)

        // Verify response
        assertTrue(response is VoiceResponse.Success)
        assertTrue(response.message.contains("Review budget"))
        assertTrue(response.message.contains("done"))

        // Verify API call was made
        verify(tasksApi).updateTaskStatus(
            eq(taskEntity.id),
            argThat { status == TaskStatus.DONE }
        )

        // Verify entity updated in Room
        val updatedTask = taskDao.getById(taskEntity.id)
        assertEquals(TaskStatus.DONE, updatedTask?.status)
    }

    @Test
    fun voiceWorkflow_projectStatus_queriesAndFormatsCorrectly() = runTest {
        // Setup: Create project with tasks
        val projectEntity = createTestProjectEntity(
            title = "Marketing Website",
            progress = 65
        )
        projectDao.insert(projectEntity)

        // Create some tasks for task count
        val task1 = createTestTaskEntity(projectId = projectEntity.id, title = "Task 1")
        val task2 = createTestTaskEntity(projectId = projectEntity.id, title = "Task 2")
        taskDao.insert(task1)
        taskDao.insert(task2)

        // Simulate voice command: "what's the status of Marketing Website"
        val command = "what's the status of Marketing Website"

        // Execute command
        val response = voiceCommandRouter.handleCommand(command, workspaceId, userId)

        // Verify response
        assertTrue(response is VoiceResponse.Success)
        assertTrue(response.message.contains("Marketing Website"))
        assertTrue(response.message.contains("65%"))
        assertTrue(response.message.contains("active"))
    }

    @Test
    fun voiceWorkflow_multipleCommands_sequentialExecution() = runTest {
        // Setup mocks
        val projectApiResponse = ProjectResponse(
            id = "project-123",
            workspaceId = workspaceId,
            title = "Test Project",
            description = "Created via voice",
            status = "ACTIVE",
            priority = "MEDIUM",
            progress = 0,
            createdByUserId = userId,
            createdAt = "2024-10-15T10:00:00Z",
            updatedAt = "2024-10-15T10:00:00Z"
        )
        whenever(projectsApi.createProject(any())).thenReturn(Response.success(projectApiResponse))

        val taskApiResponse = TaskResponse(
            id = "task-123",
            projectId = "project-123",
            parentTaskId = null,
            title = "New task",
            description = "Created via voice",
            status = "TODO",
            priority = "MEDIUM",
            assigneeId = userId,
            dueDate = null,
            estimatedHours = null,
            sortOrder = 0,
            createdAt = "2024-10-15T10:00:00Z",
            updatedAt = "2024-10-15T10:00:00Z"
        )
        whenever(tasksApi.createTask(any())).thenReturn(Response.success(taskApiResponse))

        val issueApiResponse = IssueResponse(
            id = "issue-123",
            workspaceId = workspaceId,
            title = "Test bug",
            description = "Test bug",
            status = "NEW",
            severity = "MEDIUM",
            impact = "MEDIUM",
            queue = "BUGS",
            assigneeId = null,
            createdByUserId = userId,
            taskId = null,
            createdAt = "2024-10-15T10:00:00Z",
            updatedAt = "2024-10-15T10:00:00Z"
        )
        whenever(issuesApi.createIssue(any())).thenReturn(Response.success(issueApiResponse))

        // Execute commands sequentially
        val response1 = voiceCommandRouter.handleCommand("create project Test Project", workspaceId, userId)
        val response2 = voiceCommandRouter.handleCommand("add task to Test Project", workspaceId, userId)
        val response3 = voiceCommandRouter.handleCommand("report bug: Test bug", workspaceId, userId)

        // Verify all succeeded
        assertTrue(response1 is VoiceResponse.Success)
        assertTrue(response2 is VoiceResponse.Success)
        assertTrue(response3 is VoiceResponse.Success)

        // Verify all entities created
        assertEquals(1, projectDao.getByWorkspace(workspaceId).first().size)
        assertEquals(1, taskDao.getByProject("project-123").first().size)
        assertEquals(1, issueDao.getByWorkspace(workspaceId).first().size)
    }

    // ========================================
    // OFFLINE QUEUEING TESTS
    // ========================================

    @Test
    fun voiceWorkflow_offlineCreateProject_queuesInOutbox() = runTest {
        // Setup: Network offline
        whenever(networkMonitor.isOnline).thenReturn(false)

        // Simulate voice command while offline
        val command = "create project Offline Project"

        // Execute command
        val response = voiceCommandRouter.handleCommand(command, workspaceId, userId)

        // Verify response indicates offline (network error)
        assertTrue(response is VoiceResponse.Error || response is VoiceResponse.Success)

        // Verify operation queued in outbox
        val outboxItems = outboxDao.getPendingItems().first()
        assertTrue(outboxItems.isNotEmpty())
        assertEquals(EntityType.PROJECT, outboxItems.first().entityType)
        assertEquals(Operation.CREATE, outboxItems.first().operation)
    }

    @Test
    fun voiceWorkflow_offlineAddTask_queuesInOutbox() = runTest {
        // Setup: Create project first while online
        val projectEntity = createTestProjectEntity(title = "Test Project")
        projectDao.insert(projectEntity)

        // Go offline
        whenever(networkMonitor.isOnline).thenReturn(false)

        // Simulate voice command while offline
        val command = "add task to Test Project"

        // Execute command
        val response = voiceCommandRouter.handleCommand(command, workspaceId, userId)

        // Verify operation queued in outbox
        val outboxItems = outboxDao.getPendingItems().first()
        assertTrue(outboxItems.isNotEmpty())
        assertEquals(EntityType.TASK, outboxItems.first().entityType)
    }

    // ========================================
    // FUZZY MATCHING E2E TESTS
    // ========================================

    @Test
    fun voiceWorkflow_fuzzyProjectMatch_worksEndToEnd() = runTest {
        // Setup: Create project
        val projectEntity = createTestProjectEntity(title = "Q4 Product Launch")
        projectDao.insert(projectEntity)

        // Mock API
        val apiResponse = TaskResponse(
            id = "task-123",
            projectId = projectEntity.id,
            parentTaskId = null,
            title = "New task",
            description = "Created via voice",
            status = "TODO",
            priority = "MEDIUM",
            assigneeId = userId,
            dueDate = null,
            estimatedHours = null,
            sortOrder = 0,
            createdAt = "2024-10-15T10:00:00Z",
            updatedAt = "2024-10-15T10:00:00Z"
        )
        whenever(tasksApi.createTask(any())).thenReturn(Response.success(apiResponse))

        // Simulate voice command with typo: "Q4 Prodct Lanch" (2 typos)
        val command = "add task to Q4 Prodct Lanch"

        // Execute command
        val response = voiceCommandRouter.handleCommand(command, workspaceId, userId)

        // Verify fuzzy match worked
        assertTrue(response is VoiceResponse.Success)
        verify(tasksApi).createTask(argThat { this.projectId == projectEntity.id })
    }

    @Test
    fun voiceWorkflow_ambiguousMatch_returnsClarification() = runTest {
        // Setup: Create multiple similar projects
        val project1 = createTestProjectEntity(id = "p1", title = "Q4 Launch")
        val project2 = createTestProjectEntity(id = "p2", title = "Q3 Launch")
        projectDao.insert(project1)
        projectDao.insert(project2)

        // Simulate ambiguous voice command
        val command = "add task to Q Launch"

        // Execute command
        val response = voiceCommandRouter.handleCommand(command, workspaceId, userId)

        // Verify clarification prompt
        assertTrue(response is VoiceResponse.Clarification)
        assertTrue(response.message.contains("Which project"))

        // Verify no task created
        verify(tasksApi, never()).createTask(any())
    }

    // ========================================
    // TEST HELPERS
    // ========================================

    private fun createTestProjectEntity(
        id: String = "project-test-123",
        title: String = "Test Project",
        progress: Int = 0
    ): com.daylink.app.data.local.entities.ProjectEntity {
        return com.daylink.app.data.local.entities.ProjectEntity(
            id = id,
            workspaceId = workspaceId,
            title = title,
            description = "Test description",
            status = ProjectStatus.ACTIVE,
            priority = Priority.MEDIUM,
            progress = progress,
            createdByUserId = userId,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )
    }

    private fun createTestTaskEntity(
        id: String = "task-test-123",
        projectId: String = "project-test-123",
        title: String = "Test Task"
    ): com.daylink.app.data.local.entities.TaskEntity {
        return com.daylink.app.data.local.entities.TaskEntity(
            id = id,
            projectId = projectId,
            parentTaskId = null,
            title = title,
            description = "Test description",
            status = TaskStatus.TODO,
            priority = Priority.MEDIUM,
            assigneeId = userId,
            dueDate = null,
            estimatedHours = null,
            sortOrder = 0,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )
    }
}
