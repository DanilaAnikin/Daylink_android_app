package com.daylink.app.e2e

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.daylink.app.MainActivity
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * End-to-end test for @ mention autocomplete
 * Tests scenario from quickstart.md Scenario 3
 *
 * Requirements tested: FR-019 to FR-027
 *
 * Prerequisites:
 * - Backend running
 * - Workspace with 3+ members exists
 * - User logged in as Alice
 */
@RunWith(AndroidJUnit4::class)
class MentionE2ETest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun testMentionAutocomplete_triggersOnAtSymbol() {
        // Open workspace with 3+ members
        composeTestRule.onNodeWithText("Chat").performClick()
        composeTestRule.onNodeWithText("Workspaces").performClick()
        composeTestRule.onNodeWithText("Project Team").performClick()

        // Tap in message input field
        composeTestRule.onNodeWithTag("messageInputField").performClick()

        // Type "@"
        composeTestRule.onNodeWithTag("messageInputField").performTextInput("@")

        // Verify dropdown appears with up to 5 workspace members
        composeTestRule.waitUntil(timeoutMillis = 500) {
            try {
                composeTestRule.onNodeWithTag("mentionAutocomplete").assertIsDisplayed()
                true
            } catch (e: AssertionError) {
                false
            }
        }

        // Verify members shown with avatars
        val memberItems = composeTestRule.onAllNodesWithTag("mentionSuggestion")
            .fetchSemanticsNodes()
        assert(memberItems.size <= 5) {
            "Expected max 5 mention suggestions, got ${memberItems.size}"
        }
    }

    @Test
    fun testMentionAutocomplete_filtersSuggestions() {
        // Open workspace
        composeTestRule.onNodeWithText("Chat").performClick()
        composeTestRule.onNodeWithText("Workspaces").performClick()
        composeTestRule.onNodeWithText("Project Team").performClick()

        // Type "@b"
        composeTestRule.onNodeWithTag("messageInputField").performTextInput("@b")

        // Verify dropdown filters to show only Bob
        composeTestRule.waitUntil(timeoutMillis = 500) {
            try {
                composeTestRule.onNodeWithText("Bob", substring = true, ignoreCase = true)
                    .assertIsDisplayed()
                true
            } catch (e: AssertionError) {
                false
            }
        }

        // Continue typing: "@bo"
        composeTestRule.onNodeWithTag("messageInputField").performTextInput("o")

        // Verify Bob still shown
        composeTestRule.onNodeWithText("Bob", substring = true).assertIsDisplayed()
    }

    @Test
    fun testMentionAutocomplete_selectMention() {
        // Open workspace
        composeTestRule.onNodeWithText("Chat").performClick()
        composeTestRule.onNodeWithText("Workspaces").performClick()
        composeTestRule.onNodeWithText("Project Team").performClick()

        // Type "@b"
        composeTestRule.onNodeWithTag("messageInputField").performTextInput("@b")

        // Wait for dropdown
        composeTestRule.waitUntil(timeoutMillis = 500) {
            composeTestRule.onAllNodesWithTag("mentionSuggestion")
                .fetchSemanticsNodes().isNotEmpty()
        }

        // Tap Bob's name in dropdown
        composeTestRule.onNodeWithText("Bob", substring = true, ignoreCase = true)
            .performClick()

        // Verify "@Bob" inserted into message text
        composeTestRule.onNodeWithTag("messageInputField")
            .assertTextContains("@Bob")

        // Verify dropdown closes
        composeTestRule.onNodeWithTag("mentionAutocomplete").assertDoesNotExist()
    }

    @Test
    fun testMentionAutocomplete_sendMessageWithMention() {
        // Open workspace
        composeTestRule.onNodeWithText("Chat").performClick()
        composeTestRule.onNodeWithText("Workspaces").performClick()
        composeTestRule.onNodeWithText("Project Team").performClick()

        // Complete message with mention
        composeTestRule.onNodeWithTag("messageInputField").performTextInput("@b")
        composeTestRule.waitUntil(timeoutMillis = 500) {
            composeTestRule.onAllNodesWithTag("mentionSuggestion")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("Bob", substring = true, ignoreCase = true)
            .performClick()

        // Add rest of message
        composeTestRule.onNodeWithTag("messageInputField")
            .performTextInput(" can you review this?")

        // Send message
        composeTestRule.onNodeWithTag("sendButton").performClick()

        // Verify message sent successfully
        composeTestRule.waitUntil(timeoutMillis = 2000) {
            try {
                composeTestRule.onNodeWithText("@Bob can you review this?").assertIsDisplayed()
                true
            } catch (e: AssertionError) {
                false
            }
        }

        // Verify "@Bob" appears in blue color (formatted mention)
        composeTestRule.onNodeWithTag("mentionHighlight").assertExists()
    }

    @Test
    fun testMentionAutocomplete_emailDisambiguation() {
        // This test requires two users with same first name
        // For example: John Smith (john.smith@company.com) and John Doe (john.doe@company.com)

        // Open workspace
        composeTestRule.onNodeWithText("Chat").performClick()
        composeTestRule.onNodeWithText("Workspaces").performClick()
        composeTestRule.onNodeWithText("Project Team").performClick()

        // Type "@j"
        composeTestRule.onNodeWithTag("messageInputField").performTextInput("@j")

        // Wait for dropdown
        composeTestRule.waitUntil(timeoutMillis = 500) {
            composeTestRule.onAllNodesWithTag("mentionSuggestion")
                .fetchSemanticsNodes().isNotEmpty()
        }

        // Verify both Johns appear with email addresses for disambiguation
        // TODO: This test requires specific test data setup
        // Expected format: "John Smith - john.smith@company.com"
    }

    @Test
    fun testMentionAutocomplete_selfMentionAllowed() {
        // Open workspace
        composeTestRule.onNodeWithText("Chat").performClick()
        composeTestRule.onNodeWithText("Workspaces").performClick()
        composeTestRule.onNodeWithText("Project Team").performClick()

        // Type "@alice" (self-mention)
        composeTestRule.onNodeWithTag("messageInputField").performTextInput("@alice")
        composeTestRule.waitUntil(timeoutMillis = 500) {
            composeTestRule.onAllNodesWithTag("mentionSuggestion")
                .fetchSemanticsNodes().isNotEmpty()
        }

        // Select self
        composeTestRule.onNodeWithText("Alice", substring = true, ignoreCase = true)
            .performClick()

        // Add rest of message
        composeTestRule.onNodeWithTag("messageInputField")
            .performTextInput(" reminder for later")

        // Send message
        composeTestRule.onNodeWithTag("sendButton").performClick()

        // Verify message sent successfully
        composeTestRule.waitUntil(timeoutMillis = 2000) {
            try {
                composeTestRule.onNodeWithText("@alice reminder for later").assertIsDisplayed()
                true
            } catch (e: AssertionError) {
                false
            }
        }

        // Verify NO push notification to self (would require backend check)
        // This is tested separately in backend notification logic
    }

    @Test
    fun testMentionAutocomplete_notInDirectMessages() {
        // Open direct message conversation
        composeTestRule.onNodeWithText("Chat").performClick()
        composeTestRule.onNodeWithText("Direct Messages").performClick()
        composeTestRule.onNodeWithText("Bob", substring = true).performClick()

        // Type "@" in direct message
        composeTestRule.onNodeWithTag("messageInputField").performTextInput("@")

        // Verify autocomplete does NOT appear (mentions only in workspaces)
        composeTestRule.waitUntil(timeoutMillis = 500) {
            try {
                composeTestRule.onNodeWithTag("mentionAutocomplete").assertDoesNotExist()
                true
            } catch (e: AssertionError) {
                false
            }
        }
    }
}
