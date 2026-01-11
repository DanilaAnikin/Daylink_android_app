package com.daylink.app.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * DTO for a single installed app
 *
 * Represents metadata for one installed app on the device.
 * Used in bulk sync requests to backend.
 *
 * @property appPackageName Android package name (e.g., "com.slack")
 * @property appName App display name (e.g., "Slack")
 * @property appIconBase64 Base64-encoded PNG icon (<150KB), optional
 */
@Serializable
data class InstalledAppDto(
    @SerialName("app_package_name") val appPackageName: String,
    @SerialName("app_name") val appName: String,
    @SerialName("app_icon_base64") val appIconBase64: String? = null
)

/**
 * Request body for bulk sync of installed apps
 *
 * Sends complete snapshot of all installed apps on the device.
 * Backend will diff against existing records and update accordingly.
 *
 * @property deviceId Unique device identifier (Android ID or UUID)
 * @property apps List of all installed apps on the device
 */
@Serializable
data class InstalledAppsSyncRequest(
    @SerialName("device_id") val deviceId: String,
    val apps: List<InstalledAppDto>
)

/**
 * Response from bulk sync operation
 *
 * Provides statistics about the sync operation:
 * - How many apps were added (new installs)
 * - How many apps were updated (name/icon changes)
 * - How many apps were removed (uninstalled)
 *
 * @property success Whether sync completed successfully
 * @property deviceId Device ID that was synced
 * @property totalSynced Total number of apps in the request
 * @property appsAdded Number of new apps added
 * @property appsUpdated Number of existing apps updated
 * @property appsRemoved Number of apps removed (uninstalled)
 * @property syncedAt Timestamp of sync completion (ISO 8601)
 */
@Serializable
data class InstalledAppsSyncResponse(
    val success: Boolean,
    @SerialName("device_id") val deviceId: String,
    @SerialName("total_apps") val totalSynced: Int,
    @SerialName("apps_added") val appsAdded: Int,
    @SerialName("apps_updated") val appsUpdated: Int,
    @SerialName("apps_removed") val appsRemoved: Int,
    @SerialName("synced_at") val syncedAt: String
)

/**
 * DTO for a unique installed app across devices
 *
 * Represents a deduplicated app entry with aggregated metadata.
 * Used for dropdown filters and app selection UI.
 *
 * @property appPackageName Android package name (e.g., "com.slack")
 * @property appName App display name (e.g., "Slack")
 * @property appIconBase64 Base64-encoded PNG icon (<150KB), optional
 * @property deviceCount Number of devices with this app installed
 * @property lastSyncedAt Last sync timestamp for this app (ISO 8601)
 */
@Serializable
data class UniqueAppDto(
    @SerialName("app_package_name") val appPackageName: String,
    @SerialName("app_name") val appName: String,
    @SerialName("app_icon_base64") val appIconBase64: String?,
    @SerialName("device_count") val deviceCount: Int,
    @SerialName("last_synced_at") val lastSyncedAt: String? = null
)

/**
 * Response for unique apps query
 *
 * Returns deduplicated list of apps across all devices in workspace.
 *
 * @property apps List of unique apps
 * @property total Total number of unique apps (before pagination if applicable)
 */
@Serializable
data class UniqueAppsResponse(
    val apps: List<UniqueAppDto>,
    val total: Int
)
