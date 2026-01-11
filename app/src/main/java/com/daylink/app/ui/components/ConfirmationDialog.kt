package com.daylink.app.ui.components

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning

/**
 * ConfirmationDialog - Reusable confirmation dialog with icon and actions
 *
 * Part of Server Configuration (Feature 009) implementing explicit user confirmation
 * for unreachable servers per FR-005. Provides a standard Material3 AlertDialog pattern
 * for critical user decisions with visual warning indicators and dual-action buttons.
 *
 * **Architecture Layer**: UI Layer - Jetpack Compose Components
 * **Design System**: Material3 AlertDialog with icon, title, body text, and action buttons
 * **Accessibility**: WCAG 2.1 AA compliant with semantic descriptions and focus management
 *
 * **Key Features**:
 * - Customizable title, message, and icon (default: Warning icon)
 * - Dual action buttons: dismiss (Cancel) and confirm (Save Anyway)
 * - Auto-dismiss on confirmation (calls onConfirm then onDismiss)
 * - Backdrop dismiss on outside tap (calls onDismiss)
 * - Test tags for all interactive elements (dialog, icon, title, message, buttons)
 * - Semantic content descriptions for accessibility tools
 * - Flexible button text customization (confirmButtonText, dismissButtonText)
 *
 * **Primary Use Cases**:
 * - Unreachable server confirmation (FR-005): "Save unreachable server?"
 * - Destructive actions: "Delete workspace?"
 * - Critical warnings: "Network unreliable, continue offline?"
 *
 * @since 2025-01-12 (Feature 009 - Server Configuration)
 * @see com.daylink.app.ui.screens.ServerConfigScreen
 */

/**
 * Renders a confirmation dialog with icon and dual actions
 *
 * Displays a Material3 AlertDialog centered on screen with optional icon,
 * title, message text, and confirm/dismiss buttons. Commonly used for
 * confirming critical user actions or displaying important warnings.
 *
 * **Material3 Components Used**: AlertDialog, Icon, Text, TextButton
 * **User Interactions**: Tap outside to dismiss, tap confirm/dismiss buttons
 * **State Management**: Stateless component, callbacks control parent state
 * **Accessibility**: Alert role, focus trap, semantic descriptions
 *
 * **Usage Example**:
 * ```kotlin
 * @Composable
 * fun ServerConfigScreen() {
 *     var showUnreachableDialog by remember { mutableStateOf(false) }
 *
 *     if (showUnreachableDialog) {
 *         ConfirmationDialog(
 *             title = "Server Unreachable",
 *             message = "The server at $backendUrl could not be reached. Save anyway?",
 *             onDismiss = { showUnreachableDialog = false },
 *             onConfirm = {
 *                 saveServerConfig(backendUrl, isReachable = false)
 *             },
 *             confirmButtonText = "Save Anyway",
 *             dismissButtonText = "Cancel"
 *         )
 *     }
 * }
 * ```
 *
 * @param title Dialog title text (e.g., "Server Unreachable", "Confirm Delete")
 * @param message Dialog body message explaining the confirmation action
 * @param onDismiss Callback when dialog dismissed (backdrop tap or Cancel button)
 * @param onConfirm Callback when user confirms action (automatically dismisses after)
 * @param modifier Optional Modifier for customization
 * @param icon Warning icon displayed above title (default: Icons.Default.Warning)
 * @param confirmButtonText Primary action button text (default: "Save Anyway")
 * @param dismissButtonText Secondary action button text (default: "Cancel")
 */
@Composable
fun ConfirmationDialog(
    title: String,
    message: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector = Icons.Default.Warning,
    confirmButtonText: String = "Save Anyway",
    dismissButtonText: String = "Cancel"
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = modifier
            .testTag("confirmation_dialog")
            .semantics {
                contentDescription = "$title dialog"
            },
        icon = {
            Icon(
                imageVector = icon,
                contentDescription = "Warning icon",
                modifier = Modifier.testTag("dialog_icon")
            )
        },
        title = {
            Text(
                text = title,
                modifier = Modifier.testTag("dialog_title")
            )
        },
        text = {
            Text(
                text = message,
                modifier = Modifier.testTag("dialog_message")
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onConfirm()
                    onDismiss()
                },
                modifier = Modifier.testTag("dialog_confirm_button")
            ) {
                Text(confirmButtonText)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("dialog_dismiss_button")
            ) {
                Text(dismissButtonText)
            }
        }
    )
}
