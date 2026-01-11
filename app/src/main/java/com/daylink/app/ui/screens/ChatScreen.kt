package com.daylink.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Message
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.daylink.app.MainViewModel
import com.daylink.app.audio.SpeechRecognizerManager
import com.daylink.app.audio.TtsInterface
import com.daylink.app.ui.components.MessageBubble
import com.daylink.app.service.BackgroundTtsService
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import android.content.Intent
import com.daylink.app.DaylinkApplication
import com.daylink.app.settings.AppSettings
import com.daylink.app.ui.components.chat.TypingIndicator
import com.daylink.app.ui.components.common.EmptyState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    chatId: String = "default",
    initialMessage: String? = null,
    onOpenSettings: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenStatistics: () -> Unit = {},
    onOpenChatList: () -> Unit = {},
    speech: SpeechRecognizerManager,
    tts: TtsInterface,
    mainViewModel: MainViewModel,
    vm: ChatViewModel = viewModel()
) {
    val state by vm.state.collectAsState()
    val ttsEnabled by mainViewModel.ttsEnabled.collectAsState()
    val listState = rememberLazyListState()
    val context = LocalContext.current
    
    // State for delete confirmation dialog
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    
    // Get font size setting
    val fontSize = remember { AppSettings.getFontSize(context) }
    
    // Switch to the specified chat when this screen opens
    LaunchedEffect(chatId) {
        vm.switchToChat(chatId)
    }

    // Auto-send initial message if provided
    LaunchedEffect(initialMessage) {
        if (!initialMessage.isNullOrBlank()) {
            // Update input and send the message
            vm.updateInput(initialMessage)
            vm.send(speak = ttsEnabled)
        }
    }

    // Get current username
    val authManager = (context.applicationContext as DaylinkApplication).authenticationManager
    val currentUsername by remember { 
        mutableStateOf(authManager.getCurrentUsername())
    }

    // Auto-scroll to bottom when new messages arrive or when screen is opened
    LaunchedEffect(state.messages.size, state.messages.lastOrNull()?.text) {
        if (state.messages.isNotEmpty()) {
            listState.animateScrollToItem(state.messages.size - 1)
        }
    }
    
    // Ensure we're at the bottom when the screen first loads
    LaunchedEffect(Unit) {
        if (state.messages.isNotEmpty()) {
            listState.scrollToItem(state.messages.size - 1)
        }
    }

    Column(
        Modifier.fillMaxSize()
    ) {
        // Search bar
        if (state.isSearching) {
            OutlinedTextField(
                    value = state.searchQuery,
                    onValueChange = vm::updateSearchQuery,
                    label = { 
                        Text(
                            "Search messages...",
                            fontSize = (MaterialTheme.typography.bodyMedium.fontSize.value * fontSize.toFloat()).sp
                        ) 
                    },
                    placeholder = { 
                        Text(
                            "Type to search",
                            fontSize = (MaterialTheme.typography.bodyMedium.fontSize.value * fontSize.toFloat()).sp
                        ) 
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    singleLine = true,
                    leadingIcon = {
                        Icon(Icons.Default.Search, contentDescription = "Search")
                    },
                    trailingIcon = if (state.searchQuery.isNotBlank()) {
                        {
                            IconButton(onClick = { vm.updateSearchQuery("") }) {
                                Icon(Icons.Default.Clear, contentDescription = "Clear")
                            }
                        }
                    } else null,
                    shape = RoundedCornerShape(24.dp),
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = (MaterialTheme.typography.bodyMedium.fontSize.value * fontSize.toFloat()).sp
                    )
            )
        }
        // Chat messages
        LazyColumn(
            state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val messagesToShow = if (state.isSearching) state.filteredMessages else state.messages

            if (messagesToShow.isEmpty() && !state.isSearching) {
                item {
                    EmptyStateMessage()
                }
            }

            if (messagesToShow.isEmpty() && state.isSearching) {
                item {
                    Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                Icons.Default.Search,
                                contentDescription = null,
                                modifier = Modifier.size(48.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = "No messages found",
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Try different search terms",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                            )
                        }
                    }
                }
                
                items(messagesToShow) { msg ->
                    val isUser = msg.role == "user"
                    val showSpeaker = !isUser && ttsEnabled

                    MessageBubble(
                        text = msg.text,
                        isUser = isUser,
                        messageType = msg.role,
                        timestamp = msg.timestamp,
                        onSpeak = if (showSpeaker) {
                            {
                                // Use BackgroundTtsService to properly route audio to headphones/speakers
                                val speakIntent = Intent(context, BackgroundTtsService::class.java).apply {
                                    putExtra("text_to_speak", msg.text)
                                    putExtra("message_type", "manual_chat_${msg.role}")
                                    putExtra("is_server_message", msg.role == "server")
                                    putExtra("is_voice_command", false) // Manual clicks don't trigger auto-listening
                                    putExtra("wake_device", true)
                                }
                                try {
                                    context.startService(speakIntent)
                                } catch (e: Exception) {
                                    // Fallback to old TTS if service fails
                                    tts.speak(msg.text)
                                }
                            }
                        } else null
                    )
            }

            // Typing indicator
            if (state.loading) {
                item {
                    Box(
                            modifier = Modifier
                                .padding(start = 16.dp, top = 4.dp, bottom = 4.dp)
                                .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 20.dp, bottomEnd = 20.dp, bottomStart = 20.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                        ) {
                            TypingIndicator(
                                dotColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                dotSize = 8.dp
                            )
                    }
                }
            }

            // Spacer for better last message visibility
            item {
                Spacer(modifier = Modifier.height(8.dp))
            }
        }

        // Delete confirmation dialog
        if (showDeleteDialog) {
            AlertDialog(
                onDismissRequest = { showDeleteDialog = false },
                title = {
                    Text(
                        "Clear All Messages",
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Text(
                        "Are you sure you want to delete all chat messages? This action cannot be undone."
                    )
                },
                confirmButton = {
                    FilledTonalButton(
                        onClick = {
                            vm.clearCurrentChat()
                            showDeleteDialog = false
                        },
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                        )
                    ) {
                        Text("Delete All")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showDeleteDialog = false }) {
                        Text("Cancel")
                    }
                }
            )
        }
    }
}

@Composable
private fun EmptyStateMessage() {
    EmptyState(
        icon = Icons.Default.Message,
        title = "Start a conversation",
        description = "Use the input bar below to send a message"
    )
}
