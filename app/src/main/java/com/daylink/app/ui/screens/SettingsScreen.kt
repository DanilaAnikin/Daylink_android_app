package com.daylink.app.ui.screens

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.filled.ArrowForwardIos
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.FontDownload
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.daylink.app.MainActivity
import com.daylink.app.MainViewModel
import com.daylink.app.settings.AppSettings
import com.daylink.app.DaylinkApplication
import com.daylink.app.ui.auth.AuthWebViewActivity
import com.daylink.app.ui.components.LogoutConfirmationDialog
import com.daylink.app.auth.oidc.OidcAuthManager
import com.daylink.app.repository.AuthRepository
import com.daylink.app.service.TokenExpirationMonitor
import com.daylink.app.data.auth.SecureTokenStorage
import androidx.compose.runtime.LaunchedEffect
import kotlin.math.roundToInt
import com.daylink.app.ui.components.common.DaylinkCard
import kotlinx.coroutines.launch
import com.daylink.app.ui.components.modules.ModulesSettingsSection
import com.daylink.app.ui.viewmodels.ModulesViewModel
import androidx.hilt.navigation.compose.hiltViewModel
import com.daylink.app.data.AppDatabase
import com.daylink.app.data.config.ServerConfigDataSource
import com.daylink.app.data.config.WorkspaceManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import com.daylink.app.service.BackgroundTtsService
import com.daylink.app.util.LogoutHelper
import android.os.Build
import com.daylink.app.ui.wizard.PermissionUtils
import com.daylink.app.ui.wizard.PermissionRationaleDialog
import com.daylink.app.ui.wizard.PermissionRationaleType
import com.daylink.app.ui.wizard.rememberPostNotificationPermissionLauncher
import com.daylink.app.ui.wizard.NotificationListenerPermissionMonitor
import com.daylink.app.ui.wizard.rememberMicrophonePermissionLauncher
import com.daylink.app.ui.wizard.BatteryOptimizationMonitor

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    navController: NavController,
    mainViewModel: MainViewModel,
    modulesViewModel: ModulesViewModel, // Shared instance from DaylinkApp
    ttsEnabled: Boolean,
    onTtsEnabledChange: (Boolean) -> Unit,
    onColorThemeChange: (Int) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val authRepository = remember { AuthRepository(context) }
    val tokenStorage = remember { SecureTokenStorage(context) }
    val tokenMonitor = remember { TokenExpirationMonitor(tokenStorage) }

    // Authentication state
    var currentUser by remember { mutableStateOf<com.daylink.app.network.models.User?>(null) }
    var showLogoutDialog by remember { mutableStateOf(false) }
    var showChangeUsernameDialog by remember { mutableStateOf(false) }
    var isLoggingOut by remember { mutableStateOf(false) }
    var authError by remember { mutableStateOf<String?>(null) }

    // Fetch current user on screen load
    LaunchedEffect(Unit) {
        scope.launch {
            val result = authRepository.getCurrentUser()
            if (result.isSuccess) {
                currentUser = result.getOrNull()
            }
        }
    }

    var voiceSpeed by remember { mutableFloatStateOf(AppSettings.getVoiceSpeed(context)) }
    var voiceProfile by remember { mutableStateOf(AppSettings.getVoiceProfile(context)) }
    var showVoiceProfileDialog by remember { mutableStateOf(false) }
    var themeMode by remember { mutableStateOf(AppSettings.getThemeMode(context)) }
    var showThemeDialog by remember { mutableStateOf(false) }
    var fontSize by remember { mutableFloatStateOf(AppSettings.getFontSize(context)) }
    var selectedColor by remember { mutableIntStateOf(AppSettings.getMainColor(context)) }
    var activationMethod by remember { mutableStateOf(AppSettings.getActivationMethod(context)) }
    var customWakeWord by remember { mutableStateOf(AppSettings.getCustomWakeWord(context)) }
    var showWakeWordDialog by remember { mutableStateOf(false) }
    var serverUrl by remember { mutableStateOf(AppSettings.getServerUrl(context)) }
    var showServerUrlDialog by remember { mutableStateOf(false) }
    var listenResponsePlayback by remember { mutableStateOf(AppSettings.getListenResponsePlayback(context)) }
    var listenTimeoutMs by remember { mutableIntStateOf(AppSettings.getListenTimeoutMs(context)) }
    var playStartListeningSound by remember { mutableStateOf(AppSettings.getPlayStartListeningSound(context)) }
    var playStopListeningSound by remember { mutableStateOf(AppSettings.getPlayStopListeningSound(context)) }
    var startListeningSound by remember { mutableStateOf(AppSettings.getStartListeningSound(context)) }
    var stopListeningSound by remember { mutableStateOf(AppSettings.getStopListeningSound(context)) }
    var showStartSoundDialog by remember { mutableStateOf(false) }
    var showStopSoundDialog by remember { mutableStateOf(false) }
    var mediaButtonWakeLockTimeout by remember { mutableIntStateOf(AppSettings.getMediaButtonWakeLockTimeoutSeconds(context)) }
    var ttsWakeLockTimeout by remember { mutableIntStateOf(AppSettings.getTtsWakeLockTimeoutSeconds(context)) }
    var longPressThreshold by remember { mutableIntStateOf(AppSettings.getLongPressThresholdMs(context)) }
    var silentModePhone by remember { mutableStateOf(AppSettings.getSilentModePhone(context)) }
    var silentModeHeadphones by remember { mutableStateOf(AppSettings.getSilentModeHeadphones(context)) }

    // Permission dialog states
    var showNotificationPermissionDialog by remember { mutableStateOf(false) }
    var showMicrophonePermissionDialog by remember { mutableStateOf(false) }
    var pendingToggleAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var pendingTtsToggleAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    // Permission launchers
    val requestPostNotifications = rememberPostNotificationPermissionLauncher { granted ->
        if (granted) {
            if (!PermissionUtils.isNotificationListenerEnabled(context)) {
                PermissionUtils.openNotificationListenerSettings(context)
            } else {
                pendingToggleAction?.invoke()
                pendingToggleAction = null
            }
        } else {
            pendingToggleAction = null
        }
    }

    // Microphone permission launcher for TTS toggle
    val requestMicrophonePermission = rememberMicrophonePermissionLauncher { granted ->
        if (granted) {
            // Microphone granted, now check battery optimization
            if (!PermissionUtils.isBatteryOptimizationDisabled(context)) {
                PermissionUtils.openBatteryOptimizationSettings(context)
            } else {
                pendingTtsToggleAction?.invoke()
                pendingTtsToggleAction = null
            }
        } else {
            pendingTtsToggleAction = null
        }
    }

    // Monitor notification listener permission changes
    NotificationListenerPermissionMonitor { granted ->
        if (granted && pendingToggleAction != null) {
            pendingToggleAction?.invoke()
            pendingToggleAction = null
        }
    }

    // Monitor battery optimization permission changes for TTS toggle
    BatteryOptimizationMonitor { exempted ->
        if (exempted && pendingTtsToggleAction != null) {
            pendingTtsToggleAction?.invoke()
            pendingTtsToggleAction = null
        }
    }

    // Collect silent mode from MainViewModel
    val silentMode by mainViewModel.silentMode.collectAsState()

    // Animation state
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        visible = true
    }
    
    val colorOptions = remember { AppSettings.getColorOptions() }
    val soundOptions = remember { listOf("Default", "Beep", "Chime", "Ding", "Pop", "Tone") }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .padding(16.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            // Authentication Section
            if (currentUser != null) {
                SettingsSection(title = "Account") {
                    // User Info
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            Icons.Default.AccountCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = currentUser!!.getDisplayName(),
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = currentUser!!.email,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (!currentUser!!.username.isNullOrBlank()) {
                                Text(
                                    text = "@${currentUser!!.username}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }

                    // Change Username
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showChangeUsernameDialog = true }
                    ) {
                        Icon(
                            Icons.Default.Edit,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Change Username",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                text = "Update your display name",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            Icons.Default.ChevronRight,
                            contentDescription = "Change",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }

                    // Sign Out (T055 - Phase 6, User Story 4)
                    // Triggers OIDC logout with server-side token revocation
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showLogoutDialog = true }
                    ) {
                        Icon(
                            Icons.Default.ExitToApp,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = "Sign Out",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Show auth error if any
                    if (authError != null) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = authError!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            // Sound Settings Section (moved from Voice tab)
            SettingsSection(title = "Sound") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        if (silentMode) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                        contentDescription = null,
                        tint = if (silentMode) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Silent Mode",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = if (silentMode) "All sounds muted" else "Sounds enabled",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = silentMode,
                        onCheckedChange = {
                            val isNowSilent = mainViewModel.toggleSilentMode()
                            if (isNowSilent) {
                                // Stop TTS service when muting
                                val stopIntent = Intent(context, BackgroundTtsService::class.java)
                                context.stopService(stopIntent)
                            }
                        }
                    )
                }
            }

            // Features Section
            SettingsSection(title = "Features") {
                // Notification Capture Toggle
                var notificationCaptureEnabled by remember {
                    mutableStateOf(AppSettings.isNotificationCaptureEnabled(context))
                }
                var notificationBackendSyncEnabled by remember {
                    mutableStateOf(AppSettings.isNotificationBackendSyncEnabled(context))
                }
                var ttsNotificationsEnabled by remember {
                    mutableStateOf(AppSettings.isTtsNotificationsEnabled(context))
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        Icons.Default.Notifications,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Notification Capture",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "Save and search your notification history",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = notificationCaptureEnabled,
                        onCheckedChange = { enabled ->
                            if (enabled) {
                                val hasListener = PermissionUtils.isNotificationListenerEnabled(context)
                                val hasPostNotif = PermissionUtils.isPostNotificationsGranted(context)
                                if (!hasListener || !hasPostNotif) {
                                    pendingToggleAction = {
                                        notificationCaptureEnabled = true
                                        AppSettings.setNotificationCaptureEnabled(context, true)
                                    }
                                    showNotificationPermissionDialog = true
                                } else {
                                    notificationCaptureEnabled = true
                                    AppSettings.setNotificationCaptureEnabled(context, true)
                                }
                            } else {
                                notificationCaptureEnabled = false
                                AppSettings.setNotificationCaptureEnabled(context, false)
                                if (notificationBackendSyncEnabled) {
                                    notificationBackendSyncEnabled = false
                                    AppSettings.setNotificationBackendSyncEnabled(context, false)
                                }
                            }
                        }
                    )
                }

                // Cloud Sync Toggle (dependent on Notification Capture)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        Icons.Default.CloudUpload,
                        contentDescription = null,
                        tint = if (notificationCaptureEnabled)
                            MaterialTheme.colorScheme.primary
                        else
                            MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Cloud Sync",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = if (notificationCaptureEnabled)
                                MaterialTheme.colorScheme.onSurface
                            else
                                MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Back up notifications to the cloud",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = notificationBackendSyncEnabled,
                        enabled = notificationCaptureEnabled,
                        onCheckedChange = { enabled ->
                            if (enabled) {
                                val hasListener = PermissionUtils.isNotificationListenerEnabled(context)
                                val hasPostNotif = PermissionUtils.isPostNotificationsGranted(context)
                                if (!hasListener || !hasPostNotif) {
                                    pendingToggleAction = {
                                        notificationBackendSyncEnabled = true
                                        AppSettings.setNotificationBackendSyncEnabled(context, true)
                                    }
                                    showNotificationPermissionDialog = true
                                } else {
                                    notificationBackendSyncEnabled = true
                                    AppSettings.setNotificationBackendSyncEnabled(context, true)
                                }
                            } else {
                                notificationBackendSyncEnabled = false
                                AppSettings.setNotificationBackendSyncEnabled(context, false)
                            }
                        }
                    )
                }

                // Read Aloud Toggle
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        Icons.Default.RecordVoiceOver,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Read Notifications Aloud",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "Use TTS for captured notifications",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = ttsNotificationsEnabled,
                        onCheckedChange = { enabled ->
                            if (enabled) {
                                val hasListener = PermissionUtils.isNotificationListenerEnabled(context)
                                val hasPostNotif = PermissionUtils.isPostNotificationsGranted(context)
                                if (!hasListener || !hasPostNotif) {
                                    pendingToggleAction = {
                                        ttsNotificationsEnabled = true
                                        AppSettings.setTtsNotificationsEnabled(context, true)
                                    }
                                    showNotificationPermissionDialog = true
                                } else {
                                    ttsNotificationsEnabled = true
                                    AppSettings.setTtsNotificationsEnabled(context, true)
                                }
                            } else {
                                ttsNotificationsEnabled = false
                                AppSettings.setTtsNotificationsEnabled(context, false)
                            }
                        }
                    )
                }
            }

            // Modules Section
            SettingsSection(title = "Applications") {
                ModulesSettingsSection(
                    uiState = modulesViewModel.uiState.collectAsState().value,
                    onToggleVisibility = { identifier ->
                        modulesViewModel.toggleModuleVisibility(identifier)
                    },
                    onRefresh = { modulesViewModel.loadModules(forceRefresh = true) },
                    isModuleVisible = { identifier ->
                        modulesViewModel.isModuleVisible(identifier)
                    }
                )
            }

            // Theme Mode Section
            SettingsSection(title = "Theme Mode") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showThemeDialog = true }
                ) {
                    Icon(
                        Icons.Default.DarkMode,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Theme Mode",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = themeMode.displayName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        Icons.Default.ArrowForwardIos,
                        contentDescription = "Change",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            
            // Font Size Section
            SettingsSection(title = "Font Size") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        Icons.Default.FontDownload,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Font Size (${(fontSize * 100).roundToInt()}%)",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Slider(
                            value = fontSize,
                            onValueChange = { newSize ->
                                fontSize = newSize
                                AppSettings.setFontSize(context, newSize)
                            },
                            valueRange = 0.8f..1.4f,
                            steps = 11,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
            
            // Voice Settings Section - Compact
            SettingsSection(title = "Voice Settings") {
                // Silent Mode Phone
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        Icons.Default.PhoneAndroid,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = "Silent Mode - Phone Speaker",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = silentModePhone,
                        onCheckedChange = { enabled ->
                            silentModePhone = enabled
                            AppSettings.setSilentModePhone(context, enabled)
                        }
                    )
                }
                
                // Silent Mode Headphones
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        Icons.Default.Headphones,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = "Silent Mode - Headphones",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = silentModeHeadphones,
                        onCheckedChange = { enabled ->
                            silentModeHeadphones = enabled
                            AppSettings.setSilentModeHeadphones(context, enabled)
                        }
                    )
                }
                
                // TTS Enable/Disable
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        Icons.Default.RecordVoiceOver,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = "Enable Text-to-Speech",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = ttsEnabled,
                        onCheckedChange = { enabled ->
                            if (enabled) {
                                // Check microphone permission first
                                val hasMicrophone = PermissionUtils.isMicrophonePermissionGranted(context)
                                val hasBatteryOptimization = PermissionUtils.isBatteryOptimizationDisabled(context)

                                if (!hasMicrophone) {
                                    // Need microphone permission - show rationale dialog
                                    pendingTtsToggleAction = {
                                        onTtsEnabledChange(true)
                                    }
                                    showMicrophonePermissionDialog = true
                                } else if (!hasBatteryOptimization) {
                                    // Have microphone, need battery optimization
                                    pendingTtsToggleAction = {
                                        onTtsEnabledChange(true)
                                    }
                                    PermissionUtils.openBatteryOptimizationSettings(context)
                                } else {
                                    // All permissions granted, enable TTS
                                    onTtsEnabledChange(true)
                                }
                            } else {
                                // Disabling TTS doesn't need permissions
                                onTtsEnabledChange(false)
                            }
                        }
                    )
                }
                
                // Voice Speed - Compact
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        Icons.Default.Speed,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Voice Speed (${(voiceSpeed * 100).roundToInt()}%)",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Slider(
                            value = voiceSpeed,
                            onValueChange = { newSpeed ->
                                voiceSpeed = newSpeed
                                AppSettings.setVoiceSpeed(context, newSpeed)
                            },
                            valueRange = 0.5f..2.0f,
                            steps = 14,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                
                // Voice Profile - Compact
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showVoiceProfileDialog = true }
                ) {
                    Icon(
                        Icons.Default.RecordVoiceOver,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Voice Profile",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = voiceProfile.displayName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        Icons.Default.ArrowForwardIos,
                        contentDescription = "Change",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
                
                // TTS Engine Info
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        Icons.Default.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "TTS Engine",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = "Neural TTS will be used if available",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            
            // Activation Settings Section
            SettingsSection(title = "Activation Method") {
                Column(
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Hearing,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(Modifier.width(16.dp))
                        Text(
                            "How to activate assistant",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    
                    // Wake Word Option
                    DaylinkCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { 
                                activationMethod = AppSettings.ActivationMethod.WAKE_WORD
                                AppSettings.setActivationMethod(context, AppSettings.ActivationMethod.WAKE_WORD)
                            },
                        colors = CardDefaults.outlinedCardColors(
                            containerColor = if (activationMethod == AppSettings.ActivationMethod.WAKE_WORD) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.2f)
                            } else {
                                MaterialTheme.colorScheme.surface
                            }
                        ),
                        border = CardDefaults.outlinedCardBorder().copy(
                            width = if (activationMethod == AppSettings.ActivationMethod.WAKE_WORD) 2.dp else 1.dp
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = activationMethod == AppSettings.ActivationMethod.WAKE_WORD,
                                onClick = { 
                                    activationMethod = AppSettings.ActivationMethod.WAKE_WORD
                                    AppSettings.setActivationMethod(context, AppSettings.ActivationMethod.WAKE_WORD)
                                }
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Wake Word",
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    "Say \"$customWakeWord\" to activate",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    
                    // Media Button Option
                    DaylinkCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { 
                                activationMethod = AppSettings.ActivationMethod.MEDIA_BUTTON
                                AppSettings.setActivationMethod(context, AppSettings.ActivationMethod.MEDIA_BUTTON)
                            },
                        colors = CardDefaults.outlinedCardColors(
                            containerColor = if (activationMethod == AppSettings.ActivationMethod.MEDIA_BUTTON) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.2f)
                            } else {
                                MaterialTheme.colorScheme.surface
                            }
                        ),
                        border = CardDefaults.outlinedCardBorder().copy(
                            width = if (activationMethod == AppSettings.ActivationMethod.MEDIA_BUTTON) 2.dp else 1.dp
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = activationMethod == AppSettings.ActivationMethod.MEDIA_BUTTON,
                                onClick = { 
                                    activationMethod = AppSettings.ActivationMethod.MEDIA_BUTTON
                                    AppSettings.setActivationMethod(context, AppSettings.ActivationMethod.MEDIA_BUTTON)
                                }
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Media Button",
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    "Press Bluetooth headset button to activate",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                
                if (activationMethod == AppSettings.ActivationMethod.WAKE_WORD) {
                    DaylinkCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showWakeWordDialog = true },
                        colors = CardDefaults.outlinedCardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.1f)
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.Edit,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Custom Wake Word",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    "\"$customWakeWord\"",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Icon(
                                Icons.Default.ChevronRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Media Button Settings Section
            if (activationMethod == AppSettings.ActivationMethod.MEDIA_BUTTON) {
                SettingsSection(title = "Media Button Features") {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        // Listen Response Playback Toggle
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                Icons.Default.PlayArrow,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = "Listen response playback",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(
                                checked = listenResponsePlayback,
                                onCheckedChange = { enabled ->
                                    listenResponsePlayback = enabled
                                    AppSettings.setListenResponsePlayback(context, enabled)
                                }
                            )
                        }
                        
                        // Listen Time Slider (only shown when toggle is enabled)
                        if (listenResponsePlayback) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(
                                    Icons.Default.Timer,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Listen time (${listenTimeoutMs}ms)",
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    Slider(
                                        value = listenTimeoutMs.toFloat(),
                                        onValueChange = { newTimeout ->
                                            // Round to nearest 500ms increment
                                            val roundedTimeout = ((newTimeout / 500f).roundToInt() * 500).coerceIn(500, 10000)
                                            listenTimeoutMs = roundedTimeout
                                            AppSettings.setListenTimeoutMs(context, roundedTimeout)
                                        },
                                        valueRange = 500f..10000f,
                                        steps = 18, // 500ms steps from 500-10000 = 19 values, so 18 steps
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Text(
                                        text = "500ms - 10s",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        
                        // Long Press Threshold Setting
                        Column {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(
                                    Icons.Default.TouchApp,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "Long Press Threshold",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        "${longPressThreshold}ms",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            
                            Column(
                                modifier = Modifier.padding(start = 32.dp, top = 8.dp)
                            ) {
                                Slider(
                                    value = longPressThreshold.toFloat(),
                                    onValueChange = { newThreshold ->
                                        // Round to nearest 100ms increment
                                        val roundedThreshold = ((newThreshold / 100f).roundToInt() * 100).coerceIn(300, 2000)
                                        longPressThreshold = roundedThreshold
                                        AppSettings.setLongPressThresholdMs(context, roundedThreshold)
                                    },
                                    valueRange = 300f..2000f,
                                    steps = 16, // 100ms steps from 300-2000ms
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Text(
                                    text = "300ms - 2s",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        
                        // Start Listening Sound Toggle
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                Icons.Default.VolumeUp,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = "Play start listening sound",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(
                                checked = playStartListeningSound,
                                onCheckedChange = { enabled ->
                                    playStartListeningSound = enabled
                                    AppSettings.setPlayStartListeningSound(context, enabled)
                                }
                            )
                        }
                        
                        // Start Sound Selection (only shown when toggle is enabled)
                        if (playStartListeningSound) {
                            DaylinkCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showStartSoundDialog = true },
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.1f)
                                ),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Default.MusicNote,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            "Start listening sound",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Text(
                                            startListeningSound,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Icon(
                                        Icons.Default.ChevronRight,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        
                        // Stop Listening Sound Toggle
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                Icons.Default.VolumeDown,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = "Play stop listening sound",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(
                                checked = playStopListeningSound,
                                onCheckedChange = { enabled ->
                                    playStopListeningSound = enabled
                                    AppSettings.setPlayStopListeningSound(context, enabled)
                                }
                            )
                        }
                        
                        // Stop Sound Selection (only shown when toggle is enabled)
                        if (playStopListeningSound) {
                            DaylinkCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showStopSoundDialog = true },
                                colors = CardDefaults.outlinedCardColors(
                                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.1f)
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Default.MusicNote,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            "Stop listening sound",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Text(
                                            stopListeningSound,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Icon(
                                        Icons.Default.ChevronRight,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                    
                    // Media Button Wake Lock Timeout
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            Icons.Default.LockClock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Media Button Wake Lock (${mediaButtonWakeLockTimeout}s)",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Slider(
                                value = mediaButtonWakeLockTimeout.toFloat(),
                                onValueChange = { newTimeout ->
                                    // Round to nearest 5-second increment
                                    val roundedTimeout = ((newTimeout / 5f).roundToInt() * 5).coerceIn(10, 300)
                                    mediaButtonWakeLockTimeout = roundedTimeout
                                    AppSettings.setMediaButtonWakeLockTimeoutSeconds(context, roundedTimeout)
                                },
                                valueRange = 10f..300f,
                                steps = 58, // 10-300 in 5s steps = 58 steps
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                text = "10s - 5min (how long to keep phone awake during voice recognition)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    
                    // TTS Wake Lock Timeout
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            Icons.Default.AccessTime,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "TTS Wake Lock (${ttsWakeLockTimeout}s)",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Slider(
                                value = ttsWakeLockTimeout.toFloat(),
                                onValueChange = { newTimeout ->
                                    // Round to nearest 5-second increment
                                    val roundedTimeout = ((newTimeout / 5f).roundToInt() * 5).coerceIn(5, 120)
                                    ttsWakeLockTimeout = roundedTimeout
                                    AppSettings.setTtsWakeLockTimeoutSeconds(context, roundedTimeout)
                                },
                                valueRange = 5f..120f,
                                steps = 22, // 5-120 in 5s steps = 23 values, so 22 steps
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                text = "5s - 2min (how long to keep phone awake during speech)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Appearance Settings Section
            SettingsSection(title = "Appearance") {
                Column(
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Palette,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(Modifier.width(16.dp))
                        Text(
                            "Main Color Theme",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(horizontal = 4.dp)
                    ) {
                        items(colorOptions) { (name, colorValue) ->
                            val color = Color(colorValue)
                            val isSelected = selectedColor == colorValue
                            
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(CircleShape)
                                        .background(color)
                                        .border(
                                            width = if (isSelected) 3.dp else 1.dp,
                                            color = if (isSelected) MaterialTheme.colorScheme.outline else Color.Transparent,
                                            shape = CircleShape
                                        )
                                        .clickable {
                                            selectedColor = colorValue
                                            AppSettings.setMainColor(context, colorValue)
                                            onColorThemeChange(colorValue) // Apply immediately
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isSelected) {
                                        Icon(
                                            Icons.Default.Check,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                }
                                
                                Text(
                                    name,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
            
            // Server Settings Section (T026)
            SettingsSection(title = "Server Configuration") {
                DaylinkCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            // Navigate to ServerConfigScreen (T026)
                            navController.navigate("server_config")
                        },
                    colors = CardDefaults.outlinedCardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.1f)
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Settings,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Server Configuration",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                "Configure backend and frontend URLs",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            Icons.Default.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Wake Word Dialog
        if (showWakeWordDialog) {
        var tempWakeWord by remember { mutableStateOf(customWakeWord) }
        
        AlertDialog(
            onDismissRequest = { showWakeWordDialog = false },
            title = { Text("Set Wake Word") },
            text = {
                Column {
                    Text(
                        "Choose a phrase to activate your assistant:",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(16.dp))
                    OutlinedTextField(
                        value = tempWakeWord,
                        onValueChange = { tempWakeWord = it },
                        label = { Text("Wake word") },
                        placeholder = { Text("e.g., hey assistant") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        customWakeWord = tempWakeWord.trim()
                        AppSettings.setCustomWakeWord(context, customWakeWord)
                        showWakeWordDialog = false
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showWakeWordDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
    
    // Server URL Dialog
    if (showServerUrlDialog) {
        var tempServerUrl by remember { mutableStateOf(serverUrl) }
        
        AlertDialog(
            onDismissRequest = { showServerUrlDialog = false },
            title = { Text("Set Server URL") },
            text = {
                Column {
                    Text(
                        "Enter the URL of your voice assistant server:",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(16.dp))
                    OutlinedTextField(
                        value = tempServerUrl,
                        onValueChange = { tempServerUrl = it },
                        label = { Text("Server URL") },
                        placeholder = { Text("http://192.168.1.100:8000") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        serverUrl = tempServerUrl.trim()
                        AppSettings.setServerUrl(context, serverUrl)
                        // Update the chat repository to use the new URL
                        try {
                            DaylinkApplication.getInstance().updateServerUrl(serverUrl)
                        } catch (e: Exception) {
                            // Handle gracefully if app not initialized yet
                        }
                        showServerUrlDialog = false
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showServerUrlDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
    
    // Start Sound Selection Dialog
    if (showStartSoundDialog) {
        AlertDialog(
            onDismissRequest = { showStartSoundDialog = false },
            title = { Text("Select Start Listening Sound") },
            text = {
                Column {
                    Text(
                        "Choose a sound to play when starting to listen:",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(16.dp))
                    soundOptions.forEach { soundOption ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    startListeningSound = soundOption
                                    AppSettings.setStartListeningSound(context, soundOption)
                                    showStartSoundDialog = false
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = startListeningSound == soundOption,
                                onClick = {
                                    startListeningSound = soundOption
                                    AppSettings.setStartListeningSound(context, soundOption)
                                    showStartSoundDialog = false
                                }
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = soundOption,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showStartSoundDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
    
    // Stop Sound Selection Dialog
    if (showStopSoundDialog) {
        AlertDialog(
            onDismissRequest = { showStopSoundDialog = false },
            title = { Text("Select Stop Listening Sound") },
            text = {
                Column {
                    Text(
                        "Choose a sound to play when stopping to listen:",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(16.dp))
                    soundOptions.forEach { soundOption ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    stopListeningSound = soundOption
                                    AppSettings.setStopListeningSound(context, soundOption)
                                    showStopSoundDialog = false
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = stopListeningSound == soundOption,
                                onClick = {
                                    stopListeningSound = soundOption
                                    AppSettings.setStopListeningSound(context, soundOption)
                                    showStopSoundDialog = false
                                }
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = soundOption,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showStopSoundDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
    
    // Voice Profile Selection Dialog
    if (showVoiceProfileDialog) {
        AlertDialog(
            onDismissRequest = { showVoiceProfileDialog = false },
            title = { Text("Select Voice Profile") },
            text = {
                Column {
                    Text(
                        "Choose a voice profile that matches your preference:",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(16.dp))
                    AppSettings.VoiceProfile.values().forEach { profile ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    voiceProfile = profile
                                    AppSettings.setVoiceProfile(context, profile)
                                    showVoiceProfileDialog = false
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = voiceProfile == profile,
                                onClick = {
                                    voiceProfile = profile
                                    AppSettings.setVoiceProfile(context, profile)
                                    showVoiceProfileDialog = false
                                }
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = profile.displayName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = "Pitch: ${(profile.pitch * 100).toInt()}%, Rate: ${(profile.rate * 100).toInt()}%",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showVoiceProfileDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
    
    // Theme Mode Selection Dialog
    if (showThemeDialog) {
        AlertDialog(
            onDismissRequest = { showThemeDialog = false },
            title = { Text("Select Theme Mode") },
            text = {
                Column {
                    Text(
                        "Choose your preferred theme mode:",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(16.dp))
                    AppSettings.ThemeMode.values().forEach { mode ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    themeMode = mode
                                    mainViewModel.setThemeMode(mode)
                                    showThemeDialog = false
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = themeMode == mode,
                                onClick = {
                                    themeMode = mode
                                    mainViewModel.setThemeMode(mode)
                                    showThemeDialog = false
                                }
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = mode.displayName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = when (mode) {
                                        AppSettings.ThemeMode.SYSTEM -> "Automatically switch based on your system settings"
                                        AppSettings.ThemeMode.LIGHT -> "Always use light theme"
                                        AppSettings.ThemeMode.DARK -> "Always use dark theme"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showThemeDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Logout Dialog (T055, T056 - Phase 6, User Story 4)
    // Uses OIDC logout with server-side token revocation
    // FIXED: Now uses LogoutHelper for comprehensive cleanup to fix re-login with different server issue
    if (showLogoutDialog) {
        LogoutConfirmationDialog(
            isLoggingOut = isLoggingOut,
            onConfirm = {
                scope.launch {
                    isLoggingOut = true
                    authError = null

                    try {
                        // Initialize OIDC auth manager
                        val oidcAuthManager = OidcAuthManager(context)

                        // Revoke tokens (server-side revocation + local cleanup)
                        val success = oidcAuthManager.revokeTokens()

                        if (success) {
                            // Dispose auth service
                            oidcAuthManager.dispose()

                            // Stop token expiration monitoring
                            tokenMonitor.stopMonitoring()

                            // COMPREHENSIVE DATA CLEARING using LogoutHelper
                            // This fixes the re-login with different server issue by clearing:
                            // - Server configuration (API URLs)
                            // - RetrofitClient cached instances
                            // - Room database (all cached data)
                            // - App settings (SharedPreferences)
                            // - WorkspaceManager singleton state (CRITICAL - fixes stale workspace/space IDs)
                            // - OIDC tokens and config cache
                            android.util.Log.d("SettingsScreen", "Starting comprehensive logout cleanup via LogoutHelper")

                            val cleanupSuccess = LogoutHelper.performCompleteLogout(context)

                            if (cleanupSuccess) {
                                android.util.Log.d("SettingsScreen", "Comprehensive logout cleanup completed successfully")
                            } else {
                                android.util.Log.w("SettingsScreen", "Comprehensive logout cleanup completed with some errors")
                            }

                            // Clear user state
                            currentUser = null
                            showLogoutDialog = false

                            // Restart app properly without killing process
                            // Finish all activities and start fresh with login screen
                            val activity = context as? MainActivity
                            activity?.let {
                                android.util.Log.d("SettingsScreen", "Restarting app to clear all state and show login screen")

                                // Finish all activities in task
                                it.finishAffinity()

                                // Start fresh with login screen
                                val intent = it.packageManager.getLaunchIntentForPackage(it.packageName)
                                intent?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                                it.startActivity(intent)
                            }
                        } else {
                            authError = "Logout failed. Please try again."
                        }
                    } catch (e: Exception) {
                        authError = e.message ?: "Logout failed"
                        android.util.Log.e("SettingsScreen", "Logout error", e)
                    }

                    isLoggingOut = false
                }
            },
            onDismiss = { showLogoutDialog = false }
        )
    }

    // Change Username Dialog
    if (showChangeUsernameDialog) {
        var newUsername by remember { mutableStateOf(currentUser?.username ?: "") }
        var usernameError by remember { mutableStateOf<String?>(null) }
        var isChangingUsername by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showChangeUsernameDialog = false },
            title = { Text("Change Username") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        "Enter a new username (3-50 characters, letters, numbers, dots, hyphens, underscores only).",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    OutlinedTextField(
                        value = newUsername,
                        onValueChange = { newUsername = it.lowercase(); usernameError = null },
                        label = { Text("New Username") },
                        placeholder = { Text("username123") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (usernameError != null) {
                        Text(
                            text = usernameError!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (newUsername.isBlank()) {
                            usernameError = "Username cannot be empty"
                            return@TextButton
                        }
                        if (newUsername.length < 3) {
                            usernameError = "Username must be at least 3 characters"
                            return@TextButton
                        }
                        scope.launch {
                            isChangingUsername = true
                            usernameError = null
                            val result = authRepository.updateUsername(newUsername)
                            if (result.isSuccess) {
                                // Refresh user data from server to get updated username
                                val userResult = authRepository.getCurrentUser()
                                if (userResult.isSuccess) {
                                    currentUser = userResult.getOrNull()
                                }
                                showChangeUsernameDialog = false
                                authError = null
                            } else {
                                usernameError = result.exceptionOrNull()?.message ?: "Username update failed"
                            }
                            isChangingUsername = false
                        }
                    },
                    enabled = !isChangingUsername
                ) {
                    if (isChangingUsername) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp))
                    } else {
                        Text("Change Username")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showChangeUsernameDialog = false }) {
                    Text("Cancel")
                }
            }
        )
        }

        // Notification Permission Rationale Dialog
        if (showNotificationPermissionDialog) {
            PermissionRationaleDialog(
                type = PermissionRationaleType.NOTIFICATION_LISTENER,
                onConfirm = {
                    showNotificationPermissionDialog = false
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        !PermissionUtils.isPostNotificationsGranted(context)) {
                        requestPostNotifications()
                    } else {
                        PermissionUtils.openNotificationListenerSettings(context)
                    }
                },
                onDismiss = {
                    showNotificationPermissionDialog = false
                    pendingToggleAction = null
                }
            )
        }

        // Microphone Permission Rationale Dialog for TTS toggle
        if (showMicrophonePermissionDialog) {
            PermissionRationaleDialog(
                type = PermissionRationaleType.MICROPHONE,
                onConfirm = {
                    showMicrophonePermissionDialog = false
                    requestMicrophonePermission()
                },
                onDismiss = {
                    showMicrophonePermissionDialog = false
                    pendingTtsToggleAction = null
                }
            )
        }
    }
}

@Composable
private fun SettingsSection(
    title: String,
    description: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            
            if (description != null) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        
        // Subtle separator
        androidx.compose.material3.HorizontalDivider(
            modifier = Modifier.fillMaxWidth(),
            thickness = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        )
        
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            content = content
        )
    }
}

@Composable
private fun SettingItem(
    title: String,
    description: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    content: @Composable () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(24.dp)
        )
        
        Spacer(Modifier.width(16.dp))
        
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Medium
            )
            if (description.isNotEmpty()) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        
        Spacer(Modifier.width(16.dp))
        content()
    }
}
