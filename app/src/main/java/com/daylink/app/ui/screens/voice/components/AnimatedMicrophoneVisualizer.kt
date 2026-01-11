package com.daylink.app.ui.screens.voice.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.daylink.app.ui.screens.voice.VoiceSessionState

/**
 * AnimatedMicrophoneVisualizer - Animated microphone icon with state-based colors and pulsing
 *
 * Part of Feature 070: Voice Assistant Refactor
 *
 * Visual States:
 * - IDLE/STOPPED: Light Gray, static (no animation)
 * - CONNECTING: Blue-gray with pulsing ripple effect
 * - LISTENING: Light Blue with subtle breathing animation
 * - THINKING: Yellow/Amber with fast pulse
 * - SPEAKING: Green with medium pulse and speaker icon
 * - ERROR: Red with static appearance
 *
 * Speaking Indicators:
 * - User speaking: Blue with ripple effect, scale 1.15x
 * - Assistant speaking: Green with ripple effect, scale 1.1x, speaker icon
 *
 * Animations:
 * - Pulse: Infinite repeating scale animation
 * - Ripple: Expanding outer rings for active states
 * - Color: Smooth color transitions between states
 * - Scale: Larger size when user or assistant is speaking
 * - Icon: Dynamic icon based on state (mic, mic-off, speaker)
 *
 * @param state Current voice session state
 * @param isUserSpeaking True if user is currently speaking
 * @param isAssistantSpeaking True if assistant is currently speaking
 * @param modifier Optional modifier for layout customization
 *
 * @since 2025-12-20
 */
@Composable
fun AnimatedMicrophoneVisualizer(
    state: VoiceSessionState,
    isUserSpeaking: Boolean,
    isAssistantSpeaking: Boolean,
    modifier: Modifier = Modifier
) {
    // Target color based on state and speaking indicators
    val targetColor = when {
        state == VoiceSessionState.ERROR -> Color(0xFFEF5350) // Red
        isUserSpeaking -> Color(0xFF42A5F5) // Blue
        isAssistantSpeaking -> Color(0xFF66BB6A) // Green
        state == VoiceSessionState.CONNECTING -> Color(0xFF90A4AE) // Blue-gray
        state == VoiceSessionState.LISTENING -> Color(0xFF42A5F5) // Light Blue
        state == VoiceSessionState.THINKING -> Color(0xFFFFCA28) // Yellow/Amber
        state == VoiceSessionState.SPEAKING -> Color(0xFF66BB6A) // Green
        else -> Color(0xFFE0E0E0) // Light Gray (IDLE, STOPPED)
    }

    // Animate color transitions smoothly
    val backgroundColor by animateColorAsState(
        targetValue = targetColor,
        animationSpec = tween(durationMillis = 400, easing = FastOutSlowInEasing),
        label = "background_color"
    )

    // Determine pulse duration based on state
    val pulseDuration = when (state) {
        VoiceSessionState.CONNECTING -> 1500 // 1.5s pulse
        VoiceSessionState.LISTENING -> 2500 // 2.5s breathing
        VoiceSessionState.THINKING -> 600 // 0.6s fast pulse
        VoiceSessionState.SPEAKING -> 1000 // 1s medium pulse
        else -> 0 // No animation for IDLE, STOPPED, ERROR
    }

    // Determine if ripple effect should be shown
    val showRipple = state == VoiceSessionState.CONNECTING ||
            state == VoiceSessionState.LISTENING ||
            isUserSpeaking ||
            isAssistantSpeaking

    // Determine scale based on speaking state
    val targetScale = when {
        isUserSpeaking -> 1.15f
        isAssistantSpeaking -> 1.1f
        else -> 1f
    }

    // Animate scale for speaking states with spring animation
    val speakingScale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "speaking_scale"
    )

    // Animate pulse if applicable
    val infiniteTransition = rememberInfiniteTransition(label = "pulse_transition")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (pulseDuration > 0) 1.08f else 1f,
        animationSpec = infiniteRepeatable(
            // Use maxOf to ensure duration is never 0 (prevents divide by zero in animation framework)
            animation = tween(durationMillis = maxOf(pulseDuration, 1), easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )

    // Ripple animation for outer rings
    val rippleScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (showRipple) 1.4f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ripple_scale"
    )

    val rippleAlpha by infiniteTransition.animateFloat(
        initialValue = if (showRipple) 0.4f else 0f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ripple_alpha"
    )

    // Second ripple with offset
    val ripple2Scale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (showRipple) 1.4f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing, delayMillis = 500),
            repeatMode = RepeatMode.Restart
        ),
        label = "ripple2_scale"
    )

    val ripple2Alpha by infiniteTransition.animateFloat(
        initialValue = if (showRipple) 0.4f else 0f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing, delayMillis = 500),
            repeatMode = RepeatMode.Restart
        ),
        label = "ripple2_alpha"
    )

    // Combine scales (speaking scale takes priority over pulse)
    val combinedScale = if (isUserSpeaking || isAssistantSpeaking) {
        speakingScale
    } else {
        pulseScale
    }

    // Determine which icon to show
    val icon: ImageVector = when {
        state == VoiceSessionState.ERROR -> Icons.Default.MicOff
        isAssistantSpeaking || state == VoiceSessionState.SPEAKING -> Icons.Default.VolumeUp
        else -> Icons.Default.Mic
    }

    // Render visualizer
    Box(
        modifier = modifier.size(180.dp),
        contentAlignment = Alignment.Center
    ) {
        // Outer ripple rings (only when active)
        if (showRipple) {
            // First ripple
            Box(
                modifier = Modifier
                    .size(140.dp)
                    .scale(rippleScale)
                    .alpha(rippleAlpha)
                    .border(
                        width = 2.dp,
                        color = backgroundColor,
                        shape = CircleShape
                    )
            )
            // Second ripple (offset)
            Box(
                modifier = Modifier
                    .size(140.dp)
                    .scale(ripple2Scale)
                    .alpha(ripple2Alpha)
                    .border(
                        width = 2.dp,
                        color = backgroundColor,
                        shape = CircleShape
                    )
            )
        }

        // Main visualizer with scale animation
        Box(
            modifier = Modifier
                .size(160.dp)
                .scale(combinedScale),
            contentAlignment = Alignment.Center
        ) {
            // Outer glow circle
            Box(
                modifier = Modifier
                    .size(150.dp)
                    .background(
                        color = backgroundColor.copy(alpha = 0.15f),
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                // Background circle
                Box(
                    modifier = Modifier
                        .size(130.dp)
                        .background(
                            color = backgroundColor.copy(alpha = 0.3f),
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    // Inner circle
                    Box(
                        modifier = Modifier
                            .size(100.dp)
                            .background(
                                color = backgroundColor,
                                shape = CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        // Icon
                        Icon(
                            imageVector = icon,
                            contentDescription = state.toDisplayText(),
                            modifier = Modifier.size(50.dp),
                            tint = Color.White
                        )
                    }
                }
            }
        }
    }
}
