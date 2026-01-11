package com.daylink.app.ui.wizard

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.daylink.app.services.NotificationListenerService

/**
 * Permission utilities for the Setup Wizard.
 *
 * Provides helper functions and Composable utilities for managing permissions
 * in the Setup Wizard flow, including:
 * - Notification listener permission (BIND_NOTIFICATION_LISTENER_SERVICE)
 * - POST_NOTIFICATIONS permission (Android 13+)
 * - RECORD_AUDIO permission (for wake word activation)
 * - Battery optimization exemption (REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
 *
 * This utility follows the existing patterns in NotificationListenerService
 * and NotificationPermissionScreen, adapted for the Setup Wizard.
 *
 * @since 2025-12-18
 * @see NotificationListenerService
 * @see com.daylink.app.ui.notifications.NotificationPermissionScreen
 */
object PermissionUtils {

    /**
     * Check if notification listener permission is granted.
     *
     * This permission allows the app to receive notifications from other apps
     * via NotificationListenerService.
     *
     * @param context Application context
     * @return true if permission granted, false otherwise
     * @see NotificationListenerService.isPermissionGranted
     */
    fun isNotificationListenerEnabled(context: Context): Boolean {
        val enabledListeners = Settings.Secure.getString(
            context.contentResolver,
            "enabled_notification_listeners"
        ) ?: return false

        val componentName = ComponentName(context, NotificationListenerService::class.java)
        return enabledListeners.contains(componentName.flattenToString()) ||
               enabledListeners.contains(context.packageName)
    }

    /**
     * Open the notification listener settings page.
     *
     * Opens the system settings screen where users can enable notification access
     * for the app. The user must manually find the app in the list and toggle it on.
     *
     * @param context Application context
     * @see NotificationListenerService.openSettings
     */
    fun openNotificationListenerSettings(context: Context) {
        val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    /**
     * Check if POST_NOTIFICATIONS permission is granted (Android 13+).
     *
     * This permission is required on Android 13+ (API 33+) to post notifications
     * to the user. On older versions, this permission is always granted.
     *
     * @param context Application context
     * @return true if permission granted or not required, false if denied
     */
    fun isPostNotificationsGranted(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true // Not required on Android 12 and below
        }
    }

    /**
     * Check if POST_NOTIFICATIONS permission is required.
     *
     * Returns true on Android 13+ (API 33+), false on older versions.
     * Use this to conditionally show UI elements related to this permission.
     *
     * @return true if permission is required on this Android version
     */
    fun isPostNotificationsRequired(): Boolean {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    }

    /**
     * Check if microphone permission is granted.
     *
     * This permission is required for wake word activation ("Hey Assistant")
     * and voice input features.
     *
     * @param context Application context
     * @return true if permission granted, false otherwise
     */
    fun isMicrophonePermissionGranted(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * Open app notification settings.
     *
     * Opens the system settings screen for the app's notification settings.
     * This is useful for directing users to re-enable notifications if they
     * were previously denied.
     *
     * @param context Application context
     */
    fun openAppNotificationSettings(context: Context) {
        val intent = Intent().apply {
            when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.O -> {
                    action = Settings.ACTION_APP_NOTIFICATION_SETTINGS
                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                }
                else -> {
                    action = Settings.ACTION_APPLICATION_DETAILS_SETTINGS
                    data = Uri.fromParts("package", context.packageName, null)
                }
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    /**
     * Check if battery optimization is disabled (exemption granted).
     *
     * This checks if the app is exempt from battery optimization (Doze mode).
     * Apps exempt from battery optimization can run background tasks more reliably,
     * which is important for notification listener services and other background work.
     *
     * @param context Application context
     * @return true if app is exempt from battery optimization, false otherwise
     */
    fun isBatteryOptimizationDisabled(context: Context): Boolean {
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        return powerManager.isIgnoringBatteryOptimizations(context.packageName)
    }

    /**
     * Open battery optimization settings.
     *
     * Opens the system settings screen where users can exempt the app from
     * battery optimization. This allows the app to run background tasks
     * more reliably without being restricted by Doze mode.
     *
     * Note: This requires the REQUEST_IGNORE_BATTERY_OPTIMIZATIONS permission
     * to be declared in AndroidManifest.xml.
     *
     * @param context Application context
     */
    fun openBatteryOptimizationSettings(context: Context) {
        val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
        }
        context.startActivity(intent)
    }
}

/**
 * Composable that monitors notification listener permission and calls callback when changed.
 *
 * This monitors the permission state and detects changes when the user returns from
 * the system settings screen. It uses lifecycle events to check permission state
 * on resume.
 *
 * **Usage**:
 * ```kotlin
 * NotificationListenerPermissionMonitor { granted ->
 *     if (granted) {
 *         // Permission was granted - proceed to next step
 *     }
 * }
 * ```
 *
 * @param onPermissionChanged Callback invoked when permission state changes
 */
@Composable
fun NotificationListenerPermissionMonitor(
    onPermissionChanged: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var lastKnownState by remember {
        mutableStateOf(PermissionUtils.isNotificationListenerEnabled(context))
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val currentState = PermissionUtils.isNotificationListenerEnabled(context)
                if (currentState != lastKnownState) {
                    lastKnownState = currentState
                    onPermissionChanged(currentState)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }
}

/**
 * Composable helper for requesting POST_NOTIFICATIONS permission.
 *
 * Returns a function that, when called, launches the system permission dialog
 * for POST_NOTIFICATIONS (Android 13+). On older versions, the callback is
 * immediately invoked with granted=true.
 *
 * **Usage**:
 * ```kotlin
 * val requestPermission = rememberPostNotificationPermissionLauncher { granted ->
 *     if (granted) {
 *         // Permission granted - proceed
 *     } else {
 *         // Permission denied - show rationale
 *     }
 * }
 *
 * Button(onClick = requestPermission) {
 *     Text("Grant Permission")
 * }
 * ```
 *
 * @param onResult Callback invoked with the permission result
 * @return Function to invoke the permission request
 */
@Composable
fun rememberPostNotificationPermissionLauncher(
    onResult: (Boolean) -> Unit
): () -> Unit {
    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        onResult(granted)
    }

    return {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            onResult(true) // Auto-grant on older versions
        }
    }
}

/**
 * Composable helper for requesting RECORD_AUDIO permission.
 *
 * Returns a function that, when called, launches the system permission dialog
 * for RECORD_AUDIO. This permission is required for wake word activation.
 *
 * **Usage**:
 * ```kotlin
 * val requestPermission = rememberMicrophonePermissionLauncher { granted ->
 *     if (granted) {
 *         // Permission granted - enable wake word
 *     } else {
 *         // Permission denied - fall back to button activation
 *     }
 * }
 *
 * Button(onClick = requestPermission) {
 *     Text("Grant Microphone Access")
 * }
 * ```
 *
 * @param onResult Callback invoked with the permission result
 * @return Function to invoke the permission request
 */
@Composable
fun rememberMicrophonePermissionLauncher(
    onResult: (Boolean) -> Unit
): () -> Unit {
    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        onResult(granted)
    }

    return {
        launcher.launch(Manifest.permission.RECORD_AUDIO)
    }
}

/**
 * Composable that monitors battery optimization exemption and calls callback when changed.
 *
 * This monitors the battery optimization exemption state and detects changes when
 * the user returns from the system settings screen. It uses lifecycle events to
 * check exemption state on resume.
 *
 * **Usage**:
 * ```kotlin
 * BatteryOptimizationMonitor { exempted ->
 *     if (exempted) {
 *         // Battery optimization disabled - proceed to next step
 *     }
 * }
 * ```
 *
 * @param onPermissionChanged Callback invoked when exemption state changes
 */
@Composable
fun BatteryOptimizationMonitor(
    onPermissionChanged: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var lastKnownState by remember {
        mutableStateOf(PermissionUtils.isBatteryOptimizationDisabled(context))
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val currentState = PermissionUtils.isBatteryOptimizationDisabled(context)
                if (currentState != lastKnownState) {
                    lastKnownState = currentState
                    onPermissionChanged(currentState)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }
}
