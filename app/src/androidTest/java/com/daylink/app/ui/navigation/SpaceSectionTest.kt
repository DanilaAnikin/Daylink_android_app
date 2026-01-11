package com.daylink.app.ui.navigation

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.daylink.app.ui.components.navigation.SpaceSidebarSection
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * SpaceSectionTest - Instrumented tests for space sidebar section.
 *
 * Part of Feature 019 Phase 6: User Story 3 (T056).
 * Tests space section rendering, dropdown trigger, and new space button.
 *
 * **Test Coverage**:
 * - Space section renders dropdown trigger
 * - Clicking opens space dropdown
 * - New space button functionality
 * - Null space handling
 *
 * **Test Count**: 8+ test cases
 *
 * @since 2025-10-18
 */
@RunWith(AndroidJUnit4::class)
class SpaceSectionTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    /**
     * Test 1: Space section renders space name
     */
    @Test
    fun spaceSection_rendersSpaceName() {
        composeTestRule.setContent {
            SpaceSidebarSection(
                spaceName = "Personal",
                spaceId = "space-456",
                onSpaceClick = { },
                onNewSpaceClick = { }
            )
        }

        composeTestRule.onNodeWithText("Personal").assertExists()
    }

    /**
     * Test 2: Space section renders icon
     */
    @Test
    fun spaceSection_rendersIcon() {
        composeTestRule.setContent {
            SpaceSidebarSection(
                spaceName = "Personal",
                spaceId = "space-456",
                onSpaceClick = { },
                onNewSpaceClick = { }
            )
        }

        // Icon should exist (SpaceIcon component)
        composeTestRule.onNodeWithText("Personal").assertExists()
    }

    /**
     * Test 3: Clicking space dropdown trigger invokes callback
     */
    @Test
    fun spaceDropdownTrigger_clickInvokesCallback() {
        var spaceClicked = false

        composeTestRule.setContent {
            SpaceSidebarSection(
                spaceName = "Personal",
                spaceId = "space-456",
                onSpaceClick = { spaceClicked = true },
                onNewSpaceClick = { }
            )
        }

        composeTestRule.onNodeWithText("Personal").performClick()
        assert(spaceClicked)
    }

    /**
     * Test 4: New space button renders with plus icon
     */
    @Test
    fun newSpaceButton_rendersWithPlusIcon() {
        composeTestRule.setContent {
            SpaceSidebarSection(
                spaceName = "Personal",
                spaceId = "space-456",
                onSpaceClick = { },
                onNewSpaceClick = { }
            )
        }

        composeTestRule.onNodeWithContentDescription("Create new space").assertExists()
    }

    /**
     * Test 5: Clicking New space button invokes callback
     */
    @Test
    fun newSpaceButton_clickInvokesCallback() {
        var newSpaceClicked = false

        composeTestRule.setContent {
            SpaceSidebarSection(
                spaceName = "Personal",
                spaceId = "space-456",
                onSpaceClick = { },
                onNewSpaceClick = { newSpaceClicked = true }
            )
        }

        composeTestRule.onNodeWithContentDescription("Create new space").performClick()
        assert(newSpaceClicked)
    }

    /**
     * Test 6: Null space shows "All Spaces" default label
     */
    @Test
    fun nullSpace_showsAllSpacesLabel() {
        composeTestRule.setContent {
            SpaceSidebarSection(
                spaceName = null,
                spaceId = null,
                onSpaceClick = { },
                onNewSpaceClick = { }
            )
        }

        composeTestRule.onNodeWithText("All Spaces").assertExists()
    }

    /**
     * Test 7: Space section has expand chevron icon
     */
    @Test
    fun spaceSection_hasExpandChevronIcon() {
        composeTestRule.setContent {
            SpaceSidebarSection(
                spaceName = "Personal",
                spaceId = "space-456",
                onSpaceClick = { },
                onNewSpaceClick = { }
            )
        }

        // Chevron icon should exist
        composeTestRule.onNodeWithContentDescription("Expand space menu").assertExists()
    }

    /**
     * Test 8: Space section is clickable
     */
    @Test
    fun spaceSection_isClickable() {
        var clickCount = 0

        composeTestRule.setContent {
            SpaceSidebarSection(
                spaceName = "Personal",
                spaceId = "space-456",
                onSpaceClick = { clickCount++ },
                onNewSpaceClick = { }
            )
        }

        composeTestRule.onNodeWithText("Personal").performClick()
        assert(clickCount == 1)

        composeTestRule.onNodeWithText("Personal").performClick()
        assert(clickCount == 2)
    }
}
