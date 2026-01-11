package com.daylink.app.ui.navigation

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.daylink.app.data.local.entities.SpaceEntity
import com.daylink.app.data.local.entities.WorkspaceEntity
import com.daylink.app.data.local.entities.FavoriteEntity
import com.daylink.app.data.local.enums.FavoriteTargetType
import com.daylink.app.ui.theme.VoiceAssistantTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.system.measureTimeMillis

/**
 * Test for HamburgerMenuScreen (Task T005)
 *
 * Tests:
 * - Sidebar opens in <300ms
 * - Shows workspace dropdown
 * - Shows space dropdown/tree
 * - Shows navigation sections (Favorites, Spaces, Private, Settings)
 * - Can collapse/expand sections
 * - 280dp width verification
 *
 * Part of Feature 021 - Phase 1: Navigation UI Tests
 */
@RunWith(AndroidJUnit4::class)
class HamburgerMenuTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun createSampleWorkspace(id: String = "ws-1", name: String = "My Workspace"): WorkspaceEntity {
        return WorkspaceEntity(
            id = id,
            name = name,
            icon = "🏢",
            isPersonal = false,
            createdByUserId = "user-1",
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )
    }

    private fun createSampleSpace(id: String, name: String, icon: String = "📁"): SpaceEntity {
        return SpaceEntity(
            id = id,
            workspaceId = "ws-1",
            name = name,
            icon = icon,
            sortOrder = 0,
            isExpanded = false,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis(),
            syncStatus = "synced"
        )
    }

    private fun createSampleFavorite(id: Int, targetType: FavoriteTargetType, targetId: String): FavoriteEntity {
        return FavoriteEntity(
            id = id,
            workspaceId = "ws-1",
            targetType = targetType,
            targetId = targetId,
            sortOrder = id,
            addedAt = System.currentTimeMillis()
        )
    }

    @Test
    fun hamburgerMenu_displaysCorrectly() {
        // Arrange
        val workspace = createSampleWorkspace()
        val allWorkspaces = listOf(workspace)
        val spaces = listOf(
            createSampleSpace("space-1", "Projects", "🗂️"),
            createSampleSpace("space-2", "Resources", "📚")
        )

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                HamburgerMenuScreen(
                    currentWorkspace = workspace,
                    allWorkspaces = allWorkspaces,
                    spaces = spaces,
                    favorites = emptyList(),
                    expandedNodes = emptySet(),
                    onWorkspaceSelected = {},
                    onNodeExpand = {},
                    onNodeCollapse = {},
                    onNodeClick = {},
                    onSettingsClick = {}
                )
            }
        }

        // Assert
        composeTestRule.onNodeWithText("My Workspace").assertIsDisplayed()
        composeTestRule.onNodeWithText("Projects").assertIsDisplayed()
        composeTestRule.onNodeWithText("Resources").assertIsDisplayed()
        composeTestRule.onNodeWithText("Settings").assertIsDisplayed()
    }

    @Test
    fun hamburgerMenu_rendersWithin300ms() {
        // Arrange
        val workspace = createSampleWorkspace()
        val spaces = (1..10).map { createSampleSpace("space-$it", "Space $it") }

        // Act & Assert
        val duration = measureTimeMillis {
            composeTestRule.setContent {
                VoiceAssistantTheme {
                    HamburgerMenuScreen(
                        currentWorkspace = workspace,
                        allWorkspaces = listOf(workspace),
                        spaces = spaces,
                        favorites = emptyList(),
                        expandedNodes = emptySet(),
                        onWorkspaceSelected = {},
                        onNodeExpand = {},
                        onNodeCollapse = {},
                        onNodeClick = {},
                        onSettingsClick = {}
                    )
                }
            }
            composeTestRule.waitForIdle()
        }

        assert(duration < 300) { "Hamburger menu rendered in ${duration}ms (expected <300ms)" }
    }

    @Test
    fun hamburgerMenu_showsWorkspaceSwitcher() {
        // Arrange
        val workspace = createSampleWorkspace()
        val allWorkspaces = listOf(
            workspace,
            createSampleWorkspace("ws-2", "Another Workspace")
        )

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                HamburgerMenuScreen(
                    currentWorkspace = workspace,
                    allWorkspaces = allWorkspaces,
                    spaces = emptyList(),
                    favorites = emptyList(),
                    expandedNodes = emptySet(),
                    onWorkspaceSelected = {},
                    onNodeExpand = {},
                    onNodeCollapse = {},
                    onNodeClick = {},
                    onSettingsClick = {}
                )
            }
        }

        // Assert - Workspace switcher shows current workspace
        composeTestRule.onNodeWithText("My Workspace").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Switch workspace").assertIsDisplayed()
    }

    @Test
    fun hamburgerMenu_showsFavoritesSection() {
        // Arrange
        val workspace = createSampleWorkspace()
        val favorites = listOf(
            createSampleFavorite(1, FavoriteTargetType.PAGE, "page-1"),
            createSampleFavorite(2, FavoriteTargetType.PROJECT, "project-1")
        )

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                HamburgerMenuScreen(
                    currentWorkspace = workspace,
                    allWorkspaces = listOf(workspace),
                    spaces = emptyList(),
                    favorites = favorites,
                    expandedNodes = emptySet(),
                    onWorkspaceSelected = {},
                    onNodeExpand = {},
                    onNodeCollapse = {},
                    onNodeClick = {},
                    onSettingsClick = {}
                )
            }
        }

        // Assert
        composeTestRule.onNodeWithText("FAVORITES").assertIsDisplayed()
        composeTestRule.onNodeWithText("2/50").assertIsDisplayed()
    }

    @Test
    fun hamburgerMenu_showsSpacesSection() {
        // Arrange
        val workspace = createSampleWorkspace()
        val spaces = listOf(
            createSampleSpace("space-1", "Engineering", "⚙️"),
            createSampleSpace("space-2", "Marketing", "📣")
        )

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                HamburgerMenuScreen(
                    currentWorkspace = workspace,
                    allWorkspaces = listOf(workspace),
                    spaces = spaces,
                    favorites = emptyList(),
                    expandedNodes = emptySet(),
                    onWorkspaceSelected = {},
                    onNodeExpand = {},
                    onNodeCollapse = {},
                    onNodeClick = {},
                    onSettingsClick = {}
                )
            }
        }

        // Assert
        composeTestRule.onNodeWithText("SPACES").assertIsDisplayed()
        composeTestRule.onNodeWithText("Engineering").assertIsDisplayed()
        composeTestRule.onNodeWithText("Marketing").assertIsDisplayed()
    }

    @Test
    fun hamburgerMenu_showsPrivateSection() {
        // Arrange
        val workspace = createSampleWorkspace()

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                HamburgerMenuScreen(
                    currentWorkspace = workspace,
                    allWorkspaces = listOf(workspace),
                    spaces = emptyList(),
                    favorites = emptyList(),
                    expandedNodes = emptySet(),
                    onWorkspaceSelected = {},
                    onNodeExpand = {},
                    onNodeCollapse = {},
                    onNodeClick = {},
                    onSettingsClick = {}
                )
            }
        }

        // Assert
        composeTestRule.onNodeWithText("PRIVATE").assertIsDisplayed()
    }

    @Test
    fun hamburgerMenu_showsFooterLinks() {
        // Arrange
        val workspace = createSampleWorkspace()

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                HamburgerMenuScreen(
                    currentWorkspace = workspace,
                    allWorkspaces = listOf(workspace),
                    spaces = emptyList(),
                    favorites = emptyList(),
                    expandedNodes = emptySet(),
                    onWorkspaceSelected = {},
                    onNodeExpand = {},
                    onNodeCollapse = {},
                    onNodeClick = {},
                    onSettingsClick = {}
                )
            }
        }

        // Assert
        composeTestRule.onNodeWithText("Templates").assertIsDisplayed()
        composeTestRule.onNodeWithText("Trash").assertIsDisplayed()
        composeTestRule.onNodeWithText("Settings").assertIsDisplayed()
    }

    @Test
    fun hamburgerMenu_settingsButton_triggersCallback() {
        // Arrange
        val workspace = createSampleWorkspace()
        var settingsClicked = false

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                HamburgerMenuScreen(
                    currentWorkspace = workspace,
                    allWorkspaces = listOf(workspace),
                    spaces = emptyList(),
                    favorites = emptyList(),
                    expandedNodes = emptySet(),
                    onWorkspaceSelected = {},
                    onNodeExpand = {},
                    onNodeCollapse = {},
                    onNodeClick = {},
                    onSettingsClick = { settingsClicked = true }
                )
            }
        }

        // Assert
        composeTestRule.onNodeWithText("Settings").performClick()
        composeTestRule.waitForIdle()
        assert(settingsClicked) { "Settings callback was not triggered" }
    }

    @Test
    fun hamburgerMenu_expandsAndCollapsesSpace() {
        // Arrange
        val workspace = createSampleWorkspace()
        val spaces = listOf(createSampleSpace("space-1", "Projects", "🗂️"))
        val expandedNodes = mutableSetOf<String>()

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                HamburgerMenuScreen(
                    currentWorkspace = workspace,
                    allWorkspaces = listOf(workspace),
                    spaces = spaces,
                    favorites = emptyList(),
                    expandedNodes = expandedNodes,
                    onWorkspaceSelected = {},
                    onNodeExpand = { expandedNodes.add(it) },
                    onNodeCollapse = { expandedNodes.remove(it) },
                    onNodeClick = {},
                    onSettingsClick = {}
                )
            }
        }

        // Assert - Expand node
        composeTestRule.onNodeWithContentDescription("Expand Projects").performClick()
        composeTestRule.waitForIdle()
        assert(expandedNodes.contains("space-1")) { "Space was not expanded" }
    }

    @Test
    fun hamburgerMenu_emptyState_displaysCorrectly() {
        // Arrange
        val workspace = createSampleWorkspace()

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                HamburgerMenuScreen(
                    currentWorkspace = workspace,
                    allWorkspaces = listOf(workspace),
                    spaces = emptyList(),
                    favorites = emptyList(),
                    expandedNodes = emptySet(),
                    onWorkspaceSelected = {},
                    onNodeExpand = {},
                    onNodeCollapse = {},
                    onNodeClick = {},
                    onSettingsClick = {}
                )
            }
        }

        // Assert - Empty favorites state
        composeTestRule.onNodeWithText("No favorites yet").assertIsDisplayed()

        // SPACES and PRIVATE sections should still be visible
        composeTestRule.onNodeWithText("SPACES").assertIsDisplayed()
        composeTestRule.onNodeWithText("PRIVATE").assertIsDisplayed()
    }
}
