package com.daylink.app.ui.components.project

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp

/**
 * Linear progress indicator with percentage text (0-100%).
 * Color-coded: green (>80%), yellow (40-79%), red (<40%)
 */
@Composable
fun ProjectProgressBar(
    progress: Int,
    modifier: Modifier = Modifier,
    showPercentage: Boolean = true,
    animated: Boolean = true
) {
    val normalizedProgress = progress.coerceIn(0, 100) / 100f

    val animatedProgress by animateFloatAsState(
        targetValue = if (animated) normalizedProgress else normalizedProgress,
        label = "progress_animation"
    )

    val progressColor = when {
        progress >= 80 -> Color(0xFF34C759) // Green - high completion
        progress >= 40 -> Color(0xFFFFCC00) // Yellow - medium completion
        else -> Color(0xFFFF3B30) // Red - low completion
    }

    Column(
        modifier = modifier.semantics {
            contentDescription = "Project progress: $progress percent complete"
        }
    ) {
        if (showPercentage) {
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
                    text = "$progress%",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Spacer(modifier = Modifier.height(4.dp))
        }

        LinearProgressIndicator(
            progress = { animatedProgress },
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp),
            color = progressColor,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
            strokeCap = StrokeCap.Round
        )
    }
}

/**
 * Compact progress bar without label (for use in cards).
 * T141: Color-coded based on completion percentage
 */
@Composable
fun CompactProgressBar(
    progress: Int,
    modifier: Modifier = Modifier
) {
    val normalizedProgress = progress.coerceIn(0, 100) / 100f

    val progressColor = when {
        progress > 80 -> Color(0xFF34C759) // Green - high completion
        progress >= 40 -> Color(0xFFFFCC00) // Yellow - medium completion
        progress > 0 -> Color(0xFFFF3B30) // Red - low completion
        else -> Color(0xFF8E8E93) // Gray - no progress
    }

    LinearProgressIndicator(
        progress = { normalizedProgress },
        modifier = modifier
            .fillMaxWidth()
            .height(6.dp)
            .semantics {
                contentDescription = "$progress percent complete"
            },
        color = progressColor,
        trackColor = MaterialTheme.colorScheme.surfaceVariant,
        strokeCap = StrokeCap.Round
    )
}

/**
 * Task status breakdown with visual chips.
 * Shows task counts by status (e.g., "6 done, 2 in progress, 2 to-do")
 * T142: Verified - displays with colored circle indicators
 */
@Composable
fun TaskStatusBreakdown(
    doneCount: Int,
    inProgressCount: Int,
    todoCount: Int,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .semantics {
                contentDescription = "$doneCount tasks done, $inProgressCount in progress, $todoCount to do"
            },
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // T142: Green checkmark indicator for done tasks
        StatusChip(
            count = doneCount,
            label = "done",
            color = Color(0xFF34C759) // Green
        )

        // T142: Orange/yellow circle indicator for in-progress tasks
        StatusChip(
            count = inProgressCount,
            label = "in progress",
            color = Color(0xFFFFCC00) // Orange/Yellow
        )

        // T142: Gray circle indicator for to-do tasks
        StatusChip(
            count = todoCount,
            label = "to-do",
            color = Color(0xFF8E8E93) // Gray
        )
    }
}

@Composable
private fun StatusChip(
    count: Int,
    label: String,
    color: Color
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        // T142: Circle indicator (could be enhanced with checkmark icon for done)
        Box(
            modifier = Modifier
                .size(8.dp)
                .background(color, CircleShape)
        )

        Text(
            text = "$count $label",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun ProjectProgressBarPreview() {
    MaterialTheme {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            ProjectProgressBar(progress = 85)
            ProjectProgressBar(progress = 60)
            ProjectProgressBar(progress = 25)
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun CompactProgressBarPreview() {
    MaterialTheme {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CompactProgressBar(progress = 75)
            CompactProgressBar(progress = 50)
            CompactProgressBar(progress = 15)
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun TaskStatusBreakdownPreview() {
    MaterialTheme {
        TaskStatusBreakdown(
            doneCount = 6,
            inProgressCount = 2,
            todoCount = 2,
            modifier = Modifier.padding(16.dp)
        )
    }
}
