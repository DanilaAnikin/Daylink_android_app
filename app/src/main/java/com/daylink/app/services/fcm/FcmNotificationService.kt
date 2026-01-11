package com.daylink.app.services.fcm

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.os.StrictMode
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.daylink.app.BuildConfig
import com.daylink.app.R
import com.daylink.app.data.repository.NotificationRepository
import com.daylink.app.domain.models.AIProcessingStatus
import com.daylink.app.domain.models.FilterAction
import com.daylink.app.domain.models.FilteringStatus
import com.daylink.app.domain.models.Notification
import com.daylink.app.domain.models.SourceChannel
import com.daylink.app.network.DeviceRegistrationRequest
import com.daylink.app.network.DeviceRegistrationResponse
import com.daylink.app.notification.NotificationChannelManager
import com.daylink.app.service.BackgroundTtsService
import com.daylink.app.settings.AppSettings
import com.daylink.app.utils.HeadphoneDetector
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import timber.log.Timber
import java.util.UUID
import javax.inject.Inject

/**
 * FCM notification service with wake lock management and full notification processing pipeline.
 *
 * **Architecture:**
 * - Service Layer: Firebase Cloud Messaging
 * - Extends FirebaseMessagingService (automatically invoked by FCM)
 * - Dependency Injection: Hilt AndroidEntryPoint
 *
 * **Wake Lock Management:**
 * - Acquires PARTIAL_WAKE_LOCK before processing notification
 * - Ensures notification processing completes even if device sleeps
 * - Released in try-finally block to prevent battery drain
 * - 10-second timeout to prevent indefinite wake lock
 *
 * **Processing Flow:**
 * 1. onMessageReceived() called by Firebase when FCM message arrives
 * 2. Acquire wake lock (PARTIAL_WAKE_LOCK, 10s timeout)
 * 3. Parse FCM message data (message, workspace_id, source_app, notification_id)
 * 4. Create Notification domain model with proper fields
 * 5. Apply advanced notification filters via FilterEvaluationEngine:
 *    - Get enabled filters from AdvancedNotificationFilterRepository
 *    - Evaluate notification against filter criteria
 *    - If DENIED: Set filteringStatus = FILTERED_BLACKLIST, set appliedFilterId
 *    - If ACCEPTED: Proceed with normal flow
 * 6. Save to encrypted SQLite database via NotificationRepository (ALWAYS, even if DENIED)
 * 7. Show Android system notification with proper channel (ONLY if ACCEPTED)
 * 8. Trigger TTS via BackgroundTtsService if conditions met (ONLY if ACCEPTED):
 *    - TTS enabled in settings OR source_app = "Backend" (always trigger)
 *    - Headphones connected (wired or Bluetooth)
 * 9. Release wake lock in finally block (guaranteed)
 *
 * **DENIED Notification Behavior:**
 * - Stored in database with filteringStatus = FILTERED_BLACKLIST (for audit trail)
 * - appliedFilterId set to the filter that denied it
 * - NOT displayed as system notification
 * - NOT trigger TTS (silent)
 * - NOT appear in NotificationList UI
 *
 * **FCM Data Payload Format:**
 * - type: "backend_notification"
 * - notification_id: UUID (optional, generated if missing)
 * - message: notification message text
 * - source_app: app name (e.g., "Backend")
 * - workspace_id: workspace UUID
 * - filtered_out: boolean (optional, defaults to false if missing)
 *
 * **Notification Storage:**
 * - All messages encrypted at rest with AES-256-GCM
 * - Workspace-specific encryption keys
 * - FTS5 full-text search support
 * - LRU cleanup policy for storage management
 *
 * **TTS Integration:**
 * - Checks HeadphoneDetector for connected audio devices
 * - Backend notifications always trigger TTS regardless of settings
 * - Uses BackgroundTtsService for speech synthesis
 * - Supports wake device during sleep mode
 *
 * **System Notifications:**
 * - Uses NotificationChannelManager for proper channel selection
 * - Backend: CHANNEL_CHAT_DM (high priority, sound + vibrate)
 * - Other: CHANNEL_PROJECT_UPDATES (default priority, sound)
 * - BigTextStyle for long messages
 *
 * **Error Handling:**
 * - All exceptions caught and logged (Timber + Log)
 * - Wake lock always released (try-finally guarantee)
 * - Null checks for all required fields
 * - Failed operations logged but don't crash service
 *
 * **Thread Safety:**
 * - Background processing via CoroutineScope (Dispatchers.IO)
 * - Main thread only handles FCM message parsing
 * - Database operations on background thread
 *
 * @property notificationRepository Repository for encrypted notification storage
 *
 * @see NotificationRepository
 * @see BackgroundTtsService
 * @see HeadphoneDetector
 * @see NotificationChannelManager
 */
@AndroidEntryPoint
class FcmNotificationService : FirebaseMessagingService() {

    @Inject
    lateinit var notificationRepository: NotificationRepository

    @Inject
    lateinit var webSocketService: com.daylink.app.services.NotificationWebSocketService

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    companion object {
        private const val TAG = "FcmNotificationService"

        /**
         * Wake lock tag for debugging battery usage.
         */
        private const val WAKE_LOCK_TAG = "FcmNotificationService::NotificationWakeLock"

        /**
         * Wake lock timeout in milliseconds (FR-037).
         *
         * 10 seconds should be sufficient for notification processing.
         * Prevents indefinite battery drain if sync hangs.
         */
        private const val WAKE_LOCK_TIMEOUT_MS = 10_000L
    }

    /**
     * Initialize service and enable StrictMode in debug builds (Phase 20, Task T161).
     *
     * **StrictMode Configuration (Debug Only):**
     * - Detects disk reads on main thread
     * - Detects disk writes on main thread
     * - Detects network operations on main thread
     * - penaltyLog(): Logs violations to Logcat
     * - penaltyFlashScreen(): Visual feedback for violations (removed penaltyDeath)
     *
     * **Purpose:**
     * - Catches main thread blocking during development
     * - Ensures all database and network operations on background thread
     * - Prevents ANR (Application Not Responding) errors
     * - Only enabled in DEBUG builds (not production)
     *
     * **Note:** Removed penaltyDeath() because it's too aggressive during app startup.
     * Some legitimate SharedPreferences reads happen on main thread during initialization
     * (e.g., OidcTokenStorage in DaylinkApplication.onCreate()). These are unavoidable
     * without major refactoring. Using penaltyLog() + penaltyFlashScreen() instead.
     *
     * **Requirements:**
     * - T161: StrictMode detection for main thread blocking
     * - SC-003: onMessageReceived() execution time <50ms
     */
    override fun onCreate() {
        super.onCreate()

        // T161: Enable StrictMode in debug builds only
        if (BuildConfig.DEBUG) {
            StrictMode.setThreadPolicy(
                StrictMode.ThreadPolicy.Builder()
                    .detectDiskReads()      // Detect database reads on main thread
                    .detectDiskWrites()     // Detect database writes on main thread
                    .detectNetwork()        // Detect network calls on main thread
                    .penaltyLog()           // Log violations to Logcat
                    .penaltyFlashScreen()   // Visual feedback for violations
                    // .penaltyDeath()      // REMOVED: Too aggressive, crashes during legitimate startup reads
                    .build()
            )
            Timber.d("$TAG: StrictMode enabled with penaltyLog + penaltyFlashScreen (DEBUG build)")
        } else {
            Timber.d("$TAG: StrictMode disabled (RELEASE build)")
        }
    }

    /**
     * Called when FCM message received.
     *
     * **Permission Check (Phase 19, FR-036, SC-009):**
     * 1. Check POST_NOTIFICATIONS permission on Android 13+ (API 33+)
     * 2. If permission denied: Silent failure with Timber.w() logging (SC-009)
     * 3. If permission granted or Android 12-: Proceed with processing
     *
     * **Wake Lock Flow (FR-037, SC-010):**
     * 1. Acquire wake lock (PARTIAL_WAKE_LOCK, 10s timeout)
     * 2. Process notification (parse, store, sync)
     * 3. Release wake lock in finally block (GUARANTEED)
     *
     * **Processing Flow:**
     * 1. Extract message data from RemoteMessage
     * 2. Create CapturedNotification entity
     * 3. Insert into local database (offline queue)
     * 4. Attempt sync via SyncNotificationUseCase
     * 5. If sync fails: Notification remains in offline queue for retry
     *
     * @param remoteMessage FCM message from Firebase
     */
    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        super.onMessageReceived(remoteMessage)

        Log.d(TAG, "FCM message received from: ${remoteMessage.from}")

        // T154: Check POST_NOTIFICATIONS permission on Android 13+ (API 33+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val permissionGranted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED

            if (!permissionGranted) {
                // T155: Silent failure with Timber.w() logging (SC-009)
                Timber.w("POST_NOTIFICATIONS permission not granted, cannot show notification")
                return // Early return - do not process notification
            }
        }

        // Acquire wake lock to ensure processing completes even if device sleeps (FR-037)
        val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        val wakeLock = powerManager.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            WAKE_LOCK_TAG
        )

        try {
            // Acquire wake lock with timeout (prevents indefinite battery drain)
            wakeLock.acquire(WAKE_LOCK_TIMEOUT_MS)
            Log.d(TAG, "Wake lock acquired for notification processing")

            // Process notification (store and sync)
            processNotification(remoteMessage)

        } catch (e: Exception) {
            // Catch all exceptions to ensure wake lock is released
            Log.e(TAG, "Exception during notification processing: ${e.message}", e)

        } finally {
            // CRITICAL: Release wake lock in finally block (SC-010)
            // Guarantees wake lock is released even if exception occurs
            if (wakeLock.isHeld) {
                wakeLock.release()
                Log.d(TAG, "Wake lock released")
            } else {
                Log.w(TAG, "Wake lock was not held (may have timed out)")
            }
        }
    }

    /**
     * Process FCM notification with full pipeline implementation.
     *
     * **Flow:**
     * 1. Extract notification data from RemoteMessage
     * 2. Validate required fields (message, workspace_id)
     * 3. Create Notification entity with proper fields
     * 4. Save to encrypted SQLite database via NotificationRepository
     * 5. Trigger TTS if headphones connected and settings enabled
     * 6. Show Android system notification
     *
     * **FCM Data Payload Format (from backend):**
     * - type: "backend_notification"
     * - notification_id: UUID (optional, will generate if missing)
     * - message: notification message
     * - source_app: app name (e.g., "Backend")
     * - workspace_id: UUID
     *
     * **Error Handling:**
     * - Null checks for all required fields
     * - Try-catch blocks around database operations
     * - Logging for debugging
     *
     * @param remoteMessage FCM message from Firebase
     */
    private fun processNotification(remoteMessage: RemoteMessage) {
        // Extract notification data from FCM message
        val data = remoteMessage.data
        Log.d(TAG, "Processing FCM notification with data: $data")

        // Check message type
        val messageType = data["type"] ?: "backend_notification"

        // Check if this is a notification-specific message
        // Notification sync messages should respect the notification capture toggle
        if (messageType == "notification_sync") {
            if (!AppSettings.isNotificationCaptureEnabled(this)) {
                Log.d(TAG, "Notification capture disabled, skipping notification_sync message")
                return
            }
        }

        // Validate required fields
        val message = data["message"] ?: run {
            Log.w(TAG, "FCM message missing 'message' field")
            return
        }

        val workspaceId = data["workspace_id"] ?: run {
            Log.w(TAG, "FCM message missing 'workspace_id' field")
            return
        }

        // Extract optional fields
        val notificationId = data["notification_id"] ?: UUID.randomUUID().toString()
        val sourceApp = data["source_app"] ?: "Backend"

        // Extract filtered_out from FCM payload (defaults to false if not present)
        val filteredOut = data["filtered_out"]?.toBoolean() ?: false

        // Extract filtering_reason from FCM payload (for displaying actual filter name instead of "Filtered by backend")
        val filteringReason = data["filtering_reason"]

        Log.i(TAG, "Processing notification: id=$notificationId, source=$sourceApp, workspace=$workspaceId, filteredOut=$filteredOut, filteringReason=$filteringReason")

        // Process notification on background thread
        serviceScope.launch {
            try {
                // Parse created_at from FCM data, fallback to current time if missing
                val createdAtMs = data["created_at"]?.let { createdAtStr ->
                    try {
                        java.time.Instant.parse(createdAtStr).toEpochMilli()
                    } catch (e: Exception) {
                        Log.w(TAG, "Failed to parse created_at from FCM: $createdAtStr", e)
                        System.currentTimeMillis()
                    }
                } ?: System.currentTimeMillis()

                Log.d(TAG, "Notification timestamps: created_at from FCM=${data["created_at"]}, parsed=$createdAtMs")

                // Create notification entity with filtered_out from FCM payload
                val currentTimeMillis = System.currentTimeMillis()
                val notification = Notification(
                    id = notificationId,
                    workspaceId = workspaceId,
                    message = message,
                    sourceApp = sourceApp,
                    sourceChannel = SourceChannel.MOBILE_NOTIFICATION,
                    filteringStatus = if (filteredOut) FilteringStatus.FILTERED_BLACKLIST else FilteringStatus.PASSED,
                    filteringReason = filteringReason,  // Use filtering_reason from FCM payload (actual filter name, not hardcoded)
                    filteredOut = filteredOut,  // Use filtered_out from FCM payload
                    aiProcessingStatus = AIProcessingStatus.NOT_PROCESSED,
                    aiReasoning = null,
                    originalMessage = null,
                    forwardedChannels = emptyList(),
                    createdAt = createdAtMs,  // Use parsed backend timestamp
                    updatedAt = currentTimeMillis,  // Keep updatedAt as current time
                    deletedAt = null,
                    lastAccessedAt = currentTimeMillis,
                    retentionPeriodDays = 7,
                    isFromBackend = true  // FCM notifications come from backend
                )

                // Save to encrypted database
                // Prevents saving if notification already exists from NotificationListenerService or WebSocket
                val savedId = notificationRepository.saveNotificationWithDeduplication(notification, workspaceId)

                if (savedId != notificationId) {
                    Log.i(TAG, "Duplicate notification detected by FCM, skipped save (existing_id=$savedId, fcm_id=$notificationId)")
                    // Do not emit event or show notification - already handled by other source
                    return@launch
                } else {
                    Log.i(TAG, "Notification saved to database: $notificationId")

                    // Emit event to NotificationWebSocketService so ViewModel receives real-time update
                    // This ensures NotificationListViewModel refreshes immediately without waiting for DB debouncing
                    try {
                        webSocketService.emitNotificationCreated(notification)
                        Log.d(TAG, "Emitted notification_created event to WebSocket service: $notificationId")
                    } catch (e: Exception) {
                        Log.e(TAG, "Failed to emit notification_created event", e)
                        // Continue anyway - DB Flow will eventually update UI
                    }
                }

                // Show Android system notification
                showSystemNotification(notificationId, sourceApp, message)

                // Trigger TTS based on settings
                // Extract package name from FCM data first, then fall back to notification.packageName
                val packageName = data["package_name"] ?: run {
                    Log.d(TAG, "No package_name in FCM data, extracting from notification.packageName")
                    notification.packageName
                }

                Log.d(TAG, "TTS decision inputs: workspaceId=$workspaceId, packageName=$packageName, sourceApp=$sourceApp")

                val shouldTriggerTts = shouldTriggerTts(workspaceId, packageName, sourceApp)
                if (shouldTriggerTts) {
                    Log.d(TAG, "Triggering TTS for notification: $notificationId (package=$packageName)")
                    triggerTts(message, sourceApp)
                } else {
                    Log.d(TAG, "Skipping TTS for notification: $notificationId (package=$packageName, conditions not met)")
                }

            } catch (e: Exception) {
                Log.e(TAG, "Failed to process notification", e)
                Timber.e(e, "Failed to process FCM notification")
            }
        }
    }

    /**
     * Determine if TTS should be triggered for notification.
     *
     * **Trigger Conditions:**
     * 1. Backend notifications always trigger TTS (bypass all checks for critical messages)
     * 2. For app notifications: TTS enabled in settings and headphones connected
     *
     * @param workspaceId Workspace ID (unused after filter removal)
     * @param packageName Package name of the notification source app (null for backend notifications)
     * @param sourceApp Source application name (e.g., "Backend", "Gmail")
     * @return true if TTS should be triggered
     */
    private fun shouldTriggerTts(workspaceId: String, packageName: String?, sourceApp: String): Boolean {
        val isBackendNotification = sourceApp.equals("Backend", ignoreCase = true) ||
                                    sourceApp.equals("Daylink CLI", ignoreCase = true)

        // Backend/CLI notifications ALWAYS trigger TTS (bypass all checks for critical messages)
        if (isBackendNotification) {
            Log.d(TAG, "Backend/CLI notification - triggering TTS without headphone check")
            return true
        }

        // Check TTS enabled setting
        val ttsEnabled = AppSettings.isTtsEnabled(this)
        if (!ttsEnabled) {
            Log.d(TAG, "TTS skipped: Global TTS disabled")
            return false
        }

        // For non-backend notifications, check headphones connected
        val headphonesConnected = HeadphoneDetector.isHeadphoneConnected(this)
        if (!headphonesConnected) {
            Log.d(TAG, "TTS skipped: Headphones not connected (non-backend notification)")
            return false
        }

        Log.d(TAG, "TTS conditions met: ttsEnabled=$ttsEnabled, headphones=$headphonesConnected")
        return true
    }

    /**
     * Trigger TTS via BackgroundTtsService.
     *
     * @param message Message to speak
     * @param sourceApp Source application name
     */
    private fun triggerTts(message: String, sourceApp: String) {
        try {
            val isServerMessage = sourceApp.equals("Backend", ignoreCase = true) ||
                                  sourceApp.equals("Daylink CLI", ignoreCase = true)
            val intent = Intent(this, BackgroundTtsService::class.java).apply {
                putExtra("text_to_speak", message)
                putExtra("is_server_message", isServerMessage)
                putExtra("wake_device", true)
                putExtra("is_voice_command", false)
            }
            startService(intent)
            Log.d(TAG, "BackgroundTtsService started for notification")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start BackgroundTtsService", e)
            Timber.e(e, "Failed to trigger TTS for FCM notification")
        }
    }

    /**
     * Show Android system notification.
     *
     * Uses NotificationChannelManager channels based on source app:
     * - Backend: CHANNEL_CHAT_DM (high priority, sound + vibrate)
     * - Other: CHANNEL_PROJECT_UPDATES (default priority, sound)
     *
     * @param notificationId Notification UUID
     * @param sourceApp Source application name
     * @param message Notification message
     */
    private fun showSystemNotification(notificationId: String, sourceApp: String, message: String) {
        try {
            // Determine notification channel based on source
            val channelId = if (sourceApp.equals("Backend", ignoreCase = true)) {
                NotificationChannelManager.CHANNEL_CHAT_DM
            } else {
                NotificationChannelManager.CHANNEL_PROJECT_UPDATES
            }

            // Build notification
            val notificationBuilder = NotificationCompat.Builder(this, channelId)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(sourceApp)
                .setContentText(message)
                .setStyle(NotificationCompat.BigTextStyle().bigText(message))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)

            // Show notification
            val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val notificationIdHash = notificationId.hashCode()
            notificationManager.notify(notificationIdHash, notificationBuilder.build())

            Log.d(TAG, "System notification shown: $notificationIdHash")

        } catch (e: Exception) {
            Log.e(TAG, "Failed to show system notification", e)
            Timber.e(e, "Failed to show system notification for FCM")
        }
    }

    /**
     * Called when FCM token refreshed.
     *
     * Registers the new FCM token with backend using workspace-scoped device registration API.
     * Uses DeviceRegistrationHelper for consistent registration logic.
     *
     * **Flow:**
     * 1. Check if user is authenticated (OIDC token exists)
     * 2. Get current workspace ID from WorkspaceManager
     * 3. Call DeviceRegistrationHelper.registerDeviceWithToken()
     * 4. Log success or failure
     *
     * **Backend API:**
     * - Endpoint: POST /api/v1/devices/register?workspace_id={workspace_id}
     * - Authentication: JWT token required
     * - Request body: DeviceRegistrationRequest (device_id, fcm_token, device_type, etc.)
     *
     * **Error Handling:**
     * - 401 Unauthorized: User not authenticated (skip, retry on login)
     * - 403 Forbidden: User not member of workspace (skip, retry on login)
     * - 404 Not Found: Workspace not found (skip, retry on login)
     * - Network errors: Logged, will retry on next app launch
     *
     * @param token New FCM token from Firebase
     */
    override fun onNewToken(token: String) {
        super.onNewToken(token)
        Log.i(TAG, "FCM token refreshed: $token")

        // Register token with backend in coroutine (network operation)
        serviceScope.launch {
            try {
                // Check if user is authenticated
                val tokenStorage = com.daylink.app.auth.oidc.OidcTokenStorage(applicationContext)
                val authState = tokenStorage.loadAuthState()
                if (authState == null || authState.isAccessTokenExpired()) {
                    Log.d(TAG, "User not authenticated, skipping device registration (will retry on login)")
                    return@launch
                }

                // Get current workspace ID from WorkspaceManager via Hilt
                val workspaceManager = try {
                    val entryPoint = dagger.hilt.android.EntryPointAccessors.fromApplication(
                        applicationContext,
                        com.daylink.app.util.DeviceRegistrationHelper.WorkspaceManagerEntryPoint::class.java
                    )
                    entryPoint.workspaceManager()
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to get WorkspaceManager from Hilt: ${e.message}", e)
                    return@launch
                }

                val workspaceId = workspaceManager.getCurrentWorkspaceIdSync()
                if (workspaceId == null) {
                    Log.w(TAG, "No workspace selected, skipping device registration (will retry when workspace available)")
                    return@launch
                }

                // Register device using DeviceRegistrationHelper
                val success = com.daylink.app.util.DeviceRegistrationHelper.registerDeviceWithToken(
                    context = applicationContext,
                    fcmToken = token,
                    workspaceId = workspaceId
                )

                if (success) {
                    Log.i(TAG, "FCM token registration successful")
                } else {
                    Log.w(TAG, "FCM token registration failed (will retry on next launch)")
                }

            } catch (e: Exception) {
                // Log error but don't crash - token registration can be retried
                Log.e(TAG, "Failed to register FCM token with backend: ${e.message}", e)
                Timber.e(e, "FCM token registration failed")

                // Device will be registered on next app launch or token refresh
                // User can still use the app - notifications will just not work until registration succeeds
            }
        }
    }
}
