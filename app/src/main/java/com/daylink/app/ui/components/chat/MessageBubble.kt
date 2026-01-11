package com.daylink.app.ui.components.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.daylink.app.data.chat.ChatMessage
import com.daylink.app.data.chat.User
import java.text.SimpleDateFormat
import java.util.*

/**
 * MessageBubble - Individual chat message display component
 *
 * Part of Android Native Refactoring (Feature 017) implementing native chat UI
 * with WhatsApp-style message bubbles. Provides distinction between sent and
 * received messages with color-coded backgrounds and proper alignment.
 *
 * **Architecture Layer**: UI Layer - Jetpack Compose Components
 * **Design System**: Material3 with shadcn/ui-inspired chat bubbles (12.dp radius)
 * **Accessibility**: WCAG 2.1 AA compliant with proper color contrast, TalkBack support
 *
 * **Key Features**:
 * - Sender/receiver visual distinction (right-aligned primary vs left-aligned surface)
 * - @mention highlighting with blue color (#3B82F6)
 * - Message status indicators (pending, synced, failed)
 * - Delivery/read status icons (WhatsApp-style checkmarks)
 * - Relative timestamp display (Just now, 5m ago, Yesterday)
 * - Deleted user handling with [Deleted User] placeholder
 * - Sender name display for received messages
 * - Maximum width constraint (280.dp) for readability
 *
 * @since 2025-01-14
 * @see ChatMessage
 * @see MessageStatusIcon
 */

/**
 * Displays a chat message bubble with sender/receiver styling
 *
 * Renders a message card with appropriate alignment, colors, and indicators
 * based on whether the message is from the current user or another user. Handles
 * @mentions with regex parsing and applies blue color highlighting.
 *
 * **Material3 Components Used**: Surface, Box, Column, Row, Text
 * **User Interactions**: None (display only)
 * **State Management**: Stateless component, all state from ChatMessage entity
 * **Accessibility**: Implicit via Material3 Text components, proper contrast ratios
 *
 * **Usage Example**:
 * ```kotlin
 * @Composable
 * fun ChatThread(messages: List<ChatMessage>, currentUserId: String) {
 *     LazyColumn {
 *         items(messages) { message ->
 *             MessageBubble(
 *                 message = message,
 *                 sender = getUserById(message.senderId),
 *                 isFromMe = message.senderId == currentUserId
 *             )
 *         }
 *     }
 * }
 * ```
 *
 * @param message Chat message data including body, timestamp, sync status
 * @param sender User who sent the message (null if deleted/unknown)
 * @param isFromMe True if message from current user (right-aligned, primary color)
 * @param modifier Optional Modifier for customization
 */
@Composable
fun MessageBubble(
    message: ChatMessage,
    sender: User?,
    isFromMe: Boolean,
    modifier: Modifier = Modifier
) {
    val alignment = if (isFromMe) Alignment.CenterEnd else Alignment.CenterStart
    val backgroundColor = if (isFromMe) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
    val textColor = if (isFromMe) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        contentAlignment = alignment
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = backgroundColor,
            modifier = Modifier.widthIn(max = 280.dp)
        ) {
            Column(
                modifier = Modifier.padding(12.dp)
            ) {
                // Sender name (only for received messages)
                if (!isFromMe) {
                    val senderName = when {
                        sender == null -> "Unknown"
                        !sender.isActive -> "[Deleted User]" // FR-061: deleted user handling
                        else -> sender.displayName
                    }

                    Text(
                        text = senderName,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                }

                // Message body with @ mention highlighting
                Text(
                    text = buildAnnotatedString {
                        if (message.hasMentions) {
                            // Parse and highlight @ mentions in blue
                            val mentionRegex = "@\\w+".toRegex()
                            var lastIndex = 0

                            mentionRegex.findAll(message.body).forEach { matchResult ->
                                // Append text before mention
                                append(message.body.substring(lastIndex, matchResult.range.first))

                                // Append mention with blue color
                                withStyle(style = SpanStyle(color = Color(0xFF3B82F6))) {
                                    append(matchResult.value)
                                }

                                lastIndex = matchResult.range.last + 1
                            }

                            // Append remaining text after last mention
                            if (lastIndex < message.body.length) {
                                append(message.body.substring(lastIndex))
                            }
                        } else {
                            append(message.body)
                        }
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = textColor
                )

                // Timestamp and delivery/read status
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = formatTimestamp(message.timestamp),
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 11.sp,
                        color = textColor.copy(alpha = 0.6f)
                    )

                    // Delivery/Read status indicator (for messages from me)
                    if (isFromMe) {
                        Spacer(modifier = Modifier.width(4.dp))
                        when (message.syncStatus) {
                            ChatMessage.SyncStatus.SYNCED -> {
                                // Show delivery/read status icons (WhatsApp-style)
                                MessageStatusIcon(
                                    deliveryStatus = message.getDeliveryStatus(),
                                    modifier = Modifier
                                )
                            }
                            ChatMessage.SyncStatus.PENDING -> {
                                Text(
                                    text = "○",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = textColor.copy(alpha = 0.6f)
                                )
                            }
                            ChatMessage.SyncStatus.FAILED -> {
                                Text(
                                    text = "!",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Formats message timestamp to relative time string
 *
 * Identical format to ConversationListItem for consistency across chat UI.
 *
 * @param timestamp Unix timestamp in milliseconds
 * @return Human-readable relative time (Just now, 5m ago, Yesterday, Jan 15)
 */
private fun formatTimestamp(timestamp: Long): String {
    val now = System.currentTimeMillis()
    val diff = now - timestamp

    return when {
        diff < 60_000 -> "Just now"
        diff < 3600_000 -> "${diff / 60_000}m ago"
        diff < 86400_000 -> "${diff / 3600_000}h ago"
        diff < 172800_000 -> "Yesterday"
        else -> {
            val sdf = SimpleDateFormat("MMM d", Locale.getDefault())
            sdf.format(Date(timestamp))
        }
    }
}
