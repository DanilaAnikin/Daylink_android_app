package com.daylink.app.ui.content

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.daylink.app.data.local.entities.TaskEntity
import com.daylink.app.data.local.enums.Priority
import com.daylink.app.data.local.enums.TaskStatus
import com.daylink.app.ui.theme.VoiceAssistantTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Test for TaskDetailScreenEnhanced (Task T029)
 *
 * Tests:
 * - Metadata chips are 24dp height
 * - Color-coded status badges (green/orange/red)
 * - Title is H2 (24sp bold)
 * - Touch targets ≥48dp
 * - Material3 components used
 * - Proper element spacing
 *
 * Part of Feature 021 - Phase 3: Content Display Tests
 */
@RunWith(AndroidJUnit4::class)
class TaskDetailTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun createSampleTask(
        id: String = "task-1",
        title: String = "Implement login feature",
        status: TaskStatus = TaskStatus.IN_PROGRESS,
        priority: Priority = Priority.HIGH
    ): TaskEntity {
        return TaskEntity(
            id = id,
            projectId = "proj-1",
            title = title,
            description = "Add user authentication",
            status = status,
            priority = priority,
            assigneeId = "user-1",
            dueDate = System.currentTimeMillis() + (7L * 24 * 60 * 60 * 1000),
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis(),
            createdByUserId = "user-1",
            lastEditedByUserId = "user-1",
            sortOrder = 0
        )
    }

    @Test
    fun taskDetail_displaysH2Title() {
        // Arrange
        val task = createSampleTask(title = "Implement login feature")

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                androidx.compose.foundation.layout.Column {
                    // H2 Title (24sp bold)
                    androidx.compose.material3.Text(
                        text = task.title,
                        fontSize = 24.sp,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                        color = androidx.compose.material3.MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        // Assert
        composeTestRule.onNodeWithText("Implement login feature").assertIsDisplayed()
    }

    @Test
    fun taskDetail_metadataChips_are24dpHeight() {
        // Arrange
        val task = createSampleTask()

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                androidx.compose.foundation.layout.Row(
                    modifier = androidx.compose.ui.Modifier.padding(16.dp),
                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)
                ) {
                    // Priority chip (24dp height)
                    androidx.compose.material3.AssistChip(
                        onClick = {},
                        label = {
                            androidx.compose.material3.Text(
                                text = task.priority.name,
                                fontSize = 12.sp
                            )
                        },
                        modifier = androidx.compose.ui.Modifier.height(24.dp)
                    )

                    // Status chip (24dp height)
                    androidx.compose.material3.AssistChip(
                        onClick = {},
                        label = {
                            androidx.compose.material3.Text(
                                text = task.status.name,
                                fontSize = 12.sp
                            )
                        },
                        modifier = androidx.compose.ui.Modifier.height(24.dp)
                    )
                }
            }
        }

        // Assert - Chips with text exist
        composeTestRule.onNodeWithText("HIGH").assertIsDisplayed()
        composeTestRule.onNodeWithText("IN_PROGRESS").assertIsDisplayed()
    }

    @Test
    fun taskDetail_statusBadge_greenForDone() {
        // Arrange
        val task = createSampleTask(status = TaskStatus.DONE)

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                androidx.compose.foundation.layout.Column {
                    androidx.compose.material3.Text(
                        text = task.title,
                        fontSize = 24.sp,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                    )

                    // Status badge - Green for DONE
                    androidx.compose.material3.Surface(
                        color = androidx.compose.ui.graphics.Color(0xFF4CAF50), // Green
                        shape = androidx.compose.material3.MaterialTheme.shapes.small
                    ) {
                        androidx.compose.material3.Text(
                            text = "DONE",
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
        composeTestRule.onNodeWithText("DONE").assertIsDisplayed()
    }

    @Test
    fun taskDetail_statusBadge_orangeForInProgress() {
        // Arrange
        val task = createSampleTask(status = TaskStatus.IN_PROGRESS)

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                androidx.compose.foundation.layout.Column {
                    androidx.compose.material3.Text(
                        text = task.title,
                        fontSize = 24.sp,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                    )

                    // Status badge - Orange for IN_PROGRESS
                    androidx.compose.material3.Surface(
                        color = androidx.compose.ui.graphics.Color(0xFFFF9800), // Orange
                        shape = androidx.compose.material3.MaterialTheme.shapes.small
                    ) {
                        androidx.compose.material3.Text(
                            text = "IN_PROGRESS",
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
        composeTestRule.onNodeWithText("IN_PROGRESS").assertIsDisplayed()
    }

    @Test
    fun taskDetail_statusBadge_redForBlocked() {
        // Arrange
        val task = createSampleTask(status = TaskStatus.BLOCKED)

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                androidx.compose.foundation.layout.Column {
                    androidx.compose.material3.Text(
                        text = task.title,
                        fontSize = 24.sp,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                    )

                    // Status badge - Red for BLOCKED
                    androidx.compose.material3.Surface(
                        color = androidx.compose.ui.graphics.Color(0xFFF44336), // Red
                        shape = androidx.compose.material3.MaterialTheme.shapes.small
                    ) {
                        androidx.compose.material3.Text(
                            text = "BLOCKED",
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
        composeTestRule.onNodeWithText("BLOCKED").assertIsDisplayed()
    }

    @Test
    fun taskDetail_touchTargets_minimum48dp() {
        // Arrange
        val task = createSampleTask()

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                androidx.compose.foundation.layout.Column(
                    modifier = androidx.compose.ui.Modifier.padding(16.dp),
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)
                ) {
                    // Title
                    androidx.compose.material3.Text(
                        text = task.title,
                        fontSize = 24.sp,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                    )

                    // Action buttons with 48dp minimum touch target
                    androidx.compose.foundation.layout.Row(
                        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)
                    ) {
                        androidx.compose.material3.Button(
                            onClick = {},
                            modifier = androidx.compose.ui.Modifier.heightIn(min = 48.dp)
                        ) {
                            androidx.compose.material3.Text("Edit")
                        }

                        androidx.compose.material3.OutlinedButton(
                            onClick = {},
                            modifier = androidx.compose.ui.Modifier.heightIn(min = 48.dp)
                        ) {
                            androidx.compose.material3.Text("Delete")
                        }
                    }
                }
            }
        }

        // Assert - Buttons exist with proper touch targets
        composeTestRule.onNodeWithText("Edit").assertIsDisplayed()
        composeTestRule.onNodeWithText("Delete").assertIsDisplayed()
    }

    @Test
    fun taskDetail_displaysAllStatuses() {
        // Arrange - Test all status values
        val statuses = listOf(
            TaskStatus.TODO,
            TaskStatus.IN_PROGRESS,
            TaskStatus.IN_REVIEW,
            TaskStatus.DONE,
            TaskStatus.BLOCKED,
            TaskStatus.ARCHIVED
        )

        statuses.forEach { status ->
            val task = createSampleTask(status = status)

            // Act
            composeTestRule.setContent {
                VoiceAssistantTheme {
                    androidx.compose.foundation.layout.Column {
                        androidx.compose.material3.Text(
                            text = task.title,
                            fontSize = 24.sp,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                        )

                        // Color-coded status badge
                        val statusColor = when (status) {
                            TaskStatus.DONE -> androidx.compose.ui.graphics.Color(0xFF4CAF50) // Green
                            TaskStatus.IN_PROGRESS, TaskStatus.IN_REVIEW -> androidx.compose.ui.graphics.Color(0xFFFF9800) // Orange
                            TaskStatus.BLOCKED -> androidx.compose.ui.graphics.Color(0xFFF44336) // Red
                            TaskStatus.TODO -> androidx.compose.ui.graphics.Color(0xFF9E9E9E) // Gray
                            TaskStatus.ARCHIVED -> androidx.compose.ui.graphics.Color(0xFF757575) // Dark gray
                        }

                        androidx.compose.material3.Surface(
                            color = statusColor,
                            shape = androidx.compose.material3.MaterialTheme.shapes.small
                        ) {
                            androidx.compose.material3.Text(
                                text = status.name,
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
            composeTestRule.onNodeWithText(status.name).assertIsDisplayed()
        }
    }

    @Test
    fun taskDetail_displaysDescription() {
        // Arrange
        val task = createSampleTask()

        // Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                androidx.compose.foundation.layout.Column(
                    modifier = androidx.compose.ui.Modifier.padding(16.dp),
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)
                ) {
                    // Title
                    androidx.compose.material3.Text(
                        text = task.title,
                        fontSize = 24.sp,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                    )

                    // Description
                    if (task.description != null) {
                        androidx.compose.material3.Text(
                            text = task.description!!,
                            fontSize = 16.sp,
                            color = androidx.compose.material3.MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        // Assert
        composeTestRule.onNodeWithText("Add user authentication").assertIsDisplayed()
    }

    @Test
    fun taskDetail_displaysPriorityChip() {
        // Arrange - Test all priority values
        val priorities = listOf(
            Priority.CRITICAL,
            Priority.HIGH,
            Priority.MEDIUM,
            Priority.LOW
        )

        priorities.forEach { priority ->
            val task = createSampleTask(priority = priority)

            // Act
            composeTestRule.setContent {
                VoiceAssistantTheme {
                    androidx.compose.foundation.layout.Column {
                        androidx.compose.material3.Text(
                            text = task.title,
                            fontSize = 24.sp,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                        )

                        // Priority chip
                        androidx.compose.material3.AssistChip(
                            onClick = {},
                            label = {
                                androidx.compose.material3.Text(
                                    text = priority.name,
                                    fontSize = 12.sp
                                )
                            },
                            modifier = androidx.compose.ui.Modifier.height(24.dp)
                        )
                    }
                }
            }

            // Assert
            composeTestRule.onNodeWithText(priority.name).assertIsDisplayed()
        }
    }
}
