// ui/screens/chat/components/MessageBubble.kt
package com.daylink.app.ui.screens.chat.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.daylink.app.data.chat.entity.ChatMessageEntity
import com.daylink.app.data.local.enums.MessageDeliveryStatus
import com.daylink.app.ui.viewmodels.chat.ChatConversationViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Message bubble component with grouping support
 *
 * Displays chat message with appropriate styling based on:
 * - Sender (me vs others)
 * - Group position (top, middle, bottom, single)
 * - Delivery status (for sent messages) - T065
 *
 * ## Feature 096: Android Chat Frontend
 * Real-time messaging with offline-first architecture.
 *
 * ## Grouping Logic (T041)
 * Messages from same sender within 60s are grouped:
 * - TOP: Rounded top corners only
 * - MIDDLE: Square corners
 * - BOTTOM: Rounded bottom corners only, show timestamp
 * - SINGLE: All corners rounded, show timestamp
 *
 * ## Delivery Status (T065)
 * - PENDING: Show circular progress indicator
 * - SENDING: Show circular progress indicator
 * - SENT: Show single checkmark
 * - DELIVERED: Show double checkmark
 * - FAILED: Show error icon with retry button
 *
 * ## Styling
 * - My messages: Aligned right, primary color background
 * - Other messages: Aligned left, surface variant background
 * - Avatar shown for first message in group from others
 * - Timestamp shown on last message in group
 *
 * @param message Message entity to display
 * @param groupPosition Message position in group
 * @param onRetryClick Callback when retry button clicked (for FAILED messages)
 * @param modifier Compose modifier
 */
@Composable
fun MessageBubble(
    message: ChatMessageEntity,
    groupPosition: ChatConversationViewModel.MessageGroupPosition,
    onRetryClick: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val isFromMe = message.isFromMe
    val showAvatar = groupPosition == ChatConversationViewModel.MessageGroupPosition.TOP ||
            groupPosition == ChatConversationViewModel.MessageGroupPosition.SINGLE
    val showTimestamp = groupPosition == ChatConversationViewModel.MessageGroupPosition.BOTTOM ||
            groupPosition == ChatConversationViewModel.MessageGroupPosition.SINGLE

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 2.dp),
        horizontalArrangement = if (isFromMe) androidx.compose.foundation.layout.Arrangement.End
        else androidx.compose.foundation.layout.Arrangement.Start
    ) {
        // Avatar for other users (left side)
        if (!isFromMe) {
            if (showAvatar) {
                UserAvatar(
                    displayName = message.senderDisplayName,
                    avatarUrl = message.senderAvatarUrl,
                    size = 32.dp,
                    modifier = Modifier.align(Alignment.Bottom)
                )
                Spacer(modifier = Modifier.width(8.dp))
            } else {
                // Spacer to maintain alignment for grouped messages
                Spacer(modifier = Modifier.width(40.dp))
            }
        }

        // Message content
        Column(
            modifier = Modifier.weight(1f, fill = false)
        ) {
            // Sender name (only for others, only for first in group)
            if (!isFromMe && showAvatar) {
                Text(
                    text = message.senderDisplayName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 12.dp, bottom = 2.dp)
                )
            }

            // Message bubble
            Box(
                modifier = Modifier
                    .clip(getBubbleShape(groupPosition, isFromMe))
                    .background(getBubbleColor(isFromMe))
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text(
                    text = message.body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isFromMe) Color.White else MaterialTheme.colorScheme.onSurface
                )
            }

            // Timestamp and delivery status (only for last in group)
            if (showTimestamp) {
                Row(
                    modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = formatTime(message.timestamp),
                        style = MaterialTheme.typography.bodySmall,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    // Delivery status indicator for sent messages (T065)
                    if (isFromMe) {
                        Spacer(modifier = Modifier.width(4.dp))
                        DeliveryStatusIndicator(
                            status = message.deliveryStatus,
                            onRetryClick = if (message.deliveryStatus == MessageDeliveryStatus.FAILED && onRetryClick != null) {
                                { onRetryClick(message.id) }
                            } else {
                                null
                            }
                        )
                    }
                }
            }
        }
    }
}

/**
 * Get bubble shape based on group position
 */
@Composable
private fun getBubbleShape(
    position: ChatConversationViewModel.MessageGroupPosition,
    isFromMe: Boolean
): RoundedCornerShape {
    val largeRadius = 16.dp
    val smallRadius = 4.dp

    return when (position) {
        ChatConversationViewModel.MessageGroupPosition.SINGLE -> RoundedCornerShape(largeRadius)
        ChatConversationViewModel.MessageGroupPosition.TOP -> {
            if (isFromMe) {
                RoundedCornerShape(
                    topStart = largeRadius,
                    topEnd = largeRadius,
                    bottomStart = largeRadius,
                    bottomEnd = smallRadius
                )
            } else {
                RoundedCornerShape(
                    topStart = largeRadius,
                    topEnd = largeRadius,
                    bottomStart = smallRadius,
                    bottomEnd = largeRadius
                )
            }
        }
        ChatConversationViewModel.MessageGroupPosition.MIDDLE -> {
            if (isFromMe) {
                RoundedCornerShape(
                    topStart = largeRadius,
                    topEnd = smallRadius,
                    bottomStart = largeRadius,
                    bottomEnd = smallRadius
                )
            } else {
                RoundedCornerShape(
                    topStart = smallRadius,
                    topEnd = largeRadius,
                    bottomStart = smallRadius,
                    bottomEnd = largeRadius
                )
            }
        }
        ChatConversationViewModel.MessageGroupPosition.BOTTOM -> {
            if (isFromMe) {
                RoundedCornerShape(
                    topStart = largeRadius,
                    topEnd = smallRadius,
                    bottomStart = largeRadius,
                    bottomEnd = largeRadius
                )
            } else {
                RoundedCornerShape(
                    topStart = smallRadius,
                    topEnd = largeRadius,
                    bottomStart = largeRadius,
                    bottomEnd = largeRadius
                )
            }
        }
    }
}

/**
 * Get bubble background color
 */
@Composable
private fun getBubbleColor(isFromMe: Boolean): Color {
    return if (isFromMe) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
}

/**
 * Format timestamp as HH:mm
 */
private fun formatTime(timestamp: Long): String {
    val dateFormat = SimpleDateFormat("HH:mm", Locale.getDefault())
    return dateFormat.format(Date(timestamp))
}

/**
 * Delivery status indicator (T065)
 *
 * Shows delivery status with appropriate icon/animation:
 * - PENDING/SENDING: Circular progress indicator
 * - SENT: Single checkmark
 * - DELIVERED: Double checkmark
 * - FAILED: Error icon
 */
@Composable
private fun DeliveryStatusIndicator(
    status: MessageDeliveryStatus,
    onRetryClick: (() -> Unit)? = null
) {
    when (status) {
        MessageDeliveryStatus.PENDING,
        MessageDeliveryStatus.SENDING -> {
            // T065: Show circular progress for pending/sending
            CircularProgressIndicator(
                modifier = Modifier.size(12.dp),
                strokeWidth = 1.5.dp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        MessageDeliveryStatus.SENT -> {
            Text(
                text = "✓",
                style = MaterialTheme.typography.bodySmall,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.primary
            )
        }
        MessageDeliveryStatus.DELIVERED -> {
            Text(
                text = "✓✓",
                style = MaterialTheme.typography.bodySmall,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.primary
            )
        }
        MessageDeliveryStatus.FAILED -> {
            // T065: Show error icon with retry button
            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "!",
                    style = MaterialTheme.typography.bodySmall,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.error
                )
                if (onRetryClick != null) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Retry",
                        style = MaterialTheme.typography.bodySmall,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.clickable { onRetryClick() }
                    )
                }
            }
        }
    }
}
