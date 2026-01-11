package com.daylink.app.ui.sync

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.daylink.app.data.local.enums.SyncStatus

/**
 * SyncStatusIndicator - Visual indicator for entity sync status
 *
 * Displays sync state using icons and colors:
 * - SYNCED: Green checkmark (static)
 * - PENDING_SYNC: Blue rotating sync icon (animated)
 * - SYNC_FAILED: Red error icon (static)
 * - CONFLICT: Orange warning icon (static)
 *
 * ## Variants
 * 1. Icon only (compact) - for list items
 * 2. Icon + text (expanded) - for detail screens
 * 3. Badge dot (minimal) - for navigation items
 *
 * ## Usage
 * ```kotlin
 * // In list item
 * SyncStatusIndicator(
 *     status = page.syncStatus,
 *     size = SyncStatusSize.SMALL
 * )
 *
 * // In top bar
 * SyncStatusIndicator(
 *     status = syncStatus,
 *     size = SyncStatusSize.MEDIUM,
 *     showLabel = true
 * )
 * ```
 *
 * Part of Feature 020: Phase 8 - User Story 6 (Sync and Offline Access)
 * Task: T126
 */
@Composable
fun SyncStatusIndicator(
    status: SyncStatus,
    modifier: Modifier = Modifier,
    size: SyncStatusSize = SyncStatusSize.SMALL,
    showLabel: Boolean = false
) {
    val (icon, color, label) = when (status) {
        SyncStatus.SYNCED -> Triple(
            Icons.Default.CheckCircle,
            Color(0xFF4CAF50), // Green
            "Synced"
        )
        SyncStatus.PENDING_SYNC -> Triple(
            Icons.Default.Sync,
            Color(0xFF2196F3), // Blue
            "Syncing"
        )
        SyncStatus.SYNC_FAILED -> Triple(
            Icons.Default.Error,
            Color(0xFFF44336), // Red
            "Failed"
        )
        SyncStatus.CONFLICT -> Triple(
            Icons.Default.CloudOff,
            Color(0xFFFF9800), // Orange
            "Conflict"
        )
        SyncStatus.LOCAL_ONLY -> Triple(
            Icons.Default.CloudOff,
            Color(0xFF9E9E9E), // Gray
            "Local Only"
        )
    }

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        SyncIcon(
            icon = icon,
            color = color,
            size = size.iconSize,
            isAnimated = status == SyncStatus.PENDING_SYNC
        )

        if (showLabel) {
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = size.labelSize
                ),
                color = color,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

/**
 * Sync status icon with optional rotation animation
 */
@Composable
private fun SyncIcon(
    icon: ImageVector,
    color: Color,
    size: Dp,
    isAnimated: Boolean
) {
    if (isAnimated) {
        // Rotating sync icon
        val infiniteTransition = rememberInfiniteTransition(label = "sync_rotation")
        val rotation by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "sync_rotation"
        )

        Icon(
            imageVector = icon,
            contentDescription = "Syncing",
            tint = color,
            modifier = Modifier
                .size(size)
                .rotate(rotation)
        )
    } else {
        // Static icon
        Icon(
            imageVector = icon,
            contentDescription = "Sync status",
            tint = color,
            modifier = Modifier.size(size)
        )
    }
}

/**
 * Badge dot variant (minimal)
 */
@Composable
fun SyncStatusBadge(
    status: SyncStatus,
    modifier: Modifier = Modifier,
    size: Dp = 8.dp
) {
    val color = when (status) {
        SyncStatus.SYNCED -> Color(0xFF4CAF50) // Green
        SyncStatus.PENDING_SYNC -> Color(0xFF2196F3) // Blue
        SyncStatus.SYNC_FAILED -> Color(0xFFF44336) // Red
        SyncStatus.CONFLICT -> Color(0xFFFF9800) // Orange
        SyncStatus.LOCAL_ONLY -> Color(0xFF9E9E9E) // Gray
    }

    Box(
        modifier = modifier
            .size(size)
            .background(color, CircleShape)
    )
}

/**
 * Size variants for sync status indicator
 */
enum class SyncStatusSize(val iconSize: Dp, val labelSize: androidx.compose.ui.unit.TextUnit) {
    SMALL(14.dp, 10.sp),    // List items
    MEDIUM(18.dp, 12.sp),   // Cards
    LARGE(24.dp, 14.sp)     // Detail screens
}

/**
 * Previews
 */
@Preview(showBackground = true, backgroundColor = 0xFFFFFFFF)
@Composable
private fun SyncStatusIndicatorPreview() {
    MaterialTheme {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text("Icon Only (Small)", style = MaterialTheme.typography.labelMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                SyncStatusIndicator(SyncStatus.SYNCED, size = SyncStatusSize.SMALL)
                SyncStatusIndicator(SyncStatus.PENDING_SYNC, size = SyncStatusSize.SMALL)
                SyncStatusIndicator(SyncStatus.SYNC_FAILED, size = SyncStatusSize.SMALL)
                SyncStatusIndicator(SyncStatus.CONFLICT, size = SyncStatusSize.SMALL)
            }

            Text("With Label (Medium)", style = MaterialTheme.typography.labelMedium)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SyncStatusIndicator(
                    SyncStatus.SYNCED,
                    size = SyncStatusSize.MEDIUM,
                    showLabel = true
                )
                SyncStatusIndicator(
                    SyncStatus.PENDING_SYNC,
                    size = SyncStatusSize.MEDIUM,
                    showLabel = true
                )
                SyncStatusIndicator(
                    SyncStatus.SYNC_FAILED,
                    size = SyncStatusSize.MEDIUM,
                    showLabel = true
                )
                SyncStatusIndicator(
                    SyncStatus.CONFLICT,
                    size = SyncStatusSize.MEDIUM,
                    showLabel = true
                )
            }

            Text("Badge Dots", style = MaterialTheme.typography.labelMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SyncStatusBadge(SyncStatus.SYNCED)
                SyncStatusBadge(SyncStatus.PENDING_SYNC)
                SyncStatusBadge(SyncStatus.SYNC_FAILED)
                SyncStatusBadge(SyncStatus.CONFLICT)
            }

            Text("Large with Label", style = MaterialTheme.typography.labelMedium)
            SyncStatusIndicator(
                SyncStatus.PENDING_SYNC,
                size = SyncStatusSize.LARGE,
                showLabel = true
            )
        }
    }
}
