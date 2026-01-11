package com.daylink.app.ui.components.issue

import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.daylink.app.data.local.enums.Impact
import com.daylink.app.data.local.enums.IssueQueue
import com.daylink.app.data.local.enums.IssueStatus
import com.daylink.app.data.local.enums.Severity
import com.daylink.app.domain.models.Issue
import kotlinx.datetime.Clock

/**
 * T078: TriageView.kt - Swipeable issue cards for triage workflow
 *
 * Features:
 * - SwipeToDismiss with Material3
 * - Left swipe = "Assign to Me" (green background)
 * - Right swipe = "Mark Duplicate" (gray background)
 * - Shows IssueCard as content
 * - Accessibility support
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TriageView(
    issue: Issue,
    onAssignToMe: () -> Unit,
    onMarkDuplicate: () -> Unit,
    onIssueClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { dismissValue ->
            when (dismissValue) {
                SwipeToDismissBoxValue.StartToEnd -> {
                    onAssignToMe()
                    true
                }
                SwipeToDismissBoxValue.EndToStart -> {
                    onMarkDuplicate()
                    true
                }
                SwipeToDismissBoxValue.Settled -> false
            }
        },
        positionalThreshold = { it * 0.5f }
    )

    SwipeToDismissBox(
        state = dismissState,
        modifier = modifier.semantics {
            contentDescription = "Swipe right to assign to yourself, swipe left to mark as duplicate"
        },
        backgroundContent = {
            val direction = dismissState.dismissDirection
            val color = when (direction) {
                SwipeToDismissBoxValue.StartToEnd -> Color(0xFF34C759) // Green for "Assign to Me"
                SwipeToDismissBoxValue.EndToStart -> Color(0xFF8E8E93) // Gray for "Mark Duplicate"
                SwipeToDismissBoxValue.Settled -> Color.Transparent
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(color)
                    .padding(horizontal = 24.dp),
                contentAlignment = when (direction) {
                    SwipeToDismissBoxValue.StartToEnd -> Alignment.CenterStart
                    SwipeToDismissBoxValue.EndToStart -> Alignment.CenterEnd
                    SwipeToDismissBoxValue.Settled -> Alignment.Center
                }
            ) {
                when (direction) {
                    SwipeToDismissBoxValue.StartToEnd -> {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Assignment,
                                contentDescription = "Assign to me",
                                tint = Color.White,
                                modifier = Modifier.size(24.dp)
                            )
                            Text(
                                text = "Assign to Me",
                                color = Color.White,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                    SwipeToDismissBoxValue.EndToStart -> {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Mark Duplicate",
                                color = Color.White,
                                style = MaterialTheme.typography.labelLarge
                            )
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = "Mark as duplicate",
                                tint = Color.White,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                    SwipeToDismissBoxValue.Settled -> {}
                }
            }
        },
        content = {
            IssueCard(
                issue = issue,
                onClick = onIssueClick
            )
        }
    )
}

@Preview(showBackground = true)
@Composable
private fun TriageViewPreview() {
    MaterialTheme {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TriageView(
                issue = Issue(
                    id = "1",
                    workspaceId = "ws1",
                    title = "App crashes on startup",
                    description = "Users reporting app crashes",
                    status = IssueStatus.NEW,
                    severity = Severity.CRITICAL,
                    impact = Impact.HIGH,
                    queue = IssueQueue.BUGS,
                    assigneeId = null,
                    createdByUserId = "user1",
                    taskId = null,
                    createdAt = Clock.System.now(),
                    updatedAt = Clock.System.now(),
                    commentCount = 0
                ),
                onAssignToMe = {},
                onMarkDuplicate = {},
                onIssueClick = {}
            )
        }
    }
}
