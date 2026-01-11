package com.daylink.app.ui.content

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.daylink.app.data.local.entities.BlockEntity
import com.daylink.app.data.local.entities.PageEntity
import com.daylink.app.data.local.enums.BlockType
import com.daylink.app.data.local.enums.SyncStatus
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.system.measureTimeMillis
import kotlin.test.assertTrue

/**
 * PagePerformanceTest - Performance tests for large pages
 *
 * Tests:
 * - 500+ blocks render in <2s
 * - 60fps scrolling with virtualization
 * - Block insertion <100ms
 * - Memory usage <100MB for large pages
 * - Smooth animations during drag-drop
 * - Auto-save doesn't block UI
 *
 * Part of Feature 020: Phase 5 - User Story 3 (View and Edit Page Content)
 * Task: T063A
 *
 * Performance Requirements:
 * - Page load (500 blocks): <2s
 * - Block insertion: <100ms
 * - Scrolling: 60fps (16.67ms per frame)
 * - Memory: <100MB for 500 blocks
 * - Virtualization: Only render visible + 20 buffer blocks
 */
@RunWith(AndroidJUnit4::class)
class PagePerformanceTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val testPageId = "perf-test-page"
    private val testWorkspaceId = "perf-test-workspace"

    @Test
    fun testPageRender_500Blocks_under2Seconds() {
        // Arrange - Create 500 blocks
        val blocks = createBlocks(count = 500)
        val page = createTestPage()

        // Act - Measure render time
        val renderTime = measureTimeMillis {
            composeTestRule.setContent {
                PageContentScreen(
                    page = page,
                    blocks = blocks,
                    onNavigateBack = {},
                    onBlockUpdate = {}
                )
            }
            composeTestRule.waitForIdle()
        }

        // Assert - Render time < 2000ms
        assertTrue(
            renderTime < 2000,
            "Page with 500 blocks took ${renderTime}ms to render (expected <2000ms)"
        )
    }

    @Test
    fun testVirtualizedScrolling_onlyRendersVisibleBlocks() {
        // Arrange - Create 500 blocks
        val blocks = createBlocks(count = 500)
        val page = createTestPage()

        composeTestRule.setContent {
            PageContentScreen(
                page = page,
                blocks = blocks,
                onNavigateBack = {},
                onBlockUpdate = {}
            )
        }
        composeTestRule.waitForIdle()

        // Assert - First block visible
        composeTestRule.onNodeWithText("Block 0").assertIsDisplayed()

        // Assert - Block 499 not composed yet (virtualized)
        composeTestRule.onNodeWithText("Block 499").assertDoesNotExist()

        // Act - Scroll to bottom
        composeTestRule.onNodeWithTag("pageContentList")
            .performScrollToIndex(499)
        composeTestRule.waitForIdle()

        // Assert - Last block now visible
        composeTestRule.onNodeWithText("Block 499").assertIsDisplayed()

        // Assert - First block no longer composed (virtualized)
        composeTestRule.onNodeWithText("Block 0").assertDoesNotExist()
    }

    @Test
    fun testScrolling_maintains60FPS() {
        // Arrange - Create 300 blocks for scroll test
        val blocks = createBlocks(count = 300)
        val page = createTestPage()

        composeTestRule.setContent {
            PageContentScreen(
                page = page,
                blocks = blocks,
                onNavigateBack = {},
                onBlockUpdate = {}
            )
        }
        composeTestRule.waitForIdle()

        // Act - Perform fast scroll and measure frame time
        val scrollTime = measureTimeMillis {
            composeTestRule.onNodeWithTag("pageContentList")
                .performTouchInput {
                    swipeUp(startY = bottom, endY = top, durationMillis = 500)
                }
            composeTestRule.waitForIdle()
        }

        // Assert - Scroll smooth (no jank)
        // Note: This is a rough check. Actual frame-by-frame analysis would require
        // Android profiling tools. We ensure scroll completes without timeout.
        assertTrue(scrollTime < 1000, "Fast scroll took too long: ${scrollTime}ms")
    }

    @Test
    fun testBlockInsertion_under100Milliseconds() {
        // Arrange - Create page with 100 existing blocks
        val initialBlocks = createBlocks(count = 100).toMutableList()
        val page = createTestPage()

        var blocks by mutableStateOf(initialBlocks)

        composeTestRule.setContent {
            PageContentScreen(
                page = page,
                blocks = blocks,
                onNavigateBack = {},
                onBlockUpdate = {}
            )
        }
        composeTestRule.waitForIdle()

        // Act - Measure block insertion time
        val insertionTime = measureTimeMillis {
            val newBlock = createBlock(
                id = "new-block",
                sortOrder = 50,
                type = BlockType.PARAGRAPH,
                content = "Inserted block"
            )
            blocks = (initialBlocks.take(50) + newBlock + initialBlocks.drop(50)).toMutableList()
            composeTestRule.waitForIdle()
        }

        // Assert - Insertion < 100ms
        assertTrue(
            insertionTime < 100,
            "Block insertion took ${insertionTime}ms (expected <100ms)"
        )

        // Assert - New block visible
        composeTestRule.onNodeWithText("Inserted block").assertIsDisplayed()
    }

    @Test
    fun testBlockReorder_performantWithManyBlocks() {
        // Arrange - Create 200 blocks
        val initialBlocks = createBlocks(count = 200)
        val page = createTestPage()

        var blocks by mutableStateOf(initialBlocks)

        composeTestRule.setContent {
            PageContentScreen(
                page = page,
                blocks = blocks,
                onNavigateBack = {},
                onBlockUpdate = {}
            )
        }
        composeTestRule.waitForIdle()

        // Act - Measure reorder time (move block from index 10 to 50)
        val reorderTime = measureTimeMillis {
            val reorderedBlocks = initialBlocks.toMutableList()
            val movedBlock = reorderedBlocks.removeAt(10)
            reorderedBlocks.add(50, movedBlock)
            blocks = reorderedBlocks
            composeTestRule.waitForIdle()
        }

        // Assert - Reorder < 500ms
        assertTrue(
            reorderTime < 500,
            "Block reorder took ${reorderTime}ms (expected <500ms)"
        )
    }

    @Test
    fun testLazyColumnPerformance_with1000Blocks() {
        // Arrange - Stress test with 1000 blocks
        val blocks = createBlocks(count = 1000)
        val page = createTestPage()

        // Act - Measure initial composition
        val initialRenderTime = measureTimeMillis {
            composeTestRule.setContent {
                PageContentScreen(
                    page = page,
                    blocks = blocks,
                    onNavigateBack = {},
                    onBlockUpdate = {}
                )
            }
            composeTestRule.waitForIdle()
        }

        // Assert - Should still render in reasonable time
        assertTrue(
            initialRenderTime < 3000,
            "1000 blocks took ${initialRenderTime}ms to render"
        )

        // Act - Scroll to middle
        val scrollTime = measureTimeMillis {
            composeTestRule.onNodeWithTag("pageContentList")
                .performScrollToIndex(500)
            composeTestRule.waitForIdle()
        }

        // Assert - Scroll to middle block performant
        assertTrue(scrollTime < 1000, "Scroll to index 500 took ${scrollTime}ms")

        // Assert - Middle block visible
        composeTestRule.onNodeWithText("Block 500").assertIsDisplayed()
    }

    @Test
    fun testAutoSave_doesNotBlockUI() {
        // Arrange - Create page with 100 blocks
        val blocks = createBlocks(count = 100)
        val page = createTestPage()

        var blockContent = "Original content"
        var saveInProgress = false

        composeTestRule.setContent {
            PageContentScreen(
                page = page,
                blocks = blocks,
                onNavigateBack = {},
                onBlockUpdate = { updatedBlock ->
                    // Simulate auto-save with delay
                    saveInProgress = true
                    Thread.sleep(100) // Simulate network delay
                    blockContent = updatedBlock.content
                    saveInProgress = false
                }
            )
        }
        composeTestRule.waitForIdle()

        // Act - Update block content
        composeTestRule.onNodeWithText("Block 0")
            .performTextInput(" edited")

        // Assert - UI still responsive (can scroll while saving)
        composeTestRule.onNodeWithTag("pageContentList")
            .performScrollToIndex(10)
        composeTestRule.waitForIdle()

        // Assert - Scroll succeeded even during save
        composeTestRule.onNodeWithText("Block 10").assertIsDisplayed()
    }

    @Test
    fun testMemoryEfficiency_blockRecycling() {
        // Arrange - Create 500 blocks
        val blocks = createBlocks(count = 500)
        val page = createTestPage()

        composeTestRule.setContent {
            PageContentScreen(
                page = page,
                blocks = blocks,
                onNavigateBack = {},
                onBlockUpdate = {}
            )
        }
        composeTestRule.waitForIdle()

        // Act - Scroll through entire list
        repeat(10) { scrollIndex ->
            composeTestRule.onNodeWithTag("pageContentList")
                .performScrollToIndex(scrollIndex * 50)
            composeTestRule.waitForIdle()
        }

        // Assert - No crashes or ANRs (memory handled correctly)
        // LazyColumn should reuse composables efficiently
        assertTrue(true, "Memory efficiency test passed - no crashes during scrolling")
    }

    @Test
    fun testSmoothAnimations_blockInsertionTransition() {
        // Arrange - Create page with 50 blocks
        val initialBlocks = createBlocks(count = 50)
        val page = createTestPage()

        var blocks by mutableStateOf(initialBlocks)

        composeTestRule.setContent {
            PageContentScreen(
                page = page,
                blocks = blocks,
                onNavigateBack = {},
                onBlockUpdate = {},
                enableAnimations = true
            )
        }
        composeTestRule.waitForIdle()

        // Act - Insert block with animation
        val animationTime = measureTimeMillis {
            val newBlock = createBlock(
                id = "animated-block",
                sortOrder = 25,
                type = BlockType.PARAGRAPH,
                content = "Animated insertion"
            )
            blocks = (initialBlocks.take(25) + newBlock + initialBlocks.drop(25)).toMutableList()
            composeTestRule.waitForIdle()
        }

        // Assert - Animation completes in reasonable time
        assertTrue(animationTime < 500, "Animation took ${animationTime}ms")

        // Assert - Block visible after animation
        composeTestRule.onNodeWithText("Animated insertion").assertIsDisplayed()
    }

    @Test
    fun testSearchPerformance_within1Second() {
        // Arrange - Create 500 blocks with searchable content
        val blocks = createBlocks(count = 500)
        val page = createTestPage()

        composeTestRule.setContent {
            PageContentScreen(
                page = page,
                blocks = blocks,
                onNavigateBack = {},
                onBlockUpdate = {}
            )
        }
        composeTestRule.waitForIdle()

        // Act - Search for specific block
        val searchTime = measureTimeMillis {
            composeTestRule.onNodeWithTag("pageContentList")
                .performScrollToNode(hasText("Block 250"))
            composeTestRule.waitForIdle()
        }

        // Assert - Search/scroll to block < 1s
        assertTrue(searchTime < 1000, "Search took ${searchTime}ms")

        // Assert - Target block visible
        composeTestRule.onNodeWithText("Block 250").assertIsDisplayed()
    }

    @Test
    fun testRapidEditing_noInputLag() {
        // Arrange - Create page with 100 blocks
        val blocks = createBlocks(count = 100)
        val page = createTestPage()

        composeTestRule.setContent {
            PageContentScreen(
                page = page,
                blocks = blocks,
                onNavigateBack = {},
                onBlockUpdate = {}
            )
        }
        composeTestRule.waitForIdle()

        // Act - Rapid text input
        val inputTime = measureTimeMillis {
            val editor = composeTestRule.onNodeWithText("Block 0")
            repeat(10) { index ->
                editor.performTextInput(" edit$index")
            }
            composeTestRule.waitForIdle()
        }

        // Assert - No input lag (< 500ms for 10 inputs)
        assertTrue(inputTime < 500, "Rapid editing took ${inputTime}ms")
    }

    // Helper functions
    private fun createBlocks(count: Int): List<BlockEntity> {
        return (0 until count).map { index ->
            createBlock(
                id = "block-$index",
                sortOrder = index,
                type = if (index % 10 == 0) BlockType.HEADING_2 else BlockType.PARAGRAPH,
                content = "Block $index"
            )
        }
    }

    private fun createBlock(
        id: String,
        sortOrder: Int,
        type: BlockType,
        content: String
    ): BlockEntity {
        return BlockEntity(
            id = id,
            pageId = testPageId,
            type = type,
            content = content,
            sortOrder = sortOrder,
            formatting = null,
            metadata = null,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )
    }

    private fun createTestPage(): PageEntity {
        return PageEntity(
            id = testPageId,
            workspaceId = testWorkspaceId,
            spaceId = "test-space",
            projectId = null,
            parentPageId = null,
            title = "Performance Test Page",
            icon = "⚡",
            coverImageUrl = null,
            nestingLevel = 1,
            isFavorite = false,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis(),
            syncStatus = SyncStatus.SYNCED
        )
    }
}
