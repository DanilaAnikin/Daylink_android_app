package com.daylink.app.ui.wizard

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * PermissionRationaleDialog - Permission education dialogs for Setup Wizard
 *
 * Purpose: Explains permission benefits and privacy guarantees before requesting access.
 * Improves user consent by providing clear, benefit-focused rationale following Android UX guidelines.
 *
 * Features:
 * - Material Design 3 styling consistent with ConfirmationDialog pattern
 * - Permission-specific icons, benefits, and privacy notes
 * - Clear call-to-action buttons ("Allow", "Open Settings", "Not Now")
 * - Bullet-point benefits for easy scanning
 * - Privacy-first messaging aligned with acceptance criteria
 *
 * Reference: SETUP_WIZARD.md, IMPLEMENT_WIZARD.md
 * Related: SetupWizardState, WizardPermissionsScreen
 *
 * Usage:
 * ```kotlin
 * var showNotificationListenerRationale by remember { mutableStateOf(false) }
 *
 * if (showNotificationListenerRationale) {
 *     PermissionRationaleDialog(
 *         type = PermissionRationaleType.NOTIFICATION_LISTENER,
 *         onConfirm = {
 *             // Navigate to notification listener settings
 *             context.startActivity(Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"))
 *             showNotificationListenerRationale = false
 *         },
 *         onDismiss = { showNotificationListenerRationale = false }
 *     )
 * }
 * ```
 *
 * @param type Permission rationale variant (NOTIFICATION_LISTENER, POST_NOTIFICATIONS, MICROPHONE)
 * @param onConfirm Callback when user taps primary action button
 * @param onDismiss Callback when user dismisses dialog (tap "Not Now" or outside)
 */

/**
 * Type of permission rationale to display
 */
enum class PermissionRationaleType {
    NOTIFICATION_LISTENER,
    POST_NOTIFICATIONS,
    MICROPHONE,
    BATTERY_OPTIMIZATION
}

/**
 * Reusable permission rationale dialog component
 *
 * Displays a Material3 AlertDialog explaining why a permission is needed,
 * what benefits it provides, and privacy guarantees. Follows Android best
 * practices for permission education before requesting access.
 *
 * Material3 Components Used: AlertDialog, Icon, Text, TextButton, Column, Spacer
 * Accessibility: Alert role, semantic descriptions, clear information hierarchy
 * Design Pattern: Follows ConfirmationDialog structure for consistency
 *
 * @param type Permission rationale variant determining content and icon
 * @param onConfirm Primary action callback (opens settings or requests permission)
 * @param onDismiss Dismissal callback (user declines or taps outside)
 */
@Composable
fun PermissionRationaleDialog(
    type: PermissionRationaleType,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val (title, icon, benefits, privacyNote, confirmText) = when (type) {
        PermissionRationaleType.NOTIFICATION_LISTENER -> RationaleContent(
            title = "Notification Access Required",
            icon = Icons.Default.NotificationsActive,
            benefits = listOf(
                "Keep a searchable history of your notifications",
                "Ask voice assistant about past notifications",
                "Find notifications across all your apps",
                "Never miss important messages again"
            ),
            privacyNote = "Your notifications are stored locally on your device by default. " +
                    "Cloud sync is optional and can be enabled separately.",
            confirmText = "Open Settings"
        )
        PermissionRationaleType.POST_NOTIFICATIONS -> RationaleContent(
            title = "Allow Notifications",
            icon = Icons.Default.Notifications,
            benefits = listOf(
                "Get alerts when capturing notifications",
                "Receive voice assistant responses",
                "Stay updated on chat messages",
                "Control which notification types you receive"
            ),
            privacyNote = "You can customize notification types in Settings at any time.",
            confirmText = "Allow"
        )
        PermissionRationaleType.MICROPHONE -> RationaleContent(
            title = "Microphone Access",
            icon = Icons.Default.Mic,
            benefits = listOf(
                "Activate voice assistant with a wake word",
                "Hands-free operation for convenience",
                "Works even when your phone is locked"
            ),
            privacyNote = "Voice detection happens entirely on your device. " +
                    "No audio is recorded or sent to any server unless you explicitly activate the assistant.",
            confirmText = "Allow"
        )
        PermissionRationaleType.BATTERY_OPTIMIZATION -> RationaleContent(
            title = "Battery Optimization",
            icon = Icons.Default.BatteryChargingFull,
            benefits = listOf(
                "Keep voice assistant running in background",
                "Respond to wake words even when screen is off",
                "Ensure reliable notification capture",
                "Maintain consistent background performance"
            ),
            privacyNote = "This allows Daylink to run in the background. You can change this in Settings at any time.",
            confirmText = "Allow"
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold
            )
        },
        text = {
            Column {
                Text(
                    text = "This permission allows Daylink to:",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                benefits.forEach { benefit ->
                    Text(
                        text = "• $benefit",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(vertical = 2.dp)
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = privacyNote,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    text = confirmText,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = "Not Now",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    )
}

/**
 * Data class to hold rationale content
 *
 * Encapsulates all text and visual content for a permission rationale dialog.
 * Ensures type-safe content configuration for each permission type.
 *
 * @param title Dialog title (e.g., "Notification Access Required")
 * @param icon Material icon representing the permission
 * @param benefits List of user-facing benefits (displayed as bullet points)
 * @param privacyNote Privacy guarantee or additional context
 * @param confirmText Primary action button text (e.g., "Allow", "Open Settings")
 */
private data class RationaleContent(
    val title: String,
    val icon: ImageVector,
    val benefits: List<String>,
    val privacyNote: String,
    val confirmText: String
)
