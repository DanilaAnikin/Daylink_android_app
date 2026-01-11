// domain/manager/AppMetadataManager.kt
package com.daylink.app.domain.manager

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.util.Base64
import timber.log.Timber
import java.io.ByteArrayOutputStream
import kotlin.math.min
import kotlin.math.sqrt

/**
 * AppMetadataManager - Extracts installed app metadata for notification filter sync
 *
 * **Purpose**: Scan device for installed apps and extract metadata (package name, app name, icon)
 * for syncing to backend notification filter API.
 *
 * **Features**:
 * - Extract all user-installed apps (excludes system apps)
 * - Extract app metadata: packageName, appName (loadLabel), icon (loadIcon)
 * - Icon encoding: Drawable → Bitmap → PNG → Base64
 * - Icon size validation: if PNG > 150KB, resize to fit
 * - Graceful handling of missing icons (placeholder)
 *
 * **Icon Encoding Pipeline**:
 * 1. Load icon via ApplicationInfo.loadIcon() → Drawable
 * 2. Convert Drawable → Bitmap (handle both BitmapDrawable and others)
 * 3. Encode Bitmap → PNG bytes (lossless compression)
 * 4. Validate PNG size: if > 150KB, resize bitmap and re-encode
 * 5. Encode PNG bytes → Base64 string (NO_WRAP flag for single line)
 *
 * **Performance**:
 * - Typical device: 50-200 apps
 * - Extraction time: ~2-5 seconds for 100 apps
 * - Icon encoding: ~25-50ms per icon (PNG compression + Base64)
 * - Total sync time: <10s for 100 apps (extraction + API POST)
 *
 * **Error Handling**:
 * - Missing icon: Log warning, use placeholder icon (1x1 transparent PNG)
 * - PackageManager exception: Log error, skip app
 * - Icon encoding failure: Log error, skip app
 *
 * Feature: 039-notifications-filters (Phase 9 - User Story 3)
 * Reference: specs/039-notifications-filters/research.md (Section 2 - WebP/PNG encoding)
 * Tasks: T094-T098
 *
 * @param context Application context for PackageManager access
 */
class AppMetadataManager(private val context: Context) {

    companion object {
        private const val TAG = "AppMetadataManager"
        private const val MAX_ICON_SIZE_BYTES = 150 * 1024 // 150KB
        private const val INITIAL_ICON_SIZE = 192 // Target icon size (192x192)
        private const val MIN_ICON_SIZE = 48 // Minimum icon size (48x48)
    }

    /**
     * Extract metadata for all installed user apps
     *
     * **Algorithm**:
     * 1. Query PackageManager for all installed packages
     * 2. Filter to user-facing apps (has launcher intent OR updated system app)
     * 3. Exclude hidden system components (no launcher intent + system app)
     * 4. For each app:
     *    a. Extract package name
     *    b. Load app name via loadLabel()
     *    c. Load icon via loadIcon() → encode to PNG → Base64
     *    d. Validate icon size, resize if needed
     * 5. Return list of AppMetadata
     *
     * **Performance**: ~2-5s for 100 apps (blocking operation, run in background)
     *
     * @return List of AppMetadata (packageName, appName, iconBase64)
     */
    fun extractInstalledApps(): List<AppMetadata> {
        android.util.Log.i(TAG, "Starting extraction of installed apps")
        Timber.i("$TAG: Starting extraction of installed apps")
        val startTime = System.currentTimeMillis()

        val packageManager = try {
            android.util.Log.d(TAG, "Getting PackageManager...")
            context.packageManager
        } catch (e: Exception) {
            android.util.Log.e(TAG, "❌ Failed to get PackageManager", e)
            Timber.e(e, "$TAG: Failed to get PackageManager")
            throw e
        }

        android.util.Log.d(TAG, "Querying installed packages...")
        val installedPackages = try {
            packageManager.getInstalledPackages(PackageManager.GET_META_DATA)
        } catch (e: Exception) {
            android.util.Log.e(TAG, "❌ Failed to get installed packages", e)
            Timber.e(e, "$TAG: Failed to get installed packages")
            throw e
        }

        android.util.Log.i(TAG, "Found ${installedPackages.size} total installed packages")
        Timber.d("$TAG: Found ${installedPackages.size} total installed packages")

        android.util.Log.d(TAG, "Filtering and extracting user-facing apps...")
        var processedCount = 0
        var includedAppCount = 0
        var failedCount = 0
        var systemAppSkipped = 0
        var criticalAppCount = 0

        val appMetadataList = installedPackages.mapNotNull { packageInfo ->
            processedCount++
            try {
                val applicationInfo = packageInfo.applicationInfo ?: return@mapNotNull null
                val packageName = packageInfo.packageName

                // CRITICAL: Always include default SMS/messaging apps (Google Messages, Samsung Messages, etc.)
                // These are essential for notification filtering and must NEVER be excluded
                val criticalMessagingApps = setOf(
                    "com.google.android.apps.messaging",  // Google Messages
                    "com.android.messaging",              // AOSP Messages
                    "com.samsung.android.messaging",      // Samsung Messages
                    "com.samsung.android.mms",            // Samsung MMS
                    "com.lge.message",                    // LG Messages
                    "com.htc.sense.mms",                  // HTC Messages
                    "com.sonyericsson.conversations"      // Sony Messages
                )

                if (criticalMessagingApps.contains(packageName)) {
                    android.util.Log.e(TAG, "🔥 CRITICAL: Found messaging app: $packageName - FORCING INCLUSION")
                    Timber.e("$TAG: CRITICAL MESSAGING APP FOUND: $packageName - FORCING INCLUSION")
                    criticalAppCount++
                    includedAppCount++

                    val appName = extractAppName(applicationInfo, packageManager)
                    val iconBase64 = extractAppIcon(applicationInfo, packageManager, packageName)

                    android.util.Log.i(TAG, "  ✅ CRITICAL APP EXTRACTED: $packageName ($appName)")
                    return@mapNotNull AppMetadata(
                        packageName = packageName,
                        appName = appName,
                        iconBase64 = iconBase64
                    )
                }

                // FIX ISSUE 1: Include ALL apps (system + user), no filtering
                // User wants ALL installed packages for complete notification filtering coverage
                // This includes:
                // - User-installed apps (not FLAG_SYSTEM)
                // - Updated system apps (FLAG_UPDATED_SYSTEM_APP)
                // - System apps with launcher intent (Camera, Phone, Settings, etc.)
                // - System apps without launcher intent (frameworks, services, etc.)
                val isSystemApp = (applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                val isUpdatedSystemApp = (applicationInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
                val hasLauncherIntent = hasLauncherIntent(packageName, packageManager)

                // Log inclusion reason for debugging
                when {
                    !isSystemApp -> Timber.v("$TAG: Including user app: $packageName")
                    isUpdatedSystemApp -> Timber.v("$TAG: Including updated system app: $packageName")
                    hasLauncherIntent -> Timber.v("$TAG: Including system app with launcher: $packageName")
                    else -> Timber.v("$TAG: Including system app without launcher: $packageName")
                }

                includedAppCount++

                // Extract metadata
                android.util.Log.v(TAG, "Extracting metadata for app #$includedAppCount: $packageName")

                val appName = extractAppName(applicationInfo, packageManager)
                val iconBase64 = extractAppIcon(applicationInfo, packageManager, packageName)

                android.util.Log.d(TAG, "  ✅ Extracted: $packageName ($appName) - icon: ${iconBase64.length} chars")
                Timber.d("$TAG: Extracted metadata for $packageName: appName=$appName, icon=${iconBase64.length} chars")

                AppMetadata(
                    packageName = packageName,
                    appName = appName,
                    iconBase64 = iconBase64
                )
            } catch (e: Exception) {
                failedCount++
                android.util.Log.e(TAG, "  ❌ Failed to extract: ${packageInfo.packageName}", e)
                Timber.e(e, "$TAG: Failed to extract metadata for package: ${packageInfo.packageName}")
                null
            }
        }

        val elapsedMs = System.currentTimeMillis() - startTime
        android.util.Log.i(TAG, "Extraction complete: processed=$processedCount, included=$includedAppCount, " +
                "extracted=${appMetadataList.size}, failed=$failedCount, system_skipped=$systemAppSkipped, " +
                "critical_messaging_apps=$criticalAppCount, time=${elapsedMs}ms")
        Timber.i("$TAG: Extracted ${appMetadataList.size} apps in ${elapsedMs}ms (critical_messaging_apps=$criticalAppCount)")

        return appMetadataList
    }

    /**
     * Check if app has a launcher intent (is user-facing)
     *
     * User-facing apps have MAIN intent with LAUNCHER category.
     * This includes apps like Messages, Phone, Camera, etc.
     *
     * @param packageName Package to check
     * @param packageManager PackageManager instance
     * @return true if app has launcher intent, false otherwise
     */
    private fun hasLauncherIntent(packageName: String, packageManager: PackageManager): Boolean {
        return try {
            val intent = android.content.Intent(android.content.Intent.ACTION_MAIN, null).apply {
                addCategory(android.content.Intent.CATEGORY_LAUNCHER)
                setPackage(packageName)
            }
            val activities = packageManager.queryIntentActivities(intent, 0)
            activities.isNotEmpty()
        } catch (e: Exception) {
            Timber.w(e, "$TAG: Failed to check launcher intent for $packageName")
            false
        }
    }

    /**
     * Extract app display name
     *
     * @param applicationInfo App information
     * @param packageManager PackageManager instance
     * @return App display name (e.g., "Slack")
     */
    private fun extractAppName(
        applicationInfo: ApplicationInfo,
        packageManager: PackageManager
    ): String {
        return try {
            applicationInfo.loadLabel(packageManager).toString()
        } catch (e: Exception) {
            Timber.w(e, "$TAG: Failed to load app name for ${applicationInfo.packageName}, using package name")
            applicationInfo.packageName
        }
    }

    /**
     * Extract app icon and encode as PNG Base64
     *
     * **Pipeline**:
     * 1. Load icon via loadIcon() → Drawable
     * 2. Convert Drawable → Bitmap
     * 3. Encode Bitmap → PNG bytes
     * 4. Validate size: if > 150KB, resize and re-encode
     * 5. Encode PNG bytes → Base64 string
     *
     * **Fallback**: If icon loading fails, return placeholder icon (1x1 transparent PNG)
     *
     * @param applicationInfo App information
     * @param packageManager PackageManager instance
     * @param packageName Package name (for logging)
     * @return Base64-encoded PNG icon
     */
    private fun extractAppIcon(
        applicationInfo: ApplicationInfo,
        packageManager: PackageManager,
        packageName: String
    ): String {
        return try {
            // Step 1: Load icon drawable
            val iconDrawable = applicationInfo.loadIcon(packageManager)

            // Step 2: Convert drawable to bitmap
            var bitmap = drawableToBitmap(iconDrawable)

            // Step 3: Encode to PNG and validate size
            var pngBytes = encodeBitmapToPng(bitmap)

            // Step 4: If PNG > 150KB, resize bitmap to fit
            if (pngBytes.size > MAX_ICON_SIZE_BYTES) {
                Timber.d("$TAG: Icon for $packageName is ${pngBytes.size} bytes (> 150KB), resizing")
                bitmap = resizeBitmapToFit(bitmap, pngBytes.size)
                pngBytes = encodeBitmapToPng(bitmap)
                Timber.d("$TAG: Resized icon for $packageName to ${pngBytes.size} bytes")
            }

            // Step 5: Encode PNG bytes to Base64
            val base64Icon = Base64.encodeToString(pngBytes, Base64.NO_WRAP)
            Timber.v("$TAG: Encoded icon for $packageName: ${pngBytes.size} bytes → ${base64Icon.length} chars")

            base64Icon
        } catch (e: Exception) {
            Timber.w(e, "$TAG: Failed to load icon for $packageName, using placeholder")
            getPlaceholderIconBase64()
        }
    }

    /**
     * Convert Drawable to Bitmap
     *
     * Handles both BitmapDrawable (direct cast) and other drawables (render to canvas).
     *
     * @param drawable Input drawable
     * @return Bitmap representation
     */
    private fun drawableToBitmap(drawable: Drawable): Bitmap {
        // Fast path: If already a BitmapDrawable, extract bitmap directly
        if (drawable is BitmapDrawable && drawable.bitmap != null) {
            return drawable.bitmap
        }

        // Slow path: Render drawable to bitmap via Canvas
        val width = if (drawable.intrinsicWidth > 0) drawable.intrinsicWidth else INITIAL_ICON_SIZE
        val height = if (drawable.intrinsicHeight > 0) drawable.intrinsicHeight else INITIAL_ICON_SIZE

        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)

        return bitmap
    }

    /**
     * Encode Bitmap to PNG bytes
     *
     * Uses PNG format (lossless compression) for high quality.
     * Quality parameter (100) means no additional compression beyond PNG's lossless algorithm.
     *
     * @param bitmap Input bitmap
     * @return PNG-encoded byte array
     */
    private fun encodeBitmapToPng(bitmap: Bitmap): ByteArray {
        val outputStream = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, outputStream)
        return outputStream.toByteArray()
    }

    /**
     * Resize bitmap to fit within MAX_ICON_SIZE_BYTES
     *
     * **Algorithm**:
     * 1. Calculate target size: scale down by sqrt(currentSize / targetSize)
     * 2. Ensure target size ≥ MIN_ICON_SIZE (48x48)
     * 3. Create scaled bitmap using Bitmap.createScaledBitmap
     *
     * **Example**: If 512x512 PNG = 300KB, scale to ~350x350 to reach ~150KB
     *
     * @param bitmap Original bitmap
     * @param currentSizeBytes Current PNG size in bytes
     * @return Resized bitmap
     */
    private fun resizeBitmapToFit(bitmap: Bitmap, currentSizeBytes: Int): Bitmap {
        // Calculate scale factor to reach target size
        // PNG size roughly scales with pixel count, so use sqrt for dimension scaling
        val scaleFactor = sqrt(MAX_ICON_SIZE_BYTES.toDouble() / currentSizeBytes)

        val targetWidth = (bitmap.width * scaleFactor).toInt()
        val targetHeight = (bitmap.height * scaleFactor).toInt()

        // Ensure minimum size (48x48)
        val finalWidth = maxOf(targetWidth, MIN_ICON_SIZE)
        val finalHeight = maxOf(targetHeight, MIN_ICON_SIZE)

        Timber.d("$TAG: Resizing bitmap from ${bitmap.width}x${bitmap.height} to ${finalWidth}x${finalHeight}")

        return Bitmap.createScaledBitmap(bitmap, finalWidth, finalHeight, true)
    }

    /**
     * Get placeholder icon for apps with missing icons
     *
     * Returns a 1x1 transparent PNG encoded as Base64.
     * Minimal size to avoid unnecessary data transfer.
     *
     * @return Base64-encoded 1x1 transparent PNG
     */
    private fun getPlaceholderIconBase64(): String {
        // Create 1x1 transparent bitmap
        val placeholderBitmap = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
        placeholderBitmap.eraseColor(android.graphics.Color.TRANSPARENT)

        // Encode to PNG → Base64
        val pngBytes = encodeBitmapToPng(placeholderBitmap)
        return Base64.encodeToString(pngBytes, Base64.NO_WRAP)
    }
}

/**
 * AppMetadata - Data class for app metadata
 *
 * Represents metadata for a single installed app.
 * Used for API request body to POST /sync-metadata endpoint.
 *
 * @property packageName Android package name (e.g., "com.slack")
 * @property appName App display name (e.g., "Slack")
 * @property iconBase64 Base64-encoded PNG icon (<150KB)
 */
data class AppMetadata(
    val packageName: String,
    val appName: String,
    val iconBase64: String
)
