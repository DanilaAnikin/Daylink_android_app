package com.daylink.app.ui.screens.voice.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * TranscriptEntry - Data class representing a single transcript entry
 *
 * @param text The spoken text
 * @param role The speaker role ("user" or "assistant")
 * @param timestamp Optional timestamp for the entry
 * @param id Unique identifier for the entry (used for animation keys)
 */
data class TranscriptEntry(
    val text: String,
    val role: String,
    val timestamp: Long = System.currentTimeMillis(),
    val id: String = "${role}_${timestamp}"
)

/**
 * TranscriptView - Scrollable transcript display for voice conversation
 *
 * Part of Feature 070: Voice Assistant Refactor
 *
 * Features:
 * - Auto-scroll to bottom when new entries are added (with animation)
 * - Color-coded entries (blue for user, green for assistant)
 * - Timestamp display for each entry
 * - Responsive layout with proper spacing
 * - Empty state message with animated placeholder
 * - Smooth entry animations for new messages
 *
 * Visual Design:
 * - User entries: Right-aligned with blue accent and person icon
 * - Assistant entries: Left-aligned with green accent and robot icon
 * - Rounded corners for each entry (chat bubble style)
 * - Subtle background colors
 * - Timestamps shown for each message
 *
 * @param entries List of transcript entries to display
 * @param modifier Optional modifier for layout customization
 *
 * @since 2025-12-20
 */
@Composable
fun TranscriptView(
    entries: List<TranscriptEntry>,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()

    // Track previous entry count for animation trigger
    var previousEntryCount by remember { mutableIntStateOf(0) }
    val isNewEntry = entries.size > previousEntryCount

    // Auto-scroll to bottom when new entries are added
    LaunchedEffect(entries.size) {
        if (entries.isNotEmpty()) {
            // Small delay to ensure the item is rendered before scrolling
            delay(50)
            listState.animateScrollToItem(
                index = entries.lastIndex,
                scrollOffset = 0
            )
        }
        previousEntryCount = entries.size
    }

    // Also scroll when the last item's text changes (for streaming updates)
    val lastEntryText = entries.lastOrNull()?.text
    LaunchedEffect(lastEntryText) {
        if (entries.isNotEmpty() && listState.layoutInfo.totalItemsCount > 0) {
            // Only auto-scroll if we're already near the bottom
            val lastVisibleIndex = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            if (lastVisibleIndex >= entries.lastIndex - 2) {
                listState.animateScrollToItem(entries.lastIndex)
            }
        }
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .fillMaxHeight(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
        ),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp)
        ) {
            // Header with message count
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Transcript",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                if (entries.isNotEmpty()) {
                    Text(
                        text = "${entries.size} message${if (entries.size != 1) "s" else ""}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                    )
                }
            }

            HorizontalDivider(
                modifier = Modifier.padding(bottom = 8.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.2f)
            )

            // Empty state
            if (entries.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Default.SmartToy,
                            contentDescription = null,
                            modifier = Modifier.size(48.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Conversation will appear here",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Tap the microphone to start",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                        )
                    }
                }
            } else {
                // Transcript entries with animations
                LazyColumn(
                    state = listState,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    itemsIndexed(
                        items = entries,
                        key = { _, entry -> entry.id }
                    ) { index, entry ->
                        // Animate new entries
                        val isLastItem = index == entries.lastIndex
                        val shouldAnimate = isLastItem && isNewEntry

                        AnimatedVisibility(
                            visible = true,
                            enter = if (shouldAnimate) {
                                fadeIn(animationSpec = tween(300)) +
                                        slideInVertically(
                                            animationSpec = tween(300),
                                            initialOffsetY = { it / 2 }
                                        )
                            } else {
                                fadeIn(animationSpec = tween(0))
                            }
                        ) {
                            TranscriptEntryItem(entry = entry)
                        }
                    }
                }
            }
        }
    }
}

/**
 * TranscriptEntryItem - Single transcript entry item with chat bubble style
 *
 * @param entry The transcript entry to display
 */
@Composable
private fun TranscriptEntryItem(entry: TranscriptEntry) {
    val isUser = entry.role.lowercase() == "user"

    // Determine styling based on role
    val backgroundColor = if (isUser) {
        Color(0xFF42A5F5).copy(alpha = 0.15f) // Blue for user
    } else {
        Color(0xFF66BB6A).copy(alpha = 0.15f) // Green for assistant
    }

    val accentColor = if (isUser) {
        Color(0xFF42A5F5) // Blue
    } else {
        Color(0xFF66BB6A) // Green
    }

    val icon = if (isUser) {
        Icons.Default.Person
    } else {
        Icons.Default.SmartToy
    }

    val roleLabel = if (isUser) "You" else "Assistant"

    // Chat bubble alignment
    val alignment = if (isUser) Alignment.End else Alignment.Start

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = alignment
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 300.dp)
                .fillMaxWidth(0.85f),
            shape = RoundedCornerShape(
                topStart = 16.dp,
                topEnd = 16.dp,
                bottomStart = if (isUser) 16.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 16.dp
            ),
            color = backgroundColor
        ) {
            Column(
                modifier = Modifier.padding(12.dp)
            ) {
                // Header with icon and role
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(bottom = 6.dp)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = accentColor
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = roleLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = accentColor
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    Text(
                        text = formatTimestamp(entry.timestamp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                    )
                }

                // Transcript text
                Text(
                    text = entry.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

/**
 * Format timestamp to readable time string
 *
 * @param timestamp Unix timestamp in milliseconds
 * @return Formatted time string (e.g., "2:30 PM")
 */
private fun formatTimestamp(timestamp: Long): String {
    val formatter = SimpleDateFormat("h:mm a", Locale.getDefault())
    return formatter.format(Date(timestamp))
}
