package com.daylink.app.ui.navigation

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.daylink.app.data.local.entities.FavoriteEntity
import com.daylink.app.data.local.enums.FavoriteTargetType
import com.daylink.app.ui.theme.VoiceAssistantTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Test for FavoritesSection (Task T008)
 *
 * Tests:
 * - Horizontal scrolling works
 * - Displays emoji icons
 * - Tap navigates to favorite
 * - Long-press removes from favorites
 * - Shows empty state if no favorites
 * - Shows favorite count (X/50)
 * - Displays target type badges
 *
 * Part of Feature 021 - Phase 1: Navigation UI Tests
 */
@RunWith(AndroidJUnit4::class)
class FavoritesSectionTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun createFavorite(
        id: Int,
        targetType: FavoriteTargetType,
        targetId: String,
        workspaceId: String = "ws-1"
    ): FavoriteEntity {
        return FavoriteEntity(
            id = id,
            workspaceId = workspaceId,
            targetType = targetType,
            targetId = targetId,
            sortOrder = id,
            addedAt = System.currentTimeMillis()
        )
    }

    @Test
    fun favoritesSection_emptyState_displaysCorrectly() {
        // Arrange
        val favorites = emptyList<FavoriteEntity>()

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                FavoritesSection(
                    favorites = favorites,
                    onFavoriteClick = {},
                    onFavoriteRemove = {}
                )
            }
        }

        // Assert
        composeTestRule.onNodeWithText("⭐").assertIsDisplayed()
        composeTestRule.onNodeWithText("No favorites yet").assertIsDisplayed()
        composeTestRule.onNodeWithText("Long-press items to add to favorites").assertIsDisplayed()
    }

    @Test
    fun favoritesSection_withFavorites_displaysCount() {
        // Arrange
        val favorites = listOf(
            createFavorite(1, FavoriteTargetType.PAGE, "page-1"),
            createFavorite(2, FavoriteTargetType.PROJECT, "project-1"),
            createFavorite(3, FavoriteTargetType.SPACE, "space-1")
        )

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                FavoritesSection(
                    favorites = favorites,
                    onFavoriteClick = {},
                    onFavoriteRemove = {}
                )
            }
        }

        // Assert
        composeTestRule.onNodeWithText("FAVORITES").assertIsDisplayed()
        composeTestRule.onNodeWithText("3/50").assertIsDisplayed()
    }

    @Test
    fun favoritesSection_displaysAllFavorites() {
        // Arrange
        val favorites = listOf(
            createFavorite(1, FavoriteTargetType.PAGE, "page-1"),
            createFavorite(2, FavoriteTargetType.PROJECT, "project-1"),
            createFavorite(3, FavoriteTargetType.SPACE, "space-1")
        )

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                FavoritesSection(
                    favorites = favorites,
                    onFavoriteClick = {},
                    onFavoriteRemove = {},
                    getFavoriteTitle = { favorite ->
                        when (favorite.targetType) {
                            FavoriteTargetType.PAGE -> "My Page"
                            FavoriteTargetType.PROJECT -> "My Project"
                            FavoriteTargetType.SPACE -> "My Space"
                        }
                    }
                )
            }
        }

        // Assert - All favorites displayed
        composeTestRule.onNodeWithText("My Page").assertIsDisplayed()
        composeTestRule.onNodeWithText("My Project").assertIsDisplayed()
        composeTestRule.onNodeWithText("My Space").assertIsDisplayed()
    }

    @Test
    fun favoritesSection_displaysTargetTypeBadges() {
        // Arrange
        val favorites = listOf(
            createFavorite(1, FavoriteTargetType.PAGE, "page-1"),
            createFavorite(2, FavoriteTargetType.PROJECT, "project-1"),
            createFavorite(3, FavoriteTargetType.SPACE, "space-1")
        )

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                FavoritesSection(
                    favorites = favorites,
                    onFavoriteClick = {},
                    onFavoriteRemove = {}
                )
            }
        }

        // Assert - Type badges displayed
        composeTestRule.onNodeWithText("Page").assertIsDisplayed()
        composeTestRule.onNodeWithText("Project").assertIsDisplayed()
        composeTestRule.onNodeWithText("Space").assertIsDisplayed()
    }

    @Test
    fun favoritesSection_displaysEmojiIcons() {
        // Arrange
        val favorites = listOf(
            createFavorite(1, FavoriteTargetType.PAGE, "page-1"),
            createFavorite(2, FavoriteTargetType.PROJECT, "project-1"),
            createFavorite(3, FavoriteTargetType.SPACE, "space-1")
        )

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                FavoritesSection(
                    favorites = favorites,
                    onFavoriteClick = {},
                    onFavoriteRemove = {},
                    getFavoriteIcon = { favorite ->
                        when (favorite.targetType) {
                            FavoriteTargetType.PAGE -> "📄"
                            FavoriteTargetType.PROJECT -> "📁"
                            FavoriteTargetType.SPACE -> "🗂️"
                        }
                    }
                )
            }
        }

        // Assert - Emoji icons displayed
        composeTestRule.onNodeWithText("📄").assertIsDisplayed()
        composeTestRule.onNodeWithText("📁").assertIsDisplayed()
        composeTestRule.onNodeWithText("🗂️").assertIsDisplayed()
    }

    @Test
    fun favoritesSection_tapFavorite_triggersCallback() {
        // Arrange
        val favorites = listOf(
            createFavorite(1, FavoriteTargetType.PAGE, "page-1")
        )
        var clickedFavorite: FavoriteEntity? = null

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                FavoritesSection(
                    favorites = favorites,
                    onFavoriteClick = { clickedFavorite = it },
                    onFavoriteRemove = {},
                    getFavoriteTitle = { "Test Page" }
                )
            }
        }

        // Perform click
        composeTestRule.onNodeWithText("Test Page").performClick()
        composeTestRule.waitForIdle()

        // Assert
        assert(clickedFavorite?.id == 1) {
            "Expected favorite with id 1 to be clicked, but got ${clickedFavorite?.id}"
        }
    }

    @Test
    fun favoritesSection_longPressFavorite_triggersRemoveCallback() {
        // Arrange
        val favorites = listOf(
            createFavorite(1, FavoriteTargetType.PAGE, "page-1")
        )
        var removedFavoriteId: Int? = null

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                FavoritesSection(
                    favorites = favorites,
                    onFavoriteClick = {},
                    onFavoriteRemove = { removedFavoriteId = it },
                    getFavoriteTitle = { "Test Page" }
                )
            }
        }

        // Perform long click
        composeTestRule.onAllNodesWithTag("favorite_item")[0].performTouchInput {
            longClick()
        }
        composeTestRule.waitForIdle()

        // Assert
        assert(removedFavoriteId == 1) {
            "Expected favorite with id 1 to be removed, but got $removedFavoriteId"
        }
    }

    @Test
    fun favoritesSection_horizontalScrolling_works() {
        // Arrange - Create many favorites to force scrolling
        val favorites = (1..10).map { id ->
            createFavorite(id, FavoriteTargetType.PAGE, "page-$id")
        }

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                FavoritesSection(
                    favorites = favorites,
                    onFavoriteClick = {},
                    onFavoriteRemove = {},
                    getFavoriteTitle = { "Page ${it.id}" }
                )
            }
        }

        // Assert - Verify LazyRow exists with test tag
        composeTestRule.onNodeWithTag("favorites_list").assertExists()

        // Verify first and last items exist (scrolling needed for last)
        composeTestRule.onNodeWithText("Page 1").assertIsDisplayed()

        // Scroll to end
        composeTestRule.onNodeWithTag("favorites_list").performScrollToIndex(9)
        composeTestRule.waitForIdle()

        // Last item should now be visible
        composeTestRule.onNodeWithText("Page 10").assertIsDisplayed()
    }

    @Test
    fun favoritesSection_maxFavorites_showsCorrectCount() {
        // Arrange - Create 50 favorites (max limit)
        val favorites = (1..50).map { id ->
            createFavorite(id, FavoriteTargetType.PAGE, "page-$id")
        }

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                FavoritesSection(
                    favorites = favorites,
                    onFavoriteClick = {},
                    onFavoriteRemove = {}
                )
            }
        }

        // Assert
        composeTestRule.onNodeWithText("50/50").assertIsDisplayed()
    }

    @Test
    fun favoritesSection_multipleFavoriteTypes_displayCorrectly() {
        // Arrange - Mix of different types
        val favorites = listOf(
            createFavorite(1, FavoriteTargetType.PAGE, "page-1"),
            createFavorite(2, FavoriteTargetType.PAGE, "page-2"),
            createFavorite(3, FavoriteTargetType.PROJECT, "project-1"),
            createFavorite(4, FavoriteTargetType.SPACE, "space-1"),
            createFavorite(5, FavoriteTargetType.SPACE, "space-2")
        )

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                FavoritesSection(
                    favorites = favorites,
                    onFavoriteClick = {},
                    onFavoriteRemove = {},
                    getFavoriteTitle = { favorite ->
                        when (favorite.targetType) {
                            FavoriteTargetType.PAGE -> "Page ${favorite.targetId}"
                            FavoriteTargetType.PROJECT -> "Project ${favorite.targetId}"
                            FavoriteTargetType.SPACE -> "Space ${favorite.targetId}"
                        }
                    }
                )
            }
        }

        // Assert - Count should be 5
        composeTestRule.onNodeWithText("5/50").assertIsDisplayed()

        // All types should have badges
        composeTestRule.onAllNodesWithText("Page").assertCountEquals(2)
        composeTestRule.onAllNodesWithText("Project").assertCountEquals(1)
        composeTestRule.onAllNodesWithText("Space").assertCountEquals(2)
    }
}
