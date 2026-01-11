/**
 * FirebaseMessagingService.kt - Firebase Cloud Messaging Push Notification Handler
 *
 * Part of Android Native Refactoring (Feature 017) implementing real-time push notifications
 * for chat messages, task assignments, issue triage, and Sherpa-ONNX TTS audio delivery.
 * Provides authentication-gated notification processing with deep linking support.
 *
 * **Architecture Layer**: Service Layer - Firebase Cloud Messaging
 * **Service Type**: Firebase Service (automatically invoked by FCM)
 * **Lifecycle**: Managed by Firebase SDK - invoked on message received or token refresh
 *
 * **Key Responsibilities**:
 * - Receive and process FCM push notifications
 * - Authentication gating (T035) - only process if valid JWT token exists
 * - Chat notifications (T057) - direct messages, workspace messages, batch summaries
 * - Task collaboration notifications (T094) - assignments, mentions, status changes
 * - Project/Issue notifications (T165) - project updates, issue triage, conversions
 * - Legacy voice assistant notifications - Sherpa-ONNX audio, wake device commands
 * - Device registration - send FCM token to backend on refresh
 *
 * **Authentication Gating**:
 * - Checks SecureTokenStorage for valid JWT token
 * - Suppresses ALL notifications if no token or token expired
 * - Prevents notification spam before user logs in
 * - Uses runBlocking{} for synchronous token check
 *
 * **Notification Types**:
 * - "direct_message" - 1:1 chat messages (always show notification)
 * - "workspace_message" - Group chat (show only if @mentioned)
 * - "message_batch" - Offline message summary (">10 messages")
 * - "task_assigned" - Task assignment notifications (FR-042)
 * - "mention_in_comment" - Comment @mentions (FR-042)
 * - "task_status_changed" - Task updates (FR-042)
 * - "project_created" - New project notifications (T165)
 * - "project_updated" - Project progress/status changes (T165)
 * - "issue_assigned" - Issue assignments (T165)
 * - "issue_triaged" - Issue severity updates (T165)
 * - "issue_converted_to_task" - Issue-to-task conversions (T165)
 * - "general" - Legacy voice assistant messages with TTS
 *
 * **Deep Linking**:
 * - daylink://task/[taskId] - Opens task detail screen
 * - daylink://project/[projectId] - Opens project detail screen
 * - daylink://issue/[issueId] - Opens issue detail screen
 * - Implemented via PendingIntent with Intent.ACTION_VIEW
 *
 * **Wake Device Logic**:
 * - Acquires SCREEN_BRIGHT_WAKE_LOCK | ACQUIRE_CAUSES_WAKEUP for 10s
 * - Used for Sherpa-ONNX audio delivery during sleep
 * - Automatic release after 5s to save battery
 *
 * **Thread Safety**:
 * - Uses CoroutineScope(Dispatchers.IO) for async operations
 * - runBlocking{} for synchronous auth check
 *
 * @since 2025-01-14 (Phase 3)
 * @see SecureTokenStorage
 * @see JwtTokenExtractor
 * @see ChatRepository
 */
package com.daylink.app.service

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.util.Log
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.daylink.app.settings.AppSettings
import com.daylink.app.network.RetrofitClient
import com.daylink.app.network.DeviceRegistrationRequest
import com.daylink.app.DaylinkApplication
import com.daylink.app.auth.JwtTokenExtractor
import com.daylink.app.data.auth.SecureTokenStorage
import com.daylink.app.notification.NotificationChannelManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

/**
 * DaylinkFirebaseMessagingService - Handles FCM push notifications with auth gating
 *
 * Processes incoming Firebase Cloud Messaging notifications for chat, tasks, and voice assistant.
 * All notifications are gated by authentication status to prevent spam before login.
 *
 * **Notification Flow**:
 * 1. onMessageReceived() - Firebase calls when notification arrives
 * 2. Check authentication - validate JWT token exists and not expired
 * 3. If valid token → extract message type and route to handler
 * 4. If no/expired token → suppress notification, log warning
 * 5. Handler processes notification based on type (chat/task/project/issue/voice)
 * 6. Show Android notification with deep link PendingIntent
 * 7. Update unread counts in local database
 *
 * **Token Refresh Flow**:
 * 1. onNewToken() - Firebase calls when FCM token refreshed
 * 2. Save token to AppSettings.setFcmToken()
 * 3. Send token to backend via sendTokenToServer()
 * 4. Backend registers device_id + fcm_token mapping
 *
 * **Usage (Automatic)**:
 * ```kotlin
 * // Service automatically invoked by Firebase SDK
 * // No manual invocation needed - configured in AndroidManifest.xml
 * ```
 *
 * **Configuration**:
 * - FCM token storage: AppSettings.setFcmToken() / getFcmToken()
 * - Device ID: AppSettings.getDeviceId()
 * - Backend URL: RetrofitClient.getApiService()
 */
class DaylinkFirebaseMessagingService : FirebaseMessagingService() {

    companion object {
        private const val TAG = "FCMService"
    }

    // Feature 033: TTS manager for speaking notifications aloud
    private val ttsManager: com.daylink.app.audio.AudioRoutingTtsManager by lazy {
        com.daylink.app.audio.AudioRoutingTtsManager(applicationContext)
    }

    // Hilt EntryPoint for dependency injection in Firebase Service
    @dagger.hilt.EntryPoint
    @dagger.hilt.InstallIn(dagger.hilt.components.SingletonComponent::class)
    interface FirebaseMessagingServiceEntryPoint {
        fun ttsDeduplicationManager(): com.daylink.app.audio.TtsDeduplicationManager
        fun webSocketService(): com.daylink.app.services.NotificationWebSocketService
    }

    // TTS deduplication manager using Hilt EntryPoint (singleton across all services)
    private val ttsDeduplicationManager: com.daylink.app.audio.TtsDeduplicationManager by lazy {
        val entryPoint = dagger.hilt.android.EntryPointAccessors.fromApplication(
            applicationContext,
            FirebaseMessagingServiceEntryPoint::class.java
        )
        entryPoint.ttsDeduplicationManager()
    }

    // WebSocket service for emitting notification events to ViewModel
    private val webSocketService: com.daylink.app.services.NotificationWebSocketService by lazy {
        val entryPoint = dagger.hilt.android.EntryPointAccessors.fromApplication(
            applicationContext,
            FirebaseMessagingServiceEntryPoint::class.java
        )
        entryPoint.webSocketService()
    }

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        Log.d(TAG, "New FCM token: $token")

        // Save token locally
        AppSettings.setFcmToken(this, token)

        // Register device with new authenticated API endpoint
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val success = com.daylink.app.util.DeviceRegistrationHelper.registerDevice(applicationContext)
                if (success) {
                    Log.i(TAG, "Device registered successfully with new FCM token")
                } else {
                    Log.w(TAG, "Device registration deferred (user not authenticated or no workspace)")
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed to register device with new token: ${e.message}")
            }
        }
    }

    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        super.onMessageReceived(remoteMessage)

        Log.d(TAG, "Message received from: ${remoteMessage.from}")

        // Extract message data
        val messageText = remoteMessage.data["message"] ?: remoteMessage.notification?.body ?: ""
        val messageType = remoteMessage.data["type"] ?: "general"
        val silent = remoteMessage.data["silent"]?.toBoolean() ?: false
        val wakeDevice = remoteMessage.data["wake_device"]?.toBoolean() ?: true
        val enableTts = remoteMessage.data["enable_tts"]?.toBoolean() ?: true

        Log.d(TAG, "Processing message: '$messageText', type: $messageType, silent: $silent, wake: $wakeDevice, TTS: $enableTts")
        Log.d(TAG, "Raw message data: ${remoteMessage.data}")
        Log.d(TAG, "Notification data: title='${remoteMessage.notification?.title}', body='${remoteMessage.notification?.body}'")

        // Feature 033: notification_android and backend_notification bypass authentication check (works even when logged out)
        if (messageType != "notification_android" && messageType != "backend_notification") {
            // Authentication gating (T035): Only process notifications if user has valid token
            val tokenStorage = SecureTokenStorage(this)
            val hasValidToken = runBlocking {
                val token = tokenStorage.getToken()
                token != null && !token.isAccessTokenExpired()
            }

            if (!hasValidToken) {
                Log.w(TAG, "No valid authentication token - suppressing notification")
                return
            }
        }

        // Handle chat-specific notifications (T057)
        when (messageType) {
            // Feature 033: Android notification system - speak notification aloud
            "notification_android" -> {
                handleAndroidNotification(remoteMessage.data)
                return
            }
            // Backend notifications - same as notification_android but from backend API
            "backend_notification" -> {
                handleAndroidNotification(remoteMessage.data)
                return
            }
            "direct_message" -> {
                handleDirectMessageNotification(remoteMessage.data)
                return // Early return to prevent fall-through to legacy voice assistant handling
            }
            "workspace_message" -> {
                handleWorkspaceMessageNotification(remoteMessage.data)
                return
            }
            "message_batch" -> {
                handleBatchMessageNotification(remoteMessage.data)
                return
            }
            // T094: Task collaboration notifications
            "task_assigned" -> {
                handleTaskAssignedNotification(remoteMessage.data)
                return
            }
            "mention_in_comment" -> {
                handleMentionInCommentNotification(remoteMessage.data)
                return
            }
            "task_status_changed" -> {
                handleTaskStatusChangedNotification(remoteMessage.data)
                return
            }
            // T165: Project and Issue notifications
            "project_created" -> {
                handleProjectCreatedNotification(remoteMessage.data)
                return
            }
            "project_updated" -> {
                handleProjectUpdatedNotification(remoteMessage.data)
                return
            }
            "issue_assigned" -> {
                handleIssueAssignedNotification(remoteMessage.data)
                return
            }
            "issue_triaged" -> {
                handleIssueTriagedNotification(remoteMessage.data)
                return
            }
            "issue_converted_to_task" -> {
                handleIssueConvertedNotification(remoteMessage.data)
                return
            }
        }

        // Legacy voice assistant notification handling
        // Wake up device if requested (for sleep mode)
        if (wakeDevice) {
            wakeUpDevice()
        }

        if (messageText.isNotBlank()) {
            // Add message to chat
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val chatRepository = DaylinkApplication.getInstance().chatRepository
                    chatRepository.addServerMessage(messageText, silent, enableTts)
                    Log.d(TAG, "Server message added to chat: $messageText, silent: $silent, TTS: $enableTts")
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to add server message to chat", e)
                }
            }

            // ChatRepository.addServerMessage() already handles TTS - no need to duplicate here
            Log.d(TAG, "Server message added to chat - TTS will be handled automatically by ChatRepository")
        }
    }

    /**
     * Handles Feature 033 Android notifications (notification_android type)
     *
     * Speaks notification message aloud through headphones using TTS.
     * Saves notification to local database for display in Notifications tab.
     * This works even when the app is completely closed.
     *
     * **FCM Payload Structure**:
     * - type: "notification_android"
     * - message: "Notification message text"
     * - notification_id: UUID of notification
     * - workspace_id: UUID of workspace
     * - source_app: Name of the app that generated the notification (e.g., "WhatsApp", "Slack")
     * - filtered_out: boolean (optional, defaults to false if missing) - whether notification was filtered by backend
     *
     * **TTS Behavior**:
     * - Only speaks if headphones are connected (AudioRoutingTtsManager)
     * - Respects silent mode settings (phone vs headphones)
     * - Uses USAGE_MEDIA audio routing for headphone-only playback
     *
     * **Database Persistence**:
     * - Saves notification to local database via NotificationRepository
     * - Notification will appear in Notifications tab when user opens app
     */
    private fun handleAndroidNotification(data: Map<String, String>) {
        val message = data["message"] ?: run {
            Log.w(TAG, "notification_android missing 'message' field")
            return
        }
        val notificationId = data["notification_id"] ?: "unknown"
        val workspaceId = data["workspace_id"] ?: "unknown"
        val sourceApp = data["source_app"] ?: "Unknown"

        // Extract filtered_out from FCM payload (defaults to false if not present)
        val filteredOut = data["filtered_out"]?.toBoolean() ?: false

        Log.d(TAG, "Handling notification_android: id=$notificationId, workspace=$workspaceId, sourceApp=$sourceApp, filteredOut=$filteredOut")
        Log.d(TAG, "Notification message: $message")

        // Speak notification aloud through headphones (with deduplication)
        try {
            Log.d(TAG, "TTS deduplication check starting for message: ${message.take(50)}...")

            val shouldSpeak = try {
                ttsDeduplicationManager.shouldSpeak(message)
            } catch (e: Exception) {
                Log.e(TAG, "Error checking TTS deduplication, allowing speech by default", e)
                true // Fallback to allowing speech if deduplication check fails
            }

            if (shouldSpeak) {
                Log.d(TAG, "TTS deduplication: ALLOW - Speaking notification aloud: $message")
                ttsManager.speak(message, isServerMessage = false)
                Log.i(TAG, "Successfully spoke notification: $notificationId")
            } else {
                Log.d(TAG, "TTS deduplication: BLOCK - Skipping duplicate TTS for: ${message.take(50)}...")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to speak notification: $notificationId", e)
            e.printStackTrace()
        }

        // Save notification to local database for Notifications tab
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val database = com.daylink.app.data.AppDatabase.get(this@DaylinkFirebaseMessagingService)
                val notificationDao = database.notificationDao()
                val encryptionManager = com.daylink.app.security.NotificationEncryptionManager(this@DaylinkFirebaseMessagingService)

                // Create notification domain model with filtered_out from FCM payload
                val notification = com.daylink.app.domain.models.Notification(
                    id = notificationId,
                    workspaceId = workspaceId,
                    message = message,
                    sourceApp = sourceApp,
                    sourceChannel = com.daylink.app.domain.models.SourceChannel.MOBILE_NOTIFICATION,
                    filteringStatus = if (filteredOut) com.daylink.app.domain.models.FilteringStatus.FILTERED_BLACKLIST else com.daylink.app.domain.models.FilteringStatus.PASSED,
                    filteringReason = if (filteredOut) "Filtered by backend" else null,
                    filteredOut = filteredOut,  // Use filtered_out from FCM payload
                    forwardedChannels = emptyList(),
                    aiProcessingStatus = com.daylink.app.domain.models.AIProcessingStatus.NOT_PROCESSED,
                    aiReasoning = null,
                    originalMessage = null,
                    createdAt = System.currentTimeMillis(),
                    updatedAt = System.currentTimeMillis(),
                    deletedAt = null,
                    lastAccessedAt = System.currentTimeMillis(),
                    retentionPeriodDays = 7,
                    isFromBackend = true  // FCM notifications come from backend
                )

                // Encrypt message
                val encryptedMessage = encryptionManager.encrypt(workspaceId, notification.message)

                // Sanitize searchable content
                val searchableContent = encryptionManager.sanitizeSearchableContent(notification.message)

                // Convert to entity
                val entity = com.daylink.app.data.local.entities.NotificationEntity(
                    id = notification.id,
                    workspaceId = notification.workspaceId,
                    encryptedMessage = encryptedMessage,
                    searchableContent = searchableContent,
                    sourceApp = notification.sourceApp,
                    sourceChannel = notification.sourceChannel.toDbString(),
                    filteringStatus = notification.filteringStatus.toDbString(),
                    filteringReason = notification.filteringReason,
                    aiProcessingStatus = notification.aiProcessingStatus.toDbString(),
                    aiReasoning = notification.aiReasoning,
                    originalMessage = notification.originalMessage,
                    forwardedChannels = com.google.gson.Gson().toJson(notification.forwardedChannels.map { it.toDbString() }),
                    createdAt = notification.createdAt,
                    updatedAt = notification.updatedAt,
                    deletedAt = notification.deletedAt,
                    lastAccessedAt = notification.lastAccessedAt,
                    retentionPeriodDays = notification.retentionPeriodDays
                )

                // Save to database
                notificationDao.insert(entity)
                Log.i(TAG, "Saved notification to database: $notificationId")

                // Emit event to NotificationWebSocketService so ViewModel receives real-time update
                // This ensures NotificationListViewModel refreshes immediately without waiting for DB debouncing
                try {
                    webSocketService.emitNotificationCreated(notification)
                    Log.d(TAG, "Emitted notification_created event to WebSocket service: $notificationId")
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to emit notification_created event", e)
                    // Continue anyway - DB Flow will eventually update UI
                }

            } catch (e: Exception) {
                Log.e(TAG, "Failed to save notification to database: $notificationId", e)
            }
        }
    }

    /**
     * Handles direct message notifications (FR-036).
     * Direct messages ALWAYS show notification regardless of mention status.
     */
    private fun handleDirectMessageNotification(data: Map<String, String>) {
        val senderName = data["sender_name"] ?: "Someone"
        val messageBody = data["body"] ?: ""
        val conversationId = data["conversation_id"] ?: ""

        Log.d(TAG, "Handling direct message notification: $senderName -> $messageBody")

        // Update unread status in database
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val database = com.daylink.app.data.AppDatabase.get(this@DaylinkFirebaseMessagingService)
                val unreadDao = database.unreadStatusDao()
                // Increment unread count
                unreadDao.incrementUnread(conversationId, getCurrentUserId())
            } catch (e: Exception) {
                Log.e(TAG, "Failed to update unread status", e)
            }
        }

        // Show notification
        showChatNotification(
            title = senderName,
            body = messageBody,
            conversationId = conversationId,
            isWorkspace = false
        )
    }

    /**
     * Handles workspace message notifications (FR-036, FR-037).
     * Workspace messages show notification ONLY if current user is mentioned.
     */
    private fun handleWorkspaceMessageNotification(data: Map<String, String>) {
        val mentioned = data["mentioned"]?.toBoolean() ?: false
        val senderName = data["sender_name"] ?: "Someone"
        val workspaceName = data["workspace_name"] ?: "Workspace"
        val messageBody = data["body"] ?: ""
        val workspaceId = data["workspace_id"] ?: ""

        Log.d(TAG, "Handling workspace message: workspace=$workspaceName, mentioned=$mentioned")

        if (!mentioned) {
            Log.d(TAG, "User not mentioned in workspace message - skipping notification")
            return
        }

        // Update unread status
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val database = com.daylink.app.data.AppDatabase.get(this@DaylinkFirebaseMessagingService)
                val unreadDao = database.unreadStatusDao()
                unreadDao.incrementUnread(workspaceId, getCurrentUserId())
            } catch (e: Exception) {
                Log.e(TAG, "Failed to update unread status", e)
            }
        }

        // Show notification with workspace context
        showChatNotification(
            title = "$senderName in $workspaceName",
            body = messageBody,
            conversationId = workspaceId,
            isWorkspace = true
        )
    }

    /**
     * Handles batch message notifications (FR-036).
     * Shows summary notification when >10 offline messages accumulated.
     * Example: "127 new messages" when count = 127.
     */
    private fun handleBatchMessageNotification(data: Map<String, String>) {
        val countStr = data["count"]
        val count = countStr?.toIntOrNull() ?: run {
            Log.w(TAG, "Invalid batch message count: $countStr")
            return
        }

        if (count <= 0) {
            Log.w(TAG, "Invalid batch message count: $count")
            return
        }

        Log.d(TAG, "Handling batch message notification: $count messages")

        // Show summary notification
        showChatNotification(
            title = "New Messages",
            body = "$count new messages",
            conversationId = null,
            isWorkspace = false,
            isBatch = true
        )
    }

    /**
     * Shows Android notification for chat message.
     * Tapping notification navigates to ConversationScreen.
     *
     * Bug Fix: Complete notification implementation with proper channels (Bug 3)
     */
    private fun showChatNotification(
        title: String,
        body: String,
        conversationId: String?,
        isWorkspace: Boolean,
        isBatch: Boolean = false
    ) {
        // Determine notification channel based on message type
        val channelId = when {
            isBatch -> NotificationChannelManager.CHANNEL_CHAT_BATCH
            isWorkspace -> NotificationChannelManager.CHANNEL_CHAT_WORKSPACE
            else -> NotificationChannelManager.CHANNEL_CHAT_DM
        }

        // Create deep link intent (if conversationId available)
        val intent = if (conversationId != null) {
            android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
                data = android.net.Uri.parse("daylink://conversation/$conversationId")
                setClass(this@DaylinkFirebaseMessagingService, com.daylink.app.MainActivity::class.java)
                flags = android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
        } else {
            // Batch notification - navigate to chat list
            android.content.Intent(this, com.daylink.app.MainActivity::class.java).apply {
                flags = android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
        }

        val pendingIntent = android.app.PendingIntent.getActivity(
            this,
            conversationId?.hashCode() ?: System.currentTimeMillis().toInt(),
            intent,
            android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
        )

        // Build notification
        val notification = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_email) // TODO: Replace with app icon
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(if (isBatch) NotificationCompat.PRIORITY_DEFAULT else NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .build()

        // Show notification
        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        val notificationId = conversationId?.hashCode() ?: System.currentTimeMillis().toInt()
        notificationManager.notify(notificationId, notification)

        Log.i(TAG, "Chat notification shown: id=$notificationId, channel=$channelId")
    }

    /**
     * Gets current user ID from JWT token.
     * Returns empty string if token not available (should not happen since we gate notifications earlier).
     */
    private fun getCurrentUserId(): String {
        return runBlocking {
            try {
                val tokenStorage = SecureTokenStorage(this@DaylinkFirebaseMessagingService)
                val token = tokenStorage.getToken()
                if (token != null) {
                    JwtTokenExtractor.extractUserIdFromToken(token.accessToken)
                } else {
                    ""
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error extracting user ID from token", e)
                ""
            }
        }
    }
    
    private fun wakeUpDevice() {
        try {
            Log.d(TAG, "Attempting to wake up device")
            
            // Acquire wake lock to wake up device
            val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
            val wakeLock = powerManager.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or 
                PowerManager.ACQUIRE_CAUSES_WAKEUP or 
                PowerManager.ON_AFTER_RELEASE,
                "$TAG:WakeUpDevice"
            )
            
            // Acquire wake lock for 10 seconds to ensure device wakes up
            wakeLock.acquire(10000L)
            
            Log.d(TAG, "Wake lock acquired - device should be awake")
            
            // Release wake lock after a short delay
            CoroutineScope(Dispatchers.IO).launch {
                kotlinx.coroutines.delay(5000L) // Keep awake for 5 seconds
                if (wakeLock.isHeld) {
                    wakeLock.release()
                    Log.d(TAG, "Wake lock released")
                }
            }
            
        } catch (e: Exception) {
            Log.e(TAG, "Failed to wake up device: ${e.message}")
        }
    }

    /**
     * T094: Handles task assignment notifications (FR-042)
     * Shows notification with task title and project name, opens task detail on tap
     *
     * Bug Fix: Use proper notification channel (Bug 3)
     */
    private fun handleTaskAssignedNotification(data: Map<String, String>) {
        val taskId = data["task_id"] ?: ""
        val taskTitle = data["task_title"] ?: "New Task"
        val projectName = data["project_name"] ?: "Unknown Project"
        val assignedBy = data["assigned_by"] ?: "Someone"

        Log.d(TAG, "Handling task assigned notification: task=$taskTitle, project=$projectName, assignedBy=$assignedBy")

        // Show notification with deep link to task detail
        showTaskNotification(
            channelId = NotificationChannelManager.CHANNEL_TASK_ASSIGNMENTS,
            notificationId = taskId.hashCode(),
            title = "Task Assigned: $taskTitle",
            body = "Project: $projectName\nAssigned by: $assignedBy",
            deepLink = "daylink://task/$taskId"
        )
    }

    /**
     * T094: Handles mention in comment notifications (FR-042)
     * Shows notification when user is mentioned in a task comment
     *
     * Bug Fix: Use proper notification channel (Bug 3)
     */
    private fun handleMentionInCommentNotification(data: Map<String, String>) {
        val taskId = data["task_id"] ?: ""
        val taskTitle = data["task_title"] ?: "Task"
        val commentText = data["comment_text"] ?: ""
        val mentionedBy = data["mentioned_by"] ?: "Someone"

        Log.d(TAG, "Handling mention notification: task=$taskTitle, mentionedBy=$mentionedBy")

        // Show notification with deep link to task detail
        showTaskNotification(
            channelId = NotificationChannelManager.CHANNEL_MENTIONS,
            notificationId = (taskId + "mention").hashCode(),
            title = "$mentionedBy mentioned you",
            body = "In $taskTitle: $commentText",
            deepLink = "daylink://task/$taskId"
        )
    }

    /**
     * T094: Handles task status change notifications (FR-042)
     * Shows notification when a task status is updated
     *
     * Bug Fix: Use proper notification channel (Bug 3)
     */
    private fun handleTaskStatusChangedNotification(data: Map<String, String>) {
        val taskId = data["task_id"] ?: ""
        val taskTitle = data["task_title"] ?: "Task"
        val newStatus = data["new_status"] ?: "UNKNOWN"
        val changedBy = data["changed_by"] ?: "Someone"

        Log.d(TAG, "Handling task status change: task=$taskTitle, newStatus=$newStatus, changedBy=$changedBy")

        // Format status for display
        val statusDisplay = newStatus.lowercase().replace("_", " ").replaceFirstChar { it.uppercase() }

        // Show notification with deep link to task detail
        showTaskNotification(
            channelId = NotificationChannelManager.CHANNEL_PROJECT_UPDATES,
            notificationId = (taskId + "status").hashCode(),
            title = "Task Updated: $taskTitle",
            body = "Status changed to $statusDisplay by $changedBy",
            deepLink = "daylink://task/$taskId"
        )
    }

    /**
     * T165: Handles project created notifications
     * Shows notification when a new project is created in the workspace
     *
     * Bug Fix: Use proper notification channel (Bug 3)
     */
    private fun handleProjectCreatedNotification(data: Map<String, String>) {
        val projectId = data["project_id"] ?: ""
        val projectTitle = data["project_title"] ?: "New Project"
        val createdBy = data["created_by"] ?: "Someone"
        val workspaceName = data["workspace_name"] ?: "Unknown Workspace"

        Log.d(TAG, "Handling project created notification: project=$projectTitle, createdBy=$createdBy")

        // Show notification with deep link to project detail
        showTaskNotification(
            channelId = NotificationChannelManager.CHANNEL_PROJECT_UPDATES,
            notificationId = ("project_" + projectId).hashCode(),
            title = "New Project: $projectTitle",
            body = "Created by $createdBy in $workspaceName",
            deepLink = "daylink://project/$projectId"
        )
    }

    /**
     * T165: Handles project updated notifications
     * Shows notification when project progress or status changes
     *
     * Bug Fix: Use proper notification channel (Bug 3)
     */
    private fun handleProjectUpdatedNotification(data: Map<String, String>) {
        val projectId = data["project_id"] ?: ""
        val projectTitle = data["project_title"] ?: "Project"
        val updateType = data["update_type"] ?: "updated"
        val newValue = data["new_value"] ?: ""

        Log.d(TAG, "Handling project updated: project=$projectTitle, type=$updateType")

        val bodyText = when (updateType) {
            "progress" -> "Progress updated to $newValue%"
            "status" -> "Status changed to ${newValue.lowercase().replace("_", " ")}"
            else -> "Project updated"
        }

        // Show notification with deep link to project detail
        showTaskNotification(
            channelId = NotificationChannelManager.CHANNEL_PROJECT_UPDATES,
            notificationId = ("project_update_" + projectId).hashCode(),
            title = "Project Updated: $projectTitle",
            body = bodyText,
            deepLink = "daylink://project/$projectId"
        )
    }

    /**
     * T165: Handles issue assigned notifications
     * Shows notification when an issue is assigned to the user
     *
     * Bug Fix: Use proper notification channel (Bug 3)
     */
    private fun handleIssueAssignedNotification(data: Map<String, String>) {
        val issueId = data["issue_id"] ?: ""
        val issueTitle = data["issue_title"] ?: "New Issue"
        val severity = data["severity"] ?: "MEDIUM"
        val queue = data["queue"] ?: "BUGS"
        val assignedBy = data["assigned_by"] ?: "Someone"

        Log.d(TAG, "Handling issue assigned: issue=$issueTitle, severity=$severity")

        // Format severity and queue for display
        val severityDisplay = severity.lowercase().replaceFirstChar { it.uppercase() }
        val queueDisplay = queue.lowercase().replace("_", " ").replaceFirstChar { it.uppercase() }

        // Show notification with deep link to issue detail
        showTaskNotification(
            channelId = NotificationChannelManager.CHANNEL_ISSUE_TRIAGE,
            notificationId = ("issue_" + issueId).hashCode(),
            title = "Issue Assigned: $issueTitle",
            body = "Queue: $queueDisplay\nSeverity: $severityDisplay\nAssigned by: $assignedBy",
            deepLink = "daylink://issue/$issueId"
        )
    }

    /**
     * T165: Handles issue triaged notifications
     * Shows notification when issue severity/priority is updated during triage
     *
     * Bug Fix: Use proper notification channel (Bug 3)
     */
    private fun handleIssueTriagedNotification(data: Map<String, String>) {
        val issueId = data["issue_id"] ?: ""
        val issueTitle = data["issue_title"] ?: "Issue"
        val newSeverity = data["new_severity"] ?: "MEDIUM"
        val triagedBy = data["triaged_by"] ?: "Someone"

        Log.d(TAG, "Handling issue triaged: issue=$issueTitle, severity=$newSeverity")

        val severityDisplay = newSeverity.lowercase().replaceFirstChar { it.uppercase() }

        // Show notification with deep link to issue detail
        showTaskNotification(
            channelId = NotificationChannelManager.CHANNEL_ISSUE_TRIAGE,
            notificationId = ("issue_triage_" + issueId).hashCode(),
            title = "Issue Triaged: $issueTitle",
            body = "Severity set to $severityDisplay by $triagedBy",
            deepLink = "daylink://issue/$issueId"
        )
    }

    /**
     * T165: Handles issue converted to task notifications
     * Shows notification when an issue is converted to a task
     *
     * Bug Fix: Use proper notification channel (Bug 3)
     */
    private fun handleIssueConvertedNotification(data: Map<String, String>) {
        val issueId = data["issue_id"] ?: ""
        val taskId = data["task_id"] ?: ""
        val issueTitle = data["issue_title"] ?: "Issue"
        val projectName = data["project_name"] ?: "Unknown Project"
        val convertedBy = data["converted_by"] ?: "Someone"

        Log.d(TAG, "Handling issue converted: issue=$issueTitle -> task in $projectName")

        // Show notification with deep link to new task
        showTaskNotification(
            channelId = NotificationChannelManager.CHANNEL_ISSUE_TRIAGE,
            notificationId = ("issue_convert_" + issueId).hashCode(),
            title = "Issue Converted to Task",
            body = "'$issueTitle' converted to task in $projectName by $convertedBy",
            deepLink = "daylink://task/$taskId"
        )
    }

    /**
     * Shows Android notification for task-related events (T094)
     * Creates PendingIntent with deep link for navigation
     */
    private fun showTaskNotification(
        channelId: String,
        notificationId: Int,
        title: String,
        body: String,
        deepLink: String
    ) {
        val intent = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
            data = android.net.Uri.parse(deepLink)
            setClass(this@DaylinkFirebaseMessagingService, com.daylink.app.MainActivity::class.java)
            flags = android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP
        }

        val pendingIntent = android.app.PendingIntent.getActivity(
            this,
            notificationId,
            intent,
            android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        notificationManager.notify(notificationId, notification)

        Log.i(TAG, "Task notification shown: id=$notificationId, channel=$channelId")
    }

    /**
     * Cleanup TTS manager when service is destroyed (Feature 033)
     *
     * NOTE: We DON'T shut down TTS manager in onDestroy() because:
     * - FCM service is destroyed immediately after processing notification
     * - TTS playback is asynchronous - speak() only queues audio
     * - Shutting down TTS immediately prevents audio from playing
     * - TTS manager will be garbage collected when service process terminates
     */
    override fun onDestroy() {
        super.onDestroy()
        // DO NOT shut down TTS manager here - it prevents audio playback
        // The TTS manager will be cleaned up when the process terminates
        Log.d(TAG, "FCM service destroyed, TTS manager left running for async playback")
    }
}