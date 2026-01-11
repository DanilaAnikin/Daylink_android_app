package com.daylink.app.ui.components.issue

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.daylink.app.data.local.enums.Impact
import com.daylink.app.data.local.enums.IssueQueue
import com.daylink.app.data.local.enums.IssueStatus
import com.daylink.app.data.local.enums.Severity
import com.daylink.app.domain.models.Issue
import kotlinx.datetime.Clock
import java.text.SimpleDateFormat
import java.util.*

/**
 * IssueCard - Issue management card component with status badges
 *
 * Part of Issues Module (Phase 4) implementing visual issue tracking with
 * color-coded severity, impact, and queue indicators. Designed for triage workflows
 * with swipe-to-dismiss support and comprehensive accessibility features.
 *
 * **Architecture Layer**: UI Layer - Jetpack Compose Components
 * **Design System**: Material3 Card with color-coded badge system
 * **Accessibility**: WCAG 2.1 AA compliant with detailed content descriptions
 *
 * **Key Features**:
 * - Multi-badge display: Severity (4 levels), Impact (3 levels), Queue (3 types), Status (6 states)
 * - Color-coded severity: CRITICAL (red #FF3B30), HIGH (orange #FF9500), MEDIUM (yellow #FFCC00), LOW (gray #8E8E93)
 * - Relative timestamp formatting (Just now, 5m ago, 2h ago, 3d ago, MMM d)
 * - Comment count indicator (shows when > 0)
 * - Two-line title truncation with ellipsis
 * - Card elevation (4.dp) for visual hierarchy
 * - Semantic content descriptions for accessibility tools
 * - Swipe gesture support (handled by parent SwipeToDismiss wrapper)
 *
 * **Badge Components**:
 * - SeverityBadge: CRITICAL, HIGH, MEDIUM, LOW with color coding
 * - ImpactBadge: HIGH, MEDIUM, LOW business impact levels
 * - QueueBadge: BUGS (red), SUPPORT_REQUESTS (blue), CHANGE_REQUESTS (green)
 * - StatusBadge: NEW, TRIAGED, ASSIGNED, IN_PROGRESS, RESOLVED, CLOSED
 *
 * @since 2025-01-08 (Phase 4 - Issues Module)
 * @see Issue
 * @see IssueQueue
 * @see Severity
 * @see Impact
 * @see IssueStatus
 */

/**
 * Renders an issue card with badges and metadata
 *
 * Displays a clickable Material3 Card showing issue title, severity, impact, queue,
 * status, timestamp, and comment count. Designed for use in issue triage lists
 * with optional swipe-to-dismiss functionality from parent container.
 *
 * **Material3 Components Used**: Card, Text, Row, Column, Surface (for badges)
 * **User Interactions**: Click to open issue details
 * **State Management**: Stateless component, all state from Issue domain model
 * **Accessibility**: Comprehensive content description with all issue metadata
 *
 * **Usage Example**:
 * ```kotlin
 * @Composable
 * fun IssueListScreen(issues: List<Issue>) {
 *     LazyColumn {
 *         items(issues, key = { it.id }) { issue ->
 *             val dismissState = rememberDismissState()
 *             SwipeToDismiss(
 *                 state = dismissState,
 *                 background = { /* swipe background */ }
 *             ) {
 *                 IssueCard(
 *                     issue = issue,
 *                     onClick = { navigateToIssueDetail(issue.id) }
 *                 )
 *             }
 *         }
 *     }
 * }
 * ```
 *
 * @param issue Issue domain model with title, severity, status, timestamps
 * @param onClick Callback when card is tapped (navigate to issue details)
 * @param modifier Optional Modifier for customization
 */
@Composable
fun IssueCard(
    issue: Issue,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .semantics {
                contentDescription = "Issue: ${issue.title}, Severity: ${issue.severity.name}, Impact: ${issue.impact.name}, Status: ${issue.status.name}, Queue: ${issue.queue.name}"
            },
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
        shape = MaterialTheme.shapes.medium
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header: Title and Severity Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Text(
                    text = issue.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                Spacer(modifier = Modifier.width(8.dp))

                SeverityBadge(severity = issue.severity)
            }

            // Badges Row: Queue, Impact, Status
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                QueueBadge(queue = issue.queue)
                ImpactBadge(impact = issue.impact)
                StatusBadge(status = issue.status)
            }

            // Timestamp and Comment Count
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = formatTimestamp(issue.createdAt),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (issue.commentCount > 0) {
                    Text(
                        text = "${issue.commentCount} comments",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

/**
 * Displays a color-coded severity level badge
 *
 * Renders a small pill-shaped badge with severity name and color based on level.
 * Colors follow standard severity conventions used in issue tracking systems.
 *
 * **Color Mapping**:
 * - CRITICAL: Red (#FF3B30) / White text
 * - HIGH: Orange (#FF9500) / White text
 * - MEDIUM: Yellow (#FFCC00) / Black text
 * - LOW: Gray (#8E8E93) / White text
 *
 * @param severity Severity level enum
 * @param modifier Optional Modifier for customization
 */
@Composable
fun SeverityBadge(
    severity: Severity,
    modifier: Modifier = Modifier
) {
    val (backgroundColor, textColor) = when (severity) {
        Severity.CRITICAL -> Color(0xFFFF3B30) to Color.White // Red
        Severity.HIGH -> Color(0xFFFF9500) to Color.White // Orange
        Severity.MEDIUM -> Color(0xFFFFCC00) to Color.Black // Yellow
        Severity.LOW -> Color(0xFF8E8E93) to Color.White // Gray
    }

    Surface(
        color = backgroundColor,
        shape = MaterialTheme.shapes.small,
        modifier = modifier.semantics {
            contentDescription = "Severity: ${severity.name.lowercase()}"
        }
    ) {
        Text(
            text = severity.name,
            style = MaterialTheme.typography.labelSmall,
            color = textColor,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

/**
 * Displays a color-coded business impact badge
 *
 * Renders a small pill-shaped badge showing business impact level with "Impact:" prefix.
 * Colors indicate the urgency of business consequences from the issue.
 *
 * **Color Mapping**:
 * - HIGH: Orange (#FF9500) / White text
 * - MEDIUM: Yellow (#FFCC00) / Black text
 * - LOW: Gray (#8E8E93) / White text
 *
 * @param impact Impact level enum (business severity)
 * @param modifier Optional Modifier for customization
 */
@Composable
fun ImpactBadge(
    impact: Impact,
    modifier: Modifier = Modifier
) {
    val (backgroundColor, textColor) = when (impact) {
        Impact.HIGH -> Color(0xFFFF9500) to Color.White // Orange
        Impact.MEDIUM -> Color(0xFFFFCC00) to Color.Black // Yellow
        Impact.LOW -> Color(0xFF8E8E93) to Color.White // Gray
    }

    Surface(
        color = backgroundColor,
        shape = MaterialTheme.shapes.small,
        modifier = modifier.semantics {
            contentDescription = "Impact: ${impact.name.lowercase()}"
        }
    ) {
        Text(
            text = "Impact: ${impact.name}",
            style = MaterialTheme.typography.labelSmall,
            color = textColor,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

/**
 * Displays a color-coded issue queue badge
 *
 * Renders a small pill-shaped badge showing issue queue type with abbreviated labels.
 * Colors differentiate between bugs, support requests, and change requests.
 *
 * **Queue Mapping**:
 * - BUGS: Red (#FF3B30) / "Bug" label
 * - SUPPORT_REQUESTS: Blue (#007AFF) / "Support" label
 * - CHANGE_REQUESTS: Green (#34C759) / "Change" label
 *
 * @param queue Issue queue enum (categorization type)
 * @param modifier Optional Modifier for customization
 */
@Composable
fun QueueBadge(
    queue: IssueQueue,
    modifier: Modifier = Modifier
) {
    val (backgroundColor, displayText) = when (queue) {
        IssueQueue.BUGS -> Pair(Color(0xFFFF3B30), "Bug")
        IssueQueue.SUPPORT_REQUESTS -> Pair(Color(0xFF007AFF), "Support")
        IssueQueue.CHANGE_REQUESTS -> Pair(Color(0xFF34C759), "Change")
    }

    Surface(
        color = backgroundColor,
        shape = MaterialTheme.shapes.small,
        modifier = modifier.semantics {
            contentDescription = "Queue: ${queue.name.lowercase().replace('_', ' ')}"
        }
    ) {
        Text(
            text = displayText,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

/**
 * Displays a color-coded issue status badge
 *
 * Renders a small pill-shaped badge showing current issue workflow status.
 * Colors reflect the progress state through the issue lifecycle.
 *
 * **Status Mapping**:
 * - NEW: Yellow (#FFCC00) / Black text
 * - TRIAGED: Blue (#007AFF) / White text
 * - ASSIGNED: Green (#34C759) / White text
 * - IN_PROGRESS: Orange (#FF9500) / White text
 * - RESOLVED: Gray (#8E8E93) / White text
 * - CLOSED: Gray (#8E8E93) / White text
 *
 * @param status Issue status enum (workflow state)
 * @param modifier Optional Modifier for customization
 */
@Composable
private fun StatusBadge(
    status: IssueStatus,
    modifier: Modifier = Modifier
) {
    val (backgroundColor, textColor) = when (status) {
        IssueStatus.NEW -> Color(0xFFFFCC00) to Color.Black // Yellow
        IssueStatus.TRIAGED -> Color(0xFF007AFF) to Color.White // Blue
        IssueStatus.ASSIGNED -> Color(0xFF34C759) to Color.White // Green
        IssueStatus.IN_PROGRESS -> Color(0xFFFF9500) to Color.White // Orange
        IssueStatus.RESOLVED -> Color(0xFF8E8E93) to Color.White // Gray
        IssueStatus.CLOSED -> Color(0xFF8E8E93) to Color.White // Gray
    }

    Surface(
        color = backgroundColor,
        shape = MaterialTheme.shapes.small,
        modifier = modifier.semantics {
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

/**
 * Formats kotlinx.datetime.Instant to human-readable relative time string
 *
 * Converts issue creation/update timestamps to conversational relative time
 * for quick age assessment in issue lists.
 *
 * **Time Formats**:
 * - < 1 minute: "Just now"
 * - < 1 hour: "5m ago", "45m ago"
 * - < 1 day: "2h ago", "23h ago"
 * - < 7 days: "3d ago", "6d ago"
 * - >= 7 days: "Jan 15", "Dec 3"
 *
 * @param timestamp Issue creation or update instant
 * @return Human-readable relative time string
 */
private fun formatTimestamp(timestamp: kotlinx.datetime.Instant): String {
    val date = Date(timestamp.toEpochMilliseconds())
    val now = Date()
    val diffMs = now.time - date.time

    return when {
        diffMs < 60_000 -> "Just now"
        diffMs < 3600_000 -> "${diffMs / 60_000}m ago"
        diffMs < 86400_000 -> "${diffMs / 3600_000}h ago"
        diffMs < 604800_000 -> "${diffMs / 86400_000}d ago"
        else -> SimpleDateFormat("MMM d", Locale.getDefault()).format(date)
    }
}

@Preview(showBackground = true)
@Composable
private fun IssueCardPreview() {
    MaterialTheme {
        IssueCard(
            issue = Issue(
                id = "1",
                workspaceId = "ws1",
                title = "App crashes on startup",
                description = "Users reporting app crashes when opening the app",
                status = IssueStatus.NEW,
                severity = Severity.CRITICAL,
                impact = Impact.HIGH,
                queue = IssueQueue.BUGS,
                assigneeId = null,
                createdByUserId = "user1",
                taskId = null,
                createdAt = Clock.System.now(),
                updatedAt = Clock.System.now(),
                commentCount = 3
            ),
            onClick = {}
        )
    }
}
