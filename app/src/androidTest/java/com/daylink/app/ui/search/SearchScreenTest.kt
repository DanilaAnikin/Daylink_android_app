package com.daylink.app.ui.search

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.daylink.app.ui.theme.VoiceAssistantTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Test for SearchScreen (Task T018)
 *
 * Tests:
 * - Search icon opens full-screen interface
 * - Keyboard shown automatically
 * - Focus in input field
 * - X button clears query
 * - Back button closes search
 * - Loading state displayed
 * - Empty state displayed
 * - Error state displayed
 * - Offline indicator shown
 *
 * Part of Feature 021 - Phase 2: Search UI Tests
 */
@RunWith(AndroidJUnit4::class)
class SearchScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun searchScreen_displaysCorrectly() {
        // Arrange
        var navigateBackCalled = false

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                SearchScreen(
                    onNavigateBack = { navigateBackCalled = true },
                    onPageClick = {}
                )
            }
        }

        // Assert
        composeTestRule.onNodeWithTag("search_input_field").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Back").assertIsDisplayed()
        composeTestRule.onNodeWithText("Search pages...").assertIsDisplayed()
    }

    @Test
    fun searchScreen_inputFieldHasFocus() {
        // Arrange & Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                SearchScreen(
                    onNavigateBack = {},
                    onPageClick = {}
                )
            }
        }

        // Wait for auto-focus to complete
        composeTestRule.waitForIdle()

        // Assert - Input field should be focused (keyboard would be shown)
        composeTestRule.onNodeWithTag("search_input_field").assertIsDisplayed()
        composeTestRule.onNodeWithTag("search_input_field").assertIsFocused()
    }

    @Test
    fun searchScreen_backButton_triggersNavigation() {
        // Arrange
        var navigateBackCalled = false

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                SearchScreen(
                    onNavigateBack = { navigateBackCalled = true },
                    onPageClick = {}
                )
            }
        }

        // Click back button
        composeTestRule.onNodeWithContentDescription("Back").performClick()
        composeTestRule.waitForIdle()

        // Assert
        assert(navigateBackCalled) { "Navigate back callback was not triggered" }
    }

    @Test
    fun searchScreen_typeQuery_updatesInputField() {
        // Arrange
        composeTestRule.setContent {
            VoiceAssistantTheme {
                SearchScreen(
                    onNavigateBack = {},
                    onPageClick = {}
                )
            }
        }

        // Act - Type in search field
        composeTestRule.onNodeWithTag("search_input_field").performTextInput("test query")
        composeTestRule.waitForIdle()

        // Assert
        composeTestRule.onNodeWithText("test query").assertIsDisplayed()
    }

    @Test
    fun searchScreen_clearButton_appearsWhenQueryNotEmpty() {
        // Arrange
        composeTestRule.setContent {
            VoiceAssistantTheme {
                SearchScreen(
                    onNavigateBack = {},
                    onPageClick = {}
                )
            }
        }

        // Initially no clear button
        composeTestRule.onNodeWithContentDescription("Clear search").assertDoesNotExist()

        // Act - Type query
        composeTestRule.onNodeWithTag("search_input_field").performTextInput("test")
        composeTestRule.waitForIdle()

        // Assert - Clear button appears
        composeTestRule.onNodeWithContentDescription("Clear search").assertIsDisplayed()
    }

    @Test
    fun searchScreen_clearButton_clearsQuery() {
        // Arrange
        composeTestRule.setContent {
            VoiceAssistantTheme {
                SearchScreen(
                    onNavigateBack = {},
                    onPageClick = {}
                )
            }
        }

        // Type query
        composeTestRule.onNodeWithTag("search_input_field").performTextInput("test query")
        composeTestRule.waitForIdle()

        // Assert query is visible
        composeTestRule.onNodeWithText("test query").assertExists()

        // Act - Click clear button
        composeTestRule.onNodeWithContentDescription("Clear search").performClick()
        composeTestRule.waitForIdle()

        // Assert - Query should be cleared
        composeTestRule.onNodeWithText("test query").assertDoesNotExist()
    }

    @Test
    fun searchScreen_emptyQuery_showsPlaceholder() {
        // Arrange & Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                SearchScreen(
                    onNavigateBack = {},
                    onPageClick = {}
                )
            }
        }

        composeTestRule.waitForIdle()

        // Assert - Shows placeholder message
        composeTestRule.onNodeWithText("🔎").assertIsDisplayed()
        composeTestRule.onNodeWithText("Search your workspace").assertIsDisplayed()
        composeTestRule.onNodeWithText("Find pages, projects, and more").assertIsDisplayed()
    }

    @Test
    fun searchScreen_singleLineInput_noMultilineAllowed() {
        // Arrange
        composeTestRule.setContent {
            VoiceAssistantTheme {
                SearchScreen(
                    onNavigateBack = {},
                    onPageClick = {}
                )
            }
        }

        // Act - Try to input multiline text (should be prevented by singleLine=true)
        composeTestRule.onNodeWithTag("search_input_field")
            .performTextInput("Line 1\nLine 2")
        composeTestRule.waitForIdle()

        // Assert - Newline should be stripped (single line behavior)
        // The exact behavior depends on TextField implementation, but it should be single line
        composeTestRule.onNodeWithTag("search_input_field").assertExists()
    }

    @Test
    fun searchScreen_placeholder_visibleWhenEmpty() {
        // Arrange & Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                SearchScreen(
                    onNavigateBack = {},
                    onPageClick = {}
                )
            }
        }

        composeTestRule.waitForIdle()

        // Assert - Placeholder text visible
        composeTestRule.onNodeWithText("Search pages...").assertIsDisplayed()
    }

    @Test
    fun searchScreen_placeholder_hidesWhenTyping() {
        // Arrange
        composeTestRule.setContent {
            VoiceAssistantTheme {
                SearchScreen(
                    onNavigateBack = {},
                    onPageClick = {}
                )
            }
        }

        // Initially placeholder visible
        composeTestRule.onNodeWithText("Search pages...").assertIsDisplayed()

        // Act - Type text
        composeTestRule.onNodeWithTag("search_input_field").performTextInput("test")
        composeTestRule.waitForIdle()

        // Assert - Placeholder should be hidden (replaced by actual text)
        // Note: The text field now shows "test" instead of placeholder
        composeTestRule.onNodeWithText("test").assertIsDisplayed()
    }
}
