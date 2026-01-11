/**
 * OfflineIndicator.kt - Network Status Indicators
 *
 * Part of Android Native Refactoring (Feature 017) implementing offline status indicators
 * per FR-044 requirements. Provides visual feedback when device is offline and shows
 * pending sync item counts from the outbox.
 *
 * **Architecture Layer**: UI Component Layer
 * **Design Pattern**: Animated Status Indicators with NetworkMonitor Integration
 * **Key Features**:
 * - Compact badge for TopAppBar actions area
 * - Badge variant showing only icon with count
 * - Full-width banner for prominent notifications
 * - Amber/yellow warning colors per Material Design
 * - Animated visibility transitions (fade, slide, expand)
 * - Pending changes count display
 * - Accessibility support with descriptive content
 *
 * **Integration**: Works with NetworkMonitor to track connectivity and OutboxDao
 * to count pending sync items.
 *
 * @since 2025-01-14
 * @see NetworkMonitor
 * @see OutboxDao
 */
package com.daylink.app.ui.components.common

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Compact offline status indicator for TopAppBar actions.
 *
 * Displays amber/yellow rounded badge with CloudOff icon and "Offline" text.
 * Shows pending changes count in parentheses when items are queued in outbox.
 * Animates in/out with fade and vertical slide transitions.
 *
 * **Visibility**: Only shown when isOnline = false
 * **Colors**: Amber background (#FFC107) with dark brown text (#3E2723)
 * **Accessibility**: Announces offline status and pending count to screen readers
 *
 * **Usage Example**:
 * ```kotlin
 * TopAppBar(
 *     title = { Text("Projects") },
 *     actions = {
 *         val isOnline by viewModel.isOnline.collectAsState()
 *         val pendingCount by viewModel.pendingChangesCount.collectAsState()
 *         OfflineIndicator(
 *             isOnline = isOnline,
 *             pendingChangesCount = pendingCount
 *         )
 *     }
 * )
 * ```
 *
 * @param isOnline Current network connectivity status
 * @param modifier Optional modifier for layout customization
 * @param pendingChangesCount Number of items waiting to sync (from outbox)
 */
@OptIn(ExperimentalAnimationApi::class)
@Composable
fun OfflineIndicator(
    isOnline: Boolean,
    modifier: Modifier = Modifier,
    pendingChangesCount: Int = 0 // Number of items in outbox
) {
    // Animate visibility
    AnimatedVisibility(
        visible = !isOnline,
        enter = fadeIn() + slideInVertically(),
        exit = fadeOut() + slideOutVertically(),
        modifier = modifier
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color(0xFFFFC107), // Amber/Yellow warning color
            modifier = Modifier
                .padding(horizontal = 8.dp)
                .semantics {
                    contentDescription = if (pendingChangesCount > 0) {
                        "Offline mode. $pendingChangesCount changes waiting to sync when connected"
                    } else {
                        "Offline mode. Changes will sync when connected"
                    }
                }
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.CloudOff,
                    contentDescription = null, // Parent has contentDescription
                    tint = Color(0xFF3E2723), // Dark brown for contrast
                    modifier = Modifier.size(18.dp)
                )

                Text(
                    text = if (pendingChangesCount > 0) {
                        "Offline ($pendingChangesCount)"
                    } else {
                        "Offline"
                    },
                    color = Color(0xFF3E2723), // Dark brown for contrast
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

/**
 * Icon-only offline indicator with numeric badge.
 *
 * Minimal variant showing only CloudOff icon with deep orange badge displaying
 * pending count. Suitable for tight toolbar spaces or secondary indicators.
 * Uses scale and fade animations for visibility transitions.
 *
 * **Badge**: Only shown when pendingChangesCount > 0
 * **Count Display**: Shows "99+" for counts over 99
 * **Colors**: Yellow icon (#FFC107) with deep orange badge (#FF6F00)
 *
 * @param isOnline Current network connectivity status
 * @param pendingChangesCount Number of items waiting to sync
 * @param modifier Optional modifier for layout customization
 */
@Composable
fun OfflineIndicatorBadge(
    isOnline: Boolean,
    pendingChangesCount: Int = 0,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = !isOnline,
        enter = scaleIn() + fadeIn(),
        exit = scaleOut() + fadeOut(),
        modifier = modifier
    ) {
        BadgedBox(
            badge = {
                if (pendingChangesCount > 0) {
                    Badge(
                        containerColor = Color(0xFFFF6F00), // Deep orange
                        contentColor = Color.White
                    ) {
                        Text(
                            text = if (pendingChangesCount > 99) "99+" else pendingChangesCount.toString(),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        ) {
            Icon(
                imageVector = Icons.Default.CloudOff,
                contentDescription = if (pendingChangesCount > 0) {
                    "Offline mode. $pendingChangesCount changes waiting to sync"
                } else {
                    "Offline mode. Changes will sync when connected"
                },
                tint = Color(0xFFFFC107), // Amber/Yellow
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

/**
 * Full-width banner for prominent offline status notification.
 *
 * Displays expanded offline message with icon, title, description, and optional
 * "Sync Now" action button. Uses vertical expand/shrink animations. Suitable for
 * settings screens or when user has been offline for extended periods.
 *
 * **Layout**: Icon, title "You're offline", description with pending count, Sync button
 * **Colors**: Light amber background (#FFF3E0) with deep orange icon (#FF6F00)
 * **Action**: Optional sync button shown only when back online
 *
 * **Usage Example**:
 * ```kotlin
 * OfflineBanner(
 *     isOnline = isOnline,
 *     pendingChangesCount = outboxCount,
 *     onSyncNowClick = { viewModel.forceSyncNow() }
 * )
 * ```
 *
 * @param isOnline Current network connectivity status
 * @param pendingChangesCount Number of items waiting to sync
 * @param onSyncNowClick Optional callback for manual sync trigger
 * @param modifier Optional modifier for layout customization
 */
@Composable
fun OfflineBanner(
    isOnline: Boolean,
    pendingChangesCount: Int = 0,
    onSyncNowClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = !isOnline,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
        modifier = modifier
    ) {
        Surface(
            color = Color(0xFFFFF3E0), // Light amber background
            modifier = Modifier
                .fillMaxWidth()
                .semantics {
                    contentDescription = "Offline banner. $pendingChangesCount changes pending sync"
                }
        ) {
            Row(
                modifier = Modifier
                    .padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.CloudOff,
                    contentDescription = null,
                    tint = Color(0xFFFF6F00), // Deep orange
                    modifier = Modifier.size(28.dp)
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "You're offline",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF3E2723)
                    )

                    Text(
                        text = if (pendingChangesCount > 0) {
                            "$pendingChangesCount changes will sync when connected"
                        } else {
                            "Changes will sync when connected"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF5D4037)
                    )
                }

                if (onSyncNowClick != null && isOnline) {
                    TextButton(
                        onClick = onSyncNowClick,
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = Color(0xFFFF6F00)
                        )
                    ) {
                        Text("Sync Now")
                    }
                }
            }
        }
    }
}
