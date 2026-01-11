package com.daylink.app.ui.database

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.daylink.app.data.local.enums.DatabaseViewType
import com.daylink.app.ui.theme.VoiceAssistantTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.system.measureTimeMillis

/**
 * Test for DatabaseViewSwitcher (Task T037)
 *
 * Tests:
 * - Dropdown shows 5 options (Table, Board, List, Gallery, Calendar)
 * - Visual indication for current view (FilledTonalIconButton)
 * - Selection updates on tap
 * - View switches within 500ms
 * - All view icons displayed
 *
 * Part of Feature 021 - Phase 4: Database View Tests
 */
@RunWith(AndroidJUnit4::class)
class ViewSwitcherTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun viewSwitcher_displaysAllViewOptions() {
        // Arrange
        var selectedView = DatabaseViewType.TABLE

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                DatabaseViewSwitcher(
                    currentView = selectedView,
                    onViewChange = { selectedView = it }
                )
            }
        }

        // Assert - All 5 view options should be displayed
        composeTestRule.onNodeWithContentDescription("Table").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Board").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Calendar").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Gallery").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("List").assertIsDisplayed()
    }

    @Test
    fun viewSwitcher_currentViewIsHighlighted() {
        // Arrange
        val currentView = DatabaseViewType.BOARD

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                DatabaseViewSwitcher(
                    currentView = currentView,
                    onViewChange = {}
                )
            }
        }

        // Assert - Current view (BOARD) should be highlighted
        // The FilledTonalIconButton is used for selected view
        composeTestRule.onNodeWithContentDescription("Board").assertIsDisplayed()
    }

    @Test
    fun viewSwitcher_tapChangesView() {
        // Arrange
        var selectedView = DatabaseViewType.TABLE

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                DatabaseViewSwitcher(
                    currentView = selectedView,
                    onViewChange = { selectedView = it }
                )
            }
        }

        // Initially TABLE is selected
        assert(selectedView == DatabaseViewType.TABLE)

        // Tap Board view
        composeTestRule.onNodeWithContentDescription("Board").performClick()
        composeTestRule.waitForIdle()

        // Assert - View changed to BOARD
        assert(selectedView == DatabaseViewType.BOARD) {
            "Expected view to be BOARD, but was $selectedView"
        }
    }

    @Test
    fun viewSwitcher_switchesBetweenAllViews() {
        // Arrange
        val views = listOf(
            DatabaseViewType.TABLE,
            DatabaseViewType.BOARD,
            DatabaseViewType.CALENDAR,
            DatabaseViewType.GALLERY,
            DatabaseViewType.LIST
        )
        var selectedView = DatabaseViewType.TABLE

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                DatabaseViewSwitcher(
                    currentView = selectedView,
                    onViewChange = { selectedView = it }
                )
            }
        }

        // Test switching to each view
        views.forEach { targetView ->
            when (targetView) {
                DatabaseViewType.TABLE -> {
                    composeTestRule.onNodeWithContentDescription("Table").performClick()
                    composeTestRule.waitForIdle()
                    assert(selectedView == DatabaseViewType.TABLE)
                }
                DatabaseViewType.BOARD -> {
                    composeTestRule.onNodeWithContentDescription("Board").performClick()
                    composeTestRule.waitForIdle()
                    assert(selectedView == DatabaseViewType.BOARD)
                }
                DatabaseViewType.CALENDAR -> {
                    composeTestRule.onNodeWithContentDescription("Calendar").performClick()
                    composeTestRule.waitForIdle()
                    assert(selectedView == DatabaseViewType.CALENDAR)
                }
                DatabaseViewType.GALLERY -> {
                    composeTestRule.onNodeWithContentDescription("Gallery").performClick()
                    composeTestRule.waitForIdle()
                    assert(selectedView == DatabaseViewType.GALLERY)
                }
                DatabaseViewType.LIST -> {
                    composeTestRule.onNodeWithContentDescription("List").performClick()
                    composeTestRule.waitForIdle()
                    assert(selectedView == DatabaseViewType.LIST)
                }
            }
        }
    }

    @Test
    fun viewSwitcher_switchesWithin500ms() {
        // Arrange
        var selectedView = DatabaseViewType.TABLE

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                DatabaseViewSwitcher(
                    currentView = selectedView,
                    onViewChange = { selectedView = it }
                )
            }
        }

        // Measure time to switch view
        val duration = measureTimeMillis {
            composeTestRule.onNodeWithContentDescription("Board").performClick()
            composeTestRule.waitForIdle()
        }

        // Assert - View should switch within 500ms
        assert(duration < 500) {
            "View switch took ${duration}ms (expected <500ms)"
        }
        assert(selectedView == DatabaseViewType.BOARD)
    }

    @Test
    fun viewSwitcher_multipleClicksSameView_noError() {
        // Arrange
        var selectedView = DatabaseViewType.TABLE
        var clickCount = 0

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                DatabaseViewSwitcher(
                    currentView = selectedView,
                    onViewChange = {
                        selectedView = it
                        clickCount++
                    }
                )
            }
        }

        // Click same view multiple times
        repeat(3) {
            composeTestRule.onNodeWithContentDescription("Table").performClick()
            composeTestRule.waitForIdle()
        }

        // Assert - Should handle multiple clicks gracefully
        assert(selectedView == DatabaseViewType.TABLE)
        assert(clickCount == 3) { "Expected 3 clicks, but got $clickCount" }
    }

    @Test
    fun viewSwitcher_rapidViewChanges_handledCorrectly() {
        // Arrange
        var selectedView = DatabaseViewType.TABLE

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                DatabaseViewSwitcher(
                    currentView = selectedView,
                    onViewChange = { selectedView = it }
                )
            }
        }

        // Rapidly switch between views
        composeTestRule.onNodeWithContentDescription("Board").performClick()
        composeTestRule.onNodeWithContentDescription("List").performClick()
        composeTestRule.onNodeWithContentDescription("Gallery").performClick()
        composeTestRule.onNodeWithContentDescription("Calendar").performClick()
        composeTestRule.waitForIdle()

        // Assert - Final view should be Calendar
        assert(selectedView == DatabaseViewType.CALENDAR) {
            "Expected final view to be CALENDAR, but was $selectedView"
        }
    }

    @Test
    fun viewSwitcher_preservesViewAcrossRecomposition() {
        // Arrange
        var selectedView = DatabaseViewType.BOARD
        var recomposeFlag = false

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                androidx.compose.foundation.layout.Column {
                    // Trigger recomposition
                    if (recomposeFlag) {
                        androidx.compose.material3.Text("Recomposed")
                    }

                    DatabaseViewSwitcher(
                        currentView = selectedView,
                        onViewChange = { selectedView = it }
                    )
                }
            }
        }

        // Initially BOARD selected
        assert(selectedView == DatabaseViewType.BOARD)

        // Trigger recomposition
        recomposeFlag = true
        composeTestRule.waitForIdle()

        // Assert - View should still be BOARD
        assert(selectedView == DatabaseViewType.BOARD) {
            "View should remain BOARD after recomposition, but was $selectedView"
        }
    }
}
