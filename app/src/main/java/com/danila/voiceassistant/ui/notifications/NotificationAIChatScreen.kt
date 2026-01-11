// ui/notifications/NotificationAIChatScreen.kt
package com.danila.voiceassistant.ui.notifications

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.daylink.app.ui.notifications.components.AIChatInput
import com.daylink.app.ui.notifications.components.AIChatMessageBubble
import com.daylink.app.ui.viewmodels.NotificationAIChatViewModel
import kotlinx.coroutines.launch

/**
 * AI chat screen for adjusting notification settings via natural language
 *
 * **Feature**: 033 - Android Notifications System
 * **Phase**: 8 - User Story 6: Adjust Rules via AI Chat (T108)
 *
 * **Layout**:
 * - Top app bar with title and back button
 * - LazyColumn for message history (user + AI messages)
 * - AIChatInput at bottom (text field + send button)
 * - Auto-scroll to latest message when new message added
 * - Snackbar for error messages
 *
 * **Features**:
 * - Chat-style interface (like messaging apps)
 * - User messages: Right-aligned, blue background
 * - AI messages: Left-aligned, gray background
 * - System messages: Centered, italic
 * - Settings update indicators: Centered, green background with checkmark
 * - Loading indicator while processing command
 * - Auto-scroll to latest message
 * - IME padding for keyboard
 *
 * **Navigation**:
 * - Opened from NotificationListScreen via AI chat button in toolbar
 * - Back button returns to notification list
 *
 * @param workspaceId Current workspace UUID
 * @param onNavigateBack Callback to navigate back to notification list
 * @param viewModel ViewModel instance (injected by Hilt)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationAIChatScreen(
    workspaceId: String,
    onNavigateBack: () -> Unit = {},
    viewModel: NotificationAIChatViewModel = hiltViewModel()
) {
    // State
    val messages by viewModel.messages.collectAsState()
    val currentInput by viewModel.currentInput.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val errorMessage by viewModel.errorMessage.collectAsState()

    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    // Set workspace on init
    LaunchedEffect(workspaceId) {
        viewModel.setWorkspace(workspaceId)
    }

    // Show error snackbar
    LaunchedEffect(errorMessage) {
        errorMessage?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.clearError()
        }
    }

    // Auto-scroll to latest message
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "AI Settings Assistant",
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.Default.ArrowBack,
                            contentDescription = "Back to notifications"
                        )
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .imePadding() // Adjust for keyboard
        ) {
            // Message history
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                reverseLayout = false // Messages flow from top to bottom
            ) {
                items(
                    items = messages,
                    key = { it.id }
                ) { message ->
                    AIChatMessageBubble(
                        message = message,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Chat input at bottom
            AIChatInput(
                value = currentInput,
                onValueChange = { viewModel.updateInput(it) },
                onSend = { viewModel.sendCommand() },
                isLoading = isLoading,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
