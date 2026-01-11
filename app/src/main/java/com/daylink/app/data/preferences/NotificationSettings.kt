package com.daylink.app.data.preferences

import android.content.Context
import android.content.SharedPreferences
import java.util.concurrent.TimeUnit

/**
 * Centralized preferences manager for notification capture settings.
 *
 * Manages:
 * - Local retention policies (days and max count)
 * - Excluded apps (apps whose notifications should not be captured)
 * - Notification capture filters (ongoing, group summaries)
 *
 * Uses SharedPreferences for persistent storage.
 */
object NotificationSettings {

    private const val PREFS_NAME = "notification_settings"

    // Retention policy defaults
    const val DEFAULT_LOCAL_RETENTION_DAYS = 7
    const val DEFAULT_MAX_NOTIFICATIONS = 1000

    // Keys
    private const val KEY_LOCAL_RETENTION_DAYS = "local_retention_days"
    private const val KEY_MAX_NOTIFICATIONS = "max_notifications"
    private const val KEY_EXCLUDED_APPS = "excluded_apps"
    private const val KEY_CAPTURE_ONGOING = "capture_ongoing_notifications"
    private const val KEY_CAPTURE_GROUP_SUMMARY = "capture_group_summary"

    private fun getPrefs(context: Context): SharedPreferences {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    /**
     * Get local retention days.
     *
     * Notifications older than this threshold will be cleaned up.
     *
     * @param context Android context
     * @return Number of days to retain notifications locally (default: 7)
     */
    fun getLocalRetentionDays(context: Context): Int {
        return getPrefs(context).getInt(KEY_LOCAL_RETENTION_DAYS, DEFAULT_LOCAL_RETENTION_DAYS)
    }

    /**
     * Set local retention days.
     *
     * @param context Android context
     * @param days Number of days to retain notifications (must be > 0)
     */
    fun setLocalRetentionDays(context: Context, days: Int) {
        getPrefs(context).edit().putInt(KEY_LOCAL_RETENTION_DAYS, days).apply()
    }

    /**
     * Get max notifications to keep locally.
     *
     * Enforced via LRU cleanup when limit exceeded.
     *
     * @param context Android context
     * @return Maximum number of notifications to store (default: 1000)
     */
    fun getMaxNotifications(context: Context): Int {
        return getPrefs(context).getInt(KEY_MAX_NOTIFICATIONS, DEFAULT_MAX_NOTIFICATIONS)
    }

    /**
     * Set max notifications to keep locally.
     *
     * @param context Android context
     * @param max Maximum number of notifications (must be > 0)
     */
    fun setMaxNotifications(context: Context, max: Int) {
        getPrefs(context).edit().putInt(KEY_MAX_NOTIFICATIONS, max).apply()
    }

    /**
     * Get excluded apps (apps whose notifications should not be captured).
     *
     * @param context Android context
     * @return Set of package names to exclude from capture
     */
    fun getExcludedApps(context: Context): Set<String> {
        return getPrefs(context).getStringSet(KEY_EXCLUDED_APPS, emptySet()) ?: emptySet()
    }

    /**
     * Set excluded apps.
     *
     * @param context Android context
     * @param apps Set of package names to exclude
     */
    fun setExcludedApps(context: Context, apps: Set<String>) {
        getPrefs(context).edit().putStringSet(KEY_EXCLUDED_APPS, apps).apply()
    }

    /**
     * Add an app to the exclusion list.
     *
     * @param context Android context
     * @param packageName Package name to exclude
     */
    fun addExcludedApp(context: Context, packageName: String) {
        val current = getExcludedApps(context).toMutableSet()
        current.add(packageName)
        setExcludedApps(context, current)
    }

    /**
     * Remove an app from the exclusion list.
     *
     * @param context Android context
     * @param packageName Package name to allow
     */
    fun removeExcludedApp(context: Context, packageName: String) {
        val current = getExcludedApps(context).toMutableSet()
        current.remove(packageName)
        setExcludedApps(context, current)
    }

    /**
     * Check if an app is excluded from capture.
     *
     * @param context Android context
     * @param packageName Package name to check
     * @return true if app is excluded
     */
    fun isAppExcluded(context: Context, packageName: String): Boolean {
        return getExcludedApps(context).contains(packageName)
    }

    /**
     * Get whether to capture ongoing notifications.
     *
     * Ongoing notifications include media playback, downloads, etc.
     *
     * @param context Android context
     * @return true if ongoing notifications should be captured (default: false)
     */
    fun getCaptureOngoing(context: Context): Boolean {
        return getPrefs(context).getBoolean(KEY_CAPTURE_ONGOING, false)
    }

    /**
     * Set whether to capture ongoing notifications.
     *
     * @param context Android context
     * @param capture true to capture ongoing notifications
     */
    fun setCaptureOngoing(context: Context, capture: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_CAPTURE_ONGOING, capture).apply()
    }

    /**
     * Get whether to capture group summary notifications.
     *
     * Group summaries are parent notifications for grouped notifications.
     *
     * @param context Android context
     * @return true if group summaries should be captured (default: false)
     */
    fun getCaptureGroupSummary(context: Context): Boolean {
        return getPrefs(context).getBoolean(KEY_CAPTURE_GROUP_SUMMARY, false)
    }

    /**
     * Set whether to capture group summary notifications.
     *
     * @param context Android context
     * @param capture true to capture group summaries
     */
    fun setCaptureGroupSummary(context: Context, capture: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_CAPTURE_GROUP_SUMMARY, capture).apply()
    }

    /**
     * Calculate retention cutoff timestamp.
     *
     * Notifications with posted_at before this timestamp should be deleted.
     *
     * @param context Android context
     * @return Timestamp in milliseconds (epoch time)
     */
    fun getRetentionCutoffTimestamp(context: Context): Long {
        val retentionDays = getLocalRetentionDays(context)
        return System.currentTimeMillis() - TimeUnit.DAYS.toMillis(retentionDays.toLong())
    }

    /**
     * Reset all notification settings to defaults.
     *
     * Clears all preferences and restores default values.
     *
     * @param context Android context
     */
    fun resetToDefaults(context: Context) {
        getPrefs(context).edit().clear().apply()
    }
}
