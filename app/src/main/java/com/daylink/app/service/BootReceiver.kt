/**
 * BootReceiver.kt - Device Boot Startup Broadcast Receiver
 *
 * Part of Android Native Refactoring (Feature 017) implementing automatic service startup
 * on device boot. Ensures WakeWordService starts automatically when device powers on,
 * enabling hands-free voice assistant access immediately after boot.
 *
 * **Architecture Layer**: Service Layer - System Broadcast Receiver
 * **Service Type**: BroadcastReceiver (system-invoked on boot complete)
 * **Lifecycle**: Registered in AndroidManifest.xml, invoked by Android on boot events
 *
 * **Key Responsibilities**:
 * - Receive ACTION_BOOT_COMPLETED or ACTION_LOCKED_BOOT_COMPLETED broadcast
 * - Check RECORD_AUDIO permission (required for WakeWordService)
 * - Start WakeWordService in foreground mode if permission granted
 * - Handle Android O+ foreground service requirements
 *
 * **Boot Events Handled**:
 * - ACTION_BOOT_COMPLETED - Standard boot completion (Android < 7.0)
 * - ACTION_LOCKED_BOOT_COMPLETED - Direct Boot mode completion (Android 7.0+)
 *
 * **Permission Check**:
 * Only starts WakeWordService if RECORD_AUDIO permission granted. This prevents
 * service crash due to missing microphone permission. User must grant permission
 * before boot receiver can start wake word detection.
 *
 * **Android O+ Compatibility**:
 * Uses ContextCompat.startForegroundService() for Android O+ to comply with foreground
 * service restrictions. Falls back to context.startService() for older versions.
 *
 * **Usage (Automatic)**:
 * ```xml
 * <!-- AndroidManifest.xml -->
 * <receiver android:name=".service.BootReceiver">
 *     <intent-filter>
 *         <action android:name="android.intent.action.BOOT_COMPLETED"/>
 *         <action android:name="android.intent.action.LOCKED_BOOT_COMPLETED"/>
 *     </intent-filter>
 * </receiver>
 *
 * <uses-permission android:name="android.permission.RECEIVE_BOOT_COMPLETED"/>
 * ```
 *
 * **Thread Safety**: onReceive() runs on main thread (broadcast receiver contract)
 *
 * @since 2025-01-14 (Phase 3)
 * @see WakeWordService
 * @see Manifest.permission.RECEIVE_BOOT_COMPLETED
 * @see Manifest.permission.RECORD_AUDIO
 */
package com.daylink.app

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
// import com.daylink.app.service.NotificationSyncWorker // Disabled - legacy Feature 030
import com.daylink.app.service.WakeWordService
import java.util.concurrent.TimeUnit

/**
 * BootReceiver - Starts WakeWordService on device boot
 *
 * Lightweight broadcast receiver that automatically starts wake word detection service
 * when device powers on, if user has granted microphone permission.
 *
 * **Boot Flow**:
 * 1. Device boots → Android sends ACTION_BOOT_COMPLETED broadcast
 * 2. BootReceiver.onReceive() invoked
 * 3. Check RECORD_AUDIO permission granted
 * 4. If granted → Start WakeWordService in foreground
 * 5. WakeWordService begins continuous wake word detection
 * 6. Reschedule WorkManager periodic tasks (T126 - Feature 033)
 *
 * **Permission Requirement**:
 * - RECEIVE_BOOT_COMPLETED - Required in manifest
 * - RECORD_AUDIO - Runtime permission, checked before starting service
 */
class BootReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "BootReceiver"
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED ||
            intent.action == Intent.ACTION_LOCKED_BOOT_COMPLETED) {

            Log.d(TAG, "Device boot completed, starting services and rescheduling WorkManager tasks")

            // Only start if mic permission is granted
            if (ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
            ) {
                val serviceIntent = Intent(context, WakeWordService::class.java)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    ContextCompat.startForegroundService(context, serviceIntent)
                } else {
                    context.startService(serviceIntent)
                }
                Log.d(TAG, "WakeWordService started after boot")
            } else {
                Log.w(TAG, "RECORD_AUDIO permission not granted, skipping WakeWordService startup")
            }

            // T126: Reschedule WorkManager periodic tasks (Feature 033)
            // DISABLED: NotificationSyncWorker uses legacy CapturedNotification model
            // rescheduleNotificationSync(context)

            // TODO: Restore WebSocket connection if app was active before reboot
            // This would require checking if user is authenticated and workspace is active
            Log.d(TAG, "WebSocket restoration not yet implemented - will connect when app opens")
        }
    }

    /**
     * Reschedule periodic NotificationSyncWorker after device reboot (T126)
     *
     * DISABLED: NotificationSyncWorker uses legacy CapturedNotification model from Feature 030
     *
     * WorkManager persists work requests across reboots, but we reschedule
     * to ensure consistency and apply any configuration changes.
     *
     * **Task**: T126 - Feature 033 Phase 10
     */
    /*
    private fun rescheduleNotificationSync(context: Context) {
        try {
            Log.d(TAG, "Rescheduling periodic NotificationSyncWorker")

            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val periodicSyncWork = PeriodicWorkRequestBuilder<NotificationSyncWorker>(
                15, // repeat interval
                TimeUnit.MINUTES
            )
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "NotificationSync_Feature033",
                ExistingPeriodicWorkPolicy.KEEP, // Keep existing to avoid duplicate work
                periodicSyncWork
            )

            Log.i(TAG, "NotificationSyncWorker rescheduled successfully")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to reschedule NotificationSyncWorker", e)
        }
    }
    */
}
