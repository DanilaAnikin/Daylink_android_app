package com.daylink.app.ui.wizard

import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.daylink.app.ui.wizard.screens.BackgroundModeScreen
import com.daylink.app.ui.wizard.screens.NotificationSetupScreen
import com.daylink.app.ui.wizard.screens.SummaryScreen
import com.daylink.app.ui.wizard.screens.WelcomeScreen
import kotlinx.coroutines.flow.collectLatest

/**
 * Main Setup Wizard coordinator screen.
 *
 * Manages navigation between all 4 wizard screens:
 * 1. Welcome
 * 2. Notification Capture (NotificationSetupScreen)
 * 3. Background Mode (TTS only)
 * 4. Summary (simplified, with Complete Setup button)
 *
 * Architecture:
 * - Uses HiltViewModel for dependency injection
 * - StateFlow for reactive UI updates
 * - SharedFlow for one-time events (navigation, permissions)
 * - Conditional navigation based on user choices
 *
 * Integration:
 * - Called from SetupWizardActivity
 * - Communicates completion via onSetupComplete callback
 * - Permission requests handled via rememberLauncherForActivityResult
 * - Permission monitoring via lifecycle observers
 *
 * Reference: SETUP_WIZARD.md, IMPLEMENT_WIZARD.md
 * Related: SetupWizardViewModel, SetupWizardState, SetupWizardEvent
 *
 * @param onSetupComplete Callback invoked when setup is complete
 * @param viewModel ViewModel managing wizard state (injected via Hilt)
 */
@OptIn(ExperimentalAnimationApi::class)
@Composable
fun SetupWizardScreen(
    onSetupComplete: () -> Unit,
    viewModel: SetupWizardViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsState()

    // Permission dialogs
    var showNotificationListenerRationale by remember { mutableStateOf(false) }
    var showPostNotificationRationale by remember { mutableStateOf(false) }
    var showMicrophoneRationale by remember { mutableStateOf(false) }
    var showBatteryOptimizationRationale by remember { mutableStateOf(false) }

    // Permission launchers
    val requestPostNotification = rememberPostNotificationPermissionLauncher { granted ->
        viewModel.onPostNotificationPermissionResult(granted)
    }

    val requestMicrophonePermission = rememberMicrophonePermissionLauncher { granted ->
        viewModel.onMicrophonePermissionResult(granted)
    }

    // Monitor notification listener permission
    NotificationListenerPermissionMonitor { granted ->
        viewModel.onNotificationListenerPermissionResult(granted)
    }

    // Monitor battery optimization
    BatteryOptimizationMonitor { disabled ->
        viewModel.onBatteryOptimizationResult(disabled)
    }

    // Auto-show notification listener rationale after POST_NOTIFICATIONS is granted
    LaunchedEffect(state.hasPostNotificationPermission) {
        if (state.hasPostNotificationPermission && !state.hasNotificationListenerPermission) {
            showNotificationListenerRationale = true
        }
    }

    // Auto-show battery optimization rationale after microphone permission is granted
    LaunchedEffect(state.hasMicrophonePermission) {
        if (state.hasMicrophonePermission && !state.hasBatteryOptimizationDisabled) {
            showBatteryOptimizationRationale = true
        }
    }

    // Handle events
    LaunchedEffect(Unit) {
        viewModel.events.collectLatest { event ->
            when (event) {
                is SetupWizardEvent.NavigateToMain -> {
                    onSetupComplete()
                }
                is SetupWizardEvent.NavigateBack -> {
                    viewModel.previousScreen()
                }
                is SetupWizardEvent.NavigateToScreen -> {
                    viewModel.goToScreen(event.screen)
                }
                is SetupWizardEvent.ShowError -> {
                    // Could show a snackbar here
                }
                is SetupWizardEvent.RequestNotificationListenerPermission -> {
                    showNotificationListenerRationale = true
                }
                is SetupWizardEvent.RequestPostNotificationPermission -> {
                    showPostNotificationRationale = true
                }
                is SetupWizardEvent.RequestMicrophonePermission -> {
                    showMicrophoneRationale = true
                }
                is SetupWizardEvent.RequestBatteryOptimization -> {
                    showBatteryOptimizationRationale = true
                }
                is SetupWizardEvent.RequestNotificationPermissions -> {
                    // Check if POST_NOTIFICATIONS is needed first (Android 13+)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !state.hasPostNotificationPermission) {
                        showPostNotificationRationale = true
                    } else {
                        showNotificationListenerRationale = true
                    }
                }
                is SetupWizardEvent.OpenUrl -> {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(event.url))
                    context.startActivity(intent)
                }
            }
        }
    }

    // Permission rationale dialogs
    if (showNotificationListenerRationale) {
        PermissionRationaleDialog(
            type = PermissionRationaleType.NOTIFICATION_LISTENER,
            onConfirm = {
                showNotificationListenerRationale = false
                PermissionUtils.openNotificationListenerSettings(context)
            },
            onDismiss = {
                showNotificationListenerRationale = false
            }
        )
    }

    if (showPostNotificationRationale) {
        PermissionRationaleDialog(
            type = PermissionRationaleType.POST_NOTIFICATIONS,
            onConfirm = {
                showPostNotificationRationale = false
                requestPostNotification()
            },
            onDismiss = {
                showPostNotificationRationale = false
            }
        )
    }

    if (showMicrophoneRationale) {
        PermissionRationaleDialog(
            type = PermissionRationaleType.MICROPHONE,
            onConfirm = {
                showMicrophoneRationale = false
                requestMicrophonePermission()
            },
            onDismiss = {
                showMicrophoneRationale = false
            }
        )
    }

    if (showBatteryOptimizationRationale) {
        PermissionRationaleDialog(
            type = PermissionRationaleType.BATTERY_OPTIMIZATION,
            onConfirm = {
                showBatteryOptimizationRationale = false
                PermissionUtils.openBatteryOptimizationSettings(context)
            },
            onDismiss = { showBatteryOptimizationRationale = false }
        )
    }

    Column(
        modifier = Modifier.fillMaxSize()
    ) {
        // Progress indicator (except for welcome and summary screens)
        if (state.currentScreen > 1 && state.currentScreen < 4) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 16.dp)
            ) {
                LinearProgressIndicator(
                    progress = { state.progress },
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
                Text(
                    text = "Step ${state.currentScreen} of ${state.totalScreens}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                )
            }
        }

        // Screen content with animations
        Box(
            modifier = Modifier.fillMaxSize()
        ) {
            AnimatedContent(
                targetState = state.currentScreen,
                transitionSpec = {
                    if (targetState > initialState) {
                        // Moving forward
                        (slideInHorizontally { it } + fadeIn()).togetherWith(
                            slideOutHorizontally { -it } + fadeOut()
                        )
                    } else {
                        // Moving backward
                        (slideInHorizontally { -it } + fadeIn()).togetherWith(
                            slideOutHorizontally { it } + fadeOut()
                        )
                    }
                },
                label = "wizard_screen_transition"
            ) { screen ->
                when (screen) {
                    1 -> WelcomeScreen(
                        onGetStarted = { viewModel.nextScreen() }
                    )

                    2 -> NotificationSetupScreen(
                        notificationCaptureEnabled = state.notificationCaptureEnabled,
                        cloudSyncEnabled = state.cloudSyncEnabled,
                        hasNotificationListenerPermission = state.hasNotificationListenerPermission,
                        hasPostNotificationPermission = state.hasPostNotificationPermission,
                        onNotificationCaptureChanged = { viewModel.setNotificationCaptureEnabled(it) },
                        onCloudSyncChanged = { viewModel.setCloudSyncEnabled(it) },
                        onRequestNotificationPermissions = { viewModel.requestNotificationPermissions() },
                        onPrivacyPolicyClick = { viewModel.openPrivacyPolicy() },
                        onContinue = { viewModel.nextScreen() }
                    )

                    3 -> BackgroundModeScreen(
                        ttsEnabled = state.ttsEnabled,
                        hasMicrophonePermission = state.hasMicrophonePermission,
                        hasBatteryOptimizationDisabled = state.hasBatteryOptimizationDisabled,
                        onTtsEnabledChanged = { viewModel.setTtsEnabled(it) },
                        onRequestMicrophonePermission = { viewModel.requestMicrophonePermission() },
                        onContinue = { viewModel.nextScreen() }
                    )

                    4 -> SummaryScreen(
                        notificationCaptureEnabled = state.notificationCaptureEnabled,
                        cloudSyncEnabled = state.cloudSyncEnabled,
                        ttsEnabled = state.ttsEnabled,
                        hasNotificationListenerPermission = state.hasNotificationListenerPermission,
                        hasPostNotificationPermission = state.hasPostNotificationPermission,
                        onCompleteSetup = { viewModel.completeSetup() }
                    )
                }
            }
        }
    }
}
