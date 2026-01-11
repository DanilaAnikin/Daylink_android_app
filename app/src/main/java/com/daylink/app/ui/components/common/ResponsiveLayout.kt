package com.daylink.app.ui.components.common

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * ResponsiveLayout - Adaptive layouts for different screen sizes
 *
 * Features:
 * - Phone layouts (< 600dp): Single column
 * - Small tablets (600-839dp): Two columns
 * - Large tablets (840dp+): Three columns with sidebar
 * - Maintains 16dp margins as per design spec
 *
 * Part of Feature 020: Phase 9 - T133 (Responsive Layouts)
 *
 * Screen Size Breakpoints (Material Design):
 * - Compact: 0-599dp (phones)
 * - Medium: 600-839dp (small tablets, foldables)
 * - Expanded: 840dp+ (large tablets, desktops)
 */

/**
 * Screen size classification
 */
enum class WindowSize {
    COMPACT,    // < 600dp (phones)
    MEDIUM,     // 600-839dp (small tablets)
    EXPANDED    // 840dp+ (large tablets)
}

/**
 * Get current window size based on screen width
 */
@Composable
fun rememberWindowSize(): WindowSize {
    var result = WindowSize.COMPACT
    BoxWithConstraints {
        result = when {
            maxWidth < 600.dp -> WindowSize.COMPACT
            maxWidth < 840.dp -> WindowSize.MEDIUM
            else -> WindowSize.EXPANDED
        }
    }
    return result
}

/**
 * Adaptive layout that adjusts based on screen size
 *
 * Usage:
 * ```kotlin
 * ResponsiveLayout(
 *     phoneContent = { SingleColumnLayout() },
 *     tabletContent = { TwoColumnLayout() },
 *     largeTabletContent = { ThreeColumnLayout() }
 * )
 * ```
 */
@Composable
fun ResponsiveLayout(
    phoneContent: @Composable BoxScope.() -> Unit,
    tabletContent: @Composable BoxScope.() -> Unit = phoneContent,
    largeTabletContent: @Composable BoxScope.() -> Unit = tabletContent
) {
    BoxWithConstraints(
        modifier = Modifier.fillMaxSize()
    ) {
        when {
            maxWidth < 600.dp -> phoneContent()
            maxWidth < 840.dp -> tabletContent()
            else -> largeTabletContent()
        }
    }
}

/**
 * Adaptive column count for grids
 *
 * Returns:
 * - Phone: 1 column
 * - Small tablet: 2 columns
 * - Large tablet: 3 columns
 */
@Composable
fun adaptiveColumnCount(): Int {
    var result = 1
    BoxWithConstraints {
        result = when {
            maxWidth < 600.dp -> 1
            maxWidth < 840.dp -> 2
            else -> 3
        }
    }
    return result
}

/**
 * Adaptive content padding
 *
 * Returns:
 * - Phone: 16dp
 * - Tablet: 24dp
 * - Large tablet: 32dp
 */
@Composable
fun adaptiveContentPadding(): Dp {
    var result = 16.dp
    BoxWithConstraints {
        result = when {
            maxWidth < 600.dp -> 16.dp
            maxWidth < 840.dp -> 24.dp
            else -> 32.dp
        }
    }
    return result
}

/**
 * Adaptive max content width
 *
 * Returns:
 * - Phone: Full width
 * - Tablet: 800dp max
 * - Large tablet: 1200dp max
 */
@Composable
fun adaptiveMaxContentWidth(): Dp {
    var result = 600.dp
    BoxWithConstraints {
        result = when {
            maxWidth < 600.dp -> maxWidth
            maxWidth < 840.dp -> 800.dp
            else -> 1200.dp
        }
    }
    return result
}

/**
 * Two-column layout for tablets
 * Useful for list-detail patterns
 */
@Composable
fun TwoColumnLayout(
    leftContent: @Composable ColumnScope.() -> Unit,
    rightContent: @Composable ColumnScope.() -> Unit,
    modifier: Modifier = Modifier,
    leftWeight: Float = 0.4f,
    rightWeight: Float = 0.6f
) {
    Row(
        modifier = modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .weight(leftWeight)
                .fillMaxHeight()
                .padding(16.dp)
        ) {
            leftContent()
        }

        Column(
            modifier = Modifier
                .weight(rightWeight)
                .fillMaxHeight()
                .padding(16.dp)
        ) {
            rightContent()
        }
    }
}

/**
 * Three-column layout for large tablets
 * Useful for navigation + list + detail patterns
 */
@Composable
fun ThreeColumnLayout(
    navigationContent: @Composable ColumnScope.() -> Unit,
    listContent: @Composable ColumnScope.() -> Unit,
    detailContent: @Composable ColumnScope.() -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxSize()
    ) {
        // Navigation sidebar
        Column(
            modifier = Modifier
                .weight(0.2f)
                .fillMaxHeight()
                .padding(16.dp)
        ) {
            navigationContent()
        }

        // List view
        Column(
            modifier = Modifier
                .weight(0.3f)
                .fillMaxHeight()
                .padding(16.dp)
        ) {
            listContent()
        }

        // Detail view
        Column(
            modifier = Modifier
                .weight(0.5f)
                .fillMaxHeight()
                .padding(16.dp)
        ) {
            detailContent()
        }
    }
}

/**
 * Adaptive navigation pattern
 *
 * Returns:
 * - Phone: Bottom navigation
 * - Tablet: Side navigation rail
 * - Large tablet: Full sidebar
 */
@Composable
fun adaptiveNavigationPattern(): NavigationPattern {
    var result = NavigationPattern.BOTTOM
    BoxWithConstraints {
        result = when {
            maxWidth < 600.dp -> NavigationPattern.BOTTOM
            maxWidth < 840.dp -> NavigationPattern.RAIL
            else -> NavigationPattern.SIDEBAR
        }
    }
    return result
}

enum class NavigationPattern {
    BOTTOM,     // Bottom navigation bar
    RAIL,       // Compact navigation rail
    SIDEBAR     // Full sidebar
}
