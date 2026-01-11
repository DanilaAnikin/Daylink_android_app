package com.daylink.app.util

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.text.TextUtils

object NotificationHelper {
    
    private const val ENABLED_NOTIFICATION_LISTENERS = "enabled_notification_listeners"
    
    /**
     * Check if notification listener permission is granted
     */
    fun isNotificationServiceEnabled(context: Context): Boolean {
        val packageName = context.packageName
        val flat = Settings.Secure.getString(
            context.contentResolver,
            ENABLED_NOTIFICATION_LISTENERS
        )
        
        if (!TextUtils.isEmpty(flat)) {
            val names = flat.split(":".toRegex()).dropLastWhile { it.isEmpty() }.toTypedArray()
            for (name in names) {
                val componentName = ComponentName.unflattenFromString(name)
                val nameMatch = componentName != null && TextUtils.equals(packageName, componentName.packageName)
                if (nameMatch) {
                    return true
                }
            }
        }
        return false
    }
    
    /**
     * Open notification listener settings
     */
    fun openNotificationListenerSettings(context: Context) {
        try {
            val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        } catch (e: Exception) {
            // Fallback to general settings if specific settings not available
            val intent = Intent(Settings.ACTION_SETTINGS)
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }
    
    /**
     * Check if the service is currently running
     */
    fun isNotificationListenerRunning(context: Context): Boolean {
        // This is a more advanced check - for now, assume if permission is granted, service is running
        return isNotificationServiceEnabled(context)
    }
}