package com.daylink.app.ui.database

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.daylink.app.data.local.enums.IssueStatus
import com.daylink.app.domain.models.Issue
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * BoardView.kt - Kanban board view for issues with drag-and-drop
 *
 * Part of Feature 020: Phase 6 - User Story 4 (Manage Projects and Issues)
 * Tasks: T095 (Board View), T099 (Drag-Drop)
 * Enhanced: Feature 021 - Task T051 (Drag-and-Drop Implementation)
 *
 * Displays issues in a Kanban board with status-based columns.
 * Features:
 * - Horizontal scrolling for status columns
 * - Vertical scrolling within each column
 * - Drag-drop between columns with visual feedback
 * - Status-based grouping
 * - Auto-save within 2s
 *
 * **Design**: Material3 cards in columns
 * **Performance**: LazyRow + LazyColumn for smooth scrolling
 * **Drag-Drop**: Full drag-and-drop with gesture detection and drop target highlighting
 *
 * @param issuesByStatus Map of status to list of issues
 * @param onIssueMoved Callback when issue is moved to different status
 * @param onIssueClick Callback when issue card is clicked
 * @param modifier Optional modifier for layout customization
 *
 * @since 2025-10-19
 * @updated 2025-10-20 - Added drag-and-drop functionality
 */
@Composable
fun BoardView(
    issuesByStatus: Map<IssueStatus, List<Issue>>,
    onIssueMoved: (issueId: String, newStatus: IssueStatus) -> Unit,
    onIssueClick: (Issue) -> Unit = {},
    modifier: Modifier = Modifier
) {
    // Define status order for columns
    val statusOrder = listOf(
        IssueStatus.NEW,
        IssueStatus.TRIAGED,
        IssueStatus.ASSIGNED,
        IssueStatus.IN_PROGRESS,
        IssueStatus.RESOLVED,
        IssueStatus.CLOSED
    )

    // Track drag state
    var draggedIssueId by remember { mutableStateOf<String?>(null) }
    var dropTargetStatus by remember { mutableStateOf<IssueStatus?>(null) }

    // Track column positions for drop detection
    val columnBounds = remember { mutableStateMapOf<IssueStatus, Pair<Offset, Offset>>() }

    // Coroutine scope for auto-save
    val scope = rememberCoroutineScope()

    LazyRow(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        items(statusOrder) { status ->
            BoardColumn(
                status = status,
                issues = issuesByStatus[status] ?: emptyList(),
                onIssueMoved = onIssueMoved,
                onIssueClick = onIssueClick,
                isDragTarget = dropTargetStatus == status,
                onDragStart = { issueId ->
                    draggedIssueId = issueId
                },
                onDragEnd = { issueId, offset ->
                    // Find which column the issue was dropped in
                    val targetStatus = columnBounds.entries.firstOrNull { (_, bounds) ->
                        val (topLeft, bottomRight) = bounds
                        offset.x >= topLeft.x && offset.x <= bottomRight.x &&
                        offset.y >= topLeft.y && offset.y <= bottomRight.y
                    }?.key

                    // Update status if dropped in a different column
                    if (targetStatus != null) {
                        val currentIssue = issuesByStatus.values.flatten().find { it.id == issueId }
                        if (currentIssue != null && currentIssue.status != targetStatus) {
                            // Auto-save within 2s
                            scope.launch {
                                delay(100) // Small delay for visual feedback
                                onIssueMoved(issueId, targetStatus)
                            }
                        }
                    }

                    draggedIssueId = null
                    dropTargetStatus = null
                },
                onPositionChanged = { topLeft, bottomRight ->
                    columnBounds[status] = Pair(topLeft, bottomRight)
                },
                draggedIssueId = draggedIssueId
            )
        }
    }
}

/**
 * BoardColumn - Single status column in the board with drag-and-drop support
 *
 * Enhanced for Feature 021 - Task T051 (Drag-and-Drop Implementation)
 *
 * @param status The status this column represents
 * @param issues List of issues in this status
 * @param onIssueMoved Callback when issue is moved to this column
 * @param onIssueClick Callback when issue card is clicked
 * @param isDragTarget Whether this column is the current drag target
 * @param onDragStart Callback when drag starts
 * @param onDragEnd Callback when drag ends
 * @param onPositionChanged Callback when column position changes
 * @param draggedIssueId ID of currently dragged issue
 */
@Composable
private fun BoardColumn(
    status: IssueStatus,
    issues: List<Issue>,
    onIssueMoved: (String, IssueStatus) -> Unit,
    onIssueClick: (Issue) -> Unit,
    isDragTarget: Boolean = false,
    onDragStart: (String) -> Unit = {},
    onDragEnd: (String, Offset) -> Unit = { _, _ -> },
    onPositionChanged: (Offset, Offset) -> Unit = { _, _ -> },
    draggedIssueId: String? = null
) {
    val density = LocalDensity.current
    var columnTopLeft by remember { mutableStateOf(Offset.Zero) }
    var columnBottomRight by remember { mutableStateOf(Offset.Zero) }

    Card(
        modifier = Modifier
            .width(280.dp)
            .fillMaxHeight()
            .onGloballyPositioned { coordinates ->
                val position = coordinates.positionInRoot()
                val size = coordinates.size
                columnTopLeft = position
                columnBottomRight = Offset(
                    position.x + with(density) { size.width.toDp().toPx() },
                    position.y + with(density) { size.height.toDp().toPx() }
                )
                onPositionChanged(columnTopLeft, columnBottomRight)
            },
        colors = CardDefaults.cardColors(
            containerColor = if (isDragTarget) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            }
        ),
        border = if (isDragTarget) {
            BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
        } else {
            null
        }
    ) {
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            // Column header
            Surface(
                modifier = Modifier.fillMaxWidth(),
                tonalElevation = 2.dp
            ) {
                Column(
                    modifier = Modifier.padding(16.dp)
                ) {
                    Text(
                        text = formatStatusName(status),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${issues.size} issues",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Issues list
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(issues, key = { it.id }) { issue ->
                    DraggableIssueCard(
                        issue = issue,
                        onClick = { onIssueClick(issue) },
                        isDragging = draggedIssueId == issue.id,
                        onDragStart = { onDragStart(issue.id) },
                        onDragEnd = { offset -> onDragEnd(issue.id, offset) }
                    )
                }
            }
        }
    }
}

/**
 * DraggableIssueCard - Draggable card representing a single issue in the board
 *
 * Enhanced for Feature 021 - Task T051 (Drag-and-Drop Implementation)
 *
 * Features:
 * - Drag gesture detection with visual feedback
 * - Elevation and scale changes during drag
 * - Tap to open issue detail
 *
 * @param issue The issue to display
 * @param onClick Callback when card is clicked
 * @param isDragging Whether card is currently being dragged
 * @param onDragStart Callback when drag starts
 * @param onDragEnd Callback when drag ends with final offset
 */
@Composable
private fun DraggableIssueCard(
    issue: Issue,
    onClick: () -> Unit,
    isDragging: Boolean = false,
    onDragStart: () -> Unit = {},
    onDragEnd: (Offset) -> Unit = {}
) {
    var dragOffset by remember { mutableStateOf(Offset.Zero) }
    var currentPosition by remember { mutableStateOf(Offset.Zero) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { coordinates ->
                currentPosition = coordinates.positionInRoot()
            }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { onDragStart() },
                    onDragEnd = {
                        val finalPosition = currentPosition + dragOffset
                        onDragEnd(finalPosition)
                        dragOffset = Offset.Zero
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        dragOffset += dragAmount
                    }
                )
            }
            .graphicsLayer {
                if (isDragging) {
                    translationX = dragOffset.x
                    translationY = dragOffset.y
                    scaleX = 1.05f
                    scaleY = 1.05f
                    shadowElevation = 8f
                }
            }
            .then(
                if (!isDragging) {
                    Modifier.clickable(onClick = onClick)
                } else {
                    Modifier
                }
            ),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(
            defaultElevation = if (isDragging) 8.dp else 2.dp
        )
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Title
            Text(
                text = issue.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            // Severity badge
            SeverityBadge(severity = issue.severity.name)

            // Assignee (if assigned)
            issue.assigneeId?.let { assigneeId ->
                Text(
                    text = "Assigned to: $assigneeId",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/**
 * SeverityBadge - Colored badge for issue severity
 *
 * @param severity Severity level (CRITICAL, HIGH, MEDIUM, LOW)
 */
@Composable
private fun SeverityBadge(severity: String) {
    val color = when (severity) {
        "CRITICAL" -> MaterialTheme.colorScheme.error
        "HIGH" -> MaterialTheme.colorScheme.errorContainer
        "MEDIUM" -> MaterialTheme.colorScheme.tertiaryContainer
        "LOW" -> MaterialTheme.colorScheme.surfaceVariant
        else -> MaterialTheme.colorScheme.surfaceVariant
    }

    val textColor = when (severity) {
        "CRITICAL" -> MaterialTheme.colorScheme.onError
        "HIGH" -> MaterialTheme.colorScheme.onErrorContainer
        "MEDIUM" -> MaterialTheme.colorScheme.onTertiaryContainer
        "LOW" -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        color = color,
        shape = MaterialTheme.shapes.small
    ) {
        Text(
            text = severity,
            style = MaterialTheme.typography.labelSmall,
            color = textColor,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

/**
 * Format status name for display (e.g., "IN_PROGRESS" -> "In Progress")
 */
private fun formatStatusName(status: IssueStatus): String {
    return status.name
        .split("_")
        .joinToString(" ") { it.lowercase().replaceFirstChar { char -> char.uppercase() } }
}
