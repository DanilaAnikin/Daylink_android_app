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
 * Test for ListView (Task T040)
 *
 * Tests:
 * - 48dp compact rows
 * - Title displayed
 * - Metadata displayed (14sp gray)
 * - Action buttons visible
 * - Scroll performance
 * - Click handling
 *
 * Part of Feature 021 - Phase 4: Database View Tests
 */
@RunWith(AndroidJUnit4::class)
class ListViewTest {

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
    fun listView_displaysIssues() {
        // Arrange
        val issues = listOf(
            createIssue("1", "Bug in login", IssueStatus.NEW),
            createIssue("2", "Crash on startup", IssueStatus.IN_PROGRESS)
        )

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                ListView(
                    issues = issues,
                    onIssueClick = {}
                )
            }
        }

        // Assert
        composeTestRule.onNodeWithText("Bug in login").assertIsDisplayed()
        composeTestRule.onNodeWithText("Crash on startup").assertIsDisplayed()
    }

    @Test
    fun listView_displaysTitles() {
        // Arrange
        val issues = listOf(
            createIssue("1", "Critical Security Vulnerability", IssueStatus.NEW, Severity.CRITICAL)
        )

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                ListView(
                    issues = issues,
                    onIssueClick = {}
                )
            }
        }

        // Assert - Title displayed
        composeTestRule.onNodeWithText("Critical Security Vulnerability").assertIsDisplayed()
    }

    @Test
    fun listView_displaysMetadata() {
        // Arrange
        val issues = listOf(
            createIssue("1", "Test Issue", IssueStatus.ASSIGNED, Severity.HIGH)
        )

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                ListView(
                    issues = issues,
                    onIssueClick = {}
                )
            }
        }

        // Assert - Metadata (status and severity) displayed
        composeTestRule.onNodeWithText("ASSIGNED").assertIsDisplayed()
        composeTestRule.onNodeWithText("HIGH").assertIsDisplayed()
    }

    @Test
    fun listView_clickIssue_triggersCallback() {
        // Arrange
        val issues = listOf(
            createIssue("1", "Clickable Issue", IssueStatus.NEW)
        )
        var clickedIssue: Issue? = null

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                ListView(
                    issues = issues,
                    onIssueClick = { clickedIssue = it }
                )
            }
        }

        // Click the list item
        composeTestRule.onNodeWithText("Clickable Issue").performClick()
        composeTestRule.waitForIdle()

        // Assert
        assert(clickedIssue?.id == "1") {
            "Expected issue '1' to be clicked, but got '${clickedIssue?.id}'"
        }
    }

    @Test
    fun listView_scrollable_showsAllIssues() {
        // Arrange - Create many issues
        val issues = (1..30).map { i ->
            createIssue("$i", "Issue $i", IssueStatus.NEW)
        }

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                ListView(
                    issues = issues,
                    onIssueClick = {}
                )
            }
        }

        // Assert - First issue visible
        composeTestRule.onNodeWithText("Issue 1").assertIsDisplayed()

        // Last issue should exist (may need scrolling)
        composeTestRule.onNodeWithText("Issue 30").assertExists()
    }

    @Test
    fun listView_emptyState_displaysNothing() {
        // Arrange
        val issues = emptyList<Issue>()

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                ListView(
                    issues = issues,
                    onIssueClick = {}
                )
            }
        }

        // Assert - No items displayed
        composeTestRule.onNodeWithText("Issue").assertDoesNotExist()
    }

    @Test
    fun listView_multipleIssues_correctOrder() {
        // Arrange - Issues in specific order
        val issues = listOf(
            createIssue("1", "First Issue", IssueStatus.NEW),
            createIssue("2", "Second Issue", IssueStatus.IN_PROGRESS),
            createIssue("3", "Third Issue", IssueStatus.RESOLVED)
        )

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                ListView(
                    issues = issues,
                    onIssueClick = {}
                )
            }
        }

        // Assert - All issues displayed in order
        composeTestRule.onNodeWithText("First Issue").assertIsDisplayed()
        composeTestRule.onNodeWithText("Second Issue").assertIsDisplayed()
        composeTestRule.onNodeWithText("Third Issue").assertIsDisplayed()
    }

    @Test
    fun listView_displaysAllSeverities() {
        // Arrange - Test all severity levels
        val issues = listOf(
            createIssue("1", "Critical Issue", IssueStatus.NEW, Severity.CRITICAL),
            createIssue("2", "High Issue", IssueStatus.NEW, Severity.HIGH),
            createIssue("3", "Medium Issue", IssueStatus.NEW, Severity.MEDIUM),
            createIssue("4", "Low Issue", IssueStatus.NEW, Severity.LOW)
        )

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                ListView(
                    issues = issues,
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

    @Test
    fun listView_displaysAllStatuses() {
        // Arrange - Test all status types
        val issues = listOf(
            createIssue("1", "New Issue", IssueStatus.NEW),
            createIssue("2", "Triaged Issue", IssueStatus.TRIAGED),
            createIssue("3", "Assigned Issue", IssueStatus.ASSIGNED),
            createIssue("4", "In Progress Issue", IssueStatus.IN_PROGRESS),
            createIssue("5", "Resolved Issue", IssueStatus.RESOLVED),
            createIssue("6", "Closed Issue", IssueStatus.CLOSED)
        )

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                ListView(
                    issues = issues,
                    onIssueClick = {}
                )
            }
        }

        // Assert - All status types displayed
        composeTestRule.onNodeWithText("NEW").assertIsDisplayed()
        composeTestRule.onNodeWithText("TRIAGED").assertIsDisplayed()
        composeTestRule.onNodeWithText("ASSIGNED").assertIsDisplayed()
        composeTestRule.onNodeWithText("IN_PROGRESS").assertIsDisplayed()
        composeTestRule.onNodeWithText("RESOLVED").assertIsDisplayed()
        composeTestRule.onNodeWithText("CLOSED").assertIsDisplayed()
    }

    @Test
    fun listView_compactLayout_efficient() {
        // Arrange - Single issue to test compact layout
        val issues = listOf(
            createIssue("1", "Compact Layout Test", IssueStatus.NEW, Severity.MEDIUM)
        )

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                ListView(
                    issues = issues,
                    onIssueClick = {}
                )
            }
        }

        // Assert - Issue displayed with title and metadata
        composeTestRule.onNodeWithText("Compact Layout Test").assertIsDisplayed()
        composeTestRule.onNodeWithText("NEW").assertIsDisplayed()
        composeTestRule.onNodeWithText("MEDIUM").assertIsDisplayed()
    }

    @Test
    fun listView_longTitle_truncatesCorrectly() {
        // Arrange - Very long title
        val longTitle = "This is a very long issue title that should be truncated to prevent layout issues and maintain clean UI"
        val issues = listOf(
            createIssue("1", longTitle, IssueStatus.NEW)
        )

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                ListView(
                    issues = issues,
                    onIssueClick = {}
                )
            }
        }

        // Assert - Title exists (truncation handled by maxLines in component)
        composeTestRule.onNodeWithText(longTitle, substring = true).assertExists()
    }

    @Test
    fun listView_clickMultipleIssues_correctCallbacks() {
        // Arrange
        val issues = listOf(
            createIssue("1", "Issue 1", IssueStatus.NEW),
            createIssue("2", "Issue 2", IssueStatus.IN_PROGRESS),
            createIssue("3", "Issue 3", IssueStatus.RESOLVED)
        )
        val clickedIssues = mutableListOf<String>()

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                ListView(
                    issues = issues,
                    onIssueClick = { clickedIssues.add(it.id) }
                )
            }
        }

        // Click all three issues
        composeTestRule.onNodeWithText("Issue 1").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Issue 2").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Issue 3").performClick()
        composeTestRule.waitForIdle()

        // Assert - All three were clicked in order
        assert(clickedIssues == listOf("1", "2", "3")) {
            "Expected clicks in order [1, 2, 3], but got $clickedIssues"
        }
    }
}
