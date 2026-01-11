package com.daylink.app.ui.components.chat

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.daylink.app.data.chat.ChatMessage

/**
 * MessageStatusIcon - WhatsApp-style message delivery indicators
 *
 * Part of Android Native Refactoring (Feature 017) implementing message delivery
 * tracking with visual feedback. Provides WhatsApp-style checkmarks to indicate
 * message sent, delivered, and read status.
 *
 * **Architecture Layer**: UI Layer - Jetpack Compose Components
 * **Design System**: Material3 icons with custom color coding (gray/blue)
 * **Accessibility**: WCAG 2.1 AA compliant with contentDescription per status
 *
 * **Key Features**:
 * - SENT: Single gray checkmark (message sent but not delivered)
 * - DELIVERED: Double gray checkmarks (delivered but not read)
 * - READ: Double blue checkmarks (#3B82F6 - message read)
 * - 14.dp icon size for subtle display
 * - Only shown for sender's own messages
 *
 * @since 2025-01-14
 * @see ChatMessage.DeliveryStatus
 * @see MessageBubble
 */

/**
 * Displays delivery/read status icon based on message delivery status
 *
 * Renders appropriate checkmark icon with color based on message status.
 * Uses Material Icons Done (single) and DoneAll (double) with conditional coloring.
 *
 * **Material3 Components Used**: Icon
 * **User Interactions**: None (display only indicator)
 * **State Management**: Stateless, status from ChatMessage.DeliveryStatus enum
 * **Accessibility**: contentDescription varies by status (Sent/Delivered/Read)
 *
 * **Usage Example**:
 * ```kotlin
 * @Composable
 * fun MyMessageBubble(message: ChatMessage) {
 *     Row {
 *         Text(formatTimestamp(message.timestamp))
 *         MessageStatusIcon(deliveryStatus = message.getDeliveryStatus())
 *     }
 * }
 * ```
 *
 * @param deliveryStatus Current delivery status (SENT/DELIVERED/READ)
 * @param modifier Optional Modifier for size/positioning
 */
@Composable
fun MessageStatusIcon(
    deliveryStatus: ChatMessage.DeliveryStatus,
    modifier: Modifier = Modifier
) {
    when (deliveryStatus) {
        ChatMessage.DeliveryStatus.SENT -> {
            // Single gray check mark
            Icon(
                imageVector = Icons.Default.Done,
                contentDescription = "Sent",
                tint = Color.Gray,
                modifier = modifier.size(14.dp)
            )
        }
        ChatMessage.DeliveryStatus.DELIVERED -> {
            // Double gray check marks
            Icon(
                imageVector = Icons.Default.DoneAll,
                contentDescription = "Delivered",
                tint = Color.Gray,
                modifier = modifier.size(14.dp)
            )
        }
        ChatMessage.DeliveryStatus.READ -> {
            // Double blue check marks
            Icon(
                imageVector = Icons.Default.DoneAll,
                contentDescription = "Read",
                tint = Color(0xFF3B82F6), // Blue color
                modifier = modifier.size(14.dp)
            )
        }
    }
}
