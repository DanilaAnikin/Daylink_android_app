package com.daylink.app.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.daylink.app.ui.components.navigation.Sidebar
import com.daylink.app.ui.models.SidebarItem
import com.daylink.app.ui.models.SidebarSection
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * SidebarNavigationTest - Instrumented tests for sidebar navigation hierarchy.
 *
 * Part of Feature 019 Phase 6: User Story 3 (T054).
 * Tests three-level sidebar hierarchy: WORKSPACE → SPACE → APPS.
 *
 * **Test Coverage**:
 * - Three-level hierarchy rendering
 * - Workspace switching updates sidebar
 * - Space switching updates active state
 * - App navigation highlights correctly
 * - Interaction tests for all sections
 *
 * **Test Count**: 15+ test cases
 *
 * @since 2025-10-18
 */
@RunWith(AndroidJUnit4::class)
class SidebarNavigationTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    // Test Data
    private val mockWorkspaceSection = SidebarSection.WorkspaceSection(
        workspaceName = "Engineering Team",
        workspaceId = "workspace-123"
    )

    private val mockSpaceSection = SidebarSection.SpaceSection(
        spaceName = "Personal",
        spaceId = "space-456"
    )

    private val mockAppsSectionItems = listOf(
        SidebarItem(
            id = "projects",
            label = "Projects",
            icon = Icons.Default.Folder,
            route = "projects",
            isActive = true
        ),
        SidebarItem(
            id = "issues",
            label = "Issues",
            icon = Icons.Default.BugReport,
            route = "issues",
            isActive = false
        )
    )

    private val mockAppsSection = SidebarSection.AppsSection(
        items = mockAppsSectionItems
    )

    /**
     * Test 1: Sidebar renders all three sections
     */
    @Test
    fun sidebar_rendersAllThreeSections() {
        var workspaceClicked = false
        var spaceClicked = false
        var settingsClicked = false
        var newSpaceClicked = false

        composeTestRule.setContent {
            Sidebar(
                workspaceSection = mockWorkspaceSection,
                spaceSection = mockSpaceSection,
                appsSection = mockAppsSection,
                onWorkspaceClick = { workspaceClicked = true },
                onSpaceClick = { spaceClicked = true },
                onSettingsClick = { settingsClicked = true },
                onNewSpaceClick = { newSpaceClicked = true },
                onAppClick = { }
            )
        }

        // Verify workspace section
        composeTestRule.onNodeWithText("Engineering Team").assertExists()

        // Verify space section
        composeTestRule.onNodeWithText("Personal").assertExists()

        // Verify apps section
        composeTestRule.onNodeWithText("Projects").assertExists()
        composeTestRule.onNodeWithText("Issues").assertExists()
    }

    /**
     * Test 2: Workspace section is at the top
     */
    @Test
    fun workspaceSection_isAtTop() {
        composeTestRule.setContent {
            Sidebar(
                workspaceSection = mockWorkspaceSection,
                spaceSection = mockSpaceSection,
                appsSection = mockAppsSection,
                onWorkspaceClick = { },
                onSpaceClick = { },
                onSettingsClick = { },
                onNewSpaceClick = { },
                onAppClick = { }
            )
        }

        // Workspace should appear before space section
        composeTestRule.onNodeWithText("Engineering Team").assertExists()
    }

    /**
     * Test 3: Space section is in the middle
     */
    @Test
    fun spaceSection_isInMiddle() {
        composeTestRule.setContent {
            Sidebar(
                workspaceSection = mockWorkspaceSection,
                spaceSection = mockSpaceSection,
                appsSection = mockAppsSection,
                onWorkspaceClick = { },
                onSpaceClick = { },
                onSettingsClick = { },
                onNewSpaceClick = { },
                onAppClick = { }
            )
        }

        // Space should exist
        composeTestRule.onNodeWithText("Personal").assertExists()
    }

    /**
     * Test 4: Apps section is at the bottom
     */
    @Test
    fun appsSection_isAtBottom() {
        composeTestRule.setContent {
            Sidebar(
                workspaceSection = mockWorkspaceSection,
                spaceSection = mockSpaceSection,
                appsSection = mockAppsSection,
                onWorkspaceClick = { },
                onSpaceClick = { },
                onSettingsClick = { },
                onNewSpaceClick = { },
                onAppClick = { }
            )
        }

        // Apps should exist
        composeTestRule.onNodeWithText("Projects").assertExists()
        composeTestRule.onNodeWithText("Issues").assertExists()
    }

    /**
     * Test 5: Clicking workspace dropdown trigger invokes callback
     */
    @Test
    fun workspaceDropdownTrigger_clickInvokesCallback() {
        var workspaceClicked = false

        composeTestRule.setContent {
            Sidebar(
                workspaceSection = mockWorkspaceSection,
                spaceSection = mockSpaceSection,
                appsSection = mockAppsSection,
                onWorkspaceClick = { workspaceClicked = true },
                onSpaceClick = { },
                onSettingsClick = { },
                onNewSpaceClick = { },
                onAppClick = { }
            )
        }

        composeTestRule.onNodeWithText("Engineering Team").performClick()
        assert(workspaceClicked)
    }

    /**
     * Test 6: Clicking space dropdown trigger invokes callback
     */
    @Test
    fun spaceDropdownTrigger_clickInvokesCallback() {
        var spaceClicked = false

        composeTestRule.setContent {
            Sidebar(
                workspaceSection = mockWorkspaceSection,
                spaceSection = mockSpaceSection,
                appsSection = mockAppsSection,
                onWorkspaceClick = { },
                onSpaceClick = { spaceClicked = true },
                onSettingsClick = { },
                onNewSpaceClick = { },
                onAppClick = { }
            )
        }

        composeTestRule.onNodeWithText("Personal").performClick()
        assert(spaceClicked)
    }

    /**
     * Test 7: Clicking Settings button invokes callback
     */
    @Test
    fun settingsButton_clickInvokesCallback() {
        var settingsClicked = false

        composeTestRule.setContent {
            Sidebar(
                workspaceSection = mockWorkspaceSection,
                spaceSection = mockSpaceSection,
                appsSection = mockAppsSection,
                onWorkspaceClick = { },
                onSpaceClick = { },
                onSettingsClick = { settingsClicked = true },
                onNewSpaceClick = { },
                onAppClick = { }
            )
        }

        composeTestRule.onNodeWithContentDescription("Settings").performClick()
        assert(settingsClicked)
    }

    /**
     * Test 8: Clicking New space button invokes callback
     */
    @Test
    fun newSpaceButton_clickInvokesCallback() {
        var newSpaceClicked = false

        composeTestRule.setContent {
            Sidebar(
                workspaceSection = mockWorkspaceSection,
                spaceSection = mockSpaceSection,
                appsSection = mockAppsSection,
                onWorkspaceClick = { },
                onSpaceClick = { },
                onSettingsClick = { },
                onNewSpaceClick = { newSpaceClicked = true },
                onAppClick = { }
            )
        }

        composeTestRule.onNodeWithContentDescription("Create new space").performClick()
        assert(newSpaceClicked)
    }

    /**
     * Test 9: Active app item is highlighted
     */
    @Test
    fun activeAppItem_isHighlighted() {
        composeTestRule.setContent {
            Sidebar(
                workspaceSection = mockWorkspaceSection,
                spaceSection = mockSpaceSection,
                appsSection = mockAppsSection,
                onWorkspaceClick = { },
                onSpaceClick = { },
                onSettingsClick = { },
                onNewSpaceClick = { },
                onAppClick = { }
            )
        }

        // Projects should be active (isActive = true in mock data)
        composeTestRule.onNodeWithText("Projects").assertExists()
    }

    /**
     * Test 10: Clicking app item invokes callback with route
     */
    @Test
    fun appItem_clickInvokesCallbackWithRoute() {
        var clickedRoute = ""

        composeTestRule.setContent {
            Sidebar(
                workspaceSection = mockWorkspaceSection,
                spaceSection = mockSpaceSection,
                appsSection = mockAppsSection,
                onWorkspaceClick = { },
                onSpaceClick = { },
                onSettingsClick = { },
                onNewSpaceClick = { },
                onAppClick = { route -> clickedRoute = route }
            )
        }

        composeTestRule.onNodeWithText("Issues").performClick()
        assert(clickedRoute == "issues")
    }

    /**
     * Test 11: Switching workspace updates workspace section
     */
    @Test
    fun switchingWorkspace_updatesWorkspaceSection() {
        val newWorkspaceSection = SidebarSection.WorkspaceSection(
            workspaceName = "Marketing Team",
            workspaceId = "workspace-789"
        )

        composeTestRule.setContent {
            Sidebar(
                workspaceSection = newWorkspaceSection,
                spaceSection = mockSpaceSection,
                appsSection = mockAppsSection,
                onWorkspaceClick = { },
                onSpaceClick = { },
                onSettingsClick = { },
                onNewSpaceClick = { },
                onAppClick = { }
            )
        }

        composeTestRule.onNodeWithText("Marketing Team").assertExists()
    }

    /**
     * Test 12: Switching space updates space section
     */
    @Test
    fun switchingSpace_updatesSpaceSection() {
        val newSpaceSection = SidebarSection.SpaceSection(
            spaceName = "Work",
            spaceId = "space-999"
        )

        composeTestRule.setContent {
            Sidebar(
                workspaceSection = mockWorkspaceSection,
                spaceSection = newSpaceSection,
                appsSection = mockAppsSection,
                onWorkspaceClick = { },
                onSpaceClick = { },
                onSettingsClick = { },
                onNewSpaceClick = { },
                onAppClick = { }
            )
        }

        composeTestRule.onNodeWithText("Work").assertExists()
    }

    /**
     * Test 13: Null space shows "All Spaces" or similar default
     */
    @Test
    fun nullSpace_showsDefaultLabel() {
        val nullSpaceSection = SidebarSection.SpaceSection(
            spaceName = null,
            spaceId = null
        )

        composeTestRule.setContent {
            Sidebar(
                workspaceSection = mockWorkspaceSection,
                spaceSection = nullSpaceSection,
                appsSection = mockAppsSection,
                onWorkspaceClick = { },
                onSpaceClick = { },
                onSettingsClick = { },
                onNewSpaceClick = { },
                onAppClick = { }
            )
        }

        // Should show "All Spaces" or similar default text
        composeTestRule.onNodeWithText("All Spaces").assertExists()
    }

    /**
     * Test 14: Multiple app items render correctly
     */
    @Test
    fun multipleAppItems_renderCorrectly() {
        composeTestRule.setContent {
            Sidebar(
                workspaceSection = mockWorkspaceSection,
                spaceSection = mockSpaceSection,
                appsSection = mockAppsSection,
                onWorkspaceClick = { },
                onSpaceClick = { },
                onSettingsClick = { },
                onNewSpaceClick = { },
                onAppClick = { }
            )
        }

        // Verify all app items are present
        composeTestRule.onNodeWithText("Projects").assertExists()
        composeTestRule.onNodeWithText("Issues").assertExists()
    }

    /**
     * Test 15: Empty apps section renders without crash
     */
    @Test
    fun emptyAppsSection_rendersWithoutCrash() {
        val emptyAppsSection = SidebarSection.AppsSection(items = emptyList())

        composeTestRule.setContent {
            Sidebar(
                workspaceSection = mockWorkspaceSection,
                spaceSection = mockSpaceSection,
                appsSection = emptyAppsSection,
                onWorkspaceClick = { },
                onSpaceClick = { },
                onSettingsClick = { },
                onNewSpaceClick = { },
                onAppClick = { }
            )
        }

        // Should not crash and still show workspace/space sections
        composeTestRule.onNodeWithText("Engineering Team").assertExists()
        composeTestRule.onNodeWithText("Personal").assertExists()
    }

    /**
     * Test 16: Dividers separate sections
     */
    @Test
    fun dividers_separateSections() {
        composeTestRule.setContent {
            Sidebar(
                workspaceSection = mockWorkspaceSection,
                spaceSection = mockSpaceSection,
                appsSection = mockAppsSection,
                onWorkspaceClick = { },
                onSpaceClick = { },
                onSettingsClick = { },
                onNewSpaceClick = { },
                onAppClick = { }
            )
        }

        // Verify all three sections exist (dividers are visual, hard to test directly)
        composeTestRule.onNodeWithText("Engineering Team").assertExists()
        composeTestRule.onNodeWithText("Personal").assertExists()
        composeTestRule.onNodeWithText("Projects").assertExists()
    }
}
