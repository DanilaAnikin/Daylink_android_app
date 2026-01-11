// ui/screens/chat/ChatRoomListScreen.kt
package com.daylink.app.ui.screens.chat

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.daylink.app.sync.MatrixSyncManager
import com.daylink.app.ui.screens.chat.components.RoomListItem
import com.daylink.app.ui.viewmodels.chat.ChatRoomListViewModel
import com.daylink.app.ui.viewmodels.chat.SpaceFilterViewModel

/**
 * Chat room list screen
 *
 * Displays list of chat rooms sorted by last activity with:
 * - Real-time unread badges (T045)
 * - Pull-to-refresh via Matrix sync
 * - Empty state
 * - Error handling
 * - Create room FAB (T054 - Phase 4)
 *
 * ## Feature 096: Android Chat Frontend
 * Real-time messaging with offline-first architecture.
 *
 * ## Features
 * - T039: LazyColumn with room list
 * - T045: Real-time unread badge updates (<1s latency)
 * - T046: Navigation to conversation screen
 * - Activity-based sorting (newest first)
 * - Workspace filtering
 *
 * ## Performance
 * - Reactive Flow updates (automatic refresh)
 * - Efficient LazyColumn rendering
 * - No manual polling needed
 *
 * @param workspaceId Current workspace UUID
 * @param onRoomClick Callback when room is clicked (T046)
 * @param onCreateRoomClick Callback when create room FAB is clicked (Phase 4)
 * @param modifier Compose modifier
 * @param viewModel ViewModel instance (injected via Hilt)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatRoomListScreen(
    workspaceId: String,
    onRoomClick: (String) -> Unit,
    onCreateRoomClick: () -> Unit = {},
    onSignInToMatrixClick: () -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: ChatRoomListViewModel = hiltViewModel(),
    spaceFilterViewModel: SpaceFilterViewModel = hiltViewModel()
) {
    val rooms by viewModel.rooms.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val errorMessage by viewModel.errorMessage.collectAsState()
    val syncState by viewModel.syncState.collectAsState()
    val failedAutoJoin by viewModel.failedAutoJoin.collectAsState()
    val authState by viewModel.authState.collectAsState()

    // Space filter state (T080 - Phase 7)
    val selectedSpaceId by spaceFilterViewModel.selectedSpaceId.collectAsState()
    val availableSpaces by spaceFilterViewModel.availableSpaces.collectAsState()
    var showSpaceDropdown by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }

    // Initialize space filter (T080)
    LaunchedEffect(workspaceId) {
        spaceFilterViewModel.initialize(workspaceId)
    }

    // Load rooms when workspace or space filter changes (T081, T082)
    LaunchedEffect(workspaceId, selectedSpaceId) {
        viewModel.loadRooms(workspaceId, selectedSpaceId)
    }

    // Show error snackbar
    LaunchedEffect(errorMessage) {
        errorMessage?.let { error ->
            snackbarHostState.showSnackbar(error)
            viewModel.clearError()
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Chat",
                        style = MaterialTheme.typography.headlineSmall
                    )
                },
                actions = {
                    // Sync status indicator
                    when (syncState) {
                        is MatrixSyncManager.SyncState.SYNCING -> {
                            Text(
                                text = "Syncing...",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(end = 16.dp)
                            )
                        }
                        is MatrixSyncManager.SyncState.ERROR -> {
                            TextButton(
                                onClick = { viewModel.refresh() }
                            ) {
                                Text("Retry")
                            }
                        }
                        else -> {}
                    }
                }
            )
        },
        floatingActionButton = {
            // Create room FAB (T054 - Phase 4)
            FloatingActionButton(
                onClick = onCreateRoomClick,
                containerColor = MaterialTheme.colorScheme.primary
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "Create room"
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            when {
                // Matrix authentication needed - show sign in button
                authState is ChatRoomListViewModel.AuthState.NeedsAuthentication -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = "Sign in to Chat",
                            style = MaterialTheme.typography.headlineSmall,
                            textAlign = TextAlign.Center
                        )
                        androidx.compose.foundation.layout.Spacer(modifier = Modifier.padding(8.dp))
                        Text(
                            text = "Connect to Matrix chat to start messaging your team",
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        androidx.compose.foundation.layout.Spacer(modifier = Modifier.padding(24.dp))
                        Button(
                            onClick = {
                                timber.log.Timber.d("ChatRoomListScreen: Sign in to Chat button clicked")
                                onSignInToMatrixClick()
                            },
                            modifier = Modifier.fillMaxWidth(0.7f)
                        ) {
                            Text("Sign in to Chat")
                        }
                    }
                }

                // Matrix authentication in progress
                authState is ChatRoomListViewModel.AuthState.Authenticating -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        CircularProgressIndicator()
                        androidx.compose.foundation.layout.Spacer(modifier = Modifier.padding(16.dp))
                        Text(
                            text = "Completing authentication...",
                            style = MaterialTheme.typography.bodyLarge,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                // Matrix authentication error
                authState is ChatRoomListViewModel.AuthState.Error -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = "Authentication Error",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center
                        )
                        androidx.compose.foundation.layout.Spacer(modifier = Modifier.padding(8.dp))
                        Text(
                            text = (authState as ChatRoomListViewModel.AuthState.Error).message,
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        androidx.compose.foundation.layout.Spacer(modifier = Modifier.padding(16.dp))
                        Button(
                            onClick = { viewModel.loadRooms(workspaceId) }
                        ) {
                            Text("Retry")
                        }
                    }
                }

                // Loading state (initial load)
                isLoading && rooms.isEmpty() -> {
                    CircularProgressIndicator(
                        modifier = Modifier.align(Alignment.Center)
                    )
                }

                // Empty state
                !isLoading && rooms.isEmpty() -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center
                    ) {
                        Text(
                            text = "No chat rooms",
                            style = MaterialTheme.typography.headlineSmall,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "Create a room to start chatting",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                }

                // Room list (T039, T045)
                else -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                        // Loading indicator (during refresh)
                        if (isLoading && rooms.isNotEmpty()) {
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        // Space filter dropdown and clear button (T080, T082, T083 - Phase 7)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Space filter dropdown (T080)
                            Box {
                                OutlinedButton(
                                    onClick = { showSpaceDropdown = true }
                                ) {
                                    Text(
                                        text = if (selectedSpaceId == null) {
                                            "All Rooms"
                                        } else {
                                            availableSpaces.find { it.id == selectedSpaceId }?.name ?: "All Rooms"
                                        }
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Icon(
                                        imageVector = Icons.Default.ArrowDropDown,
                                        contentDescription = "Select space"
                                    )
                                }

                                // Dropdown menu (T080, T082)
                                DropdownMenu(
                                    expanded = showSpaceDropdown,
                                    onDismissRequest = { showSpaceDropdown = false }
                                ) {
                                    // "All Rooms" option (default)
                                    DropdownMenuItem(
                                        text = { Text("All Rooms") },
                                        onClick = {
                                            spaceFilterViewModel.clearFilter()
                                            showSpaceDropdown = false
                                        }
                                    )

                                    // Available spaces
                                    availableSpaces.forEach { space ->
                                        DropdownMenuItem(
                                            text = { Text(space.name) },
                                            onClick = {
                                                spaceFilterViewModel.selectSpace(space.id)
                                                showSpaceDropdown = false
                                            }
                                        )
                                    }
                                }
                            }

                            // Clear filter button (T083 - only visible when filter active)
                            if (selectedSpaceId != null) {
                                TextButton(
                                    onClick = { spaceFilterViewModel.clearFilter() }
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Clear filter",
                                        modifier = Modifier.padding(end = 4.dp)
                                    )
                                    Text("Clear Filter")
                                }
                            }
                        }

                        // Auto-join error banner (T089 - Phase 8)
                        AnimatedVisibility(
                            visible = failedAutoJoin != null,
                            enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
                            exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut()
                        ) {
                            failedAutoJoin?.let { failedInfo ->
                                AutoJoinErrorBanner(
                                    roomName = failedInfo.roomName ?: "Unknown room",
                                    errorMessage = failedInfo.errorMessage,
                                    onRetryClick = { viewModel.retryAutoJoin(failedInfo.roomId) },
                                    onDismissClick = { viewModel.dismissAutoJoinError() },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }

                        // Room list with real-time updates
                        LazyColumn(
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(
                                items = rooms,
                                key = { room -> room.id }
                            ) { room ->
                                RoomListItem(
                                    room = room,
                                    onClick = { onRoomClick(room.id) } // T046 - Navigation
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Auto-join error banner (T089 - Phase 8)
 *
 * Displays error message when auto-join fails with retry and dismiss options.
 *
 * ## Features
 * - Material Design 3 styling
 * - Room name and error message display
 * - Retry button to trigger manual join
 * - Close button to dismiss banner
 * - AnimatedVisibility for smooth entrance/exit
 *
 * @param roomName Name of room that failed to join
 * @param errorMessage Error message describing failure
 * @param onRetryClick Callback when retry button clicked
 * @param onDismissClick Callback when dismiss button clicked
 * @param modifier Compose modifier
 */
@Composable
private fun AutoJoinErrorBanner(
    roomName: String,
    errorMessage: String,
    onRetryClick: () -> Unit,
    onDismissClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.padding(8.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
        ) {
            // Error message
            Column(
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = "Failed to join: $roomName",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            // Retry button
            Button(
                onClick = onRetryClick,
                modifier = Modifier.padding(end = 4.dp)
            ) {
                Text("Retry")
            }

            // Dismiss button
            IconButton(
                onClick = onDismissClick
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Dismiss",
                    tint = MaterialTheme.colorScheme.onErrorContainer
                )
            }
        }
    }
}
