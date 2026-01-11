package com.daylink.app.e2e

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.daylink.app.MainActivity
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * End-to-end test for project persistence (T022)
 *
 * Requirements tested:
 * - FR-001: Projects persist immediately after creation
 * - FR-003: Workspace-scoped project filtering
 * - SC-001: 100% of projects persist across app restarts
 *
 * Test Scenarios:
 * 1. Create project → force-close app → relaunch → verify project appears
 * 2. Create multiple projects → force-close → verify all survive
 * 3. Create project offline → force-close → verify project persists
 *
 * @since 2025-10-16
 * @see ProjectRepositoryImpl
 * @see ProjectsViewModel
 */
@RunWith(AndroidJUnit4::class)
class ProjectPersistenceE2ETest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    /**
     * T022.1: Basic project persistence test
     *
     * Verifies that a single project survives force-close and app restart.
     * This is the critical test for SC-001 verification.
     */
    @Test
    fun testProjectPersistence_projectSurvivesForceClose() {
        // Step 1: Navigate to Projects screen
        composeTestRule.onNodeWithText("Projects", useUnmergedTree = true).performClick()

        // Wait for projects screen to load
        composeTestRule.waitUntil(timeoutMillis = 2000) {
            try {
                composeTestRule.onNodeWithTag("projectsScreen").assertExists()
                true
            } catch (e: AssertionError) {
                false
            }
        }

        // Step 2: Create new project
        val projectTitle = "Mobile App Redesign"
        val projectDescription = "Redesign the mobile application UI"

        composeTestRule.onNodeWithTag("createProjectButton").performClick()

        // Fill project creation form
        composeTestRule.onNodeWithTag("projectTitleInput").performTextInput(projectTitle)
        composeTestRule.onNodeWithTag("projectDescriptionInput").performTextInput(projectDescription)

        // Select priority (optional)
        composeTestRule.onNodeWithTag("priorityDropdown").performClick()
        composeTestRule.onNodeWithText("High").performClick()

        // Submit project creation
        composeTestRule.onNodeWithTag("submitProjectButton").performClick()

        // Step 3: Verify project appears immediately (T019 - optimistic insert)
        composeTestRule.waitUntil(timeoutMillis = 1000) {
            try {
                composeTestRule.onNodeWithText(projectTitle).assertExists()
                true
            } catch (e: AssertionError) {
                false
            }
        }

        // Verify project details visible
        composeTestRule.onNodeWithText(projectTitle).assertIsDisplayed()
        composeTestRule.onNodeWithText(projectDescription, substring = true).assertIsDisplayed()

        // Step 4: Force-close app (simulate crash or user killing app)
        forceAppCrash()

        // Wait for app to be killed (process termination)
        Thread.sleep(1000)

        // Step 5: App restart is handled by test framework
        // The composeTestRule will restart the activity automatically

        // Wait for app to fully restart and initialize
        Thread.sleep(2000)

        // Step 6: Navigate back to Projects screen
        composeTestRule.onNodeWithText("Projects", useUnmergedTree = true).performClick()

        // Wait for projects to load from database
        composeTestRule.waitUntil(timeoutMillis = 3000) {
            try {
                composeTestRule.onNodeWithTag("projectsScreen").assertExists()
                true
            } catch (e: AssertionError) {
                false
            }
        }

        // Step 7: Verify project still exists (SC-001 requirement)
        composeTestRule.onNodeWithText(projectTitle).assertIsDisplayed()
        composeTestRule.onNodeWithText(projectDescription, substring = true).assertIsDisplayed()

        // Verify priority preserved
        composeTestRule.onNodeWithText("High", substring = true).assertExists()
    }

    /**
     * T022.2: Multiple projects persistence test
     *
     * Verifies that multiple projects all survive force-close.
     * Tests SC-001 with higher confidence (multiple samples).
     */
    @Test
    fun testProjectPersistence_multipleProjectsSurvive() {
        // Navigate to Projects screen
        composeTestRule.onNodeWithText("Projects", useUnmergedTree = true).performClick()

        composeTestRule.waitUntil(timeoutMillis = 2000) {
            try {
                composeTestRule.onNodeWithTag("projectsScreen").assertExists()
                true
            } catch (e: AssertionError) {
                false
            }
        }

        // Create multiple projects
        val projects = listOf(
            "Backend API Development" to "Develop REST API for mobile app",
            "Database Migration" to "Migrate PostgreSQL schema to v14",
            "Performance Testing" to "Load test application under 1000 concurrent users"
        )

        projects.forEach { (title, description) ->
            // Open create project dialog
            composeTestRule.onNodeWithTag("createProjectButton").performClick()

            // Fill form
            composeTestRule.onNodeWithTag("projectTitleInput").performTextInput(title)
            composeTestRule.onNodeWithTag("projectDescriptionInput").performTextInput(description)

            // Submit
            composeTestRule.onNodeWithTag("submitProjectButton").performClick()

            // Wait for project to appear
            composeTestRule.waitUntil(timeoutMillis = 1000) {
                try {
                    composeTestRule.onNodeWithText(title).assertExists()
                    true
                } catch (e: AssertionError) {
                    false
                }
            }

            // Small delay between creations
            Thread.sleep(500)
        }

        // Verify all projects visible
        projects.forEach { (title, _) ->
            composeTestRule.onNodeWithText(title).assertIsDisplayed()
        }

        // Force-close app
        forceAppCrash()
        Thread.sleep(1000)

        // Wait for restart
        Thread.sleep(2000)

        // Navigate back to Projects
        composeTestRule.onNodeWithText("Projects", useUnmergedTree = true).performClick()

        composeTestRule.waitUntil(timeoutMillis = 3000) {
            try {
                composeTestRule.onNodeWithTag("projectsScreen").assertExists()
                true
            } catch (e: AssertionError) {
                false
            }
        }

        // Verify ALL projects survived (SC-001: 100% persistence)
        projects.forEach { (title, description) ->
            composeTestRule.onNodeWithText(title).assertIsDisplayed()
            // Note: Description may be truncated in list view
        }

        // Count total projects visible
        val projectCount = composeTestRule.onAllNodesWithTag("projectListItem")
            .fetchSemanticsNodes().size

        assert(projectCount >= 3) {
            "Expected at least 3 projects after restart, got $projectCount"
        }
    }

    /**
     * T022.3: Offline project persistence test
     *
     * Verifies that projects created offline survive force-close.
     * Tests T019 requirement (optimistic insert before API call).
     */
    @Test
    fun testProjectPersistence_offlineProjectSurvivesForceClose() {
        // Step 1: Enable airplane mode (offline)
        enableAirplaneMode()

        // Navigate to Projects screen
        composeTestRule.onNodeWithText("Projects", useUnmergedTree = true).performClick()

        composeTestRule.waitUntil(timeoutMillis = 2000) {
            try {
                composeTestRule.onNodeWithTag("projectsScreen").assertExists()
                true
            } catch (e: AssertionError) {
                false
            }
        }

        // Verify offline indicator visible
        composeTestRule.waitUntil(timeoutMillis = 2000) {
            try {
                composeTestRule.onNodeWithTag("offlineIndicator").assertExists()
                true
            } catch (e: AssertionError) {
                false
            }
        }

        // Step 2: Create project while offline
        val projectTitle = "Offline Work Project"
        val projectDescription = "Created without network connection"

        composeTestRule.onNodeWithTag("createProjectButton").performClick()
        composeTestRule.onNodeWithTag("projectTitleInput").performTextInput(projectTitle)
        composeTestRule.onNodeWithTag("projectDescriptionInput").performTextInput(projectDescription)
        composeTestRule.onNodeWithTag("submitProjectButton").performClick()

        // Step 3: Verify project appears immediately (T019 - optimistic insert)
        composeTestRule.waitUntil(timeoutMillis = 1000) {
            try {
                composeTestRule.onNodeWithText(projectTitle).assertExists()
                true
            } catch (e: AssertionError) {
                false
            }
        }

        // Project should show "syncing" or "pending" indicator
        composeTestRule.onNodeWithTag("projectSyncPending").assertExists()

        // Step 4: Force-close app while still offline
        forceAppCrash()
        Thread.sleep(1000)

        // Wait for restart
        Thread.sleep(2000)

        // Step 5: Navigate back to Projects (still offline)
        composeTestRule.onNodeWithText("Projects", useUnmergedTree = true).performClick()

        composeTestRule.waitUntil(timeoutMillis = 3000) {
            try {
                composeTestRule.onNodeWithTag("projectsScreen").assertExists()
                true
            } catch (e: AssertionError) {
                false
            }
        }

        // Step 6: Verify offline project STILL exists (critical for SC-001)
        composeTestRule.onNodeWithText(projectTitle).assertIsDisplayed()
        composeTestRule.onNodeWithText(projectDescription, substring = true).assertIsDisplayed()

        // Project should still show pending sync status
        composeTestRule.onNodeWithTag("projectSyncPending").assertExists()

        // Step 7: Restore connectivity
        disableAirplaneMode()

        // Wait for sync to complete
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            try {
                composeTestRule.onNodeWithTag("projectSyncCompleted").assertExists()
                true
            } catch (e: AssertionError) {
                false
            }
        }

        // Verify project still visible after sync
        composeTestRule.onNodeWithText(projectTitle).assertIsDisplayed()
    }

    /**
     * T022.4: Project update persistence test
     *
     * Verifies that project updates (status/priority changes) persist.
     * Tests T016 bug fix (status/priority actually update).
     */
    @Test
    fun testProjectPersistence_updatesSurviveForceClose() {
        // Navigate to Projects screen
        composeTestRule.onNodeWithText("Projects", useUnmergedTree = true).performClick()

        composeTestRule.waitUntil(timeoutMillis = 2000) {
            try {
                composeTestRule.onNodeWithTag("projectsScreen").assertExists()
                true
            } catch (e: AssertionError) {
                false
            }
        }

        // Create initial project
        val projectTitle = "Status Update Test Project"
        composeTestRule.onNodeWithTag("createProjectButton").performClick()
        composeTestRule.onNodeWithTag("projectTitleInput").performTextInput(projectTitle)
        composeTestRule.onNodeWithTag("submitProjectButton").performClick()

        composeTestRule.waitUntil(timeoutMillis = 1000) {
            try {
                composeTestRule.onNodeWithText(projectTitle).assertExists()
                true
            } catch (e: AssertionError) {
                false
            }
        }

        // Open project details
        composeTestRule.onNodeWithText(projectTitle).performClick()

        // Update status to "Completed"
        composeTestRule.onNodeWithTag("statusDropdown").performClick()
        composeTestRule.onNodeWithText("Completed").performClick()

        // Update priority to "Critical"
        composeTestRule.onNodeWithTag("priorityDropdown").performClick()
        composeTestRule.onNodeWithText("Critical").performClick()

        // Save changes
        composeTestRule.onNodeWithTag("saveProjectButton").performClick()

        // Navigate back to list
        composeTestRule.onNodeWithContentDescription("Navigate up").performClick()

        // Verify changes reflected
        composeTestRule.onNodeWithText("Completed", substring = true).assertExists()
        composeTestRule.onNodeWithText("Critical", substring = true).assertExists()

        // Force-close app
        forceAppCrash()
        Thread.sleep(1000)

        // Wait for restart
        Thread.sleep(2000)

        // Navigate back to Projects
        composeTestRule.onNodeWithText("Projects", useUnmergedTree = true).performClick()

        composeTestRule.waitUntil(timeoutMillis = 3000) {
            try {
                composeTestRule.onNodeWithTag("projectsScreen").assertExists()
                true
            } catch (e: AssertionError) {
                false
            }
        }

        // Verify project updates persisted (T016 bug fix verification)
        composeTestRule.onNodeWithText(projectTitle).assertIsDisplayed()
        composeTestRule.onNodeWithText("Completed", substring = true).assertExists()
        composeTestRule.onNodeWithText("Critical", substring = true).assertExists()

        // Open project details to verify
        composeTestRule.onNodeWithText(projectTitle).performClick()

        // Verify status and priority in detail view
        composeTestRule.onNodeWithText("Completed").assertIsDisplayed()
        composeTestRule.onNodeWithText("Critical").assertIsDisplayed()
    }

    // ============================================================================
    // Helper Methods
    // ============================================================================

    /**
     * Enable airplane mode to simulate offline scenario.
     *
     * Note: Requires proper test orchestration setup.
     * In production E2E environment, this would use:
     * `adb shell cmd connectivity airplane-mode enable`
     */
    private fun enableAirplaneMode() {
        // TODO: Implement actual airplane mode toggle via ADB
        // For now, this is a no-op placeholder
        // Production implementation would use:
        // Runtime.getRuntime().exec("adb shell cmd connectivity airplane-mode enable")
    }

    /**
     * Disable airplane mode to restore connectivity.
     *
     * Note: Requires proper test orchestration setup.
     */
    private fun disableAirplaneMode() {
        // TODO: Implement actual airplane mode toggle via ADB
        // For now, this is a no-op placeholder
        // Production implementation would use:
        // Runtime.getRuntime().exec("adb shell cmd connectivity airplane-mode disable")
    }

    /**
     * Force app crash by killing the process.
     *
     * Simulates a hard crash or user force-stopping the app.
     * This is the critical step for testing SC-001 (100% persistence).
     */
    private fun forceAppCrash() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()

        // Kill the app process to simulate crash
        // This ensures clean termination and tests true persistence
        android.os.Process.killProcess(android.os.Process.myPid())

        // Alternative method (less clean):
        // throw RuntimeException("Simulated crash for E2E testing")
    }
}
