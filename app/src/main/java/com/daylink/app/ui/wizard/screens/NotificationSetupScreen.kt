package com.daylink.app.ui.wizard.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp

/**
 * Notification Setup Screen (Screen 3 of 7)
 *
 * Key screen for configuring notification capture and cloud sync.
 * All features are disabled by default (opt-in approach).
 */
@Composable
fun NotificationSetupScreen(
    notificationCaptureEnabled: Boolean,
    cloudSyncEnabled: Boolean,
    hasNotificationListenerPermission: Boolean,
    hasPostNotificationPermission: Boolean,
    onNotificationCaptureChanged: (Boolean) -> Unit,
    onCloudSyncChanged: (Boolean) -> Unit,
    onPrivacyPolicyClick: () -> Unit,
    onRequestNotificationPermissions: () -> Unit,
    onContinue: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp)
            .verticalScroll(rememberScrollState())
    ) {
        // Header
        Text(
            text = "Notification Capture",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = "Keep track of your notifications and search them anytime",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(24.dp))

        // Enable Notification Capture Toggle
        FeatureToggleCard(
            icon = Icons.Default.Notifications,
            title = "Enable Notification Capture",
            description = "Save a history of your notifications locally on this device",
            checked = notificationCaptureEnabled,
            onCheckedChange = onNotificationCaptureChanged,
            enabled = true
        )

        Spacer(modifier = Modifier.height(16.dp))

        // Cloud Sync Toggle (dependent on capture)
        FeatureToggleCard(
            icon = Icons.Default.Cloud,
            title = "Sync to Cloud",
            description = "Back up notifications and access them from other devices",
            subtitle = "(Recommended)",
            checked = cloudSyncEnabled,
            onCheckedChange = onCloudSyncChanged,
            enabled = notificationCaptureEnabled
        )

        Spacer(modifier = Modifier.height(24.dp))

        // Privacy Notice
        PrivacyNoticeCard(onPrivacyPolicyClick = onPrivacyPolicyClick)

        Spacer(modifier = Modifier.height(16.dp))

        // Permission Request Button
        val allPermissionsGranted = hasNotificationListenerPermission && hasPostNotificationPermission
        FilledTonalButton(
            onClick = onRequestNotificationPermissions,
            enabled = !allPermissionsGranted,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Settings,
                contentDescription = null,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (allPermissionsGranted) {
                    "Permissions Granted"
                } else {
                    "Set Required Permissions"
                }
            )
        }

        Spacer(modifier = Modifier.weight(1f))

        // Determine if user can proceed:
        // - Feature disabled: can proceed (skip/continue without permissions)
        // - Feature enabled: can only proceed if all permissions are granted
        val canProceed = !notificationCaptureEnabled || allPermissionsGranted

        // Button Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Skip Button - only show when feature is not enabled
            if (!notificationCaptureEnabled) {
                OutlinedButton(
                    onClick = onContinue,
                    modifier = Modifier
                        .weight(1f)
                        .height(56.dp)
                ) {
                    Text(text = "Skip")
                }
            }

            // Continue Button
            Button(
                onClick = onContinue,
                enabled = canProceed,
                modifier = Modifier
                    .weight(if (notificationCaptureEnabled) 2f else 1f)
                    .height(56.dp)
            ) {
                Text(
                    text = "Continue",
                    color = MaterialTheme.colorScheme.onPrimary
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun FeatureToggleCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    description: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.5f),
        colors = CardDefaults.cardColors(
            containerColor = if (checked && enabled) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
            }
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (checked && enabled) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.size(24.dp)
            )

            Spacer(modifier = Modifier.width(16.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (subtitle != null) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (!enabled) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Enable notification capture first",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontStyle = androidx.compose.ui.text.font.FontStyle.Italic
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Switch(
                checked = checked,
                onCheckedChange = { if (enabled) onCheckedChange(it) },
                enabled = enabled
            )
        }
    }
}

@Composable
private fun PrivacyNoticeCard(
    onPrivacyPolicyClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Security,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Privacy Notice",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "Your notification data is stored locally by default and never shared without your consent. Cloud sync uses end-to-end encryption.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "View Privacy Policy",
                style = MaterialTheme.typography.bodySmall.copy(
                    textDecoration = TextDecoration.Underline
                ),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clickable { onPrivacyPolicyClick() }
            )
        }
    }
}
