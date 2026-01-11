package com.daylink.app

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import com.daylink.app.BuildConfig
import com.daylink.app.audio.SpeechRecognizerManager
import com.daylink.app.audio.TtsManager
import com.daylink.app.audio.EnhancedTtsManager
import com.daylink.app.audio.AudioRoutingTtsManager
import com.daylink.app.audio.asInterface
import com.daylink.app.service.WakeWordService
import com.daylink.app.service.MediaButtonService
import com.daylink.app.service.WakeWordDetector
import com.daylink.app.service.TokenExpirationMonitor
import com.daylink.app.service.TokenExpirationEvent
import com.daylink.app.service.ServerConfigChangeListener
import com.daylink.app.settings.AppSettings
import com.daylink.app.util.NotificationHelper
import com.daylink.app.network.RetrofitClient
import com.daylink.app.validation.BasicValidator
import com.daylink.app.data.auth.SecureTokenStorage
import com.daylink.app.data.auth.TokenValidator
import com.daylink.app.data.auth.ValidationResult
import com.daylink.app.repository.ServerConfigRepository
import com.daylink.app.network.ConnectivityTester
import com.daylink.app.ui.auth.AuthWebViewActivity
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.first
import androidx.activity.viewModels
import androidx.lifecycle.ViewModelProvider
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.daylink.app.ui.screens.LoginScreen
import com.daylink.app.ui.screens.auth.AuthNavGraph
import com.daylink.app.ui.screens.auth.OidcLoginScreen
import com.daylink.app.config.FeatureFlagManager
import com.daylink.app.config.FeatureFlagListener
import com.daylink.app.auth.oidc.OidcTokenRefreshManager
import com.daylink.app.auth.oidc.OidcTokenStorage
import com.daylink.app.auth.SessionExpiryHandler
import com.daylink.app.notification.NotificationChannelManager
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : AppCompatActivity(), FeatureFlagListener {

    @Inject
    lateinit var networkMonitor: com.daylink.app.util.NetworkMonitor

    // Phase 4 (T060): Inject NotificationWebSocketService for lifecycle management
    @Inject
    lateinit var notificationWebSocketService: com.daylink.app.services.NotificationWebSocketService

    // Inject WorkspaceManager for StateFlow updates (Fix for device registration race condition)
    @Inject
    lateinit var workspaceManager: com.daylink.app.data.config.WorkspaceManager

    // Inject OidcTokenRefreshManager for OIDC token management (uses dynamic URL resolution)
    @Inject
    lateinit var oidcTokenRefreshManager: OidcTokenRefreshManager

    private var speech: SpeechRecognizerManager? = null
    private var tts: TtsManager? = null
    private var enhancedTts: EnhancedTtsManager? = null
    private var audioRoutingTts: AudioRoutingTtsManager? = null
    private var wakeWordDetector: WakeWordDetector? = null
    private var tokenExpirationMonitor: TokenExpirationMonitor? = null
    private var serverConfigChangeListener: ServerConfigChangeListener? = null
    private lateinit var featureFlagManager: FeatureFlagManager
    private var sessionExpiryReceiver: BroadcastReceiver? = null
    private val mainViewModel: MainViewModel by viewModels {
        ViewModelProvider.AndroidViewModelFactory(application)
    }
    private var currentWorkspaceId: String? = null // Phase 4 (T060): Track current workspace for WebSocket subscription

    private val micPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startWakeWordService()
        } else {
            tts?.speak("Microphone permission is required for voice control.")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Show initial loading screen
        showLoadingScreen()

        // Note: Notification channels are initialized in DaylinkApplication.onCreate()
        // No need to initialize again here

        // Initialize feature flag manager (T039)
        featureFlagManager = FeatureFlagManager.getInstance(this)
        featureFlagManager.addListener(this)

        // Register session expiry receiver (Bug Fix: Session Expiry Handler)
        registerSessionExpiryReceiver()

        // Fetch latest feature flags
        lifecycleScope.launch(Dispatchers.IO) {
            featureFlagManager.fetchAndActivate()

            // Authentication integration with feature flag support (T040)
            checkAuthentication()
        }

        // T097: Handle deep link intent
        handleDeepLink(intent)
    }

    /**
     * Register broadcast receiver for session expiry events
     *
     * Listens for SESSION_EXPIRED broadcasts from SessionExpiryHandler.
     * When session expires (refresh token invalid, max retries exceeded, etc.),
     * displays user-friendly message and navigates to login screen.
     *
     * Bug Fix: Session Expiry Handler (Bug 2)
     */
    private fun registerSessionExpiryReceiver() {
        sessionExpiryReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action == SessionExpiryHandler.ACTION_SESSION_EXPIRED) {
                    val reason = intent.getStringExtra(SessionExpiryHandler.EXTRA_REASON) ?: "Unknown"
                    val message = intent.getStringExtra(SessionExpiryHandler.EXTRA_MESSAGE)
                        ?: "Your session has expired. Please log in again."

                    Log.w(TAG, "Session expired broadcast received: $reason - $message")

                    // Show user-friendly error message and navigate to login
                    runOnUiThread {
                        // Show message to user via SnackBar or Toast
                        android.widget.Toast.makeText(
                            this@MainActivity,
                            message,
                            android.widget.Toast.LENGTH_LONG
                        ).show()

                        // Navigate to login screen
                        clearAndNavigateToLogin()
                    }
                }
            }
        }

        // Register receiver with LocalBroadcastManager
        val filter = IntentFilter(SessionExpiryHandler.ACTION_SESSION_EXPIRED)
        LocalBroadcastManager.getInstance(this).registerReceiver(sessionExpiryReceiver!!, filter)

        Log.d(TAG, "Session expiry receiver registered")
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // T097: Handle deep link when app is already running
        handleDeepLink(intent)
    }

    /**
     * Show loading screen while checking authentication
     */
    private fun showLoadingScreen() {
        setContent {
            androidx.compose.material3.MaterialTheme {
                androidx.compose.material3.Surface(
                    modifier = androidx.compose.ui.Modifier.fillMaxSize(),
                    color = androidx.compose.material3.MaterialTheme.colorScheme.background
                ) {
                    androidx.compose.foundation.layout.Box(
                        modifier = androidx.compose.ui.Modifier.fillMaxSize(),
                        contentAlignment = androidx.compose.ui.Alignment.Center
                    ) {
                        androidx.compose.foundation.layout.Column(
                            horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally
                        ) {
                            androidx.compose.material3.CircularProgressIndicator()
                            androidx.compose.foundation.layout.Spacer(
                                modifier = androidx.compose.ui.Modifier.height(16.dp)
                            )
                            androidx.compose.material3.Text(
                                text = "Loading...",
                                style = androidx.compose.material3.MaterialTheme.typography.bodyLarge
                            )
                        }
                    }
                }
            }
        }
    }

    /**
     * Check authentication and route to appropriate screen (T032, T040)
     * Now supports feature flag for native vs WebView authentication
     *
     * Phase 4 (US2): Added OIDC token refresh on startup
     * - Checks OIDC authentication first
     * - Automatically refreshes expired access tokens using refresh token
     * - Falls back to legacy WebView authentication if OIDC not available
     */
    private suspend fun checkAuthentication() {
        Log.d(TAG, "checkAuthentication() started")

        // T036: Check OIDC authentication first (Feature 029 - Phase 4)
        // Uses injected oidcTokenRefreshManager with dynamic URL resolution

        try {
            if (oidcTokenRefreshManager.isAuthenticated()) {
                Log.d(TAG, "OIDC authentication detected, checking token validity...")

                try {
                    // Attempt to get fresh access token (automatic refresh if needed)
                    // This will refresh the token if it's expired or expiring soon (5-minute buffer)
                    val accessToken = oidcTokenRefreshManager.performActionWithFreshTokens()

                    Log.i(TAG, "OIDC access token valid or refreshed successfully, launching main app")
                    runOnUiThread {
                        initializeMainApp()
                        setMainAppContent()
                    }
                    return
                } catch (e: IllegalStateException) {
                    // Token refresh failed (refresh token expired, config missing, or network error)
                    Log.w(TAG, "OIDC token refresh failed: ${e.message}")

                    // Check if it's a session expiration or missing configuration
                    if (e.message?.contains("Token refresh failed") == true ||
                        e.message?.contains("refresh token") == true ||
                        e.message?.contains("No authorization configuration available") == true) {
                        Log.i(TAG, "OIDC session expired or config missing, clearing tokens and showing auth")
                        OidcTokenStorage(this).clearTokens()

                        // Show authentication screen
                        val useNativeAuth = featureFlagManager.isNativeAuthEnabled()
                        runOnUiThread {
                            if (useNativeAuth) {
                                launchNativeAuth()
                            } else {
                                launchWebViewAuth()
                            }
                        }
                        return
                    }

                    // Network error during refresh - show offline error
                    Log.w(TAG, "Network error during OIDC token refresh, showing offline error")
                    runOnUiThread {
                        showOfflineError()
                    }
                    return
                }
            }

            // No OIDC authentication, check legacy WebView authentication
            Log.d(TAG, "No OIDC authentication, checking legacy WebView authentication...")
            val tokenStorage = SecureTokenStorage(this)
            val tokenValidator = TokenValidator(this, tokenStorage)

            // Validate token with <3 second timeout
            Log.d(TAG, "Validating legacy token...")
            when (val result = tokenValidator.validateToken()) {
                is ValidationResult.Valid -> {
                    // Token is valid, proceed with main app
                    Log.i(TAG, "Legacy token valid, launching main app")
                    runOnUiThread {
                        initializeMainApp()
                        setMainAppContent()
                    }
                }
                is ValidationResult.NetworkError -> {
                    // Network error during validation - show offline error
                    Log.w(TAG, "Network error during token validation: ${result.message}")
                    runOnUiThread {
                        showOfflineError()
                    }
                }
                ValidationResult.NoToken,
                ValidationResult.Expired,
                ValidationResult.Invalid,
                ValidationResult.Revoked -> {
                    // No token or invalid - check feature flag for auth method
                    val useNativeAuth = featureFlagManager.isNativeAuthEnabled()

                    Log.i(TAG, "Authentication required (result: $result), using ${if (useNativeAuth) "native" else "WebView"} auth")

                    runOnUiThread {
                        Log.d(TAG, "Launching ${if (useNativeAuth) "native" else "WebView"} auth on UI thread")
                        if (useNativeAuth) {
                            launchNativeAuth()
                        } else {
                            launchWebViewAuth()
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Authentication check error", e)
            runOnUiThread {
                showOfflineError()
            }
        }
    }

    /**
     * Launch native authentication UI (T040)
     * Displays the complete authentication flow with OidcLoginScreen
     *
     * Updated to use OidcLoginScreen (with server history dropdown) instead of AuthScreen.
     */
    private fun launchNativeAuth() {
        Log.i(TAG, "launchNativeAuth() - Setting OIDC authentication content")
        setContent {
            Log.d(TAG, "OidcLoginScreen composable is being composed")
            androidx.compose.material3.MaterialTheme {
                androidx.compose.material3.Surface(
                    modifier = androidx.compose.ui.Modifier.fillMaxSize(),
                    color = androidx.compose.material3.MaterialTheme.colorScheme.background
                ) {
                    // Feature 032: Launch OIDC authentication screen with server history dropdown
                    OidcLoginScreen(
                        onLoginSuccess = {
                            // Authentication successful, initialize and show main app
                            Log.i(TAG, "OIDC authentication completed successfully")
                            lifecycleScope.launch(Dispatchers.IO) {
                                checkAuthentication()
                            }
                        }
                    )
                }
            }
        }
        Log.i(TAG, "launchNativeAuth() - OIDC content set successfully")
    }

    /**
     * Launch WebView authentication activity
     */
    private fun launchWebViewAuth() {
        val intent = Intent(this, AuthWebViewActivity::class.java)
        startActivity(intent)
        // Don't finish MainActivity - let AuthWebViewActivity finish on success
        // and MainActivity will resume with re-authentication check
    }

    /**
     * Clear navigation stack and navigate to login screen (T059 - Phase 6, User Story 4)
     *
     * Purpose: Clears the entire navigation stack and returns to login screen after logout.
     * Ensures back button exits the app instead of navigating to previous screens.
     *
     * Behavior:
     * - Clears all navigation history
     * - Navigates to authentication screen based on feature flag (native OIDC or WebView)
     * - Back button press will exit app (not return to authenticated screens)
     *
     * Feature: 029-android-oidc-authentication (Phase 6 - User Story 4)
     * Reference: specs/029-android-oidc-authentication/spec.md (US4 - Acceptance Scenario 5)
     *
     * Acceptance Criteria:
     * - "Given tokens are cleared, When app clears AppAuth state,
     *    Then app navigates to welcome/login screen"
     * - Navigation stack is completely cleared (back button exits app)
     *
     * Usage:
     * ```kotlin
     * // After successful logout (token revocation + local cleanup)
     * clearAndNavigateToLogin()
     * ```
     */
    fun clearAndNavigateToLogin() {
        Log.i(TAG, "Clearing navigation stack and navigating to login screen")

        // Clear any background services/monitors
        tokenExpirationMonitor?.stopMonitoring()

        // Check feature flag for authentication method
        val useNativeAuth = featureFlagManager.isNativeAuthEnabled()
        Log.d(TAG, "Using ${if (useNativeAuth) "native OIDC" else "WebView"} authentication after logout")

        // Navigate to authentication screen based on feature flag
        if (useNativeAuth) {
            launchNativeAuth()
        } else {
            launchWebViewAuth()
        }

        Log.i(TAG, "Navigation cleared, login screen displayed")
    }

    /**
     * Feature flag listener callback (T040)
     * Called when feature flags are updated
     */
    override fun onFlagsChanged() {
        Log.i(TAG, "Feature flags changed, current state: ${featureFlagManager.getAllFlags()}")

        // If native auth is now disabled and we're not authenticated, fall back to WebView
        lifecycleScope.launch(Dispatchers.IO) {
            val tokenStorage = SecureTokenStorage(this@MainActivity)
            if (!tokenStorage.hasToken() && !featureFlagManager.isNativeAuthEnabled()) {
                Log.i(TAG, "Native auth disabled, falling back to WebView")
                runOnUiThread {
                    launchWebViewAuth()
                }
            }
        }
    }

    /**
     * Show offline error screen (T033 - simplified implementation)
     */
    private fun showOfflineError() {
        setContent {
            androidx.compose.material3.Surface(
                modifier = androidx.compose.ui.Modifier.fillMaxSize()
            ) {
                androidx.compose.foundation.layout.Column(
                    modifier = androidx.compose.ui.Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center
                ) {
                    androidx.compose.material3.Text(
                        text = "No connection",
                        style = androidx.compose.material3.MaterialTheme.typography.headlineMedium
                    )
                    androidx.compose.foundation.layout.Spacer(
                        modifier = androidx.compose.ui.Modifier.height(16.dp)
                    )
                    androidx.compose.material3.Text(
                        text = "Please check your internet and try again.",
                        style = androidx.compose.material3.MaterialTheme.typography.bodyLarge
                    )
                    androidx.compose.foundation.layout.Spacer(
                        modifier = androidx.compose.ui.Modifier.height(24.dp)
                    )
                    androidx.compose.material3.Button(
                        onClick = {
                            // Retry authentication check
                            lifecycleScope.launch(Dispatchers.IO) {
                                checkAuthentication()
                            }
                        }
                    ) {
                        androidx.compose.material3.Text("Retry")
                    }
                }
            }
        }
    }

    /**
     * Set main app content - skip permission checks after login.
     *
     * **MODIFIED**: Permissions are now requested ONLY during Setup Wizard.
     * After login, go directly to main app regardless of permission state.
     *
     * **Previous behavior (removed)**:
     * - Feature 030 - Task T088: Notification permission integration
     * - Feature 031 - Tasks T151-T156: POST_NOTIFICATIONS permission (Android 13+)
     * - Permission flow: POST_NOTIFICATIONS → Notification Listener → Main App
     */
    private fun setMainAppContent() {
        setContent {
            // REMOVED: Permission checks after login - permissions requested in Setup Wizard only
            // All permission screens (OnboardingScreen, NotificationPermissionScreen) skipped
            // User goes directly to main app after successful authentication

            androidx.compose.material3.MaterialTheme {
                DaylinkApp(
                    speech = speech ?: SpeechRecognizerManager(this),
                    tts = audioRoutingTts?.asInterface() ?: enhancedTts?.asInterface() ?: tts?.asInterface() ?: TtsManager(this).asInterface(),
                    mainViewModel = mainViewModel
                )
            }
        }
    }

    private fun initializeMainApp() {
        Log.d(TAG, "initializeMainApp() - Starting app initialization")

        // REMOVED: Post-login permission requests - permissions now requested ONLY during Setup Wizard
        // ensureMicPermission()
        // requestBatteryOptimizationExemption()
        // checkNotificationListenerPermission()
        initializeFCM()
        startAllServices()

        // Initialize only if mic permission is granted
        if (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            speech = SpeechRecognizerManager(this)
            startWakeWordService()
        }
        tts = TtsManager(this)
        enhancedTts = EnhancedTtsManager(this)
        audioRoutingTts = AudioRoutingTtsManager(this)

        // PRIORITY FIX: Initialize workspace loading
        // BUG FIX: DaylinkApplication.onCreate() skips workspace sync if user not authenticated
        // After OIDC login, we need to retry workspace sync here
        Log.d(TAG, "Triggering workspace sync and WebSocket initialization")
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                // Check if user is authenticated
                val oidcTokenStorage = OidcTokenStorage(this@MainActivity)
                val isAuthenticated = oidcTokenStorage.isAuthenticated()

                if (isAuthenticated) {
                    Log.d(TAG, "User authenticated, checking if workspace sync is needed")

                    // CRITICAL FIX: Extract user ID from AuthState and save to AppSettings
                    // This ensures WorkspaceManager.identifyDefaultWorkspace() can find personal workspace
                    val authState = oidcTokenStorage.loadAuthState()
                    if (authState != null) {
                        Log.d(TAG, "Extracting user ID from AuthState: ${authState.userId}")
                        AppSettings.setCurrentUserId(applicationContext, authState.userId)
                        AppSettings.setCurrentUsername(applicationContext, authState.userName)
                        Log.i(TAG, "Saved user ID to AppSettings: ${authState.userId} (${authState.userName})")
                    } else {
                        Log.w(TAG, "No AuthState available, cannot extract user ID")
                    }

                    // Get WorkspaceRepository via Hilt EntryPoint to check if workspaces exist
                    val entryPoint = dagger.hilt.android.EntryPointAccessors.fromApplication(
                        applicationContext,
                        DaylinkApplication.WorkspaceRepositoryEntryPoint::class.java
                    )
                    val workspaceRepository = entryPoint.workspaceRepository()

                    // Check if we have any cached workspaces (run on IO dispatcher to avoid blocking main thread)
                    val localWorkspaces = workspaceRepository.observeWorkspaces().first()
                    val forceSync = AppSettings.shouldForceWorkspaceSync(applicationContext)

                    Log.d("DAYLINK_DEBUG", "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
                    Log.d("DAYLINK_DEBUG", "🔄 MainActivity.initializeMainApp() - Workspace Sync Check")
                    Log.d("DAYLINK_DEBUG", "Cached workspaces count: ${localWorkspaces.size}")
                    localWorkspaces.forEachIndexed { index, ws ->
                        Log.d("DAYLINK_DEBUG", "  Local Workspace $index: ID=${ws.id}, Name='${ws.name}', Owner=${ws.ownerId}")
                    }
                    Log.d("DAYLINK_DEBUG", "Force sync flag: $forceSync")
                    Log.d("DAYLINK_DEBUG", "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")

                    if (localWorkspaces.isEmpty() || forceSync) {
                        if (forceSync) {
                            Log.i(TAG, "Force workspace sync flag set (after logout/server change), deleting old workspaces and syncing from new server...")

                            // CRITICAL: Delete all existing workspaces BEFORE syncing from new server
                            // This prevents stale data from old server mixing with new server data
                            if (localWorkspaces.isNotEmpty()) {
                                Log.d("DAYLINK_DEBUG", "🗑️ Deleting ${localWorkspaces.size} existing workspaces before force sync")
                                try {
                                    (application as DaylinkApplication).database.workspaceDao().deleteAll()
                                    Log.i(TAG, "✅ Deleted all existing workspaces before sync")
                                } catch (e: Exception) {
                                    Log.e(TAG, "Failed to delete existing workspaces: ${e.message}", e)
                                }
                            }
                        } else {
                            Log.i(TAG, "No workspaces cached, syncing workspaces from server...")
                        }

                        // Trigger workspace sync using WorkspaceRepository directly
                        Log.d("DAYLINK_DEBUG", "⏳ Calling workspaceRepository.syncWorkspaces()...")
                        when (val result = workspaceRepository.syncWorkspaces()) {
                            is com.daylink.app.util.ApiResult.Success -> {
                                Log.i(TAG, "✅ Workspaces synced successfully")
                                Log.d("DAYLINK_DEBUG", "✅ Workspace sync completed successfully")

                                // Clear force sync flag after successful sync
                                if (forceSync) {
                                    AppSettings.setForceWorkspaceSync(applicationContext, false)
                                    Log.d(TAG, "Force workspace sync flag cleared")
                                }

                                // Get the synced workspaces and identify personal workspace
                                val syncedWorkspaces = workspaceRepository.observeWorkspaces().first()
                                Log.d("DAYLINK_DEBUG", "📋 After sync, local database has ${syncedWorkspaces.size} workspaces")
                                syncedWorkspaces.forEachIndexed { index, ws ->
                                    Log.d("DAYLINK_DEBUG", "  Synced Workspace $index: ID=${ws.id}, Name='${ws.name}', Owner=${ws.ownerId}")
                                }
                                if (syncedWorkspaces.isNotEmpty()) {
                                    // Get current user ID to identify personal workspace
                                    val currentUserId = AppSettings.getCurrentUserId(applicationContext)

                                    // Identify personal workspace (using is_personal flag or ownerId == currentUserId)
                                    val workspace = if (currentUserId != null) {
                                        workspaceManager.identifyDefaultWorkspace(syncedWorkspaces, currentUserId)
                                    } else {
                                        // Fallback to first workspace if user ID not available
                                        Log.w(TAG, "No current user ID available, falling back to first workspace")
                                        syncedWorkspaces.firstOrNull()
                                    }

                                    if (workspace != null) {
                                        Log.i(TAG, "Setting active workspace: ${workspace.name} (ID: ${workspace.id})")

                                        // Set as active workspace - MUST use WorkspaceManager to update StateFlow
                                        // This ensures WorkspaceManager.currentWorkspaceId StateFlow is updated
                                        // so that InstalledAppsSyncWorker gets the correct workspace ID from AppSettings
                                        workspaceManager.setCurrentWorkspaceId(workspace.id)

                                        // CRITICAL FIX: Register device after workspace sync completes
                                        registerDeviceAfterWorkspaceSync()
                                    } else {
                                        Log.w(TAG, "Failed to identify workspace")
                                    }
                                } else {
                                    Log.w(TAG, "No workspaces available after sync")
                                }
                            }
                            is com.daylink.app.util.ApiResult.Error -> {
                                Log.e(TAG, "❌ Failed to sync workspaces: ${result.message}")
                            }
                            is com.daylink.app.util.ApiResult.NetworkError -> {
                                Log.e(TAG, "❌ Network error syncing workspaces")
                            }
                        }
                    } else {
                        Log.d(TAG, "Workspaces already cached (${localWorkspaces.size} found), skipping sync")

                        // Workspace already exists, but ensure device is registered
                        // (in case this is a fresh login or FCM token was refreshed)
                        registerDeviceAfterWorkspaceSync()
                    }
                } else {
                    Log.w(TAG, "User not authenticated, skipping workspace sync")
                }

                // Initialize WebSocket for real-time messaging
                // DISABLED: NotificationWebSocketService now handles WebSocket connections
                // initializeWebSocket()
            } catch (e: Exception) {
                Log.e(TAG, "Error during workspace/WebSocket initialization: ${e.message}", e)
            }
        }

        // MainViewModel now automatically loads settings from AppSettings

        // If launched from hotword, wake screen and show over lockscreen
        if (intent.getBooleanExtra("hotword_trigger", false)) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                setShowWhenLocked(true)
                setTurnScreenOn(true)
            } else {
                @Suppress("DEPRECATION")
                window.addFlags(
                    WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                            WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                )
            }
        }

        // Initialize wake word detector for in-app use (will be disabled when app is open)
        if (speech != null && AppSettings.getActivationMethod(this) == AppSettings.ActivationMethod.WAKE_WORD) {
            wakeWordDetector = WakeWordDetector(this) {
                // Wake word detected - simulate hotword trigger
                handleHotwordTrigger()
            }
        }

        setMainAppContent()

        // Mark as initialized
        mainViewModel.setInitialized(true)

        if (intent.getBooleanExtra("hotword_trigger", false)) {
            handleHotwordTrigger()
        }

        // DISABLED: TokenExpirationMonitor for legacy auth (OIDC handles its own token management)
        // Start token expiration monitoring (T037)
        // val tokenStorage = SecureTokenStorage(this)
        // tokenExpirationMonitor = TokenExpirationMonitor(tokenStorage)
        // tokenExpirationMonitor?.startMonitoring(lifecycleScope)

        // Listen for token expiration events
        // lifecycleScope.launch {
        //     tokenExpirationMonitor?.expirationEvents?.collect { event ->
        //         when (event) {
        //             is TokenExpirationEvent.Expired,
        //             is TokenExpirationEvent.NoToken -> {
        //                 Log.i(TAG, "Token expired during active use - showing auth")
        //                 runOnUiThread {
        //                     finish() // Close MainActivity
        //                     launchWebViewAuth()
        //                 }
        //             }
        //         }
        //     }
        // }

        // Start server configuration change monitoring (T029)
        val okHttpClient = okhttp3.OkHttpClient.Builder()
            .connectTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
            .writeTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
            .build()
        val connectivityTester = ConnectivityTester(okHttpClient)
        val serverConfigRepository = ServerConfigRepository(this, connectivityTester)
        serverConfigChangeListener = ServerConfigChangeListener(this, serverConfigRepository)
        serverConfigChangeListener?.startListening(lifecycleScope)
        Log.i(TAG, "Server configuration change listener started")

        // Run validation tests in debug mode
        if (BuildConfig.DEBUG) {
            lifecycleScope.launch(Dispatchers.IO) {
                val result = BasicValidator.runAllValidations()
                Log.i("MainActivity", "Validation completed: ${result.passCount}/${result.totalCount} tests passed")
                if (!result.allPassed) {
                    Log.w("MainActivity", "Some validation tests failed!")
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()

        // Re-check authentication when returning from AuthWebViewActivity
        lifecycleScope.launch(Dispatchers.IO) {
            val tokenStorage = SecureTokenStorage(this@MainActivity)
            if (tokenStorage.hasToken()) {
                // Token exists, ensure we're showing main app content
                if (mainViewModel.isInitialized.value != true) {
                    checkAuthentication()
                }
            }
        }

        Log.d("MainActivity", "App resumed - stopping background wake word service")
        // When app is open, always stop background wake word service
        stopWakeWordService()

        // Start in-app wake word detection if wake word mode is enabled
        if (AppSettings.getActivationMethod(this) == AppSettings.ActivationMethod.WAKE_WORD && speech != null) {
            Log.d("MainActivity", "Starting in-app wake word detection")
            wakeWordDetector?.startListening()
        }

        // Phase 4 (T060): Reconnect WebSocket on foreground return
        lifecycleScope.launch(Dispatchers.IO) {
            reconnectWebSocketIfNeeded()
        }

        // CRITICAL FIX: Sync workspaces after returning from OAuth login
        // The workspace sync in initializeMainApp() gets cancelled when activity goes to background
        // during OAuth, so we retry here in onResume() which is called AFTER returning from browser
        lifecycleScope.launch(Dispatchers.IO) {
            syncWorkspacesIfNeeded()
        }
    }

    /**
     * Reconnect WebSocket when app returns to foreground
     *
     * **Phase 4 (T060)**: Restores WebSocket connection after app was backgrounded.
     * Only reconnects if user is authenticated and has an active workspace.
     */
    private suspend fun reconnectWebSocketIfNeeded() {
        try {
            // Check if user is authenticated
            val oidcTokenStorage = OidcTokenStorage(this)
            if (!oidcTokenStorage.isAuthenticated()) {
                Log.d(TAG, "Skipping WebSocket reconnect: User not authenticated")
                return
            }

            // Get current workspace (this would typically come from workspace selection state)
            // For now, we'll fetch from shared preferences or user profile
            // TODO: Integrate with workspace selection logic when available
            val workspaceId = currentWorkspaceId ?: run {
                Log.d(TAG, "Skipping WebSocket reconnect: No workspace selected")
                return
            }

            // Get fresh access token using injected manager with dynamic URL resolution
            val jwtToken = oidcTokenRefreshManager.performActionWithFreshTokens() ?: run {
                Log.e(TAG, "Failed to get fresh access token for WebSocket reconnect")
                return
            }

            // Connect WebSocket
            Log.i(TAG, "Reconnecting WebSocket for workspace: $workspaceId")
            notificationWebSocketService.connect(jwtToken, workspaceId)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to reconnect WebSocket", e)
        }
    }

    /**
     * Sync workspaces if needed (called in onResume after OAuth return)
     *
     * This fixes the issue where workspace sync in initializeMainApp() gets cancelled
     * when MainActivity goes to background during OAuth login flow.
     *
     * After successful workspace sync, triggers device registration for FCM push notifications.
     */
    private suspend fun syncWorkspacesIfNeeded() {
        try {
            // Check if user is authenticated
            val oidcTokenStorage = OidcTokenStorage(this)
            if (!oidcTokenStorage.isAuthenticated()) {
                Log.d(TAG, "User not authenticated, skipping workspace sync")
                return
            }

            Log.d(TAG, "onResume: Checking if workspace sync is needed")

            // CRITICAL FIX: Extract user ID from AuthState and save to AppSettings
            // This ensures WorkspaceManager.identifyDefaultWorkspace() can find personal workspace
            val authState = oidcTokenStorage.loadAuthState()
            if (authState != null) {
                Log.d(TAG, "onResume: Extracting user ID from AuthState: ${authState.userId}")
                AppSettings.setCurrentUserId(applicationContext, authState.userId)
                AppSettings.setCurrentUsername(applicationContext, authState.userName)
                Log.i(TAG, "onResume: Saved user ID to AppSettings: ${authState.userId} (${authState.userName})")
            } else {
                Log.w(TAG, "onResume: No AuthState available, cannot extract user ID")
            }

            // Get WorkspaceRepository via Hilt EntryPoint
            val entryPoint = dagger.hilt.android.EntryPointAccessors.fromApplication(
                applicationContext,
                DaylinkApplication.WorkspaceRepositoryEntryPoint::class.java
            )
            val workspaceRepository = entryPoint.workspaceRepository()

            // Check if we have any cached workspaces
            val localWorkspaces = workspaceRepository.observeWorkspaces().first()
            val forceSync = AppSettings.shouldForceWorkspaceSync(applicationContext)

            Log.d("DAYLINK_DEBUG", "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
            Log.d("DAYLINK_DEBUG", "🔄 MainActivity.onResume() - Workspace Sync Check")
            Log.d("DAYLINK_DEBUG", "Cached workspaces count: ${localWorkspaces.size}")
            localWorkspaces.forEachIndexed { index, ws ->
                Log.d("DAYLINK_DEBUG", "  Local Workspace $index: ID=${ws.id}, Name='${ws.name}', Owner=${ws.ownerId}")
            }
            Log.d("DAYLINK_DEBUG", "Force sync flag: $forceSync")
            Log.d("DAYLINK_DEBUG", "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")

            if (localWorkspaces.isEmpty() || forceSync) {
                if (forceSync) {
                    Log.i(TAG, "onResume: Force workspace sync flag set (after logout/server change), deleting old workspaces and syncing from new server...")

                    // CRITICAL: Delete all existing workspaces BEFORE syncing from new server
                    // This prevents stale data from old server mixing with new server data
                    if (localWorkspaces.isNotEmpty()) {
                        Log.d("DAYLINK_DEBUG", "🗑️ onResume: Deleting ${localWorkspaces.size} existing workspaces before force sync")
                        try {
                            (application as DaylinkApplication).database.workspaceDao().deleteAll()
                            Log.i(TAG, "onResume: ✅ Deleted all existing workspaces before sync")
                        } catch (e: Exception) {
                            Log.e(TAG, "onResume: Failed to delete existing workspaces: ${e.message}", e)
                        }
                    }
                } else {
                    Log.i(TAG, "onResume: No workspaces cached, syncing workspaces from server...")
                }

                // Trigger workspace sync
                Log.d("DAYLINK_DEBUG", "⏳ onResume: Calling workspaceRepository.syncWorkspaces()...")
                when (val result = workspaceRepository.syncWorkspaces()) {
                    is com.daylink.app.util.ApiResult.Success -> {
                        Log.i(TAG, "✅ Workspaces synced in onResume")
                        Log.d("DAYLINK_DEBUG", "✅ onResume: Workspace sync completed successfully")

                        // Clear force sync flag after successful sync
                        if (forceSync) {
                            AppSettings.setForceWorkspaceSync(applicationContext, false)
                            Log.d(TAG, "onResume: Force workspace sync flag cleared")
                        }

                        // Get the synced workspaces and identify personal workspace
                        val syncedWorkspaces = workspaceRepository.observeWorkspaces().first()
                        Log.d("DAYLINK_DEBUG", "📋 onResume: After sync, local database has ${syncedWorkspaces.size} workspaces")
                        syncedWorkspaces.forEachIndexed { index, ws ->
                            Log.d("DAYLINK_DEBUG", "  Synced Workspace $index: ID=${ws.id}, Name='${ws.name}', Owner=${ws.ownerId}")
                        }
                        if (syncedWorkspaces.isNotEmpty()) {
                            // Get current user ID to identify personal workspace
                            val currentUserId = AppSettings.getCurrentUserId(applicationContext)

                            // Identify personal workspace (using is_personal flag or ownerId == currentUserId)
                            val workspace = if (currentUserId != null) {
                                workspaceManager.identifyDefaultWorkspace(syncedWorkspaces, currentUserId)
                            } else {
                                // Fallback to first workspace if user ID not available
                                Log.w(TAG, "No current user ID available, falling back to first workspace")
                                syncedWorkspaces.firstOrNull()
                            }

                            if (workspace != null) {
                                Log.i(TAG, "Setting active workspace: ${workspace.name} (ID: ${workspace.id})")

                                // Set as active workspace - MUST use WorkspaceManager to update StateFlow
                                // This ensures WorkspaceManager.currentWorkspaceId StateFlow is updated
                                // so that device registration gets the correct workspace ID
                                workspaceManager.setCurrentWorkspaceId(workspace.id)

                                // CRITICAL FIX: Register device for FCM push notifications after workspace sync
                                // This ensures we have a workspace ID when registering the device
                                Log.d(TAG, "Workspace synced, triggering device registration...")
                                registerDeviceAfterWorkspaceSync()

                                // Sync advanced notification filters from backend
                                try {
                                    val filterEntryPoint = dagger.hilt.android.EntryPointAccessors.fromApplication(
                                        applicationContext,
                                        DaylinkApplication.AdvancedNotificationFilterEntryPoint::class.java
                                    )
                                    val advancedFilterRepo = filterEntryPoint.advancedNotificationFilterRepository()
                                    val syncedCount = advancedFilterRepo.syncFiltersFromBackend(workspace.id)
                                    Log.i(TAG, "✅ Synced $syncedCount advanced notification filters after login")
                                } catch (e: Exception) {
                                    Log.e(TAG, "Failed to sync advanced notification filters after login: ${e.message}", e)
                                }
                            } else {
                                Log.w(TAG, "Failed to identify workspace")
                            }
                        } else {
                            Log.w(TAG, "No workspaces available after sync in onResume")
                        }
                    }
                    is com.daylink.app.util.ApiResult.Error -> {
                        Log.e(TAG, "❌ Failed to sync workspaces in onResume: ${result.message}")
                    }
                    is com.daylink.app.util.ApiResult.NetworkError -> {
                        Log.e(TAG, "❌ Network error syncing workspaces in onResume")
                    }
                }
            } else {
                Log.d(TAG, "onResume: Workspaces already cached (${localWorkspaces.size} found), skipping sync")

                // Workspace already exists, but we should still ensure device is registered
                // (in case this is a fresh login or FCM token was stale)
                registerDeviceAfterWorkspaceSync()

                // Sync advanced notification filters from backend for cached personal workspace
                if (localWorkspaces.isNotEmpty()) {
                    try {
                        // Get current user ID to identify personal workspace
                        val currentUserId = AppSettings.getCurrentUserId(applicationContext)

                        // Identify personal workspace (where ownerId == currentUserId)
                        val workspace = if (currentUserId != null) {
                            workspaceManager.identifyDefaultWorkspace(localWorkspaces, currentUserId)
                        } else {
                            // Fallback to first workspace if user ID not available
                            Log.w(TAG, "No current user ID available, falling back to first workspace")
                            localWorkspaces.firstOrNull()
                        }

                        if (workspace != null) {
                            val filterEntryPoint = dagger.hilt.android.EntryPointAccessors.fromApplication(
                                applicationContext,
                                DaylinkApplication.AdvancedNotificationFilterEntryPoint::class.java
                            )
                            val advancedFilterRepo = filterEntryPoint.advancedNotificationFilterRepository()
                            val syncedCount = advancedFilterRepo.syncFiltersFromBackend(workspace.id)
                            Log.i(TAG, "✅ Synced $syncedCount advanced notification filters (cached workspace)")
                        } else {
                            Log.w(TAG, "Failed to identify workspace for filter sync")
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "Failed to sync advanced notification filters: ${e.message}", e)
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error during workspace sync in onResume: ${e.message}", e)
        }
    }

    /**
     * Register device for FCM push notifications after workspace sync completes.
     *
     * **CRITICAL FIX**: This is called AFTER workspace sync to ensure we have a workspace ID.
     * Previously, device registration was attempted in OidcCallbackActivity before workspace
     * sync, causing registration to fail with "No workspace selected".
     *
     * **Flow**:
     * 1. Workspace sync completes in syncWorkspacesIfNeeded()
     * 2. WorkspacePreferences.setCurrentWorkspaceId() sets active workspace
     * 3. This function registers device with the active workspace ID
     * 4. DeviceRegistrationManager can now successfully register with backend
     * 5. After device registration, trigger installed apps sync
     */
    private fun registerDeviceAfterWorkspaceSync() {
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                Log.d(TAG, "Post-workspace-sync: Triggering device registration")

                // Get DeviceRegistrationManager via Hilt EntryPoint
                val entryPoint = dagger.hilt.android.EntryPointAccessors.fromApplication(
                    applicationContext,
                    DaylinkApplication.DeviceRegistrationEntryPoint::class.java
                )
                val deviceRegistrationManager = entryPoint.deviceRegistrationManager()

                // Register device (will use current workspace ID from WorkspaceManager)
                val result = deviceRegistrationManager.registerDevice()

                result.fold(
                    onSuccess = {
                        Log.i(TAG, "✅ Device registration successful after workspace sync")
                        com.google.firebase.crashlytics.FirebaseCrashlytics.getInstance()
                            .log("Device registered successfully after workspace sync")
                    },
                    onFailure = { error ->
                        Log.w(TAG, "⚠️ Device registration failed after workspace sync: ${error.message}")
                        com.google.firebase.crashlytics.FirebaseCrashlytics.getInstance()
                            .log("Device registration failed: ${error.message}")
                        com.google.firebase.crashlytics.FirebaseCrashlytics.getInstance()
                            .recordException(error)
                    }
                )

                // FIX ISSUE 2: Always trigger installed apps sync regardless of device registration success
                // Even if device registration fails, we still want to sync installed apps so backend
                // has accurate app metadata for notification filtering when registration eventually succeeds
                Log.d(TAG, "Triggering installed apps sync after workspace sync (regardless of device registration result)")
                syncInstalledAppsOnLogin()

                // CRITICAL FIX: Schedule periodic InstalledAppsSyncWorker AFTER workspace is set
                // This prevents race condition where worker runs before workspace ID is available
                schedulePeriodicInstalledAppsSync()
            } catch (e: Exception) {
                Log.e(TAG, "Unexpected error during device registration: ${e.message}", e)
                com.google.firebase.crashlytics.FirebaseCrashlytics.getInstance()
                    .log("Unexpected device registration error")
                com.google.firebase.crashlytics.FirebaseCrashlytics.getInstance()
                    .recordException(e)
            }
        }
    }

    /**
     * Sync installed apps to backend after login
     *
     * **Purpose**: Trigger one-time installed apps sync after successful login.
     * This ensures the backend has the latest list of installed apps for notification filtering.
     *
     * **Workflow**:
     * 1. Validate workspace ID is available
     * 2. Enqueues one-time WorkManager work request
     * 3. InstalledAppsSyncWorker extracts apps and syncs to backend
     * 4. Backend updates installed apps for this device
     *
     * **Non-Blocking**: Runs in background via WorkManager, doesn't block login flow.
     *
     * **Error Handling**: WorkManager handles retries automatically on network failures.
     */
    private fun syncInstalledAppsOnLogin() {
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                // FIX ISSUE 3: Validate workspace ID is available before enqueueing worker
                val workspaceId = AppSettings.getCurrentWorkspaceId(applicationContext)
                if (workspaceId.isNullOrEmpty()) {
                    Log.e(TAG, "Cannot sync installed apps: No workspace ID available")
                    return@launch
                }

                Log.d(TAG, "Enqueuing installed apps sync for workspace: $workspaceId")

                // Create one-time work request with network constraint
                val workRequest = androidx.work.OneTimeWorkRequestBuilder<com.daylink.app.workers.InstalledAppsSyncWorker>()
                    .setConstraints(
                        androidx.work.Constraints.Builder()
                            .setRequiredNetworkType(androidx.work.NetworkType.CONNECTED)
                            .build()
                    )
                    .setBackoffCriteria(
                        androidx.work.BackoffPolicy.EXPONENTIAL,
                        30, // initial backoff delay (30 seconds)
                        java.util.concurrent.TimeUnit.SECONDS
                    )
                    .build()

                // Enqueue unique work (replace any existing pending sync)
                androidx.work.WorkManager.getInstance(applicationContext)
                    .enqueueUniqueWork(
                        "installed_apps_sync_login",
                        androidx.work.ExistingWorkPolicy.REPLACE,
                        workRequest
                    )

                Log.i(TAG, "✅ Enqueued installed apps sync for workspace: $workspaceId")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to enqueue installed apps sync: ${e.message}", e)
                com.google.firebase.crashlytics.FirebaseCrashlytics.getInstance()
                    .log("Failed to enqueue installed apps sync")
                com.google.firebase.crashlytics.FirebaseCrashlytics.getInstance()
                    .recordException(e)
            }
        }
    }

    override fun onPause() {
        super.onPause()
        Log.d("MainActivity", "App paused - managing wake word services")
        // Stop in-app wake word detection
        wakeWordDetector?.stopListening()
        // When app goes to background, start wake word service if wake word mode is enabled
        if (AppSettings.getActivationMethod(this) == AppSettings.ActivationMethod.WAKE_WORD) {
            Log.d("MainActivity", "Starting background wake word service")
            startWakeWordService()
        } else {
            Log.d("MainActivity", "Wake word mode disabled - not starting background service")
        }

        // Phase 4 (T060): Disconnect WebSocket when app goes to background
        Log.d(TAG, "Disconnecting WebSocket (app going to background)")
        notificationWebSocketService.disconnect()
    }

    override fun onDestroy() {
        super.onDestroy()
        tokenExpirationMonitor?.stopMonitoring()
        serverConfigChangeListener?.stopListening()
        featureFlagManager.removeListener(this) // T040: Cleanup feature flag listener
        wakeWordDetector?.stopListening()
        speech?.release()
        tts?.shutdown()
        enhancedTts?.shutdown()
        audioRoutingTts?.shutdown()

        // Unregister session expiry receiver (Bug Fix: Session Expiry Handler)
        sessionExpiryReceiver?.let {
            LocalBroadcastManager.getInstance(this).unregisterReceiver(it)
            Log.d(TAG, "Session expiry receiver unregistered")
        }
    }

    private fun handleHotwordTrigger() {
        Log.i("MainActivity", "Hotword trigger received - processing wake word activation")
        
        val localSpeech = speech
        val localTts = enhancedTts ?: tts
        
        if (localSpeech == null) {
            Log.w("MainActivity", "Speech recognizer not initialized, creating new instance")
            speech = SpeechRecognizerManager(this)
        }
        
        if (localTts == null) {
            Log.w("MainActivity", "TTS not initialized, using fallback")
        }
        
        lifecycleScope.launch {
            try {
                // Always try to respond, even if TTS is not ready
                when (localTts) {
                    is EnhancedTtsManager -> {
                        Log.d("MainActivity", "Using EnhancedTtsManager for wake word response")
                        localTts.speak("Yes, Danila?")
                    }
                    is TtsManager -> {
                        Log.d("MainActivity", "Using TtsManager for wake word response")
                        localTts.speak("Yes, Danila?")
                    }
                    else -> {
                        Log.w("MainActivity", "No TTS available for wake word response")
                    }
                }
                
                // Start listening regardless of TTS status
                withContext(Dispatchers.Main) {
                    val speechToUse = speech ?: SpeechRecognizerManager(this@MainActivity)
                    Log.d("MainActivity", "Starting speech recognition after wake word")
                    
                    speechToUse.startListening { command ->
                        Log.d("MainActivity", "Speech recognition result: $command")
                        if (!command.isNullOrBlank()) {
                            when (localTts) {
                                is EnhancedTtsManager -> localTts.speak("You said: $command")
                                is TtsManager -> localTts.speak("You said: $command")
                                else -> Log.w("MainActivity", "No TTS available for command response")
                            }
                        } else {
                            when (localTts) {
                                is EnhancedTtsManager -> localTts.speak("I didn't catch that.")
                                is TtsManager -> localTts.speak("I didn't catch that.")
                                else -> Log.w("MainActivity", "No TTS available for error response")
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e("MainActivity", "Error handling hotword trigger: ${e.message}")
            }
        }
    }

    private fun ensureMicPermission() {
        if (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.RECORD_AUDIO
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            micPermission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun requestBatteryOptimizationExemption() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val pm = getSystemService(POWER_SERVICE) as PowerManager
            if (!pm.isIgnoringBatteryOptimizations(packageName)) {
                val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                    data = Uri.parse("package:$packageName")
                }
                startActivity(intent)
            }
        }
    }

    private fun startWakeWordService() {
        if (AppSettings.getActivationMethod(this) == AppSettings.ActivationMethod.WAKE_WORD) {
            Log.d("MainActivity", "Starting WakeWordService for background wake word detection")
            startService(Intent(this, WakeWordService::class.java))
        } else {
            Log.d("MainActivity", "Wake word mode disabled - not starting WakeWordService")
        }
    }
    
    private fun stopWakeWordService() {
        Log.d("MainActivity", "Stopping WakeWordService")
        stopService(Intent(this, WakeWordService::class.java))
    }

    private fun checkNotificationListenerPermission() {
        if (!NotificationHelper.isNotificationServiceEnabled(this)) {
            tts?.speak("Please enable notification access for the voice assistant to work properly.")
            NotificationHelper.openNotificationListenerSettings(this)
        }
    }

    private fun initializeFCM() {
        Log.d("MainActivity", "Firebase configuration loaded - ready to activate")

        FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
            if (!task.isSuccessful) {
                Log.w("MainActivity", "Fetching FCM registration token failed", task.exception)
                return@addOnCompleteListener
            }

            val token = task.result
            Log.i("MainActivity", "FCM Token received: ${token.take(20)}...")
            Log.i("MainActivity", "FULL_FCM_TOKEN: $token")

            AppSettings.setFcmToken(this, token)

            // REMOVED: Device registration (now happens ONLY in registerDeviceAfterWorkspaceSync())
            // This prevents race condition where device registration happens before workspace sync,
            // causing "No workspace selected" error.
            // Device registration is triggered in registerDeviceAfterWorkspaceSync() which is called
            // AFTER workspace sync completes (either in initializeMainApp or syncWorkspacesIfNeeded).
            Log.d("MainActivity", "FCM token saved. Device registration will happen after workspace sync.")
        }

        val deviceId = AppSettings.getDeviceId(this)
        Log.d("MainActivity", "Device ready for Firebase activation: $deviceId")
    }

    private fun startAllServices() {
        // Don't start wake word service here since app is opening
        // It will be started in onPause when app goes to background

        // Start media button service for Bluetooth headset handling
        startService(Intent(this, MediaButtonService::class.java))

        Log.d(TAG, "All services started (wake word service will start when app goes to background)")
    }

    /**
     * PRIORITY FIX: Initialize WebSocket connection for real-time messaging
     * This should be called after authentication is confirmed
     */
    private suspend fun initializeWebSocket() {
        try {
            Log.d(TAG, "Initializing WebSocket connection...")

            // Get access token for WebSocket authentication
            val oidcTokenStorage = com.daylink.app.auth.oidc.OidcTokenStorage(this)
            val authState = oidcTokenStorage.loadAuthState()
            val accessToken = authState?.accessToken

            if (accessToken == null) {
                Log.w(TAG, "No access token available, cannot initialize WebSocket")
                return
            }

            // Get backend URL from settings
            val backendUrl = AppSettings.getServerUrl(this)
            val wsUrl = backendUrl.replace("http://", "ws://").replace("https://", "wss://")
                .removeSuffix("/") + "/ws/chat"

            Log.d(TAG, "WebSocket URL: $wsUrl")

            // Create OkHttpClient for WebSocket
            val okHttpClient = okhttp3.OkHttpClient.Builder()
                .connectTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
                .readTimeout(60, java.util.concurrent.TimeUnit.SECONDS)
                .writeTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
                .build()

            // Initialize WebSocketManager (using application scope for lifecycle)
            val wsManager = com.daylink.app.network.WebSocketManager(
                context = this@MainActivity,
                okHttpClient = okHttpClient,
                coroutineScope = lifecycleScope,
                networkMonitor = networkMonitor
            )

            // Connect to WebSocket
            wsManager.connect(wsUrl, accessToken)

            Log.i(TAG, "WebSocket connection initiated successfully")

        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize WebSocket: ${e.message}", e)
        }
    }

    /**
     * Schedule periodic InstalledAppsSyncWorker (24-hour interval).
     *
     * **Purpose**: Schedule background worker to sync installed apps every 24 hours.
     * MUST be called AFTER workspace sync completes to prevent race condition.
     *
     * **Fix for Race Condition**:
     * Previously scheduled in DaylinkApplication.onCreate(), which caused worker to run
     * before MainActivity set the workspace ID, resulting in "No workspace ID available" errors.
     * Now scheduled after workspace sync completes in registerDeviceAfterWorkspaceSync().
     *
     * **Scheduling Strategy**:
     * - Uses KEEP policy to avoid duplicate scheduling
     * - If worker already scheduled, keeps existing schedule
     * - Safe to call multiple times (idempotent)
     *
     * **Worker Behavior**:
     * - Runs every 24 hours when network is available
     * - Exponential backoff on failures (30s, 60s, 120s)
     * - Foreground service notification on Android 12+
     */
    private fun schedulePeriodicInstalledAppsSync() {
        try {
            Log.d(TAG, "Scheduling periodic InstalledAppsSyncWorker (24-hour interval)")

            val constraints = androidx.work.Constraints.Builder()
                .setRequiredNetworkType(androidx.work.NetworkType.CONNECTED)
                .build()

            val periodicSyncWork = androidx.work.PeriodicWorkRequestBuilder<
                com.daylink.app.workers.InstalledAppsSyncWorker>(
                24, // repeat interval (24 hours)
                java.util.concurrent.TimeUnit.HOURS
            )
                .setConstraints(constraints)
                .setBackoffCriteria(
                    androidx.work.BackoffPolicy.EXPONENTIAL,
                    30, // initial backoff delay (30 seconds)
                    java.util.concurrent.TimeUnit.SECONDS
                )
                .build()

            androidx.work.WorkManager.getInstance(applicationContext)
                .enqueueUniquePeriodicWork(
                    com.daylink.app.workers.InstalledAppsSyncWorker.WORK_NAME,
                    androidx.work.ExistingPeriodicWorkPolicy.KEEP, // keep existing if already scheduled
                    periodicSyncWork
                )

            Log.i(TAG, "✅ InstalledAppsSyncWorker scheduled successfully (24-hour interval, exponential backoff 30s→60s→120s)")
        } catch (e: Exception) {
            Log.e(TAG, "❌ Failed to schedule InstalledAppsSyncWorker: ${e.message}", e)
            com.google.firebase.crashlytics.FirebaseCrashlytics.getInstance()
                .log("Failed to schedule periodic installed apps sync")
            com.google.firebase.crashlytics.FirebaseCrashlytics.getInstance()
                .recordException(e)
        }
    }

    /**
     * T097: Handle deep link navigation (daylink://task/{id}, daylink://project/{id}, daylink://issue/{id})
     * Called from onCreate and onNewIntent to support notification deep links
     */
    private fun handleDeepLink(intent: Intent?) {
        val data = intent?.data
        if (data == null || data.scheme != "daylink") {
            Log.d(TAG, "No deep link or invalid scheme")
            return
        }

        Log.i(TAG, "Deep link received: $data")

        val host = data.host
        val path = data.path ?: ""
        val id = path.removePrefix("/")

        if (id.isEmpty()) {
            Log.w(TAG, "Deep link missing ID: $data")
            return
        }

        // Store deep link for navigation after authentication
        when (host) {
            "task" -> {
                Log.i(TAG, "Deep link to task: $id")
                // Navigate to task detail screen
                // Will be handled by Navigation Compose after main app initializes
                mainViewModel.setPendingDeepLink("daylink://task/$id")
            }
            "project" -> {
                Log.i(TAG, "Deep link to project: $id")
                mainViewModel.setPendingDeepLink("daylink://project/$id")
            }
            "issue" -> {
                Log.i(TAG, "Deep link to issue: $id")
                mainViewModel.setPendingDeepLink("daylink://issue/$id")
            }
            else -> {
                Log.w(TAG, "Unknown deep link host: $host")
            }
        }
    }

    companion object {
        private const val TAG = "MainActivity"
    }
}
