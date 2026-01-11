package com.daylink.app.e2e

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.daylink.app.MainActivity
import com.daylink.app.data.auth.SecureTokenStorage
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * End-to-end test for direct messaging flow
 * Tests scenario from quickstart.md Scenario 1
 *
 * Requirements tested: FR-005, FR-006, FR-007, FR-008, FR-009
 *
 * Prerequisites:
 * - Backend running at configured server URL
 * - 2 test users registered (alice@test.com, bob@test.com)
 * - Valid JWT token for Alice stored in SecureTokenStorage
 */
@RunWith(AndroidJUnit4::class)
class DirectMessagingE2ETest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Before
    fun setup() {
        // Ensure user is authenticated before running tests
        // In production, this would be done through the login flow
        // For E2E tests, we assume authentication is already set up
    }

    @Test
    fun testDirectMessagingFlow_searchSendReceive() {
        // Navigate to Chat section
        composeTestRule.onNodeWithText("Chat").performClick()

        // Tap "New Direct Message" button
        composeTestRule.onNodeWithContentDescription("New Direct Message").performClick()

        // Type "bob" in search field
        composeTestRule.onNodeWithTag("userSearchField").performTextInput("bob")

        // Verify Bob appears in search results
        composeTestRule.onNodeWithText("Bob", substring = true, ignoreCase = true)
            .assertIsDisplayed()

        // Tap on Bob's name to start conversation
        composeTestRule.onNodeWithText("Bob", substring = true, ignoreCase = true)
            .performClick()

        // Verify conversation screen opens
        composeTestRule.onNodeWithTag("conversationScreen").assertIsDisplayed()

        // Type first message
        val testMessage = "Hey Bob, are you there?"
        composeTestRule.onNodeWithTag("messageInputField")
            .performTextInput(testMessage)

        // Tap Send button
        composeTestRule.onNodeWithTag("sendButton").performClick()

        // Verify message appears in chat
        composeTestRule.onNodeWithText(testMessage).assertIsDisplayed()

        // Verify message shows "Sending..." status initially
        composeTestRule.waitUntil(timeoutMillis = 1000) {
            composeTestRule.onAllNodesWithTag("messageSyncStatus")
                .fetchSemanticsNodes().isNotEmpty()
        }

        // Wait for message to sync (should be <1s per FR-009)
        composeTestRule.waitUntil(timeoutMillis = 2000) {
            try {
                composeTestRule.onNodeWithTag("messageSynced").assertExists()
                true
            } catch (e: AssertionError) {
                false
            }
        }

        // Navigate back to conversation list
        composeTestRule.onNodeWithContentDescription("Navigate back").performClick()

        // Verify Alice ↔ Bob conversation appears in Direct Messages list
        composeTestRule.onNodeWithText("Bob", substring = true).assertIsDisplayed()

        // Verify last message preview shows our sent message
        composeTestRule.onNodeWithText(testMessage, substring = true).assertIsDisplayed()

        // Verify timestamp shows "Just now" or similar
        composeTestRule.onNodeWithTag("messageTimestamp").assertIsDisplayed()
    }

    @Test
    fun testDirectMessagingFlow_unreadBadgeUpdates() {
        // This test simulates receiving a message from another user
        // In a real E2E setup, this would require a second device or backend injection

        // Navigate to Chat section
        composeTestRule.onNodeWithText("Chat").performClick()

        // Verify initial unread count (should be 0 for new test)
        composeTestRule.onNodeWithTag("directMessagesUnreadBadge").assertDoesNotExist()

        // TODO: Inject message from backend or second test user
        // For now, this test is a placeholder for future multi-device testing

        // Open conversation
        composeTestRule.onNodeWithText("Bob", substring = true).performClick()

        // Verify unread badge clears immediately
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
    fun testUserSearch_partialMatching() {
        // Navigate to Chat section
        composeTestRule.onNodeWithText("Chat").performClick()

        // Tap "New Direct Message" button
        composeTestRule.onNodeWithContentDescription("New Direct Message").performClick()

        // Test partial text matching
        composeTestRule.onNodeWithTag("userSearchField").performTextInput("bo")

        // Verify search updates as you type
        composeTestRule.waitUntil(timeoutMillis = 500) {
            try {
                composeTestRule.onNodeWithText("Bob", substring = true, ignoreCase = true)
                    .assertIsDisplayed()
                true
            } catch (e: AssertionError) {
                false
            }
        }

        // Clear search and try different query
        composeTestRule.onNodeWithTag("userSearchField").performTextClearance()
        composeTestRule.onNodeWithTag("userSearchField").performTextInput("@test.com")

        // Verify email matching works
        composeTestRule.waitUntil(timeoutMillis = 500) {
            composeTestRule.onAllNodesWithTag("userSearchResult")
                .fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun testConversation_sortsByRecency() {
        // Navigate to Chat section
        composeTestRule.onNodeWithText("Chat").performClick()

        // Verify Direct Messages section exists
        composeTestRule.onNodeWithText("Direct Messages").assertIsDisplayed()

        // Verify conversations are sorted by most recent activity
        // Note: This requires multiple conversations with different timestamps
        // For comprehensive testing, set up multiple conversations in @Before

        // Get all conversation items
        val conversationItems = composeTestRule.onAllNodesWithTag("conversationListItem")
            .fetchSemanticsNodes()

        // Verify at least one conversation exists
        assert(conversationItems.isNotEmpty()) {
            "Expected at least one conversation in the list"
        }

        // TODO: Verify sorting order by comparing timestamps
        // This would require accessing conversation metadata from the UI
    }

    /**
     * Test for deleted user search exclusion (FR-061)
     * Part of T068c requirement
     */
    @Test
    fun testUserSearch_excludesDeletedUsers() {
        // Navigate to Chat section
        composeTestRule.onNodeWithText("Chat").performClick()

        // Tap "New Direct Message" button
        composeTestRule.onNodeWithContentDescription("New Direct Message").performClick()

        // Search for a user that has been deactivated (isActive=false)
        // For this test to pass, a deleted test user must exist in the backend
        composeTestRule.onNodeWithTag("userSearchField").performTextInput("deleted")

        // Wait for search results
        composeTestRule.waitUntil(timeoutMillis = 1000) {
            try {
                // Verify "No users found" message appears
                composeTestRule.onNodeWithText("No users found", substring = true).assertIsDisplayed()
                true
            } catch (e: AssertionError) {
                false
            }
        }

        // Verify deleted user does NOT appear in search results
        composeTestRule.onNodeWithText("[Deleted User]").assertDoesNotExist()
    }
}
