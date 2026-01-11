package com.daylink.app.ui.components.chat

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.daylink.app.network.WebSocketManager

/**
 * ConnectionStatus - WebSocket connection state visual indicator
 *
 * Part of Android Native Refactoring (Feature 017) implementing real-time
 * connection status monitoring. Provides animated visual indicator showing
 * WebSocket connection health with color-coded states.
 *
 * **Architecture Layer**: UI Layer - Jetpack Compose Components
 * **Design System**: Material3 with custom color dots (green/amber/red)
 * **Accessibility**: WCAG 2.1 AA compliant with color + animation
 *
 * **Key Features**:
 * - Connected: Green dot (#10B981 green-500), static
 * - Reconnecting/Connecting: Amber dot (#F59E0B) with pulsing animation
 * - Disconnected/Failed: Red dot (#EF4444 red-500), static
 * - Smooth animations (800ms duration, FastOutSlowInEasing)
 * - Scale animation (1.0x to 1.4x) for connecting states
 * - Alpha animation (1.0 to 0.5) for pulse effect
 * - 8.dp dot size for subtle display
 *
 * @since 2025-01-14
 * @see WebSocketManager.ConnectionState
 */

/**
 * Displays animated connection status indicator dot
 *
 * Renders a small colored circle indicating WebSocket connection state.
 * Applies pulsing scale/alpha animation when connecting or reconnecting
 * to provide visual feedback of ongoing connection attempts.
 *
 * **Material3 Components Used**: Box
 * **User Interactions**: None (status indicator only)
 * **State Management**: Stateless, state from WebSocketManager
 * **Accessibility**: Color-coded states with animation reinforcement
 *
 * **Usage Example**:
 * ```kotlin
 * @Composable
 * fun ChatHeader(connectionState: WebSocketManager.ConnectionState) {
 *     Row {
 *         Text("Chat")
 *         Spacer(modifier = Modifier.width(8.dp))
 *         ConnectionStatus(state = connectionState)
 *     }
 * }
 * ```
 *
 * @param state Current WebSocket connection state
 * @param modifier Optional Modifier for positioning
 */
@Composable
fun ConnectionStatus(
    state: WebSocketManager.ConnectionState,
    modifier: Modifier = Modifier
) {
    val (color, shouldPulse) = when (state) {
        is WebSocketManager.ConnectionState.Connected -> Color(0xFF10B981) to false // green-500
        is WebSocketManager.ConnectionState.Reconnecting -> Color(0xFFF59E0B) to true // amber-500
        is WebSocketManager.ConnectionState.Disconnected -> Color(0xFFEF4444) to false // red-500
        is WebSocketManager.ConnectionState.Connecting -> Color(0xFFF59E0B) to true // amber-500
        is WebSocketManager.ConnectionState.Failed -> Color(0xFFEF4444) to false // red-500
    }

    if (shouldPulse) {
        PulsingDot(color = color, modifier = modifier)
    } else {
        Box(
            modifier = modifier
                .size(8.dp)
                .background(color = color, shape = CircleShape)
        )
    }
}

@Composable
private fun PulsingDot(
    color: Color,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "pulsing")

    val scale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.4f,
        animationSpec = infiniteRepeatable(
            animation = tween(800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scale"
    )

    val alpha by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.5f,
        animationSpec = infiniteRepeatable(
            animation = tween(800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "alpha"
    )

    Box(
        modifier = modifier
            .size(8.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                this.alpha = alpha
            }
            .background(color = color, shape = CircleShape)
    )
}
