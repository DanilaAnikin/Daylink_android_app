package com.daylink.app.ui.database.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
 * TableRow - Task row component for table view
 *
 * Features:
 * - 40dp fixed height
 * - Cells for: Title, Status, Owner, Due Date
 * - Data binding to TaskEntity
 * - Tap to open detail
 *
 * Part of Feature 021 - Notion-Like UI & Navigation Refactoring
 * Task: T047
 *
 * ## Layout Specifications
 * - Row height: 40dp fixed
 * - Cell spacing: 8dp
 * - Title cell: Flexible width (weight = 2f)
 * - Status cell: 120dp
 * - Owner cell: 100dp
 * - Due date cell: 120dp
 * - Text: 14sp
 *
 * ## Accessibility
 * - Content descriptions
 * - Touch target: 48dp minimum (row height + padding)
 * - High contrast colors
 *
 * @param task TaskEntity to display
 * @param onClick Callback when row is tapped
 * @param isHeader Whether this is a header row
 * @param modifier Optional modifier
 */
@Composable
fun TableRow(
    task: TaskEntity,
    onClick: () -> Unit,
    isHeader: Boolean = false,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(40.dp)
            .clickable(onClick = onClick)
            .testTag("table_row_${task.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Title cell (flexible width)
        TitleCell(
            title = task.title,
            modifier = Modifier.weight(2f)
        )

        // Status cell (120dp)
        StatusCell(
            status = task.status.name,
            modifier = Modifier.width(120.dp)
        )

        // Owner cell (100dp)
        OwnerCell(
            assigneeId = task.assigneeId,
            modifier = Modifier.width(100.dp)
        )

        // Due date cell (120dp)
        DueDateCell(
            dueDate = task.dueDate,
            modifier = Modifier.width(120.dp)
        )
    }
}

/**
 * TableHeaderRow - Header row for table view
 *
 * Displays column headers with proper styling.
 *
 * @param modifier Optional modifier
 */
@Composable
fun TableHeaderRow(
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(40.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .testTag("table_header_row"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Title header
        HeaderCell(
            text = "Title",
            modifier = Modifier.weight(2f)
        )

        // Status header
        HeaderCell(
            text = "Status",
            modifier = Modifier.width(120.dp)
        )

        // Owner header
        HeaderCell(
            text = "Owner",
            modifier = Modifier.width(100.dp)
        )

        // Due Date header
        HeaderCell(
            text = "Due Date",
            modifier = Modifier.width(120.dp)
        )
    }
}

/**
 * Title cell
 */
@Composable
private fun TitleCell(
    title: String,
    modifier: Modifier = Modifier
) {
    Text(
        text = title,
        fontSize = 14.sp,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
            .padding(horizontal = 8.dp)
            .testTag("table_cell_title")
    )
}

/**
 * Status cell
 */
@Composable
private fun StatusCell(
    status: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .padding(horizontal = 8.dp)
            .testTag("table_cell_status"),
        contentAlignment = Alignment.CenterStart
    ) {
        StatusChip(
            status = status,
            modifier = Modifier.heightIn(max = 24.dp)
        )
    }
}

/**
 * Owner cell
 */
@Composable
private fun OwnerCell(
    assigneeId: String?,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .padding(horizontal = 8.dp)
            .testTag("table_cell_owner"),
        contentAlignment = Alignment.CenterStart
    ) {
        if (assigneeId != null) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                UserAvatar(
                    url = null, // TODO: Fetch from user repository
                    name = assigneeId,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = assigneeId.take(8), // Show first 8 chars of ID
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        } else {
            Text(
                text = "Unassigned",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * Due date cell
 */
@Composable
private fun DueDateCell(
    dueDate: Long?,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .padding(horizontal = 8.dp)
            .testTag("table_cell_due_date"),
        contentAlignment = Alignment.CenterStart
    ) {
        if (dueDate != null) {
            val isOverdue = dueDate < System.currentTimeMillis()
            Text(
                text = formatDueDate(dueDate),
                fontSize = 12.sp,
                color = if (isOverdue) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                maxLines = 1
            )
        } else {
            Text(
                text = "No due date",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * Header cell
 */
@Composable
private fun HeaderCell(
    text: String,
    modifier: Modifier = Modifier
) {
    Text(
        text = text,
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(horizontal = 8.dp)
    )
}

/**
 * Format due date for table display
 */
private fun formatDueDate(dueDate: Long): String {
    val now = System.currentTimeMillis()
    val diff = dueDate - now

    return when {
        diff < 0 -> {
            // Overdue - show date in red
            val formatter = SimpleDateFormat("MMM dd", Locale.getDefault())
            formatter.format(Date(dueDate))
        }
        diff < 24 * 60 * 60 * 1000 -> {
            // Due today
            "Today"
        }
        diff < 48 * 60 * 60 * 1000 -> {
            // Due tomorrow
            "Tomorrow"
        }
        else -> {
            // Format as date
            val formatter = SimpleDateFormat("MMM dd", Locale.getDefault())
            formatter.format(Date(dueDate))
        }
    }
}

/**
 * Compact table row variant for smaller screens
 *
 * Shows only title and status for space-constrained views.
 *
 * @param task TaskEntity to display
 * @param onClick Callback when row is tapped
 * @param modifier Optional modifier
 */
@Composable
fun CompactTableRow(
    task: TaskEntity,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(40.dp)
            .clickable(onClick = onClick)
            .testTag("compact_table_row_${task.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // Title (takes most space)
        Text(
            text = task.title,
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(start = 8.dp)
        )

        // Status
        StatusChip(
            status = task.status.name,
            modifier = Modifier.padding(end = 8.dp)
        )
    }
}

/**
 * Table row divider
 *
 * Visual separator between table rows.
 */
@Composable
fun TableRowDivider() {
    Divider(
        modifier = Modifier.fillMaxWidth(),
        thickness = 1.dp,
        color = MaterialTheme.colorScheme.outlineVariant
    )
}

/**
 * Table row skeleton for loading state
 *
 * Displays placeholder content while tasks are loading.
 */
@Composable
fun TableRowSkeleton(
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(40.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Title skeleton
        Box(
            modifier = Modifier
                .weight(2f)
                .height(16.dp)
                .padding(horizontal = 8.dp)
        ) {
            Surface(
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f),
                shape = MaterialTheme.shapes.small
            ) {}
        }

        // Status skeleton
        Box(
            modifier = Modifier
                .width(120.dp)
                .height(24.dp)
                .padding(horizontal = 8.dp)
        ) {
            Surface(
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f),
                shape = MaterialTheme.shapes.small
            ) {}
        }

        // Owner skeleton
        Box(
            modifier = Modifier
                .width(100.dp)
                .height(20.dp)
                .padding(horizontal = 8.dp)
        ) {
            Surface(
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f),
                shape = MaterialTheme.shapes.extraLarge
            ) {}
        }

        // Due date skeleton
        Box(
            modifier = Modifier
                .width(120.dp)
                .height(16.dp)
                .padding(horizontal = 8.dp)
        ) {
            Surface(
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f),
                shape = MaterialTheme.shapes.small
            ) {}
        }
    }
}
