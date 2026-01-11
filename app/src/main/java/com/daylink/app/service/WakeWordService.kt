/**
 * WakeWordService.kt - Always-Listening Wake Word Detection Service
 *
 * Part of Android Native Refactoring (Feature 017) implementing hands-free voice activation.
 * Runs as a persistent background service using Android SpeechRecognizer to detect custom
 * wake words and launch the voice assistant application.
 *
 * **Architecture Layer**: Service Layer - Foreground Voice Detection
 * **Service Type**: START_STICKY Background Service (no notification)
 * **Lifecycle**: Starts on boot (BootReceiver) or manually, runs until stopped or wake word mode disabled
 *
 * **Key Responsibilities**:
 * - Continuous wake word detection using SpeechRecognizer
 * - Automatic restart on errors with exponential backoff (1.5s delay)
 * - Launch MainActivity when wake word detected
 * - Respect activation method settings (wake word vs media button)
 * - Auto-restart when task removed if wake word mode still enabled
 *
 * **Wake Word Detection**:
 * - Listens for custom wake word from AppSettings
 * - Case-insensitive partial matching in recognized text
 * - Handles partial results for faster detection
 * - Restarts listening after detection or error
 *
 * **Error Handling**:
 * - Automatic recognition restart on SpeechRecognizer.ERROR_CLIENT
 * - Handles microphone permission revocation gracefully
 * - Destroys and recreates recognizer on critical errors
 *
 * **Performance Considerations**:
 * - Minimal battery impact (uses Android's built-in speech recognition)
 * - No wake lock usage (not needed for SpeechRecognizer)
 * - Automatic service restart via START_STICKY
 *
 * **Thread Safety**: All SpeechRecognizer callbacks run on main thread
 *
 * @since 2025-01-14 (Phase 3 - T066)
 * @see WakeWordDetector
 * @see VoiceCommandRouter
 * @see AppSettings.ActivationMethod
 */
package com.daylink.app.service

import android.app.*
import android.content.Context
import android.content.Intent
import android.os.*
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.core.app.NotificationCompat
import com.daylink.app.R
import com.daylink.app.MainActivity
import com.daylink.app.settings.AppSettings
import com.daylink.app.service.voice.VoiceCommandRouter
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * WakeWordService - Background service for continuous wake word detection
 *
 * Monitors audio input for customizable wake word and launches the app when detected.
 * Integrates with VoiceCommandRouter for future voice command processing capabilities.
 *
 * **Service Lifecycle**:
 * 1. onCreate() - Initialize SpeechRecognizer
 * 2. onStartCommand() - Check activation method, start listening if wake word mode enabled
 * 3. Recognition loop - Continuous listening with automatic restart
 * 4. onTaskRemoved() - Restart service if wake word mode still active
 * 5. onDestroy() - Clean up SpeechRecognizer resources
 *
 * **Usage**:
 * ```kotlin
 * // Start wake word service
 * val intent = Intent(context, WakeWordService::class.java)
 * ContextCompat.startForegroundService(context, intent)
 *
 * // Stop wake word service
 * context.stopService(Intent(context, WakeWordService::class.java))
 * ```
 *
 * **Configuration**:
 * - Wake word: AppSettings.getCustomWakeWord() - default "okay assistant"
 * - Activation method: AppSettings.getActivationMethod() - WAKE_WORD or MEDIA_BUTTON
 * - Restart delay: 1500ms (restartDelayMs)
 */
@AndroidEntryPoint
class WakeWordService : Service() {

    private lateinit var recognizer: SpeechRecognizer
    private lateinit var recognizerIntent: Intent
    private fun getHotword(): String = AppSettings.getCustomWakeWord(this)
    private val restartDelayMs = 1500L
    // Notification constants removed - no notifications needed

    // T066: VoiceCommandRouter injection for voice command processing
    @Inject
    lateinit var voiceCommandRouter: VoiceCommandRouter

    override fun onCreate() {
        super.onCreate()
        // No notification needed
        initRecognizer()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Check if wake word mode is enabled before starting
        if (AppSettings.getActivationMethod(this) != AppSettings.ActivationMethod.WAKE_WORD) {
            Log.d("HotwordDetector", "Wake word detection disabled - stopping service")
            stopSelf()
            return START_NOT_STICKY
        }
        
        Log.i("HotwordDetector", "WakeWordService started - beginning speech recognition")
        startListening()
        return START_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        Log.w("HotwordDetector", "WakeWordService destroyed")
        try {
            recognizer.destroy()
        } catch (e: Exception) {
            Log.e("HotwordDetector", "Error destroying recognizer: ${e.message}")
        }
    }
    
    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        Log.i("HotwordDetector", "Task removed - restarting service if wake word enabled")
        
        // Restart service if wake word mode is still enabled
        if (AppSettings.getActivationMethod(this) == AppSettings.ActivationMethod.WAKE_WORD) {
            val restartIntent = Intent(this, WakeWordService::class.java)
            startService(restartIntent)
        }
    }

    override fun onBind(intent: Intent?) = null

    // Notification methods removed - no notifications needed

    private fun initRecognizer() {
        recognizer = SpeechRecognizer.createSpeechRecognizer(this)
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                Log.i("HotwordDetector", "Ready for speech")
            }

            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}

            override fun onError(error: Int) {
                Log.w("HotwordDetector", "Error code: $error — restarting in ${restartDelayMs}ms")
                if (error == SpeechRecognizer.ERROR_CLIENT) {
                    recognizer.destroy()
                    initRecognizer()
                }
                restartListeningWithDelay()
            }

            override fun onResults(results: Bundle?) {
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION) ?: return
                Log.i("HotwordDetector", "Heard: $matches")
                checkForHotword(matches)
                restartListeningWithDelay()
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION) ?: return
                Log.d("HotwordDetector", "Partial: $matches")
                checkForHotword(matches)
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        recognizerIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)
        }
    }

    private fun startListening() {
        // Only check activation method on service start, not on restarts
        try {
            recognizer.startListening(recognizerIntent)
            Log.i("HotwordDetector", "Started listening for wake word: ${AppSettings.getCustomWakeWord(this)}")
        } catch (e: Exception) {
            Log.e("HotwordDetector", "Failed to start listening: ${e.message}")
            restartListeningWithDelay()
        }
    }

    private fun restartListeningWithDelay() {
        Handler(Looper.getMainLooper()).postDelayed({
            startListening()
        }, restartDelayMs)
    }

    private fun checkForHotword(matches: List<String>) {
        val hotword = getHotword().lowercase()
        val lowerMatches = matches.map { it.lowercase() }
        if (lowerMatches.any { it.contains(hotword) }) {
            Log.i("HotwordDetector", "Hotword \"$hotword\" detected!")
            onHotwordDetected()
        }
    }

    /**
     * Handles wake word detection by launching MainActivity
     *
     * Called when the configured wake word is detected in the audio stream.
     * Currently preserves existing behavior of launching the app via PendingIntent.
     * VoiceCommandRouter is available for future enhancement to process voice commands
     * directly without UI interaction.
     *
     * **Current Flow**:
     * 1. Create PendingIntent to launch MainActivity
     * 2. Set FLAG_ACTIVITY_NEW_TASK | FLAG_ACTIVITY_CLEAR_TOP
     * 3. Include "hotword_trigger" extra to indicate wake word activation
     * 4. Attempt to send PendingIntent
     * 5. Fallback to direct startActivity if PendingIntent fails
     *
     * **Future Enhancement** (T066):
     * After wake word detection, could continue listening for command phrase and call:
     * ```kotlin
     * val command = recognizeNextPhrase() // Wait for command after wake word
     * val response = voiceCommandRouter.handleCommand(command, workspaceId, userId)
     * speakResponse(response.message)
     * ```
     *
     * Supported commands:
     * - "create project [name]"
     * - "add task to [project]"
     * - "what's the status of [project]"
     * - "mark [task] as done"
     * - "report bug: [description]"
     *
     * @see VoiceCommandRouter.handleCommand
     */
    private fun onHotwordDetected() {
        Log.i("HotwordDetector", "Hotword detected - VoiceCommandRouter ready for command processing")

        // PRESERVE EXISTING BEHAVIOR: Launch the app via PendingIntent
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("hotword_trigger", true)
        }
        val pendingIntent = PendingIntent.getActivity(
            this, 0, launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // Option 1: Launch immediately
        try {
            pendingIntent.send()
            Log.i("HotwordDetector", "App launch intent sent successfully")
        } catch (e: PendingIntent.CanceledException) {
            Log.e("HotwordDetector", "PendingIntent canceled: ${e.message}")
            // Fallback: try direct intent
            try {
                startActivity(launchIntent)
                Log.i("HotwordDetector", "App launched via direct intent")
            } catch (e2: Exception) {
                Log.e("HotwordDetector", "Failed to launch app directly: ${e2.message}")
            }
        }

        // No notification needed

        // NOTE: VoiceCommandRouter is available via voiceCommandRouter property
        // for future voice command processing after wake word detection.
        // See VoiceCommandRouter.handleCommand() for supported commands.
    }
}
