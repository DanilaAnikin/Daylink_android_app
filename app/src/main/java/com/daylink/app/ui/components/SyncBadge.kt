package com.daylink.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * SyncBadge - Reusable badge component showing sync status with animated state transitions.
 *
 * Part of Phase 6: User Story 4 (Feature 018) implementing optimistic UI patterns.
 * This component provides visual feedback for sync operations (workspaces, projects, issues).
 *
 * **Features**:
 * - "Syncing..." state with spinner icon
 * - "Synced" state with checkmark icon (auto-dismiss after 3s)
 * - "Failed" state with error icon (persistent until dismissed)
 * - Smooth animated state transitions
 * - Reusable for all entity types
 *
 * **Acceptance Criteria** (T043):
 * - Badge shows "Syncing..." with spinner icon during sync
 * - Badge shows "Synced" with checkmark icon on success (3s auto-dismiss)
 * - Badge shows "Failed" with error icon on failure (persistent until dismissed)
 * - Animates state transitions smoothly
 * - Reusable component (works for workspaces, projects, issues)
 *
 * **State Management**:
 * - SyncState.Syncing: Shows spinner with "Syncing..." text
 * - SyncState.Synced: Shows checkmark with "Synced" text, auto-dismisses after 3s
 * - SyncState.Failed: Shows error icon with "Failed" text, stays visible
 * - SyncState.Idle: Not visible
 *
 * **Usage Example**:
 * ```kotlin
 * SyncBadge(
 *     state = SyncState.Syncing,
 *     modifier = Modifier.padding(4.dp)
 * )
 * ```
 *
 * @param state Current sync state
 * @param modifier Modifier for layout customization
 * @param onDismiss Optional callback when badge is dismissed (for Failed state)
 */
@Composable
fun SyncBadge(
    state: SyncState,
    modifier: Modifier = Modifier,
    onDismiss: (() -> Unit)? = null
) {
    // Auto-dismiss "Synced" state after 3 seconds
    var displayState by remember(state) { mutableStateOf(state) }

    LaunchedEffect(state) {
        displayState = state
        if (state == SyncState.Synced) {
            delay(3000)
            displayState = SyncState.Idle
        }
    }

    AnimatedVisibility(
        visible = displayState != SyncState.Idle,
        enter = fadeIn(),
        exit = fadeOut()
    ) {
        when (displayState) {
            SyncState.Syncing -> SyncingBadge(modifier)
            SyncState.Synced -> SyncedBadge(modifier)
            is SyncState.Failed -> FailedBadge(
                message = (displayState as SyncState.Failed).message,
                modifier = modifier,
                onDismiss = onDismiss
            )
            SyncState.Idle -> { /* Not visible */ }
        }
    }
}

/**
 * Badge shown during sync operation.
 */
@Composable
private fun SyncingBadge(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.primaryContainer,
        shape = MaterialTheme.shapes.small
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(12.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "Syncing...",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }
}

/**
 * Badge shown on successful sync (auto-dismisses after 3s).
 */
@Composable
private fun SyncedBadge(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.primaryContainer,
        shape = MaterialTheme.shapes.small
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = "Synced",
                modifier = Modifier.size(12.dp),
                tint = Color(0xFF4CAF50) // Green checkmark
            )
            Text(
                text = "Synced",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }
}

/**
 * Badge shown on sync failure (persistent until dismissed).
 */
@Composable
private fun FailedBadge(
    message: String,
    modifier: Modifier = Modifier,
    onDismiss: (() -> Unit)?
) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.errorContainer,
        shape = MaterialTheme.shapes.small
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Error,
                contentDescription = "Failed",
                modifier = Modifier.size(12.dp),
                tint = MaterialTheme.colorScheme.error
            )
            Text(
                text = message,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            if (onDismiss != null) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(16.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Error, // TODO: Use Close icon
                        contentDescription = "Dismiss",
                        modifier = Modifier.size(12.dp),
                        tint = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        }
    }
}

/**
 * SyncState - Represents the current sync status.
 *
 * @property Idle No sync operation in progress
 * @property Syncing Sync operation in progress
 * @property Synced Sync operation completed successfully
 * @property Failed Sync operation failed with error message
 */
sealed class SyncState {
    object Idle : SyncState()
    object Syncing : SyncState()
    object Synced : SyncState()
    data class Failed(val message: String = "Failed") : SyncState()
}
