package com.daylink.app.ui.components.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * UnreadBadge - Unread message count badge component
 *
 * Part of Android Native Refactoring (Feature 017) implementing unread message
 * indicators. Provides visual notification badge showing unread count with
 * overflow handling for large numbers.
 *
 * **Architecture Layer**: UI Layer - Jetpack Compose Components
 * **Design System**: Material3 with custom red badge (#EF4444 red-500)
 * **Accessibility**: WCAG 2.1 AA compliant, testTag for UI testing
 *
 * **Key Features**:
 * - Circular badge (20.dp diameter)
 * - Red background (#EF4444) with white text
 * - Displays count (1-99) or "99+" for overflow
 * - 12.sp text size, medium font weight
 * - Automatically hidden when count <= 0
 * - Test tag for automated testing
 *
 * @since 2025-01-14
 * @see ConversationListItem
 */

/**
 * Displays unread message count badge
 *
 * Renders a small circular badge with unread count. Automatically handles
 * display logic (hidden if count <= 0) and overflow formatting (99+).
 *
 * **Material3 Components Used**: Box, Text
 * **User Interactions**: None (display only indicator)
 * **State Management**: Stateless, count passed as parameter
 * **Accessibility**: testTag "unread_badge" for UI testing
 *
 * **Usage Example**:
 * ```kotlin
 * @Composable
 * fun ConversationRow(unreadCount: Int) {
 *     Row {
 *         Text("Chat Name")
 *         Spacer(modifier = Modifier.width(8.dp))
 *         UnreadBadge(count = unreadCount)
 *     }
 * }
 * ```
 *
 * @param count Number of unread messages (badge hidden if <= 0)
 * @param modifier Optional Modifier for positioning
 */
@Composable
fun UnreadBadge(
    count: Int,
    modifier: Modifier = Modifier
) {
    if (count <= 0) {
        return
    }

    val displayText = if (count <= 99) count.toString() else "99+"

    Box(
        modifier = modifier
            .size(20.dp)
            .background(
                color = Color(0xFFEF4444), // red-500
                shape = CircleShape
            )
            .testTag("unread_badge"),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = displayText,
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium
        )
    }
}
