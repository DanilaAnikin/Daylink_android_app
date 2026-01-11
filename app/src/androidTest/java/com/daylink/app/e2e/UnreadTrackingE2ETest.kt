package com.daylink.app.e2e

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.daylink.app.MainActivity
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * End-to-end test for unread message tracking
 * Tests scenario from quickstart.md Scenario 5
 *
 * Requirements tested: FR-028 to FR-034, FR-037b
 *
 * Prerequisites:
 * - Backend running
 * - User logged in
 * - Multiple conversations exist
 */
@RunWith(AndroidJUnit4::class)
class UnreadTrackingE2ETest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun testUnreadTracking_badgeAppearsOnNewMessage() {
        // This test requires receiving messages from another user
        // In real E2E setup, this would be done via second device or backend injection

        // Navigate to chat list
        composeTestRule.onNodeWithText("Chat").performClick()

        // Verify initial state (no unread badge)
        composeTestRule.onNodeWithTag("chatButtonBadge").assertDoesNotExist()

        // TODO: Inject message from backend for test user (Bob sends message to Alice)
        // For demonstration, assuming message arrives via WebSocket

        // After message arrives, verify unread badge appears
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            try {
                composeTestRule.onNodeWithTag("chatButtonBadge").assertExists()
                true
            } catch (e: AssertionError) {
                false
            }
        }

        // Verify badge shows correct count (e.g., "1")
        composeTestRule.onNodeWithText("1").assertIsDisplayed()

        // Verify conversation list shows unread count
        composeTestRule.onNodeWithText("Bob", substring = true).performScrollTo()
        composeTestRule.onNodeWithTag("conversationUnreadBadge").assertExists()
    }

    @Test
    fun testUnreadTracking_clearsOnConversationOpen() {
        // Prerequisite: Unread messages exist from previous test

        // Navigate to chat list
        composeTestRule.onNodeWithText("Chat").performClick()
        composeTestRule.onNodeWithText("Direct Messages").performClick()

        // Verify unread badge shows on conversation
        composeTestRule.onNodeWithText("Bob", substring = true).assertExists()
        composeTestRule.onNodeWithTag("conversationUnreadBadge").assertExists()

        // Open conversation
        composeTestRule.onNodeWithText("Bob", substring = true).performClick()

        // Verify unread count clears IMMEDIATELY (on conversation open)
        composeTestRule.waitUntil(timeoutMillis = 500) {
            try {
                composeTestRule.onNodeWithTag("conversationUnreadBadge").assertDoesNotExist()
                true
            } catch (e: AssertionError) {
                false
            }
        }

        // Navigate back to chat list
        composeTestRule.onNodeWithContentDescription("Navigate back").performClick()

        // Verify unread badge on Chat button also clears
        composeTestRule.onNodeWithTag("chatButtonBadge").assertDoesNotExist()

        // Verify conversation list unread count is 0
        composeTestRule.onNodeWithText("Bob", substring = true).assertExists()
        composeTestRule.onNodeWithTag("conversationUnreadBadge").assertDoesNotExist()
    }

    @Test
    fun testUnreadTracking_separateCountsForDMsAndWorkspaces() {
        // Navigate to chat
        composeTestRule.onNodeWithText("Chat").performClick()

        // Verify Direct Messages tab shows unread count
        composeTestRule.onNodeWithText("Direct Messages").assertExists()
        // TODO: Check for tab badge showing DM unread count

        // Verify Workspaces tab shows separate unread count
        composeTestRule.onNodeWithText("Workspaces").assertExists()
        // TODO: Check for tab badge showing workspace unread count

        // Total unread on Chat button should be sum of both
        // Verify this by checking badge number matches DM count + workspace count
    }

    @Test
    fun testUnreadTracking_muteConversation() {
        // Navigate to chat list
        composeTestRule.onNodeWithText("Chat").performClick()
        composeTestRule.onNodeWithText("Workspaces").performClick()

        // Long-press on workspace
        composeTestRule.onNodeWithText("Project Team").performTouchInput {
            longClick()
        }

        // Tap "Mute" option
        composeTestRule.onNodeWithText("Mute").performClick()

        // Verify mute icon appears next to workspace name
        composeTestRule.onNodeWithTag("muteIcon").assertExists()

        // TODO: Send message to workspace (via backend injection)
        // Verify NO push notification (muted)

        // Verify unread count still increments despite mute
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            try {
                composeTestRule.onNodeWithTag("conversationUnreadBadge").assertExists()
                true
            } catch (e: AssertionError) {
                false
            }
        }

        // Verify Chat button badge shows unread count
        composeTestRule.onNodeWithTag("chatButtonBadge").assertExists()
    }

    @Test
    fun testUnreadTracking_unmuteConversation() {
        // Prerequisite: Workspace is muted from previous test

        // Navigate to Workspaces tab
        composeTestRule.onNodeWithText("Chat").performClick()
        composeTestRule.onNodeWithText("Workspaces").performClick()

        // Long-press on muted workspace
        composeTestRule.onNodeWithText("Project Team").performTouchInput {
            longClick()
        }

        // Tap "Unmute" option
        composeTestRule.onNodeWithText("Unmute").performClick()

        // Verify mute icon disappears
        composeTestRule.onNodeWithTag("muteIcon").assertDoesNotExist()

        // Open conversation
        composeTestRule.onNodeWithText("Project Team").performClick()

        // Verify unread count clears immediately
        composeTestRule.waitUntil(timeoutMillis = 500) {
            try {
                composeTestRule.onNodeWithTag("conversationUnreadBadge").assertDoesNotExist()
                true
            } catch (e: AssertionError) {
                false
            }
        }
    }

    @Test
    fun testUnreadTracking_workspaceMentionNotification() {
        // Navigate to Workspaces tab
        composeTestRule.onNodeWithText("Chat").performClick()
        composeTestRule.onNodeWithText("Workspaces").performClick()

        // TODO: Inject workspace message with @alice mention (via backend)
        // Expected: Push notification appears

        // Verify unread badge shows on workspace
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            try {
                composeTestRule.onNodeWithTag("conversationUnreadBadge").assertExists()
                true
            } catch (e: AssertionError) {
                false
            }
        }

        // Open workspace
        composeTestRule.onNodeWithText("Project Team").performClick()

        // Verify mentioned message is highlighted
        composeTestRule.onNodeWithTag("mentionHighlight").assertExists()

        // Verify unread count clears
        composeTestRule.waitUntil(timeoutMillis = 500) {
            try {
                composeTestRule.onNodeWithTag("conversationUnreadBadge").assertDoesNotExist()
                true
            } catch (e: AssertionError) {
                false
            }
        }
    }

    @Test
    fun testUnreadTracking_workspaceMessageWithoutMention() {
        // Navigate to Workspaces tab
        composeTestRule.onNodeWithText("Chat").performClick()
        composeTestRule.onNodeWithText("Workspaces").performClick()

        // TODO: Inject workspace message WITHOUT @alice mention (via backend)
        // Expected: NO push notification (per FR-037)

        // However, unread count should still increment
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            try {
                composeTestRule.onNodeWithTag("conversationUnreadBadge").assertExists()
                true
            } catch (e: AssertionError) {
                false
            }
        }

        // Open workspace
        composeTestRule.onNodeWithText("Project Team").performClick()

        // Verify message is visible (no highlight since not mentioned)
        composeTestRule.onNodeWithTag("mentionHighlight").assertDoesNotExist()

        // Verify unread count clears
        composeTestRule.onNodeWithTag("conversationUnreadBadge").assertDoesNotExist()
    }

    @Test
    fun testUnreadTracking_realTimeUpdatesViaWebSocket() {
        // Navigate to chat list (but don't open conversation)
        composeTestRule.onNodeWithText("Chat").performClick()
        composeTestRule.onNodeWithText("Direct Messages").performClick()

        // TODO: Send message via backend (WebSocket event should trigger)

        // Verify unread badge updates in real-time WITHOUT refreshing
        composeTestRule.waitUntil(timeoutMillis = 3000) {
            try {
                composeTestRule.onNodeWithTag("conversationUnreadBadge").assertExists()
                true
            } catch (e: AssertionError) {
                false
            }
        }

        // Verify conversation list updates (last message preview)
        composeTestRule.onNodeWithText("Bob", substring = true).assertExists()

        // Verify timestamp updates to "Just now"
        composeTestRule.onNodeWithText("Just now", substring = true, ignoreCase = true)
            .assertExists()
    }
}
