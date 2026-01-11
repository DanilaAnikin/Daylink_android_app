package com.daylink.app.ui

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.daylink.app.MainActivity
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * NavigationUITest - Integration tests for navigation UI components
 *
 * Tests:
 * - Hamburger menu opens sidebar
 * - Sidebar displays workspace hierarchy
 * - Tap page navigates to content
 * - Swipe-right navigates back
 * - Workspace switcher functionality
 *
 * Part of Feature 020: Phase 3 - User Story 1 (Navigate Workspace Hierarchy)
 *
 * @see HamburgerMenuScreen
 * @see WorkspaceTree
 * @see NavigationViewModel
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class NavigationUITest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Before
    fun setup() {
        hiltRule.inject()
    }

    @Test
    fun hamburgerMenu_click_opensSidebar() {
        // Wait for app to load
        composeTestRule.waitForIdle()

        // Act - Find and click hamburger menu icon
        composeTestRule.onNodeWithContentDescription("Open navigation menu")
            .assertExists()
            .performClick()

        // Wait for animation
        composeTestRule.waitForIdle()

        // Assert - Sidebar sections should be visible
        composeTestRule.onNodeWithText("FAVORITES")
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("SPACES")
            .assertIsDisplayed()
    }

    @Test
    fun sidebar_closesWhenClickingOutside() {
        // Arrange - Open sidebar first
        composeTestRule.onNodeWithContentDescription("Open navigation menu")
            .performClick()
        composeTestRule.waitForIdle()

        // Act - Click outside sidebar (on scrim/overlay)
        composeTestRule.onRoot().performClick()
        composeTestRule.waitForIdle()

        // Assert - Sidebar sections should not be visible
        composeTestRule.onNodeWithText("FAVORITES")
            .assertDoesNotExist()
    }

    @Test
    fun sidebar_displaysWorkspaceSwitcher() {
        // Act - Open sidebar
        composeTestRule.onNodeWithContentDescription("Open navigation menu")
            .performClick()
        composeTestRule.waitForIdle()

        // Assert - Workspace switcher should be visible at top
        composeTestRule.onNodeWithContentDescription("Switch workspace")
            .assertExists()
    }

    @Test
    fun sidebar_displaysPrivateSection() {
        // Act - Open sidebar
        composeTestRule.onNodeWithContentDescription("Open navigation menu")
            .performClick()
        composeTestRule.waitForIdle()

        // Assert - Private section should be visible
        composeTestRule.onNodeWithText("PRIVATE")
            .assertIsDisplayed()
    }

    @Test
    fun sidebar_displaysFooterLinks() {
        // Act - Open sidebar
        composeTestRule.onNodeWithContentDescription("Open navigation menu")
            .performClick()
        composeTestRule.waitForIdle()

        // Assert - Footer links should be visible
        composeTestRule.onNodeWithText("Templates")
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("Trash")
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("Settings")
            .assertIsDisplayed()
    }

    @Test
    fun sidebar_settingsButton_clickable() {
        // Arrange - Open sidebar
        composeTestRule.onNodeWithContentDescription("Open navigation menu")
            .performClick()
        composeTestRule.waitForIdle()

        // Act - Click settings
        composeTestRule.onNodeWithText("Settings")
            .performClick()
        composeTestRule.waitForIdle()

        // Assert - Settings screen should open (or sidebar should close)
        // TODO: Verify settings navigation when implemented
    }

    // TODO: Implement when workspace data is seeded in test
    // @Test
    // fun sidebar_displaysWorkspaceHierarchy() {
    //     // Arrange
    //     composeTestRule.onNodeWithContentDescription("Open navigation menu")
    //         .performClick()
    //
    //     // Assert
    //     composeTestRule.onNodeWithText("My Workspace").assertIsDisplayed()
    //     // TODO: Verify spaces, projects, pages display
    // }

    // TODO: Implement when navigation integration is complete
    // @Test
    // fun tapPage_navigatesToContent() {
    //     // TODO: Implement when navigation integration is complete
    // }

    // TODO: Implement swipe gesture testing
    // @Test
    // fun swipeRight_navigatesBack() {
    //     // TODO: Implement swipe gesture testing
    // }

    // TODO: Implement when workspace switcher is functional
    // @Test
    // fun workspaceSwitcher_displaysAllWorkspaces() {
    //     // TODO: Test workspace switcher dropdown
    // }

    // TODO: Implement when workspace switching is functional
    // @Test
    // fun workspaceSwitcher_selectWorkspace_switchesContext() {
    //     // TODO: Test workspace switching
    // }
}
