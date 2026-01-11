package com.daylink.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.daylink.app.ui.screens.voice.VoiceSessionScreen
import com.daylink.app.ui.screens.voice.VoiceSessionViewModel
import com.daylink.app.ui.theme.AppTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * VoiceRealtimeActivity - Lock screen capable host for VoiceSessionScreen
 *
 * This activity is launched by MediaButtonService when a media button is pressed
 * and the app is configured to use the Realtime voice system. It can also be
 * launched directly by Android system voice intents (VOICE_COMMAND, ASSIST, RECOGNIZE_SPEECH).
 *
 * Features:
 * - Shows over lock screen (setShowWhenLocked, setTurnScreenOn)
 * - Hosts VoiceSessionScreen composable
 * - Launched by MediaButtonService on media button press
 * - Launched by Android system for voice assistant activation
 * - Auto-starts voice session via both onCreate() and onNewIntent() paths
 *
 * Auto-Start Implementation - Handles BOTH Lifecycle Paths:
 * - COLD START: onCreate() → processAutoStartIntent() → triggerAutoStartSession()
 * - WARM START: onNewIntent() → processAutoStartIntent() → triggerAutoStartSession()
 *
 * Auto-Start Triggers (any of these will trigger auto-start):
 * - MediaButtonService sets EXTRA_AUTO_START_SESSION=true in intent
 * - System launches with ACTION_VOICE_COMMAND (voice assistant button)
 * - System launches with ACTION_ASSIST (assistant shortcut)
 * - System launches with RECOGNIZE_SPEECH (speech recognition request)
 *
 * Auto-Start Flow:
 * - processAutoStartIntent() detects flag OR system voice intent and calls triggerAutoStartSession()
 * - triggerAutoStartSession() directly calls viewModel.startSession() after 800ms delay
 * - autoStartProcessed flag prevents double-triggering
 * - Flag is removed after processing to prevent re-triggering on rotation
 *
 * @see VoiceSessionScreen for the actual voice session UI
 * @see MediaButtonService for the media button handling logic
 */
@AndroidEntryPoint
class VoiceRealtimeActivity : ComponentActivity() {

    companion object {
        private const val TAG = "VoiceRealtimeActivity"
        const val EXTRA_LAUNCHED_BY_MEDIA_BUTTON = "launched_by_media_button"
        const val EXTRA_AUTO_START_SESSION = "auto_start_session"
    }

    /**
     * ViewModel instance - hoisted to Activity level for direct access in lifecycle methods
     * This allows onCreate()/onNewIntent() to call startSession() directly without going through Compose
     */
    private val voiceSessionViewModel: VoiceSessionViewModel by viewModels()

    /**
     * Track if we've already processed auto-start to prevent double-trigger.
     * Reset in onPause() so next media button press works.
     */
    private var autoStartProcessed = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Log.e(TAG, "════════════════════════════════════════════════════════════")
        Log.e(TAG, "onCreate called - Activity starting (COLD START)")
        Log.e(TAG, "savedInstanceState is null: ${savedInstanceState == null}")
        Log.e(TAG, "════════════════════════════════════════════════════════════")

        // Log permission status for diagnostics
        val hasRecordPermission = ContextCompat.checkSelfPermission(
            this, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        Log.e(TAG, "onCreate: RECORD_AUDIO permission granted: $hasRecordPermission")

        // Configure for lock screen appearance
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            Log.e(TAG, "onCreate: Configured for lock screen (API 27+)")
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
            )
            Log.e(TAG, "onCreate: Configured for lock screen (legacy flags)")
        }

        // CRITICAL: Handle auto-start for COLD START
        // Only process if this is a fresh launch (savedInstanceState == null)
        if (savedInstanceState == null) {
            Log.e(TAG, "onCreate: Fresh launch detected - processing auto-start intent")
            processAutoStartIntent(intent, "onCreate")
        } else {
            Log.e(TAG, "onCreate: Activity recreated from savedInstanceState - skipping auto-start")
        }

        setContent {
            AppTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    // Pass the Activity-level ViewModel to the screen
                    VoiceSessionScreen(
                        onNavigateBack = { finish() },
                        viewModel = voiceSessionViewModel
                    )
                }
            }
        }
    }

    /**
     * Called when the activity is re-launched while at the top of the activity stack (singleTop mode).
     * This happens when MediaButtonService launches the activity while it's already running.
     * CRITICAL: This is the WARM START path - handle auto-start here!
     */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        Log.e(TAG, "════════════════════════════════════════════════════════════")
        Log.e(TAG, "onNewIntent called - Activity re-launched via singleTop (WARM START)")
        Log.e(TAG, "════════════════════════════════════════════════════════════")

        setIntent(intent) // CRITICAL: Update activity's intent

        val autoStart = intent.getBooleanExtra(EXTRA_AUTO_START_SESSION, false)
        val mediaButton = intent.getBooleanExtra(EXTRA_LAUNCHED_BY_MEDIA_BUTTON, false)
        Log.e(TAG, "onNewIntent: autoStart=$autoStart, mediaButton=$mediaButton")

        // CRITICAL: Handle auto-start for WARM START (app in background)
        processAutoStartIntent(intent, "onNewIntent")
    }

    /**
     * Called when activity becomes visible.
     * Auto-start is now handled in onCreate()/onNewIntent(), not here.
     */
    override fun onResume() {
        super.onResume()
        Log.e(TAG, "════════════════════════════════════════════════════════════")
        Log.e(TAG, "onResume called - Activity is now fully visible and has focus")
        Log.e(TAG, "autoStartProcessed flag: $autoStartProcessed")
        Log.e(TAG, "════════════════════════════════════════════════════════════")

        // Log permission status on resume for diagnostics
        val hasRecordPermission = ContextCompat.checkSelfPermission(
            this, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        Log.e(TAG, "onResume: RECORD_AUDIO permission granted: $hasRecordPermission")
    }

    /**
     * Called when activity is paused (losing focus or going to background).
     * Reset the autoStartProcessed flag so next media button press works.
     */
    override fun onPause() {
        super.onPause()
        Log.e(TAG, "onPause called - resetting autoStartProcessed flag")
        autoStartProcessed = false
    }

    /**
     * Process auto-start intent for both cold and warm start paths.
     * Called from onCreate() (cold start) and onNewIntent() (warm start).
     *
     * Auto-start is triggered when:
     * 1. EXTRA_AUTO_START_SESSION flag is explicitly set (from MediaButtonService)
     * 2. Activity is launched via system voice intents (VOICE_COMMAND, ASSIST, RECOGNIZE_SPEECH)
     *    - These intents are sent by Android when user activates voice assistant
     *    - They don't include our custom flag, so we detect them by action
     *
     * @param intent The intent to process
     * @param source The lifecycle method that called this (for logging)
     */
    private fun processAutoStartIntent(intent: Intent?, source: String) {
        if (intent == null) {
            Log.e(TAG, "processAutoStartIntent from $source: Intent is null, skipping")
            return
        }

        // Check explicit auto-start flag from MediaButtonService
        val hasExplicitFlag = intent.getBooleanExtra(EXTRA_AUTO_START_SESSION, false)

        // Check if launched by system voice intent (should also auto-start)
        val action = intent.action
        val isSystemVoiceIntent = action == Intent.ACTION_VOICE_COMMAND ||
                                   action == Intent.ACTION_ASSIST ||
                                   action == "android.speech.action.RECOGNIZE_SPEECH"

        val shouldAutoStart = hasExplicitFlag || isSystemVoiceIntent

        Log.e(TAG, "════════════════════════════════════════════════════════════")
        Log.e(TAG, "processAutoStartIntent from $source:")
        Log.e(TAG, "  intent.action = $action")
        Log.e(TAG, "  hasExplicitFlag = $hasExplicitFlag")
        Log.e(TAG, "  isSystemVoiceIntent = $isSystemVoiceIntent")
        Log.e(TAG, "  shouldAutoStart = $shouldAutoStart")
        Log.e(TAG, "  autoStartProcessed = $autoStartProcessed")
        Log.e(TAG, "════════════════════════════════════════════════════════════")

        if (shouldAutoStart && !autoStartProcessed) {
            autoStartProcessed = true  // Prevent double-trigger
            Log.e(TAG, "processAutoStartIntent: AUTO-START TRIGGERED from $source")
            Log.e(TAG, "processAutoStartIntent: Setting autoStartProcessed = true")

            // Remove the flag so it doesn't trigger again on rotation
            intent.removeExtra(EXTRA_AUTO_START_SESSION)
            Log.e(TAG, "processAutoStartIntent: Removed EXTRA_AUTO_START_SESSION from intent")

            Log.e(TAG, "processAutoStartIntent: Scheduling session start...")
            triggerAutoStartSession()
        } else if (shouldAutoStart && autoStartProcessed) {
            Log.e(TAG, "processAutoStartIntent: Auto-start flag present but already processed, skipping")
        } else {
            Log.e(TAG, "processAutoStartIntent: No auto-start flag or system voice intent, normal launch")
        }
    }

    /**
     * Trigger auto-start session with proper permission checking and delay.
     * Called from processAutoStartIntent() when EXTRA_AUTO_START_SESSION flag is detected.
     *
     * Flow:
     * 1. INCREASED DELAY: 800ms to ensure audio system is fully ready after wake
     * 2. Check RECORD_AUDIO permission
     * 3. If granted: Call viewModel.startSession() directly
     * 4. If denied: Log error (permission should have been granted at install time)
     */
    private fun triggerAutoStartSession() {
        Log.e(TAG, "════════════════════════════════════════════════════════════")
        Log.e(TAG, "triggerAutoStartSession() - Starting auto-start sequence")
        Log.e(TAG, "════════════════════════════════════════════════════════════")

        lifecycleScope.launch {
            // INCREASED DELAY: 800ms to ensure audio system is fully ready after wake
            Log.e(TAG, "triggerAutoStartSession: Waiting 800ms for audio system to be ready...")
            delay(800)

            Log.e(TAG, "triggerAutoStartSession: Delay complete - checking permission and starting session")

            // Check permission
            val hasPermission = ContextCompat.checkSelfPermission(
                this@VoiceRealtimeActivity,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED

            Log.e(TAG, "triggerAutoStartSession: Permission check result: $hasPermission")

            if (hasPermission) {
                Log.e(TAG, "════════════════════════════════════════════════════════════")
                Log.e(TAG, "triggerAutoStartSession: Permission granted - CALLING viewModel.startSession() NOW")
                Log.e(TAG, "════════════════════════════════════════════════════════════")

                voiceSessionViewModel.startSession()

                Log.e(TAG, "════════════════════════════════════════════════════════════")
                Log.e(TAG, "triggerAutoStartSession: startSession() call completed successfully")
                Log.e(TAG, "════════════════════════════════════════════════════════════")
            } else {
                Log.e(TAG, "════════════════════════════════════════════════════════════")
                Log.e(TAG, "triggerAutoStartSession: ERROR - RECORD_AUDIO permission NOT granted")
                Log.e(TAG, "Cannot auto-start session without microphone access")
                Log.e(TAG, "════════════════════════════════════════════════════════════")

                // Note: In production, you might want to request permission here or show a dialog
                // For now, we just log the error since permission should be granted at install time
            }
        }
    }
}
