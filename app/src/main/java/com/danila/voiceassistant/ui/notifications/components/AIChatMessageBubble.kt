// ui/notifications/components/AIChatMessageBubble.kt
package com.danila.voiceassistant.ui.notifications.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import com.daylink.app.ui.viewmodels.NotificationAIChatViewModel
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Chat message bubble component
 *
 * **Feature**: 033 - Android Notifications System
 * **Phase**: 8 - User Story 6: Adjust Rules via AI Chat (T107, T112)
 *
 * **Message Types**:
 * - USER: Right-aligned, blue background, white text
 * - AI: Left-aligned, gray background, dark text
 * - SYSTEM: Centered, light gray background, italic text
 * - ERROR: Centered, red background, white text
 * - SETTINGS_UPDATE: Centered, green background, white text with checkmark
 *
 * **UI Design**:
 * - Maximum width: 80% of screen
 * - Rounded corners (12dp)
 * - Padding: 12dp
 * - Timestamp below message (small text)
 *
 * **Test Tags**:
 * - user_message_bubble: User message
 * - ai_message_bubble: AI message
 * - system_message_bubble: System message
 * - error_message: Error message
 * - settings_update_indicator: Settings update message
 *
 * @param message Chat message to display
 * @param modifier Modifier for customization
 */
@Composable
fun AIChatMessageBubble(
    message: NotificationAIChatViewModel.ChatMessage,
    modifier: Modifier = Modifier
) {
    when (message.type) {
        NotificationAIChatViewModel.ChatMessageType.USER -> {
            UserMessageBubble(message, modifier)
        }
        NotificationAIChatViewModel.ChatMessageType.AI -> {
            AIMessageBubble(message, modifier)
        }
        NotificationAIChatViewModel.ChatMessageType.SYSTEM -> {
            SystemMessageBubble(message, modifier)
        }
        NotificationAIChatViewModel.ChatMessageType.ERROR -> {
            ErrorMessageBubble(message, modifier)
        }
        NotificationAIChatViewModel.ChatMessageType.SETTINGS_UPDATE -> {
            SettingsUpdateBubble(message, modifier)
        }
    }
}

/**
 * User message bubble (right-aligned, blue background)
 */
@Composable
private fun UserMessageBubble(
    message: NotificationAIChatViewModel.ChatMessage,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        contentAlignment = Alignment.CenterEnd
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 300.dp)
                .background(
                    color = MaterialTheme.colorScheme.primary,
                    shape = RoundedCornerShape(12.dp)
                )
                .padding(12.dp)
                .testTag("user_message_bubble"),
            horizontalAlignment = Alignment.End
        ) {
            Text(
                text = message.text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimary
            )

            Text(
                text = formatTimestamp(message.timestamp),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.7f),
                modifier = Modifier.padding(top = 4.dp)
            )
        }
    }
}

/**
 * AI message bubble (left-aligned, gray background)
 */
@Composable
private fun AIMessageBubble(
    message: NotificationAIChatViewModel.ChatMessage,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 300.dp)
                .background(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(12.dp)
                )
                .padding(12.dp)
                .testTag("ai_message_bubble"),
            horizontalAlignment = Alignment.Start
        ) {
            Text(
                text = message.text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Text(
                text = formatTimestamp(message.timestamp),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.padding(top = 4.dp)
            )
        }
    }
}

/**
 * System message bubble (centered, italic, light background)
 */
@Composable
private fun SystemMessageBubble(
    message: NotificationAIChatViewModel.ChatMessage,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = message.text,
            style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag("system_message_bubble")
        )
    }
}

/**
 * Error message bubble (centered, red background)
 */
@Composable
private fun ErrorMessageBubble(
    message: NotificationAIChatViewModel.ChatMessage,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 300.dp)
                .background(
                    color = MaterialTheme.colorScheme.error,
                    shape = RoundedCornerShape(12.dp)
                )
                .padding(12.dp)
                .testTag("error_message")
        ) {
            Text(
                text = message.text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onError
            )
        }
    }
}

/**
 * Settings update bubble (centered, green background, checkmark)
 *
 * **Phase 8 (T112)**: Settings update indicator
 */
@Composable
private fun SettingsUpdateBubble(
    message: NotificationAIChatViewModel.ChatMessage,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 300.dp)
                .background(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(12.dp)
                )
                .padding(12.dp)
                .testTag("settings_update_indicator")
        ) {
            Text(
                text = message.text, // Already contains checkmark from ViewModel
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }
}

/**
 * Format timestamp for display
 *
 * @param timestamp Message timestamp
 * @return Formatted time string (e.g., "2:45 PM")
 */
private fun formatTimestamp(timestamp: Instant): String {
    val formatter = DateTimeFormatter.ofPattern("h:mm a")
        .withZone(ZoneId.systemDefault())
    return formatter.format(timestamp)
}
