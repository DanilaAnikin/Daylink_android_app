package com.daylink.app.ui.wizard

/**
 * State data classes for the Setup Wizard.
 *
 * This file contains all state management classes for the Setup Wizard flow,
 * following the existing ViewModel pattern used in ModulesViewModel.kt.
 *
 * The Setup Wizard guides new users through essential configuration steps,
 * permission requests, and feature opt-ins while maintaining a privacy-first approach.
 *
 * @since 2025-12-18
 * @see com.daylink.app.ui.viewmodels.ModulesViewModel
 */

/**
 * Main state for the Setup Wizard.
 *
 * This state class manages the entire wizard flow, including navigation,
 * workspace setup, notification configuration, and voice assistant settings.
 *
 * The wizard consists of 4 linear screens:
 * 1. Welcome
 * 2. Notification Capture
 * 3. Background Mode (TTS only)
 * 4. Summary with Complete Setup button
 *
 * @property currentScreen Current wizard screen number (1-4)
 * @property totalScreens Total number of screens in the wizard (fixed at 4)
 * @property workspaceId UUID of the user's personal workspace
 * @property workspaceName Display name of the user's personal workspace
 * @property workspaceOwner Email of the workspace owner
 * @property workspaceLoading Whether workspace fetch is in progress
 * @property workspaceError Error message from workspace fetch, if any
 * @property notificationCaptureEnabled Whether notification capture is enabled
 * @property cloudSyncEnabled Whether cloud sync for notifications is enabled
 * @property hasNotificationListenerPermission Whether BIND_NOTIFICATION_LISTENER_SERVICE permission is granted
 * @property hasPostNotificationPermission Whether POST_NOTIFICATIONS permission is granted (Android 13+)
 * @property ttsEnabled Whether text-to-speech for notifications is enabled
 * @property canResume Whether the wizard can be resumed from a previous session
 */
data class SetupWizardState(
    // Screen navigation
    val currentScreen: Int = 1,
    val totalScreens: Int = 4,

    // Screen 2: Workspace Setup
    val workspaceId: String? = null,
    val workspaceName: String? = null,
    val workspaceOwner: String? = null,
    val workspaceLoading: Boolean = false,
    val workspaceError: String? = null,

    // Screen 2: Notification Setup
    val notificationCaptureEnabled: Boolean = false,
    val cloudSyncEnabled: Boolean = false,
    val hasNotificationListenerPermission: Boolean = false,
    val hasPostNotificationPermission: Boolean = false,

    // Screen 3: Voice Assistant Setup (TTS only)
    val ttsEnabled: Boolean = false,
    val hasMicrophonePermission: Boolean = false,

    // Battery Optimization
    val hasBatteryOptimizationDisabled: Boolean = false,

    // Resume capability
    val canResume: Boolean = false
) {
    /**
     * Returns whether the current screen is the last screen.
     */
    val isLastScreen: Boolean
        get() = currentScreen == totalScreens

    /**
     * Progress as a float between 0 and 1.
     * Used for progress indicators and animations.
     */
    val progress: Float
        get() = currentScreen.toFloat() / totalScreens.toFloat()
}

/**
 * Navigation events emitted by the ViewModel.
 *
 * These sealed class events represent one-time actions that the UI should respond to,
 * such as navigation changes or permission requests. The UI collects these events
 * and handles them appropriately.
 */
sealed class SetupWizardEvent {
    /**
     * Navigate to the main app after completing setup.
     */
    data object NavigateToMain : SetupWizardEvent()

    /**
     * Navigate back to the previous screen.
     */
    data object NavigateBack : SetupWizardEvent()

    /**
     * Navigate to a specific wizard screen.
     *
     * @property screen Target screen number (1-4)
     */
    data class NavigateToScreen(val screen: Int) : SetupWizardEvent()

    /**
     * Show an error message to the user.
     *
     * @property message Human-readable error message
     */
    data class ShowError(val message: String) : SetupWizardEvent()

    /**
     * Request BIND_NOTIFICATION_LISTENER_SERVICE permission.
     * This opens the system notification listener settings.
     */
    data object RequestNotificationListenerPermission : SetupWizardEvent()

    /**
     * Request POST_NOTIFICATIONS permission (Android 13+).
     * This shows the system permission dialog.
     */
    data object RequestPostNotificationPermission : SetupWizardEvent()

    /**
     * Request combined notification permissions (listener + POST_NOTIFICATIONS).
     * This triggers both BIND_NOTIFICATION_LISTENER_SERVICE and POST_NOTIFICATIONS requests.
     */
    data object RequestNotificationPermissions : SetupWizardEvent()

    /**
     * Request RECORD_AUDIO permission for voice assistant.
     * This shows the system permission dialog.
     */
    data object RequestMicrophonePermission : SetupWizardEvent()

    /**
     * Request battery optimization exemption.
     * This opens the system battery optimization settings.
     */
    data object RequestBatteryOptimization : SetupWizardEvent()

    /**
     * Open a URL in the browser.
     *
     * @property url The URL to open (e.g., privacy policy)
     */
    data class OpenUrl(val url: String) : SetupWizardEvent()
}

/**
 * UI state for workspace loading.
 *
 * This sealed class represents the different states of workspace fetching,
 * following the pattern of Success/Loading/Error state management.
 */
sealed class WorkspaceLoadState {
    /**
     * Idle state - no loading in progress.
     */
    data object Idle : WorkspaceLoadState()

    /**
     * Loading state - workspace fetch in progress.
     */
    data object Loading : WorkspaceLoadState()

    /**
     * Success state - workspace loaded successfully.
     *
     * @property workspaceId UUID of the workspace
     * @property workspaceName Display name of the workspace
     * @property workspaceOwner Email of the workspace owner
     */
    data class Success(
        val workspaceId: String,
        val workspaceName: String,
        val workspaceOwner: String
    ) : WorkspaceLoadState()

    /**
     * Error state - workspace fetch failed.
     *
     * @property message Human-readable error message
     */
    data class Error(val message: String) : WorkspaceLoadState()
}
