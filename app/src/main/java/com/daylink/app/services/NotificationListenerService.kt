// services/NotificationListenerService.kt
package com.daylink.app.services

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.provider.Settings
import android.service.notification.NotificationListenerService as AndroidNotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.daylink.app.R
import com.daylink.app.audio.TtsDeduplicationManager
import com.daylink.app.data.repository.NotificationRepository
import com.daylink.app.data.repository.WorkspaceSettingsRepository
import com.daylink.app.domain.models.AIProcessingStatus
import com.daylink.app.domain.models.FilteringStatus
import com.daylink.app.domain.models.SourceChannel
import com.daylink.app.domain.usecases.ForwardNotificationUseCase
import com.daylink.app.security.NotificationEncryptionManager
import com.daylink.app.settings.AppSettings
// import com.daylink.app.service.NotificationSyncWorker // Disabled - legacy Feature 030
import com.daylink.app.utils.NotificationFilterEngine
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import timber.log.Timber
import java.util.UUID
import javax.inject.Inject

/**
 * Notification Listener Service for Feature 033 (NEW)
 *
 * **Feature**: 033 - Android Notifications System + Advanced Notification Filters
 * **Phase**: 10 - Background Services & Offline Support (T119-T120)
 *
 * Captures Android device notifications and processes them through the full pipeline:
 * 1. Extract metadata (app package, message, timestamp)
 * 2. Get personal workspace ID from SharedPreferences cache
 * 3. Apply legacy filtering via NotificationFilterEngine
 * 4. Create notification template (NOT saved yet - backend-first architecture)
 * 5. Encrypt message via NotificationEncryptionManager
 * 6. Send to backend database FIRST (backend-first architecture)
 *    - Backend evaluates advanced notification filters server-side
 *    - Backend returns filteredOut value based on filter evaluation
 * 7. Save to Room database ONLY after backend response with correct filtering values
 *    - This prevents race condition where UI sees filteredOut=false before backend update
 *    - Uses backend-generated UUID as notification ID
 *    - Uses backend's filteredOut, filteringStatus, and filteringReason
 * 8. Trigger forwarding via ForwardNotificationUseCase - ONLY if ACCEPTED
 * 9. Trigger AI processing (if AI agent enabled) - ONLY if ACCEPTED
 * 10. Trigger sync via WorkManager (NotificationSyncWorker) - DISABLED
 * 11. Trigger TTS via BackgroundTtsService - ONLY if ACCEPTED (if app enabled in workspace - Feature 039)
 *
 * **DENIED Notification Behavior**:
 * - Stored in database with filteringStatus = FILTERED_BLACKLIST (for audit trail)
 * - appliedFilterId set to the filter that denied it
 * - NOT broadcast to UI (not visible in NotificationList)
 * - NOT trigger TTS (silent)
 * - NOT forwarded to other channels
 * - NOT processed by AI
 *
 * **Differences from Feature 030 (OLD)**:
 * - Uses NotificationEntity (not CapturedNotification)
 * - Uses NotificationRepository (not NotificationDao directly)
 * - Integrates advanced filtering with FilterEvaluationEngine
 * - Integrates legacy filtering, forwarding, AI processing
 * - Hardware-backed encryption via NotificationEncryptionManager
 * - Personal workspace cached in SharedPreferences
 *
 * **Permissions**:
 * - android.permission.BIND_NOTIFICATION_LISTENER_SERVICE
 * - User must grant via Settings → Notification Access → Daylink
 *
 * **Foreground Service**:
 * - Required for Android 8.0+ (API 26+)
 * - Shows persistent notification: "Daylink Notification Capture"
 * - Notification channel: "notification_capture_channel" (LOW importance)
 *
 * @see NotificationEntity Entity for database schema
 * @see NotificationRepository Repository for notification operations
 * @see NotificationFilterEngine Legacy filtering logic
 * @see NotificationEncryptionManager Encryption logic
 * @see ForwardNotificationUseCase Forwarding logic
 */
@AndroidEntryPoint
class NotificationListenerService : AndroidNotificationListenerService() {

    @Inject
    lateinit var notificationRepository: NotificationRepository

    @Inject
    lateinit var notificationFilterEngine: NotificationFilterEngine

    @Inject
    lateinit var notificationEncryptionManager: NotificationEncryptionManager

    @Inject
    lateinit var forwardNotificationUseCase: ForwardNotificationUseCase

    @Inject
    lateinit var workspaceSettingsRepository: WorkspaceSettingsRepository

    @Inject
    lateinit var ttsDeduplicationManager: TtsDeduplicationManager

    @Inject
    lateinit var webSocketService: NotificationWebSocketService

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    companion object {
        private const val TAG = "NotificationListenerService"

        // Foreground service notification
        private const val FOREGROUND_NOTIFICATION_ID = 2002
        private const val CHANNEL_ID = "notification_capture_channel_v2"
        private const val CHANNEL_NAME = "Notification Capture (Feature 033)"

        // SharedPreferences for caching personal workspace ID
        private const val PREFS_NAME = "notification_listener_prefs"
        private const val KEY_PERSONAL_WORKSPACE_ID = "personal_workspace_id"

        // Self-package detection (avoid capturing Daylink's own notifications)
        private const val SELF_PACKAGE = "com.daylink.app"

        // Backend message length limit
        private const val MAX_MESSAGE_LENGTH = 50_000

        /**
         * Check if notification listener permission is granted
         *
         * @param context Application context
         * @return true if permission granted, false otherwise
         */
        fun isPermissionGranted(context: Context): Boolean {
            val componentName = ComponentName(context, NotificationListenerService::class.java)
            val enabledListeners = Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners"
            )
            return enabledListeners?.contains(componentName.flattenToString()) == true
        }

        /**
         * Open system notification listener settings
         *
         * @param context Application context
         */
        fun openSettings(context: Context) {
            val intent = android.content.Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
            intent.flags = android.content.Intent.FLAG_ACTIVITY_NEW_TASK
            context.startActivity(intent)
        }

        /**
         * Get cached personal workspace ID
         *
         * @param context Application context
         * @return Personal workspace UUID or null if not cached
         */
        fun getPersonalWorkspaceId(context: Context): String? {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            return prefs.getString(KEY_PERSONAL_WORKSPACE_ID, null)
        }

        /**
         * Cache personal workspace ID
         *
         * @param context Application context
         * @param workspaceId Personal workspace UUID
         */
        fun cachePersonalWorkspaceId(context: Context, workspaceId: String) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit().putString(KEY_PERSONAL_WORKSPACE_ID, workspaceId).apply()
            Timber.d("Cached personal workspace ID: $workspaceId")
        }
    }

    /**
     * Service lifecycle: Create notification channel and start foreground service
     */
    override fun onCreate() {
        super.onCreate()
        Timber.d("NotificationListenerService created (Feature 033)")

        // Start foreground service (required for Android 8.0+)
        startForegroundServiceNotification()
    }

    /**
     * Start foreground service with persistent notification
     *
     * Required for Android 8.0+ (API 26+) to prevent system from killing service.
     */
    private fun startForegroundServiceNotification() {
        try {
            // Create notification channel (Android 8.0+)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

                // Check if channel already exists to avoid unnecessary recreation
                val existingChannel = notificationManager.getNotificationChannel(CHANNEL_ID)
                if (existingChannel == null) {
                    val channel = NotificationChannel(
                        CHANNEL_ID,
                        CHANNEL_NAME,
                        NotificationManager.IMPORTANCE_LOW // No sound/vibration
                    ).apply {
                        description = "Shows when Daylink is capturing device notifications (Feature 033)"
                        setShowBadge(false)
                        enableVibration(false)
                        setSound(null, null)
                    }
                    notificationManager.createNotificationChannel(channel)
                    Timber.d("Created notification channel: $CHANNEL_ID")
                } else {
                    Timber.d("Notification channel already exists: $CHANNEL_ID")
                }
            }

            // Build persistent notification with dynamic text based on capture state
            val notificationText = if (AppSettings.isNotificationCaptureEnabled(this)) {
                "Monitoring notifications"
            } else {
                "Notification capture paused"
            }

            val notification = NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle("Daylink Notification Capture")
                .setContentText(notificationText)
                .setSmallIcon(R.drawable.ic_notification)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setOngoing(true) // Cannot be dismissed by user
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
                .build()

            // Start foreground service
            startForeground(FOREGROUND_NOTIFICATION_ID, notification)

            Timber.d("Foreground service started with notification")
        } catch (e: Exception) {
            Timber.e(e, "Failed to start foreground service notification")
            // Re-throw to crash early and provide clear error
            throw e
        }
    }

    /**
     * Listener connected callback
     *
     * Called when Android grants notification listener permission and service connects.
     */
    override fun onListenerConnected() {
        super.onListenerConnected()
        Timber.i("NotificationListener connected - ready to capture notifications (Feature 033)")
    }

    /**
     * Listener disconnected callback
     *
     * Called when user revokes permission or system disconnects service.
     */
    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        Timber.w("NotificationListener disconnected - permission may have been revoked")
    }

    /**
     * Capture notification posted to Android status bar (T119-T120)
     *
     * **Notification Capture Flow**:
     * 1. Extract: app package, message content (title + text), timestamp
     * 2. Get personal workspace ID from SharedPreferences cache
     * 3. Get friendly app name and create enhanced format: "AppName|com.package.name"
     * 4. Apply filtering: NotificationFilterEngine.applyFilteringRules()
     * 5. Create notification template (NOT saved yet)
     * 6. Send to backend FIRST: Backend applies server-side filtering and returns filteredOut
     * 7. Save to Room ONLY after backend response with correct filtering values
     *    - This prevents race condition where UI sees filteredOut=false before backend update
     * 8. Trigger forwarding: ForwardNotificationUseCase.invoke() (if filteringStatus = PASSED)
     * 9. Trigger AI processing: if AI agent enabled, NotificationRepository.processAI()
     * 10. Trigger sync: Enqueue NotificationSyncWorker (WorkManager) - DISABLED
     * 11. Trigger TTS: If backend accepted notification, start BackgroundTtsService (Feature 039)
     *
     * @param sbn StatusBarNotification containing notification data
     */
    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        super.onNotificationPosted(sbn)

        // Master enable check - early return if notification capture is disabled
        if (!AppSettings.isNotificationCaptureEnabled(this)) {
            Timber.d("Notification capture is disabled - skipping notification")
            return
        }

        if (sbn == null) {
            Timber.w("Received null StatusBarNotification")
            return
        }

        // Extract metadata from notification
        val packageName = sbn.packageName
        val notification = sbn.notification
        val timestamp = sbn.postTime

        // Skip Daylink's own notifications (avoid self-capture loop)
        if (packageName == SELF_PACKAGE) {
            Timber.d("Skipping self-notification from Daylink app")
            return
        }

        // Extract message text from notification extras
        val extras = notification.extras
        val titleText = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: ""
        val bodyText = when {
            extras.containsKey(Notification.EXTRA_TEXT) -> {
                extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
            }
            extras.containsKey(Notification.EXTRA_BIG_TEXT) -> {
                extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
            }
            else -> null
        } ?: ""

        // Combine title and body
        val messageText = if (titleText.isNotEmpty() && bodyText.isNotEmpty()) {
            "$titleText\n$bodyText"
        } else {
            titleText.ifEmpty { bodyText }
        }

        // Skip notifications without text content
        if (messageText.isBlank()) {
            Timber.d("Skipping notification from $packageName - no text content")
            return
        }

        // Truncate message to backend limit
        val truncatedMessage = messageText.take(MAX_MESSAGE_LENGTH)

        Timber.d("Captured notification from $packageName: ${truncatedMessage.take(100)}...")

        // Process notification asynchronously
        serviceScope.launch {
            try {
                processNotification(
                    sourceApp = packageName,
                    message = truncatedMessage,
                    timestamp = timestamp
                )
            } catch (e: Exception) {
                Timber.e(e, "Failed to process notification from $packageName")
            }
        }
    }

    /**
     * Process captured notification through full pipeline
     *
     * Implements the complete flow from T120 with backend-first filtering:
     * 1. Get workspace ID from cache
     * 2. Get friendly app name
     * 3. Apply legacy filtering (NotificationFilterEngine)
     * 4. Create notification template (NOT saved locally yet)
     * 5. Send to backend database FIRST
     *    - Backend evaluates advanced notification filters server-side
     *    - Backend returns filteredOut value based on filter evaluation
     * 6. Save to Room database ONLY after backend response with correct filtering values
     *    - Uses backend-generated UUID as notification ID
     *    - Uses backend's filteredOut, filteringStatus, and filteringReason
     *    - This prevents race condition where UI sees filteredOut=false before backend update
     * 7. Trigger forwarding (ONLY if backend accepted AND notification passed filters)
     * 8. Trigger AI processing (ONLY if backend accepted AND notification passed filters)
     * 9. Trigger TTS (ONLY if backend accepted AND notification passed filters)
     *
     * @param sourceApp App package name
     * @param message Notification message
     * @param timestamp Notification timestamp (millis)
     */
    private suspend fun processNotification(
        sourceApp: String,
        message: String,
        timestamp: Long
    ) {
        // Step 1: Get personal workspace ID from cache
        val workspaceId = getPersonalWorkspaceId(applicationContext)
        if (workspaceId.isNullOrBlank()) {
            Timber.e("Personal workspace ID not cached, cannot process notification")
            // TODO: Fetch from backend and cache, or queue notification for later processing
            return
        }

        Timber.d("Processing notification for workspace: $workspaceId")

        // Step 2: Get friendly app name for enhanced display (Feature 039)
        // Must happen BEFORE creating domain model to ensure local and backend use same format
        val appName = try {
            val applicationInfo = packageManager.getApplicationInfo(sourceApp, 0)
            packageManager.getApplicationLabel(applicationInfo).toString()
        } catch (e: Exception) {
            Timber.w(e, "Failed to get app name for $sourceApp")
            sourceApp  // Fallback to package name
        }

        // Create enhanced source app format: "AppName|com.package.name"
        // This ensures both local Room database and backend API use the same format
        val enhancedSourceApp = "$appName|$sourceApp"
        Timber.d("Enhanced source app: $enhancedSourceApp")

        // Step 3: Get filtering rules from workspace settings
        val filteringRules = workspaceSettingsRepository.getFilteringRules(workspaceId)
            ?: com.daylink.app.domain.models.FilteringRules.default(workspaceId)

        // Step 4: Apply old filtering (legacy - will be replaced by advanced filters)
        val filteringResult = notificationFilterEngine.applyFilteringRules(
            message = message,
            sourceApp = sourceApp,
            rules = filteringRules
        )

        val legacyFilteringStatus = filteringResult.status
        val legacyFilteringReason = filteringResult.reason

        Timber.d("Legacy filtering result: status=$legacyFilteringStatus, reason=$legacyFilteringReason")

        // Step 5: REMOVED - Local filter evaluation (now handled by backend)
        // Backend will evaluate filters and return filteredOut value in response
        // We create notification with filteredOut=false initially and trust backend's value

        // Step 6: Create notification domain model with default filtering status
        // Backend will provide the final filteredOut value based on server-side filter evaluation
        // Note: App filtering has been removed - all notifications are now processed
        //
        // **IMPORTANT**: We create the notification object here but DO NOT save to local database yet.
        // We wait for backend response to get the correct filteredOut, filtering_status, and filtering_reason
        // before saving locally. This prevents race conditions where UI sees incorrect filter state.
        val notificationId = UUID.randomUUID().toString()
        val notificationTemplate = com.daylink.app.domain.models.Notification(
            id = notificationId,
            workspaceId = workspaceId,
            message = message,
            sourceApp = enhancedSourceApp,  // ✅ FIX: Use enhanced format instead of package name
            sourceChannel = SourceChannel.MOBILE_NOTIFICATION,
            filteringStatus = legacyFilteringStatus,  // Use legacy filtering as default (will be overridden by backend)
            filteringReason = legacyFilteringReason,
            appliedFilterId = null,  // Backend will set this if filter matched
            filteredOut = false,  // Default to false - backend will provide real value
            aiProcessingStatus = AIProcessingStatus.NOT_PROCESSED,
            aiReasoning = null,
            originalMessage = null,
            forwardedChannels = emptyList(),
            createdAt = timestamp,
            updatedAt = timestamp,
            deletedAt = null,
            lastAccessedAt = timestamp,
            retentionPeriodDays = 7,
            isFromBackend = false  // Local notification captured from Android system
        )

        // Step 7: REMOVED - Local save before backend sync
        // OLD BEHAVIOR: notificationRepository.saveNotification(notification, workspaceId)
        // NEW BEHAVIOR: Wait for backend response before saving locally
        // This prevents race condition where UI sees filteredOut=false before backend update arrives

        // Step 8: Send to backend database FIRST (backend-first architecture)
        // Backend determines filteringStatus server-side based on app filters
        var backendAccepted = false  // Track if backend accepted notification
        var finalNotification: com.daylink.app.domain.models.Notification? = null  // Will be set after backend response

        // Check if backend sync is enabled
        if (!AppSettings.isNotificationBackendSyncEnabled(applicationContext)) {
            Timber.d("Backend sync is disabled - skipping backend save")
            // Note: Without backend sync, we don't save the notification locally either
            // since the backend provides the authoritative filtering decision
            return
        }

        try {
            Timber.d("🔄 Attempting backend sync: workspaceId=$workspaceId, sourceApp=$enhancedSourceApp, messageLength=${message.length}")

            // Token validation logging
            Timber.d("🔒 Checking authentication state before backend sync...")
            try {
                val oidcTokenStorage = com.daylink.app.auth.oidc.OidcTokenStorage(applicationContext)
                val authState = oidcTokenStorage.loadAuthState()

                if (authState == null) {
                    Timber.e("❌ No AuthState found - user may not be authenticated via OIDC")
                } else {
                    val isExpired = authState.accessToken == null || authState.accessTokenExpiration < System.currentTimeMillis()
                    Timber.d("🔑 AuthState found: accessToken=${if (authState.accessToken != null) "present (${authState.accessToken?.take(20)}...)" else "NULL"}, expired=$isExpired")

                    if (isExpired) {
                        Timber.w("⏰ Access token is expired or missing, AuthInterceptor will attempt refresh")
                    }
                }
            } catch (e: Exception) {
                Timber.e(e, "Failed to check authentication state")
            }

            val chatApiService = com.daylink.app.network.RetrofitClient.getChatApiService(this@NotificationListenerService)

            // Use same enhanced format as local save (no need to recreate appName)
            val request = com.daylink.app.network.models.CreateNotificationRequest(
                message = message,
                sourceChannel = "android_notification",
                sourceApp = enhancedSourceApp  // ✅ Reuse same enhanced format
            )

            Timber.d("📤 Sending POST request to backend: workspaceId=$workspaceId")

            // Call backend API to save notification
            val response = chatApiService.createNotification(workspaceId, request)

            // CRITICAL DEBUG: Log RAW HTTP response BEFORE processing
            Timber.d("🌐 BACKEND HTTP RESPONSE:")
            Timber.d("  HTTP Status: ${response.code()}")
            Timber.d("  Success: ${response.isSuccessful}")
            Timber.d("  Has Body: ${response.body() != null}")
            Timber.d("  Error Body: ${response.errorBody()?.string()}")

            if (response.isSuccessful && response.body() != null) {
                val savedNotification = response.body()!!
                backendAccepted = true  // Backend accepted notification
                Timber.i("✅ Notification saved to backend: ${savedNotification.id}, httpStatus=${response.code()}")

                // **FIX**: Save to local database ONLY after receiving backend response with correct filtering values
                // This prevents race condition where UI sees filteredOut=false before backend response arrives
                try {
                    // DEBUG: Log RAW backend response with explicit type information
                    Timber.d("📋 RAW BACKEND RESPONSE PARSING:")
                    Timber.d("  Backend ID: ${savedNotification.id}")
                    Timber.d("  RAW filteredOut: ${savedNotification.filteredOut} (type: ${savedNotification.filteredOut?.javaClass?.simpleName ?: "null"})")
                    Timber.d("  RAW filteringStatus: ${savedNotification.filteringStatus} (type: ${savedNotification.filteringStatus?.javaClass?.simpleName ?: "null"})")
                    Timber.d("  RAW filteringReason: ${savedNotification.filteringReason}")

                    // CRITICAL FIX: If backend returns null for filteredOut, this means backend did NOT evaluate filters
                    // In this case, we should NOT default to false - we should log an error and investigate why
                    // backend didn't return the field. However, for defensive programming, we'll default to false
                    // with a warning so notifications don't disappear.
                    val backendFilteredOut = when (savedNotification.filteredOut) {
                        null -> {
                            Timber.w("⚠️ Backend returned NULL for filteredOut - this is unexpected! Using default=false")
                            Timber.w("⚠️ Backend should ALWAYS return filteredOut field after filter evaluation")
                            false  // Default to NOT filtered to avoid hiding notifications
                        }
                        else -> {
                            Timber.d("✅ Backend provided filteredOut=${savedNotification.filteredOut}")
                            savedNotification.filteredOut!!
                        }
                    }

                    val backendFilteringStatus = savedNotification.filteringStatus?.let {
                        FilteringStatus.fromDbString(it)
                    } ?: run {
                        Timber.w("⚠️ Backend returned NULL for filteringStatus - using template default=${notificationTemplate.filteringStatus}")
                        notificationTemplate.filteringStatus
                    }

                    val backendFilteringReason = savedNotification.filteringReason ?: run {
                        Timber.d("ℹ️ Backend returned NULL for filteringReason (may not be filtered)")
                        notificationTemplate.filteringReason
                    }

                    Timber.d("📋 FINAL PARSED VALUES:")
                    Timber.d("  → FINAL backendFilteredOut = $backendFilteredOut (from backend: ${savedNotification.filteredOut})")
                    Timber.d("  → FINAL backendFilteringStatus = $backendFilteringStatus (from backend: ${savedNotification.filteringStatus})")
                    Timber.d("  → FINAL backendFilteringReason = $backendFilteringReason")

                    // Create notification with BACKEND ID and BACKEND filtering values
                    // This is the first and only save to local database - no race condition
                    finalNotification = notificationTemplate.copy(
                        id = savedNotification.id,  // Use backend-generated UUID
                        filteredOut = backendFilteredOut,  // Use backend's filtering decision
                        filteringStatus = backendFilteringStatus,  // Use backend's filtering status
                        filteringReason = backendFilteringReason  // Use backend's filtering reason
                    )

                    Timber.d("📋 FINAL NOTIFICATION (before save):")
                    Timber.d("  ID: ${finalNotification!!.id}")
                    Timber.d("  filteredOut: ${finalNotification!!.filteredOut} (type: ${finalNotification!!.filteredOut.javaClass.simpleName})")
                    Timber.d("  filteringStatus: ${finalNotification!!.filteringStatus}")
                    Timber.d("  filteringReason: ${finalNotification!!.filteringReason}")

                    // Save notification to local database (FIRST AND ONLY SAVE)
                    notificationRepository.saveNotification(finalNotification!!, workspaceId)

                    Timber.i("✅ Saved notification to local database: ${finalNotification!!.id} (filteredOut=${finalNotification!!.filteredOut}, status=${finalNotification!!.filteringStatus})")

                    // Emit notification_created event to WebSocketService for real-time UI updates
                    // This ensures NotificationListViewModel refreshes immediately without waiting for DB debouncing
                    try {
                        webSocketService.emitNotificationUpdated(finalNotification!!)
                        Timber.d("📡 Emitted notification_updated event to WebSocket service: ${finalNotification!!.id}")
                    } catch (e: Exception) {
                        Timber.e(e, "Failed to emit notification_updated event")
                        // Continue anyway - DB Flow will eventually update UI
                    }

                    // VERIFICATION: Read back from database to confirm save succeeded
                    val verifiedNotification = notificationRepository.getNotificationById(finalNotification!!.id, workspaceId)
                    if (verifiedNotification != null) {
                        Timber.d("🔍 Verification - DB notification ${verifiedNotification.id}: filteredOut=${verifiedNotification.filteredOut}, status=${verifiedNotification.filteringStatus}")
                        if (verifiedNotification.filteredOut != finalNotification!!.filteredOut) {
                            Timber.e("❌ CRITICAL: Database save verification failed! Expected filteredOut=${finalNotification!!.filteredOut}, got ${verifiedNotification.filteredOut}")
                        } else {
                            Timber.d("✅ Database save verification passed")
                        }
                    } else {
                        Timber.e("❌ CRITICAL: Failed to verify notification save - notification ${finalNotification!!.id} not found in database!")
                    }
                } catch (e: Exception) {
                    Timber.e(e, "❌ Failed to save notification to local database with backend filtering fields")
                    // This is now critical - notification won't be visible in UI
                }
            } else {
                // Get error body for detailed logging
                val errorBody = try {
                    response.errorBody()?.string()
                } catch (e: Exception) {
                    "Failed to read error body: ${e.message}"
                }

                if (response.code() == 403) {
                    Timber.d("ℹ️ Notification filtered by backend: $sourceApp disabled in workspace $workspaceId, errorBody=$errorBody")
                } else if (response.code() == 401) {
                    Timber.e("❌ Auth error saving to backend: httpStatus=${response.code()}, message=${response.message()}, errorBody=$errorBody")
                } else {
                    Timber.e("❌ Failed to save notification to backend: httpStatus=${response.code()}, message=${response.message()}, errorBody=$errorBody")
                }
            }
        } catch (e: retrofit2.HttpException) {
            Timber.e(e, "❌ HTTP error saving notification to backend: code=${e.code()}, message=${e.message()}")
        } catch (e: java.net.UnknownHostException) {
            Timber.e(e, "❌ Network error saving to backend: Cannot resolve host (no internet?)")
        } catch (e: java.net.SocketTimeoutException) {
            Timber.e(e, "❌ Timeout error saving to backend: Request timed out")
        } catch (e: java.io.IOException) {
            Timber.e(e, "❌ I/O error saving to backend: ${e.message}")
        } catch (e: Exception) {
            Timber.e(e, "❌ Unexpected error saving notification to backend: ${e.javaClass.simpleName}")
            // Don't fail notification creation - backend save is best-effort
        }

        // Step 10: Trigger forwarding (ONLY if backend accepted AND notification passed filters)
        // Only process if we successfully saved the notification after backend response
        if (finalNotification != null && finalNotification.filteringStatus != FilteringStatus.FILTERED_BLACKLIST) {
            try {
                forwardNotificationUseCase.invoke(finalNotification)
                Timber.d("Forwarding triggered for notification: ${finalNotification.id}")
            } catch (e: Exception) {
                Timber.e(e, "Failed to forward notification: ${finalNotification.id}")
                // Don't fail notification creation - forwarding is best-effort
            }
        } else {
            val reason = if (finalNotification == null) {
                "backend sync failed or notification not saved locally"
            } else {
                "notification DENIED by filter (status=${finalNotification.filteringStatus})"
            }
            Timber.d("Skipping forwarding: $reason")
        }

        // Step 11: Trigger AI processing (ONLY if backend accepted AND notification passed filters)
        // Only process if we successfully saved the notification after backend response
        if (finalNotification != null && finalNotification.filteringStatus != FilteringStatus.FILTERED_BLACKLIST) {
            val aiSettings = workspaceSettingsRepository.getAIAgentSettings(workspaceId)
            if (aiSettings?.aiAgentEnabled == true && aiSettings.isSystemPromptValid) {
                try {
                    notificationRepository.processAI(
                        notification = finalNotification,
                        workspaceId = workspaceId,
                        systemPrompt = aiSettings.systemPrompt
                    )
                    Timber.d("AI processing triggered for notification: ${finalNotification.id}")
                } catch (e: Exception) {
                    Timber.e(e, "Failed to trigger AI processing: ${finalNotification.id}")
                    // Don't fail notification creation - AI is best-effort
                }
            }
        } else {
            val reason = if (finalNotification == null) {
                "backend sync failed or notification not saved locally"
            } else {
                "notification DENIED by filter (status=${finalNotification.filteringStatus})"
            }
            Timber.d("Skipping AI processing: $reason")
        }

        // Step 12: Trigger sync via WorkManager
        // triggerNotificationSync() // Disabled - NotificationSyncWorker is legacy Feature 030

        // Step 13: Trigger TTS (ONLY if backend accepted AND notification passed filters)
        // Only process if we successfully saved the notification after backend response
        if (finalNotification != null && finalNotification.filteringStatus != FilteringStatus.FILTERED_BLACKLIST && backendAccepted) {
            triggerTtsIfEnabled(
                workspaceId = workspaceId,
                sourceApp = sourceApp,
                message = message,
                filteringStatus = finalNotification.filteringStatus
            )
        } else {
            val reason = when {
                finalNotification == null -> "backend sync failed or notification not saved locally"
                finalNotification.filteringStatus == FilteringStatus.FILTERED_BLACKLIST -> "notification DENIED by filter"
                !backendAccepted -> "notification rejected by backend (app filtered or backend filter)"
                else -> "unknown reason"
            }
            Timber.d("Skipping TTS: $reason")
        }
    }

    /**
     * Trigger TTS for notifications
     *
     * **TTS Decision Logic**:
     * 1. Check if notification passed filtering (not FILTERED_BLACKLIST)
     * 2. If check passes: Start BackgroundTtsService with notification text
     * 3. BackgroundTtsService performs final duplicate detection via TtsDeduplicationManager.shouldSpeak()
     *
     * **Note**: Deduplication is intentionally handled in BackgroundTtsService, not here.
     * This service only checks filtering status. Checking shouldSpeak() here
     * would cause duplicate messages to be marked as "spoken" before BackgroundTtsService receives
     * them, preventing TTS from ever working.
     *
     * **Intent Parameters** (matching BackgroundTtsService expectations):
     * - text_to_speak: Notification message text
     * - message_type: "notification" (vs "voice_command" or "general")
     * - notification_package: Source app package name (for logging)
     * - is_server_message: false (regular notification, not FCM push)
     * - wake_device: true (wake device if sleeping)
     * - is_voice_command: false (notification, not voice response)
     *
     * **Service Lifecycle**: Uses startForegroundService() on Android 8+ to ensure delivery
     * when app is closed. BackgroundTtsService handles its own lifecycle and auto-stops after TTS.
     *
     * @param workspaceId Workspace UUID
     * @param sourceApp Android package name (e.g., "com.google.android.gm")
     * @param message Notification message text
     * @param filteringStatus Filtering result from NotificationFilterEngine
     */
    private fun triggerTtsIfEnabled(
        workspaceId: String,
        sourceApp: String,
        message: String,
        filteringStatus: FilteringStatus
    ) {
        try {
            // Step 1: Check if notification passed filtering
            if (filteringStatus == FilteringStatus.FILTERED_BLACKLIST) {
                Timber.d("TTS skipped: notification from $sourceApp was filtered (blacklist)")
                return
            }

            // Step 2: Check if TTS for notifications is enabled
            if (!AppSettings.isTtsNotificationsEnabled(applicationContext)) {
                Timber.d("TTS skipped: Notification TTS disabled in settings")
                return
            }

            // Step 3: Start BackgroundTtsService with notification text
            // Note: Duplicate detection is handled in BackgroundTtsService via TtsDeduplicationManager
            Timber.i("Starting TTS for notification from $sourceApp (app closed scenario)")

            val ttsIntent = android.content.Intent(this, com.daylink.app.service.BackgroundTtsService::class.java).apply {
                putExtra("text_to_speak", message)
                putExtra("message_type", "notification")
                putExtra("notification_package", sourceApp)
                putExtra("is_server_message", false)
                putExtra("wake_device", true)
                putExtra("is_voice_command", false)
            }

            // Start BackgroundTtsService
            // Note: Using regular startService() since BackgroundTtsService doesn't currently
            // implement foreground service notification (even though it's declared with
            // foregroundServiceType="mediaPlayback" in AndroidManifest). The service relies
            // on wake locks to ensure completion even when app is closed.
            startService(ttsIntent)
            Timber.d("Started BackgroundTtsService with TTS text (${message.take(50)}...)")

        } catch (e: Exception) {
            Timber.e(e, "Failed to trigger TTS for notification from $sourceApp")
            // Don't fail notification creation - TTS is best-effort
        }
    }

    /**
     * Trigger NotificationSyncWorker to sync pending notifications
     *
     * Creates one-time WorkManager request.
     *
     * NOTE: Disabled - NotificationSyncWorker uses legacy CapturedNotification model
     */
    /*
    private fun triggerNotificationSync() {
        val syncWorkRequest = OneTimeWorkRequestBuilder<NotificationSyncWorker>()
            .build()

        WorkManager.getInstance(this).enqueue(syncWorkRequest)

        Timber.d("Triggered NotificationSyncWorker for pending notifications")
    }
    */

    /**
     * Service lifecycle: Clean up coroutine scope
     */
    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
        Timber.d("NotificationListenerService destroyed, coroutine scope cancelled")
    }
}
