package com.daylink.app.e2e

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.daylink.app.MainActivity
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * End-to-end test for workspace creation and messaging
 * Tests scenario from quickstart.md Scenario 2
 *
 * Requirements tested: FR-011, FR-012, FR-014, FR-015, FR-017
 *
 * Prerequisites:
 * - Backend running
 * - Test user logged in (Alice)
 * - At least 2 additional test users available (Bob, Charlie)
 */
@RunWith(AndroidJUnit4::class)
class WorkspaceE2ETest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun testWorkspaceCreation_withMultipleMembers() {
        // Navigate to Chat → Workspaces tab
        composeTestRule.onNodeWithText("Chat").performClick()
        composeTestRule.onNodeWithText("Workspaces").performClick()

        // Tap "Create Workspace" button
        composeTestRule.onNodeWithContentDescription("Create Workspace").performClick()

        // Enter workspace name
        val workspaceName = "Project Team"
        composeTestRule.onNodeWithTag("workspaceNameField")
            .performTextInput(workspaceName)

        // Search and add Bob
        composeTestRule.onNodeWithTag("memberSearchField").performTextInput("bob")
        composeTestRule.waitUntil(timeoutMillis = 1000) {
            composeTestRule.onAllNodesWithTag("memberSearchResult")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("Bob", substring = true, ignoreCase = true)
            .performClick()

        // Verify Bob added to selected members list
        composeTestRule.onNodeWithTag("selectedMembersList").assertExists()
        composeTestRule.onNodeWithText("Bob", substring = true).assertIsDisplayed()

        // Verify member count displays correctly (1 selected + creator = 2 total)
        composeTestRule.onNodeWithText("2/100 members").assertIsDisplayed()

        // Tap "Create" button
        composeTestRule.onNodeWithTag("createWorkspaceButton").performClick()

        // Verify workspace creation success
        composeTestRule.waitUntil(timeoutMillis = 2000) {
            try {
                composeTestRule.onNodeWithText(workspaceName).assertIsDisplayed()
                true
            } catch (e: AssertionError) {
                false
            }
        }

        // Verify Alice's role shows as "Admin"
        composeTestRule.onNodeWithText(workspaceName).performClick()
        composeTestRule.onNodeWithText("Admin", substring = true).assertIsDisplayed()
    }

    @Test
    fun testWorkspaceMessaging_allMembersSeeMessage() {
        // Navigate to existing workspace
        composeTestRule.onNodeWithText("Chat").performClick()
        composeTestRule.onNodeWithText("Workspaces").performClick()

        // Open "Project Team" workspace (created in previous test)
        composeTestRule.onNodeWithText("Project Team").performClick()

        // Send workspace message
        val testMessage = "Welcome everyone!"
        composeTestRule.onNodeWithTag("messageInputField")
            .performTextInput(testMessage)
        composeTestRule.onNodeWithTag("sendButton").performClick()

        // Verify message appears immediately
        composeTestRule.onNodeWithText(testMessage).assertIsDisplayed()

        // Verify message is synced
        composeTestRule.waitUntil(timeoutMillis = 2000) {
            try {
                composeTestRule.onNodeWithTag("messageSynced").assertExists()
                true
            } catch (e: AssertionError) {
                false
            }
        }
    }

    @Test
    fun testWorkspace_adminCanAddMembers() {
        // Navigate to workspace as admin
        composeTestRule.onNodeWithText("Chat").performClick()
        composeTestRule.onNodeWithText("Workspaces").performClick()
        composeTestRule.onNodeWithText("Project Team").performClick()

        // Open workspace settings
        composeTestRule.onNodeWithContentDescription("Workspace settings").performClick()

        // Tap "Add Members" button (should be enabled for admin)
        composeTestRule.onNodeWithText("Add Members").assertIsEnabled()
        composeTestRule.onNodeWithText("Add Members").performClick()

        // Search for Charlie
        composeTestRule.onNodeWithTag("memberSearchField").performTextInput("charlie")
        composeTestRule.waitUntil(timeoutMillis = 1000) {
            composeTestRule.onAllNodesWithTag("memberSearchResult")
                .fetchSemanticsNodes().isNotEmpty()
        }

        // Select Charlie
        composeTestRule.onNodeWithText("Charlie", substring = true, ignoreCase = true)
            .performClick()

        // Verify Charlie appears in members list
        composeTestRule.waitUntil(timeoutMillis = 1000) {
            try {
                composeTestRule.onNodeWithText("Charlie", substring = true).assertIsDisplayed()
                true
            } catch (e: AssertionError) {
                false
            }
        }

        // Verify Charlie's role is "Member" (not admin)
        composeTestRule.onNodeWithText("Member", substring = true).assertIsDisplayed()
    }

    @Test
    fun testWorkspace_memberCannotAddMembers() {
        // This test would require logging in as Bob (a non-admin member)
        // For now, this is a placeholder for multi-user testing

        // TODO: Implement with second test user
        // Expected behavior: "Add Members" button disabled or hidden for non-admins
    }

    @Test
    fun testWorkspace_capacityValidation() {
        // Navigate to workspace creation
        composeTestRule.onNodeWithText("Chat").performClick()
        composeTestRule.onNodeWithText("Workspaces").performClick()
        composeTestRule.onNodeWithContentDescription("Create Workspace").performClick()

        // Enter workspace name
        composeTestRule.onNodeWithTag("workspaceNameField")
            .performTextInput("Large Workspace")

        // Attempt to add 100 members (99 + creator)
        // This test requires 99 test users to be available

        // For now, verify member count validation exists
        composeTestRule.onNodeWithText("/100 members").assertExists()

        // TODO: Implement full capacity test when test data available
        // Expected: Error message "Workspace at capacity (100 members max)"
    }

    @Test
    fun testWorkspace_nameValidation() {
        // Navigate to workspace creation
        composeTestRule.onNodeWithText("Chat").performClick()
        composeTestRule.onNodeWithText("Workspaces").performClick()
        composeTestRule.onNodeWithContentDescription("Create Workspace").performClick()

        // Attempt to create workspace with empty name
        composeTestRule.onNodeWithTag("createWorkspaceButton").performClick()

        // Verify validation error appears
        composeTestRule.onNodeWithText("Workspace name is required", substring = true)
            .assertIsDisplayed()

        // Enter valid name
        composeTestRule.onNodeWithTag("workspaceNameField")
            .performTextInput("Valid Name")

        // Verify error clears
        composeTestRule.onNodeWithText("Workspace name is required").assertDoesNotExist()

        // Test max length (255 characters)
        composeTestRule.onNodeWithTag("workspaceNameField").performTextClearance()
        val longName = "a".repeat(256)
        composeTestRule.onNodeWithTag("workspaceNameField").performTextInput(longName)

        // Verify validation error for max length
        composeTestRule.onNodeWithText("Workspace name too long", substring = true)
            .assertIsDisplayed()
    }

    @Test
    fun testWorkspace_listSortsByRecency() {
        // Navigate to Workspaces tab
        composeTestRule.onNodeWithText("Chat").performClick()
        composeTestRule.onNodeWithText("Workspaces").performClick()

        // Verify workspaces are sorted by most recent activity
        // This requires multiple workspaces with different last_message_at timestamps

        val workspaceItems = composeTestRule.onAllNodesWithTag("workspaceListItem")
            .fetchSemanticsNodes()

        // Verify at least one workspace exists
        assert(workspaceItems.isNotEmpty()) {
            "Expected at least one workspace in the list"
        }

        // TODO: Verify sorting order by comparing timestamps
    }
}
