/**
 * SkeletonLoader.kt - Loading State Shimmer Effects
 *
 * Part of Android Native Refactoring (Feature 017) implementing loading state animations.
 * Provides shimmer effect skeleton loaders for various content types (projects, tasks, issues)
 * per FR-060 loading state requirements.
 *
 * **Architecture Layer**: UI Component Layer
 * **Design Pattern**: Composable Skeleton Components with Animated Shimmer Effect
 * **Key Features**:
 * - Smooth 1.2s shimmer animation with linear gradient
 * - Skeleton loaders for ProjectCard, TaskItem, and IssueCard
 * - Material3 theme-aware colors with transparency
 * - Customizable shapes and sizes
 * - Infinite animation loop with restart repeat mode
 *
 * **Performance**: Uses rememberInfiniteTransition for efficient animation lifecycle management.
 *
 * @since 2025-01-14
 * @see ProjectCardSkeleton
 * @see TaskItemSkeleton
 * @see IssueCardSkeleton
 */
package com.daylink.app.ui.components.common

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Base shimmer effect component for loading states.
 *
 * Creates an animated linear gradient that moves diagonally across the content,
 * providing visual feedback during data loading operations. The shimmer uses
 * theme-aware colors with transparency for light/dark mode support.
 *
 * **Animation Details**:
 * - Duration: 1200ms per cycle
 * - Easing: Linear
 * - Repeat Mode: Restart (not reverse)
 * - Gradient: 3 color stops with varying alpha values
 *
 * **Usage Example**:
 * ```kotlin
 * ShimmerEffect(
 *     modifier = Modifier
 *         .width(100.dp)
 *         .height(20.dp),
 *     shape = RoundedCornerShape(4.dp)
 * )
 * ```
 *
 * @param modifier Modifier defining size and layout behavior
 * @param shape Shape to clip the shimmer effect (default: 12dp rounded corners)
 */
@Composable
fun ShimmerEffect(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(12.dp)
) {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val translateAnim by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1000f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = 1200,
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer_translate"
    )

    val shimmerColors = listOf(
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
    )

    val brush = Brush.linearGradient(
        colors = shimmerColors,
        start = Offset(translateAnim - 500f, translateAnim - 500f),
        end = Offset(translateAnim, translateAnim)
    )

    Box(
        modifier = modifier
            .clip(shape)
            .background(brush)
    )
}

/**
 * Skeleton loader matching ProjectCard layout.
 *
 * Displays animated placeholder shimmer effects for:
 * - Project title (60% width, 20dp height)
 * - Status badge (80dp width, 24dp height)
 * - Progress bar (full width, 8dp height)
 * - Assignee avatars (3 overlapping circular avatars, 32dp each)
 *
 * Used during initial project list loading or refresh operations.
 *
 * @param modifier Optional modifier for layout positioning
 */
@Composable
fun ProjectCardSkeleton(
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Title
        ShimmerEffect(
            modifier = Modifier
                .fillMaxWidth(0.6f)
                .height(20.dp)
        )

        // Status badge
        ShimmerEffect(
            modifier = Modifier
                .width(80.dp)
                .height(24.dp)
        )

        // Progress bar
        ShimmerEffect(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
        )

        // Assignee avatars
        Row(
            horizontalArrangement = Arrangement.spacedBy((-8).dp)
        ) {
            repeat(3) {
                ShimmerEffect(
                    modifier = Modifier.size(32.dp),
                    shape = CircleShape
                )
            }
        }
    }
}

/**
 * Skeleton loader matching TaskItem layout.
 *
 * Displays animated placeholder shimmer effects for:
 * - Checkbox (24dp square with 4dp rounded corners)
 * - Task title (70% width, 16dp height)
 * - Status and priority badges (60dp width each, 20dp height)
 * - Assignee avatar (32dp circle)
 *
 * Used in task lists during loading or when fetching dependencies.
 *
 * @param modifier Optional modifier for layout positioning
 */
@Composable
fun TaskItemSkeleton(
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Checkbox
        ShimmerEffect(
            modifier = Modifier.size(24.dp),
            shape = RoundedCornerShape(4.dp)
        )

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // Title
            ShimmerEffect(
                modifier = Modifier
                    .fillMaxWidth(0.7f)
                    .height(16.dp)
            )

            // Status and priority
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ShimmerEffect(
                    modifier = Modifier
                        .width(60.dp)
                        .height(20.dp)
                )
                ShimmerEffect(
                    modifier = Modifier
                        .width(60.dp)
                        .height(20.dp)
                )
            }
        }

        // Assignee avatar
        ShimmerEffect(
            modifier = Modifier.size(32.dp),
            shape = CircleShape
        )
    }
}

/**
 * Skeleton loader matching IssueCard layout.
 *
 * Displays animated placeholder shimmer effects for:
 * - Issue title (80% width, 18dp height)
 * - Badge row (3 badges: severity, impact, queue - 70dp width each, 24dp height)
 * - Timestamp (100dp width, 14dp height)
 *
 * Used in issue triage queues and issue list screens during loading.
 *
 * @param modifier Optional modifier for layout positioning
 */
@Composable
fun IssueCardSkeleton(
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Title
        ShimmerEffect(
            modifier = Modifier
                .fillMaxWidth(0.8f)
                .height(18.dp)
        )

        // Badges row
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ShimmerEffect(
                modifier = Modifier
                    .width(70.dp)
                    .height(24.dp)
            )
            ShimmerEffect(
                modifier = Modifier
                    .width(70.dp)
                    .height(24.dp)
            )
            ShimmerEffect(
                modifier = Modifier
                    .width(70.dp)
                    .height(24.dp)
            )
        }

        // Timestamp
        ShimmerEffect(
            modifier = Modifier
                .width(100.dp)
                .height(14.dp)
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun ProjectCardSkeletonPreview() {
    MaterialTheme {
        Column {
            ProjectCardSkeleton()
            ProjectCardSkeleton()
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun TaskItemSkeletonPreview() {
    MaterialTheme {
        Column {
            TaskItemSkeleton()
            TaskItemSkeleton()
            TaskItemSkeleton()
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun IssueCardSkeletonPreview() {
    MaterialTheme {
        Column {
            IssueCardSkeleton()
            IssueCardSkeleton()
        }
    }
}
