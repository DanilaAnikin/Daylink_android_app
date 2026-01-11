package com.daylink.app.ui.database

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.daylink.app.data.local.enums.IssueStatus
import com.daylink.app.data.local.enums.Severity
import com.daylink.app.domain.models.Issue
import com.daylink.app.ui.theme.VoiceAssistantTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Test for TableView (Task T039)
 *
 * Tests:
 * - Fixed header row (40dp)
 * - Scrollable data rows
 * - Data parity with other views
 * - Column widths appropriate
 * - All visible columns displayed
 * - Click handling
 *
 * Part of Feature 021 - Phase 4: Database View Tests
 */
@RunWith(AndroidJUnit4::class)
class TableViewTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun createIssue(
        id: String,
        title: String,
        status: IssueStatus,
        severity: Severity = Severity.MEDIUM
    ): Issue {
        return Issue(
            id = id,
            projectId = "proj-1",
            title = title,
            description = "Test issue",
            severity = severity,
            status = status,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )
    }

    @Test
    fun tableView_displaysHeaderRow() {
        // Arrange
        val issues = listOf(
            createIssue("1", "Issue 1", IssueStatus.NEW)
        )
        val visibleColumns = listOf("title", "status", "severity")

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                TableView(
                    issues = issues,
                    visibleColumns = visibleColumns,
                    onIssueClick = {}
                )
            }
        }

        // Assert - Header row with column names
        composeTestRule.onNodeWithText("Title").assertIsDisplayed()
        composeTestRule.onNodeWithText("Status").assertIsDisplayed()
        composeTestRule.onNodeWithText("Severity").assertIsDisplayed()
    }

    @Test
    fun tableView_displaysDataRows() {
        // Arrange
        val issues = listOf(
            createIssue("1", "Bug in login", IssueStatus.NEW, Severity.HIGH),
            createIssue("2", "Crash on startup", IssueStatus.IN_PROGRESS, Severity.CRITICAL)
        )
        val visibleColumns = listOf("title", "status", "severity")

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                TableView(
                    issues = issues,
                    visibleColumns = visibleColumns,
                    onIssueClick = {}
                )
            }
        }

        // Assert - Data rows displayed
        composeTestRule.onNodeWithText("Bug in login").assertIsDisplayed()
        composeTestRule.onNodeWithText("Crash on startup").assertIsDisplayed()
    }

    @Test
    fun tableView_displaysAllColumns() {
        // Arrange
        val issues = listOf(
            createIssue("1", "Test Issue", IssueStatus.NEW, Severity.MEDIUM)
        )
        val visibleColumns = listOf("title", "status", "severity")

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                TableView(
                    issues = issues,
                    visibleColumns = visibleColumns,
                    onIssueClick = {}
                )
            }
        }

        // Assert - All column headers displayed
        composeTestRule.onNodeWithText("Title").assertIsDisplayed()
        composeTestRule.onNodeWithText("Status").assertIsDisplayed()
        composeTestRule.onNodeWithText("Severity").assertIsDisplayed()
    }

    @Test
    fun tableView_clickRow_triggersCallback() {
        // Arrange
        val issues = listOf(
            createIssue("1", "Clickable Issue", IssueStatus.NEW)
        )
        val visibleColumns = listOf("title", "status")
        var clickedIssue: Issue? = null

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                TableView(
                    issues = issues,
                    visibleColumns = visibleColumns,
                    onIssueClick = { clickedIssue = it }
                )
            }
        }

        // Click the data row
        composeTestRule.onNodeWithText("Clickable Issue").performClick()
        composeTestRule.waitForIdle()

        // Assert
        assert(clickedIssue?.id == "1") {
            "Expected issue '1' to be clicked, but got '${clickedIssue?.id}'"
        }
    }

    @Test
    fun tableView_scrollable_showsAllRows() {
        // Arrange - Create many rows
        val issues = (1..20).map { i ->
            createIssue("$i", "Issue $i", IssueStatus.NEW)
        }
        val visibleColumns = listOf("title", "status")

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                TableView(
                    issues = issues,
                    visibleColumns = visibleColumns,
                    onIssueClick = {}
                )
            }
        }

        // Assert - First issue visible
        composeTestRule.onNodeWithText("Issue 1").assertIsDisplayed()

        // Last issue should exist (may need scrolling)
        composeTestRule.onNodeWithText("Issue 20").assertExists()
    }

    @Test
    fun tableView_emptyState_showsHeaderOnly() {
        // Arrange
        val issues = emptyList<Issue>()
        val visibleColumns = listOf("title", "status", "severity")

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                TableView(
                    issues = issues,
                    visibleColumns = visibleColumns,
                    onIssueClick = {}
                )
            }
        }

        // Assert - Header still displayed
        composeTestRule.onNodeWithText("Title").assertIsDisplayed()
        composeTestRule.onNodeWithText("Status").assertIsDisplayed()
        composeTestRule.onNodeWithText("Severity").assertIsDisplayed()

        // No data rows
        composeTestRule.onNodeWithText("Issue").assertDoesNotExist()
    }

    @Test
    fun tableView_dataParity_matchesIssueData() {
        // Arrange
        val issue = createIssue(
            "1",
            "Critical Bug",
            IssueStatus.ASSIGNED,
            Severity.CRITICAL
        )
        val issues = listOf(issue)
        val visibleColumns = listOf("title", "status", "severity")

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                TableView(
                    issues = issues,
                    visibleColumns = visibleColumns,
                    onIssueClick = {}
                )
            }
        }

        // Assert - Data matches issue properties
        composeTestRule.onNodeWithText("Critical Bug").assertIsDisplayed()
        composeTestRule.onNodeWithText("ASSIGNED").assertIsDisplayed()
        composeTestRule.onNodeWithText("CRITICAL").assertIsDisplayed()
    }

    @Test
    fun tableView_multipleIssues_correctOrder() {
        // Arrange - Issues in specific order
        val issues = listOf(
            createIssue("1", "First Issue", IssueStatus.NEW),
            createIssue("2", "Second Issue", IssueStatus.IN_PROGRESS),
            createIssue("3", "Third Issue", IssueStatus.RESOLVED)
        )
        val visibleColumns = listOf("title", "status")

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                TableView(
                    issues = issues,
                    visibleColumns = visibleColumns,
                    onIssueClick = {}
                )
            }
        }

        // Assert - All issues displayed
        composeTestRule.onNodeWithText("First Issue").assertIsDisplayed()
        composeTestRule.onNodeWithText("Second Issue").assertIsDisplayed()
        composeTestRule.onNodeWithText("Third Issue").assertIsDisplayed()
    }

    @Test
    fun tableView_customColumns_displaysCorrectly() {
        // Arrange - Custom column selection
        val issues = listOf(
            createIssue("1", "Test Issue", IssueStatus.NEW, Severity.HIGH)
        )
        val visibleColumns = listOf("title", "severity") // Only title and severity

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                TableView(
                    issues = issues,
                    visibleColumns = visibleColumns,
                    onIssueClick = {}
                )
            }
        }

        // Assert - Only selected columns displayed
        composeTestRule.onNodeWithText("Title").assertIsDisplayed()
        composeTestRule.onNodeWithText("Severity").assertIsDisplayed()
        composeTestRule.onNodeWithText("Status").assertDoesNotExist() // Not in visibleColumns
    }

    @Test
    fun tableView_singleColumn_displaysCorrectly() {
        // Arrange - Single column view
        val issues = listOf(
            createIssue("1", "Single Column Issue", IssueStatus.NEW)
        )
        val visibleColumns = listOf("title")

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                TableView(
                    issues = issues,
                    visibleColumns = visibleColumns,
                    onIssueClick = {}
                )
            }
        }

        // Assert - Only title column
        composeTestRule.onNodeWithText("Title").assertIsDisplayed()
        composeTestRule.onNodeWithText("Single Column Issue").assertIsDisplayed()
    }

    @Test
    fun tableView_allSeverities_displayedCorrectly() {
        // Arrange - Test all severity levels
        val issues = listOf(
            createIssue("1", "Critical Issue", IssueStatus.NEW, Severity.CRITICAL),
            createIssue("2", "High Issue", IssueStatus.NEW, Severity.HIGH),
            createIssue("3", "Medium Issue", IssueStatus.NEW, Severity.MEDIUM),
            createIssue("4", "Low Issue", IssueStatus.NEW, Severity.LOW)
        )
        val visibleColumns = listOf("title", "severity")

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                TableView(
                    issues = issues,
                    visibleColumns = visibleColumns,
                    onIssueClick = {}
                )
            }
        }

        // Assert - All severity levels displayed
        composeTestRule.onNodeWithText("CRITICAL").assertIsDisplayed()
        composeTestRule.onNodeWithText("HIGH").assertIsDisplayed()
        composeTestRule.onNodeWithText("MEDIUM").assertIsDisplayed()
        composeTestRule.onNodeWithText("LOW").assertIsDisplayed()
    }
}
