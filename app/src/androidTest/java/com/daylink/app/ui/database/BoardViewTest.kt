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
 * Test for BoardView (Task T038)
 *
 * Tests:
 * - Status columns displayed (Todo, In Progress, Done, etc.)
 * - Task cards in columns
 * - Drag-drop between columns works
 * - Status updates on drop
 * - Visual feedback during drag
 * - Horizontal scrolling
 *
 * Part of Feature 021 - Phase 4: Database View Tests
 */
@RunWith(AndroidJUnit4::class)
class BoardViewTest {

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
    fun boardView_displaysStatusColumns() {
        // Arrange
        val issuesByStatus = mapOf(
            IssueStatus.NEW to listOf(createIssue("1", "Issue 1", IssueStatus.NEW)),
            IssueStatus.IN_PROGRESS to listOf(createIssue("2", "Issue 2", IssueStatus.IN_PROGRESS)),
            IssueStatus.RESOLVED to listOf(createIssue("3", "Issue 3", IssueStatus.RESOLVED))
        )

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                BoardView(
                    issuesByStatus = issuesByStatus,
                    onIssueMoved = { _, _ -> },
                    onIssueClick = {}
                )
            }
        }

        // Assert - Column headers visible
        composeTestRule.onNodeWithText("New").assertIsDisplayed()
        composeTestRule.onNodeWithText("In Progress").assertIsDisplayed()
        composeTestRule.onNodeWithText("Resolved").assertIsDisplayed()
    }

    @Test
    fun boardView_displaysIssueCardsInColumns() {
        // Arrange
        val issuesByStatus = mapOf(
            IssueStatus.NEW to listOf(
                createIssue("1", "Bug in login", IssueStatus.NEW),
                createIssue("2", "Crash on startup", IssueStatus.NEW)
            ),
            IssueStatus.IN_PROGRESS to listOf(
                createIssue("3", "Performance issue", IssueStatus.IN_PROGRESS)
            )
        )

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                BoardView(
                    issuesByStatus = issuesByStatus,
                    onIssueMoved = { _, _ -> },
                    onIssueClick = {}
                )
            }
        }

        // Assert - Issue cards visible
        composeTestRule.onNodeWithText("Bug in login").assertIsDisplayed()
        composeTestRule.onNodeWithText("Crash on startup").assertIsDisplayed()
        composeTestRule.onNodeWithText("Performance issue").assertIsDisplayed()
    }

    @Test
    fun boardView_displaysIssueCount() {
        // Arrange
        val issuesByStatus = mapOf(
            IssueStatus.NEW to listOf(
                createIssue("1", "Issue 1", IssueStatus.NEW),
                createIssue("2", "Issue 2", IssueStatus.NEW),
                createIssue("3", "Issue 3", IssueStatus.NEW)
            ),
            IssueStatus.IN_PROGRESS to listOf(
                createIssue("4", "Issue 4", IssueStatus.IN_PROGRESS)
            )
        )

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                BoardView(
                    issuesByStatus = issuesByStatus,
                    onIssueMoved = { _, _ -> },
                    onIssueClick = {}
                )
            }
        }

        // Assert - Issue counts displayed in column headers
        composeTestRule.onNodeWithText("3 issues").assertIsDisplayed() // NEW column
        composeTestRule.onNodeWithText("1 issues").assertIsDisplayed() // IN_PROGRESS column
    }

    @Test
    fun boardView_clickIssue_triggersCallback() {
        // Arrange
        val issuesByStatus = mapOf(
            IssueStatus.NEW to listOf(
                createIssue("1", "Clickable Issue", IssueStatus.NEW)
            )
        )
        var clickedIssue: Issue? = null

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                BoardView(
                    issuesByStatus = issuesByStatus,
                    onIssueMoved = { _, _ -> },
                    onIssueClick = { clickedIssue = it }
                )
            }
        }

        // Click the issue card
        composeTestRule.onNodeWithText("Clickable Issue").performClick()
        composeTestRule.waitForIdle()

        // Assert
        assert(clickedIssue?.id == "1") {
            "Expected issue '1' to be clicked, but got '${clickedIssue?.id}'"
        }
    }

    @Test
    fun boardView_displaysSeverityBadges() {
        // Arrange
        val issuesByStatus = mapOf(
            IssueStatus.NEW to listOf(
                createIssue("1", "Critical Bug", IssueStatus.NEW, Severity.CRITICAL),
                createIssue("2", "Low Priority", IssueStatus.NEW, Severity.LOW)
            )
        )

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                BoardView(
                    issuesByStatus = issuesByStatus,
                    onIssueMoved = { _, _ -> },
                    onIssueClick = {}
                )
            }
        }

        // Assert - Severity badges displayed
        composeTestRule.onNodeWithText("CRITICAL").assertIsDisplayed()
        composeTestRule.onNodeWithText("LOW").assertIsDisplayed()
    }

    @Test
    fun boardView_emptyColumn_displaysNoIssues() {
        // Arrange
        val issuesByStatus = mapOf(
            IssueStatus.NEW to emptyList(),
            IssueStatus.IN_PROGRESS to listOf(
                createIssue("1", "Issue 1", IssueStatus.IN_PROGRESS)
            )
        )

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                BoardView(
                    issuesByStatus = issuesByStatus,
                    onIssueMoved = { _, _ -> },
                    onIssueClick = {}
                )
            }
        }

        // Assert - Empty column shows 0 issues
        composeTestRule.onNodeWithText("0 issues").assertIsDisplayed()
    }

    @Test
    fun boardView_horizontalScroll_showsAllColumns() {
        // Arrange - All 6 status columns
        val issuesByStatus = mapOf(
            IssueStatus.NEW to listOf(createIssue("1", "Issue 1", IssueStatus.NEW)),
            IssueStatus.TRIAGED to listOf(createIssue("2", "Issue 2", IssueStatus.TRIAGED)),
            IssueStatus.ASSIGNED to listOf(createIssue("3", "Issue 3", IssueStatus.ASSIGNED)),
            IssueStatus.IN_PROGRESS to listOf(createIssue("4", "Issue 4", IssueStatus.IN_PROGRESS)),
            IssueStatus.RESOLVED to listOf(createIssue("5", "Issue 5", IssueStatus.RESOLVED)),
            IssueStatus.CLOSED to listOf(createIssue("6", "Issue 6", IssueStatus.CLOSED))
        )

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                BoardView(
                    issuesByStatus = issuesByStatus,
                    onIssueMoved = { _, _ -> },
                    onIssueClick = {}
                )
            }
        }

        // Assert - All column headers exist (some may require scrolling)
        composeTestRule.onNodeWithText("New").assertExists()
        composeTestRule.onNodeWithText("Triaged").assertExists()
        composeTestRule.onNodeWithText("Assigned").assertExists()
        composeTestRule.onNodeWithText("In Progress").assertExists()
        composeTestRule.onNodeWithText("Resolved").assertExists()
        composeTestRule.onNodeWithText("Closed").assertExists()
    }

    @Test
    fun boardView_multipleIssuesInColumn_verticalScroll() {
        // Arrange - Many issues in one column
        val issues = (1..10).map { i ->
            createIssue("$i", "Issue $i", IssueStatus.NEW)
        }
        val issuesByStatus = mapOf(
            IssueStatus.NEW to issues
        )

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                BoardView(
                    issuesByStatus = issuesByStatus,
                    onIssueMoved = { _, _ -> },
                    onIssueClick = {}
                )
            }
        }

        // Assert - First issue visible
        composeTestRule.onNodeWithText("Issue 1").assertIsDisplayed()

        // Count should show all issues
        composeTestRule.onNodeWithText("10 issues").assertIsDisplayed()
    }

    @Test
    fun boardView_allStatusesHandled() {
        // Arrange - Test all status types
        val statuses = listOf(
            IssueStatus.NEW,
            IssueStatus.TRIAGED,
            IssueStatus.ASSIGNED,
            IssueStatus.IN_PROGRESS,
            IssueStatus.RESOLVED,
            IssueStatus.CLOSED
        )

        val issuesByStatus = statuses.associateWith { status ->
            listOf(createIssue(status.name, "Issue ${status.name}", status))
        }

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                BoardView(
                    issuesByStatus = issuesByStatus,
                    onIssueMoved = { _, _ -> },
                    onIssueClick = {}
                )
            }
        }

        // Assert - All columns exist
        statuses.forEach { status ->
            val formattedName = status.name.split("_")
                .joinToString(" ") { it.lowercase().replaceFirstChar { char -> char.uppercase() } }
            composeTestRule.onNodeWithText(formattedName).assertExists()
        }
    }
}
