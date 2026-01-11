// app/src/main/java/com/daylink/app/DaylinkApplication.kt
package com.daylink.app

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.os.Build
import android.service.notification.NotificationListenerService
import android.util.Log
import com.daylink.app.auth.AuthenticationManager
import com.daylink.app.data.AppDatabase
import com.daylink.app.data.config.WorkspaceManager
import com.daylink.app.data.repository.WorkspaceRepository
import com.daylink.app.network.RetrofitClient
import com.daylink.app.repository.ChatRepository
import com.daylink.app.util.ApiResult
import com.daylink.app.util.NotificationChannels
import com.google.firebase.crashlytics.FirebaseCrashlytics
import androidx.work.Configuration
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

@HiltAndroidApp
class DaylinkApplication : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: androidx.hilt.work.HiltWorkerFactory

    val database by lazy { AppDatabase.get(this) }
    val authenticationManager by lazy {
        AuthenticationManager(this, database.userDao())
    }
    val chatRepository by lazy {
        ChatRepository(
            messageDao = database.messageDao(),
            chatDao = database.chatDao(),
            chatMessageDao = database.chatMessageDao(),
            authManager = authenticationManager,
            api = RetrofitClient.getApiService(this)
        )
    }

    /**
     * WorkspaceManager accessor for logout cleanup.
     *
     * Provides access to the Hilt-injected WorkspaceManager singleton from non-Hilt
     * components (like SettingsScreen composable). Used by LogoutHelper to clear
     * the in-memory workspace/space state on logout.
     *
     * **Why This Exists**:
     * WorkspaceManager is a @Singleton injected via Hilt. SettingsScreen is a Composable
     * that cannot directly inject Hilt dependencies. This accessor allows LogoutHelper
     * to get the singleton and clear its state during logout.
     *
     * @return WorkspaceManager instance or null if not yet initialized
     */
    fun getWorkspaceManager(): WorkspaceManager? {
        return try {
            val entryPoint = dagger.hilt.android.EntryPointAccessors.fromApplication(
                this,
                WorkspaceManagerEntryPoint::class.java
            )
            entryPoint.workspaceManager()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to get WorkspaceManager from Hilt: ${e.message}")
            null
        }
    }

    // Application-scoped coroutine context for workspace sync
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    fun updateServerUrl(url: String) {
        val newApiService = RetrofitClient.create(this, url)
        chatRepository.updateApi(newApiService)
    }

    companion object {
        private const val TAG = "DaylinkApp"

        @Volatile
        private var INSTANCE: DaylinkApplication? = null

        fun getInstance(): DaylinkApplication {
            return INSTANCE ?: throw IllegalStateException("Application not initialized")
        }
    }

    /**
     * Provide WorkManager configuration with HiltWorkerFactory
     *
     * This overrides the default WorkManager initialization to use Hilt's worker factory,
     * enabling dependency injection in @HiltWorker annotated workers.
     *
     * Required for AppFilterSyncWorker (Feature 039) and other Hilt-based workers.
     */
    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .setMinimumLoggingLevel(android.util.Log.DEBUG)
            .build()

    override fun onCreate() {
        super.onCreate()

        // Initialize Timber for logging (before any other initialization)
        if (BuildConfig.DEBUG) {
            Timber.plant(Timber.DebugTree())
        }

        INSTANCE = this

        // Request notification listener rebind to ensure only new service is active
        // Migration fix for duplicate notification reading bug (old service was disabled but still bound)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            try {
                val oldService = ComponentName(this, com.daylink.app.services.NotificationListenerService::class.java)
                NotificationListenerService.requestRebind(oldService) // Force unbind old service
                Log.i(TAG, "Requested rebind of old NotificationListenerService to force unbind")
            } catch (e: Exception) {
                Log.w(TAG, "Failed to unbind old notification service: ${e.message}")
            }
        }

        // Initialize Firebase Crashlytics
        initializeCrashlytics()

        // Bug Fix: Create all notification channels using NotificationChannelManager (Bug 3)
        // This includes all 9 channels: chat (DM, workspace, batch), tasks, mentions, projects, issues, wake word service, background sync
        com.daylink.app.notification.NotificationChannelManager.createAllChannels(this)

        // Setup periodic sync workers (WorkManager auto-initialized with HiltWorkerFactory)
        Log.d(TAG, "Setting up WorkManager periodic sync")
        try {
            com.daylink.app.util.WorkManagerConfig.setupPeriodicSync(this)
            Log.i(TAG, "✅ WorkManager periodic sync scheduled successfully (15-minute interval)")
        } catch (e: Exception) {
            Log.e(TAG, "❌ Failed to setup periodic sync: ${e.message}", e)
        }

        // Schedule AdvancedFilterSyncWorker for periodic advanced filter sync
        Log.d(TAG, "Scheduling AdvancedFilterSyncWorker")
        try {
            scheduleAdvancedFilterSync()
            Log.i(TAG, "✅ AdvancedFilterSyncWorker scheduled successfully (15-minute periodic sync)")
        } catch (e: Exception) {
            Log.e(TAG, "❌ Failed to schedule AdvancedFilterSyncWorker: ${e.message}", e)
        }

        // REMOVED: InstalledAppsSyncWorker scheduling moved to MainActivity after workspace sync
        // This prevents race condition where worker runs before workspace ID is set
        // Worker is now scheduled in MainActivity.registerDeviceAfterWorkspaceSync()
        Log.d(TAG, "InstalledAppsSyncWorker will be scheduled after workspace sync completes")

        // T125: Schedule periodic NotificationSyncWorker (Feature 033)
        // DISABLED: NotificationSyncWorker uses legacy CapturedNotification model
        // Log.d(TAG, "Scheduling periodic NotificationSyncWorker (Feature 033)")
        // try {
        //     scheduleNotificationSync()
        //     Log.i(TAG, "✅ NotificationSyncWorker scheduled successfully (15-minute periodic sync)")
        // } catch (e: Exception) {
        //     Log.e(TAG, "❌ Failed to schedule NotificationSyncWorker: ${e.message}", e)
        // }

        // T036: Integrate workspace detection into application launch
        // This ensures personal workspace is synced on app startup if user is authenticated
        syncPersonalWorkspaceOnLaunch()

        // Start MediaButtonService so it can receive media button events
        // Note: Don't start as foreground service from Application.onCreate() to avoid permission issues
        try {
            val serviceIntent = Intent(this, com.daylink.app.service.MediaButtonService::class.java)
            startService(serviceIntent)
            Log.d(TAG, "🚀 Started MediaButtonService on app launch")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start MediaButtonService: ${e.message}")
            // Service will be started later when needed, don't crash the app
        }
    }

    /**
     * Sync personal workspace on app launch (T036: FR-016a through FR-016d).
     *
     * This method is called during Application.onCreate() to ensure authenticated users
     * have their personal workspace synced from the server on app startup. It checks:
     * 1. If server configuration exists (not default/empty)
     * 2. If user is authenticated (via OIDC or legacy AuthenticationManager)
     * 3. If local workspace count is 0 (no workspaces cached)
     * 4. Triggers workspaceRepository.syncPersonalWorkspace() if all conditions met
     *
     * **Non-Blocking**: Runs asynchronously in applicationScope, does not block app launch.
     * **Error Handling**: Logs errors to Logcat and Crashlytics (when integrated), shows error dialog.
     * **Success**: Personal workspace is cached in Room and ready for WorkspaceViewModel to use.
     *
     * Note: WorkspaceRepository is obtained via Hilt's entry point to avoid field injection issues
     * with Application classes during KSP processing.
     *
     * **OIDC Support** (Feature 029): Checks both OIDC and legacy authentication to support migration period.
     *
     * **Server Config Check**: Prevents workspace sync when server is not configured (after logout/restart).
     * This fixes timing issue where sync runs before user enters new server URL on re-login.
     */
    private fun syncPersonalWorkspaceOnLaunch() {
        Log.d(TAG, "🚀 syncPersonalWorkspaceOnLaunch() - Starting workspace sync check")
        applicationScope.launch(Dispatchers.IO) {
            try {
                // Check if server configuration is properly configured (not default/empty)
                val serverConfigDataSource = com.daylink.app.data.config.ServerConfigDataSource(this@DaylinkApplication)
                val serverConfig = serverConfigDataSource.getConfiguration()

                // For instance discovery: Check if instanceUrl is set
                // For legacy: Check if serverIp is not empty
                val isServerConfigured = if (serverConfig.usesInstanceDiscovery) {
                    !serverConfig.instanceUrl.isNullOrBlank()
                } else {
                    serverConfig.serverIp.isNotBlank()
                }

                Log.d(TAG, "Server configuration check:")
                Log.d(TAG, "  usesInstanceDiscovery: ${serverConfig.usesInstanceDiscovery}")
                if (serverConfig.usesInstanceDiscovery) {
                    Log.d(TAG, "  instanceUrl: '${serverConfig.instanceUrl}'")
                    Log.d(TAG, "  isConfigured: $isServerConfigured (instanceUrl not blank)")
                } else {
                    Log.d(TAG, "  serverIp: '${serverConfig.serverIp}'")
                    Log.d(TAG, "  isConfigured: $isServerConfigured (serverIp not blank)")
                }

                if (!isServerConfigured) {
                    Log.d(TAG, "❌ Server not configured, skipping workspace sync")
                    Log.d(TAG, "   This is expected after logout/restart before user enters server URL")
                    return@launch
                }

                Log.i(TAG, "✅ Server configured, proceeding with workspace sync check")

                // Check if user is authenticated (OIDC or legacy)
                val oidcTokenStorage = com.daylink.app.auth.oidc.OidcTokenStorage(this@DaylinkApplication)
                val authState = oidcTokenStorage.loadAuthState()
                // Bug fix: Check refresh token expiry, not access token expiry
                // Access tokens expire after 24h but refresh tokens last 360 days
                // The app should stay logged in as long as refresh token is valid
                // (access tokens are automatically refreshed via OidcTokenRefreshManager)
                val isOidcAuthenticated = authState != null && !authState.isRefreshTokenExpired()
                val currentUser = authenticationManager.getCurrentUser()
                val isLegacyAuthenticated = currentUser != null && currentUser.isLoggedIn

                Log.d(TAG, "Authentication status - OIDC: $isOidcAuthenticated, Legacy: $isLegacyAuthenticated")

                if (!isOidcAuthenticated && !isLegacyAuthenticated) {
                    Log.d(TAG, "❌ User not authenticated (neither OIDC nor legacy), skipping workspace sync")
                    return@launch
                }

                Log.i(TAG, "✅ User authenticated via ${if (isOidcAuthenticated) "OIDC" else "legacy"}, checking local workspace count")

                // Get WorkspaceRepository via Hilt EntryPoint to avoid field injection
                // This prevents KSP circular dependency issues
                val workspaceRepository = try {
                    val entryPoint = dagger.hilt.android.EntryPointAccessors.fromApplication(
                        this@DaylinkApplication,
                        WorkspaceRepositoryEntryPoint::class.java
                    )
                    entryPoint.workspaceRepository()
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to get WorkspaceRepository from Hilt: ${e.message}")
                    return@launch
                }

                // Check local workspace count (non-blocking Flow.first())
                val localWorkspaces = workspaceRepository.observeWorkspaces().first()
                val localWorkspaceCount = localWorkspaces.size
                val forceSync = com.daylink.app.settings.AppSettings.shouldForceWorkspaceSync(this@DaylinkApplication)

                Log.d("DAYLINK_DEBUG", "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
                Log.d("DAYLINK_DEBUG", "🔄 DaylinkApplication.syncPersonalWorkspaceOnLaunch() - Workspace Sync Check")
                Log.d("DAYLINK_DEBUG", "Cached workspaces count: $localWorkspaceCount")
                localWorkspaces.forEachIndexed { index, ws ->
                    Log.d("DAYLINK_DEBUG", "  Local Workspace $index: ID=${ws.id}, Name='${ws.name}', Owner=${ws.ownerId}")
                }
                Log.d("DAYLINK_DEBUG", "Force sync flag: $forceSync")
                Log.d("DAYLINK_DEBUG", "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")

                if (localWorkspaceCount == 0 || forceSync) {
                    if (forceSync) {
                        Log.i(TAG, "Force workspace sync flag set (after logout/server change), deleting old workspaces and syncing from new server...")

                        // CRITICAL: Delete all existing workspaces BEFORE syncing from new server
                        // This prevents stale data from old server mixing with new server data
                        if (localWorkspaceCount > 0) {
                            Log.d("DAYLINK_DEBUG", "🗑️ Deleting $localWorkspaceCount existing workspaces before force sync")
                            try {
                                database.workspaceDao().deleteAll()
                                Log.i(TAG, "✅ Deleted all existing workspaces before sync")
                            } catch (e: Exception) {
                                Log.e(TAG, "Failed to delete existing workspaces: ${e.message}", e)
                                logException(e, "Failed to delete workspaces during force sync")
                            }
                        }
                    } else {
                        Log.d(TAG, "No local workspaces found, syncing all workspaces from server")
                    }

                    // Trigger all workspaces sync (syncs both owned and member workspaces)
                    Log.d("DAYLINK_DEBUG", "⏳ Calling workspaceRepository.syncWorkspaces()...")
                    when (val result = workspaceRepository.syncWorkspaces()) {
                        is ApiResult.Success -> {
                            Log.d(TAG, "✅ All workspaces synced successfully")
                            Log.d("DAYLINK_DEBUG", "✅ Workspace sync completed successfully")

                            // Clear force sync flag after successful sync
                            if (forceSync) {
                                com.daylink.app.settings.AppSettings.setForceWorkspaceSync(this@DaylinkApplication, false)
                                Log.d(TAG, "Force workspace sync flag cleared")
                            }

                            // Get the first workspace for caching (if any)
                            val syncedWorkspaces = workspaceRepository.observeWorkspaces().first()
                            Log.d("DAYLINK_DEBUG", "📋 After sync, local database has ${syncedWorkspaces.size} workspaces")
                            syncedWorkspaces.forEachIndexed { index, ws ->
                                Log.d("DAYLINK_DEBUG", "  Synced Workspace $index: ID=${ws.id}, Name='${ws.name}', Owner=${ws.ownerId}")
                            }
                            if (syncedWorkspaces.isNotEmpty()) {
                                val firstWorkspace = syncedWorkspaces[0]

                                // Cache workspace ID for AppFilterSyncWorker
                                com.daylink.app.settings.AppSettings.setCurrentWorkspaceId(
                                    this@DaylinkApplication,
                                    firstWorkspace.id
                                )
                                Log.d(TAG, "Cached workspace ID: ${firstWorkspace.id}")

                                // Sync advanced notification filters from backend
                                try {
                                    val filterEntryPoint = dagger.hilt.android.EntryPointAccessors.fromApplication(
                                        this@DaylinkApplication,
                                        WorkspaceRepositoryEntryPoint::class.java
                                    )
                                    val advancedFilterRepo = filterEntryPoint.advancedNotificationFilterRepository()
                                    val syncedCount = advancedFilterRepo.syncFiltersFromBackend(firstWorkspace.id)
                                    Log.i(TAG, "✅ Synced $syncedCount advanced notification filters from backend")
                                } catch (e: Exception) {
                                    Log.e(TAG, "Failed to sync advanced notification filters: ${e.message}", e)
                                }
                            }
                        }
                        is ApiResult.Error -> {
                            val errorMsg = "Failed to sync workspaces: ${result.message}"
                            Log.e(TAG, "❌ $errorMsg")
                            logException(Exception(errorMsg), "Workspace sync failed on app launch")
                            // TODO: Show error dialog to user (optional, per T036 acceptance criteria)
                        }
                        is ApiResult.NetworkError -> {
                            Log.e(TAG, "❌ Network error syncing workspaces (offline)")
                            // Network errors are expected in offline mode, don't crash
                        }
                    }
                } else {
                    Log.d(TAG, "Local workspaces already exist ($localWorkspaceCount), skipping sync")

                    // Cache the first workspace ID even if already synced
                    if (localWorkspaces.isNotEmpty()) {
                        val firstWorkspace = localWorkspaces[0]
                        com.daylink.app.settings.AppSettings.setCurrentWorkspaceId(
                            this@DaylinkApplication,
                            firstWorkspace.id
                        )
                        Log.d(TAG, "Cached workspace ID from existing workspace: ${firstWorkspace.id}")

                        // Sync advanced notification filters from backend
                        try {
                            val entryPoint = dagger.hilt.android.EntryPointAccessors.fromApplication(
                                this@DaylinkApplication,
                                WorkspaceRepositoryEntryPoint::class.java
                            )
                            val advancedFilterRepo = entryPoint.advancedNotificationFilterRepository()
                            val syncedCount = advancedFilterRepo.syncFiltersFromBackend(firstWorkspace.id)
                            Log.i(TAG, "✅ Synced $syncedCount advanced notification filters from backend (existing workspace)")
                        } catch (e: Exception) {
                            Log.e(TAG, "Failed to sync advanced notification filters: ${e.message}", e)
                        }
                    }
                }
            } catch (e: Exception) {
                val errorMsg = "Exception during workspace sync on launch: ${e.message}"
                Log.e(TAG, errorMsg, e)
                logException(e, errorMsg)
                // Don't crash the app, just log the error
            }
        }
    }

    /**
     * Initialize Firebase Crashlytics with production-ready settings
     *
     * Features:
     * - Disabled in debug builds (privacy and performance)
     * - Custom keys for app version tracking
     * - User ID tracking (privacy-aware, only in production)
     * - Automatic uncaught exception handling
     */
    private fun initializeCrashlytics() {
        try {
            val crashlytics = FirebaseCrashlytics.getInstance()

            // Enable only in release builds for privacy and performance
            val isDebug = BuildConfig.DEBUG
            crashlytics.setCrashlyticsCollectionEnabled(!isDebug)

            if (!isDebug) {
                // Set custom keys for better debugging context
                crashlytics.setCustomKey("app_version", BuildConfig.VERSION_NAME)
                crashlytics.setCustomKey("app_version_code", BuildConfig.VERSION_CODE)
                crashlytics.setCustomKey("build_type", "release")

                Log.i(TAG, "Firebase Crashlytics initialized successfully (release mode)")
            } else {
                Log.d(TAG, "Firebase Crashlytics disabled in debug mode")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize Firebase Crashlytics: ${e.message}", e)
            // Don't crash the app if Crashlytics initialization fails
        }
    }

    /**
     * Set user ID for Crashlytics tracking (privacy-aware)
     * Call this after successful authentication
     *
     * @param userId User UUID from authentication system
     */
    fun setCrashlyticsUserId(userId: String) {
        try {
            if (!BuildConfig.DEBUG) {
                FirebaseCrashlytics.getInstance().setUserId(userId)
                Log.d(TAG, "Crashlytics user ID set: ${userId.takeLast(8)}...") // Log last 8 chars only
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to set Crashlytics user ID: ${e.message}", e)
        }
    }

    /**
     * Log non-fatal exception to Crashlytics
     * Use this for important errors that don't crash the app but need tracking
     *
     * @param exception Exception to log
     * @param message Optional context message
     */
    fun logException(exception: Exception, message: String? = null) {
        try {
            if (!BuildConfig.DEBUG) {
                val crashlytics = FirebaseCrashlytics.getInstance()
                message?.let { crashlytics.log(it) }
                crashlytics.recordException(exception)
                Log.e(TAG, "Exception logged to Crashlytics: ${message ?: exception.message}", exception)
            } else {
                Log.e(TAG, "Exception (debug mode, not logged to Crashlytics): ${message ?: exception.message}", exception)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to log exception to Crashlytics: ${e.message}", e)
        }
    }

    /**
     * Schedule periodic NotificationSyncWorker (T125 - Feature 033)
     *
     * DISABLED: NotificationSyncWorker uses legacy CapturedNotification model from Feature 030
     *
     * Schedules WorkManager periodic work request to run every 15 minutes.
     * Syncs pending notifications to backend when network is available.
     *
     * **Constraints**:
     * - Network: CONNECTED (requires internet connection)
     * - Battery: Not in low battery mode (optional)
     *
     * **Behavior**:
     * - Work runs every 15 minutes when app is active
     * - Automatically retries on connectivity restoration
     * - Uses unique work name to avoid duplicate scheduling
     *
     * **Work Policy**:
     * - KEEP: If periodic work already exists, keep it (don't reschedule)
     */
    /*
    private fun scheduleNotificationSync() {
        val constraints = androidx.work.Constraints.Builder()
            .setRequiredNetworkType(androidx.work.NetworkType.CONNECTED)
            .build()

        val periodicSyncWork = androidx.work.PeriodicWorkRequestBuilder<
            com.daylink.app.service.NotificationSyncWorker>(
            15, // repeat interval
            java.util.concurrent.TimeUnit.MINUTES
        )
            .setConstraints(constraints)
            .build()

        androidx.work.WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "NotificationSync_Feature033", // unique work name
            androidx.work.ExistingPeriodicWorkPolicy.KEEP, // keep existing if already scheduled
            periodicSyncWork
        )

        Log.d(TAG, "Scheduled periodic NotificationSyncWorker (15-minute interval)")
    }
    */

    /**
     * Schedule daily 7-day retention cleanup (T123 - Feature 033)
     *
     * Schedules WorkManager periodic work request to run daily at midnight.
     * Deletes synced notifications older than 7 days (FR-045).
     *
     * **Constraints**:
     * - None (runs even offline, only needs database access)
     *
     * **Behavior**:
     * - Work runs once per day (24-hour interval)
     * - Deletes notifications with syncStatus = 'synced' AND syncedAt < (now - 7 days)
     * - Uses unique work name to avoid duplicate scheduling
     */
    private fun scheduleRetentionCleanup() {
        // TODO: Create RetentionCleanupWorker if needed
        // For now, this can be handled by NotificationSyncWorker or a dedicated worker
        Log.d(TAG, "Retention cleanup scheduling deferred - implement RetentionCleanupWorker if needed")
    }

    /**
     * Schedule periodic AdvancedFilterSyncWorker
     *
     * Schedules WorkManager periodic work request to run every 15 minutes.
     * Syncs advanced notification filters from backend to local database.
     *
     * **Constraints**:
     * - Network: CONNECTED (requires internet connection)
     *
     * **Behavior**:
     * - Work runs every 15 minutes when app is active and network available
     * - Automatically retries on connectivity restoration
     * - Uses unique work name to avoid duplicate scheduling
     * - Exponential backoff: 2s, 4s, 8s on network failures
     *
     * **Work Policy**:
     * - KEEP: If periodic work already exists, keep it (don't reschedule)
     *
     * **Sync Interval**: 15-minute interval (suitable for infrequent filter changes)
     */
    private fun scheduleAdvancedFilterSync() {
        val constraints = androidx.work.Constraints.Builder()
            .setRequiredNetworkType(androidx.work.NetworkType.CONNECTED)
            .build()

        val periodicSyncWork = androidx.work.PeriodicWorkRequestBuilder<
            com.daylink.app.workers.AdvancedFilterSyncWorker>(
            15, // repeat interval (15 minutes)
            java.util.concurrent.TimeUnit.MINUTES
        )
            .setConstraints(constraints)
            .setBackoffCriteria(
                androidx.work.BackoffPolicy.EXPONENTIAL,
                2, // initial backoff delay (2 seconds)
                java.util.concurrent.TimeUnit.SECONDS
            )
            .build()

        androidx.work.WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            com.daylink.app.workers.AdvancedFilterSyncWorker.WORK_NAME,
            androidx.work.ExistingPeriodicWorkPolicy.KEEP, // keep existing if already scheduled
            periodicSyncWork
        )

        Log.d(TAG, "Scheduled periodic AdvancedFilterSyncWorker (15-minute interval, exponential backoff 2s→4s→8s)")
    }

    // REMOVED: scheduleInstalledAppsSync() - Dead code
    // This method was replaced by MainActivity.schedulePeriodicInstalledAppsSync()
    // to fix race condition where worker runs before workspace ID is set.
    // Scheduling now happens in MainActivity.registerDeviceAfterWorkspaceSync()
    // after workspace sync completes.

    /**
     * Hilt EntryPoint for accessing WorkspaceRepository from Application class.
     * This avoids field injection issues during KSP processing.
     */
    @dagger.hilt.EntryPoint
    @dagger.hilt.InstallIn(dagger.hilt.components.SingletonComponent::class)
    interface WorkspaceRepositoryEntryPoint {
        fun workspaceRepository(): WorkspaceRepository
        fun advancedNotificationFilterRepository(): com.daylink.app.data.repository.AdvancedNotificationFilterRepository
    }

    /**
     * Hilt EntryPoint for accessing DeviceRegistrationManager from Activity class.
     * This allows MainActivity to register device after workspace sync without direct injection.
     */
    @dagger.hilt.EntryPoint
    @dagger.hilt.InstallIn(dagger.hilt.components.SingletonComponent::class)
    interface DeviceRegistrationEntryPoint {
        fun deviceRegistrationManager(): com.daylink.app.services.DeviceRegistrationManager
    }

    /**
     * Hilt EntryPoint for accessing AdvancedNotificationFilterRepository from Activity class.
     * This allows MainActivity to sync filters after workspace sync/login without direct injection.
     */
    @dagger.hilt.EntryPoint
    @dagger.hilt.InstallIn(dagger.hilt.components.SingletonComponent::class)
    interface AdvancedNotificationFilterEntryPoint {
        fun advancedNotificationFilterRepository(): com.daylink.app.data.repository.AdvancedNotificationFilterRepository
    }

    /**
     * Hilt EntryPoint for accessing WorkspaceManager from Application class.
     * This allows LogoutHelper to clear the singleton's in-memory state during logout.
     *
     * **Why This Exists**:
     * WorkspaceManager is a @Singleton that holds in-memory workspace/space IDs.
     * On logout, we need to clear this state to prevent stale data when re-logging
     * with a different server. SettingsScreen cannot directly inject WorkspaceManager,
     * so we access it through this EntryPoint.
     */
    @dagger.hilt.EntryPoint
    @dagger.hilt.InstallIn(dagger.hilt.components.SingletonComponent::class)
    interface WorkspaceManagerEntryPoint {
        fun workspaceManager(): WorkspaceManager
    }

    /**
     * Hilt EntryPoint for accessing WebSocketManager from Application class.
     * This allows LogoutHelper to clear the singleton's cached state during logout.
     *
     * **Why This Exists**:
     * WebSocketManager is a @Singleton that caches connection URLs and tokens.
     * On logout, we need to clear this state to prevent stale URLs when re-logging
     * with a different server. SettingsScreen cannot directly inject WebSocketManager,
     * so we access it through this EntryPoint.
     */
    @dagger.hilt.EntryPoint
    @dagger.hilt.InstallIn(dagger.hilt.components.SingletonComponent::class)
    interface WebSocketManagerEntryPoint {
        fun webSocketManager(): com.daylink.app.network.WebSocketManager
    }

    /**
     * Get WebSocketManager accessor for logout cleanup.
     *
     * Provides access to the Hilt-injected WebSocketManager singleton from non-Hilt
     * components (like SettingsScreen composable). Used by LogoutHelper to clear
     * cached URLs and tokens on logout.
     *
     * **Why This Exists**:
     * WebSocketManager is a @Singleton injected via Hilt. SettingsScreen is a Composable
     * that cannot directly inject Hilt dependencies. This accessor allows LogoutHelper
     * to get the singleton and clear its state during logout.
     *
     * @return WebSocketManager instance or null if not yet initialized
     */
    fun getWebSocketManager(): com.daylink.app.network.WebSocketManager? {
        return try {
            val entryPoint = dagger.hilt.android.EntryPointAccessors.fromApplication(
                this,
                WebSocketManagerEntryPoint::class.java
            )
            entryPoint.webSocketManager()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to get WebSocketManager from Hilt: ${e.message}")
            null
        }
    }
}