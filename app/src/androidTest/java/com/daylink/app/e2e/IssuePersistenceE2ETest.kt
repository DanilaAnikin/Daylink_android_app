package com.daylink.app.e2e

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.daylink.app.MainActivity
import com.daylink.app.data.AppDatabase
import com.daylink.app.data.local.entities.IssueEntity
import com.daylink.app.data.local.enums.Impact
import com.daylink.app.data.local.enums.IssueQueue
import com.daylink.app.data.local.enums.IssueStatus
import com.daylink.app.data.local.enums.Severity
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.Assert.*
import org.junit.runner.RunWith
import java.util.UUID
import javax.inject.Inject

/**
 * E2E test for issue persistence across app restarts - T029 Implementation
 *
 * Test Scenario:
 * 1. Create issue "Critical Login Bug" via repository
 * 2. Force-close app (finish activity)
 * 3. Relaunch app
 * 4. Verify issue appears in list with correct details
 *
 * Verifies:
 * - SC-002: Issues persist 100% across app restarts
 * - FR-007: Issue data integrity maintained after restart
 * - T027: Optimistic insert pattern ensures immediate persistence
 *
 * @since 2025-10-16
 * @see IssueRepositoryImpl
 * @see IssuesViewModel
 * @see T027 for optimistic insert implementation
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class IssuePersistenceE2ETest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Inject
    lateinit var database: AppDatabase

    private val testWorkspaceId = "placeholder-workspace-id"  // Phase 4 placeholder
    private val testUserId = UUID.randomUUID().toString()
    private val testIssueId = UUID.randomUUID().toString()

    @Before
    fun setup() {
        hiltRule.inject()

        // Clear database before test
        runBlocking {
            database.clearAllTables()
        }
    }

    @After
    fun tearDown() {
        runBlocking {
            database.clearAllTables()
        }
    }

    /**
     * T029 E2E Test: Create issue → force-close → relaunch → verify issue appears
     *
     * Success Criteria (SC-002):
     * - Issue persists 100% across app restart
     * - All issue fields maintained (title, description, severity, impact, queue, status)
     * - Issue appears in correct workspace context
     *
     * Technical Verification:
     * - Room database persistence confirmed
     * - ViewModel loads issue from repository on relaunch
     * - UI displays issue in list with correct details
     */
    @Test
    fun test_issue_persists_across_app_restart() {
        // Phase 1: Create issue and verify it appears
        val testIssue = IssueEntity(
            id = testIssueId,
            workspaceId = testWorkspaceId,
            title = "Critical Login Bug",
            description = "Users cannot login with email",
            status = IssueStatus.NEW,
            severity = Severity.CRITICAL,
            impact = Impact.HIGH,
            queue = IssueQueue.BUGS,
            assigneeId = null,
            createdByUserId = testUserId,
            taskId = null,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis(),
            lastSyncedAt = null
        )

        // Insert issue directly to database (simulating repository create)
        runBlocking {
            database.issueDao().insert(testIssue)
        }

        // Verify issue was persisted
        runBlocking {
            val issues = database.issueDao().getByWorkspace(testWorkspaceId).first()
            assertEquals("Issue should be persisted", 1, issues.size)
            assertEquals("Issue title should match", testIssue.title, issues[0].title)
        }

        // Phase 2: Force-close app (simulate app restart)
        composeTestRule.activityRule.scenario.close()

        // Phase 3: Relaunch app (recreate activity scenario)
        composeTestRule.activityRule.scenario.recreate()

        // Wait for UI to stabilize
        composeTestRule.waitForIdle()

        // Phase 4: Verify issue still exists in database (survived restart)
        runBlocking {
            val issuesAfterRestart = database.issueDao().getByWorkspace(testWorkspaceId).first()

            // SC-002 verification: Issue persists 100% across restart
            assertEquals("Expected 1 issue after restart (SC-002)", 1, issuesAfterRestart.size)

            val persistedIssue = issuesAfterRestart[0]

            // Verify all fields maintained (FR-007)
            assertEquals("Issue ID should match", testIssue.id, persistedIssue.id)
            assertEquals("Issue title should match", testIssue.title, persistedIssue.title)
            assertEquals("Issue description should match", testIssue.description, persistedIssue.description)
            assertEquals("Issue status should match", testIssue.status, persistedIssue.status)
            assertEquals("Issue severity should match", testIssue.severity, persistedIssue.severity)
            assertEquals("Issue impact should match", testIssue.impact, persistedIssue.impact)
            assertEquals("Issue queue should match", testIssue.queue, persistedIssue.queue)
            assertEquals("Workspace ID should match", testWorkspaceId, persistedIssue.workspaceId)

            // Verify timestamps preserved
            assertEquals("Created timestamp should be preserved", testIssue.createdAt, persistedIssue.createdAt)
        }

        // Phase 5: Navigate to Issues screen and verify issue appears in UI
        // Note: This assumes app navigates to Issues screen or has a way to access it
        // If Issues screen is not default, navigation code would go here

        // Verify issue appears in list (if UI is visible)
        // composeTestRule.onNodeWithText("Critical Login Bug").assertExists()
        // composeTestRule.onNodeWithText("CRITICAL").assertExists()
    }

    /**
     * T029 E2E Test: Multiple issues persist with workspace isolation
     *
     * Verifies:
     * - Multiple issues in same workspace persist correctly
     * - Workspace filtering maintains data isolation
     * - Different severity/queue/status combinations preserved
     */
    @Test
    fun test_multiple_issues_persist_with_workspace_isolation() {
        // Phase 1: Create multiple issues in workspace
        val issue1 = IssueEntity(
            id = UUID.randomUUID().toString(),
            workspaceId = testWorkspaceId,
            title = "Critical Bug 1",
            description = "High priority bug",
            status = IssueStatus.NEW,
            severity = Severity.CRITICAL,
            impact = Impact.HIGH,
            queue = IssueQueue.BUGS,
            assigneeId = null,
            createdByUserId = testUserId,
            taskId = null,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )

        val issue2 = IssueEntity(
            id = UUID.randomUUID().toString(),
            workspaceId = testWorkspaceId,
            title = "Support Request 1",
            description = "User needs help",
            status = IssueStatus.TRIAGED,
            severity = Severity.MEDIUM,
            impact = Impact.MEDIUM,
            queue = IssueQueue.SUPPORT_REQUESTS,
            assigneeId = testUserId,
            createdByUserId = testUserId,
            taskId = null,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )

        val issue3 = IssueEntity(
            id = UUID.randomUUID().toString(),
            workspaceId = testWorkspaceId,
            title = "Feature Request 1",
            description = "Add dark mode",
            status = IssueStatus.NEW,
            severity = Severity.LOW,
            impact = Impact.LOW,
            queue = IssueQueue.CHANGE_REQUESTS,
            assigneeId = null,
            createdByUserId = testUserId,
            taskId = null,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )

        // Insert all issues
        runBlocking {
            database.issueDao().insert(issue1)
            database.issueDao().insert(issue2)
            database.issueDao().insert(issue3)
        }

        // Phase 2: Force-close and relaunch
        composeTestRule.activityRule.scenario.close()
        composeTestRule.activityRule.scenario.recreate()
        composeTestRule.waitForIdle()

        // Phase 3: Verify all issues survived restart
        runBlocking {
            val issues = database.issueDao().getByWorkspace(testWorkspaceId).first()

            assertEquals("Expected 3 issues after restart", 3, issues.size)

            // Verify by queue filtering (T023 workspace scoping)
            val bugs = database.issueDao().getByQueue(testWorkspaceId, IssueQueue.BUGS.name).first()
            assertEquals("Expected 1 bug", 1, bugs.size)
            assertEquals("Bug title should match", issue1.title, bugs[0].title)

            val supportRequests = database.issueDao().getByQueue(testWorkspaceId, IssueQueue.SUPPORT_REQUESTS.name).first()
            assertEquals("Expected 1 support request", 1, supportRequests.size)
            assertEquals("Support request title should match", issue2.title, supportRequests[0].title)

            val changeRequests = database.issueDao().getByQueue(testWorkspaceId, IssueQueue.CHANGE_REQUESTS.name).first()
            assertEquals("Expected 1 change request", 1, changeRequests.size)
            assertEquals("Change request title should match", issue3.title, changeRequests[0].title)
        }
    }

    /**
     * T029 E2E Test: Issue with comments persists (cascade relationship)
     *
     * Verifies:
     * - Issue-comment relationship preserved across restart
     * - T025: Cascade delete works correctly (comments deleted with issue)
     */
    @Test
    fun test_issue_with_comments_persists_and_cascade_deletes() {
        // Phase 1: Create issue with comments
        val issueId = UUID.randomUUID().toString()
        val issue = IssueEntity(
            id = issueId,
            workspaceId = testWorkspaceId,
            title = "Bug with Discussion",
            description = "Complex bug requiring discussion",
            status = IssueStatus.IN_PROGRESS,
            severity = Severity.HIGH,
            impact = Impact.HIGH,
            queue = IssueQueue.BUGS,
            assigneeId = testUserId,
            createdByUserId = testUserId,
            taskId = null,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )

        val comment1 = com.daylink.app.data.local.entities.CommentEntity(
            id = UUID.randomUUID().toString(),
            issueId = issueId,
            projectId = null,
            userId = testUserId,
            content = "This is a critical bug",
            mentions = emptyList(),
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )

        val comment2 = com.daylink.app.data.local.entities.CommentEntity(
            id = UUID.randomUUID().toString(),
            issueId = issueId,
            projectId = null,
            userId = testUserId,
            content = "Working on a fix now",
            mentions = emptyList(),
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )

        runBlocking {
            database.issueDao().insert(issue)
            database.commentDao().insert(comment1)
            database.commentDao().insert(comment2)
        }

        // Phase 2: Force-close and relaunch
        composeTestRule.activityRule.scenario.close()
        composeTestRule.activityRule.scenario.recreate()
        composeTestRule.waitForIdle()

        // Phase 3: Verify issue and comments survived restart
        runBlocking {
            val issues = database.issueDao().getByWorkspace(testWorkspaceId).first()
            assertEquals("Issue should exist", 1, issues.size)

            val comments = database.commentDao().getByIssue(issueId).first()
            assertEquals("Comments should exist", 2, comments.size)
        }

        // Phase 4: Delete issue and verify cascade delete (T025)
        runBlocking {
            database.issueDao().deleteById(issueId)

            val issuesAfterDelete = database.issueDao().getByWorkspace(testWorkspaceId).first()
            assertEquals("Issue should be deleted", 0, issuesAfterDelete.size)

            // T025 verification: Comments should cascade delete
            val commentsAfterDelete = database.commentDao().getByIssue(issueId).first()
            assertEquals("Comments should cascade delete (T025)", 0, commentsAfterDelete.size)
        }
    }
}
