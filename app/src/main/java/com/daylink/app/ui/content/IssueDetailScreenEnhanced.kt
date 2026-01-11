package com.daylink.app.ui.content

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.daylink.app.data.local.entities.CommentEntity
import com.daylink.app.data.local.entities.IssueEntity
import com.daylink.app.data.local.enums.Impact
import com.daylink.app.data.local.enums.IssueQueue
import com.daylink.app.data.local.enums.IssueStatus
import com.daylink.app.data.local.enums.Severity
import java.text.SimpleDateFormat
import java.util.*

/**
 * IssueDetailScreenEnhanced - Enhanced issue detail view with Material3 design
 *
 * Features:
 * - Issue title (H2, 24sp bold)
 * - User avatars (32dp)
 * - User name (16sp bold)
 * - Timestamp (12sp gray)
 * - Comment text (16sp)
 * - 8dp spacing between elements
 * - Color-coded severity/status indicators
 *
 * Part of Feature 021 - Notion-Like UI & Navigation Refactoring
 * Task: T033
 *
 * ## Layout Specifications
 * - Title: 24sp bold (H2)
 * - User avatars: 32dp circular
 * - User name: 16sp bold
 * - Timestamp: 12sp gray
 * - Comment text: 16sp with 24sp line height
 * - Element spacing: 8dp
 * - Section spacing: 20dp
 * - Content padding: 16dp
 *
 * ## Color Coding
 * - CRITICAL: Red (#F44336)
 * - HIGH: Orange (#FF9800)
 * - MEDIUM: Yellow (#FFC107)
 * - LOW: Green (#4CAF50)
 *
 * ## Accessibility
 * - Content descriptions for avatars
 * - High contrast colors
 * - Clear visual hierarchy
 *
 * @param issue IssueEntity to display
 * @param comments List of comments for the issue
 * @param onNavigateBack Callback when back button pressed
 * @param onAddComment Callback when adding a comment
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IssueDetailScreenEnhanced(
    issue: IssueEntity,
    comments: List<CommentEntity> = emptyList(),
    onNavigateBack: () -> Unit,
    onAddComment: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Issue Details") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { paddingValues ->
        IssueContent(
            issue = issue,
            comments = comments,
            onAddComment = onAddComment,
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        )
    }
}

/**
 * Main issue content display
 */
@Composable
private fun IssueContent(
    issue: IssueEntity,
    comments: List<CommentEntity>,
    onAddComment: ((String) -> Unit)?,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.testTag("issue_detail_content"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // Issue header
        item {
            IssueHeader(issue = issue)
        }

        // Status and triage section
        item {
            StatusTriageSection(issue = issue)
        }

        // Metadata section
        item {
            IssueMetadataCard(issue = issue)
        }

        // Description section
        if (!issue.description.isNullOrBlank()) {
            item {
                DescriptionCard(description = issue.description)
            }
        }

        // Comments section header
        if (comments.isNotEmpty() || onAddComment != null) {
            item {
                Text(
                    text = "Comments (${comments.size})",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        }

        // Comments list
        items(comments, key = { it.id }) { comment ->
            CommentCard(
                avatarUrl = null, // TODO: Fetch user avatar from user ID
                userName = comment.userId, // TODO: Replace with actual user name
                timestamp = comment.createdAt,
                content = comment.content
            )
        }

        // Add comment section
        if (onAddComment != null) {
            item {
                AddCommentSection(onAddComment = onAddComment)
            }
        }
    }
}

/**
 * Issue header with title and queue badge
 */
@Composable
private fun IssueHeader(issue: IssueEntity) {
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Queue badge
        StatusChip(
            status = formatIssueQueue(issue.queue),
            color = getQueueColor(issue.queue)
        )

        // Issue title (H2 - 24sp bold)
        Text(
            text = issue.title,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            lineHeight = 32.sp
        )
    }
}

/**
 * Status and triage information section
 */
@Composable
private fun StatusTriageSection(issue: IssueEntity) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("status_triage_section"),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Status & Priority",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            // Status chips row
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.testTag("issue_status_chips")
            ) {
                // Current status
                StatusChip(
                    status = formatIssueStatus(issue.status),
                    color = getIssueStatusColor(issue.status)
                )

                // Severity
                StatusChip(
                    status = formatSeverity(issue.severity),
                    color = getSeverityColor(issue.severity)
                )

                // Impact
                StatusChip(
                    status = formatImpact(issue.impact),
                    color = getImpactColor(issue.impact)
                )
            }

            // Workflow description
            Text(
                text = getWorkflowDescription(issue.status),
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 20.sp
            )
        }
    }
}

/**
 * Issue metadata card
 */
@Composable
private fun IssueMetadataCard(issue: IssueEntity) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Details",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(bottom = 8.dp)
            )

            MetadataRow(
                label = "Queue",
                value = formatIssueQueue(issue.queue)
            )

            MetadataRow(
                label = "Status",
                value = formatIssueStatus(issue.status)
            )

            MetadataRow(
                label = "Severity",
                value = formatSeverity(issue.severity)
            )

            MetadataRow(
                label = "Impact",
                value = formatImpact(issue.impact)
            )

            issue.assigneeId?.let { assigneeId ->
                MetadataRow(
                    label = "Assignee",
                    value = assigneeId // TODO: Replace with user name
                )
            }

            MetadataRow(
                label = "Reporter",
                value = issue.createdByUserId // TODO: Replace with user name
            )

            issue.taskId?.let { taskId ->
                MetadataRow(
                    label = "Linked Task",
                    value = "Task: $taskId"
                )
            }

            MetadataRow(
                label = "Created",
                value = formatTimestamp(issue.createdAt)
            )

            MetadataRow(
                label = "Updated",
                value = formatTimestamp(issue.updatedAt)
            )

            issue.lastSyncedAt?.let { syncedAt ->
                MetadataRow(
                    label = "Last Synced",
                    value = formatTimestamp(syncedAt)
                )
            }
        }
    }
}

/**
 * Description card
 */
@Composable
private fun DescriptionCard(description: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Description",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = description,
                fontSize = 16.sp,
                color = MaterialTheme.colorScheme.onSurface,
                lineHeight = 24.sp
            )
        }
    }
}

/**
 * Add comment section
 */
@Composable
private fun AddCommentSection(onAddComment: (String) -> Unit) {
    var commentText by remember { mutableStateOf("") }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("add_comment_section"),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Add Comment",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            OutlinedTextField(
                value = commentText,
                onValueChange = { commentText = it },
                placeholder = { Text("Write a comment...") },
                modifier = Modifier.fillMaxWidth(),
                minLines = 3,
                maxLines = 8
            )

            Button(
                onClick = {
                    if (commentText.isNotBlank()) {
                        onAddComment(commentText)
                        commentText = ""
                    }
                },
                modifier = Modifier.align(Alignment.End),
                enabled = commentText.isNotBlank()
            ) {
                Text("Post Comment")
            }
        }
    }
}

/**
 * Get queue color
 */
private fun getQueueColor(queue: IssueQueue): Color {
    return when (queue) {
        IssueQueue.BUGS -> Color(0xFFF44336) // Red
        IssueQueue.SUPPORT_REQUESTS -> Color(0xFF2196F3) // Blue
        IssueQueue.CHANGE_REQUESTS -> Color(0xFF9C27B0) // Purple
    }
}

/**
 * Get issue status color
 */
private fun getIssueStatusColor(status: IssueStatus): Color {
    return when (status) {
        IssueStatus.NEW -> Color(0xFF9E9E9E) // Gray
        IssueStatus.TRIAGED -> Color(0xFF2196F3) // Blue
        IssueStatus.ASSIGNED -> Color(0xFFFF9800) // Orange
        IssueStatus.IN_PROGRESS -> Color(0xFFFF9800) // Orange
        IssueStatus.RESOLVED -> Color(0xFF8BC34A) // Light green
        IssueStatus.CLOSED -> Color(0xFF4CAF50) // Green
    }
}

/**
 * Get severity color
 */
private fun getSeverityColor(severity: Severity): Color {
    return when (severity) {
        Severity.CRITICAL -> Color(0xFFF44336) // Red
        Severity.HIGH -> Color(0xFFFF9800) // Orange
        Severity.MEDIUM -> Color(0xFFFFC107) // Yellow
        Severity.LOW -> Color(0xFF4CAF50) // Green
    }
}

/**
 * Get impact color
 */
private fun getImpactColor(impact: Impact): Color {
    return when (impact) {
        Impact.HIGH -> Color(0xFFF44336) // Red
        Impact.MEDIUM -> Color(0xFFFF9800) // Orange
        Impact.LOW -> Color(0xFF4CAF50) // Green
    }
}

/**
 * Format issue queue
 */
private fun formatIssueQueue(queue: IssueQueue): String {
    return when (queue) {
        IssueQueue.BUGS -> "Bug"
        IssueQueue.SUPPORT_REQUESTS -> "Support Request"
        IssueQueue.CHANGE_REQUESTS -> "Change Request"
    }
}

/**
 * Format issue status
 */
private fun formatIssueStatus(status: IssueStatus): String {
    return when (status) {
        IssueStatus.NEW -> "New"
        IssueStatus.TRIAGED -> "Triaged"
        IssueStatus.ASSIGNED -> "Assigned"
        IssueStatus.IN_PROGRESS -> "In Progress"
        IssueStatus.RESOLVED -> "Resolved"
        IssueStatus.CLOSED -> "Closed"
    }
}

/**
 * Format severity
 */
private fun formatSeverity(severity: Severity): String {
    return when (severity) {
        Severity.CRITICAL -> "Critical"
        Severity.HIGH -> "High"
        Severity.MEDIUM -> "Medium"
        Severity.LOW -> "Low"
    }
}

/**
 * Format impact
 */
private fun formatImpact(impact: Impact): String {
    return when (impact) {
        Impact.HIGH -> "High Impact"
        Impact.MEDIUM -> "Medium Impact"
        Impact.LOW -> "Low Impact"
    }
}

/**
 * Get workflow description for status
 */
private fun getWorkflowDescription(status: IssueStatus): String {
    return when (status) {
        IssueStatus.NEW -> "This issue needs to be triaged and prioritized."
        IssueStatus.TRIAGED -> "This issue has been prioritized and is ready for assignment."
        IssueStatus.ASSIGNED -> "This issue has been assigned and is waiting to be started."
        IssueStatus.IN_PROGRESS -> "Work is currently being done on this issue."
        IssueStatus.RESOLVED -> "The issue has been resolved and is awaiting verification."
        IssueStatus.CLOSED -> "This issue has been verified and closed."
    }
}

/**
 * Format timestamp for display
 */
private fun formatTimestamp(timestamp: Long): String {
    val now = System.currentTimeMillis()
    val diff = now - timestamp

    return when {
        diff < 60_000 -> "Just now"
        diff < 3_600_000 -> "${diff / 60_000} minutes ago"
        diff < 86_400_000 -> "${diff / 3_600_000} hours ago"
        diff < 604_800_000 -> "${diff / 86_400_000} days ago"
        else -> {
            val formatter = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault())
            formatter.format(Date(timestamp))
        }
    }
}
