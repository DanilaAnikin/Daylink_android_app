package com.daylink.app.ui.database.components

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.daylink.app.data.local.entities.TaskEntity
import com.daylink.app.ui.content.StatusChip
import com.daylink.app.ui.content.UserAvatar
import java.text.SimpleDateFormat
import java.util.*

/**
 * TaskCard - Task card component for board and gallery views
 *
 * Features:
 * - 80-120dp height card
 * - Title (16sp)
 * - Status badge
 * - Owner avatar (24dp)
 * - Due date (14sp)
 * - Tap to open task detail
 * - Draggable for board view
 *
 * Part of Feature 021 - Notion-Like UI & Navigation Refactoring
 * Task: T046
 *
 * ## Layout Specifications
 * - Card height: 80-120dp (adaptive based on content)
 * - Title: 16sp, max 2 lines
 * - Avatar: 24dp circular
 * - Due date: 14sp
 * - Spacing: 8dp between elements
 * - Padding: 12dp
 *
 * ## Draggable Behavior
 * - Long press to initiate drag
 * - Visual feedback during drag (elevation, scale)
 * - Used in BoardView for status column changes
 *
 * ## Accessibility
 * - Content descriptions
 * - Touch target: 48dp minimum
 * - High contrast colors
 *
 * @param task TaskEntity to display
 * @param onClick Callback when card is tapped
 * @param onDragStart Callback when drag starts (for board view)
 * @param onDragEnd Callback when drag ends (for board view)
 * @param isDraggable Whether card supports dragging
 * @param modifier Optional modifier
 */
@Composable
fun TaskCard(
    task: TaskEntity,
    onClick: () -> Unit,
    onDragStart: (() -> Unit)? = null,
    onDragEnd: ((Offset) -> Unit)? = null,
    isDraggable: Boolean = false,
    modifier: Modifier = Modifier
) {
    var dragOffset by remember { mutableStateOf(Offset.Zero) }
    var isDragging by remember { mutableStateOf(false) }

    Card(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 80.dp, max = 120.dp)
            .testTag("task_card_${task.id}")
            .then(
                if (isDraggable) {
                    Modifier.pointerInput(Unit) {
                        detectDragGestures(
                            onDragStart = {
                                isDragging = true
                                onDragStart?.invoke()
                            },
                            onDragEnd = {
                                isDragging = false
                                onDragEnd?.invoke(dragOffset)
                                dragOffset = Offset.Zero
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                dragOffset += dragAmount
                            }
                        )
                    }
                } else {
                    Modifier
                }
            )
            .graphicsLayer {
                if (isDragging) {
                    translationX = dragOffset.x
                    translationY = dragOffset.y
                    scaleX = 1.05f
                    scaleY = 1.05f
                    shadowElevation = 8f
                }
            },
        elevation = CardDefaults.cardElevation(
            defaultElevation = if (isDragging) 8.dp else 2.dp
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Task title
            Text(
                text = task.title,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.weight(1f))

            // Bottom row: Status, Owner, Due Date
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Status badge
                StatusChip(
                    status = task.status.name,
                    modifier = Modifier.testTag("task_card_status")
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Due date if exists
                    task.dueDate?.let { dueDate ->
                        DueDateLabel(
                            dueDate = dueDate,
                            modifier = Modifier.testTag("task_card_due_date")
                        )
                    }

                    // Owner avatar if exists
                    task.assigneeId?.let { assigneeId ->
                        // Note: UserAvatar will show first letter of name or "?" if null
                        // In production, assignee user data should be fetched from UserDao
                        // and passed as part of TaskEntity or loaded separately
                        UserAvatar(
                            url = null, // Avatar URL would come from User entity
                            name = "?", // Placeholder until user data is fetched
                            modifier = Modifier
                                .size(24.dp)
                                .testTag("task_card_avatar")
                        )
                    }
                }
            }
        }
    }
}

/**
 * Due date label with color coding
 */
@Composable
private fun DueDateLabel(
    dueDate: Long,
    modifier: Modifier = Modifier
) {
    val now = System.currentTimeMillis()
    val isOverdue = dueDate < now
    val isUpcoming = dueDate - now < 24 * 60 * 60 * 1000 // Within 24 hours

    val textColor = when {
        isOverdue -> MaterialTheme.colorScheme.error
        isUpcoming -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Text(
        text = formatDueDate(dueDate),
        fontSize = 14.sp,
        color = textColor,
        modifier = modifier
    )
}

/**
 * Format due date for display
 */
private fun formatDueDate(dueDate: Long): String {
    val now = System.currentTimeMillis()
    val diff = dueDate - now

    return when {
        diff < 0 -> {
            // Overdue
            val daysPast = (-diff) / (24 * 60 * 60 * 1000)
            when {
                daysPast < 1 -> "Overdue"
                daysPast == 1L -> "1 day overdue"
                else -> "$daysPast days overdue"
            }
        }
        diff < 24 * 60 * 60 * 1000 -> {
            // Due today
            "Due today"
        }
        diff < 48 * 60 * 60 * 1000 -> {
            // Due tomorrow
            "Due tomorrow"
        }
        diff < 7 * 24 * 60 * 60 * 1000 -> {
            // Due within a week
            val days = diff / (24 * 60 * 60 * 1000)
            "Due in $days days"
        }
        else -> {
            // Format as date
            val formatter = SimpleDateFormat("MMM dd", Locale.getDefault())
            formatter.format(Date(dueDate))
        }
    }
}

/**
 * Compact TaskCard for list views
 *
 * Variant with reduced height and horizontal layout.
 *
 * @param task TaskEntity to display
 * @param onClick Callback when card is tapped
 * @param modifier Optional modifier
 */
@Composable
fun CompactTaskCard(
    task: TaskEntity,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .height(60.dp)
            .testTag("compact_task_card_${task.id}"),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Left: Title
            Text(
                text = task.title,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            // Right: Status and avatar
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusChip(status = task.status.name)

                task.assigneeId?.let { assigneeId ->
                    // Placeholder until user data is fetched
                    UserAvatar(
                        url = null,
                        name = "?",
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
    }
}

/**
 * TaskCard skeleton for loading state
 *
 * Displays placeholder content while tasks are loading.
 */
@Composable
fun TaskCardSkeleton(
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .height(100.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Title skeleton
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.7f)
                    .height(16.dp)
                    .graphicsLayer {
                        alpha = 0.3f
                    }
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.onSurface,
                    shape = MaterialTheme.shapes.small
                ) {}
            }

            Spacer(modifier = Modifier.weight(1f))

            // Bottom row skeleton
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Status skeleton
                Box(
                    modifier = Modifier
                        .width(60.dp)
                        .height(24.dp)
                        .graphicsLayer {
                            alpha = 0.3f
                        }
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.onSurface,
                        shape = MaterialTheme.shapes.small
                    ) {}
                }

                // Avatar skeleton
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .graphicsLayer {
                            alpha = 0.3f
                        }
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.onSurface,
                        shape = MaterialTheme.shapes.extraLarge
                    ) {}
                }
            }
        }
    }
}
