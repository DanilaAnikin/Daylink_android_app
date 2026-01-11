package com.daylink.app.ui.wizard

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.daylink.app.data.repository.WorkspaceRepository
import com.daylink.app.settings.AppSettings
import com.daylink.app.ui.wizard.PermissionUtils
import com.daylink.app.util.ApiResult
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * SetupWizardViewModel - ViewModel for managing Setup Wizard state and navigation.
 *
 * This ViewModel coordinates the initial app setup flow, guiding users through
 * essential configuration steps, permission requests, and feature opt-ins while
 * maintaining a privacy-first approach.
 *
 * **Architecture Layer**: Presentation Layer - MVVM Pattern
 * **Dependencies**: [WorkspaceRepository]
 * **State Management**: StateFlow for reactive UI updates
 *
 * **Key Features**:
 * - 4-screen setup wizard with linear navigation
 * - Notification capture configuration
 * - Background mode (TTS) settings
 * - Permission request management
 * - Privacy-first opt-in approach
 *
 * **Screen Flow**:
 * 1. Welcome
 * 2. Notification Capture
 * 3. Background Mode (TTS only)
 * 4. Summary with Complete Setup
 *
 * **Integration Points**:
 * - SetupWizardActivity subscribes to state and events
 * - AppSettings for persisting user preferences
 * - WorkspaceRepository for workspace synchronization
 *
 * **Usage Example**:
 * ```kotlin
 * @Composable
 * fun SetupWizard(viewModel: SetupWizardViewModel = hiltViewModel()) {
 *     val state by viewModel.state.collectAsState()
 *
 *     LaunchedEffect(Unit) {
 *         viewModel.events.collect { event ->
 *             when (event) {
 *                 is SetupWizardEvent.NavigateToMain -> navigateToMain()
 *                 is SetupWizardEvent.RequestNotificationListenerPermission -> requestPermission()
 *             }
 *         }
 *     }
 * }
 * ```
 *
 * @since 2025-12-18
 * @see SetupWizardState
 * @see SetupWizardEvent
 * @see WorkspaceRepository
 */
@HiltViewModel
class SetupWizardViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val workspaceRepository: WorkspaceRepository
) : ViewModel() {

    companion object {
        private const val TAG = "SetupWizardViewModel"
        const val CURRENT_WIZARD_VERSION = 1
        const val PRIVACY_POLICY_URL = "https://daylink.ai/privacy"
    }

    /**
     * UI state combining all wizard screens and configuration.
     *
     * **State Transitions**:
     * 1. Initial load (screen 1)
     * 2. Navigate between screens (1-4)
     * 3. Update notification/TTS settings
     * 4. Complete wizard → navigate to main app
     *
     * **Observers**: SetupWizardActivity composables
     */
    private val _state = MutableStateFlow(SetupWizardState())
    val state: StateFlow<SetupWizardState> = _state.asStateFlow()

    /**
     * One-time events for navigation and permission requests.
     *
     * **Event Types**:
     * - NavigateToMain: Complete setup and go to main app
     * - RequestNotificationListenerPermission: Open system settings
     * - RequestPostNotificationPermission: Show permission dialog
     * - OpenUrl: Open URL in browser
     *
     * **Observers**: SetupWizardActivity
     */
    private val _events = MutableSharedFlow<SetupWizardEvent>()
    val events: SharedFlow<SetupWizardEvent> = _events.asSharedFlow()

    init {
        Log.d(TAG, "SetupWizardViewModel initialized")
        loadInitialState()
    }

    /**
     * Load initial state from SharedPreferences and permission checks.
     *
     * Restores saved preferences for notification and voice settings,
     * and checks current permission status for all required permissions.
     */
    private fun loadInitialState() {
        viewModelScope.launch {
            Log.d(TAG, "Loading initial state from preferences")

            // Load saved preferences
            val notificationCaptureEnabled = AppSettings.isNotificationCaptureEnabled(context)
            val cloudSyncEnabled = AppSettings.isNotificationBackendSyncEnabled(context)
            val ttsEnabled = AppSettings.isTtsNotificationsEnabled(context)

            // Check permissions
            val hasNotificationListener = checkNotificationListenerPermission()
            val hasPostNotification = checkPostNotificationPermission()
            val hasMicrophone = checkMicrophonePermission()
            val hasBatteryOptimizationDisabled = checkBatteryOptimizationDisabled()

            Log.d(TAG, "Initial state: notificationCapture=$notificationCaptureEnabled, cloudSync=$cloudSyncEnabled, " +
                    "tts=$ttsEnabled, hasNotifListener=$hasNotificationListener, hasPostNotif=$hasPostNotification, " +
                    "hasMicrophone=$hasMicrophone, hasBatteryOptimizationDisabled=$hasBatteryOptimizationDisabled")

            _state.update { it.copy(
                notificationCaptureEnabled = notificationCaptureEnabled,
                cloudSyncEnabled = cloudSyncEnabled,
                ttsEnabled = ttsEnabled,
                hasNotificationListenerPermission = hasNotificationListener,
                hasPostNotificationPermission = hasPostNotification,
                hasMicrophonePermission = hasMicrophone,
                hasBatteryOptimizationDisabled = hasBatteryOptimizationDisabled
            )}
        }
    }

    // ============================================================================
    // Screen Navigation
    // ============================================================================

    /**
     * Navigate to a specific screen number.
     *
     * **Validation**: Screen number must be between 1 and totalScreens (4).
     *
     * @param screen Target screen number (1-4)
     */
    fun goToScreen(screen: Int) {
        if (screen in 1..state.value.totalScreens) {
            Log.d(TAG, "Navigating to screen $screen")
            _state.update { it.copy(currentScreen = screen) }
        } else {
            Log.w(TAG, "Attempted to navigate to invalid screen: $screen")
        }
    }

    /**
     * Navigate to the next screen.
     *
     * **Linear Navigation**: Simply increment screen number (1 → 2 → 3 → 4).
     * **End of Wizard**: No action when already on last screen (handled by UI).
     */
    fun nextScreen() {
        val current = state.value.currentScreen
        val next = if (current < state.value.totalScreens) current + 1 else current

        Log.d(TAG, "Moving from screen $current to $next")
        goToScreen(next)
    }

    /**
     * Navigate to the previous screen.
     *
     * **Linear Navigation**: Simply decrement screen number (4 → 3 → 2 → 1).
     * **Start of Wizard**: No action when already on first screen (handled by UI).
     */
    fun previousScreen() {
        val current = state.value.currentScreen
        val prev = if (current > 1) current - 1 else current

        Log.d(TAG, "Moving back from screen $current to $prev")
        goToScreen(prev)
    }

    // ============================================================================
    // Screen 2: Notification Settings
    // ============================================================================

    /**
     * Enable or disable notification capture.
     *
     * **Side Effects**:
     * - Disabling notification capture also disables cloud sync
     * - Updates AppSettings preferences
     *
     * @param enabled true to enable notification capture, false to disable
     */
    fun setNotificationCaptureEnabled(enabled: Boolean) {
        Log.d(TAG, "Setting notification capture enabled: $enabled")
        AppSettings.setNotificationCaptureEnabled(context, enabled)

        _state.update { it.copy(
            notificationCaptureEnabled = enabled,
            // Disable cloud sync if capture is disabled
            cloudSyncEnabled = if (!enabled) false else it.cloudSyncEnabled
        )}

        if (!enabled) {
            Log.d(TAG, "Disabling cloud sync because notification capture is disabled")
            AppSettings.setNotificationBackendSyncEnabled(context, false)
        }
    }

    /**
     * Enable or disable cloud sync for notifications.
     *
     * **Constraint**: Cloud sync can only be enabled if notification capture is enabled.
     *
     * @param enabled true to enable cloud sync, false to disable
     */
    fun setCloudSyncEnabled(enabled: Boolean) {
        if (state.value.notificationCaptureEnabled) {
            Log.d(TAG, "Setting cloud sync enabled: $enabled")
            AppSettings.setNotificationBackendSyncEnabled(context, enabled)
            _state.update { it.copy(cloudSyncEnabled = enabled) }
        } else {
            Log.w(TAG, "Cannot enable cloud sync: notification capture is disabled")
        }
    }

    // ============================================================================
    // Screen 3: Background Mode (TTS)
    // ============================================================================

    /**
     * Enable or disable text-to-speech for notifications.
     *
     * @param enabled true to enable TTS, false to disable
     */
    fun setTtsEnabled(enabled: Boolean) {
        Log.d(TAG, "Setting TTS enabled: $enabled")
        AppSettings.setTtsNotificationsEnabled(context, enabled)
        _state.update { it.copy(ttsEnabled = enabled) }
    }

    // ============================================================================
    // Permission Handling
    // ============================================================================

    /**
     * Request notification listener permission.
     *
     * **Implementation**: Opens system notification listener settings.
     * **Note**: This is not a standard runtime permission, so must be handled via system settings.
     *
     * Emits [SetupWizardEvent.RequestNotificationListenerPermission] event.
     */
    fun requestNotificationListenerPermission() {
        Log.d(TAG, "Requesting notification listener permission")
        viewModelScope.launch {
            _events.emit(SetupWizardEvent.RequestNotificationListenerPermission)
        }
    }

    /**
     * Request POST_NOTIFICATIONS permission (Android 13+).
     *
     * **Implementation**: Shows system permission dialog.
     *
     * Emits [SetupWizardEvent.RequestPostNotificationPermission] event.
     */
    fun requestPostNotificationPermission() {
        Log.d(TAG, "Requesting POST_NOTIFICATIONS permission")
        viewModelScope.launch {
            _events.emit(SetupWizardEvent.RequestPostNotificationPermission)
        }
    }

    /**
     * Request combined notification permissions (listener + POST_NOTIFICATIONS).
     *
     * **Implementation**: Triggers both notification listener settings and POST_NOTIFICATIONS dialog.
     * This is a convenience method for requesting all notification-related permissions at once.
     *
     * Emits [SetupWizardEvent.RequestNotificationPermissions] event.
     */
    fun requestNotificationPermissions() {
        Log.d(TAG, "Requesting combined notification permissions")
        viewModelScope.launch {
            _events.emit(SetupWizardEvent.RequestNotificationPermissions)
        }
    }

    /**
     * Request RECORD_AUDIO permission for microphone access.
     *
     * **Implementation**: Shows system permission dialog.
     * **Usage**: Required for wake word activation and voice input features.
     *
     * Emits [SetupWizardEvent.RequestMicrophonePermission] event.
     */
    fun requestMicrophonePermission() {
        Log.d(TAG, "Requesting RECORD_AUDIO permission")
        viewModelScope.launch {
            _events.emit(SetupWizardEvent.RequestMicrophonePermission)
        }
    }

    /**
     * Refresh all permission states from system.
     *
     * **Usage**: Call this after returning from system settings or permission dialogs
     * to update UI with current permission status.
     */
    fun refreshPermissions() {
        val hasNotificationListener = checkNotificationListenerPermission()
        val hasPostNotification = checkPostNotificationPermission()
        val hasMicrophone = checkMicrophonePermission()
        val hasBatteryOptimizationDisabled = checkBatteryOptimizationDisabled()

        Log.d(TAG, "Refreshed permissions: notifListener=$hasNotificationListener, " +
                "postNotif=$hasPostNotification, microphone=$hasMicrophone, " +
                "hasBatteryOptimizationDisabled=$hasBatteryOptimizationDisabled")

        _state.update { it.copy(
            hasNotificationListenerPermission = hasNotificationListener,
            hasPostNotificationPermission = hasPostNotification,
            hasMicrophonePermission = hasMicrophone,
            hasBatteryOptimizationDisabled = hasBatteryOptimizationDisabled
        )}
    }

    /**
     * Handle notification listener permission result.
     *
     * **Usage**: Call this after user returns from system settings.
     *
     * @param granted true if permission was granted, false otherwise
     */
    fun onNotificationListenerPermissionResult(granted: Boolean) {
        Log.d(TAG, "Notification listener permission result: $granted")
        _state.update { it.copy(hasNotificationListenerPermission = granted) }
    }

    /**
     * Handle POST_NOTIFICATIONS permission result.
     *
     * **Usage**: Call this from Activity.onRequestPermissionsResult().
     *
     * @param granted true if permission was granted, false otherwise
     */
    fun onPostNotificationPermissionResult(granted: Boolean) {
        Log.d(TAG, "POST_NOTIFICATIONS permission result: $granted")
        _state.update { it.copy(hasPostNotificationPermission = granted) }
    }

    /**
     * Handle RECORD_AUDIO permission result.
     *
     * **Usage**: Call this from Activity.onRequestPermissionsResult().
     *
     * @param granted true if permission was granted, false otherwise
     */
    fun onMicrophonePermissionResult(granted: Boolean) {
        Log.d(TAG, "RECORD_AUDIO permission result: $granted")
        _state.update { it.copy(hasMicrophonePermission = granted) }
    }

    /**
     * Request battery optimization exemption.
     *
     * **Implementation**: Opens system battery optimization settings.
     * **Note**: This is not a standard runtime permission, so must be handled via system settings.
     *
     * Emits [SetupWizardEvent.RequestBatteryOptimization] event.
     */
    fun requestBatteryOptimization() {
        Log.d(TAG, "Requesting battery optimization exemption")
        viewModelScope.launch {
            _events.emit(SetupWizardEvent.RequestBatteryOptimization)
        }
    }

    /**
     * Handle battery optimization result.
     *
     * **Usage**: Call this after user returns from system settings.
     *
     * @param disabled true if battery optimization is disabled for the app, false otherwise
     */
    fun onBatteryOptimizationResult(disabled: Boolean) {
        Log.d(TAG, "Battery optimization result: disabled=$disabled")
        _state.update { it.copy(hasBatteryOptimizationDisabled = disabled) }
    }

    // ============================================================================
    // Privacy Policy
    // ============================================================================

    /**
     * Open privacy policy URL in browser.
     *
     * Emits [SetupWizardEvent.OpenUrl] event with privacy policy URL.
     */
    fun openPrivacyPolicy() {
        Log.d(TAG, "Opening privacy policy URL")
        viewModelScope.launch {
            _events.emit(SetupWizardEvent.OpenUrl(PRIVACY_POLICY_URL))
        }
    }

    // ============================================================================
    // Screen 4: Complete Setup
    // ============================================================================

    /**
     * Complete the setup wizard.
     *
     * **CRITICAL**: This is the ONLY place where setup completion flag is set.
     * Ensures user cannot accidentally skip setup by navigating back.
     *
     * **Side Effects**:
     * - Sets setup wizard completed flag in AppSettings
     * - Sets wizard version in AppSettings
     * - Emits NavigateToMain event
     *
     * **Security**: User must complete Screen 4 to finish setup.
     */
    fun completeSetup() {
        Log.d(TAG, "Completing setup wizard (version $CURRENT_WIZARD_VERSION)")

        // CRITICAL: Only set completion flag here, in Screen 4
        AppSettings.setSetupWizardCompleted(context, true)
        AppSettings.setSetupWizardVersion(context, CURRENT_WIZARD_VERSION)

        viewModelScope.launch {
            _events.emit(SetupWizardEvent.NavigateToMain)
        }
    }

    // ============================================================================
    // Private Helper Methods
    // ============================================================================

    /**
     * Check if notification listener permission is granted.
     *
     * **Implementation**: Queries system settings for enabled notification listeners.
     *
     * @return true if app is in enabled notification listeners list, false otherwise
     */
    private fun checkNotificationListenerPermission(): Boolean {
        val enabledListeners = android.provider.Settings.Secure.getString(
            context.contentResolver,
            "enabled_notification_listeners"
        ) ?: return false
        return enabledListeners.contains(context.packageName)
    }

    /**
     * Check if POST_NOTIFICATIONS permission is granted.
     *
     * **Android Version**: Only required on Android 13+ (API 33+).
     *
     * @return true if granted or not required (Android 12 and below), false otherwise
     */
    private fun checkPostNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true // Not required on Android 12 and below
        }
    }

    /**
     * Check if RECORD_AUDIO permission is granted.
     *
     * **Usage**: Required for wake word activation and voice input features.
     *
     * @return true if permission granted, false otherwise
     */
    private fun checkMicrophonePermission(): Boolean {
        return PermissionUtils.isMicrophonePermissionGranted(context)
    }

    /**
     * Check if battery optimization is disabled for this app.
     *
     * **Usage**: Required for reliable background service operation.
     *
     * @return true if battery optimization is disabled, false otherwise
     */
    private fun checkBatteryOptimizationDisabled(): Boolean {
        return PermissionUtils.isBatteryOptimizationDisabled(context)
    }

}
