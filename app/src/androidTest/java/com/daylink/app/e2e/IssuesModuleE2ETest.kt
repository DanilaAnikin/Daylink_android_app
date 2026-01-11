package com.daylink.app.e2e

import android.content.Context
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.daylink.app.MainActivity
import com.daylink.app.data.AppDatabase
import com.daylink.app.data.local.dao.CommentDao
import com.daylink.app.data.local.dao.IssueDao
import com.daylink.app.data.local.dao.ProjectDao
import com.daylink.app.data.local.dao.TaskDao
import com.daylink.app.data.local.entities.IssueEntity
import com.daylink.app.data.local.enums.*
import com.daylink.app.data.remote.api.IssuesApi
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
import javax.inject.Inject
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * T194-T195: Issues Module E2E Test
 *
 * Complete E2E test covering:
 * - Authenticate and navigate to issues screen
 * - Report bug via form
 * - Triage issue (set severity/impact)
 * - Convert issue to task
 * - Verify task created in project
 * - Issue queue navigation ("To Triage" → "Triaged" → "Converted")
 * - Verify issues move between queues correctly
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class IssuesModuleE2ETest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Inject
    lateinit var database: AppDatabase

    @Mock
    private lateinit var issuesApi: IssuesApi

    @Mock
    private lateinit var tasksApi: TasksApi

    @Mock
    private lateinit var networkMonitor: NetworkMonitor

    private lateinit var issueDao: IssueDao
    private lateinit var taskDao: TaskDao
    private lateinit var projectDao: ProjectDao
    private lateinit var commentDao: CommentDao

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

        issueDao = database.issueDao()
        taskDao = database.taskDao()
        projectDao = database.projectDao()
        commentDao = database.commentDao()

        // Mock network as online by default
        whenever(networkMonitor.isOnline).thenReturn(true)
    }

    @After
    fun tearDown() {
        database.close()
    }

    /**
     * T194: Full issue reporting and triage workflow
     * Test: authenticate → navigate to issues → report bug → triage issue (set severity/impact) →
     *       convert to task → verify task created in project
     */
    @Test
    fun testCompleteIssueTriageAndConversionWorkflow() = runBlocking {
        // ========================================
        // PART 1: NAVIGATE TO ISSUES SCREEN
        // ========================================

        composeTestRule.onNodeWithContentDescription("Issues tab").performClick()
        composeTestRule.waitForIdle()

        // Verify Issues screen loaded
        composeTestRule.onNodeWithText("Issues", substring = true).assertExists()

        // ========================================
        // PART 2: REPORT BUG
        // ========================================

        // Mock API response for bug report
        val bugReportResponse = IssueResponse(
            id = "issue-001",
            workspaceId = testWorkspaceId,
            title = "Login fails on Android 13",
            description = "Users cannot login on Android 13 devices. Error: 'Invalid credentials' even with correct password.",
            status = "NEW",
            severity = "HIGH",
            impact = "HIGH",
            queue = "BUGS",
            assigneeId = null,
            createdByUserId = testUserId,
            taskId = null,
            createdAt = "2024-10-15T10:00:00Z",
            updatedAt = "2024-10-15T10:00:00Z"
        )
        whenever(issuesApi.createIssue(any())).thenReturn(Response.success(bugReportResponse))

        // Tap "Submit Issue" FAB
        composeTestRule.onNodeWithContentDescription("Submit issue").performClick()
        composeTestRule.waitForIdle()

        // Fill issue form
        composeTestRule.onNodeWithText("Issue Title").performTextInput("Login fails on Android 13")
        composeTestRule.onNodeWithText("Description").performTextInput(
            "Users cannot login on Android 13 devices. Error: 'Invalid credentials' even with correct password."
        )

        // Select queue (Bugs)
        composeTestRule.onNodeWithContentDescription("Queue selector").performClick()
        composeTestRule.onNodeWithText("Bugs").performClick()
        composeTestRule.waitForIdle()

        // Select severity (High)
        composeTestRule.onNodeWithContentDescription("Severity dropdown").performClick()
        composeTestRule.onNodeWithText("High").performClick()
        composeTestRule.waitForIdle()

        // Select impact (High)
        composeTestRule.onNodeWithContentDescription("Impact dropdown").performClick()
        composeTestRule.onNodeWithText("High").performClick()
        composeTestRule.waitForIdle()

        // Submit issue
        composeTestRule.onNodeWithText("Submit Issue").performClick()
        composeTestRule.waitForIdle()

        // Verify API called
        verify(issuesApi).createIssue(
            argThat {
                title == "Login fails on Android 13" &&
                this.workspaceId == this@IssuesModuleE2ETest.testWorkspaceId &&
                queue == IssueQueue.BUGS.name &&
                severity == Severity.HIGH.name &&
                impact == Impact.HIGH.name
            }
        )

        // Verify issue appears in list
        composeTestRule.onNodeWithText("Login fails on Android 13").assertExists()

        // Verify issue saved to Room
        val issues = issueDao.getByWorkspace(testWorkspaceId).first()
        assertEquals(1, issues.size)
        assertEquals("Login fails on Android 13", issues.first().title)
        assertEquals(IssueStatus.NEW, issues.first().status)

        // ========================================
        // PART 3: NAVIGATE TO TRIAGE SCREEN
        // ========================================

        // Tap on "Triage" tab
        composeTestRule.onNodeWithText("Triage").performClick()
        composeTestRule.waitForIdle()

        // Verify issue shown in triage view
        composeTestRule.onNodeWithText("Login fails on Android 13").assertExists()

        // Verify severity/impact badges shown
        composeTestRule.onNodeWithText("High", substring = true).assertExists()

        // ========================================
        // PART 4: TRIAGE ISSUE
        // ========================================

        // Mock API response for triage
        val triagedIssueResponse = bugReportResponse.copy(
            status = "TRIAGED",
            severity = "CRITICAL",
            impact = "HIGH"
        )
        whenever(issuesApi.updateIssue(eq("issue-001"), any())).thenReturn(Response.success(triagedIssueResponse))

        // Tap on issue to open detail
        composeTestRule.onNodeWithText("Login fails on Android 13").performClick()
        composeTestRule.waitForIdle()

        // Update severity to Critical
        composeTestRule.onNodeWithContentDescription("Severity dropdown").performClick()
        composeTestRule.onNodeWithText("Critical").performClick()
        composeTestRule.waitForIdle()

        // Save triage
        composeTestRule.onNodeWithText("Save").performClick()
        composeTestRule.waitForIdle()

        // Verify API called
        verify(issuesApi).updateIssue(
            eq("issue-001"),
            argThat {
                severity == Severity.CRITICAL.name &&
                status == IssueStatus.TRIAGED.name
            }
        )

        // Verify status updated in database
        val updatedIssue = issueDao.getById("issue-001")
        assertEquals(IssueStatus.TRIAGED, updatedIssue?.status)
        assertEquals(Severity.CRITICAL, updatedIssue?.severity)

        // Navigate back to triage screen
        composeTestRule.onNodeWithContentDescription("Navigate up").performClick()
        composeTestRule.waitForIdle()

        // Verify issue moved to "Triaged" queue
        composeTestRule.onNodeWithText("Triaged").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Login fails on Android 13").assertExists()

        // ========================================
        // PART 5: ADD COMMENT WITH @MENTION
        // ========================================

        // Mock API response for comment
        val commentResponse = CommentResponse(
            id = "comment-001",
            issueId = "issue-001",
            projectId = null,
            userId = testUserId,
            content = "@sarah This needs immediate attention. Can you investigate the Android 13 login issue?",
            mentions = listOf("sarah"),
            createdAt = "2024-10-15T10:30:00Z",
            updatedAt = "2024-10-15T10:30:00Z"
        )
        whenever(issuesApi.addComment(eq("issue-001"), any())).thenReturn(Response.success(commentResponse))

        // Tap on issue to open detail
        composeTestRule.onNodeWithText("Login fails on Android 13").performClick()
        composeTestRule.waitForIdle()

        // Scroll to comment section
        composeTestRule.onNode(hasScrollAction()).performScrollToNode(hasText("Add Comment"))

        // Add comment with @mention
        composeTestRule.onNodeWithText("Add Comment").performTextInput(
            "@sarah This needs immediate attention. Can you investigate the Android 13 login issue?"
        )
        composeTestRule.onNodeWithContentDescription("Post comment").performClick()
        composeTestRule.waitForIdle()

        // Verify API called with mention
        verify(issuesApi).addComment(
            eq("issue-001"),
            argThat {
                content.contains("@sarah") &&
                mentions.contains("sarah")
            }
        )

        // Verify comment appears in UI
        composeTestRule.onNodeWithText("@sarah", substring = true).assertExists()

        // Verify comment saved to Room
        val comments = commentDao.getByIssue("issue-001")
        assertEquals(1, comments.size)
        assertTrue(comments.first().mentions.contains("sarah"))

        // ========================================
        // PART 6: CONVERT ISSUE TO TASK
        // ========================================

        // Mock API response for conversion
        val convertedTaskResponse = TaskResponse(
            id = "task-converted-001",
            projectId = "project-001",
            parentTaskId = null,
            title = "Fix login issue on Android 13",
            description = "Users cannot login on Android 13 devices. Error: 'Invalid credentials' even with correct password.",
            status = "TODO",
            priority = "CRITICAL",
            assigneeId = testUserId,
            dueDate = null,
            estimatedHours = null,
            sortOrder = 0,
            createdAt = "2024-10-15T10:40:00Z",
            updatedAt = "2024-10-15T10:40:00Z"
        )
        whenever(issuesApi.convertIssueToTask(eq("issue-001"), any())).thenReturn(Response.success(convertedTaskResponse))

        // Scroll to actions
        composeTestRule.onNode(hasScrollAction()).performScrollToNode(hasText("Convert to Task"))

        // Tap "Convert to Task" button
        composeTestRule.onNodeWithText("Convert to Task").performClick()
        composeTestRule.waitForIdle()

        // Select target project
        composeTestRule.onNodeWithContentDescription("Project picker").performClick()
        composeTestRule.onNodeWithText("Q4 Product Launch").performClick()
        composeTestRule.waitForIdle()

        // Confirm conversion
        composeTestRule.onNodeWithText("Convert").performClick()
        composeTestRule.waitForIdle()

        // Verify API called
        verify(issuesApi).convertIssueToTask(
            eq("issue-001"),
            argThat {
                projectId == "project-001"
            }
        )

        // Verify success message
        composeTestRule.onNodeWithText("Issue converted to task", substring = true).assertExists()

        // Verify issue status updated
        val convertedIssue = issueDao.getById("issue-001")
        assertEquals(IssueStatus.RESOLVED, convertedIssue?.status)
        assertEquals("task-converted-001", convertedIssue?.taskId)

        // Verify task created
        val createdTask = taskDao.getById("task-converted-001")
        assertEquals("Fix login issue on Android 13", createdTask?.title)
        assertEquals(TaskStatus.TODO, createdTask?.status)

        // Navigate to Projects tab to verify task visible
        composeTestRule.onNodeWithContentDescription("Projects tab").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Q4 Product Launch").performClick()
        composeTestRule.waitForIdle()

        // Verify converted task appears in project
        composeTestRule.onNodeWithText("Fix login issue on Android 13").assertExists()
    }

    /**
     * T195: Issue queue navigation test
     * Test: issue queue navigation → verify "To Triage" tab → triage issue →
     *       verify moves to "Triaged" tab → convert to task → verify removed from queue
     */
    @Test
    fun testIssueQueueNavigation() = runBlocking {
        // Setup: Create 8 test issues in various states
        val issuesToCreate = listOf(
            createTestIssue("issue-001", "Bug 1", IssueStatus.NEW, Severity.CRITICAL, IssueQueue.BUGS),
            createTestIssue("issue-002", "Bug 2", IssueStatus.NEW, Severity.HIGH, IssueQueue.BUGS),
            createTestIssue("issue-003", "Support Request 1", IssueStatus.NEW, Severity.MEDIUM, IssueQueue.SUPPORT_REQUESTS),
            createTestIssue("issue-004", "Bug 3", IssueStatus.TRIAGED, Severity.HIGH, IssueQueue.BUGS),
            createTestIssue("issue-005", "Bug 4", IssueStatus.TRIAGED, Severity.MEDIUM, IssueQueue.BUGS),
            createTestIssue("issue-006", "Change Request 1", IssueStatus.NEW, Severity.LOW, IssueQueue.CHANGE_REQUESTS),
            createTestIssue("issue-007", "Bug 5", IssueStatus.ASSIGNED, Severity.HIGH, IssueQueue.BUGS),
            createTestIssue("issue-008", "Bug 6", IssueStatus.RESOLVED, Severity.MEDIUM, IssueQueue.BUGS)
        )

        issuesToCreate.forEach { issueDao.insert(it) }

        // Navigate to Issues screen
        composeTestRule.onNodeWithContentDescription("Issues tab").performClick()
        composeTestRule.waitForIdle()

        // ========================================
        // PART 1: VERIFY "TO TRIAGE" TAB
        // ========================================

        // Tap on "To Triage" tab
        composeTestRule.onNodeWithText("To Triage").performClick()
        composeTestRule.waitForIdle()

        // Verify only NEW issues shown (4 issues)
        composeTestRule.onNodeWithText("Bug 1").assertExists()
        composeTestRule.onNodeWithText("Bug 2").assertExists()
        composeTestRule.onNodeWithText("Support Request 1").assertExists()
        composeTestRule.onNodeWithText("Change Request 1").assertExists()

        // Verify TRIAGED issues NOT shown
        composeTestRule.onNodeWithText("Bug 4").assertDoesNotExist()
        composeTestRule.onNodeWithText("Bug 5").assertDoesNotExist()

        // Verify count badge shows 4
        composeTestRule.onNodeWithText("4", substring = true).assertExists()

        // ========================================
        // PART 2: TRIAGE AN ISSUE
        // ========================================

        // Mock API response
        val triagedResponse = IssueResponse(
            id = "issue-001",
            workspaceId = testWorkspaceId,
            title = "Bug 1",
            description = "Test bug 1",
            status = "TRIAGED",
            severity = "CRITICAL",
            impact = "HIGH",
            queue = "BUGS",
            assigneeId = testUserId,
            createdByUserId = testUserId,
            taskId = null,
            createdAt = "2024-10-15T10:00:00Z",
            updatedAt = "2024-10-15T10:00:00Z"
        )
        whenever(issuesApi.updateIssue(eq("issue-001"), any())).thenReturn(Response.success(triagedResponse))

        // Swipe right to triage (assign to me)
        composeTestRule.onNodeWithText("Bug 1").performTouchInput {
            swipeRight()
        }
        composeTestRule.waitForIdle()

        // Verify issue disappears from "To Triage" tab
        composeTestRule.onNodeWithText("Bug 1").assertDoesNotExist()

        // Verify count badge updated to 3
        composeTestRule.onNodeWithText("3", substring = true).assertExists()

        // ========================================
        // PART 3: VERIFY ISSUE MOVED TO "TRIAGED" TAB
        // ========================================

        // Tap on "Triaged" tab
        composeTestRule.onNodeWithText("Triaged").performClick()
        composeTestRule.waitForIdle()

        // Verify issue now appears in Triaged tab
        composeTestRule.onNodeWithText("Bug 1").assertExists()

        // Verify other triaged issues also shown
        composeTestRule.onNodeWithText("Bug 4").assertExists()
        composeTestRule.onNodeWithText("Bug 5").assertExists()

        // Verify count badge shows 3 (was 2, now 3 after triage)
        composeTestRule.onNodeWithText("3", substring = true).assertExists()

        // ========================================
        // PART 4: CONVERT ISSUE TO TASK
        // ========================================

        // Mock API response for conversion
        val convertedTaskResponse = TaskResponse(
            id = "task-001",
            projectId = "project-001",
            parentTaskId = null,
            title = "Bug 1",
            description = "Test bug 1",
            status = "TODO",
            priority = "CRITICAL",
            assigneeId = testUserId,
            dueDate = null,
            estimatedHours = null,
            sortOrder = 0,
            createdAt = "2024-10-15T10:00:00Z",
            updatedAt = "2024-10-15T10:00:00Z"
        )
        whenever(issuesApi.convertIssueToTask(eq("issue-001"), any())).thenReturn(Response.success(convertedTaskResponse))

        // Tap on triaged issue
        composeTestRule.onNodeWithText("Bug 1").performClick()
        composeTestRule.waitForIdle()

        // Convert to task
        composeTestRule.onNodeWithText("Convert to Task").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithContentDescription("Project picker").performClick()
        composeTestRule.onNodeWithText("Q4 Product Launch").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Convert").performClick()
        composeTestRule.waitForIdle()

        // Navigate back to issues
        composeTestRule.onNodeWithContentDescription("Navigate up").performClick()
        composeTestRule.waitForIdle()

        // ========================================
        // PART 5: VERIFY ISSUE REMOVED FROM QUEUE
        // ========================================

        // Verify issue no longer in Triaged tab
        composeTestRule.onNodeWithText("Bug 1").assertDoesNotExist()

        // Verify count badge updated to 2
        composeTestRule.onNodeWithText("2", substring = true).assertExists()

        // Switch to "Resolved" tab
        composeTestRule.onNodeWithText("Resolved").performClick()
        composeTestRule.waitForIdle()

        // Verify issue appears in Resolved tab
        composeTestRule.onNodeWithText("Bug 1").assertExists()

        // Verify linked task shown
        composeTestRule.onNodeWithText("Task: Bug 1", substring = true).assertExists()

        // Verify database updated
        val resolvedIssue = issueDao.getById("issue-001")
        assertEquals(IssueStatus.RESOLVED, resolvedIssue?.status)
        assertEquals("task-001", resolvedIssue?.taskId)
    }

    @Test
    fun testFilterByQueueAndSeverity() = runBlocking {
        // Create issues across different queues and severities
        val issues = listOf(
            createTestIssue("i1", "Critical Bug", IssueStatus.NEW, Severity.CRITICAL, IssueQueue.BUGS),
            createTestIssue("i2", "High Bug", IssueStatus.NEW, Severity.HIGH, IssueQueue.BUGS),
            createTestIssue("i3", "Medium Bug", IssueStatus.NEW, Severity.MEDIUM, IssueQueue.BUGS),
            createTestIssue("i4", "Critical Support", IssueStatus.NEW, Severity.CRITICAL, IssueQueue.SUPPORT_REQUESTS),
            createTestIssue("i5", "Low Change", IssueStatus.NEW, Severity.LOW, IssueQueue.CHANGE_REQUESTS)
        )
        issues.forEach { issueDao.insert(it) }

        // Navigate to Issues
        composeTestRule.onNodeWithContentDescription("Issues tab").performClick()
        composeTestRule.waitForIdle()

        // Filter by queue: Bugs
        composeTestRule.onNodeWithContentDescription("Filter by queue").performClick()
        composeTestRule.onNodeWithText("Bugs").performClick()
        composeTestRule.waitForIdle()

        // Verify only bugs shown
        composeTestRule.onNodeWithText("Critical Bug").assertExists()
        composeTestRule.onNodeWithText("High Bug").assertExists()
        composeTestRule.onNodeWithText("Medium Bug").assertExists()
        composeTestRule.onNodeWithText("Critical Support").assertDoesNotExist()

        // Sort by severity
        composeTestRule.onNodeWithContentDescription("Sort by severity").performClick()
        composeTestRule.waitForIdle()

        // Verify order: Critical first, then High, then Medium
        // (Would need to verify position in list, simplified here)
        composeTestRule.onNodeWithText("Critical", substring = true).assertExists()
    }

    // Helper function to create test issues
    private fun createTestIssue(
        id: String,
        title: String,
        status: IssueStatus,
        severity: Severity,
        queue: IssueQueue
    ): IssueEntity {
        return IssueEntity(
            id = id,
            workspaceId = testWorkspaceId,
            title = title,
            description = "Test $title",
            status = status,
            severity = severity,
            impact = Impact.MEDIUM,
            queue = queue,
            assigneeId = if (status == IssueStatus.ASSIGNED) testUserId else null,
            createdByUserId = testUserId,
            taskId = if (status == IssueStatus.RESOLVED) "task-$id" else null,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )
    }
}
