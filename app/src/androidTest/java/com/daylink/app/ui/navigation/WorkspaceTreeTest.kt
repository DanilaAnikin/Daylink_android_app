package com.daylink.app.ui.navigation

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.daylink.app.data.local.entities.SpaceEntity
import com.daylink.app.ui.theme.VoiceAssistantTheme
import org.junit.Rule
import org.junit.Test

/**
 * WorkspaceTreeTest - Compose UI tests for WorkspaceTree component
 *
 * Tests:
 * - Tap to expand/collapse nodes
 * - Indentation levels (16dp per level)
 * - Max 4 nesting levels enforced
 * - Tree node display with emoji icons
 * - Expand/collapse arrow UI (▶/▼)
 *
 * Part of Feature 020: Phase 3 - User Story 1 (Navigate Workspace Hierarchy)
 */
class WorkspaceTreeTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun workspaceTree_displaysSpaces() {
        // Arrange
        val spaces = listOf(
            SpaceEntity(
                id = "space-1",
                workspaceId = "ws-123",
                name = "Projects",
                icon = "🗂️",
                sortOrder = 0,
                isExpanded = false,
                createdAt = System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis(),
                syncStatus = "synced"
            )
        )

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                WorkspaceTree(
                    spaces = spaces,
                    expandedNodes = emptySet(),
                    onNodeExpand = {},
                    onNodeCollapse = {},
                    onNodeClick = {}
                )
            }
        }

        // Assert
        composeTestRule.onNodeWithText("Projects").assertIsDisplayed()
        composeTestRule.onNodeWithText("🗂️").assertIsDisplayed()
    }

    @Test
    fun workspaceTree_displaysMultipleSpaces() {
        // Arrange
        val spaces = listOf(
            SpaceEntity(
                id = "space-1",
                workspaceId = "ws-123",
                name = "Projects",
                icon = "🗂️",
                sortOrder = 0,
                isExpanded = false,
                createdAt = System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis(),
                syncStatus = "synced"
            ),
            SpaceEntity(
                id = "space-2",
                workspaceId = "ws-123",
                name = "Resources",
                icon = "📚",
                sortOrder = 1,
                isExpanded = false,
                createdAt = System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis(),
                syncStatus = "synced"
            ),
            SpaceEntity(
                id = "space-3",
                workspaceId = "ws-123",
                name = "Archive",
                icon = "📦",
                sortOrder = 2,
                isExpanded = false,
                createdAt = System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis(),
                syncStatus = "synced"
            )
        )

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                WorkspaceTree(
                    spaces = spaces,
                    expandedNodes = emptySet(),
                    onNodeExpand = {},
                    onNodeCollapse = {},
                    onNodeClick = {}
                )
            }
        }

        // Assert
        composeTestRule.onNodeWithText("Projects").assertIsDisplayed()
        composeTestRule.onNodeWithText("Resources").assertIsDisplayed()
        composeTestRule.onNodeWithText("Archive").assertIsDisplayed()
    }

    @Test
    fun workspaceTree_expandNode_showsExpandIcon() {
        // Arrange
        val expandedNodes = mutableSetOf<String>()
        var expandCalled = false

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                WorkspaceTree(
                    spaces = listOf(
                        SpaceEntity(
                            id = "space-1",
                            workspaceId = "ws-123",
                            name = "Projects",
                            icon = "🗂️",
                            sortOrder = 0,
                            isExpanded = false,
                            createdAt = System.currentTimeMillis(),
                            updatedAt = System.currentTimeMillis(),
                            syncStatus = "synced"
                        )
                    ),
                    expandedNodes = expandedNodes,
                    onNodeExpand = {
                        expandCalled = true
                        expandedNodes.add(it)
                    },
                    onNodeCollapse = {},
                    onNodeClick = {}
                )
            }
        }

        // Assert
        composeTestRule.onNodeWithContentDescription("Expand Projects")
            .assertExists()
            .performClick()
        assert(expandCalled)
    }

    @Test
    fun workspaceTree_collapseNode_callsOnNodeCollapse() {
        // Arrange
        val expandedNodes = mutableSetOf("space-1")
        var collapseCalled = false

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                WorkspaceTree(
                    spaces = listOf(
                        SpaceEntity(
                            id = "space-1",
                            workspaceId = "ws-123",
                            name = "Projects",
                            icon = "🗂️",
                            sortOrder = 0,
                            isExpanded = true,
                            createdAt = System.currentTimeMillis(),
                            updatedAt = System.currentTimeMillis(),
                            syncStatus = "synced"
                        )
                    ),
                    expandedNodes = expandedNodes,
                    onNodeExpand = {},
                    onNodeCollapse = {
                        collapseCalled = true
                        expandedNodes.remove(it)
                    },
                    onNodeClick = {}
                )
            }
        }

        // Assert
        composeTestRule.onNodeWithContentDescription("Collapse Projects")
            .assertExists()
            .performClick()
        assert(collapseCalled)
    }

    @Test
    fun workspaceTree_clickNode_callsOnNodeClick() {
        // Arrange
        var clickedNodeId: String? = null

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                WorkspaceTree(
                    spaces = listOf(
                        SpaceEntity(
                            id = "space-1",
                            workspaceId = "ws-123",
                            name = "Projects",
                            icon = "🗂️",
                            sortOrder = 0,
                            isExpanded = false,
                            createdAt = System.currentTimeMillis(),
                            updatedAt = System.currentTimeMillis(),
                            syncStatus = "synced"
                        )
                    ),
                    expandedNodes = emptySet(),
                    onNodeExpand = {},
                    onNodeCollapse = {},
                    onNodeClick = { clickedNodeId = it }
                )
            }
        }

        // Assert
        composeTestRule.onNodeWithText("Projects")
            .performClick()
        assert(clickedNodeId == "space-1")
    }

    @Test
    fun workspaceTree_emptySpaces_displaysNothing() {
        // Arrange
        val spaces = emptyList<SpaceEntity>()

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                WorkspaceTree(
                    spaces = spaces,
                    expandedNodes = emptySet(),
                    onNodeExpand = {},
                    onNodeCollapse = {},
                    onNodeClick = {}
                )
            }
        }

        // Assert - Should not crash, tree should be empty
        composeTestRule.onNodeWithText("Projects").assertDoesNotExist()
    }

    // TODO: Implement after WorkspaceTree supports nested levels
    // @Test
    // fun workspaceTree_indentation_correctPerLevel() {
    //     // TODO: Verify 16dp indentation per level using layout assertions
    // }

    // TODO: Implement after WorkspaceTree supports nested levels
    // @Test
    // fun workspaceTree_maxFourLevels_enforced() {
    //     // TODO: Verify max 4 levels of nesting
    // }
}
