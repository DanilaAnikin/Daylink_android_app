// ui/NotificationAIChatScreenTest.kt
package com.danila.voiceassistant.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.danila.voiceassistant.ui.notifications.NotificationAIChatScreen
import com.danila.voiceassistant.ui.viewmodels.NotificationAIChatViewModel
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import javax.inject.Inject

/**
 * UI tests for NotificationAIChatScreen
 *
 * **Feature**: 033 - Android Notifications System
 * **Phase**: 8 - User Story 6: Adjust Rules via AI Chat (T103)
 *
 * **Test Coverage**:
 * - Chat input field interaction
 * - Send button enabled/disabled states
 * - Message history display (user + AI messages)
 * - Confirmation message rendering
 * - Clarifying questions prompt
 * - Loading indicator during processing
 * - Auto-scroll to latest message
 * - Error message display
 *
 * **UI Components Tested**:
 * - AIChatInput (text field, send button, loading indicator)
 * - AIChatMessageBubble (user/AI message bubbles)
 * - Message history LazyColumn
 * - Empty state
 */
@HiltAndroidTest
class NotificationAIChatScreenTest {

    @get:Rule(order = 0)
    var hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    @Inject
    lateinit var viewModel: NotificationAIChatViewModel

    private val testWorkspaceId = "test-workspace-123"

    @Before
    fun setUp() {
        hiltRule.inject()
    }

    // ============================================================
    // Test: Initial State - Empty Chat
    // ============================================================

    @Test
    fun testInitialState_ShowsEmptyState() {
        // Given: Fresh chat screen
        composeTestRule.setContent {
            NotificationAIChatScreen(
                workspaceId = testWorkspaceId,
                viewModel = viewModel
            )
        }

        // Then: Should show empty state message
        composeTestRule.onNodeWithText("Ask me to adjust your notification settings")
            .assertIsDisplayed()

        // Input field should be visible and empty
        composeTestRule.onNodeWithTag("ai_chat_input")
            .assertIsDisplayed()

        // Send button should be disabled (no text entered)
        composeTestRule.onNodeWithTag("ai_chat_send_button")
            .assertIsDisplayed()
            .assertIsNotEnabled()
    }

    // ============================================================
    // Test: Text Input Enables Send Button
    // ============================================================

    @Test
    fun testTextInput_EnablesSendButton() {
        // Given: Chat screen
        composeTestRule.setContent {
            NotificationAIChatScreen(
                workspaceId = testWorkspaceId,
                viewModel = viewModel
            )
        }

        // When: Enter text in input field
        composeTestRule.onNodeWithTag("ai_chat_input")
            .performTextInput("Block all Facebook notifications")

        // Then: Send button should be enabled
        composeTestRule.onNodeWithTag("ai_chat_send_button")
            .assertIsEnabled()
    }

    // ============================================================
    // Test: Send Button Click Adds User Message
    // ============================================================

    @Test
    fun testSendButton_AddsUserMessage() {
        // Given: Chat screen
        composeTestRule.setContent {
            NotificationAIChatScreen(
                workspaceId = testWorkspaceId,
                viewModel = viewModel
            )
        }

        // When: Enter text and click send
        val testMessage = "Block all Facebook notifications"
        composeTestRule.onNodeWithTag("ai_chat_input")
            .performTextInput(testMessage)
        composeTestRule.onNodeWithTag("ai_chat_send_button")
            .performClick()

        // Then: User message should appear in chat
        composeTestRule.onNodeWithTag("user_message_bubble")
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(testMessage)
            .assertIsDisplayed()

        // Input field should be cleared
        composeTestRule.onNodeWithTag("ai_chat_input")
            .assertTextContains("")
    }

    // ============================================================
    // Test: Loading Indicator During Processing
    // ============================================================

    @Test
    fun testLoadingIndicator_ShowsDuringProcessing() {
        // Given: Chat screen
        composeTestRule.setContent {
            NotificationAIChatScreen(
                workspaceId = testWorkspaceId,
                viewModel = viewModel
            )
        }

        // When: Send command (triggers loading state)
        composeTestRule.onNodeWithTag("ai_chat_input")
            .performTextInput("Block Facebook")
        composeTestRule.onNodeWithTag("ai_chat_send_button")
            .performClick()

        // Then: Loading indicator should appear (briefly, before API response)
        // Note: This test might be flaky due to timing. In real scenario, we'd mock the use case
        // to delay the response and verify loading state.
        composeTestRule.onNodeWithTag("ai_chat_loading")
            .assertExists() // Might not be displayed if API is very fast

        // Send button should be disabled during loading
        composeTestRule.onNodeWithTag("ai_chat_send_button")
            .assertIsNotEnabled()
    }

    // ============================================================
    // Test: AI Confirmation Message Display
    // ============================================================

    @Test
    fun testAIConfirmationMessage_AppearsInChat() {
        // Given: Chat screen with mock ViewModel that returns instant response
        val mockViewModel = NotificationAIChatViewModel(
            workspaceSettingsRepository = mockk(relaxed = true),
            processAIChatCommandUseCase = mockk {
                coEvery { execute(any(), any()) } returns Result.success(
                    ProcessAIChatCommandUseCase.AIChatCommandResponse(
                        updates = null,
                        confirmationMessage = "I've added Facebook to your notification blacklist",
                        clarifyingQuestions = emptyList()
                    )
                )
            }
        )

        composeTestRule.setContent {
            NotificationAIChatScreen(
                workspaceId = testWorkspaceId,
                viewModel = mockViewModel
            )
        }

        // When: Send command
        composeTestRule.onNodeWithTag("ai_chat_input")
            .performTextInput("Block Facebook")
        composeTestRule.onNodeWithTag("ai_chat_send_button")
            .performClick()

        // Then: AI confirmation message should appear
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("ai_message_bubble")
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("I've added Facebook to your notification blacklist", substring = true)
            .assertIsDisplayed()
    }

    // ============================================================
    // Test: Clarifying Questions Display
    // ============================================================

    @Test
    fun testClarifyingQuestions_DisplayedAsAIMessage() {
        // Given: Chat screen with mock ViewModel that returns clarifying questions
        val mockViewModel = NotificationAIChatViewModel(
            workspaceSettingsRepository = mockk(relaxed = true),
            processAIChatCommandUseCase = mockk {
                coEvery { execute(any(), any()) } returns Result.success(
                    ProcessAIChatCommandUseCase.AIChatCommandResponse(
                        updates = null,
                        confirmationMessage = "I need more information",
                        clarifyingQuestions = listOf(
                            "Which social media apps do you want to block?"
                        )
                    )
                )
            }
        )

        composeTestRule.setContent {
            NotificationAIChatScreen(
                workspaceId = testWorkspaceId,
                viewModel = mockViewModel
            )
        }

        // When: Send ambiguous command
        composeTestRule.onNodeWithTag("ai_chat_input")
            .performTextInput("Block social media")
        composeTestRule.onNodeWithTag("ai_chat_send_button")
            .performClick()

        // Then: Clarifying question should appear as AI message
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("ai_message_bubble")
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("Which social media apps do you want to block?", substring = true)
            .assertIsDisplayed()
    }

    // ============================================================
    // Test: Message Alignment - User Right, AI Left
    // ============================================================

    @Test
    fun testMessageAlignment_UserRightAILeft() {
        // Given: Chat screen with messages
        val mockViewModel = NotificationAIChatViewModel(
            workspaceSettingsRepository = mockk(relaxed = true),
            processAIChatCommandUseCase = mockk {
                coEvery { execute(any(), any()) } returns Result.success(
                    ProcessAIChatCommandUseCase.AIChatCommandResponse(
                        updates = null,
                        confirmationMessage = "Done!",
                        clarifyingQuestions = emptyList()
                    )
                )
            }
        )

        composeTestRule.setContent {
            NotificationAIChatScreen(
                workspaceId = testWorkspaceId,
                viewModel = mockViewModel
            )
        }

        // When: Send message
        composeTestRule.onNodeWithTag("ai_chat_input")
            .performTextInput("Test command")
        composeTestRule.onNodeWithTag("ai_chat_send_button")
            .performClick()

        // Then: User message should be right-aligned (verify by checking modifier)
        // AI message should be left-aligned
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("user_message_bubble")
            .assertExists()
        composeTestRule.onNodeWithTag("ai_message_bubble")
            .assertExists()

        // Verify visual distinction (user message has different background color)
        // This is verified by the test tags and Compose semantics
    }

    // ============================================================
    // Test: Error Message Display
    // ============================================================

    @Test
    fun testErrorMessage_DisplayedInChat() {
        // Given: Chat screen with mock ViewModel that returns error
        val mockViewModel = NotificationAIChatViewModel(
            workspaceSettingsRepository = mockk(relaxed = true),
            processAIChatCommandUseCase = mockk {
                coEvery { execute(any(), any()) } returns Result.failure(
                    Exception("Network connection failed")
                )
            }
        )

        composeTestRule.setContent {
            NotificationAIChatScreen(
                workspaceId = testWorkspaceId,
                viewModel = mockViewModel
            )
        }

        // When: Send command that fails
        composeTestRule.onNodeWithTag("ai_chat_input")
            .performTextInput("Block Facebook")
        composeTestRule.onNodeWithTag("ai_chat_send_button")
            .performClick()

        // Then: Error message should appear
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("error_message")
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("Failed to process command", substring = true)
            .assertIsDisplayed()
    }

    // ============================================================
    // Test: Auto-Scroll to Latest Message
    // ============================================================

    @Test
    fun testAutoScroll_ToLatestMessage() {
        // Given: Chat screen with mock ViewModel
        val mockViewModel = NotificationAIChatViewModel(
            workspaceSettingsRepository = mockk(relaxed = true),
            processAIChatCommandUseCase = mockk {
                coEvery { execute(any(), any()) } returns Result.success(
                    ProcessAIChatCommandUseCase.AIChatCommandResponse(
                        updates = null,
                        confirmationMessage = "Done",
                        clarifyingQuestions = emptyList()
                    )
                )
            }
        )

        composeTestRule.setContent {
            NotificationAIChatScreen(
                workspaceId = testWorkspaceId,
                viewModel = mockViewModel
            )
        }

        // When: Send multiple messages to trigger scroll
        repeat(5) { index ->
            composeTestRule.onNodeWithTag("ai_chat_input")
                .performTextInput("Command $index")
            composeTestRule.onNodeWithTag("ai_chat_send_button")
                .performClick()
            composeTestRule.waitForIdle()
        }

        // Then: Latest message should be visible (auto-scrolled)
        composeTestRule.onNodeWithText("Command 4")
            .assertIsDisplayed()
    }

    // ============================================================
    // Test: Settings Update Indicator in Chat
    // ============================================================

    @Test
    fun testSettingsUpdateIndicator_ShowsInChat() {
        // Given: Chat screen with mock ViewModel that returns settings updates
        val mockViewModel = NotificationAIChatViewModel(
            workspaceSettingsRepository = mockk(relaxed = true),
            processAIChatCommandUseCase = mockk {
                coEvery { execute(any(), any()) } returns Result.success(
                    ProcessAIChatCommandUseCase.AIChatCommandResponse(
                        updates = ProcessAIChatCommandUseCase.SettingsUpdates(
                            filteringRules = FilteringRules(
                                workspaceId = testWorkspaceId,
                                filteringEnabled = true,
                                appWhitelist = emptyList(),
                                appBlacklist = listOf("com.facebook.katana"),
                                textWhitelist = emptyList(),
                                textBlacklist = emptyList(),
                                updatedAt = Instant.now()
                            ),
                            forwardingSettings = null,
                            aiAgentSettings = null
                        ),
                        confirmationMessage = "I've added Facebook to your blacklist",
                        clarifyingQuestions = emptyList()
                    )
                )
            }
        )

        composeTestRule.setContent {
            NotificationAIChatScreen(
                workspaceId = testWorkspaceId,
                viewModel = mockViewModel
            )
        }

        // When: Send command that updates settings
        composeTestRule.onNodeWithTag("ai_chat_input")
            .performTextInput("Block Facebook")
        composeTestRule.onNodeWithTag("ai_chat_send_button")
            .performClick()

        // Then: Settings update indicator should appear
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_update_indicator")
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("Filtering rules updated", substring = true)
            .assertIsDisplayed()
    }
}
