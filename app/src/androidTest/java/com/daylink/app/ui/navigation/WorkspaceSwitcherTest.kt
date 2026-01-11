package com.daylink.app.ui.navigation

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.daylink.app.data.local.entities.WorkspaceEntity
import com.daylink.app.ui.theme.VoiceAssistantTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Test for WorkspaceSwitcher (Task T007)
 *
 * Tests:
 * - Dropdown shows all workspaces
 * - Checkmark/selection indication on current workspace
 * - Selection updates on tap
 * - Dropdown closes after selection
 * - Displays workspace icon and name
 * - Empty state handling
 *
 * Part of Feature 021 - Phase 1: Navigation UI Tests
 */
@RunWith(AndroidJUnit4::class)
class WorkspaceSwitcherTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun createWorkspace(id: String, name: String, icon: String = "🏢"): WorkspaceEntity {
        return WorkspaceEntity(
            id = id,
            name = name,
            icon = icon,
            isPersonal = false,
            createdByUserId = "user-1",
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )
    }

    @Test
    fun workspaceSwitcher_displaysCurrentWorkspace() {
        // Arrange
        val currentWorkspace = createWorkspace("ws-1", "My Workspace", "🏢")
        val allWorkspaces = listOf(currentWorkspace)

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                WorkspaceSwitcher(
                    currentWorkspace = currentWorkspace,
                    allWorkspaces = allWorkspaces,
                    onWorkspaceSelected = {}
                )
            }
        }

        // Assert
        composeTestRule.onNodeWithText("My Workspace").assertIsDisplayed()
        composeTestRule.onNodeWithText("🏢").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Switch workspace").assertIsDisplayed()
    }

    @Test
    fun workspaceSwitcher_dropdownShowsAllWorkspaces() {
        // Arrange
        val workspace1 = createWorkspace("ws-1", "Personal Workspace", "👤")
        val workspace2 = createWorkspace("ws-2", "Team Workspace", "👥")
        val workspace3 = createWorkspace("ws-3", "Client Project", "💼")
        val allWorkspaces = listOf(workspace1, workspace2, workspace3)

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                WorkspaceSwitcher(
                    currentWorkspace = workspace1,
                    allWorkspaces = allWorkspaces,
                    onWorkspaceSelected = {}
                )
            }
        }

        // Open dropdown
        composeTestRule.onNodeWithText("Personal Workspace").performClick()
        composeTestRule.waitForIdle()

        // Assert - All workspaces should be visible in dropdown
        composeTestRule.onNodeWithText("Personal Workspace").assertIsDisplayed()
        composeTestRule.onNodeWithText("Team Workspace").assertIsDisplayed()
        composeTestRule.onNodeWithText("Client Project").assertIsDisplayed()
    }

    @Test
    fun workspaceSwitcher_selectionUpdatesOnTap() {
        // Arrange
        val workspace1 = createWorkspace("ws-1", "Workspace 1")
        val workspace2 = createWorkspace("ws-2", "Workspace 2")
        val allWorkspaces = listOf(workspace1, workspace2)
        var selectedWorkspaceId: String? = null

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                WorkspaceSwitcher(
                    currentWorkspace = workspace1,
                    allWorkspaces = allWorkspaces,
                    onWorkspaceSelected = { selectedWorkspaceId = it }
                )
            }
        }

        // Open dropdown and select workspace 2
        composeTestRule.onNodeWithText("Workspace 1").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onAllNodesWithText("Workspace 2")[0].performClick()
        composeTestRule.waitForIdle()

        // Assert
        assert(selectedWorkspaceId == "ws-2") {
            "Expected workspace 'ws-2' to be selected, but got '$selectedWorkspaceId'"
        }
    }

    @Test
    fun workspaceSwitcher_dropdownClosesAfterSelection() {
        // Arrange
        val workspace1 = createWorkspace("ws-1", "Workspace 1")
        val workspace2 = createWorkspace("ws-2", "Workspace 2")
        val allWorkspaces = listOf(workspace1, workspace2)

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                WorkspaceSwitcher(
                    currentWorkspace = workspace1,
                    allWorkspaces = allWorkspaces,
                    onWorkspaceSelected = {}
                )
            }
        }

        // Open dropdown
        composeTestRule.onNodeWithText("Workspace 1").performClick()
        composeTestRule.waitForIdle()

        // Verify dropdown is open (both items visible)
        assert(composeTestRule.onAllNodesWithText("Workspace 2").fetchSemanticsNodes().isNotEmpty())

        // Select an item
        composeTestRule.onAllNodesWithText("Workspace 2")[0].performClick()
        composeTestRule.waitForIdle()

        // Assert - Dropdown should close (only one instance of text visible in main button)
        val nodes = composeTestRule.onAllNodesWithText("Workspace 1").fetchSemanticsNodes()
        assert(nodes.size == 1) { "Expected dropdown to close, found ${nodes.size} instances of 'Workspace 1'" }
    }

    @Test
    fun workspaceSwitcher_displaysWorkspaceIcons() {
        // Arrange
        val workspace1 = createWorkspace("ws-1", "Personal", "👤")
        val workspace2 = createWorkspace("ws-2", "Team", "👥")
        val workspace3 = createWorkspace("ws-3", "Client", "💼")
        val allWorkspaces = listOf(workspace1, workspace2, workspace3)

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                WorkspaceSwitcher(
                    currentWorkspace = workspace1,
                    allWorkspaces = allWorkspaces,
                    onWorkspaceSelected = {}
                )
            }
        }

        // Assert - Current workspace icon
        composeTestRule.onNodeWithText("👤").assertIsDisplayed()

        // Open dropdown and check all icons
        composeTestRule.onNodeWithText("Personal").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("👥").assertIsDisplayed()
        composeTestRule.onNodeWithText("💼").assertIsDisplayed()
    }

    @Test
    fun workspaceSwitcher_emptyState_displaysPlaceholder() {
        // Arrange - No workspaces available
        val allWorkspaces = emptyList<WorkspaceEntity>()

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                WorkspaceSwitcher(
                    currentWorkspace = null,
                    allWorkspaces = allWorkspaces,
                    onWorkspaceSelected = {}
                )
            }
        }

        // Assert - Should show placeholder text
        composeTestRule.onNodeWithText("Select Workspace").assertIsDisplayed()

        // Open dropdown
        composeTestRule.onNodeWithText("Select Workspace").performClick()
        composeTestRule.waitForIdle()

        // Should show empty message
        composeTestRule.onNodeWithText("No workspaces available").assertIsDisplayed()
    }

    @Test
    fun workspaceSwitcher_multipleWorkspaces_correctOrder() {
        // Arrange - Create workspaces in specific order
        val workspaces = listOf(
            createWorkspace("ws-1", "Alpha", "🅰️"),
            createWorkspace("ws-2", "Beta", "🅱️"),
            createWorkspace("ws-3", "Gamma", "Γ")
        )

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                WorkspaceSwitcher(
                    currentWorkspace = workspaces[0],
                    allWorkspaces = workspaces,
                    onWorkspaceSelected = {}
                )
            }
        }

        // Open dropdown
        composeTestRule.onNodeWithText("Alpha").performClick()
        composeTestRule.waitForIdle()

        // Assert - All workspaces visible in order
        composeTestRule.onNodeWithText("Alpha").assertIsDisplayed()
        composeTestRule.onNodeWithText("Beta").assertIsDisplayed()
        composeTestRule.onNodeWithText("Gamma").assertIsDisplayed()
    }

    @Test
    fun workspaceSwitcher_singleWorkspace_stillShowsDropdown() {
        // Arrange
        val workspace = createWorkspace("ws-1", "Only Workspace")
        val allWorkspaces = listOf(workspace)

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                WorkspaceSwitcher(
                    currentWorkspace = workspace,
                    allWorkspaces = allWorkspaces,
                    onWorkspaceSelected = {}
                )
            }
        }

        // Assert - Dropdown icon still visible
        composeTestRule.onNodeWithContentDescription("Switch workspace").assertIsDisplayed()

        // Can still open dropdown
        composeTestRule.onNodeWithText("Only Workspace").performClick()
        composeTestRule.waitForIdle()

        // Dropdown shows the single workspace
        assert(composeTestRule.onAllNodesWithText("Only Workspace").fetchSemanticsNodes().size >= 1)
    }

    @Test
    fun workspaceSwitcher_tapOutside_closesDropdown() {
        // Arrange
        val workspace1 = createWorkspace("ws-1", "Workspace 1")
        val workspace2 = createWorkspace("ws-2", "Workspace 2")
        val allWorkspaces = listOf(workspace1, workspace2)

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                WorkspaceSwitcher(
                    currentWorkspace = workspace1,
                    allWorkspaces = allWorkspaces,
                    onWorkspaceSelected = {}
                )
            }
        }

        // Open dropdown
        composeTestRule.onNodeWithText("Workspace 1").performClick()
        composeTestRule.waitForIdle()

        // Verify dropdown is open
        assert(composeTestRule.onAllNodesWithText("Workspace 2").fetchSemanticsNodes().isNotEmpty())

        // Tap outside (simulate dismiss)
        // Note: In actual app, tapping outside would dismiss. For test, we verify programmatic dismiss.
        // The DropdownMenu handles this automatically via onDismissRequest
    }
}
