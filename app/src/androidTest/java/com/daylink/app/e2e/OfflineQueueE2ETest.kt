package com.daylink.app.e2e

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.daylink.app.MainActivity
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * End-to-end test for offline message queue
 * Tests scenario from quickstart.md Scenario 4
 *
 * Requirements tested: FR-004b, FR-004c, FR-004d, FR-004e
 *
 * Prerequisites:
 * - Backend running
 * - User logged in
 * - Active conversation exists
 */
@RunWith(AndroidJUnit4::class)
class OfflineQueueE2ETest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun testOfflineQueue_messagesQueuedWhenOffline() {
        // Open conversation
        composeTestRule.onNodeWithText("Chat").performClick()
        composeTestRule.onNodeWithText("Bob", substring = true).performClick()

        // Enable Airplane Mode (simulate offline)
        // Note: This requires test device to support airplane mode toggling
        // or network emulation via ADB commands
        enableAirplaneMode()

        // Verify connection status indicator shows red dot
        composeTestRule.waitUntil(timeoutMillis = 2000) {
            try {
                composeTestRule.onNodeWithTag("connectionStatusRed").assertExists()
                true
            } catch (e: AssertionError) {
                false
            }
        }

        // Verify toast notification
        composeTestRule.onNodeWithText("Connection lost", substring = true, ignoreCase = true)
            .assertExists()

        // Send message while offline
        val testMessage = "This is an offline message"
        composeTestRule.onNodeWithTag("messageInputField").performTextInput(testMessage)
        composeTestRule.onNodeWithTag("sendButton").performClick()

        // Verify message appears with "Pending" icon
        composeTestRule.onNodeWithText(testMessage).assertIsDisplayed()
        composeTestRule.onNodeWithTag("messagePending").assertExists()

        // Send multiple offline messages
        composeTestRule.onNodeWithTag("messageInputField").performTextInput("Message 2")
        composeTestRule.onNodeWithTag("sendButton").performClick()
        composeTestRule.onNodeWithTag("messageInputField").performTextInput("Message 3")
        composeTestRule.onNodeWithTag("sendButton").performClick()
        composeTestRule.onNodeWithTag("messageInputField").performTextInput("Message 4")
        composeTestRule.onNodeWithTag("sendButton").performClick()

        // Verify all messages queued locally
        composeTestRule.onNodeWithText("Message 2").assertIsDisplayed()
        composeTestRule.onNodeWithText("Message 3").assertIsDisplayed()
        composeTestRule.onNodeWithText("Message 4").assertIsDisplayed()

        // All should have pending status
        val pendingMessages = composeTestRule.onAllNodesWithTag("messagePending")
            .fetchSemanticsNodes()
        assert(pendingMessages.size >= 4) {
            "Expected at least 4 pending messages, got ${pendingMessages.size}"
        }
    }

    @Test
    fun testOfflineQueue_messagesSyncOnReconnect() {
        // Prerequisite: Messages queued offline in previous test

        // Disable Airplane Mode (restore connectivity)
        disableAirplaneMode()

        // Verify connection status changes to yellow (reconnecting)
        composeTestRule.waitUntil(timeoutMillis = 2000) {
            try {
                composeTestRule.onNodeWithTag("connectionStatusYellow").assertExists()
                true
            } catch (e: AssertionError) {
                false
            }
        }

        // Wait for WebSocket reconnection
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            try {
                composeTestRule.onNodeWithTag("connectionStatusGreen").assertExists()
                true
            } catch (e: AssertionError) {
                false
            }
        }

        // Verify toast notification clears or shows "Connected"
        composeTestRule.onNodeWithText("Connected", substring = true, ignoreCase = true)
            .assertExists()

        // Verify all queued messages sync to backend (within 2-3 seconds)
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            try {
                // All messages should have synced status (checkmark)
                val syncedMessages = composeTestRule.onAllNodesWithTag("messageSynced")
                    .fetchSemanticsNodes()
                syncedMessages.size >= 4
            } catch (e: AssertionError) {
                false
            }
        }

        // Verify pending icons change to checkmarks
        composeTestRule.onNodeWithTag("messagePending").assertDoesNotExist()
    }

    @Test
    fun testOfflineQueue_retryOnFailure() {
        // Open conversation
        composeTestRule.onNodeWithText("Chat").performClick()
        composeTestRule.onNodeWithText("Bob", substring = true).performClick()

        // Simulate backend outage (kill backend container or block traffic)
        simulateBackendOutage()

        // Send message
        val testMessage = "This will fail"
        composeTestRule.onNodeWithTag("messageInputField").performTextInput(testMessage)
        composeTestRule.onNodeWithTag("sendButton").performClick()

        // Wait for retry attempts (3 attempts with exponential backoff)
        // Total wait: 1s + 2s + 4s = 7s + processing time
        composeTestRule.waitUntil(timeoutMillis = 10000) {
            try {
                // Message should show "Failed" status after 3 retries
                composeTestRule.onNodeWithTag("messageFailed").assertExists()
                true
            } catch (e: AssertionError) {
                false
            }
        }

        // Verify retry button appears
        composeTestRule.onNodeWithTag("retryButton").assertExists()

        // Restart backend
        restoreBackend()

        // Tap retry button
        composeTestRule.onNodeWithTag("retryButton").performClick()

        // Verify message re-queued and syncs
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            try {
                composeTestRule.onNodeWithTag("messageSynced").assertExists()
                true
            } catch (e: AssertionError) {
                false
            }
        }
    }

    @Test
    fun testOfflineQueue_connectionStatusIndicator() {
        // Verify connection status states

        // Initially online - green dot
        composeTestRule.onNodeWithTag("connectionStatusGreen").assertExists()

        // Enable airplane mode
        enableAirplaneMode()

        // Should show red dot (disconnected)
        composeTestRule.waitUntil(timeoutMillis = 2000) {
            try {
                composeTestRule.onNodeWithTag("connectionStatusRed").assertExists()
                true
            } catch (e: AssertionError) {
                false
            }
        }

        // Disable airplane mode
        disableAirplaneMode()

        // Should show yellow dot (reconnecting)
        composeTestRule.waitUntil(timeoutMillis = 2000) {
            try {
                composeTestRule.onNodeWithTag("connectionStatusYellow").assertExists()
                true
            } catch (e: AssertionError) {
                false
            }
        }

        // Should eventually show green dot (connected)
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            try {
                composeTestRule.onNodeWithTag("connectionStatusGreen").assertExists()
                true
            } catch (e: AssertionError) {
                false
            }
        }
    }

    // Helper methods for test environment control

    private fun enableAirplaneMode() {
        // Implementation: Use ADB command or network emulation
        // adb shell cmd connectivity airplane-mode enable
        // For instrumented tests, this may require root or special permissions
        // TODO: Implement actual airplane mode toggle
    }

    private fun disableAirplaneMode() {
        // Implementation: Use ADB command or network emulation
        // adb shell cmd connectivity airplane-mode disable
        // TODO: Implement actual airplane mode toggle
    }

    private fun simulateBackendOutage() {
        // Implementation: Kill backend container or block network traffic
        // For E2E testing, this may require test orchestration
        // TODO: Implement backend outage simulation
    }

    private fun restoreBackend() {
        // Implementation: Restart backend container or restore network
        // TODO: Implement backend restore
    }
}
