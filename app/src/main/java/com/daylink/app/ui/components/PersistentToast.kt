package com.daylink.app.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Error
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * PersistentToast - Persistent Snackbar with Retry/Dismiss actions for sync failures.
 *
 * Part of Phase 6: User Story 4 (Feature 018) implementing error handling for sync operations.
 * This component shows a persistent error message at the bottom of the screen with action buttons.
 *
 * **Features**:
 * - Material3 Snackbar with indefinite duration
 * - Retry button to trigger sync retry
 * - Dismiss button to rollback optimistic changes
 * - Positioned at bottom of screen
 * - Does not auto-dismiss
 *
 * **Acceptance Criteria** (T044):
 * - Material3 Snackbar with indefinite duration
 * - Message: "Failed to sync workspace" (or custom message)
 * - "Retry" button calls onRetry callback
 * - "Dismiss" button calls onDismiss callback
 * - Positioned at bottom of screen
 * - Does not auto-dismiss
 *
 * **Usage Example**:
 * ```kotlin
 * val snackbarHostState = remember { SnackbarHostState() }
 *
 * Scaffold(
 *     snackbarHost = {
 *         SnackbarHost(hostState = snackbarHostState) { data ->
 *             PersistentToast(
 *                 message = data.visuals.message,
 *                 onRetry = { /* Retry sync */ },
 *                 onDismiss = { snackbarHostState.currentSnackbarData?.dismiss() }
 *             )
 *         }
 *     }
 * ) { /* Content */ }
 * ```
 *
 * @param message Error message to display
 * @param onRetry Callback when Retry button is clicked
 * @param onDismiss Callback when Dismiss button is clicked
 * @param modifier Modifier for layout customization
 */
@Composable
fun PersistentToast(
    message: String,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Snackbar(
        modifier = modifier.padding(16.dp),
        containerColor = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        dismissAction = {
            TextButton(onClick = onDismiss) {
                Text("Dismiss")
            }
        },
        action = {
            Button(
                onClick = onRetry,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                )
            ) {
                Text("Retry")
            }
        }
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Error,
                contentDescription = "Error",
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.error
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

/**
 * PersistentToastHost - SnackbarHost for displaying persistent toast messages.
 *
 * This is a convenience wrapper around SnackbarHost that automatically shows
 * PersistentToast for sync failure messages with Retry/Dismiss actions.
 *
 * **Usage Example**:
 * ```kotlin
 * val snackbarHostState = remember { SnackbarHostState() }
 *
 * Scaffold(
 *     snackbarHost = {
 *         PersistentToastHost(
 *             hostState = snackbarHostState,
 *             onRetry = { workspaceViewModel.retryWorkspaceSync() },
 *             onDismiss = { workspaceViewModel.rollbackWorkspace() }
 *         )
 *     }
 * ) { /* Content */ }
 * ```
 *
 * @param hostState SnackbarHostState instance
 * @param onRetry Callback when Retry button is clicked
 * @param onDismiss Callback when Dismiss button is clicked
 * @param modifier Modifier for layout customization
 */
@Composable
fun PersistentToastHost(
    hostState: SnackbarHostState,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    SnackbarHost(
        hostState = hostState,
        modifier = modifier
    ) { snackbarData ->
        PersistentToast(
            message = snackbarData.visuals.message,
            onRetry = {
                snackbarData.dismiss()
                onRetry()
            },
            onDismiss = {
                snackbarData.dismiss()
                onDismiss()
            }
        )
    }
}

/**
 * Extension function to show persistent toast message.
 *
 * **Usage Example**:
 * ```kotlin
 * snackbarHostState.showPersistentToast("Failed to sync workspace")
 * ```
 */
suspend fun SnackbarHostState.showPersistentToast(message: String) {
    showSnackbar(
        message = message,
        duration = SnackbarDuration.Indefinite
    )
}
