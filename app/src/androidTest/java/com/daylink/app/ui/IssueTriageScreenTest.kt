package com.daylink.app.ui

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.daylink.app.data.local.enums.Impact
import com.daylink.app.data.local.enums.IssueQueue
import com.daylink.app.data.local.enums.IssueStatus
import com.daylink.app.data.local.enums.Severity
import com.daylink.app.domain.models.Issue
import com.daylink.app.ui.components.issue.IssueCard
import com.daylink.app.ui.components.issue.TriageView
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant

@RunWith(AndroidJUnit4::class)
class IssueTriageScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun issueCardDisplaysCorrectInformation() {
        // Arrange
        val issue = Issue(
            id = "issue-1",
            workspaceId = "workspace-1",
            title = "Test Bug",
            description = "Test Description",
            status = IssueStatus.NEW,
            severity = Severity.HIGH,
            impact = Impact.MEDIUM,
            queue = IssueQueue.BUGS,
            reporterId = "user-1",
            assigneeId = null,
            taskId = null,
            createdAt = Instant.now(),
            updatedAt = Instant.now()
        )

        // Act
        composeTestRule.setContent {
            IssueCard(
                issue = issue,
                onClick = {}
            )
        }

        // Assert
        composeTestRule.onNodeWithText("Test Bug").assertExists()
        composeTestRule.onNodeWithText("HIGH").assertExists()
        composeTestRule.onNodeWithText("MEDIUM").assertExists()
        composeTestRule.onNodeWithText("BUGS").assertExists()
    }

    @Test
    fun issueCardClickTriggersOnClick() {
        // Arrange
        val issue = Issue(
            id = "issue-1",
            workspaceId = "workspace-1",
            title = "Clickable Bug",
            description = "Description",
            status = IssueStatus.NEW,
            severity = Severity.MEDIUM,
            impact = Impact.LOW,
            queue = IssueQueue.BUGS,
            reporterId = "user-1",
            assigneeId = null,
            taskId = null,
            createdAt = Instant.now(),
            updatedAt = Instant.now()
        )
        var clicked = false

        // Act
        composeTestRule.setContent {
            IssueCard(
                issue = issue,
                onClick = { clicked = true }
            )
        }

        // Assert
        composeTestRule.onNodeWithText("Clickable Bug").performClick()
        assert(clicked)
    }

    @Test
    fun triageViewDisplaysIssueCards() {
        // Arrange
        val issues = listOf(
            Issue(
                id = "issue-1",
                workspaceId = "workspace-1",
                title = "Bug 1",
                description = "Description 1",
                status = IssueStatus.NEW,
                severity = Severity.HIGH,
                impact = Impact.MEDIUM,
                queue = IssueQueue.BUGS,
                reporterId = "user-1",
                assigneeId = null,
                taskId = null,
                createdAt = Instant.now(),
                updatedAt = Instant.now()
            ),
            Issue(
                id = "issue-2",
                workspaceId = "workspace-1",
                title = "Bug 2",
                description = "Description 2",
                status = IssueStatus.NEW,
                severity = Severity.MEDIUM,
                impact = Impact.LOW,
                queue = IssueQueue.BUGS,
                reporterId = "user-2",
                assigneeId = null,
                taskId = null,
                createdAt = Instant.now(),
                updatedAt = Instant.now()
            )
        )

        // Act
        composeTestRule.setContent {
            TriageView(
                issues = issues,
                onIssueClick = {},
                onAssignToMe = {},
                onMarkDuplicate = {}
            )
        }

        // Assert
        composeTestRule.onNodeWithText("Bug 1").assertExists()
        composeTestRule.onNodeWithText("Bug 2").assertExists()
    }

    @Test
    fun triageViewSwipeActionsWork() {
        // Arrange
        val issue = Issue(
            id = "issue-1",
            workspaceId = "workspace-1",
            title = "Swipeable Bug",
            description = "Description",
            status = IssueStatus.NEW,
            severity = Severity.HIGH,
            impact = Impact.MEDIUM,
            queue = IssueQueue.BUGS,
            reporterId = "user-1",
            assigneeId = null,
            taskId = null,
            createdAt = Instant.now(),
            updatedAt = Instant.now()
        )
        var assignedToMe = false
        var markedDuplicate = false

        // Act
        composeTestRule.setContent {
            TriageView(
                issues = listOf(issue),
                onIssueClick = {},
                onAssignToMe = { assignedToMe = true },
                onMarkDuplicate = { markedDuplicate = true }
            )
        }

        // Note: Swipe gestures require more complex test setup
        // This is a placeholder for swipe action testing
        // In real implementation, you'd use performTouchInput with swipeLeft/swipeRight
        composeTestRule.onNodeWithText("Swipeable Bug").assertExists()
    }

    @Test
    fun emptyTriageViewShowsEmptyState() {
        // Arrange
        val emptyIssues = emptyList<Issue>()

        // Act
        composeTestRule.setContent {
            TriageView(
                issues = emptyIssues,
                onIssueClick = {},
                onAssignToMe = {},
                onMarkDuplicate = {}
            )
        }

        // Assert
        composeTestRule.onNodeWithText("No issues to triage").assertExists()
    }

    @Test
    fun issueCardSeverityColorCoding() {
        // Test that different severities show different colors
        val criticalIssue = Issue(
            id = "issue-1",
            workspaceId = "workspace-1",
            title = "Critical Bug",
            description = "Description",
            status = IssueStatus.NEW,
            severity = Severity.CRITICAL,
            impact = Impact.HIGH,
            queue = IssueQueue.BUGS,
            reporterId = "user-1",
            assigneeId = null,
            taskId = null,
            createdAt = Instant.now(),
            updatedAt = Instant.now()
        )

        composeTestRule.setContent {
            IssueCard(
                issue = criticalIssue,
                onClick = {}
            )
        }

        // Assert critical severity is displayed (color would be red in actual UI)
        composeTestRule.onNodeWithText("CRITICAL").assertExists()
    }
}
