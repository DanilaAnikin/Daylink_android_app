package com.daylink.app.ui.screens.voice

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import com.daylink.app.ui.screens.voice.components.AnimatedMicrophoneVisualizer
import com.daylink.app.ui.screens.voice.components.TranscriptEntry
import com.daylink.app.ui.screens.voice.components.TranscriptView

private const val TAG = "VoiceSessionScreen"

/**
 * VoiceSessionScreen - Main screen for voice assistant interaction
 *
 * Part of Feature 070: Voice Assistant Refactor
 *
 * Displays:
 * - Animated microphone visualizer with state-based colors and pulsing
 * - Current session state (connecting, listening, thinking, speaking)
 * - Scrollable transcript of conversation with auto-scroll
 * - Visual indicators for user/assistant speaking
 * - Close button with confirmation dialog for active sessions
 * - Error messages with retry option
 *
 * Features:
 * - AnimatedMicrophoneVisualizer: State-driven animations and colors (tap to start session)
 * - TranscriptView: Auto-scrolling conversation history
 * - Confirmation dialog: Prevents accidental session termination
 * - Error handling: User-friendly error display with retry
 * - Responsive layout: Adapts to different screen sizes
 * - RECORD_AUDIO permission handling:
 *   - Checks permission before starting session
 *   - Shows rationale dialog if permission was previously denied
 *   - Handles permanent denial gracefully (directs to app settings)
 *
 * State Flow:
 * - IDLE/STOPPED -> CONNECTING -> LISTENING <-> THINKING <-> SPEAKING
 * - Any state can transition to ERROR
 *
 * Permission Flow:
 * - User taps visualizer -> Check RECORD_AUDIO permission
 * - If granted -> Start session
 * - If denied (can ask again) -> Show rationale dialog -> Request permission
 * - If permanently denied -> Show settings dialog -> Open app settings
 *
 * @param onNavigateBack Callback when user navigates back
 * @param viewModel VoiceSessionViewModel (passed from Activity for direct lifecycle access)
 *
 * @since 2025-12-20
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceSessionScreen(
    onNavigateBack: () -> Unit,
    viewModel: VoiceSessionViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val sessionState by viewModel.sessionState.collectAsState()
    val transcript by viewModel.transcript.collectAsState()
    val isUserSpeaking by viewModel.isUserSpeaking.collectAsState()
    val isAssistantSpeaking by viewModel.isAssistantSpeaking.collectAsState()
    val errorMessage by viewModel.errorMessage.collectAsState()
    val reconnectionInfo by viewModel.reconnectionInfo.collectAsState()
    val requiresReauth by viewModel.requiresReauth.collectAsState()

    // Confirmation dialog state for closing active session
    var showCloseConfirmation by remember { mutableStateOf(false) }

    // Permission dialog states
    var showPermissionRationale by remember { mutableStateOf(false) }
    var showPermissionDenied by remember { mutableStateOf(false) }

    // Check if permission is currently granted
    val hasRecordAudioPermission = remember(context) {
        ContextCompat.checkSelfPermission(
            context, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    // Permission launcher for RECORD_AUDIO
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        Log.d(TAG, "Permission result received: granted=$isGranted")
        if (isGranted) {
            // Permission granted, start the session
            Log.d(TAG, "Permission granted, starting session")
            viewModel.startSession()
        } else {
            // Permission denied - check if we should show rationale
            val activity = context as? Activity
            if (activity != null && ActivityCompat.shouldShowRequestPermissionRationale(
                    activity, Manifest.permission.RECORD_AUDIO
                )) {
                // User denied but can still be asked again - show rationale
                Log.d(TAG, "Permission denied, showing rationale")
                showPermissionRationale = true
            } else {
                // Permission permanently denied - direct to settings
                Log.d(TAG, "Permission permanently denied, showing settings dialog")
                showPermissionDenied = true
            }
        }
    }

    // Note: Auto-start logic has been moved to VoiceRealtimeActivity.onResume()
    // for maximum reliability. The Activity directly calls viewModel.startSession()
    // when EXTRA_AUTO_START_SESSION flag is detected, bypassing Compose entirely.

    /**
     * Check microphone permission and start session if granted.
     * Shows appropriate dialogs if permission is denied.
     */
    fun checkPermissionAndStart() {
        when {
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED -> {
                // Permission already granted, start session
                viewModel.startSession()
            }
            else -> {
                // Need to request permission
                val activity = context as? Activity
                if (activity != null && ActivityCompat.shouldShowRequestPermissionRationale(
                        activity, Manifest.permission.RECORD_AUDIO
                    )) {
                    // Show rationale before requesting
                    showPermissionRationale = true
                } else {
                    // Request permission directly
                    permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
        }
    }

    // State-based colors for visual feedback
    val stateColor = remember(sessionState, isUserSpeaking, isAssistantSpeaking) {
        when {
            sessionState == VoiceSessionState.ERROR -> Color(0xFFEF5350) // Red
            isUserSpeaking -> Color(0xFF42A5F5) // Blue
            isAssistantSpeaking -> Color(0xFF66BB6A) // Green
            sessionState == VoiceSessionState.CONNECTING -> Color(0xFF90A4AE) // Blue-gray
            sessionState == VoiceSessionState.LISTENING -> Color(0xFF42A5F5) // Light Blue
            sessionState == VoiceSessionState.THINKING -> Color(0xFFFFCA28) // Yellow/Amber
            sessionState == VoiceSessionState.SPEAKING -> Color(0xFF66BB6A) // Green
            else -> Color(0xFFBDBDBD) // Gray (IDLE, STOPPED)
        }
    }

    // Parse transcript into entries for TranscriptView
    // For now, treat entire transcript as one entry
    // TODO: Parse transcript properly when backend integration is complete
    val transcriptEntries = remember(transcript) {
        if (transcript.isEmpty()) {
            emptyList()
        } else {
            // Simple parsing: split by double newlines
            transcript.split("\n\n")
                .filter { it.isNotBlank() }
                .mapIndexed { index, line ->
                    // Try to detect if this is user or assistant text
                    // This is a placeholder until backend sends proper role info
                    val role = if (line.contains("User:", ignoreCase = true) ||
                                   line.startsWith("[User]", ignoreCase = true)) {
                        "user"
                    } else {
                        "assistant"
                    }
                    // Use index-based ID to ensure uniqueness within the list
                    // This prevents duplicate key crashes in LazyColumn
                    TranscriptEntry(
                        text = line.trim(),
                        role = role,
                        id = "${role}_entry_$index"
                    )
                }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Voice Session") },
                navigationIcon = {
                    IconButton(onClick = {
                        // Show confirmation if session is active
                        if (sessionState.isActive()) {
                            showCloseConfirmation = true
                        } else {
                            onNavigateBack()
                        }
                    }) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close"
                        )
                    }
                }
            )
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Top Section: Animated Visualizer + Status
                Column(
                    modifier = Modifier.weight(0.4f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    // Animated microphone visualizer - clickable when idle/stopped/error
                    AnimatedMicrophoneVisualizer(
                        state = sessionState,
                        isUserSpeaking = isUserSpeaking,
                        isAssistantSpeaking = isAssistantSpeaking,
                        modifier = Modifier
                            .padding(bottom = 16.dp)
                            .clickable(
                                enabled = sessionState == VoiceSessionState.IDLE ||
                                        sessionState == VoiceSessionState.STOPPED ||
                                        sessionState == VoiceSessionState.ERROR
                            ) {
                                // Check permission before starting session
                                checkPermissionAndStart()
                            }
                    )

                    // State-specific progress indicators
                    StateProgressIndicator(
                        sessionState = sessionState,
                        reconnectionInfo = reconnectionInfo,
                        stateColor = stateColor
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    // Session state text with enhanced styling
                    Text(
                        text = getEnhancedStateText(sessionState, reconnectionInfo),
                        style = MaterialTheme.typography.headlineMedium,
                        textAlign = TextAlign.Center,
                        color = stateColor,
                        fontWeight = FontWeight.Medium
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    // Speaking status with icon
                    AnimatedVisibility(
                        visible = isUserSpeaking || isAssistantSpeaking,
                        enter = fadeIn() + slideInVertically(),
                        exit = fadeOut() + slideOutVertically()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            if (isAssistantSpeaking) {
                                Icon(
                                    imageVector = Icons.Default.VolumeUp,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                    tint = Color(0xFF66BB6A)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                            }
                            Text(
                                text = when {
                                    isUserSpeaking -> "You are speaking..."
                                    isAssistantSpeaking -> "Assistant is speaking..."
                                    else -> ""
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = when {
                                    isUserSpeaking -> Color(0xFF42A5F5)
                                    isAssistantSpeaking -> Color(0xFF66BB6A)
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }

                    // Reconnection status display
                    AnimatedVisibility(
                        visible = reconnectionInfo != null,
                        enter = fadeIn() + slideInVertically(),
                        exit = fadeOut() + slideOutVertically()
                    ) {
                        reconnectionInfo?.let { info ->
                            ReconnectionStatusCard(reconnectionInfo = info)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Bottom Section: Transcript
                TranscriptView(
                    entries = transcriptEntries,
                    modifier = Modifier
                        .weight(0.6f)
                        .fillMaxWidth()
                )

                // Error message overlay
                errorMessage?.let { error ->
                    Spacer(modifier = Modifier.height(16.dp))
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp)
                        ) {
                            Text(
                                text = "Error",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.error
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = error,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Button(
                                onClick = { viewModel.retrySession() },
                                modifier = Modifier.align(Alignment.End)
                            ) {
                                Text("Retry")
                            }
                        }
                    }
                }
            }
        }
    }

    // Confirmation dialog for closing active session
    if (showCloseConfirmation) {
        AlertDialog(
            onDismissRequest = { showCloseConfirmation = false },
            title = { Text("End Voice Session?") },
            text = { Text("Are you sure you want to end the current voice session?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showCloseConfirmation = false
                        viewModel.stopSession()
                        onNavigateBack()
                    }
                ) {
                    Text("End Session")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showCloseConfirmation = false }
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    // Permission rationale dialog - shown when user denied permission but can still be asked again
    if (showPermissionRationale) {
        AlertDialog(
            onDismissRequest = { showPermissionRationale = false },
            title = { Text("Microphone Permission Required") },
            text = {
                Text(
                    "Voice Assistant needs microphone access to hear your voice. " +
                    "Please grant permission to continue."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showPermissionRationale = false
                        permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                ) {
                    Text("Grant Permission")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showPermissionRationale = false }
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    // Permission permanently denied dialog - direct user to app settings
    if (showPermissionDenied) {
        AlertDialog(
            onDismissRequest = { showPermissionDenied = false },
            title = { Text("Permission Denied") },
            text = {
                Text(
                    "Microphone permission was permanently denied. " +
                    "Please enable it in app settings to use Voice Assistant."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showPermissionDenied = false
                        // Open app settings
                        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = Uri.fromParts("package", context.packageName, null)
                        }
                        context.startActivity(intent)
                    }
                ) {
                    Text("Open Settings")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showPermissionDenied = false }
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}

/**
 * StateProgressIndicator - Visual progress indicator based on session state
 *
 * Shows different indicators for each state:
 * - CONNECTING: Circular progress with indeterminate animation
 * - THINKING: Animated processing dots
 * - RECONNECTING: Progress bar with attempt count
 *
 * @param sessionState Current voice session state
 * @param reconnectionInfo Reconnection info if reconnecting
 * @param stateColor Color to use for the indicator
 */
@Composable
private fun StateProgressIndicator(
    sessionState: VoiceSessionState,
    reconnectionInfo: ReconnectionInfo?,
    stateColor: Color
) {
    Box(
        modifier = Modifier
            .height(32.dp)
            .padding(vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        when {
            // Reconnecting: Show progress with attempt info
            reconnectionInfo != null -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    LinearProgressIndicator(
                        progress = { reconnectionInfo.getProgress() },
                        modifier = Modifier.width(120.dp),
                        color = Color(0xFFFF9800),
                        trackColor = Color(0xFFFFE0B2)
                    )
                }
            }
            // Connecting: Show indeterminate circular progress
            sessionState == VoiceSessionState.CONNECTING -> {
                CircularProgressIndicator(
                    modifier = Modifier.size(24.dp),
                    color = stateColor,
                    strokeWidth = 2.dp
                )
            }
            // Thinking: Show animated processing dots
            sessionState == VoiceSessionState.THINKING -> {
                ThinkingDotsAnimation(color = stateColor)
            }
        }
    }
}

/**
 * ThinkingDotsAnimation - Animated dots to show processing state
 *
 * Three dots that animate in sequence to indicate the assistant is thinking.
 *
 * @param color Color for the dots
 */
@Composable
private fun ThinkingDotsAnimation(color: Color) {
    val infiniteTransition = rememberInfiniteTransition(label = "thinking_dots")

    val dot1Alpha by infiniteTransition.animateFloat(
        initialValue = 0.3f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(600, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dot1"
    )

    val dot2Alpha by infiniteTransition.animateFloat(
        initialValue = 0.3f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(600, easing = LinearEasing, delayMillis = 200),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dot2"
    )

    val dot3Alpha by infiniteTransition.animateFloat(
        initialValue = 0.3f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(600, easing = LinearEasing, delayMillis = 400),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dot3"
    )

    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        listOf(dot1Alpha, dot2Alpha, dot3Alpha).forEach { alpha ->
            Surface(
                modifier = Modifier.size(8.dp),
                shape = androidx.compose.foundation.shape.CircleShape,
                color = color.copy(alpha = alpha)
            ) {}
        }
    }
}

/**
 * ReconnectionStatusCard - Card showing reconnection status with progress
 *
 * Displays reconnection attempt count, progress bar, and message.
 *
 * @param reconnectionInfo Current reconnection info
 */
@Composable
private fun ReconnectionStatusCard(reconnectionInfo: ReconnectionInfo) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp),
        colors = CardDefaults.cardColors(
            containerColor = Color(0xFFFFF3E0) // Light orange background
        )
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = Color(0xFFFF9800)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = reconnectionInfo.getDisplayText(),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = Color(0xFFE65100)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { reconnectionInfo.getProgress() },
                modifier = Modifier.fillMaxWidth(),
                color = Color(0xFFFF9800),
                trackColor = Color(0xFFFFE0B2)
            )
            if (reconnectionInfo.message.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = reconnectionInfo.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF795548)
                )
            }
        }
    }
}

/**
 * Get enhanced state text based on session state and reconnection info
 *
 * Provides more detailed text for reconnection scenarios.
 *
 * @param sessionState Current voice session state
 * @param reconnectionInfo Optional reconnection info
 * @return Enhanced display text for the state
 */
private fun getEnhancedStateText(
    sessionState: VoiceSessionState,
    reconnectionInfo: ReconnectionInfo?
): String {
    return when {
        reconnectionInfo != null -> "Reconnecting..."
        else -> sessionState.toDisplayText()
    }
}
