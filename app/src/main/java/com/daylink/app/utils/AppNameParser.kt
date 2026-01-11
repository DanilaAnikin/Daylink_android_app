// utils/AppNameParser.kt
package com.daylink.app.utils

/**
 * Utility for parsing app names from enhanced or legacy format.
 *
 * **Feature**: 033 - Android Notifications System
 * **Phase**: 2 - Bug Fix (App Name Display)
 *
 * Centralizes app name parsing logic to ensure consistent behavior across the app.
 *
 * **Format Support**:
 * - Enhanced format: "AppLabel|com.package.name" (e.g., "Instagram|com.instagram.android")
 * - Legacy format: "com.package.name" (falls back to capitalizing last segment)
 *
 * **Examples**:
 * - "Instagram|com.instagram.android" → getFriendlyName() = "Instagram"
 * - "Gmail|com.google.android.gm" → getFriendlyName() = "Gmail"
 * - "Mattermost|com.mattermost.rn" → getFriendlyName() = "Mattermost"
 * - "com.whatsapp" → getFriendlyName() = "Whatsapp" (legacy fallback)
 *
 * **Why This Exists**:
 * - Fixes bug where NotificationFilterEngine showed "Android" instead of "Instagram"
 * - Ensures consistent parsing between Notification.kt and NotificationFilterEngine.kt
 * - Single source of truth for app name extraction logic
 *
 * @see com.daylink.app.domain.models.Notification Uses this for friendlySourceApp
 * @see com.daylink.app.utils.NotificationFilterEngine Uses this for filtering reasons
 */
object AppNameParser {
    /**
     * Extract friendly app name from source app string.
     *
     * @param sourceApp Source app in format "AppLabel|PackageName" or "PackageName"
     * @return Friendly app name (e.g., "Instagram", "Gmail") or null if sourceApp is null/blank
     *
     * **Examples**:
     * - "Instagram|com.instagram.android" → "Instagram"
     * - "Gmail|com.google.android.gm" → "Gmail"
     * - "com.whatsapp" → "Whatsapp" (legacy fallback)
     * - null → null
     * - "" → null
     */
    fun getFriendlyName(sourceApp: String?): String? {
        if (sourceApp.isNullOrBlank()) return null

        // Check for enhanced format: "AppLabel|com.package.name"
        if (sourceApp.contains("|")) {
            val parts = sourceApp.split("|", limit = 2)
            return parts[0]  // Return the friendly app name
        }

        // Fallback for legacy format: capitalize last segment of package name
        return sourceApp.substringAfterLast(".").replaceFirstChar { it.uppercase() }
    }

    /**
     * Extract package name from source app string.
     *
     * @param sourceApp Source app in format "AppLabel|PackageName" or "PackageName"
     * @return Package name (e.g., "com.instagram.android") or null if sourceApp is null/blank
     *
     * **Examples**:
     * - "Instagram|com.instagram.android" → "com.instagram.android"
     * - "Gmail|com.google.android.gm" → "com.google.android.gm"
     * - "com.whatsapp" → "com.whatsapp"
     * - null → null
     * - "" → null
     */
    fun getPackageName(sourceApp: String?): String? {
        if (sourceApp.isNullOrBlank()) return null

        // Check for enhanced format: "AppLabel|com.package.name"
        if (sourceApp.contains("|")) {
            val parts = sourceApp.split("|", limit = 2)
            return if (parts.size > 1) parts[1] else sourceApp
        }

        // Legacy format: sourceApp is the package name
        return sourceApp
    }
}
