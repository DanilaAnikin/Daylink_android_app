// ui/notifications/components/ForwardingSettingsEditor.kt
package com.daylink.app.ui.notifications.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.daylink.app.domain.models.ForwardingSettings

/**
 * Forwarding Settings Editor Component
 *
 * **Feature**: 033 - Android Notifications System
 * **Phase**: 6 - User Story 4: Configure Notification Forwarding (T078)
 *
 * Provides UI controls for enabling/disabling notification forwarding channels:
 * - Mobile Notification: Forward to Android system notifications
 * - Mobile Voice: Forward via TTS (Text-to-Speech)
 * - Browser: Forward to web browser via WebSocket
 *
 * **Validation**: At least one channel must be enabled (prevents all channels disabled)
 *
 * **Usage**:
 * ```kotlin
 * ForwardingSettingsEditor(
 *     forwardingSettings = forwardingSettings,
 *     onMobileNotificationChange = { enabled -> viewModel.setMobileNotificationEnabled(enabled) },
 *     onMobileVoiceChange = { enabled -> viewModel.setMobileVoiceEnabled(enabled) },
 *     onBrowserChange = { enabled -> viewModel.setBrowserEnabled(enabled) }
 * )
 * ```
 *
 * @param forwardingSettings Current forwarding settings (nullable during loading)
 * @param onMobileNotificationChange Callback when mobile notification toggle changes
 * @param onMobileVoiceChange Callback when mobile voice toggle changes
 * @param onBrowserChange Callback when browser toggle changes
 * @param modifier Compose Modifier
 */
@Composable
fun ForwardingSettingsEditor(
    forwardingSettings: ForwardingSettings?,
    onMobileNotificationChange: (Boolean) -> Unit,
    onMobileVoiceChange: (Boolean) -> Unit,
    onBrowserChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    if (forwardingSettings == null) {
        // Loading state
        CircularProgressIndicator(modifier = modifier)
        return
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "Forward notifications to these channels",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        // Validation warning
        val enabledCount = listOf(
            forwardingSettings.mobileNotificationEnabled,
            forwardingSettings.mobileVoiceEnabled,
            forwardingSettings.browserEnabled
        ).count { it }

        if (enabledCount == 0) {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "At least one forwarding channel must be enabled",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        // Mobile Notification Toggle
        ForwardingChannelToggle(
            title = "Mobile Notification",
            description = "Forward to Android system notifications",
            isEnabled = forwardingSettings.mobileNotificationEnabled,
            onToggle = { newValue ->
                // Prevent disabling if it's the only enabled channel
                if (!newValue && enabledCount == 1 && forwardingSettings.mobileNotificationEnabled) {
                    // Show warning (validation prevents this)
                    return@ForwardingChannelToggle
                }
                onMobileNotificationChange(newValue)
            },
            testTag = "forwardingMobileNotificationToggle",
            modifier = Modifier.fillMaxWidth()
        )

        Divider()

        // Mobile Voice Toggle
        ForwardingChannelToggle(
            title = "Mobile Voice (TTS)",
            description = "Speak notifications via Text-to-Speech",
            isEnabled = forwardingSettings.mobileVoiceEnabled,
            onToggle = { newValue ->
                // Prevent disabling if it's the only enabled channel
                if (!newValue && enabledCount == 1 && forwardingSettings.mobileVoiceEnabled) {
                    return@ForwardingChannelToggle
                }
                onMobileVoiceChange(newValue)
            },
            testTag = "forwardingMobileVoiceToggle",
            modifier = Modifier.fillMaxWidth()
        )

        Divider()

        // Browser Toggle
        ForwardingChannelToggle(
            title = "Browser",
            description = "Forward to web browser via WebSocket",
            isEnabled = forwardingSettings.browserEnabled,
            onToggle = { newValue ->
                // Prevent disabling if it's the only enabled channel
                if (!newValue && enabledCount == 1 && forwardingSettings.browserEnabled) {
                    return@ForwardingChannelToggle
                }
                onBrowserChange(newValue)
            },
            testTag = "forwardingBrowserToggle",
            modifier = Modifier.fillMaxWidth()
        )

        // Info card
        Card(
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "Note:",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Same-channel exclusion: Notifications from a channel won't be forwarded to the same channel (prevents loops).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/**
 * Forwarding Channel Toggle Component
 *
 * Individual toggle for a forwarding channel with title and description.
 */
@Composable
private fun ForwardingChannelToggle(
    title: String,
    description: String,
    isEnabled: Boolean,
    onToggle: (Boolean) -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(modifier = Modifier.width(16.dp))

        Switch(
            checked = isEnabled,
            onCheckedChange = onToggle,
            modifier = Modifier.testTag(testTag)
        )
    }
}
