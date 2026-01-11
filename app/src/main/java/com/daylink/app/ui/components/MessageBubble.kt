package com.daylink.app.ui.components

import androidx.compose.animation.*
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.content.Intent
import com.daylink.app.settings.AppSettings
import java.text.SimpleDateFormat
import java.util.*

/**
 * MessageBubble - Legacy chat message bubble component for voice assistant conversations
 *
 * Displays individual chat messages in the main voice assistant conversation UI.
 * Provides rich message visualization with avatars, timestamps, and action menus
 * for user and AI responses. Supports three message types: user, AI assistant, and server.
 *
 * **Architecture Layer**: UI Layer - Jetpack Compose Components
 * **Design System**: Material3 with radial gradient avatars and asymmetric rounded corners
 * **Accessibility**: Haptic feedback on long press, TalkBack support via Material3
 *
 * **Key Features**:
 * - Three message types: user (primary), AI (assistant), server (notifications)
 * - Asymmetric bubble shapes (user: right-aligned, AI: left-aligned)
 * - Avatar icons with radial gradient backgrounds
 * - Long-press context menu with copy, share, read aloud actions
 * - Intelligent timestamp formatting (Just now, HH:mm, full date)
 * - Text-to-speech integration with speak button
 * - Font size customization from AppSettings
 * - Haptic feedback on long press interactions
 * - Maximum width constraint (280.dp) for readability
 *
 * **Visual Design**:
 * - User messages: Primary color, right-aligned, top-left 4.dp corner
 * - AI messages: Surface variant, left-aligned, top-right 4.dp corner
 * - Server messages: Tertiary container, "Server Message" label badge
 * - Shadows: 8.dp for user, 4.dp for AI/server
 *
 * @since 2025-01-10
 * @see AppSettings
 */

/**
 * Renders a chat message bubble with context actions
 *
 * Creates a Material3 Card with appropriate styling based on message type and sender.
 * Handles long-press interactions to show context menu with copy, share, and TTS actions.
 * Automatically formats timestamps based on message age using relative time strings.
 *
 * **Material3 Components Used**: Card, Icon, Text, DropdownMenu, IconButton
 * **User Interactions**: Long press for context menu, tap speak icon for TTS
 * **State Management**: Local state for menu visibility, Settings for font size
 * **Accessibility**: Haptic feedback, semantic content descriptions for icons
 *
 * **Usage Example**:
 * ```kotlin
 * @Composable
 * fun ChatScreen(messages: List<Message>) {
 *     LazyColumn {
 *         items(messages) { message ->
 *             MessageBubble(
 *                 text = message.content,
 *                 isUser = message.senderId == currentUserId,
 *                 messageType = if (message.isServer) "server" else "ai",
 *                 timestamp = message.createdAt,
 *                 onSpeak = { ttsEngine.speak(message.content) }
 *             )
 *         }
 *     }
 * }
 * ```
 *
 * @param text Message content to display (supports multiline text)
 * @param isUser True if message from current user (right-aligned, primary color)
 * @param onSpeak Optional callback for text-to-speech action (shows speak button if provided)
 * @param messageType Message category: "user", "ai", or "server" (default: "ai")
 * @param timestamp Unix timestamp in milliseconds (default: current time)
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MessageBubble(
    text: String,
    isUser: Boolean,
    onSpeak: (() -> Unit)? = null,
    messageType: String = "ai", // "user", "ai", or "server"
    timestamp: Long = System.currentTimeMillis()
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val haptic = LocalHapticFeedback.current
    var showMessageActions by remember { mutableStateOf(false) }
    var showTimestamp by remember { mutableStateOf(true) }
    
    // Get font size setting
    val fontSize = remember { AppSettings.getFontSize(context) }
    
    // Format timestamp with more detail
    val timeFormatter = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val dateFormatter = remember { SimpleDateFormat("MMM dd", Locale.getDefault()) }
    val fullDateFormatter = remember { SimpleDateFormat("MMM dd, yyyy 'at' HH:mm", Locale.getDefault()) }
    
    val timeString = remember(timestamp) { 
        val now = System.currentTimeMillis()
        val messageDate = Date(timestamp)
        val diff = now - timestamp
        
        when {
            diff < 60 * 1000 -> "Just now" // Less than 1 minute
            diff < 24 * 60 * 60 * 1000 -> timeFormatter.format(messageDate) // Same day
            diff < 7 * 24 * 60 * 60 * 1000 -> "${dateFormatter.format(messageDate)} ${timeFormatter.format(messageDate)}" // This week
            else -> fullDateFormatter.format(messageDate) // Older
        }
    }
    
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        if (!isUser) {
            // AI/Server Avatar
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(
                        when (messageType) {
                            "server" -> Brush.radialGradient(
                                colors = listOf(
                                    MaterialTheme.colorScheme.secondary,
                                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.8f)
                                )
                            )
                            else -> Brush.radialGradient(
                                colors = listOf(
                                    MaterialTheme.colorScheme.primary,
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.8f)
                                )
                            )
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = when (messageType) {
                        "server" -> Icons.Default.CloudQueue
                        else -> Icons.Default.Psychology
                    },
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
        }
        
        Box {
            Column(
                horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
            ) {
                // Message type indicator for server messages
                if (messageType == "server" && !isUser) {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                        ),
                        modifier = Modifier.padding(bottom = 4.dp)
                    ) {
                        Text(
                            text = "Server Message",
                            fontSize = (10 * fontSize.toFloat()).sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
                
                // Main message bubble
                AnimatedVisibility(
                    visible = true,
                    enter = scaleIn(initialScale = 0.8f) + fadeIn()
                ) {
                    Card(
                        modifier = Modifier
                            .widthIn(max = 280.dp)
                            .shadow(
                                elevation = if (isUser) 4.dp else 2.dp,
                                shape = RoundedCornerShape(
                                    topStart = if (isUser) 20.dp else 4.dp,
                                    topEnd = if (isUser) 4.dp else 20.dp,
                                    bottomStart = 20.dp,
                                    bottomEnd = 20.dp
                                ),
                                spotColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)
                            )
                            .combinedClickable(
                                onClick = { /* Click to select/copy message */ },
                                onLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    showMessageActions = true
                                }
                            ),
                        shape = RoundedCornerShape(
                            topStart = if (isUser) 20.dp else 4.dp,
                            topEnd = if (isUser) 4.dp else 20.dp,
                            bottomStart = 20.dp,
                            bottomEnd = 20.dp
                        ),
                        colors = CardDefaults.cardColors(
                            containerColor = when {
                                isUser -> MaterialTheme.colorScheme.primary
                                messageType == "server" -> MaterialTheme.colorScheme.tertiaryContainer
                                else -> MaterialTheme.colorScheme.surfaceContainerHigh
                            }
                        ),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                    ) {
                        Box(
                            modifier = Modifier.padding(16.dp)
                        ) {
                            Column {
                                Row(
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Text(
                                        text = text,
                                        color = when {
                                            isUser -> MaterialTheme.colorScheme.onPrimary
                                            messageType == "server" -> MaterialTheme.colorScheme.onTertiaryContainer
                                            else -> MaterialTheme.colorScheme.onSurface
                                        },
                                        style = MaterialTheme.typography.bodyLarge.copy(
                                            fontSize = (MaterialTheme.typography.bodyLarge.fontSize.value * fontSize.toFloat()).sp,
                                            lineHeight = (MaterialTheme.typography.bodyLarge.lineHeight.value * fontSize.toFloat()).sp
                                        ),
                                        modifier = Modifier.weight(1f)
                                    )

                                    // Action buttons
                                    if (!isUser) {
                                        Row {
                                            if (onSpeak != null) {
                                                IconButton(
                                                    onClick = onSpeak,
                                                    modifier = Modifier.size(24.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                                        contentDescription = "Speak",
                                                        tint = when {
                                                            messageType == "server" -> MaterialTheme.colorScheme.onTertiaryContainer
                                                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                                                        },
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                                
                                // Add bottom padding to make room for timestamp
                                Spacer(modifier = Modifier.height(8.dp))
                            }
                            
                            // Timestamp positioned at bottom-right
                            Text(
                                text = timeString,
                                style = MaterialTheme.typography.labelSmall,
                                color = when {
                                    isUser -> MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.7f)
                                    messageType == "server" -> MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.7f)
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                },
                                modifier = Modifier.align(Alignment.BottomEnd)
                            )
                        }
                    }
                }
            }
            
            // Enhanced message actions dropdown
            DropdownMenu(
                expanded = showMessageActions,
                onDismissRequest = { showMessageActions = false },
                modifier = Modifier.background(MaterialTheme.colorScheme.surface)
            ) {
                DropdownMenuItem(
                    text = { 
                        Text(
                            "Copy Message",
                            fontWeight = FontWeight.Medium
                        ) 
                    },
                    onClick = {
                        clipboardManager.setText(AnnotatedString(text))
                        showMessageActions = false
                    },
                    leadingIcon = {
                        Icon(
                            Icons.Default.ContentCopy, 
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                )
                
                DropdownMenuItem(
                    text = { 
                        Text(
                            "Share Message",
                            fontWeight = FontWeight.Medium
                        ) 
                    },
                    onClick = {
                        val shareIntent = Intent().apply {
                            action = Intent.ACTION_SEND
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, text)
                        }
                        context.startActivity(Intent.createChooser(shareIntent, "Share message"))
                        showMessageActions = false
                    },
                    leadingIcon = {
                        Icon(
                            Icons.Default.Share, 
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                )
                
                if (!isUser && onSpeak != null) {
                    DropdownMenuItem(
                        text = { 
                            Text(
                                "Read Aloud",
                                fontWeight = FontWeight.Medium
                            ) 
                        },
                        onClick = {
                            onSpeak()
                            showMessageActions = false
                        },
                        leadingIcon = {
                            Icon(
                                Icons.AutoMirrored.Filled.VolumeUp, 
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    )
                }
            }
        }
        
        if (isUser) {
            Spacer(modifier = Modifier.width(8.dp))
            // User Avatar
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.primary,
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.8f)
                            )
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Person,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
