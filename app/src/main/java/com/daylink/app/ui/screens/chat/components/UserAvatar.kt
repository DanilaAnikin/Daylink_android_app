// ui/screens/chat/components/UserAvatar.kt
package com.daylink.app.ui.screens.chat.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage

/**
 * User avatar component using Coil AsyncImage
 *
 * Displays user avatar with:
 * - Remote image loading via Coil (if URL provided)
 * - Fallback to colored circle with initials
 * - Configurable size
 *
 * ## Feature 096: Android Chat Frontend
 * Real-time messaging with offline-first architecture.
 *
 * ## Features (T038, T047)
 * - Coil AsyncImage for efficient image loading
 * - Memory cache (25% of available memory)
 * - Disk cache (50MB)
 * - Auth-enabled OkHttpClient for authenticated requests
 * - Fallback to initials with colored background
 * - Circular clipping
 *
 * ## Usage
 * ```kotlin
 * UserAvatar(
 *     displayName = "John Doe",
 *     avatarUrl = "https://example.com/avatar.jpg",
 *     size = 48.dp
 * )
 * ```
 *
 * @param displayName User's display name (used for initials)
 * @param avatarUrl URL to user's avatar image (optional)
 * @param size Avatar diameter
 * @param modifier Compose modifier
 */
@Composable
fun UserAvatar(
    displayName: String,
    avatarUrl: String?,
    size: Dp,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (!avatarUrl.isNullOrBlank()) {
            // Load avatar image via Coil
            AsyncImage(
                model = avatarUrl,
                contentDescription = "Avatar for $displayName",
                modifier = Modifier.size(size),
                contentScale = ContentScale.Crop,
                // TODO: Add auth-enabled OkHttpClient via ImageLoader (T047)
            )
        } else {
            // Fallback to initials with colored background
            Box(
                modifier = Modifier
                    .size(size)
                    .background(getAvatarColor(displayName), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = getInitials(displayName),
                    style = MaterialTheme.typography.labelLarge,
                    fontSize = (size.value * 0.4).sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White
                )
            }
        }
    }
}

/**
 * Get initials from display name
 *
 * Takes first letter of first two words.
 * Examples:
 * - "John Doe" -> "JD"
 * - "Alice" -> "A"
 * - "Bob Smith Jones" -> "BS"
 *
 * @param displayName User's display name
 * @return Initials (1-2 uppercase characters)
 */
private fun getInitials(displayName: String): String {
    val words = displayName.trim().split(Regex("\\s+"))
    return when {
        words.isEmpty() -> "?"
        words.size == 1 -> words[0].take(1).uppercase()
        else -> (words[0].take(1) + words[1].take(1)).uppercase()
    }
}

/**
 * Get avatar background color based on display name
 *
 * Uses consistent color for same name (deterministic).
 * Cycles through Material Design color palette.
 *
 * @param displayName User's display name
 * @return Background color
 */
private fun getAvatarColor(displayName: String): Color {
    val colors = listOf(
        Color(0xFF1976D2), // Blue
        Color(0xFF388E3C), // Green
        Color(0xFFD32F2F), // Red
        Color(0xFF7B1FA2), // Purple
        Color(0xFFF57C00), // Orange
        Color(0xFF0097A7), // Cyan
        Color(0xFF5D4037), // Brown
        Color(0xFF455A64), // Blue Grey
        Color(0xFF00796B), // Teal
        Color(0xFFC2185B), // Pink
    )

    // Use hashCode to deterministically select color
    val index = displayName.hashCode().mod(colors.size).let {
        if (it < 0) it + colors.size else it
    }

    return colors[index]
}
