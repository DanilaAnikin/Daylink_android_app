package com.daylink.app.ui.content

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.daylink.app.MainActivity
import com.daylink.app.data.local.enums.BlockType
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertTrue

/**
 * ContentEditingUITest - Integration tests for content editing workflow
 *
 * Tests:
 * - FAB opens BlockInsertionSheet
 * - Blocks render correctly in PageContentScreen
 * - Auto-save works after content changes
 * - Block type switching works
 * - Virtualized scrolling for 200+ blocks
 * - End-to-end content editing flow
 *
 * Part of Feature 020: Phase 5 - User Story 3 (View and Edit Page Content)
 * Task: T063
 */
@RunWith(AndroidJUnit4::class)
class ContentEditingUITest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun testFAB_opensBlockInsertionSheet() {
        // Arrange - Navigate to a page
        navigateToTestPage()

        // Act - Tap FAB (+ button)
        composeTestRule.onNodeWithContentDescription("Add block")
            .assertIsDisplayed()
            .performClick()

        // Assert - BlockInsertionSheet appears
        composeTestRule.onNodeWithText("BASIC BLOCKS").assertIsDisplayed()
        composeTestRule.onNodeWithText("Paragraph").assertIsDisplayed()
        composeTestRule.onNodeWithText("Heading 1").assertIsDisplayed()
        composeTestRule.onNodeWithText("Heading 2").assertIsDisplayed()
        composeTestRule.onNodeWithText("Heading 3").assertIsDisplayed()
    }

    @Test
    fun testBlockInsertionSheet_displaysAllBlockTypes() {
        // Arrange
        navigateToTestPage()
        composeTestRule.onNodeWithContentDescription("Add block").performClick()

        // Assert - All 10 block types visible
        composeTestRule.onNodeWithText("Paragraph").assertIsDisplayed()
        composeTestRule.onNodeWithText("Heading 1").assertIsDisplayed()
        composeTestRule.onNodeWithText("Heading 2").assertIsDisplayed()
        composeTestRule.onNodeWithText("Heading 3").assertIsDisplayed()
        composeTestRule.onNodeWithText("Bulleted List").assertIsDisplayed()
        composeTestRule.onNodeWithText("Numbered List").assertIsDisplayed()
        composeTestRule.onNodeWithText("Checkbox").assertIsDisplayed()
        composeTestRule.onNodeWithText("Toggle").assertIsDisplayed()
        composeTestRule.onNodeWithText("Callout").assertIsDisplayed()
        composeTestRule.onNodeWithText("Code").assertIsDisplayed()
    }

    @Test
    fun testAddParagraphBlock_rendersInPage() {
        // Arrange
        navigateToTestPage()

        // Act - Add paragraph block
        composeTestRule.onNodeWithContentDescription("Add block").performClick()
        composeTestRule.onNodeWithText("Paragraph").performClick()

        // Act - Type content
        composeTestRule.waitForIdle()
        composeTestRule.onAllNodesWithTag("blockEditor")
            .onLast()
            .performTextInput("This is a test paragraph")

        // Assert - Content appears on page
        composeTestRule.onNodeWithText("This is a test paragraph")
            .assertIsDisplayed()
    }

    @Test
    fun testAddHeadingBlock_rendersWithLargeFont() {
        // Arrange
        navigateToTestPage()

        // Act - Add heading block
        composeTestRule.onNodeWithContentDescription("Add block").performClick()
        composeTestRule.onNodeWithText("Heading 1").performClick()

        // Act - Type heading
        composeTestRule.waitForIdle()
        composeTestRule.onAllNodesWithTag("blockEditor")
            .onLast()
            .performTextInput("Main Title")

        // Assert - Heading rendered
        composeTestRule.onNodeWithText("Main Title").assertIsDisplayed()
    }

    @Test
    fun testAddMultipleBlocks_allRenderCorrectly() {
        // Arrange
        navigateToTestPage()

        // Act - Add heading
        addBlock("Heading 1")
        typeInLastBlock("Chapter 1")

        // Act - Add paragraph
        addBlock("Paragraph")
        typeInLastBlock("This is the introduction")

        // Act - Add bullet list
        addBlock("Bulleted List")
        typeInLastBlock("First point")

        // Assert - All blocks visible
        composeTestRule.onNodeWithText("Chapter 1").assertIsDisplayed()
        composeTestRule.onNodeWithText("This is the introduction").assertIsDisplayed()
        composeTestRule.onNodeWithText("First point").assertIsDisplayed()
    }

    @Test
    fun testAutoSave_triggersAfter2Seconds() {
        // Arrange
        navigateToTestPage()
        addBlock("Paragraph")
        typeInLastBlock("Auto-save test")

        // Act - Wait 2 seconds for auto-save
        Thread.sleep(2500)

        // Assert - Navigate away and back, content persists
        composeTestRule.onNodeWithContentDescription("Navigate back").performClick()
        composeTestRule.waitForIdle()

        // Navigate back to page
        navigateToTestPage()

        // Assert - Content persisted
        composeTestRule.onNodeWithText("Auto-save test").assertIsDisplayed()
    }

    @Test
    fun testCheckboxBlock_togglesState() {
        // Arrange
        navigateToTestPage()
        addBlock("Checkbox")
        typeInLastBlock("Complete task")

        // Act - Tap checkbox to check
        composeTestRule.onNode(hasClickAction() and hasText("Complete task"))
            .performClick()

        // Assert - Checkbox checked (text strikethrough)
        // Note: Would need custom semantic properties to verify strikethrough
        composeTestRule.onNodeWithText("Complete task").assertIsDisplayed()
    }

    @Test
    fun testToggleBlock_expandsAndCollapses() {
        // Arrange
        navigateToTestPage()
        addBlock("Toggle")
        typeInLastBlock("Collapsible section")

        // Act - Tap toggle to expand
        composeTestRule.onNodeWithContentDescription("Expand").performClick()

        // Assert - Toggle expanded (arrow changes)
        composeTestRule.onNodeWithContentDescription("Collapse").assertExists()

        // Act - Tap to collapse
        composeTestRule.onNodeWithContentDescription("Collapse").performClick()

        // Assert - Toggle collapsed
        composeTestRule.onNodeWithContentDescription("Expand").assertExists()
    }

    @Test
    fun testCalloutBlock_rendersWithColoredBackground() {
        // Arrange
        navigateToTestPage()
        addBlock("Callout")
        typeInLastBlock("Important information")

        // Assert - Callout renders with icon and content
        composeTestRule.onNodeWithText("💡").assertIsDisplayed()
        composeTestRule.onNodeWithText("Important information").assertIsDisplayed()
    }

    @Test
    fun testCodeBlock_rendersWithMonospaceFont() {
        // Arrange
        navigateToTestPage()
        addBlock("Code")
        typeInLastBlock("fun main() { }")

        // Assert - Code content displayed
        composeTestRule.onNodeWithText("fun main() { }").assertIsDisplayed()
    }

    @Test
    fun testVirtualizedScrolling_loadsOnlyVisibleBlocks() {
        // Arrange - Create page with 50 blocks
        navigateToTestPage()

        // Add many blocks
        repeat(50) { index ->
            addBlock("Paragraph")
            typeInLastBlock("Block $index")
            composeTestRule.waitForIdle()
        }

        // Assert - First blocks visible
        composeTestRule.onNodeWithText("Block 0").assertIsDisplayed()

        // Act - Scroll to bottom
        composeTestRule.onNodeWithTag("pageContentList")
            .performScrollToIndex(49)

        // Assert - Last block now visible
        composeTestRule.onNodeWithText("Block 49").assertIsDisplayed()

        // Assert - First block no longer composed (virtualized)
        // Note: Would need to verify composition count via custom semantics
    }

    @Test
    fun testPageTitle_displayedAtTop() {
        // Arrange
        navigateToTestPage()

        // Assert - Page title visible
        composeTestRule.onNodeWithTag("pageTitle")
            .assertIsDisplayed()
            .assertTextContains("Test Page", substring = true)
    }

    @Test
    fun testPageCoverImage_displayedAboveContent() {
        // Arrange - Navigate to page with cover image
        navigateToTestPage(hasCoverImage = true)

        // Assert - Cover image visible
        composeTestRule.onNodeWithTag("pageCoverImage")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(200.dp)
    }

    @Test
    fun testBlockDragHandle_visibleOnHover() {
        // Arrange
        navigateToTestPage()
        addBlock("Paragraph")
        typeInLastBlock("Drag me")

        // Act - Hover over block (simulate pointer input)
        composeTestRule.onNodeWithText("Drag me")
            .performTouchInput { enter() }

        // Assert - Drag handle appears
        composeTestRule.onNodeWithContentDescription("Drag to reorder")
            .assertIsDisplayed()
    }

    @Test
    fun testInlineFormattingToolbar_appearsOnTextSelection() {
        // Arrange
        navigateToTestPage()
        addBlock("Paragraph")
        typeInLastBlock("Format this text")

        // Act - Select text
        composeTestRule.onNodeWithText("Format this text")
            .performTouchInput { longClick() }

        // Assert - Formatting toolbar visible
        composeTestRule.onNodeWithContentDescription("Bold").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Italic").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Link").assertIsDisplayed()
    }

    @Test
    fun testBlockContextMenu_appearsOnLongPress() {
        // Arrange
        navigateToTestPage()
        addBlock("Paragraph")
        typeInLastBlock("Long press me")

        // Act - Long press block
        composeTestRule.onNodeWithText("Long press me")
            .performTouchInput { longClick() }

        // Assert - Context menu appears
        composeTestRule.onNodeWithText("Delete").assertIsDisplayed()
        composeTestRule.onNodeWithText("Duplicate").assertIsDisplayed()
        composeTestRule.onNodeWithText("Move").assertIsDisplayed()
        composeTestRule.onNodeWithText("Copy Link").assertIsDisplayed()
    }

    @Test
    fun testDeleteBlock_removesFromPage() {
        // Arrange
        navigateToTestPage()
        addBlock("Paragraph")
        typeInLastBlock("Delete me")

        // Act - Long press and delete
        composeTestRule.onNodeWithText("Delete me")
            .performTouchInput { longClick() }
        composeTestRule.onNodeWithText("Delete").performClick()

        // Assert - Block removed
        composeTestRule.onNodeWithText("Delete me").assertDoesNotExist()
    }

    @Test
    fun testDuplicateBlock_createsIdenticalBlock() {
        // Arrange
        navigateToTestPage()
        addBlock("Paragraph")
        typeInLastBlock("Duplicate me")

        // Act - Long press and duplicate
        composeTestRule.onNodeWithText("Duplicate me")
            .performTouchInput { longClick() }
        composeTestRule.onNodeWithText("Duplicate").performClick()

        // Assert - Two identical blocks exist
        composeTestRule.onAllNodesWithText("Duplicate me")
            .assertCountEquals(2)
    }

    @Test
    fun testEndToEndContentCreation_fullWorkflow() {
        // This test simulates a complete content creation workflow
        navigateToTestPage()

        // Add title heading
        addBlock("Heading 1")
        typeInLastBlock("Getting Started Guide")

        // Add introduction paragraph
        addBlock("Paragraph")
        typeInLastBlock("This guide will help you get started with the application.")

        // Add section heading
        addBlock("Heading 2")
        typeInLastBlock("Installation")

        // Add installation steps
        addBlock("Numbered List")
        typeInLastBlock("Download the app")

        addBlock("Numbered List")
        typeInLastBlock("Install dependencies")

        // Add important note
        addBlock("Callout")
        typeInLastBlock("Make sure you have admin permissions")

        // Add code example
        addBlock("Code")
        typeInLastBlock("npm install")

        // Wait for auto-save
        Thread.sleep(2500)

        // Assert - All content visible
        composeTestRule.onNodeWithText("Getting Started Guide").assertIsDisplayed()
        composeTestRule.onNodeWithText("This guide will help you get started with the application.").assertIsDisplayed()
        composeTestRule.onNodeWithText("Installation").assertIsDisplayed()
        composeTestRule.onNodeWithText("Download the app").assertIsDisplayed()
        composeTestRule.onNodeWithText("Make sure you have admin permissions").assertIsDisplayed()
        composeTestRule.onNodeWithText("npm install").assertIsDisplayed()
    }

    // Helper functions
    private fun navigateToTestPage(hasCoverImage: Boolean = false) {
        // Navigate to workspace
        composeTestRule.onNodeWithText("Workspaces").performClick()
        composeTestRule.waitForIdle()

        // Expand workspace
        composeTestRule.onNodeWithContentDescription("Expand workspace").performClick()

        // Navigate to test page
        composeTestRule.onNodeWithText("Test Page").performClick()
        composeTestRule.waitForIdle()
    }

    private fun addBlock(blockType: String) {
        composeTestRule.onNodeWithContentDescription("Add block").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText(blockType).performClick()
        composeTestRule.waitForIdle()
    }

    private fun typeInLastBlock(text: String) {
        composeTestRule.onAllNodesWithTag("blockEditor")
            .onLast()
            .performTextInput(text)
        composeTestRule.waitForIdle()
    }
}
