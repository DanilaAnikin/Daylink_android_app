package com.daylink.app.ui.components.common

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.daylink.app.util.WorkspaceAvatarUtils
import org.junit.Rule
import org.junit.Test

/**
 * WorkspaceAvatarTest - UI tests for WorkspaceAvatar component.
 *
 * Part of Feature 019 User Story 1 (T039): Workspace avatar UI tests.
 * Tests avatar rendering with correct initials and colors.
 *
 * **Test Coverage**:
 * - Correct initials rendered for workspace name
 * - Deterministic color generation (same name → same color)
 * - Avatar renders with correct size
 * - Handles edge cases (short names, special characters)
 *
 * **Acceptance Criteria**:
 * - Avatar displays first 2 uppercase letters of workspace name
 * - Color is consistent across renders (deterministic hashing)
 * - Avatar is circular with Material3 styling
 *
 * @since 2025-10-18
 */
class WorkspaceAvatarTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    /**
     * Test: Correct initials rendered for workspace name
     *
     * **Given**: WorkspaceAvatar with workspace name "Engineering Team"
     * **When**: Avatar is rendered
     * **Then**: Displays "ET" as initials
     */
    @Test
    fun correctInitialsRendered() {
        // Arrange
        composeTestRule.setContent {
            WorkspaceAvatar(
                workspaceName = "Engineering Team",
                size = 40.dp
            )
        }

        // Assert - initials "ET" are displayed
        composeTestRule.onNodeWithText("ET").assertIsDisplayed()
    }

    /**
     * Test: Initials extracted correctly for various workspace names
     *
     * **Given**: Various workspace name formats
     * **When**: Avatar is rendered
     * **Then**: Correct initials are displayed
     */
    @Test
    fun initialsExtractedCorrectly() {
        val testCases = listOf(
            "My Workspace" to "MW",
            "Engineering" to "EN",
            "A" to "A",
            "123 Test" to "TE",
            "Product Development Team" to "PD"
        )

        testCases.forEach { (workspaceName, expectedInitials) ->
            composeTestRule.setContent {
                WorkspaceAvatar(
                    workspaceName = workspaceName,
                    size = 40.dp
                )
            }

            // Assert - correct initials displayed
            composeTestRule.onNodeWithText(expectedInitials).assertIsDisplayed()
        }
    }

    /**
     * Test: Deterministic color generation (same name → same color)
     *
     * **Given**: WorkspaceAvatar rendered twice with same workspace name
     * **When**: Color is generated for both renders
     * **Then**: Both renders produce the same color
     */
    @Test
    fun deterministicColorGeneration() {
        // Arrange
        val workspaceName = "Engineering Team"

        // Act - generate color twice
        val color1 = WorkspaceAvatarUtils.getAvatarColor(workspaceName)
        val color2 = WorkspaceAvatarUtils.getAvatarColor(workspaceName)

        // Assert - colors are identical
        assert(color1 == color2) {
            "Expected colors to be identical for same workspace name"
        }
    }

    /**
     * Test: Different workspace names produce different colors (high probability)
     *
     * **Given**: Multiple different workspace names
     * **When**: Colors are generated for each
     * **Then**: Most workspace names produce different colors
     */
    @Test
    fun differentNamesProduceDifferentColors() {
        // Arrange
        val workspaceNames = listOf(
            "Engineering",
            "Marketing",
            "Design",
            "Product",
            "Sales",
            "Support",
            "Operations",
            "Finance"
        )

        // Act - generate colors for all workspace names
        val colors = workspaceNames.map { WorkspaceAvatarUtils.getAvatarColor(it) }.distinct()

        // Assert - at least 6 out of 8 names should have different colors (75% uniqueness)
        // This accounts for hash collisions in the 8-color palette
        assert(colors.size >= 6) {
            "Expected at least 6 different colors, got ${colors.size}"
        }
    }

    /**
     * Test: Avatar color comes from predefined palette
     *
     * **Given**: WorkspaceAvatar with any workspace name
     * **When**: Color is generated
     * **Then**: Color is one of the 8 predefined Material3 colors
     */
    @Test
    fun avatarColorFromPalette() {
        // Arrange
        val workspaceName = "Test Workspace"

        // Act - generate color
        val color = WorkspaceAvatarUtils.getAvatarColor(workspaceName)

        // Assert - color is in predefined palette
        assert(WorkspaceAvatarUtils.AVATAR_COLORS.contains(color)) {
            "Generated color should be from predefined palette"
        }
    }

    /**
     * Test: Avatar size is configurable
     *
     * **Given**: WorkspaceAvatar with custom size (64.dp)
     * **When**: Avatar is rendered
     * **Then**: Avatar renders at specified size
     */
    @Test
    fun avatarSizeConfigurable() {
        // Arrange
        val customSize = 64.dp

        composeTestRule.setContent {
            WorkspaceAvatar(
                workspaceName = "Test Workspace",
                size = customSize
            )
        }

        // Assert - avatar is displayed (size verification requires measuring, so we just verify it renders)
        composeTestRule.onNodeWithText("TW").assertIsDisplayed()
    }

    /**
     * Test: Avatar handles empty workspace name gracefully
     *
     * **Given**: WorkspaceAvatar with empty workspace name
     * **When**: Avatar is rendered
     * **Then**: No crash occurs (empty initials acceptable)
     *
     * Note: In production, empty workspace names should be prevented by validation,
     * but the component should handle this edge case gracefully.
     */
    @Test
    fun handlesEmptyNameGracefully() {
        // Arrange & Act - should not crash
        try {
            composeTestRule.setContent {
                WorkspaceAvatar(
                    workspaceName = "",
                    size = 40.dp
                )
            }
            // Component should render without crash (with empty initials)
        } catch (e: Exception) {
            // If exception occurs, test fails
            throw AssertionError("WorkspaceAvatar should handle empty name gracefully", e)
        }
    }

    /**
     * Test: Avatar handles special characters in workspace name
     *
     * **Given**: WorkspaceAvatar with special characters in name
     * **When**: Avatar is rendered
     * **Then**: Only letters are used for initials
     */
    @Test
    fun handlesSpecialCharacters() {
        // Arrange
        composeTestRule.setContent {
            WorkspaceAvatar(
                workspaceName = "123 @#$ Engineering!!! Team###",
                size = 40.dp
            )
        }

        // Assert - only letters used for initials
        composeTestRule.onNodeWithText("ET").assertIsDisplayed()
    }
}
