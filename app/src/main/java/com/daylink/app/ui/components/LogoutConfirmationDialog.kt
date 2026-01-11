package com.daylink.app.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * LogoutConfirmationDialog - Reusable logout confirmation dialog component
 *
 * Purpose: Displays a confirmation dialog before logging out with OIDC token revocation.
 * Prevents accidental logout and provides clear user feedback during logout process.
 *
 * Features:
 * - Material Design 3 styling
 * - Loading state with CircularProgressIndicator
 * - Cancel button to prevent accidental logout
 * - Clear confirmation message matching acceptance criteria
 *
 * Feature: 029-android-oidc-authentication (Phase 6 - User Story 4)
 * Reference: specs/029-android-oidc-authentication/spec.md (US4 - Acceptance Scenario 1)
 *
 * Acceptance Criteria:
 * - "Given an authenticated user opens Settings, When user taps 'Sign Out' button,
 *    Then confirmation dialog appears asking 'Are you sure? You'll need to log in again.'"
 * - "Given logout confirmation dialog is shown, When user taps 'Cancel', Then dialog closes
 *    and user remains authenticated"
 * - "Given logout confirmation dialog is shown, When user taps 'Sign Out', Then app calls
 *    auth service token revocation endpoint"
 *
 * Usage:
 * ```kotlin
 * var showLogoutDialog by remember { mutableStateOf(false) }
 * var isLoggingOut by remember { mutableStateOf(false) }
 *
 * if (showLogoutDialog) {
 *     LogoutConfirmationDialog(
 *         isLoggingOut = isLoggingOut,
 *         onConfirm = {
 *             isLoggingOut = true
 *             // Call OidcAuthManager.revokeTokens()
 *         },
 *         onDismiss = { showLogoutDialog = false }
 *     )
 * }
 * ```
 *
 * @param isLoggingOut Boolean indicating if logout operation is in progress (shows loading indicator)
 * @param onConfirm Callback invoked when user confirms logout (tap "Sign Out" button)
 * @param onDismiss Callback invoked when user dismisses dialog (tap "Cancel" or outside)
 */
@Composable
fun LogoutConfirmationDialog(
    isLoggingOut: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Sign Out",
                style = MaterialTheme.typography.headlineSmall
            )
        },
        text = {
            Text(
                text = "Are you sure? You'll need to log in again.",
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                enabled = !isLoggingOut
            ) {
                if (isLoggingOut) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        color = MaterialTheme.colorScheme.primary
                    )
                } else {
                    Text(
                        text = "Sign Out",
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isLoggingOut
            ) {
                Text(text = "Cancel")
            }
        }
    )
}
