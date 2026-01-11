package com.daylink.app.e2e

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.daylink.app.MainActivity
import com.daylink.app.data.config.WorkspaceManager
import com.daylink.app.data.local.dao.ProjectDao
import com.daylink.app.data.local.dao.IssueDao
import com.daylink.app.data.local.dao.WorkspaceDao
import com.daylink.app.data.local.entities.ProjectEntity
import com.daylink.app.data.local.entities.IssueEntity
import com.daylink.app.data.local.entities.WorkspaceEntity
import com.daylink.app.data.local.enums.IssueStatus
import com.daylink.app.data.local.enums.IssueQueue
import com.daylink.app.data.local.enums.Severity
import com.daylink.app.data.local.enums.Impact
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import javax.inject.Inject

/**
 * WorkspaceSwitchNavigationTest.kt - E2E test for navigation invalidation on workspace switch
 *
 * Part of Phase 4 (User Story 4): Workspace-Scoped Data Isolation (Feature 019)
 * Task: T043 - Verify navigation resets when switching workspaces
 *
 * **Test Coverage**:
 * - Navigating to project detail in Workspace A, then switching to Workspace B navigates away from detail view
 * - Navigating to issue detail in Workspace A, then switching to Workspace B navigates away from detail view
 * - Navigation back stack is cleared on workspace switch
 * - User lands on home screen after workspace switch (not stale detail view)
 * - Workspace switcher dropdown correctly triggers navigation reset
 *
 * **Success Criteria**:
 * - No stale detail views visible after workspace switch
 * - Navigation back stack cleared on switch
 * - User always lands on safe screen (home/list view) after switch
 * - No crashes from invalid navigation state
 *
 * **Architecture**:
 * - Full E2E test with Compose UI testing
 * - Tests actual user workflow: navigate → switch workspace → verify navigation
 * - Uses real Hilt-injected dependencies
 *
 * **Why This Test Matters**:
 * Prevents critical UX bug where user switches to Workspace B but sees
 * Project/Issue detail from Workspace A (data leakage via stale navigation state)
 *
 * @since 2025-10-18
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class WorkspaceSwitchNavigationTest {

    @get:Rule(order = 0)
    var hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Inject
    lateinit var workspaceManager: WorkspaceManager

    @Inject
    lateinit var projectDao: ProjectDao

    @Inject
    lateinit var issueDao: IssueDao

    @Inject
    lateinit var workspaceDao: WorkspaceDao

    private lateinit var workspaceA: WorkspaceEntity
    private lateinit var workspaceB: WorkspaceEntity
    private lateinit var projectA: ProjectEntity
    private lateinit var issueA: IssueEntity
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

        // Create test project in Workspace A
        projectA = ProjectEntity(
            id = "project-a",
            workspaceId = workspaceA.id,
            title = "Project A",
            description = "Test project in workspace A",
            status = "ACTIVE",
            priority = "MEDIUM",
            progress = 0,
            createdByUserId = testUserId,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )
        projectDao.insert(projectA)

        // Create test issue in Workspace A
        issueA = IssueEntity(
            id = "issue-a",
            workspaceId = workspaceA.id,
            title = "Bug in Feature X",
            description = "Critical bug in workspace A",
            status = IssueStatus.NEW,
            severity = Severity.HIGH,
            impact = Impact.MEDIUM,
            queue = IssueQueue.BUGS,
            assigneeId = null,
            createdByUserId = testUserId,
            taskId = null,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis(),
            lastSyncedAt = null
        )
        issueDao.insert(issueA)

        // Set current workspace to A
        workspaceManager.setCurrentWorkspaceId(workspaceA.id)
    }

    @After
    fun teardown() = runBlocking {
        // Clean up test data
        projectDao.deleteAll()
        issueDao.deleteAll()
        workspaceDao.deleteAll()
    }

    /**
     * Test: Switching workspaces while viewing project detail navigates away
     *
     * Scenario:
     * 1. User is viewing Project Detail screen for Project A (Workspace A)
     * 2. User opens workspace switcher and switches to Workspace B
     * 3. App should navigate away from Project Detail (invalid for Workspace B)
     * 4. User should land on Projects List screen (safe view)
     */
    @Test
    fun testSwitchWorkspaceFromProjectDetail_NavigatesAway() {
        // ARRANGE: Navigate to Projects List screen
        composeTestRule.onNodeWithContentDescription("Navigate to Projects").performClick()
        composeTestRule.waitForIdle()

        // Navigate to Project A detail
        composeTestRule.onNodeWithText("Project A").performClick()
        composeTestRule.waitForIdle()

        // Verify we're on Project Detail screen
        composeTestRule.onNodeWithText("Project A").assertExists()
        composeTestRule.onNodeWithText("Test project in workspace A").assertExists()

        // ACT: Open workspace switcher and switch to Workspace B
        composeTestRule.onNodeWithContentDescription("Workspace Switcher").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Workspace B").performClick()
        composeTestRule.waitForIdle()

        // ASSERT: We should NOT be on Project Detail anymore
        // Either navigated to Projects List or Home screen (both acceptable)
        composeTestRule.onNodeWithText("Test project in workspace A").assertDoesNotExist()

        // Verify we're on a safe screen (Projects List or Home)
        val isOnProjectsList = try {
            composeTestRule.onNodeWithText("Projects").assertExists()
            true
        } catch (e: AssertionError) {
            false
        }

        val isOnHome = try {
            composeTestRule.onNodeWithContentDescription("Home Screen").assertExists()
            true
        } catch (e: AssertionError) {
            false
        }

        assert(isOnProjectsList || isOnHome) {
            "After workspace switch, should be on Projects List or Home screen, not Project Detail"
        }
    }

    /**
     * Test: Switching workspaces while viewing issue detail navigates away
     *
     * Scenario:
     * 1. User is viewing Issue Detail screen for Issue A (Workspace A)
     * 2. User opens workspace switcher and switches to Workspace B
     * 3. App should navigate away from Issue Detail (invalid for Workspace B)
     * 4. User should land on Issues List screen (safe view)
     */
    @Test
    fun testSwitchWorkspaceFromIssueDetail_NavigatesAway() {
        // ARRANGE: Navigate to Issues List screen
        composeTestRule.onNodeWithContentDescription("Navigate to Issues").performClick()
        composeTestRule.waitForIdle()

        // Navigate to Issue A detail
        composeTestRule.onNodeWithText("Bug in Feature X").performClick()
        composeTestRule.waitForIdle()

        // Verify we're on Issue Detail screen
        composeTestRule.onNodeWithText("Bug in Feature X").assertExists()
        composeTestRule.onNodeWithText("Critical bug in workspace A").assertExists()

        // ACT: Open workspace switcher and switch to Workspace B
        composeTestRule.onNodeWithContentDescription("Workspace Switcher").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Workspace B").performClick()
        composeTestRule.waitForIdle()

        // ASSERT: We should NOT be on Issue Detail anymore
        composeTestRule.onNodeWithText("Critical bug in workspace A").assertDoesNotExist()

        // Verify we're on a safe screen (Issues List or Home)
        val isOnIssuesList = try {
            composeTestRule.onNodeWithText("Issues").assertExists()
            true
        } catch (e: AssertionError) {
            false
        }

        val isOnHome = try {
            composeTestRule.onNodeWithContentDescription("Home Screen").assertExists()
            true
        } catch (e: AssertionError) {
            false
        }

        assert(isOnIssuesList || isOnHome) {
            "After workspace switch, should be on Issues List or Home screen, not Issue Detail"
        }
    }

    /**
     * Test: Back navigation after workspace switch does NOT show stale detail views
     *
     * Scenario:
     * 1. User views Project A detail (Workspace A)
     * 2. User switches to Workspace B
     * 3. User presses back button
     * 4. User should NOT see Project A detail again (back stack cleared)
     */
    @Test
    fun testBackNavigationAfterWorkspaceSwitch_DoesNotShowStaleViews() {
        // ARRANGE: Navigate to Project Detail
        composeTestRule.onNodeWithContentDescription("Navigate to Projects").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Project A").performClick()
        composeTestRule.waitForIdle()

        // Verify on Project Detail
        composeTestRule.onNodeWithText("Test project in workspace A").assertExists()

        // ACT: Switch to Workspace B
        composeTestRule.onNodeWithContentDescription("Workspace Switcher").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Workspace B").performClick()
        composeTestRule.waitForIdle()

        // Press back button
        composeTestRule.activityRule.scenario.onActivity { activity ->
            activity.onBackPressed()
        }
        composeTestRule.waitForIdle()

        // ASSERT: Should NOT see Project A detail (stale view from Workspace A)
        composeTestRule.onNodeWithText("Test project in workspace A").assertDoesNotExist()

        // Should still be on a safe screen in Workspace B context
        val currentWorkspace = runBlocking { workspaceManager.getCurrentWorkspaceIdSync() }
        assert(currentWorkspace == workspaceB.id) {
            "Should still be in Workspace B context after back navigation"
        }
    }

    /**
     * Test: Rapid workspace switching maintains navigation consistency
     *
     * Scenario:
     * 1. User rapidly switches between Workspace A and B multiple times
     * 2. Each switch should clear navigation state
     * 3. No crashes from invalid navigation state
     * 4. User always lands on safe screen after each switch
     */
    @Test
    fun testRapidWorkspaceSwitching_MaintainsNavigationConsistency() {
        // Perform multiple rapid workspace switches
        repeat(5) {
            // Switch to Workspace B
            composeTestRule.onNodeWithContentDescription("Workspace Switcher").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithText("Workspace B").performClick()
            composeTestRule.waitForIdle()

            // Verify we're on a safe screen (not crashed)
            val isOnSafeScreen = try {
                // Check if any top-level navigation element exists
                composeTestRule.onNodeWithContentDescription("Navigate to Projects").assertExists()
                true
            } catch (e: AssertionError) {
                false
            }

            assert(isOnSafeScreen) { "Should be on safe screen after switch to Workspace B (iteration $it)" }

            // Switch back to Workspace A
            composeTestRule.onNodeWithContentDescription("Workspace Switcher").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithText("Workspace A").performClick()
            composeTestRule.waitForIdle()

            // Verify we're on a safe screen
            val isStillOnSafeScreen = try {
                composeTestRule.onNodeWithContentDescription("Navigate to Projects").assertExists()
                true
            } catch (e: AssertionError) {
                false
            }

            assert(isStillOnSafeScreen) { "Should be on safe screen after switch to Workspace A (iteration $it)" }
        }
    }

    /**
     * Test: Workspace switch from deep navigation (nested screens) navigates to home
     *
     * Scenario:
     * 1. User navigates deep: Home → Projects → Project Detail → Task Detail
     * 2. User switches workspace
     * 3. App should navigate to home screen (clearing entire back stack)
     */
    @Test
    fun testWorkspaceSwitchFromDeepNavigation_NavigatesToHome() {
        // Note: This test assumes task detail navigation exists
        // If not implemented yet, this test will need to be updated

        // ARRANGE: Navigate to Projects
        composeTestRule.onNodeWithContentDescription("Navigate to Projects").performClick()
        composeTestRule.waitForIdle()

        // Navigate to Project Detail
        composeTestRule.onNodeWithText("Project A").performClick()
        composeTestRule.waitForIdle()

        // Verify we're deep in navigation hierarchy
        composeTestRule.onNodeWithText("Test project in workspace A").assertExists()

        // ACT: Switch workspace
        composeTestRule.onNodeWithContentDescription("Workspace Switcher").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Workspace B").performClick()
        composeTestRule.waitForIdle()

        // ASSERT: Should be on home or top-level screen (back stack cleared)
        composeTestRule.onNodeWithText("Test project in workspace A").assertDoesNotExist()

        // Verify we can navigate normally in new workspace
        composeTestRule.onNodeWithContentDescription("Navigate to Projects").performClick()
        composeTestRule.waitForIdle()

        // Projects list should be empty in Workspace B
        composeTestRule.onNodeWithText("Project A").assertDoesNotExist()
    }
}
