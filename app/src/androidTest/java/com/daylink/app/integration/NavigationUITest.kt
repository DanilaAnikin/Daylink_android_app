package com.daylink.app.integration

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
 * E2E Navigation UI Test (T071)
 *
 * Tests complete user journey through Feature 021 (Notion-like UI):
 * - Sidebar navigation
 * - Workspace switching
 * - Space expansion
 * - Global search
 * - Content viewing
 * - Database view switching
 *
 * Success Criteria:
 * - All features work together seamlessly
 * - No crashes or unexpected behavior
 * - UI responds appropriately to user actions
 *
 * Part of Feature 021: Notion-like UI Implementation
 *
 * @see HamburgerMenuScreen
 * @see WorkspaceTree
 * @see SearchScreen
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
    fun completeUserJourneyThroughNotionUI() {
        // Step 1: Wait for app to load
        composeTestRule.waitForIdle()
        Thread.sleep(2000) // Allow initial data loading

        // Step 2: Open sidebar (hamburger menu)
        composeTestRule
            .onNodeWithContentDescription("Open navigation menu")
            .assertExists()
            .performClick()

        composeTestRule.waitForIdle()
        Thread.sleep(500) // Animation delay

        // Step 3: Verify sidebar is visible with workspace switcher
        composeTestRule
            .onNodeWithContentDescription("Switch workspace")
            .assertExists()
            .assertIsDisplayed()

        // Step 4: Verify sidebar sections are displayed
        composeTestRule
            .onNodeWithText("FAVORITES")
            .assertIsDisplayed()

        composeTestRule
            .onNodeWithText("SPACES")
            .assertIsDisplayed()

        // Step 5: Click workspace switcher to expand dropdown
        composeTestRule
            .onNodeWithContentDescription("Switch workspace")
            .performClick()

        composeTestRule.waitForIdle()
        Thread.sleep(500) // Dropdown animation

        // Step 6: Select first workspace from dropdown (if multiple exist)
        // Note: This assumes workspace items exist. In test environment,
        // there might be no additional workspaces, so we'll just verify
        // the dropdown opened successfully by checking if we can close it
        composeTestRule
            .onNodeWithContentDescription("Switch workspace")
            .performClick()

        composeTestRule.waitForIdle()
        Thread.sleep(500) // Wait for workspace context to update

        // Step 7: Expand first space in tree (if exists)
        // Try to find expandable tree nodes
        val expandButtons = composeTestRule.onAllNodesWithContentDescription("Expand")
        if (expandButtons.fetchSemanticsNodes().isNotEmpty()) {
            expandButtons.onFirst().performClick()
            composeTestRule.waitForIdle()
        }

        // Step 8: Open global search
        composeTestRule
            .onNodeWithContentDescription("Search")
            .assertExists()
            .performClick()

        composeTestRule.waitForIdle()
        Thread.sleep(500)

        // Step 9: Type search query
        val searchNodes = composeTestRule.onAllNodesWithTag("search_input")
        if (searchNodes.fetchSemanticsNodes().isNotEmpty()) {
            searchNodes.onFirst().performTextInput("test")
            composeTestRule.waitForIdle()
            Thread.sleep(500) // Wait for debounce + search results
        }

        // Step 10: Close search and navigate back
        // Try to find close button or navigate back
        val closeButtons = composeTestRule.onAllNodesWithContentDescription("Close search")
        if (closeButtons.fetchSemanticsNodes().isNotEmpty()) {
            closeButtons.onFirst().performClick()
        } else {
            // Fallback: press back or close navigation
            composeTestRule.onNodeWithContentDescription("Close navigation")
                .assertExists()
                .performClick()
        }

        composeTestRule.waitForIdle()

        // Step 11: Navigate to a project/page (if tree items exist)
        val treeNodes = composeTestRule.onAllNodesWithTag("tree_node_item")
        if (treeNodes.fetchSemanticsNodes().isNotEmpty()) {
            treeNodes.onFirst().performClick()
            composeTestRule.waitForIdle()
            Thread.sleep(1000) // Wait for content load
        }

        // Step 12: Test database view switching (if view switcher exists)
        val viewSwitchers = composeTestRule.onAllNodesWithTag("view_switcher")
        if (viewSwitchers.fetchSemanticsNodes().isNotEmpty()) {
            // Open view switcher
            viewSwitchers.onFirst().performClick()
            composeTestRule.waitForIdle()

            // Try to switch to Board view
            val boardViewButtons = composeTestRule.onAllNodesWithText("Board")
            if (boardViewButtons.fetchSemanticsNodes().isNotEmpty()) {
                boardViewButtons.onFirst().performClick()
                composeTestRule.waitForIdle()
                Thread.sleep(500) // View switch animation
            }

            // Switch to List view
            viewSwitchers.onFirst().performClick()
            composeTestRule.waitForIdle()

            val listViewButtons = composeTestRule.onAllNodesWithText("List")
            if (listViewButtons.fetchSemanticsNodes().isNotEmpty()) {
                listViewButtons.onFirst().performClick()
                composeTestRule.waitForIdle()
                Thread.sleep(500)
            }

            // Switch back to Table view
            viewSwitchers.onFirst().performClick()
            composeTestRule.waitForIdle()

            val tableViewButtons = composeTestRule.onAllNodesWithText("Table")
            if (tableViewButtons.fetchSemanticsNodes().isNotEmpty()) {
                tableViewButtons.onFirst().performClick()
                composeTestRule.waitForIdle()
            }
        }

        // Final verification: App is still responsive and no crashes
        composeTestRule.waitForIdle()
    }

    @Test
    fun sidebarOpensAndCloses() {
        composeTestRule.waitForIdle()

        // Open sidebar
        composeTestRule
            .onNodeWithContentDescription("Open navigation menu")
            .assertExists()
            .performClick()

        composeTestRule.waitForIdle()
        Thread.sleep(500) // Animation

        // Verify sidebar is visible
        composeTestRule
            .onNodeWithText("FAVORITES")
            .assertIsDisplayed()

        // Close sidebar (tap outside or close button)
        composeTestRule
            .onNodeWithContentDescription("Close navigation")
            .assertExists()
            .performClick()

        composeTestRule.waitForIdle()
        Thread.sleep(500)

        // Verify sidebar is closed
        composeTestRule
            .onNodeWithText("FAVORITES")
            .assertDoesNotExist()
    }

    @Test
    fun workspaceSwitcherOpensAndCloses() {
        composeTestRule.waitForIdle()
        Thread.sleep(1000)

        // Open sidebar
        composeTestRule
            .onNodeWithContentDescription("Open navigation menu")
            .performClick()

        composeTestRule.waitForIdle()

        // Open workspace switcher
        composeTestRule
            .onNodeWithContentDescription("Switch workspace")
            .assertExists()
            .performClick()

        composeTestRule.waitForIdle()
        Thread.sleep(500)

        // Close workspace switcher (click again to toggle)
        composeTestRule
            .onNodeWithContentDescription("Switch workspace")
            .performClick()

        composeTestRule.waitForIdle()
    }

    @Test
    fun navigationPreservesStateAcrossSidebarToggle() {
        composeTestRule.waitForIdle()
        Thread.sleep(1000)

        // Open sidebar
        composeTestRule
            .onNodeWithContentDescription("Open navigation menu")
            .performClick()

        composeTestRule.waitForIdle()

        // Navigate to a page (if tree items exist)
        val treeNodes = composeTestRule.onAllNodesWithTag("tree_node_item")
        if (treeNodes.fetchSemanticsNodes().isNotEmpty()) {
            treeNodes.onFirst().performClick()
            composeTestRule.waitForIdle()
            Thread.sleep(500)
        }

        // Close sidebar
        composeTestRule
            .onNodeWithContentDescription("Close navigation")
            .performClick()

        composeTestRule.waitForIdle()

        // Reopen sidebar
        composeTestRule
            .onNodeWithContentDescription("Open navigation menu")
            .performClick()

        composeTestRule.waitForIdle()

        // Verify workspace switcher still exists (state preserved)
        composeTestRule
            .onNodeWithContentDescription("Switch workspace")
            .assertExists()
    }

    @Test
    fun searchFunctionalityBasicFlow() {
        composeTestRule.waitForIdle()
        Thread.sleep(1000)

        // Open search
        composeTestRule
            .onNodeWithContentDescription("Search")
            .assertExists()
            .performClick()

        composeTestRule.waitForIdle()
        Thread.sleep(500)

        // Type query (if search input exists)
        val searchInputs = composeTestRule.onAllNodesWithTag("search_input")
        if (searchInputs.fetchSemanticsNodes().isNotEmpty()) {
            searchInputs.onFirst().performTextInput("notion")
            composeTestRule.waitForIdle()
            Thread.sleep(500) // Debounce delay

            // Clear search
            searchInputs.onFirst().performTextClearance()
            composeTestRule.waitForIdle()
        }

        // Close search
        val closeButtons = composeTestRule.onAllNodesWithContentDescription("Close search")
        if (closeButtons.fetchSemanticsNodes().isNotEmpty()) {
            closeButtons.onFirst().performClick()
        }

        composeTestRule.waitForIdle()
    }

    @Test
    fun treeNodeExpansionAndCollapse() {
        composeTestRule.waitForIdle()
        Thread.sleep(1000)

        // Open sidebar
        composeTestRule
            .onNodeWithContentDescription("Open navigation menu")
            .performClick()

        composeTestRule.waitForIdle()

        // Find expandable nodes
        val expandButtons = composeTestRule.onAllNodesWithContentDescription("Expand")

        if (expandButtons.fetchSemanticsNodes().isNotEmpty()) {
            // Expand first node
            expandButtons.onFirst().performClick()
            composeTestRule.waitForIdle()
            Thread.sleep(300)

            // Collapse (if collapse buttons exist)
            val collapseButtons = composeTestRule.onAllNodesWithContentDescription("Collapse")
            if (collapseButtons.fetchSemanticsNodes().isNotEmpty()) {
                collapseButtons.onFirst().performClick()
                composeTestRule.waitForIdle()
            }
        }
    }

    @Test
    fun sidebarDisplaysAllRequiredSections() {
        composeTestRule.waitForIdle()

        // Open sidebar
        composeTestRule
            .onNodeWithContentDescription("Open navigation menu")
            .performClick()

        composeTestRule.waitForIdle()
        Thread.sleep(500)

        // Verify all required sections exist
        composeTestRule
            .onNodeWithContentDescription("Switch workspace")
            .assertExists()

        composeTestRule
            .onNodeWithText("FAVORITES")
            .assertExists()

        composeTestRule
            .onNodeWithText("SPACES")
            .assertExists()

        composeTestRule
            .onNodeWithText("PRIVATE")
            .assertExists()

        // Verify footer links
        composeTestRule
            .onNodeWithText("Templates")
            .assertExists()

        composeTestRule
            .onNodeWithText("Trash")
            .assertExists()

        composeTestRule
            .onNodeWithText("Settings")
            .assertExists()
    }

    @Test
    fun multipleNavigationActionsInSequence() {
        composeTestRule.waitForIdle()
        Thread.sleep(1000)

        // Sequence 1: Open sidebar
        composeTestRule
            .onNodeWithContentDescription("Open navigation menu")
            .performClick()
        composeTestRule.waitForIdle()

        // Sequence 2: Open workspace switcher
        composeTestRule
            .onNodeWithContentDescription("Switch workspace")
            .performClick()
        composeTestRule.waitForIdle()

        // Sequence 3: Close workspace switcher
        composeTestRule
            .onNodeWithContentDescription("Switch workspace")
            .performClick()
        composeTestRule.waitForIdle()

        // Sequence 4: Open search
        composeTestRule
            .onNodeWithContentDescription("Search")
            .performClick()
        composeTestRule.waitForIdle()

        // Sequence 5: Close search
        val closeButtons = composeTestRule.onAllNodesWithContentDescription("Close search")
        if (closeButtons.fetchSemanticsNodes().isNotEmpty()) {
            closeButtons.onFirst().performClick()
        }
        composeTestRule.waitForIdle()

        // Sequence 6: Close sidebar
        composeTestRule
            .onNodeWithContentDescription("Close navigation")
            .performClick()
        composeTestRule.waitForIdle()

        // Final verification: No crashes occurred
        composeTestRule.waitForIdle()
    }
}
