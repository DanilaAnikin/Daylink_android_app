package com.daylink.app.util

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.util.Log

/**
 * T095: Notification channels for task collaboration
 * Creates and manages notification channels per Android O+ requirements
 */
object NotificationChannels {

    private const val TAG = "NotificationChannels"

    // Channel IDs
    const val CHANNEL_TASK_ASSIGNMENTS = "task_assignments"
    const val CHANNEL_MENTIONS = "mentions"
    const val CHANNEL_PROJECT_UPDATES = "project_updates"
    const val CHANNEL_BACKGROUND_SYNC = "background_sync"

    // Channel Names
    private const val NAME_TASK_ASSIGNMENTS = "Task Assignments"
    private const val NAME_MENTIONS = "Mentions"
    private const val NAME_PROJECT_UPDATES = "Project Updates"
    private const val NAME_BACKGROUND_SYNC = "Background Sync"

    // Channel Descriptions
    private const val DESC_TASK_ASSIGNMENTS = "Notifications when tasks are assigned to you"
    private const val DESC_MENTIONS = "Notifications when you are mentioned in comments"
    private const val DESC_PROJECT_UPDATES = "Notifications for project and task status changes"
    private const val DESC_BACKGROUND_SYNC = "Background sync operations for app filters and notifications"

    /**
     * Creates all notification channels
     * Must be called from Application.onCreate() for Android O+
     */
    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            // Task Assignments channel (high priority)
            val taskAssignmentsChannel = NotificationChannel(
                CHANNEL_TASK_ASSIGNMENTS,
                NAME_TASK_ASSIGNMENTS,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = DESC_TASK_ASSIGNMENTS
                enableVibration(true)
                enableLights(true)
                setShowBadge(true)
            }

            // Mentions channel (high priority)
            val mentionsChannel = NotificationChannel(
                CHANNEL_MENTIONS,
                NAME_MENTIONS,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = DESC_MENTIONS
                enableVibration(true)
                enableLights(true)
                setShowBadge(true)
            }

            // Project Updates channel (default priority)
            val projectUpdatesChannel = NotificationChannel(
                CHANNEL_PROJECT_UPDATES,
                NAME_PROJECT_UPDATES,
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = DESC_PROJECT_UPDATES
                enableVibration(false)
                enableLights(true)
                setShowBadge(true)
            }

            // Background Sync channel (low priority)
            val backgroundSyncChannel = NotificationChannel(
                CHANNEL_BACKGROUND_SYNC,
                NAME_BACKGROUND_SYNC,
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = DESC_BACKGROUND_SYNC
                enableVibration(false)
                enableLights(false)
                setShowBadge(false)
            }

            // Create all channels
            notificationManager.createNotificationChannels(
                listOf(
                    taskAssignmentsChannel,
                    mentionsChannel,
                    projectUpdatesChannel,
                    backgroundSyncChannel
                )
            )

            Log.i(TAG, "Notification channels created successfully")
        } else {
            Log.d(TAG, "Android version < O, notification channels not required")
        }
    }

    /**
     * Deletes all notification channels (for testing or reset)
     */
    fun deleteAllChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.deleteNotificationChannel(CHANNEL_TASK_ASSIGNMENTS)
            notificationManager.deleteNotificationChannel(CHANNEL_MENTIONS)
            notificationManager.deleteNotificationChannel(CHANNEL_PROJECT_UPDATES)
            notificationManager.deleteNotificationChannel(CHANNEL_BACKGROUND_SYNC)
            Log.i(TAG, "All notification channels deleted")
        }
    }

    /**
     * Checks if a specific channel is enabled
     */
    fun isChannelEnabled(context: Context, channelId: String): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = notificationManager.getNotificationChannel(channelId)
            return channel?.importance != NotificationManager.IMPORTANCE_NONE
        }
        return true // Pre-O versions don't have channel concept
    }
}
