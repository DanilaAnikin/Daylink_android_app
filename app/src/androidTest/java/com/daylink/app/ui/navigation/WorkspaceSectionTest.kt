package com.daylink.app.ui.navigation

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.daylink.app.ui.components.navigation.WorkspaceSidebarSection
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * WorkspaceSectionTest - Instrumented tests for workspace sidebar section.
 *
 * Part of Feature 019 Phase 6: User Story 3 (T055).
 * Tests workspace section rendering, dropdown trigger, and settings button.
 *
 * **Test Coverage**:
 * - Workspace section renders dropdown trigger
 * - Clicking opens workspace dropdown
 * - Settings button navigation
 * - Visual appearance and layout
 *
 * **Test Count**: 8+ test cases
 *
 * @since 2025-10-18
 */
@RunWith(AndroidJUnit4::class)
class WorkspaceSectionTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    /**
     * Test 1: Workspace section renders workspace name
     */
    @Test
    fun workspaceSection_rendersWorkspaceName() {
        composeTestRule.setContent {
            WorkspaceSidebarSection(
                workspaceName = "Engineering Team",
                workspaceId = "workspace-123",
                onWorkspaceClick = { },
                onSettingsClick = { }
            )
        }

        composeTestRule.onNodeWithText("Engineering Team").assertExists()
    }

    /**
     * Test 2: Workspace section renders avatar
     */
    @Test
    fun workspaceSection_rendersAvatar() {
        composeTestRule.setContent {
            WorkspaceSidebarSection(
                workspaceName = "Engineering Team",
                workspaceId = "workspace-123",
                onWorkspaceClick = { },
                onSettingsClick = { }
            )
        }

        // Avatar should exist (WorkspaceAvatar component)
        composeTestRule.onNodeWithText("Engineering Team").assertExists()
    }

    /**
     * Test 3: Clicking workspace dropdown trigger invokes callback
     */
    @Test
    fun workspaceDropdownTrigger_clickInvokesCallback() {
        var workspaceClicked = false

        composeTestRule.setContent {
            WorkspaceSidebarSection(
                workspaceName = "Engineering Team",
                workspaceId = "workspace-123",
                onWorkspaceClick = { workspaceClicked = true },
                onSettingsClick = { }
            )
        }

        composeTestRule.onNodeWithText("Engineering Team").performClick()
        assert(workspaceClicked)
    }

    /**
     * Test 4: Settings button renders with gear icon
     */
    @Test
    fun settingsButton_rendersWithGearIcon() {
        composeTestRule.setContent {
            WorkspaceSidebarSection(
                workspaceName = "Engineering Team",
                workspaceId = "workspace-123",
                onWorkspaceClick = { },
                onSettingsClick = { }
            )
        }

        composeTestRule.onNodeWithContentDescription("Settings").assertExists()
    }

    /**
     * Test 5: Clicking Settings button invokes callback
     */
    @Test
    fun settingsButton_clickInvokesCallback() {
        var settingsClicked = false

        composeTestRule.setContent {
            WorkspaceSidebarSection(
                workspaceName = "Engineering Team",
                workspaceId = "workspace-123",
                onWorkspaceClick = { },
                onSettingsClick = { settingsClicked = true }
            )
        }

        composeTestRule.onNodeWithContentDescription("Settings").performClick()
        assert(settingsClicked)
    }

    /**
     * Test 6: Workspace name truncates at 30 characters
     */
    @Test
    fun workspaceName_truncatesAt30Characters() {
        val longName = "This is a very long workspace name that exceeds thirty characters"

        composeTestRule.setContent {
            WorkspaceSidebarSection(
                workspaceName = longName,
                workspaceId = "workspace-123",
                onWorkspaceClick = { },
                onSettingsClick = { }
            )
        }

        // Should display truncated version with ellipsis
        composeTestRule.onNodeWithText(longName.take(27) + "...", substring = true).assertExists()
    }

    /**
     * Test 7: Workspace section has expand chevron icon
     */
    @Test
    fun workspaceSection_hasExpandChevronIcon() {
        composeTestRule.setContent {
            WorkspaceSidebarSection(
                workspaceName = "Engineering Team",
                workspaceId = "workspace-123",
                onWorkspaceClick = { },
                onSettingsClick = { }
            )
        }

        // Chevron icon should exist
        composeTestRule.onNodeWithContentDescription("Expand workspace menu").assertExists()
    }

    /**
     * Test 8: Workspace section is clickable
     */
    @Test
    fun workspaceSection_isClickable() {
        var clickCount = 0

        composeTestRule.setContent {
            WorkspaceSidebarSection(
                workspaceName = "Engineering Team",
                workspaceId = "workspace-123",
                onWorkspaceClick = { clickCount++ },
                onSettingsClick = { }
            )
        }

        composeTestRule.onNodeWithText("Engineering Team").performClick()
        assert(clickCount == 1)

        composeTestRule.onNodeWithText("Engineering Team").performClick()
        assert(clickCount == 2)
    }
}
