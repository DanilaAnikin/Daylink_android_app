package com.danila.voiceassistant.ui.screens.chat

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Message
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import com.daylink.app.data.chat.DirectConversation
import com.daylink.app.data.chat.User
import com.daylink.app.data.local.entities.GroupEntity
import com.daylink.app.ui.components.chat.ConversationListItem
import com.google.accompanist.swiperefresh.SwipeRefresh
import com.google.accompanist.swiperefresh.rememberSwipeRefreshState
import kotlinx.coroutines.launch

/**
 * ChatListScreen displays tabs for Direct Messages and Workspaces
 *
 * Features:
 * - TabRow with 2 tabs: "Direct Messages", "Workspaces"
 * - LazyColumn for conversation lists
 * - ConversationListItem for each conversation
 * - FloatingActionButton: "New DM" for Direct Messages, "Create Workspace" for Workspaces
 * - Pull-to-refresh for syncing
 * - Empty state for no conversations
 *
 * Requirements: FR-007, FR-013, FR-028, FR-031
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ChatListScreen(
    navController: NavController,
    viewModel: ChatListViewModel = hiltViewModel()
) {
    val directConversations by viewModel.directConversations.collectAsState()
    val workspaces by viewModel.groups.collectAsState()
    val directMessagesUnreadCount by viewModel.directMessagesUnreadCount.collectAsState()
    val workspacesUnreadCount by viewModel.groupsUnreadCount.collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val hasConversations by viewModel.hasConversations.collectAsState()

    val pagerState = rememberPagerState(pageCount = { 2 })
    val coroutineScope = rememberCoroutineScope()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Chat", fontWeight = FontWeight.SemiBold) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    if (pagerState.currentPage == 0) {
                        // Direct Messages tab - navigate to user search
                        navController.navigate("user_search")
                    } else {
                        // Workspaces tab - navigate to workspace creation
                        navController.navigate("workspace_creation")
                    }
                },
                containerColor = MaterialTheme.colorScheme.primary
            ) {
                Icon(
                    imageVector = if (pagerState.currentPage == 0) Icons.Default.Message else Icons.Default.Group,
                    contentDescription = if (pagerState.currentPage == 0) "New Direct Message" else "Create Workspace"
                )
            }
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            // Tab row
            TabRow(
                selectedTabIndex = pagerState.currentPage,
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.primary
            ) {
                Tab(
                    selected = pagerState.currentPage == 0,
                    onClick = {
                        coroutineScope.launch {
                            pagerState.animateScrollToPage(0)
                        }
                    },
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Direct Messages")
                            if (directMessagesUnreadCount > 0) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Badge { Text(directMessagesUnreadCount.toString()) }
                            }
                        }
                    }
                )
                Tab(
                    selected = pagerState.currentPage == 1,
                    onClick = {
                        coroutineScope.launch {
                            pagerState.animateScrollToPage(1)
                        }
                    },
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Groups")
                            if (workspacesUnreadCount > 0) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Badge { Text(workspacesUnreadCount.toString()) }
                            }
                        }
                    }
                )
            }

            // Pager content
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                SwipeRefresh(
                    state = rememberSwipeRefreshState(isRefreshing),
                    onRefresh = { viewModel.refreshWithLoadingState() }
                ) {
                    when (page) {
                        0 -> DirectMessagesTab(
                            conversations = directConversations,
                            hasConversations = hasConversations,
                            onConversationClick = { conversationId ->
                                navController.navigate("conversation/$conversationId")
                            },
                            viewModel = viewModel
                        )
                        1 -> WorkspacesTab(
                            groups = workspaces,
                            hasConversations = hasConversations,
                            onWorkspaceClick = { workspaceId ->
                                navController.navigate("workspace/$workspaceId")
                            },
                            viewModel = viewModel
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DirectMessagesTab(
    conversations: List<DirectConversation>,
    hasConversations: Boolean,
    onConversationClick: (String) -> Unit,
    viewModel: ChatListViewModel
) {
    if (conversations.isEmpty()) {
        EmptyState(
            message = if (hasConversations) {
                "No direct messages yet"
            } else {
                "Start a conversation by tapping the + button"
            },
            icon = Icons.Default.Message
        )
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize()
        ) {
            items(conversations, key = { it.id }) { conversation ->
                // Fetch other user from UserDao (cached during sync)
                var otherUser by remember { mutableStateOf<User?>(null) }
                val unreadCount by viewModel.getUnreadCount(conversation.id).collectAsState(initial = 0)

                LaunchedEffect(conversation.id) {
                    otherUser = viewModel.getOtherUser(conversation)
                }

                ConversationListItem(
                    conversation = conversation,
                    otherUser = otherUser,
                    unreadCount = unreadCount,
                    onClick = { onConversationClick(conversation.id) }
                )
                Divider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
            }
        }
    }
}

@Composable
private fun WorkspacesTab(
    groups: List<GroupEntity>,
    hasConversations: Boolean,
    onWorkspaceClick: (String) -> Unit,
    viewModel: ChatListViewModel
) {
    if (groups.isEmpty()) {
        EmptyState(
            message = if (hasConversations) {
                "No groups yet"
            } else {
                "Create a group by tapping the + button"
            },
            icon = Icons.Default.Group
        )
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize()
        ) {
            items(groups, key = { it.id }) { group ->
                val unreadCount by viewModel.getUnreadCount(group.id).collectAsState(initial = 0)

                ConversationListItem(
                    workspace = group,
                    unreadCount = unreadCount,
                    onClick = { onWorkspaceClick(group.id) }
                )
                Divider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
            }
        }
    }
}

@Composable
private fun EmptyState(
    message: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(64.dp),
                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
            )
        }
    }
}
