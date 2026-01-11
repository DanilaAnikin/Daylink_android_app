/**
 * MediaButtonService.kt - Bluetooth Headset Voice Recognition Service (Realtime-Only)
 *
 * Part of Android Native Refactoring (Feature 017) implementing hands-free voice interaction
 * via Bluetooth headset buttons. Handles media button presses (short/long press) and launches
 * VoiceRealtimeActivity for WebSocket-based voice sessions.
 *
 * **Architecture Layer**: Service Layer - Foreground Media Session Service
 * **Service Type**: START_STICKY Foreground Service (no notification)
 * **Lifecycle**: Started by MediaButtonReceiver or explicit intent, runs until stopped
 *
 * **Key Responsibilities**:
 * - Detect short/long press on Bluetooth headset button
 * - Launch VoiceRealtimeActivity for Realtime voice sessions
 * - MediaSessionCompat integration for proper Bluetooth priority
 *
 * **Media Button Handling**:
 * - Short press: Launch VoiceRealtimeActivity
 * - Long press (threshold from AppSettings): Launch VoiceRealtimeActivity
 * - MediaSessionCompat integration for proper Bluetooth priority
 * - BroadcastReceiver fallback for older Android versions
 *
 * **State Management**:
 * - buttonPressStartTime: Tracks long press duration
 * - isLongPressHandled: Prevents duplicate handling
 *
 * @since 2025-01-14 (Phase 3)
 * @see MediaButtonReceiver
 * @see VoiceRealtimeActivity
 * @see AppSettings
 */
package com.daylink.app.service

import android.app.*
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.os.Build
import android.os.IBinder
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import android.util.Log
import android.view.KeyEvent
import com.daylink.app.settings.AppSettings
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import com.daylink.app.data.repository.VoiceSessionRepository
import com.daylink.app.VoiceRealtimeActivity

/**
 * MediaButtonService - Handles Bluetooth headset button presses for Realtime voice sessions
 *
 * Manages media button detection and launches VoiceRealtimeActivity for WebSocket-based
 * voice sessions.
 *
 * **Service Flow**:
 * 1. onCreate() - Initialize MediaSession, AudioManager, register broadcast receivers
 * 2. onStartCommand() - Handle media button event
 * 3. handleMediaButtonEvent() - Track short/long press timing
 * 4. launchVoiceRealtimeActivity() - Launch VoiceRealtimeActivity for voice sessions
 * 5. onDestroy() - Cleanup MediaSession
 *
 * **Usage (Automatic - via MediaButtonReceiver)**:
 * ```kotlin
 * // Service automatically started when Bluetooth headset button pressed
 * // No manual invocation needed - handled by Android media session framework
 * ```
 *
 * **Configuration**:
 * - Long press threshold: AppSettings.getLongPressThresholdMs() (default: 500ms)
 */

/**
 * Hilt EntryPoint for dependency injection in Service context.
 * Services don't support constructor injection, so we use EntryPointAccessors.
 */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface MediaButtonServiceEntryPoint {
    fun voiceSessionRepository(): VoiceSessionRepository
}

class MediaButtonService : Service() {

    private var audioManager: AudioManager? = null
    private var buttonPressStartTime: Long = 0
    private var isLongPressHandled = false

    // MediaSession for proper media button handling
    private var mediaSession: MediaSessionCompat? = null

    // MediaSession callback to handle media button events
    private val mediaSessionCallback = object : MediaSessionCompat.Callback() {
        override fun onMediaButtonEvent(mediaButtonEvent: Intent?): Boolean {
            Log.d("MediaButtonService", "MediaSession onMediaButtonEvent called")
            val keyEvent = mediaButtonEvent?.getParcelableExtra<KeyEvent>(Intent.EXTRA_KEY_EVENT)
            if (keyEvent != null) {
                Log.d("MediaButtonService", "Processing media button via MediaSession - keyCode: ${keyEvent.keyCode}, action: ${keyEvent.action}")
                handleMediaButtonEvent(keyEvent)
                return true // Consume the event
            }
            return super.onMediaButtonEvent(mediaButtonEvent)
        }

        override fun onPlay() {
            Log.d("MediaButtonService", "MediaSession onPlay called")
            handleShortPress()
        }

        override fun onPause() {
            Log.d("MediaButtonService", "MediaSession onPause called")
        }
    }

    /**
     * Lazy initialization of VoiceSessionRepository via Hilt EntryPoint.
     * Used for Realtime voice sessions when AppSettings.VoiceSystem.REALTIME is configured.
     */
    private val voiceSessionRepository: VoiceSessionRepository by lazy {
        val entryPoint = EntryPointAccessors.fromApplication(
            applicationContext,
            MediaButtonServiceEntryPoint::class.java
        )
        entryPoint.voiceSessionRepository()
    }

    private val mediaButtonReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (Intent.ACTION_MEDIA_BUTTON == intent?.action) {
                val keyEvent = intent.getParcelableExtra<KeyEvent>(Intent.EXTRA_KEY_EVENT)
                when (keyEvent?.keyCode) {
                    KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                    KeyEvent.KEYCODE_HEADSETHOOK -> {
                        handleMediaButtonEvent(keyEvent)
                    }
                }
            }
        }
    }
    
    private fun handleMediaButtonEvent(keyEvent: KeyEvent) {
        Log.d("MediaButtonService", "handleMediaButtonEvent called - action: ${keyEvent.action}, keyCode: ${keyEvent.keyCode}")

        when (keyEvent.action) {
            KeyEvent.ACTION_DOWN -> {
                Log.d("MediaButtonService", "Media button pressed down")
                buttonPressStartTime = System.currentTimeMillis()
                isLongPressHandled = false
            }
            KeyEvent.ACTION_UP -> {
                val pressDuration = System.currentTimeMillis() - buttonPressStartTime
                val threshold = AppSettings.getLongPressThresholdMs(this)
                Log.d("MediaButtonService", "Media button released after ${pressDuration}ms (threshold: ${threshold}ms)")

                if (!isLongPressHandled) {
                    if (pressDuration >= threshold) {
                        Log.d("MediaButtonService", "Long press detected - launching VoiceRealtimeActivity")
                        handleLongPress()
                    } else {
                        Log.d("MediaButtonService", "Short press detected - launching VoiceRealtimeActivity")
                        handleShortPress()
                    }
                } else {
                    Log.d("MediaButtonService", "Press already handled, ignoring")
                }
            }
        }
    }
    
    private fun handleLongPress() {
        isLongPressHandled = true
        Log.e("MediaButtonService", "════════════════════════════════════════════════════════════")
        Log.e("MediaButtonService", "handleLongPress: Long press detected - preparing to launch VoiceRealtimeActivity with auto-start")
        Log.e("MediaButtonService", "════════════════════════════════════════════════════════════")

        if (isRealtimeSystemActive()) {
            Log.e("MediaButtonService", "handleLongPress: Ignoring - Realtime session already active")
            return
        }

        Log.e("MediaButtonService", "handleLongPress: No active session detected, launching VoiceRealtimeActivity")
        launchVoiceRealtimeActivity()
    }

    // ==================== Voice Session Management ====================

    /**
     * Check if the Realtime voice system (WebSocket) is currently active.
     */
    private fun isRealtimeSystemActive(): Boolean {
        return voiceSessionRepository.isSessionActive()
    }

    /**
     * Launch VoiceRealtimeActivity for Realtime voice sessions.
     */
    private fun launchVoiceRealtimeActivity() {
        try {
            val intent = Intent(this, VoiceRealtimeActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                putExtra(VoiceRealtimeActivity.EXTRA_LAUNCHED_BY_MEDIA_BUTTON, true)
                putExtra(VoiceRealtimeActivity.EXTRA_AUTO_START_SESSION, true)
            }
            Log.e("MediaButtonService", "launchVoiceRealtimeActivity: Starting VoiceRealtimeActivity")
            Log.e("MediaButtonService", "  Flags: FLAG_ACTIVITY_NEW_TASK | FLAG_ACTIVITY_SINGLE_TOP")
            Log.e("MediaButtonService", "  EXTRA_AUTO_START_SESSION = true")
            Log.e("MediaButtonService", "  EXTRA_LAUNCHED_BY_MEDIA_BUTTON = true")
            startActivity(intent)
            Log.e("MediaButtonService", "launchVoiceRealtimeActivity: Activity launch initiated successfully")
        } catch (e: Exception) {
            Log.e("MediaButtonService", "launchVoiceRealtimeActivity: FAILED to launch: ${e.message}", e)
        }
    }

    private fun handleShortPress() {
        isLongPressHandled = true
        Log.d("MediaButtonService", "Short press detected - launching VoiceRealtimeActivity")

        if (isRealtimeSystemActive()) {
            Log.d("MediaButtonService", "Ignoring short press - Realtime session already active")
            return
        }

        launchVoiceRealtimeActivity()
    }

    override fun onCreate() {
        super.onCreate()
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager

        // Initialize MediaSession for proper media button handling
        initializeMediaSession()

        // Register for media button events
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_MEDIA_BUTTON)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(mediaButtonReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(mediaButtonReceiver, filter)
        }

        Log.d("MediaButtonService", "Media Button Service created with MediaSession")
    }

    private fun initializeMediaSession() {
        try {
            // Create MediaSession with MediaButtonReceiver as the component
            val mediaButtonReceiver = ComponentName(this, MediaButtonReceiver::class.java)
            mediaSession = MediaSessionCompat(this, "VoiceAssistantMediaSession", mediaButtonReceiver, null)

            // Set the callback to handle media button events
            mediaSession?.setCallback(mediaSessionCallback)

            // Set up playback state - this is important for media button handling
            val playbackState = PlaybackStateCompat.Builder()
                .setActions(PlaybackStateCompat.ACTION_PLAY or PlaybackStateCompat.ACTION_PAUSE or PlaybackStateCompat.ACTION_PLAY_PAUSE)
                .setState(PlaybackStateCompat.STATE_STOPPED, 0L, 1.0f)
                .build()
            mediaSession?.setPlaybackState(playbackState)

            // Activate the session
            mediaSession?.isActive = true

            Log.d("MediaButtonService", "MediaSession initialized and activated")
        } catch (e: Exception) {
            Log.e("MediaButtonService", "Failed to initialize MediaSession", e)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.d("MediaButtonService", "onStartCommand called - action: ${intent?.action}, startId: $startId")

        // Handle media button intent if this service was started by one
        if (Intent.ACTION_MEDIA_BUTTON == intent?.action) {
            val keyEvent = intent.getParcelableExtra<KeyEvent>(Intent.EXTRA_KEY_EVENT)
            when (keyEvent?.keyCode) {
                KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                KeyEvent.KEYCODE_HEADSETHOOK -> {
                    Log.d("MediaButtonService", "Direct media button intent received")
                    handleMediaButtonEvent(keyEvent)
                }
            }
        }

        return START_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        try {
            unregisterReceiver(mediaButtonReceiver)
        } catch (e: Exception) {
            Log.w("MediaButtonService", "Receiver not registered")
        }

        // Clean up MediaSession
        try {
            mediaSession?.isActive = false
            mediaSession?.release()
            mediaSession = null
            Log.d("MediaButtonService", "MediaSession released")
        } catch (e: Exception) {
            Log.w("MediaButtonService", "Error releasing MediaSession", e)
        }

        Log.d("MediaButtonService", "Media Button Service destroyed")
    }

    override fun onBind(intent: Intent?): IBinder? = null
}