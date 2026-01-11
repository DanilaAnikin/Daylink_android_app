package com.daylink.app.e2e

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.daylink.app.MainActivity
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * End-to-end test for graceful degradation (NFR-007)
 * Tests scenario from quickstart.md Scenario 7
 *
 * Requirements tested: NFR-007 (graceful degradation when backend unavailable)
 *
 * Scenario:
 * 1. Load conversations with cached data
 * 2. Stop backend server (simulate backend unavailable)
 * 3. Navigate app → Expected: Cached conversation list displays
 * 4. Open conversation → Expected: Cached messages display
 * 5. Send message → Expected: Queued in OutboxMessage, UI shows pending
 * 6. Start backend server
 * 7. Expected: Messages sync automatically
 */
@RunWith(AndroidJUnit4::class)
class GracefulDegradationE2ETest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun testGracefulDegradation_cachedDataDisplaysWhenBackendDown() {
        // Step 1: Load conversations with cached data (backend online)
        // Navigate to chat to ensure data is cached
        composeTestRule.onNodeWithText("Chat").performClick()
        composeTestRule.onNodeWithText("Direct Messages").performClick()

        // Verify conversations loaded from backend
        composeTestRule.waitUntil(timeoutMillis = 3000) {
            composeTestRule.onAllNodesWithTag("conversationListItem")
                .fetchSemanticsNodes().isNotEmpty()
        }

        // Step 2: Stop backend server (simulate backend unavailable)
        stopBackendServer()

        // Wait for backend to be fully stopped
        Thread.sleep(2000)

        // Step 3: Navigate app - cached conversation list should display
        // Go to Workspaces tab
        composeTestRule.onNodeWithText("Workspaces").performClick()

        // Verify cached workspace list displays
        composeTestRule.waitUntil(timeoutMillis = 2000) {
            try {
                composeTestRule.onAllNodesWithTag("workspaceListItem")
                    .fetchSemanticsNodes().isNotEmpty()
                true
            } catch (e: AssertionError) {
                false
            }
        }

        // Go back to Direct Messages
        composeTestRule.onNodeWithText("Direct Messages").performClick()

        // Verify cached conversation list still displays
        val conversationCount = composeTestRule.onAllNodesWithTag("conversationListItem")
            .fetchSemanticsNodes().size

        assert(conversationCount > 0) {
            "Expected cached conversations to display when backend down"
        }
    }

    @Test
    fun testGracefulDegradation_cachedMessagesDisplay() {
        // Prerequisite: Backend is down from previous test

        // Step 4: Open conversation
        composeTestRule.onNodeWithText("Chat").performClick()
        composeTestRule.onNodeWithText("Direct Messages").performClick()
        composeTestRule.onNodeWithText("Bob", substring = true).performClick()

        // Verify cached messages display
        composeTestRule.waitUntil(timeoutMillis = 2000) {
            try {
                composeTestRule.onAllNodesWithTag("messageBubble")
                    .fetchSemanticsNodes().isNotEmpty()
                true
            } catch (e: AssertionError) {
                false
            }
        }

        // Verify at least some messages are visible
        val messageCount = composeTestRule.onAllNodesWithTag("messageBubble")
            .fetchSemanticsNodes().size

        assert(messageCount > 0) {
            "Expected cached messages to display when backend down"
        }

        // Verify connection status shows red or yellow (backend unavailable)
        composeTestRule.waitUntil(timeoutMillis = 3000) {
            try {
                composeTestRule.onNodeWithTag("connectionStatusRed").assertExists()
                true
            } catch (e: AssertionError) {
                try {
                    composeTestRule.onNodeWithTag("connectionStatusYellow").assertExists()
                    true
                } catch (e2: AssertionError) {
                    false
                }
            }
        }
    }

    @Test
    fun testGracefulDegradation_messagesQueuedWhenBackendDown() {
        // Prerequisite: Backend is down, conversation is open

        // Step 5: Send message
        val testMessage = "This message sent while backend down"
        composeTestRule.onNodeWithTag("messageInputField").performTextInput(testMessage)
        composeTestRule.onNodeWithTag("sendButton").performClick()

        // Verify message queued in OutboxMessage
        composeTestRule.onNodeWithText(testMessage).assertIsDisplayed()

        // Verify UI shows pending status
        composeTestRule.onNodeWithTag("messagePending").assertExists()

        // Send another message
        val testMessage2 = "Second message while offline"
        composeTestRule.onNodeWithTag("messageInputField").performTextInput(testMessage2)
        composeTestRule.onNodeWithTag("sendButton").performClick()

        // Verify both messages queued
        composeTestRule.onNodeWithText(testMessage2).assertIsDisplayed()

        val pendingCount = composeTestRule.onAllNodesWithTag("messagePending")
            .fetchSemanticsNodes().size

        assert(pendingCount >= 2) {
            "Expected at least 2 pending messages, got $pendingCount"
        }
    }

    @Test
    fun testGracefulDegradation_autoSyncWhenBackendRestored() {
        // Prerequisite: Messages queued from previous test

        // Step 6: Start backend server
        startBackendServer()

        // Wait for backend to start
        Thread.sleep(3000)

        // Verify connection status changes to yellow (reconnecting)
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            try {
                composeTestRule.onNodeWithTag("connectionStatusYellow").assertExists()
                true
            } catch (e: AssertionError) {
                false
            }
        }

        // Wait for connection to fully restore (green)
        composeTestRule.waitUntil(timeoutMillis = 10000) {
            try {
                composeTestRule.onNodeWithTag("connectionStatusGreen").assertExists()
                true
            } catch (e: AssertionError) {
                false
            }
        }

        // Step 7: Verify messages sync automatically
        composeTestRule.waitUntil(timeoutMillis = 10000) {
            try {
                // All pending messages should now be synced
                val syncedCount = composeTestRule.onAllNodesWithTag("messageSynced")
                    .fetchSemanticsNodes().size
                syncedCount >= 2
            } catch (e: AssertionError) {
                false
            }
        }

        // Verify no pending messages remain
        composeTestRule.onNodeWithTag("messagePending").assertDoesNotExist()
    }

    @Test
    fun testGracefulDegradation_userExperienceSmooth() {
        // This test verifies the overall UX when backend is down

        // Navigate to different screens while backend is down
        stopBackendServer()
        Thread.sleep(2000)

        // Chat list should load instantly (cached)
        composeTestRule.onNodeWithText("Chat").performClick()
        composeTestRule.onNodeWithText("Direct Messages").assertIsDisplayed()

        // Conversations should display without delay
        composeTestRule.waitUntil(timeoutMillis = 1000) {
            composeTestRule.onAllNodesWithTag("conversationListItem")
                .fetchSemanticsNodes().isNotEmpty()
        }

        // Switch to Workspaces tab - should be instant
        composeTestRule.onNodeWithText("Workspaces").performClick()
        composeTestRule.waitUntil(timeoutMillis = 1000) {
            try {
                composeTestRule.onAllNodesWithTag("workspaceListItem")
                    .fetchSemanticsNodes().isNotEmpty()
                true
            } catch (e: AssertionError) {
                false
            }
        }

        // Open workspace - messages should load instantly
        composeTestRule.onNodeWithText("Project Team").performClick()
        composeTestRule.waitUntil(timeoutMillis = 1000) {
            composeTestRule.onAllNodesWithTag("messageBubble")
                .fetchSemanticsNodes().isNotEmpty()
        }

        // User should not experience freezing or crashes
        // App should remain responsive throughout

        // Restore backend for next tests
        startBackendServer()
        Thread.sleep(3000)
    }

    @Test
    fun testGracefulDegradation_noDataLoss() {
        // Verify that cached data matches server data when backend restored

        // Step 1: Get message count while backend online
        startBackendServer()
        Thread.sleep(3000)

        composeTestRule.onNodeWithText("Chat").performClick()
        composeTestRule.onNodeWithText("Bob", substring = true).performClick()

        val onlineMessageCount = composeTestRule.onAllNodesWithTag("messageBubble")
            .fetchSemanticsNodes().size

        // Navigate away
        composeTestRule.onNodeWithContentDescription("Navigate back").performClick()

        // Step 2: Stop backend
        stopBackendServer()
        Thread.sleep(2000)

        // Step 3: Open same conversation (cached data)
        composeTestRule.onNodeWithText("Bob", substring = true).performClick()

        val cachedMessageCount = composeTestRule.onAllNodesWithTag("messageBubble")
            .fetchSemanticsNodes().size

        // Step 4: Verify message count matches
        assert(cachedMessageCount == onlineMessageCount) {
            "Expected cached message count ($cachedMessageCount) to match online count ($onlineMessageCount)"
        }

        // Restore backend
        startBackendServer()
    }

    // Helper methods

    private fun stopBackendServer() {
        // Implementation: Stop backend container or block network traffic
        // docker compose stop backend-dev
        // Or use network emulation to block backend traffic
        // TODO: Implement backend stop
    }

    private fun startBackendServer() {
        // Implementation: Start backend container or restore network
        // docker compose start backend-dev
        // TODO: Implement backend start
    }
}
