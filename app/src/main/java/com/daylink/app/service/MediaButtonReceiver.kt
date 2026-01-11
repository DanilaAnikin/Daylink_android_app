/**
 * MediaButtonReceiver.kt - Bluetooth Headset Button Broadcast Receiver
 *
 * Part of Android Native Refactoring (Feature 017) implementing Bluetooth headset button
 * event capture and delegation to MediaButtonService. Acts as entry point for media button
 * presses from Bluetooth devices, wired headsets, and system media controls.
 *
 * **Architecture Layer**: Service Layer - Broadcast Receiver
 * **Service Type**: BroadcastReceiver (system-invoked on media button events)
 * **Lifecycle**: Registered in AndroidManifest.xml, invoked by Android on ACTION_MEDIA_BUTTON
 *
 * **Key Responsibilities**:
 * - Receive ACTION_MEDIA_BUTTON broadcast from Android system
 * - Extract KeyEvent from intent (KEYCODE_MEDIA_PLAY_PAUSE, KEYCODE_HEADSETHOOK)
 * - Start MediaButtonService in foreground mode to handle button press
 * - Consume broadcast to prevent other apps from handling the event
 *
 * **Supported Key Codes**:
 * - KEYCODE_MEDIA_PLAY_PAUSE - Bluetooth headset play/pause button
 * - KEYCODE_HEADSETHOOK - Wired headset button
 *
 * **Event Flow**:
 * 1. User presses Bluetooth headset button
 * 2. Android system sends ACTION_MEDIA_BUTTON broadcast
 * 3. MediaButtonReceiver.onReceive() invoked
 * 4. Extract KeyEvent (ACTION_DOWN event only)
 * 5. Start MediaButtonService with keyEvent extra
 * 6. Abort broadcast to consume event (prevent other apps handling)
 * 7. MediaButtonService handles short/long press logic
 *
 * **Integration**:
 * Works in tandem with MediaSessionCompat in MediaButtonService for proper Bluetooth
 * priority and media session control. Receiver provides redundancy for older Android
 * versions that don't support MediaSessionCompat callbacks.
 *
 * **Thread Safety**: onReceive() runs on main thread (broadcast receiver contract)
 *
 * @since 2025-01-14 (Phase 3)
 * @see MediaButtonService
 * @see KeyEvent
 * @see Intent.ACTION_MEDIA_BUTTON
 */
package com.daylink.app.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import android.view.KeyEvent

/**
 * MediaButtonReceiver - Captures media button events and delegates to MediaButtonService
 *
 * Lightweight broadcast receiver that forwards media button presses to service for processing.
 * Registered in AndroidManifest.xml with ACTION_MEDIA_BUTTON intent filter.
 *
 * **Receiver Flow**:
 * 1. onReceive() - Android calls when media button pressed
 * 2. Check intent action = ACTION_MEDIA_BUTTON
 * 3. Extract KeyEvent from EXTRA_KEY_EVENT
 * 4. Filter ACTION_DOWN events for PLAY_PAUSE or HEADSETHOOK
 * 5. Create service intent with keyEvent extra
 * 6. Start MediaButtonService in foreground mode
 * 7. Abort broadcast to consume event
 *
 * **Usage (Automatic)**:
 * ```xml
 * <!-- AndroidManifest.xml -->
 * <receiver android:name=".service.MediaButtonReceiver">
 *     <intent-filter>
 *         <action android:name="android.intent.action.MEDIA_BUTTON"/>
 *     </intent-filter>
 * </receiver>
 * ```
 *
 * **Note**: Supplements MediaSessionCompat for comprehensive media button handling.
 */
class MediaButtonReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context?, intent: Intent?) {
        if (Intent.ACTION_MEDIA_BUTTON == intent?.action) {
            @Suppress("DEPRECATION")
            val keyEvent = intent.getParcelableExtra<KeyEvent>(Intent.EXTRA_KEY_EVENT)
            
            Log.d("MediaButtonReceiver", "Media button received: ${keyEvent?.keyCode}")
            
            if (keyEvent?.action == KeyEvent.ACTION_DOWN) {
                when (keyEvent.keyCode) {
                    KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                    KeyEvent.KEYCODE_HEADSETHOOK -> {
                        Log.d("MediaButtonReceiver", "🔘 Starting MediaButtonService for keyEvent: ${keyEvent.keyCode}")
                        
                        // Start the MediaButtonService to handle the button press
                        val serviceIntent = Intent(context, MediaButtonService::class.java).apply {
                            action = Intent.ACTION_MEDIA_BUTTON
                            putExtra(Intent.EXTRA_KEY_EVENT, keyEvent)
                        }
                        
                        context?.startForegroundService(serviceIntent)
                        Log.d("MediaButtonReceiver", "📡 MediaButtonService start command sent")
                        
                        // Consume the event to prevent other apps from handling it
                        abortBroadcast()
                    }
                }
            }
        }
    }
}