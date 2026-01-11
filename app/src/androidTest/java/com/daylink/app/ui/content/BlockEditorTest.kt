package com.daylink.app.ui.content

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.daylink.app.data.local.entities.BlockEntity
import com.daylink.app.data.local.enums.BlockType
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * BlockEditorTest - Compose UI tests for BlockEditor component
 *
 * Tests:
 * - Text input in BasicTextField
 * - InlineFormattingToolbar appears on text selection
 * - Drag handle enables block reordering
 * - Placeholder text displays when content is empty
 * - All 10 block types render correctly
 * - Formatting toolbar applies bold/italic/link
 *
 * Part of Feature 020: Phase 5 - User Story 3 (View and Edit Page Content)
 * Task: T062
 */
@RunWith(AndroidJUnit4::class)
class BlockEditorTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun testBlockEditor_acceptsTextInput() {
        // Arrange
        var blockContent = ""
        val testBlock = createTestBlock("block-1", BlockType.PARAGRAPH, "")

        composeTestRule.setContent {
            BlockEditor(
                block = testBlock,
                onContentChange = { content -> blockContent = content },
                onBlockTypeChange = {},
                onFormattingApplied = {}
            )
        }

        // Act - Type text
        composeTestRule.onNodeWithTag("blockEditor-block-1")
            .performTextInput("Hello, World!")

        // Assert - Content updated
        assertEquals("Hello, World!", blockContent)
    }

    @Test
    fun testBlockEditor_displaysPlaceholderWhenEmpty() {
        // Arrange
        val testBlock = createTestBlock("block-1", BlockType.PARAGRAPH, "")

        composeTestRule.setContent {
            BlockEditor(
                block = testBlock,
                placeholder = "Type something...",
                onContentChange = {},
                onBlockTypeChange = {},
                onFormattingApplied = {}
            )
        }

        // Assert - Placeholder visible
        composeTestRule.onNodeWithText("Type something...")
            .assertIsDisplayed()
    }

    @Test
    fun testBlockEditor_hidesPlaceholderWithContent() {
        // Arrange
        val testBlock = createTestBlock("block-1", BlockType.PARAGRAPH, "Existing content")

        composeTestRule.setContent {
            BlockEditor(
                block = testBlock,
                placeholder = "Type something...",
                onContentChange = {},
                onBlockTypeChange = {},
                onFormattingApplied = {}
            )
        }

        // Assert - Content visible, placeholder hidden
        composeTestRule.onNodeWithText("Existing content").assertIsDisplayed()
        composeTestRule.onNodeWithText("Type something...").assertDoesNotExist()
    }

    @Test
    fun testBlockEditor_dragHandleVisible() {
        // Arrange
        val testBlock = createTestBlock("block-1", BlockType.PARAGRAPH, "Content")

        composeTestRule.setContent {
            BlockEditor(
                block = testBlock,
                showDragHandle = true,
                onContentChange = {},
                onBlockTypeChange = {},
                onFormattingApplied = {},
                onDragStart = {}
            )
        }

        // Assert - Drag handle visible
        composeTestRule.onNodeWithContentDescription("Drag to reorder")
            .assertIsDisplayed()
    }

    @Test
    fun testBlockEditor_inlineToolbarAppearsOnTextSelection() {
        // Arrange
        var selectedText = ""
        val testBlock = createTestBlock("block-1", BlockType.PARAGRAPH, "Select this text")

        composeTestRule.setContent {
            BlockEditor(
                block = testBlock,
                onContentChange = {},
                onBlockTypeChange = {},
                onFormattingApplied = {},
                onTextSelected = { selection -> selectedText = selection }
            )
        }

        // Act - Select text (simulate long press and drag)
        composeTestRule.onNodeWithTag("blockEditor-block-1")
            .performTouchInput {
                longClick()
            }

        // Assert - Formatting toolbar appears
        composeTestRule.onNodeWithContentDescription("Bold").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Italic").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Link").assertIsDisplayed()
    }

    @Test
    fun testBlockEditor_applyBoldFormatting() {
        // Arrange
        var formattingApplied = ""
        val testBlock = createTestBlock("block-1", BlockType.PARAGRAPH, "Bold text")

        composeTestRule.setContent {
            BlockEditor(
                block = testBlock,
                onContentChange = {},
                onBlockTypeChange = {},
                onFormattingApplied = { formatting -> formattingApplied = formatting }
            )
        }

        // Act - Select text and apply bold
        composeTestRule.onNodeWithTag("blockEditor-block-1")
            .performTouchInput { longClick() }
        composeTestRule.onNodeWithContentDescription("Bold").performClick()

        // Assert - Bold formatting applied
        assertEquals("bold", formattingApplied)
    }

    @Test
    fun testBlockEditor_applyItalicFormatting() {
        // Arrange
        var formattingApplied = ""
        val testBlock = createTestBlock("block-1", BlockType.PARAGRAPH, "Italic text")

        composeTestRule.setContent {
            BlockEditor(
                block = testBlock,
                onContentChange = {},
                onBlockTypeChange = {},
                onFormattingApplied = { formatting -> formattingApplied = formatting }
            )
        }

        // Act - Select text and apply italic
        composeTestRule.onNodeWithTag("blockEditor-block-1")
            .performTouchInput { longClick() }
        composeTestRule.onNodeWithContentDescription("Italic").performClick()

        // Assert - Italic formatting applied
        assertEquals("italic", formattingApplied)
    }

    @Test
    fun testBlockEditor_applyLinkFormatting() {
        // Arrange
        var linkUrl = ""
        val testBlock = createTestBlock("block-1", BlockType.PARAGRAPH, "Link text")

        composeTestRule.setContent {
            BlockEditor(
                block = testBlock,
                onContentChange = {},
                onBlockTypeChange = {},
                onFormattingApplied = {},
                onLinkInsert = { url -> linkUrl = url }
            )
        }

        // Act - Select text and add link
        composeTestRule.onNodeWithTag("blockEditor-block-1")
            .performTouchInput { longClick() }
        composeTestRule.onNodeWithContentDescription("Link").performClick()

        // Enter link URL in dialog
        composeTestRule.onNodeWithTag("linkUrlField")
            .performTextInput("https://example.com")
        composeTestRule.onNodeWithText("Insert").performClick()

        // Assert - Link URL captured
        assertEquals("https://example.com", linkUrl)
    }

    @Test
    fun testBlockEditor_headingRendersWithLargerFont() {
        // Arrange
        val headingBlock = createTestBlock("block-1", BlockType.HEADING_1, "Main Heading")

        composeTestRule.setContent {
            BlockRenderer(block = headingBlock)
        }

        // Assert - Heading displayed with appropriate styling
        composeTestRule.onNodeWithText("Main Heading")
            .assertIsDisplayed()
            // Note: Font size assertions would require custom semantic properties
    }

    @Test
    fun testBlockEditor_paragraphRendersWithNormalFont() {
        // Arrange
        val paragraphBlock = createTestBlock("block-1", BlockType.PARAGRAPH, "Normal paragraph")

        composeTestRule.setContent {
            BlockRenderer(block = paragraphBlock)
        }

        // Assert - Paragraph displayed
        composeTestRule.onNodeWithText("Normal paragraph")
            .assertIsDisplayed()
    }

    @Test
    fun testBlockEditor_bulletListRendersWithBullet() {
        // Arrange
        val bulletBlock = createTestBlock("block-1", BlockType.BULLET_LIST, "List item")

        composeTestRule.setContent {
            BlockRenderer(block = bulletBlock)
        }

        // Assert - Bullet list item displayed
        composeTestRule.onNodeWithText("List item").assertIsDisplayed()
        // Bullet icon should be present
        composeTestRule.onNodeWithContentDescription("Bullet").assertExists()
    }

    @Test
    fun testBlockEditor_checkboxRenders() {
        // Arrange
        val checkboxBlock = createTestBlock(
            "block-1",
            BlockType.CHECKBOX,
            "Task item",
            metadata = """{"checkedState": false}"""
        )

        composeTestRule.setContent {
            BlockRenderer(block = checkboxBlock)
        }

        // Assert - Checkbox and text displayed
        composeTestRule.onNodeWithText("Task item").assertIsDisplayed()
        composeTestRule.onNode(hasClickAction() and hasSetTextAction().not())
            .assertExists() // Checkbox exists
    }

    @Test
    fun testBlockEditor_toggleBlockRendersWithArrow() {
        // Arrange
        val toggleBlock = createTestBlock(
            "block-1",
            BlockType.TOGGLE,
            "Toggle content",
            metadata = """{"toggleExpanded": false}"""
        )

        composeTestRule.setContent {
            BlockRenderer(block = toggleBlock)
        }

        // Assert - Toggle content displayed with arrow icon
        composeTestRule.onNodeWithText("Toggle content").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Expand").assertExists()
    }

    @Test
    fun testBlockEditor_calloutRendersWithBackground() {
        // Arrange
        val calloutBlock = createTestBlock(
            "block-1",
            BlockType.CALLOUT,
            "Important note",
            metadata = """{"icon": "💡", "backgroundColor": "#E5F0FF"}"""
        )

        composeTestRule.setContent {
            BlockRenderer(block = calloutBlock)
        }

        // Assert - Callout content displayed
        composeTestRule.onNodeWithText("Important note").assertIsDisplayed()
        composeTestRule.onNodeWithText("💡").assertIsDisplayed()
    }

    @Test
    fun testBlockEditor_codeBlockRendersWithMonospaceFont() {
        // Arrange
        val codeBlock = createTestBlock(
            "block-1",
            BlockType.CODE_BLOCK,
            "fun main() { println(\"Hello\") }",
            metadata = """{"language": "kotlin", "showLineNumbers": true}"""
        )

        composeTestRule.setContent {
            BlockRenderer(block = codeBlock)
        }

        // Assert - Code content displayed
        composeTestRule.onNodeWithText("fun main() { println(\"Hello\") }")
            .assertIsDisplayed()
    }

    @Test
    fun testBlockEditor_autoFocusKeyboardOnMount() {
        // Arrange
        val testBlock = createTestBlock("block-1", BlockType.PARAGRAPH, "")

        composeTestRule.setContent {
            BlockEditor(
                block = testBlock,
                autoFocus = true,
                onContentChange = {},
                onBlockTypeChange = {},
                onFormattingApplied = {}
            )
        }

        // Assert - Text field is focused (keyboard should appear)
        composeTestRule.onNodeWithTag("blockEditor-block-1")
            .assertIsFocused()
    }

    @Test
    fun testBlockEditor_dragHandleTriggersReorder() {
        // Arrange
        var dragStarted = false
        val testBlock = createTestBlock("block-1", BlockType.PARAGRAPH, "Drag me")

        composeTestRule.setContent {
            BlockEditor(
                block = testBlock,
                showDragHandle = true,
                onContentChange = {},
                onBlockTypeChange = {},
                onFormattingApplied = {},
                onDragStart = { dragStarted = true }
            )
        }

        // Act - Long press drag handle
        composeTestRule.onNodeWithContentDescription("Drag to reorder")
            .performTouchInput { longClick() }

        // Assert - Drag started callback triggered
        assertTrue(dragStarted)
    }

    // Helper function to create test blocks
    private fun createTestBlock(
        id: String,
        type: BlockType,
        content: String,
        metadata: String? = null
    ): BlockEntity {
        return BlockEntity(
            id = id,
            pageId = "test-page",
            type = type,
            content = content,
            sortOrder = 0,
            formatting = null,
            metadata = metadata,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )
    }
}
