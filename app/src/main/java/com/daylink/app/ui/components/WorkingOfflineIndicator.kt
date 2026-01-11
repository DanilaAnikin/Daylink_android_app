package com.daylink.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * WorkingOfflineIndicator - Indicator shown when backend returns 503/504 errors.
 *
 * Part of Phase 6: User Story 4 (Feature 018) implementing offline mode handling.
 * This component provides visual feedback when the backend is temporarily unavailable.
 *
 * **Features**:
 * - Shown in TopAppBar subtitle when backend unavailable
 * - Text: "Working offline"
 * - Icon: Cloud with slash
 * - Automatically removed when backend recovers and sync succeeds
 * - Triggers on 503/504 HTTP errors
 *
 * **Acceptance Criteria** (T046):
 * - Shown in TopAppBar subtitle when backend unavailable
 * - Text: "Working offline"
 * - Icon: Cloud with slash
 * - Automatically removed when backend recovers and sync succeeds
 * - Triggers on 503/504 HTTP errors
 *
 * **Usage Example**:
 * ```kotlin
 * Scaffold(
 *     topBar = {
 *         TopAppBar(
 *             title = {
 *                 Column {
 *                     Text("My Workspace")
 *                     WorkingOfflineIndicator(isOffline = true)
 *                 }
 *             }
 *         )
 *     }
 * ) { /* Content */ }
 * ```
 *
 * @param isOffline True if backend is unavailable (503/504 errors)
 * @param modifier Modifier for layout customization
 */
@Composable
fun WorkingOfflineIndicator(
    isOffline: Boolean,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = isOffline,
        enter = fadeIn(),
        exit = fadeOut()
    ) {
        Row(
            modifier = modifier,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.CloudOff,
                contentDescription = "Working offline",
                modifier = Modifier.size(14.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
            )
            Text(
                text = "Working offline",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Normal,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
            )
        }
    }
}

/**
 * WorkingOfflineBanner - Full-width banner shown at top of screen when offline.
 *
 * Alternative to WorkingOfflineIndicator for more prominent offline indication.
 * Shows a full-width banner at the top of the screen.
 *
 * **Usage Example**:
 * ```kotlin
 * Column {
 *     WorkingOfflineBanner(isOffline = true)
 *     // Rest of content
 * }
 * ```
 *
 * @param isOffline True if backend is unavailable
 * @param modifier Modifier for layout customization
 */
@Composable
fun WorkingOfflineBanner(
    isOffline: Boolean,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = isOffline,
        enter = fadeIn(),
        exit = fadeOut()
    ) {
        Surface(
            modifier = modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.CloudOff,
                    contentDescription = "Working offline",
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "Working offline",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Changes will sync when connection is restored",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                    )
                }
            }
        }
    }
}

/**
 * NetworkStatus - Represents the current network/backend status.
 *
 * Used to track backend availability and trigger WorkingOfflineIndicator.
 *
 * @property Online Backend is reachable and responding normally
 * @property Offline Backend is unavailable (503/504 errors or network error)
 */
sealed class NetworkStatus {
    object Online : NetworkStatus()
    object Offline : NetworkStatus()
}
