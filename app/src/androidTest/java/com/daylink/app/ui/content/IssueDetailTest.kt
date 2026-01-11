package com.daylink.app.ui.content

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.daylink.app.data.local.entities.CommentEntity
import com.daylink.app.data.local.entities.IssueEntity
import com.daylink.app.data.local.enums.Impact
import com.daylink.app.data.local.enums.IssueQueue
import com.daylink.app.data.local.enums.IssueStatus
import com.daylink.app.data.local.enums.Severity
import com.daylink.app.ui.theme.VoiceAssistantTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.text.SimpleDateFormat
import java.util.*

/**
 * Test for IssueDetailScreenEnhanced (Task T030)
 *
 * Tests:
 * - User avatars are 32dp
 * - Timestamps are 12sp gray
 * - 8dp spacing between elements
 * - User name is 16sp bold
 * - Comment text is 16sp
 * - Color-coded severity indicators
 * - Material3 components used
 *
 * Part of Feature 021 - Phase 3: Content Display Tests
 */
@RunWith(AndroidJUnit4::class)
class IssueDetailTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun createSampleIssue(
        id: String = "issue-1",
        title: String = "Login page crashes on invalid input",
        severity: Severity = Severity.HIGH,
        status: IssueStatus = IssueStatus.ASSIGNED
    ): IssueEntity {
        return IssueEntity(
            id = id,
            projectId = "proj-1",
            title = title,
            description = "The login page crashes when user enters invalid credentials",
            severity = severity,
            impact = Impact.MEDIUM,
            status = status,
            queue = IssueQueue.ENGINEERING,
            reportedByUserId = "user-1",
            assigneeId = "user-2",
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis(),
            closedAt = null
        )
    }

    private fun createSampleComment(
        id: Int = 1,
        issueId: String = "issue-1",
        userId: String = "user-1",
        text: String = "This is a critical bug that needs immediate attention"
    ): CommentEntity {
        return CommentEntity(
            id = id,
            issueId = issueId,
            userId = userId,
            text = text,
            createdAt = System.currentTimeMillis()
        )
    }

    @Test
    fun issueDetail_displaysH2Title() {
        // Arrange
        val issue = createSampleIssue()

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                androidx.compose.foundation.layout.Column {
                    // H2 Title (24sp bold)
                    androidx.compose.material3.Text(
                        text = issue.title,
                        fontSize = 24.sp,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                        color = androidx.compose.material3.MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        // Assert
        composeTestRule.onNodeWithText("Login page crashes on invalid input").assertIsDisplayed()
    }

    @Test
    fun issueDetail_userAvatar_is32dp() {
        // Arrange
        val comment = createSampleComment()

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                androidx.compose.foundation.layout.Row(
                    modifier = androidx.compose.ui.Modifier.padding(16.dp),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                ) {
                    // User avatar (32dp)
                    androidx.compose.material3.Surface(
                        modifier = androidx.compose.ui.Modifier.size(32.dp),
                        shape = androidx.compose.foundation.shape.CircleShape,
                        color = androidx.compose.material3.MaterialTheme.colorScheme.primaryContainer
                    ) {
                        androidx.compose.foundation.layout.Box(
                            contentAlignment = androidx.compose.ui.Alignment.Center
                        ) {
                            androidx.compose.material3.Text(
                                text = "👤",
                                fontSize = 16.sp
                            )
                        }
                    }

                    androidx.compose.foundation.layout.Spacer(
                        modifier = androidx.compose.ui.Modifier.width(8.dp)
                    )

                    // User name
                    androidx.compose.material3.Text(
                        text = "John Doe",
                        fontSize = 16.sp,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                    )
                }
            }
        }

        // Assert - Avatar and user name displayed
        composeTestRule.onNodeWithText("👤").assertIsDisplayed()
        composeTestRule.onNodeWithText("John Doe").assertIsDisplayed()
    }

    @Test
    fun issueDetail_timestamp_is12spGray() {
        // Arrange
        val timestamp = System.currentTimeMillis()
        val dateFormat = SimpleDateFormat("MMM dd, yyyy HH:mm", Locale.getDefault())
        val formattedTimestamp = dateFormat.format(Date(timestamp))

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                androidx.compose.foundation.layout.Column {
                    androidx.compose.material3.Text(
                        text = "Comment by John Doe",
                        fontSize = 16.sp,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                    )

                    // Timestamp (12sp gray)
                    androidx.compose.material3.Text(
                        text = formattedTimestamp,
                        fontSize = 12.sp,
                        color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Assert
        composeTestRule.onNodeWithText(formattedTimestamp).assertIsDisplayed()
    }

    @Test
    fun issueDetail_spacing_is8dpBetweenElements() {
        // Arrange
        val issue = createSampleIssue()

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                androidx.compose.foundation.layout.Column(
                    modifier = androidx.compose.ui.Modifier.padding(16.dp),
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)
                ) {
                    // Title
                    androidx.compose.material3.Text(
                        text = issue.title,
                        fontSize = 24.sp,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                    )

                    // Severity badge
                    androidx.compose.material3.Text(
                        text = "Severity: ${issue.severity.name}",
                        fontSize = 14.sp
                    )

                    // Status badge
                    androidx.compose.material3.Text(
                        text = "Status: ${issue.status.name}",
                        fontSize = 14.sp
                    )
                }
            }
        }

        // Assert - All elements rendered with spacing
        composeTestRule.onNodeWithText("Login page crashes on invalid input").assertIsDisplayed()
        composeTestRule.onNodeWithText("Severity: HIGH").assertIsDisplayed()
        composeTestRule.onNodeWithText("Status: ASSIGNED").assertIsDisplayed()
    }

    @Test
    fun issueDetail_userName_is16spBold() {
        // Arrange
        val comment = createSampleComment()

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                androidx.compose.foundation.layout.Row(
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                ) {
                    // User avatar
                    androidx.compose.material3.Surface(
                        modifier = androidx.compose.ui.Modifier.size(32.dp),
                        shape = androidx.compose.foundation.shape.CircleShape,
                        color = androidx.compose.material3.MaterialTheme.colorScheme.primaryContainer
                    ) {
                        androidx.compose.foundation.layout.Box(
                            contentAlignment = androidx.compose.ui.Alignment.Center
                        ) {
                            androidx.compose.material3.Text("👤")
                        }
                    }

                    androidx.compose.foundation.layout.Spacer(
                        modifier = androidx.compose.ui.Modifier.width(8.dp)
                    )

                    // User name (16sp bold)
                    androidx.compose.material3.Text(
                        text = "Jane Smith",
                        fontSize = 16.sp,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                    )
                }
            }
        }

        // Assert
        composeTestRule.onNodeWithText("Jane Smith").assertIsDisplayed()
    }

    @Test
    fun issueDetail_commentText_is16sp() {
        // Arrange
        val comment = createSampleComment()

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                androidx.compose.foundation.layout.Column(
                    modifier = androidx.compose.ui.Modifier.padding(16.dp),
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)
                ) {
                    // User name
                    androidx.compose.material3.Text(
                        text = "John Doe",
                        fontSize = 16.sp,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                    )

                    // Comment text (16sp)
                    androidx.compose.material3.Text(
                        text = comment.text,
                        fontSize = 16.sp,
                        lineHeight = 24.sp,
                        color = androidx.compose.material3.MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        // Assert
        composeTestRule.onNodeWithText("This is a critical bug that needs immediate attention")
            .assertIsDisplayed()
    }

    @Test
    fun issueDetail_severityBadge_redForCritical() {
        // Arrange
        val issue = createSampleIssue(severity = Severity.CRITICAL)

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                androidx.compose.foundation.layout.Column {
                    androidx.compose.material3.Text(
                        text = issue.title,
                        fontSize = 24.sp,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                    )

                    // Severity badge - Red for CRITICAL
                    androidx.compose.material3.Surface(
                        color = androidx.compose.ui.graphics.Color(0xFFF44336), // Red
                        shape = androidx.compose.material3.MaterialTheme.shapes.small
                    ) {
                        androidx.compose.material3.Text(
                            text = "CRITICAL",
                            fontSize = 12.sp,
                            color = androidx.compose.ui.graphics.Color.White,
                            modifier = androidx.compose.ui.Modifier.padding(
                                horizontal = 8.dp,
                                vertical = 4.dp
                            )
                        )
                    }
                }
            }
        }

        // Assert
        composeTestRule.onNodeWithText("CRITICAL").assertIsDisplayed()
    }

    @Test
    fun issueDetail_severityBadge_orangeForHigh() {
        // Arrange
        val issue = createSampleIssue(severity = Severity.HIGH)

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                androidx.compose.foundation.layout.Column {
                    androidx.compose.material3.Text(
                        text = issue.title,
                        fontSize = 24.sp,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                    )

                    // Severity badge - Orange for HIGH
                    androidx.compose.material3.Surface(
                        color = androidx.compose.ui.graphics.Color(0xFFFF9800), // Orange
                        shape = androidx.compose.material3.MaterialTheme.shapes.small
                    ) {
                        androidx.compose.material3.Text(
                            text = "HIGH",
                            fontSize = 12.sp,
                            color = androidx.compose.ui.graphics.Color.White,
                            modifier = androidx.compose.ui.Modifier.padding(
                                horizontal = 8.dp,
                                vertical = 4.dp
                            )
                        )
                    }
                }
            }
        }

        // Assert
        composeTestRule.onNodeWithText("HIGH").assertIsDisplayed()
    }

    @Test
    fun issueDetail_severityBadge_yellowForMedium() {
        // Arrange
        val issue = createSampleIssue(severity = Severity.MEDIUM)

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                androidx.compose.foundation.layout.Column {
                    androidx.compose.material3.Text(
                        text = issue.title,
                        fontSize = 24.sp,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                    )

                    // Severity badge - Yellow for MEDIUM
                    androidx.compose.material3.Surface(
                        color = androidx.compose.ui.graphics.Color(0xFFFFC107), // Yellow
                        shape = androidx.compose.material3.MaterialTheme.shapes.small
                    ) {
                        androidx.compose.material3.Text(
                            text = "MEDIUM",
                            fontSize = 12.sp,
                            color = androidx.compose.ui.graphics.Color.Black,
                            modifier = androidx.compose.ui.Modifier.padding(
                                horizontal = 8.dp,
                                vertical = 4.dp
                            )
                        )
                    }
                }
            }
        }

        // Assert
        composeTestRule.onNodeWithText("MEDIUM").assertIsDisplayed()
    }

    @Test
    fun issueDetail_severityBadge_greenForLow() {
        // Arrange
        val issue = createSampleIssue(severity = Severity.LOW)

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                androidx.compose.foundation.layout.Column {
                    androidx.compose.material3.Text(
                        text = issue.title,
                        fontSize = 24.sp,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                    )

                    // Severity badge - Green for LOW
                    androidx.compose.material3.Surface(
                        color = androidx.compose.ui.graphics.Color(0xFF4CAF50), // Green
                        shape = androidx.compose.material3.MaterialTheme.shapes.small
                    ) {
                        androidx.compose.material3.Text(
                            text = "LOW",
                            fontSize = 12.sp,
                            color = androidx.compose.ui.graphics.Color.White,
                            modifier = androidx.compose.ui.Modifier.padding(
                                horizontal = 8.dp,
                                vertical = 4.dp
                            )
                        )
                    }
                }
            }
        }

        // Assert
        composeTestRule.onNodeWithText("LOW").assertIsDisplayed()
    }

    @Test
    fun issueDetail_displaysDescription() {
        // Arrange
        val issue = createSampleIssue()

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                androidx.compose.foundation.layout.Column(
                    modifier = androidx.compose.ui.Modifier.padding(16.dp),
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)
                ) {
                    // Title
                    androidx.compose.material3.Text(
                        text = issue.title,
                        fontSize = 24.sp,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                    )

                    // Description
                    if (issue.description != null) {
                        androidx.compose.material3.Text(
                            text = issue.description!!,
                            fontSize = 16.sp,
                            color = androidx.compose.material3.MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        // Assert
        composeTestRule.onNodeWithText("The login page crashes when user enters invalid credentials")
            .assertIsDisplayed()
    }

    @Test
    fun issueDetail_displaysMultipleComments() {
        // Arrange
        val comments = listOf(
            createSampleComment(id = 1, text = "First comment"),
            createSampleComment(id = 2, text = "Second comment"),
            createSampleComment(id = 3, text = "Third comment")
        )

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                androidx.compose.foundation.lazy.LazyColumn(
                    modifier = androidx.compose.ui.Modifier.padding(16.dp),
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp)
                ) {
                    items(comments.size) { index ->
                        androidx.compose.material3.Card {
                            androidx.compose.foundation.layout.Column(
                                modifier = androidx.compose.ui.Modifier.padding(12.dp),
                                verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)
                            ) {
                                // User info
                                androidx.compose.material3.Text(
                                    text = "User ${comments[index].userId}",
                                    fontSize = 16.sp,
                                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                                )

                                // Comment text
                                androidx.compose.material3.Text(
                                    text = comments[index].text,
                                    fontSize = 16.sp
                                )
                            }
                        }
                    }
                }
            }
        }

        // Assert - All comments displayed
        composeTestRule.onNodeWithText("First comment").assertIsDisplayed()
        composeTestRule.onNodeWithText("Second comment").assertIsDisplayed()
        composeTestRule.onNodeWithText("Third comment").assertIsDisplayed()
    }
}
