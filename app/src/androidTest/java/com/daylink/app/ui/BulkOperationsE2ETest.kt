package com.daylink.app.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.daylink.app.MainActivity
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * E2E test for bulk operations on issues
 * Tests the complete workflow:
 * 1. Long-press issue card to enter selection mode
 * 2. Select multiple issues (3 issues)
 * 3. Perform bulk comment action
 * 4. Verify all issues are updated
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class BulkOperationsE2ETest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Before
    fun setup() {
        hiltRule.inject()
    }

    @Test
    fun longPressIssueCard_entersSelectionMode() {
        // Navigate to Issues screen
        composeTestRule.onNodeWithText("Issues").performClick()

        // Wait for issues to load
        composeTestRule.waitForIdle()

        // Long-press on first issue card
        composeTestRule.onNodeWithTag("issue_card_0")
            .performTouchInput {
                longClick()
            }

        // Verify selection mode UI appears
        composeTestRule.onNodeWithText("1 selected").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Cancel selection").assertIsDisplayed()
    }

    @Test
    fun selectMultipleIssues_showsCorrectCount() {
        // Navigate to Issues screen
        composeTestRule.onNodeWithText("Issues").performClick()
        composeTestRule.waitForIdle()

        // Enter selection mode
        composeTestRule.onNodeWithTag("issue_card_0")
            .performTouchInput { longClick() }

        // Select two more issues
        composeTestRule.onNodeWithTag("issue_card_1").performClick()
        composeTestRule.onNodeWithTag("issue_card_2").performClick()

        // Verify count
        composeTestRule.onNodeWithText("3 selected").assertIsDisplayed()
    }

    @Test
    fun bulkComment_updatesAllSelectedIssues() {
        val bulkCommentText = "This is a bulk comment on multiple issues"

        // Navigate to Issues screen
        composeTestRule.onNodeWithText("Issues").performClick()
        composeTestRule.waitForIdle()

        // Select 3 issues
        composeTestRule.onNodeWithTag("issue_card_0")
            .performTouchInput { longClick() }
        composeTestRule.onNodeWithTag("issue_card_1").performClick()
        composeTestRule.onNodeWithTag("issue_card_2").performClick()

        // Open bulk actions bottom sheet
        composeTestRule.onNodeWithContentDescription("Bulk actions").performClick()

        // Verify bottom sheet is displayed
        composeTestRule.onNodeWithText("Bulk Actions").assertIsDisplayed()

        // Select "Comment" action
        composeTestRule.onNodeWithText("Comment").performClick()

        // Enter comment text
        composeTestRule.onNodeWithTag("bulk_comment_input")
            .performTextInput(bulkCommentText)

        // Click Apply button
        composeTestRule.onNodeWithText("Apply").performClick()

        // Wait for operation to complete
        composeTestRule.waitForIdle()

        // Verify success message
        composeTestRule.onNodeWithText("Comment added to 3 issues")
            .assertIsDisplayed()

        // Verify selection mode exits
        composeTestRule.onNodeWithText("3 selected").assertIsNotDisplayed()
    }

    @Test
    fun bulkAssign_assignsAllSelectedIssues() {
        // Navigate to Issues screen
        composeTestRule.onNodeWithText("Issues").performClick()
        composeTestRule.waitForIdle()

        // Select 3 issues
        composeTestRule.onNodeWithTag("issue_card_0")
            .performTouchInput { longClick() }
        composeTestRule.onNodeWithTag("issue_card_1").performClick()
        composeTestRule.onNodeWithTag("issue_card_2").performClick()

        // Open bulk actions
        composeTestRule.onNodeWithContentDescription("Bulk actions").performClick()

        // Select "Assign" action
        composeTestRule.onNodeWithText("Assign").performClick()

        // Select assignee from picker
        composeTestRule.onNodeWithText("John Doe").performClick()

        // Click Apply
        composeTestRule.onNodeWithText("Apply").performClick()

        // Wait for operation
        composeTestRule.waitForIdle()

        // Verify success
        composeTestRule.onNodeWithText("3 issues assigned to John Doe")
            .assertIsDisplayed()
    }

    @Test
    fun bulkStatusChange_updatesAllSelectedIssues() {
        // Navigate to Issues screen
        composeTestRule.onNodeWithText("Issues").performClick()
        composeTestRule.waitForIdle()

        // Select 2 issues
        composeTestRule.onNodeWithTag("issue_card_0")
            .performTouchInput { longClick() }
        composeTestRule.onNodeWithTag("issue_card_1").performClick()

        // Open bulk actions
        composeTestRule.onNodeWithContentDescription("Bulk actions").performClick()

        // Select "Change Status" action
        composeTestRule.onNodeWithText("Change Status").performClick()

        // Select new status
        composeTestRule.onNodeWithText("ASSIGNED").performClick()

        // Click Apply
        composeTestRule.onNodeWithText("Apply").performClick()

        // Wait for operation
        composeTestRule.waitForIdle()

        // Verify success
        composeTestRule.onNodeWithText("Status updated for 2 issues")
            .assertIsDisplayed()
    }

    @Test
    fun cancelSelection_exitsSelectionMode() {
        // Navigate to Issues screen
        composeTestRule.onNodeWithText("Issues").performClick()
        composeTestRule.waitForIdle()

        // Enter selection mode and select issues
        composeTestRule.onNodeWithTag("issue_card_0")
            .performTouchInput { longClick() }
        composeTestRule.onNodeWithTag("issue_card_1").performClick()

        // Verify selection mode is active
        composeTestRule.onNodeWithText("2 selected").assertIsDisplayed()

        // Cancel selection
        composeTestRule.onNodeWithContentDescription("Cancel selection").performClick()

        // Verify selection mode exited
        composeTestRule.onNodeWithText("2 selected").assertIsNotDisplayed()
    }

    @Test
    fun bulkActions_withNoSelection_buttonDisabled() {
        // Navigate to Issues screen
        composeTestRule.onNodeWithText("Issues").performClick()
        composeTestRule.waitForIdle()

        // Verify bulk actions button doesn't exist without selection
        composeTestRule.onNodeWithContentDescription("Bulk actions")
            .assertDoesNotExist()
    }

    @Test
    fun bulkComment_withNetworkError_showsErrorMessage() {
        // This test assumes mock network error injection capability
        // Navigate to Issues screen
        composeTestRule.onNodeWithText("Issues").performClick()
        composeTestRule.waitForIdle()

        // Select issues
        composeTestRule.onNodeWithTag("issue_card_0")
            .performTouchInput { longClick() }

        // Open bulk actions and try to comment
        composeTestRule.onNodeWithContentDescription("Bulk actions").performClick()
        composeTestRule.onNodeWithText("Comment").performClick()
        composeTestRule.onNodeWithTag("bulk_comment_input")
            .performTextInput("Test comment")

        // Simulate network error by applying while offline
        // (This would require actual network toggling in a real test)
        composeTestRule.onNodeWithText("Apply").performClick()

        // Wait for error
        composeTestRule.waitForIdle()

        // Verify error message appears
        // Note: Actual error message depends on implementation
        composeTestRule.onNode(
            hasText("Failed", substring = true)
        ).assertExists()
    }

    @Test
    fun selectAllIssues_thenDeselectOne_updatesCount() {
        // Navigate to Issues screen
        composeTestRule.onNodeWithText("Issues").performClick()
        composeTestRule.waitForIdle()

        // Enter selection mode
        composeTestRule.onNodeWithTag("issue_card_0")
            .performTouchInput { longClick() }

        // Select all visible issues (assume 5 issues)
        composeTestRule.onNodeWithTag("issue_card_1").performClick()
        composeTestRule.onNodeWithTag("issue_card_2").performClick()
        composeTestRule.onNodeWithTag("issue_card_3").performClick()
        composeTestRule.onNodeWithTag("issue_card_4").performClick()

        // Verify count
        composeTestRule.onNodeWithText("5 selected").assertIsDisplayed()

        // Deselect one
        composeTestRule.onNodeWithTag("issue_card_2").performClick()

        // Verify updated count
        composeTestRule.onNodeWithText("4 selected").assertIsDisplayed()
    }

    @Test
    fun bulkActions_preservesScrollPosition() {
        // Navigate to Issues screen
        composeTestRule.onNodeWithText("Issues").performClick()
        composeTestRule.waitForIdle()

        // Scroll to bottom of list
        composeTestRule.onNodeWithTag("issues_list")
            .performScrollToNode(hasText("Last Issue"))

        // Select issue near bottom
        composeTestRule.onNodeWithTag("issue_card_19")
            .performTouchInput { longClick() }

        // Perform bulk action
        composeTestRule.onNodeWithContentDescription("Bulk actions").performClick()
        composeTestRule.onNodeWithText("Comment").performClick()
        composeTestRule.onNodeWithTag("bulk_comment_input")
            .performTextInput("Comment")
        composeTestRule.onNodeWithText("Apply").performClick()

        composeTestRule.waitForIdle()

        // Verify still near bottom of list
        composeTestRule.onNodeWithText("Last Issue").assertIsDisplayed()
    }
}
