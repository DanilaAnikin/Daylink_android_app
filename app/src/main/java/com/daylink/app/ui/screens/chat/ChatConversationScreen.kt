// ui/screens/chat/ChatConversationScreen.kt
package com.daylink.app.ui.screens.chat

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.daylink.app.sync.MatrixSyncManager
import com.daylink.app.ui.screens.chat.components.ConnectionState
import com.daylink.app.ui.screens.chat.components.ConnectionStatusBar
import com.daylink.app.ui.screens.chat.components.DateDivider
import com.daylink.app.ui.screens.chat.components.MessageBubble
import com.daylink.app.ui.screens.chat.components.MessageInput
import com.daylink.app.ui.viewmodels.chat.ChatConversationViewModel
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Date
import javax.inject.Inject

/**
 * Chat conversation screen with reverse layout
 *
 * Displays chat conversation with:
 * - Message list (reverse layout, newest at bottom)
 * - Message grouping (T041)
 * - Pagination (T040)
 * - Auto-scroll to bottom (T042)
 * - Scroll-to-bottom FAB (T043)
 * - Message input
 * - Date dividers
 * - Manage members button (T074, admin only)
 *
 * ## Feature 096: Android Chat Frontend
 * Real-time messaging with offline-first architecture.
 *
 * ## Features
 * - T040: LazyColumn with reverseLayout=true, pagination detection
 * - T041: Message grouping (applied by ViewModel)
 * - T042: Auto-scroll when near bottom and new message arrives
 * - T043: Scroll-to-bottom FAB (visible when scrolled up >3 items)
 * - T074: Manage members button (admin only, navigates to RoomMemberManagementScreen)
 * - Date dividers between different days
 *
 * ## Layout
 * - Top: TopAppBar with room name and manage members button
 * - Middle: LazyColumn (reversed) with messages
 * - Bottom: MessageInput
 * - Overlay: Scroll-to-bottom FAB (when scrolled up)
 *
 * @param roomId Room UUID
 * @param currentUserId Current user's Matrix ID (for sending messages)
 * @param currentUserDisplayName Current user's display name
 * @param currentUserAvatarUrl Current user's avatar URL (optional)
 * @param onBackClick Callback when back button clicked
 * @param onManageMembersClick Callback when manage members button clicked (T074)
 * @param isCurrentUserAdmin Whether current user can manage members (T074)
 * @param modifier Compose modifier
 * @param viewModel ViewModel instance (injected via Hilt)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatConversationScreen(
    roomId: String,
    currentUserId: String,
    currentUserDisplayName: String,
    currentUserAvatarUrl: String? = null,
    onBackClick: () -> Unit,
    onManageMembersClick: () -> Unit = {},
    isCurrentUserAdmin: Boolean = false,
    modifier: Modifier = Modifier,
    viewModel: ChatConversationViewModel = hiltViewModel()
) {
    val messages by viewModel.messages.collectAsState()
    val room by viewModel.room.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val isSendingMessage by viewModel.isSendingMessage.collectAsState()
    val errorMessage by viewModel.errorMessage.collectAsState()
    val hasMoreMessages by viewModel.hasMoreMessages.collectAsState()
    val syncConnectionState by viewModel.connectionState.collectAsState()

    // Map MatrixSyncManager.ConnectionState to ConnectionStatusBar.ConnectionState (T064)
    val connectionState = when (syncConnectionState) {
        MatrixSyncManager.ConnectionState.CONNECTED -> ConnectionState.CONNECTED
        MatrixSyncManager.ConnectionState.SYNCING -> ConnectionState.SYNCING
        MatrixSyncManager.ConnectionState.DISCONNECTED -> ConnectionState.DISCONNECTED
    }

    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    // T042: Auto-scroll detection - check if user is near bottom
    val isNearBottom by remember {
        derivedStateOf {
            val firstVisibleItemIndex = listState.firstVisibleItemIndex
            firstVisibleItemIndex <= 3 // Within first 3 items = near bottom
        }
    }

    // T043: Show scroll-to-bottom FAB when scrolled up >3 items
    val showScrollToBottomFab by remember {
        derivedStateOf {
            val firstVisibleItemIndex = listState.firstVisibleItemIndex
            firstVisibleItemIndex > 3
        }
    }

    // Load conversation when room changes
    LaunchedEffect(roomId) {
        viewModel.loadConversation(roomId)
    }

    // T042: Auto-scroll to bottom when new message arrives and user is near bottom
    LaunchedEffect(messages.size) {
        if (isNearBottom && messages.isNotEmpty()) {
            listState.animateScrollToItem(0)
        }
    }

    // Mark room as read when viewing
    LaunchedEffect(roomId) {
        viewModel.markAsRead()
    }

    // Show error snackbar
    LaunchedEffect(errorMessage) {
        errorMessage?.let { error ->
            snackbarHostState.showSnackbar(error)
            viewModel.clearError()
        }
    }

    // T040: Pagination - load more when scrolling to top
    LaunchedEffect(listState.canScrollBackward) {
        if (!listState.canScrollBackward && hasMoreMessages && !isLoading) {
            // Reached end of list, load more
            val lastVisibleItemIndex = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index
            if (lastVisibleItemIndex == messages.size - 1) {
                viewModel.loadMoreMessages()
            }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = room?.name ?: "Chat",
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(
                            imageVector = Icons.Default.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                actions = {
                    // T074: Manage members button (admin only)
                    if (isCurrentUserAdmin) {
                        IconButton(onClick = onManageMembersClick) {
                            Icon(
                                imageVector = Icons.Default.Group,
                                contentDescription = "Manage members"
                            )
                        }
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // T064: Connection status bar with AnimatedVisibility
                ConnectionStatusBar(
                    connectionState = connectionState,
                    modifier = Modifier.fillMaxWidth()
                )

                // Message list (T040: reverse layout)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    when {
                        // Loading state (initial load)
                        isLoading && messages.isEmpty() -> {
                            CircularProgressIndicator(
                                modifier = Modifier.align(Alignment.Center)
                            )
                        }

                        // Empty state
                        !isLoading && messages.isEmpty() -> {
                            Text(
                                text = "No messages yet",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .padding(32.dp)
                            )
                        }

                        // Message list with grouping
                        else -> {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                state = listState,
                                reverseLayout = true // T040: Newest messages at bottom
                            ) {
                                // Messages (reversed, so newest first in list)
                                items(
                                    items = messages,
                                    key = { it.message.id }
                                ) { groupedMessage ->
                                    Column(
                                        // T095: Hardware-accelerated rendering for 60 FPS scroll (SC-006)
                                        modifier = Modifier.graphicsLayer {
                                            compositingStrategy = CompositingStrategy.Offscreen
                                        }
                                    ) {
                                        // T041: Message with grouping, T065: Retry callback
                                        MessageBubble(
                                            message = groupedMessage.message,
                                            groupPosition = groupedMessage.groupPosition,
                                            onRetryClick = { messageId ->
                                                viewModel.retryMessage(messageId)
                                            }
                                        )

                                        // Date divider (T036)
                                        // Show divider before this message if it's a different day than next message
                                        val messageIndex = messages.indexOf(groupedMessage)
                                        val nextMessage = messages.getOrNull(messageIndex + 1)
                                        if (nextMessage != null && !isSameDay(
                                                groupedMessage.message.timestamp,
                                                nextMessage.message.timestamp
                                            )
                                        ) {
                                            DateDivider(timestamp = groupedMessage.message.timestamp)
                                        }

                                        // Show divider after last message (oldest)
                                        if (messageIndex == messages.size - 1) {
                                            DateDivider(timestamp = groupedMessage.message.timestamp)
                                        }
                                    }
                                }

                                // Loading indicator for pagination
                                if (isLoading && messages.isNotEmpty()) {
                                    item {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(16.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            CircularProgressIndicator()
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // T043: Scroll-to-bottom FAB
                    if (showScrollToBottomFab) {
                        SmallFloatingActionButton(
                            onClick = {
                                coroutineScope.launch {
                                    listState.animateScrollToItem(0)
                                }
                            },
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(16.dp),
                            containerColor = MaterialTheme.colorScheme.primary
                        ) {
                            Icon(
                                imageVector = Icons.Default.KeyboardArrowDown,
                                contentDescription = "Scroll to bottom",
                                tint = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }
                }

                // Message input (T035, T096: with character limit warning)
                MessageInput(
                    onSendMessage = { text ->
                        viewModel.sendMessage(
                            body = text,
                            senderMatrixId = currentUserId,
                            senderDisplayName = currentUserDisplayName,
                            senderAvatarUrl = currentUserAvatarUrl
                        )
                    },
                    snackbarHostState = snackbarHostState // T096: Pass snackbarHostState for warnings
                )
            }
        }
    }
}

/**
 * Check if two timestamps represent the same day
 */
private fun isSameDay(timestamp1: Long, timestamp2: Long): Boolean {
    val cal1 = Calendar.getInstance().apply { time = Date(timestamp1) }
    val cal2 = Calendar.getInstance().apply { time = Date(timestamp2) }

    return cal1.get(Calendar.YEAR) == cal2.get(Calendar.YEAR) &&
            cal1.get(Calendar.DAY_OF_YEAR) == cal2.get(Calendar.DAY_OF_YEAR)
}
