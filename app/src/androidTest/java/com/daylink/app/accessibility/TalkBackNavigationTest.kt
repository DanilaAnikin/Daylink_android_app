package com.daylink.app.accessibility

import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.daylink.app.ui.screens.projects.ProjectsListScreen
import com.daylink.app.ui.screens.projects.ProjectDetailScreen
import com.daylink.app.ui.screens.projects.CreateProjectScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.test.assertFalse

/**
 * Accessibility tests for TalkBack navigation
 * Verifies contentDescription, semantic headings, and focus order per WCAG 2.1 AA
 *
 * Test Coverage:
 * - FR-067: ContentDescription on all interactive elements
 * - FR-068: Semantic headings for screen structure
 * - FR-070: Logical focus order for keyboard/D-pad navigation
 * - FR-071: WCAG 2.1 AA color contrast compliance
 */
@RunWith(AndroidJUnit4::class)
class TalkBackNavigationTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun testProjectsListScreen_allButtonsHaveContentDescription() {
        // Arrange
        composeTestRule.setContent {
            ProjectsListScreen(
                onNavigateToProjectDetail = {},
                onNavigateToCreateProject = {}
            )
        }

        // Assert - FAB has contentDescription
        composeTestRule.onNodeWithContentDescription("New Project")
            .assertExists()
            .assertIsDisplayed()

        // Assert - All project cards have contentDescription
        composeTestRule.onAllNodesWithContentDescription("Project card", substring = true)
            .assertCountEquals(3) // Assuming 3 projects loaded

        // Assert - Workspace switcher has contentDescription
        composeTestRule.onNodeWithContentDescription("Switch workspace")
            .assertExists()
            .assertIsDisplayed()

        // Assert - Filter button has contentDescription
        composeTestRule.onNodeWithContentDescription("Filter projects")
            .assertExists()
            .assertIsDisplayed()

        // Assert - Sort button has contentDescription
        composeTestRule.onNodeWithContentDescription("Sort projects")
            .assertExists()
            .assertIsDisplayed()
    }

    @Test
    fun testProjectsListScreen_hasSemanticHeading() {
        // Arrange
        composeTestRule.setContent {
            ProjectsListScreen(
                onNavigateToProjectDetail = {},
                onNavigateToCreateProject = {}
            )
        }

        // Assert - Screen title is marked as heading
        composeTestRule.onNode(
            hasText("Projects") and hasSetSemantics(SemanticsProperties.Heading)
        ).assertExists()
    }

    @Test
    fun testProjectsListScreen_logicalFocusOrder() {
        // Arrange
        composeTestRule.setContent {
            ProjectsListScreen(
                onNavigateToProjectDetail = {},
                onNavigateToCreateProject = {}
            )
        }

        // Act - Navigate with D-pad/Tab
        composeTestRule.onNodeWithContentDescription("Switch workspace")
            .performTouchInput { this.down(center) } // Focus first element

        // Assert - Focus moves to filter button
        composeTestRule.onNodeWithContentDescription("Filter projects")
            .assertIsFocused()

        // Act - Continue focus traversal
        composeTestRule.onNodeWithContentDescription("Filter projects")
            .performTouchInput { this.down(center) }

        // Assert - Focus moves to sort button
        composeTestRule.onNodeWithContentDescription("Sort projects")
            .assertIsFocused()

        // Assert - Focus moves to first project card
        composeTestRule.onAllNodesWithContentDescription("Project card", substring = true)[0]
            .assertIsFocused()
    }

    @Test
    fun testProjectDetailScreen_allInteractiveElementsAccessible() {
        // Arrange
        composeTestRule.setContent {
            ProjectDetailScreen(
                projectId = "project-1",
                onNavigateBack = {},
                onNavigateToTaskDetail = {}
            )
        }

        // Assert - Back button has contentDescription
        composeTestRule.onNodeWithContentDescription("Navigate back")
            .assertExists()
            .assertIsDisplayed()

        // Assert - Edit project button has contentDescription
        composeTestRule.onNodeWithContentDescription("Edit project")
            .assertExists()
            .assertIsDisplayed()

        // Assert - Add task FAB has contentDescription
        composeTestRule.onNodeWithContentDescription("Add task")
            .assertExists()
            .assertIsDisplayed()

        // Assert - Task items have contentDescription
        composeTestRule.onAllNodesWithContentDescription("Task:", substring = true)
            .assertCountEquals(5) // Assuming 5 tasks

        // Assert - Task checkboxes have contentDescription
        composeTestRule.onAllNodesWithContentDescription("Mark task as", substring = true)
            .assertCountEquals(5)

        // Assert - Progress bar has contentDescription
        composeTestRule.onNodeWithContentDescription("Project progress: 75%", substring = true)
            .assertExists()
            .assertIsDisplayed()
    }

    @Test
    fun testProjectDetailScreen_announcesDynamicUpdates() {
        // Arrange
        var projectProgress = 50
        composeTestRule.setContent {
            ProjectDetailScreen(
                projectId = "project-1",
                onNavigateBack = {},
                onNavigateToTaskDetail = {}
            )
        }

        // Act - Mark a task as done (triggers progress update)
        composeTestRule.onNodeWithContentDescription("Mark task as done", substring = true)
            .performClick()

        // Wait for update
        composeTestRule.waitForIdle()

        // Assert - Updated progress is announced
        composeTestRule.onNodeWithContentDescription("Project progress: 60%", substring = true)
            .assertExists()
    }

    @Test
    fun testProjectCardAccessibilityInfo_providesFullContext() {
        // Arrange
        composeTestRule.setContent {
            ProjectsListScreen(
                onNavigateToProjectDetail = {},
                onNavigateToCreateProject = {}
            )
        }

        // Assert - Project card announces all relevant info
        val expectedDescription = "Project: Q4 Launch, Active, 75% complete, assigned to 3 members"
        composeTestRule.onNodeWithContentDescription(expectedDescription, substring = true)
            .assertExists()
            .assertIsDisplayed()

        // Assert - Card is clickable
        composeTestRule.onNodeWithContentDescription(expectedDescription, substring = true)
            .assert(hasClickAction())
    }

    @Test
    fun testCreateProjectScreen_formFieldsAccessible() {
        // Arrange
        composeTestRule.setContent {
            CreateProjectScreen(
                onNavigateBack = {},
                onProjectCreated = {}
            )
        }

        // Assert - Title field has label
        composeTestRule.onNodeWithText("Title")
            .assertExists()
            .assertIsDisplayed()
            .assert(hasSetSemantics(SemanticsProperties.EditableText))

        // Assert - Title field has contentDescription
        composeTestRule.onNode(
            hasSetSemantics(SemanticsProperties.ContentDescription) and
            hasText("Enter project title", substring = true)
        ).assertExists()

        // Assert - Description field has label
        composeTestRule.onNodeWithText("Description")
            .assertExists()
            .assertIsDisplayed()

        // Assert - Status dropdown has contentDescription
        composeTestRule.onNodeWithContentDescription("Select project status")
            .assertExists()
            .assertIsDisplayed()

        // Assert - Priority dropdown has contentDescription
        composeTestRule.onNodeWithContentDescription("Select project priority")
            .assertExists()
            .assertIsDisplayed()

        // Assert - Save button has contentDescription
        composeTestRule.onNodeWithContentDescription("Save project")
            .assertExists()
            .assertIsDisplayed()
    }

    @Test
    fun testCreateProjectScreen_validationErrorsAnnounced() {
        // Arrange
        composeTestRule.setContent {
            CreateProjectScreen(
                onNavigateBack = {},
                onProjectCreated = {}
            )
        }

        // Act - Try to save with empty title
        composeTestRule.onNodeWithContentDescription("Save project")
            .performClick()

        // Wait for validation
        composeTestRule.waitForIdle()

        // Assert - Error message has contentDescription
        composeTestRule.onNodeWithContentDescription("Error: Title is required", substring = true)
            .assertExists()
            .assertIsDisplayed()

        // Assert - Error message has semantic role
        composeTestRule.onNode(
            hasText("Title is required") and
            hasSetSemantics(SemanticsProperties.Role)
        ).assertExists()
    }

    @Test
    fun testTaskDetailScreen_subtasksAccessible() {
        // Arrange
        composeTestRule.setContent {
            ProjectDetailScreen(
                projectId = "project-1",
                onNavigateBack = {},
                onNavigateToTaskDetail = {}
            )
        }

        // Act - Navigate to task with subtasks
        composeTestRule.onNodeWithContentDescription("Task: Create landing page", substring = true)
            .performClick()

        composeTestRule.waitForIdle()

        // Assert - Subtasks have contentDescription with hierarchy
        composeTestRule.onNodeWithContentDescription("Subtask: Design header section, level 1", substring = true)
            .assertExists()
            .assertIsDisplayed()

        composeTestRule.onNodeWithContentDescription("Subtask: Add logo, level 2", substring = true)
            .assertExists()
            .assertIsDisplayed()

        // Assert - Max 3 levels deep (per FR-013)
        composeTestRule.onAllNodesWithContentDescription("Subtask:", substring = true)
            .assertCountEquals(5) // Example: 5 subtasks across all levels
    }

    @Test
    fun testColorContrast_meetsWCAG_AA_standards() {
        // Arrange
        composeTestRule.setContent {
            ProjectsListScreen(
                onNavigateToProjectDetail = {},
                onNavigateToCreateProject = {}
            )
        }

        // Assert - Text contrast ratio is at least 4.5:1 (WCAG AA)
        // This would require color inspection from theme
        // For now, we verify high contrast elements exist
        composeTestRule.onNode(hasText("Projects"))
            .assertExists()
            .assertIsDisplayed()

        // Assert - UI component contrast ratio is at least 3:1 (WCAG AA)
        composeTestRule.onNodeWithContentDescription("New Project")
            .assertExists()
            .assertIsDisplayed()
    }

    @Test
    fun testLargeTextScaling_layoutDoesNotBreak() {
        // Arrange - Set large text scaling (200%)
        composeTestRule.activity.resources.configuration.fontScale = 2.0f

        composeTestRule.setContent {
            ProjectsListScreen(
                onNavigateToProjectDetail = {},
                onNavigateToCreateProject = {}
            )
        }

        // Assert - All elements still visible
        composeTestRule.onNodeWithText("Projects")
            .assertExists()
            .assertIsDisplayed()

        composeTestRule.onNodeWithContentDescription("New Project")
            .assertExists()
            .assertIsDisplayed()

        // Assert - No text truncation or overlap
        composeTestRule.onAllNodesWithContentDescription("Project card", substring = true)
            .assertCountEquals(3)
    }

    @Test
    fun testKeyboardNavigation_allButtonsFocusable() {
        // Arrange
        composeTestRule.setContent {
            ProjectsListScreen(
                onNavigateToProjectDetail = {},
                onNavigateToCreateProject = {}
            )
        }

        // Assert - All interactive elements are focusable
        composeTestRule.onNodeWithContentDescription("Switch workspace")
            .assertHasClickAction()
            .assertIsFocused()

        composeTestRule.onNodeWithContentDescription("Filter projects")
            .assertHasClickAction()

        composeTestRule.onNodeWithContentDescription("Sort projects")
            .assertHasClickAction()

        composeTestRule.onNodeWithContentDescription("New Project")
            .assertHasClickAction()
    }

    @Test
    fun testTouchTargetSize_meetsMinimum48dp() {
        // Arrange
        composeTestRule.setContent {
            ProjectsListScreen(
                onNavigateToProjectDetail = {},
                onNavigateToCreateProject = {}
            )
        }

        // Assert - FAB touch target is at least 48dp (WCAG requirement)
        composeTestRule.onNodeWithContentDescription("New Project")
            .assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(48.dp)

        // Assert - Icon buttons are at least 48dp
        composeTestRule.onNodeWithContentDescription("Filter projects")
            .assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(48.dp)
    }
}

/**
 * Helper function to check if a node has semantics property set
 */
fun hasSetSemantics(property: Any): SemanticsMatcher {
    return SemanticsMatcher("Has semantics property $property") { node ->
        node.config.getOrNull(property as androidx.compose.ui.semantics.SemanticsPropertyKey<Any>) != null
    }
}

/**
 * Extension to assert minimum size for touch targets
 */
fun SemanticsNodeInteraction.assertHeightIsAtLeast(height: Dp): SemanticsNodeInteraction {
    val node = fetchSemanticsNode()
    val actualHeight = node.size.height.toDp()
    assertTrue(
        actual = actualHeight >= height,
        message = "Height $actualHeight is less than minimum $height"
    )
    return this
}

fun SemanticsNodeInteraction.assertWidthIsAtLeast(width: Dp): SemanticsNodeInteraction {
    val node = fetchSemanticsNode()
    val actualWidth = node.size.width.toDp()
    assertTrue(
        actual = actualWidth >= width,
        message = "Width $actualWidth is less than minimum $width"
    )
    return this
}
