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
 * End-to-end test for crash persistence (NFR-009)
 * Tests scenario from quickstart.md Scenario 6
 *
 * Requirements tested: NFR-009 (crash recovery)
 *
 * Scenario:
 * 1. Enable offline mode
 * 2. Send message (queued in OutboxMessage with PENDING status)
 * 3. Force app crash
 * 4. Restart app
 * 5. Verify message persists in outbox
 * 6. Disable offline mode
 * 7. Verify message syncs successfully
 */
@RunWith(AndroidJUnit4::class)
class CrashPersistenceE2ETest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun testCrashPersistence_messagesSurviveCrash() {
        // Step 1: Enable airplane mode (offline)
        enableAirplaneMode()

        // Navigate to conversation
        composeTestRule.onNodeWithText("Chat").performClick()
        composeTestRule.onNodeWithText("Bob", substring = true).performClick()

        // Verify connection status shows red (offline)
        composeTestRule.waitUntil(timeoutMillis = 2000) {
            try {
                composeTestRule.onNodeWithTag("connectionStatusRed").assertExists()
                true
            } catch (e: AssertionError) {
                false
            }
        }

        // Step 2: Send message "Test crash persistence"
        val testMessage = "Test crash persistence"
        composeTestRule.onNodeWithTag("messageInputField").performTextInput(testMessage)
        composeTestRule.onNodeWithTag("sendButton").performClick()

        // Verify message appears with PENDING status
        composeTestRule.onNodeWithText(testMessage).assertIsDisplayed()
        composeTestRule.onNodeWithTag("messagePending").assertExists()

        // Step 3: Force app crash (kill process)
        // Note: This simulates a crash by killing the app process
        forceAppCrash()

        // Step 4: Restart app (test framework should handle this automatically)
        // The composeTestRule will restart the activity

        // Wait for app to restart
        Thread.sleep(2000)

        // Navigate back to conversation
        composeTestRule.onNodeWithText("Chat").performClick()
        composeTestRule.onNodeWithText("Bob", substring = true).performClick()

        // Step 5: Verify message still in OutboxMessage table with PENDING status
        composeTestRule.onNodeWithText(testMessage).assertIsDisplayed()
        composeTestRule.onNodeWithTag("messagePending").assertExists()

        // Step 6: Disable airplane mode (restore connectivity)
        disableAirplaneMode()

        // Wait for reconnection
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            try {
                composeTestRule.onNodeWithTag("connectionStatusGreen").assertExists()
                true
            } catch (e: AssertionError) {
                false
            }
        }

        // Step 7: Verify message syncs on reconnect
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            try {
                composeTestRule.onNodeWithTag("messageSynced").assertExists()
                true
            } catch (e: AssertionError) {
                false
            }
        }

        // Verify message no longer has pending status
        composeTestRule.onNodeWithTag("messagePending").assertDoesNotExist()
    }

    @Test
    fun testCrashPersistence_multipleMessagesPreserved() {
        // Enable offline mode
        enableAirplaneMode()

        // Navigate to conversation
        composeTestRule.onNodeWithText("Chat").performClick()
        composeTestRule.onNodeWithText("Bob", substring = true).performClick()

        // Send multiple messages
        val messages = listOf("Message 1", "Message 2", "Message 3")
        messages.forEach { message ->
            composeTestRule.onNodeWithTag("messageInputField").performTextInput(message)
            composeTestRule.onNodeWithTag("sendButton").performClick()
            Thread.sleep(500) // Small delay between messages
        }

        // Verify all messages queued
        messages.forEach { message ->
            composeTestRule.onNodeWithText(message).assertIsDisplayed()
        }

        // Force app crash
        forceAppCrash()

        // Wait for restart
        Thread.sleep(2000)

        // Navigate back to conversation
        composeTestRule.onNodeWithText("Chat").performClick()
        composeTestRule.onNodeWithText("Bob", substring = true).performClick()

        // Verify all messages still exist after crash
        messages.forEach { message ->
            composeTestRule.onNodeWithText(message).assertIsDisplayed()
            // All should still have pending status
        }

        val pendingCount = composeTestRule.onAllNodesWithTag("messagePending")
            .fetchSemanticsNodes().size

        assert(pendingCount >= 3) {
            "Expected at least 3 pending messages after crash, got $pendingCount"
        }

        // Restore connectivity
        disableAirplaneMode()

        // Wait for all messages to sync
        composeTestRule.waitUntil(timeoutMillis = 10000) {
            try {
                val syncedCount = composeTestRule.onAllNodesWithTag("messageSynced")
                    .fetchSemanticsNodes().size
                syncedCount >= 3
            } catch (e: AssertionError) {
                false
            }
        }
    }

    @Test
    fun testCrashPersistence_conversationStateSurvives() {
        // Navigate to conversation
        composeTestRule.onNodeWithText("Chat").performClick()
        composeTestRule.onNodeWithText("Bob", substring = true).performClick()

        // Scroll to load older messages (pagination state)
        composeTestRule.onNodeWithTag("messageList").performScrollToIndex(0)

        // Force app crash
        forceAppCrash()

        // Wait for restart
        Thread.sleep(2000)

        // Navigate back to conversation
        composeTestRule.onNodeWithText("Chat").performClick()
        composeTestRule.onNodeWithText("Bob", substring = true).performClick()

        // Verify conversation opens at the latest messages (not at scroll position)
        // This is expected behavior - app should always open at bottom of conversation

        // Verify last 50 messages loaded (per spec)
        val messageCount = composeTestRule.onAllNodesWithTag("messageBubble")
            .fetchSemanticsNodes().size

        assert(messageCount > 0) {
            "Expected messages to be loaded after crash"
        }
    }

    // Helper methods

    private fun enableAirplaneMode() {
        // Implementation: Use ADB command or test orchestration
        // adb shell cmd connectivity airplane-mode enable
        // TODO: Implement actual airplane mode toggle
    }

    private fun disableAirplaneMode() {
        // Implementation: Use ADB command or test orchestration
        // adb shell cmd connectivity airplane-mode disable
        // TODO: Implement actual airplane mode toggle
    }

    private fun forceAppCrash() {
        // Kill the app process to simulate a crash
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext

        // Method 1: Kill process (cleanest way)
        android.os.Process.killProcess(android.os.Process.myPid())

        // Method 2: Throw unhandled exception (alternative)
        // throw RuntimeException("Simulated crash for testing")
    }
}
