package com.daylink.app.notification

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi

/**
 * NotificationChannelManager - Centralized notification channel creation and management
 *
 * Purpose: Creates and manages all notification channels for the app.
 * Ensures consistent notification behavior across different Android versions (Oreo+).
 *
 * Notification Channels (Android 8.0+):
 * 1. CHAT_DM - Direct messages (High priority, sound + vibrate)
 * 2. CHAT_WORKSPACE - Workspace messages with @mentions (High priority, sound)
 * 3. CHAT_BATCH - Batch message summaries (Medium priority, no sound)
 * 4. TASK_ASSIGNMENTS - Task assignments (High priority, sound)
 * 5. MENTIONS - Comment @mentions (High priority, sound + vibrate)
 * 6. PROJECT_UPDATES - Project status updates (Medium priority, sound)
 * 7. ISSUE_TRIAGE - Issue assignments and triage (High priority, sound)
 * 8. WAKE_WORD_SERVICE - Foreground service for wake word detection (Low priority, no sound)
 * 9. BACKGROUND_SYNC - Background sync workers (Low priority, no sound)
 *
 * Usage:
 * ```kotlin
 * // In Application.onCreate() or MainActivity.onCreate()
 * NotificationChannelManager.createAllChannels(context)
 *
 * // Use channel ID in notification builder
 * NotificationCompat.Builder(context, NotificationChannelManager.CHANNEL_CHAT_DM)
 *     .setContentTitle("New Message")
 *     .setContentText("Hello!")
 *     .build()
 * ```
 *
 * Bug Fix: Implements complete notification channel setup (Bug 3)
 */
object NotificationChannelManager {
    private const val TAG = "NotificationChannelMgr"

    // Channel IDs (must match values used in FirebaseMessagingService)
    const val CHANNEL_CHAT_DM = "chat_direct_messages"
    const val CHANNEL_CHAT_WORKSPACE = "chat_workspace_messages"
    const val CHANNEL_CHAT_BATCH = "chat_batch_summary"
    const val CHANNEL_TASK_ASSIGNMENTS = "task_assignments"
    const val CHANNEL_MENTIONS = "mentions"
    const val CHANNEL_PROJECT_UPDATES = "project_updates"
    const val CHANNEL_ISSUE_TRIAGE = "issue_triage"
    const val CHANNEL_WAKE_WORD_SERVICE = "wake_word_service"
    const val CHANNEL_BACKGROUND_SYNC = "background_sync"

    /**
     * Create all notification channels
     *
     * Should be called once during app initialization (Application.onCreate() or MainActivity.onCreate()).
     * Safe to call multiple times - channels are only created once.
     *
     * @param context Application or Activity context
     */
    fun createAllChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            // Create all channels
            createChatDirectMessagesChannel(notificationManager)
            createChatWorkspaceMessagesChannel(notificationManager)
            createChatBatchSummaryChannel(notificationManager)
            createTaskAssignmentsChannel(notificationManager)
            createMentionsChannel(notificationManager)
            createProjectUpdatesChannel(notificationManager)
            createIssueTriageChannel(notificationManager)
            createWakeWordServiceChannel(notificationManager)
            createBackgroundSyncChannel(notificationManager)

            Log.i(TAG, "All notification channels created successfully")
        } else {
            Log.d(TAG, "Notification channels not needed (Android < Oreo)")
        }
    }

    /**
     * CHAT_DM - Direct messages (1:1 conversations)
     *
     * Priority: High (always show notification, sound + vibrate)
     * Use case: User receives a direct message from another user
     * User control: Can disable via channel settings
     */
    @RequiresApi(Build.VERSION_CODES.O)
    private fun createChatDirectMessagesChannel(notificationManager: NotificationManager) {
        val channel = NotificationChannel(
            CHANNEL_CHAT_DM,
            "Direct Messages",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Notifications for direct messages from other users"
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 250, 250, 250) // Short vibration pattern
            setShowBadge(true)
            // Use default notification sound
            val audioAttributes = AudioAttributes.Builder()
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .setUsage(AudioAttributes.USAGE_NOTIFICATION_COMMUNICATION_INSTANT)
                .build()
            setSound(android.provider.Settings.System.DEFAULT_NOTIFICATION_URI, audioAttributes)
        }

        notificationManager.createNotificationChannel(channel)
        Log.d(TAG, "Created channel: $CHANNEL_CHAT_DM")
    }

    /**
     * CHAT_WORKSPACE - Workspace messages (group chats with @mentions)
     *
     * Priority: High (sound, no vibrate)
     * Use case: User is @mentioned in a workspace/group chat
     * User control: Can disable via channel settings
     */
    @RequiresApi(Build.VERSION_CODES.O)
    private fun createChatWorkspaceMessagesChannel(notificationManager: NotificationManager) {
        val channel = NotificationChannel(
            CHANNEL_CHAT_WORKSPACE,
            "Workspace Messages",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Notifications when you are @mentioned in workspace chats"
            enableVibration(false) // No vibration for workspace messages
            setShowBadge(true)
            // Use default notification sound
            val audioAttributes = AudioAttributes.Builder()
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .setUsage(AudioAttributes.USAGE_NOTIFICATION_COMMUNICATION_INSTANT)
                .build()
            setSound(android.provider.Settings.System.DEFAULT_NOTIFICATION_URI, audioAttributes)
        }

        notificationManager.createNotificationChannel(channel)
        Log.d(TAG, "Created channel: $CHANNEL_CHAT_WORKSPACE")
    }

    /**
     * CHAT_BATCH - Batch message summaries (offline message accumulation)
     *
     * Priority: Medium (no sound, no vibrate)
     * Use case: User comes online after being offline, receives summary of missed messages
     * User control: Can disable via channel settings
     */
    @RequiresApi(Build.VERSION_CODES.O)
    private fun createChatBatchSummaryChannel(notificationManager: NotificationManager) {
        val channel = NotificationChannel(
            CHANNEL_CHAT_BATCH,
            "Message Summaries",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Summary notifications for multiple missed messages"
            enableVibration(false)
            setSound(null, null) // No sound for batch summaries
            setShowBadge(true)
        }

        notificationManager.createNotificationChannel(channel)
        Log.d(TAG, "Created channel: $CHANNEL_CHAT_BATCH")
    }

    /**
     * TASK_ASSIGNMENTS - Task assignment notifications
     *
     * Priority: High (sound, no vibrate)
     * Use case: User is assigned a new task
     * User control: Can disable via channel settings
     */
    @RequiresApi(Build.VERSION_CODES.O)
    private fun createTaskAssignmentsChannel(notificationManager: NotificationManager) {
        val channel = NotificationChannel(
            CHANNEL_TASK_ASSIGNMENTS,
            "Task Assignments",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Notifications when tasks are assigned to you"
            enableVibration(false)
            setShowBadge(true)
            // Use default notification sound
            val audioAttributes = AudioAttributes.Builder()
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .build()
            setSound(android.provider.Settings.System.DEFAULT_NOTIFICATION_URI, audioAttributes)
        }

        notificationManager.createNotificationChannel(channel)
        Log.d(TAG, "Created channel: $CHANNEL_TASK_ASSIGNMENTS")
    }

    /**
     * MENTIONS - Comment @mentions
     *
     * Priority: High (sound + vibrate)
     * Use case: User is @mentioned in a task/issue comment
     * User control: Can disable via channel settings
     */
    @RequiresApi(Build.VERSION_CODES.O)
    private fun createMentionsChannel(notificationManager: NotificationManager) {
        val channel = NotificationChannel(
            CHANNEL_MENTIONS,
            "Mentions",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Notifications when someone mentions you in comments"
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 150, 100, 150) // Double-pulse vibration
            setShowBadge(true)
            // Use default notification sound
            val audioAttributes = AudioAttributes.Builder()
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .build()
            setSound(android.provider.Settings.System.DEFAULT_NOTIFICATION_URI, audioAttributes)
        }

        notificationManager.createNotificationChannel(channel)
        Log.d(TAG, "Created channel: $CHANNEL_MENTIONS")
    }

    /**
     * PROJECT_UPDATES - Project status and progress updates
     *
     * Priority: Medium (sound, no vibrate)
     * Use case: Project progress updates, status changes, new projects
     * User control: Can disable via channel settings
     */
    @RequiresApi(Build.VERSION_CODES.O)
    private fun createProjectUpdatesChannel(notificationManager: NotificationManager) {
        val channel = NotificationChannel(
            CHANNEL_PROJECT_UPDATES,
            "Project Updates",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Notifications for project progress and status updates"
            enableVibration(false)
            setShowBadge(true)
            // Use default notification sound (quieter than High priority)
            val audioAttributes = AudioAttributes.Builder()
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .build()
            setSound(android.provider.Settings.System.DEFAULT_NOTIFICATION_URI, audioAttributes)
        }

        notificationManager.createNotificationChannel(channel)
        Log.d(TAG, "Created channel: $CHANNEL_PROJECT_UPDATES")
    }

    /**
     * ISSUE_TRIAGE - Issue assignments and triage updates
     *
     * Priority: High (sound, no vibrate)
     * Use case: User is assigned an issue, issue severity changes
     * User control: Can disable via channel settings
     */
    @RequiresApi(Build.VERSION_CODES.O)
    private fun createIssueTriageChannel(notificationManager: NotificationManager) {
        val channel = NotificationChannel(
            CHANNEL_ISSUE_TRIAGE,
            "Issue Triage",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Notifications for issue assignments and triage updates"
            enableVibration(false)
            setShowBadge(true)
            // Use default notification sound
            val audioAttributes = AudioAttributes.Builder()
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .build()
            setSound(android.provider.Settings.System.DEFAULT_NOTIFICATION_URI, audioAttributes)
        }

        notificationManager.createNotificationChannel(channel)
        Log.d(TAG, "Created channel: $CHANNEL_ISSUE_TRIAGE")
    }

    /**
     * WAKE_WORD_SERVICE - Foreground service notification
     *
     * Priority: Low (no sound, no vibrate, minimally visible)
     * Use case: Persistent notification for wake word detection foreground service
     * User control: Cannot disable (required for foreground service)
     */
    @RequiresApi(Build.VERSION_CODES.O)
    private fun createWakeWordServiceChannel(notificationManager: NotificationManager) {
        val channel = NotificationChannel(
            CHANNEL_WAKE_WORD_SERVICE,
            "Background Services",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Persistent notification for voice assistant background services"
            enableVibration(false)
            setSound(null, null) // No sound for service notifications
            setShowBadge(false)
        }

        notificationManager.createNotificationChannel(channel)
        Log.d(TAG, "Created channel: $CHANNEL_WAKE_WORD_SERVICE")
    }

    /**
     * BACKGROUND_SYNC - Background sync operations foreground service
     *
     * Priority: Low (no sound, no vibrate, minimally visible)
     * Use case: Foreground notification for background sync workers (InstalledAppsSyncWorker, AdvancedFilterSyncWorker)
     * User control: Cannot disable (required for foreground service on Android 12+)
     */
    @RequiresApi(Build.VERSION_CODES.O)
    private fun createBackgroundSyncChannel(notificationManager: NotificationManager) {
        val channel = NotificationChannel(
            CHANNEL_BACKGROUND_SYNC,
            "Background Sync",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Background sync operations for app filters and notifications"
            enableVibration(false)
            setSound(null, null) // No sound for background sync
            setShowBadge(false)
        }

        notificationManager.createNotificationChannel(channel)
        Log.d(TAG, "Created channel: $CHANNEL_BACKGROUND_SYNC")
    }

    /**
     * Delete a notification channel
     *
     * Use case: Remove deprecated channels during app updates
     * WARNING: Deleting a channel also deletes user preferences for that channel
     *
     * @param context Application or Activity context
     * @param channelId ID of channel to delete
     */
    fun deleteChannel(context: Context, channelId: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.deleteNotificationChannel(channelId)
            Log.i(TAG, "Deleted notification channel: $channelId")
        }
    }
}
