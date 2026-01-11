package com.daylink.app.ui.screens.chat

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Business
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import com.daylink.app.ui.components.chat.ConnectionStatus
import com.daylink.app.ui.components.chat.MessageBubble
import com.daylink.app.ui.components.chat.MentionAutocomplete
import com.daylink.app.network.WebSocketManager
import kotlinx.coroutines.launch

/**
 * ConversationScreen displays a single conversation with messages
 *
 * Features:
 * - LazyColumn with reverse layout (scroll to bottom)
 * - MessageBubble for each message
 * - TextField for message input with Send button
 * - @ mention autocomplete for group conversations
 * - Infinite scroll: load older messages when scrolled to top
 * - ConnectionStatus indicator in top bar
 * - Inactive group banner with disabled input (FR-018c)
 *
 * Requirements: FR-008, FR-009, FR-033, FR-056, FR-057
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConversationScreen(
    navController: NavController,
    viewModel: ConversationViewModel = hiltViewModel()
) {
    val messages by viewModel.messages.collectAsState()
    val hasMoreMessages by viewModel.hasMoreMessages.collectAsState()
    val isLoadingMore by viewModel.isLoadingMore.collectAsState()
    val errorMessage by viewModel.errorMessage.collectAsState()
    val isRemovedFromWorkspace by viewModel.isRemovedFromWorkspace.collectAsState()
    val workspaceMembers by viewModel.workspaceMembers.collectAsState()
    val isWorkspaceConversation by viewModel.isWorkspaceConversation.collectAsState()
    val isWorkspaceActive by viewModel.isWorkspaceActive.collectAsState()
    val conversationTitle by viewModel.conversationTitle.collectAsState()
    val workspace by viewModel.workspace.collectAsState()

    var messageText by remember { mutableStateOf("") }
    var showMentionAutocomplete by remember { mutableStateOf(false) }
    var mentionQuery by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()

    // Detect scroll to top for pagination
    LaunchedEffect(listState.canScrollForward) {
        if (!listState.canScrollForward && hasMoreMessages && !isLoadingMore) {
            viewModel.loadOlderMessages()
        }
    }

    // Auto-mark messages as read when conversation screen is visible
    LaunchedEffect(messages) {
        // Mark all received messages as read when the conversation is open
        viewModel.markMessagesAsRead()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(conversationTitle, fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    // Connection status indicator
                    ConnectionStatus(
                        state = WebSocketManager.ConnectionState.Connected, // TODO: Get from repository
                        modifier = Modifier
                            .padding(end = 16.dp)
                            .testTag("connection_status")
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        bottomBar = {
            Column {
                // Banner for inactive group (FR-018c)
                if (isWorkspaceConversation && !isWorkspaceActive) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.3f)
                    ) {
                        Text(
                            text = "This workspace has been deactivated. Messages are read-only.",
                            modifier = Modifier.padding(16.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }

                // Banner for removed members (FR-062)
                if (isRemovedFromWorkspace) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = "You are no longer a member of this workspace. Messages are read-only.",
                            modifier = Modifier.padding(16.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Mention autocomplete dropdown (shown above input bar)
                if (showMentionAutocomplete && isWorkspaceConversation) {
                    MentionAutocomplete(
                        query = mentionQuery,
                        members = workspaceMembers,
                        onSelect = { selectedUser ->
                            // Replace @query with @username
                            val lastAtIndex = messageText.lastIndexOf('@')
                            if (lastAtIndex >= 0) {
                                val beforeMention = messageText.substring(0, lastAtIndex)
                                messageText = "$beforeMention@${selectedUser.username} "
                            }
                            showMentionAutocomplete = false
                            mentionQuery = ""
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp)
                    )
                }

                MessageInputBar(
                    message = messageText,
                    onMessageChange = { newText ->
                        messageText = newText

                        // Detect @ mention for group conversations
                        if (isWorkspaceConversation) {
                            val lastAtIndex = newText.lastIndexOf('@')
                            if (lastAtIndex >= 0) {
                                val textAfterAt = newText.substring(lastAtIndex + 1)
                                // Check if there's a space after @, if so, close autocomplete
                                if (textAfterAt.contains(' ') || textAfterAt.contains('\n')) {
                                    showMentionAutocomplete = false
                                    mentionQuery = ""
                                } else {
                                    // Show autocomplete and extract query
                                    showMentionAutocomplete = true
                                    mentionQuery = textAfterAt
                                }
                            } else {
                                showMentionAutocomplete = false
                                mentionQuery = ""
                            }
                        }
                    },
                    onSendClick = {
                        if (messageText.isNotBlank()) {
                            viewModel.sendMessage(messageText)
                            messageText = ""
                            showMentionAutocomplete = false
                            mentionQuery = ""
                            // Scroll to bottom after sending
                            coroutineScope.launch {
                                if (messages.isNotEmpty()) {
                                    listState.animateScrollToItem(messages.size - 1)
                                }
                            }
                        }
                    },
                    enabled = !isRemovedFromWorkspace && (isWorkspaceActive || !isWorkspaceConversation) // Disable if removed or group inactive (FR-062, FR-018c)
                )
            }
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            // Error message banner
            errorMessage?.let { error ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.errorContainer
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = error,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { viewModel.clearError() }) {
                            Text("Dismiss")
                        }
                    }
                }
            }

            // Workspace context indicator (T095: Phase 9 - US6-AC1)
            if (isWorkspaceConversation && workspace != null) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("workspace_context_indicator"),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Start
                    ) {
                        Icon(
                            imageVector = Icons.Default.Business,
                            contentDescription = "Workspace",
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Workspace: ${workspace?.name ?: "Unknown"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            // Messages list
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("message_list"),
                reverseLayout = true // Start from bottom
            ) {
                items(messages.reversed(), key = { it.id }) { message ->
                    MessageBubble(
                        message = message,
                        sender = null, // TODO: Fetch from UserDao
                        isFromMe = message.isFromMe
                    )
                }

                // Loading indicator for pagination
                if (isLoadingMore) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                strokeWidth = 2.dp
                            )
                        }
                    }
                }

                // Empty state
                if (messages.isEmpty() && !isLoadingMore) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "No messages yet. Start the conversation!",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MessageInputBar(
    message: String,
    onMessageChange: (String) -> Unit,
    onSendClick: () -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 3.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            TextField(
                value = message,
                onValueChange = onMessageChange,
                modifier = Modifier
                    .weight(1f)
                    .testTag("message_input"),
                placeholder = { Text("Type a message...") },
                enabled = enabled,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                ),
                maxLines = 5
            )

            Spacer(modifier = Modifier.width(8.dp))

            IconButton(
                onClick = onSendClick,
                enabled = enabled && message.isNotBlank(),
                modifier = Modifier.testTag("send_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Send,
                    contentDescription = "Send message",
                    tint = if (enabled && message.isNotBlank()) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                    }
                )
            }
        }
    }
}
