package com.daylink.app.ui.components.project

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Group
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.daylink.app.data.chat.User
import com.daylink.app.data.local.enums.Priority
import com.daylink.app.data.local.enums.ProjectStatus
import com.daylink.app.domain.models.Project
import kotlinx.datetime.Clock

/**
 * Project card component for list view.
 * Displays title, status badge, progress bar, task count, and assignee avatars.
 */
@Composable
fun ProjectCard(
    project: Project,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .semantics {
                contentDescription = "Project: ${project.title}, ${project.status.name}, ${project.progress}% complete, ${project.taskCount} tasks, ${project.assignees.size} members"
            },
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
        shape = MaterialTheme.shapes.medium // 12.dp corner radius
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header: Title and Status Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Text(
                    text = project.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                Spacer(modifier = Modifier.width(8.dp))

                StatusBadge(status = project.status)
            }

            // Priority Badge and Task Count
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PriorityBadge(priority = project.priority)

                Text(
                    text = "${project.taskCount} tasks",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // T141: Progress Bar with percentage text
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Progress",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Text(
                        text = "${project.progress}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                CompactProgressBar(progress = project.progress)
            }

            // Assignee Avatars
            if (project.assignees.isNotEmpty()) {
                AssigneeRow(assignees = project.assignees)
            }
        }
    }
}

@Composable
private fun StatusBadge(status: ProjectStatus) {
    val (backgroundColor, textColor) = when (status) {
        ProjectStatus.ACTIVE -> Color(0xFF34C759) to Color.White
        ProjectStatus.ON_HOLD -> Color(0xFFFFCC00) to Color.Black
        ProjectStatus.COMPLETED -> Color(0xFF007AFF) to Color.White
        ProjectStatus.ARCHIVED -> Color(0xFF8E8E93) to Color.White
    }

    Surface(
        color = backgroundColor,
        shape = MaterialTheme.shapes.small,
        modifier = Modifier.semantics {
            contentDescription = "Status: ${status.name.lowercase().replace('_', ' ')}"
        }
    ) {
        Text(
            text = status.name.replace('_', ' '),
            style = MaterialTheme.typography.labelSmall,
            color = textColor,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun PriorityBadge(
    priority: Priority,
    modifier: Modifier = Modifier
) {
    val (backgroundColor, textColor) = when (priority) {
        Priority.CRITICAL -> Color(0xFFFF3B30) to Color.White
        Priority.HIGH -> Color(0xFFFF9500) to Color.White
        Priority.MEDIUM -> Color(0xFFFFCC00) to Color.Black
        Priority.LOW -> Color(0xFF8E8E93) to Color.White
    }

    Surface(
        color = backgroundColor,
        shape = MaterialTheme.shapes.small,
        modifier = modifier.semantics {
            contentDescription = "Priority: ${priority.name.lowercase()}"
        }
    ) {
        Text(
            text = priority.name,
            style = MaterialTheme.typography.labelSmall,
            color = textColor,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun AssigneeRow(assignees: List<User>) {
    Row(
        horizontalArrangement = Arrangement.spacedBy((-8).dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.semantics {
            contentDescription = "Assigned to ${assignees.size} team members"
        }
    ) {
        // Show first 3 avatars
        assignees.take(3).forEach { user ->
            AssigneeAvatar(user = user)
        }

        // Show "+N" if more than 3 assignees
        if (assignees.size > 3) {
            Surface(
                modifier = Modifier.size(32.dp),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "+${assignees.size - 3}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }
    }
}

@Composable
fun AssigneeAvatar(
    user: User,
    modifier: Modifier = Modifier,
    size: Int = 32
) {
    Surface(
        modifier = modifier.size(size.dp),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceVariant,
        shadowElevation = 2.dp
    ) {
        if (user.avatarUrl != null) {
            AsyncImage(
                model = user.avatarUrl,
                contentDescription = "Avatar for ${user.displayName}",
                modifier = Modifier.clip(CircleShape),
                contentScale = ContentScale.Crop
            )
        } else {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = user.displayName.firstOrNull()?.uppercase() ?: "?",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun ProjectCardPreview() {
    MaterialTheme {
        ProjectCard(
            project = Project(
                id = "1",
                workspaceId = "ws1",
                title = "Q4 Product Launch",
                description = "Launch new features for Q4",
                status = ProjectStatus.ACTIVE,
                priority = Priority.HIGH,
                progress = 75,
                createdByUserId = "user1",
                createdAt = Clock.System.now(),
                updatedAt = Clock.System.now(),
                taskCount = 12,
                assignees = listOf(
                    User(id = "1", username = "alice", email = "alice@example.com", firstName = "Alice", lastName = "Smith"),
                    User(id = "2", username = "bob", email = "bob@example.com", firstName = "Bob", lastName = "Jones"),
                    User(id = "3", username = "charlie", email = "charlie@example.com", firstName = "Charlie", lastName = "Brown")
                )
            ),
            onClick = {}
        )
    }
}
