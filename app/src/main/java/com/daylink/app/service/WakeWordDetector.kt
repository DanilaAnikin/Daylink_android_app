/**
 * WakeWordDetector.kt - Encapsulated Wake Word Detection Logic
 *
 * Part of Android Native Refactoring (Feature 017) implementing reusable wake word detection.
 * Provides callback-based wake word detection using Android SpeechRecognizer with automatic
 * restart and error handling.
 *
 * **Architecture Layer**: Service Layer - Speech Recognition Component
 * **Service Type**: RecognitionListener Implementation (callback-driven)
 * **Lifecycle**: Managed by caller - start/stop listening manually
 *
 * **Key Responsibilities**:
 * - Encapsulate SpeechRecognizer lifecycle management
 * - Detect custom wake word in recognized speech
 * - Automatic restart after detection or errors
 * - Respect activation method settings
 * - Provide callback interface for wake word events
 *
 * **Detection Strategy**:
 * - Case-insensitive substring matching
 * - Checks both full results and partial results
 * - Restarts listening automatically after detection
 * - 1-second delay before restart to avoid rapid loops
 *
 * **Error Handling**:
 * - Graceful handling of NO_MATCH and SPEECH_TIMEOUT (normal - restart)
 * - Stop listening on serious errors (NETWORK, PERMISSIONS, etc.)
 * - Automatic cleanup on error conditions
 *
 * **Thread Safety**: All callbacks run on main thread (SpeechRecognizer requirement)
 *
 * @since 2025-01-14 (Phase 3)
 * @see WakeWordService
 * @see AppSettings.ActivationMethod
 */
package com.daylink.app.service

import android.content.Context
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.SpeechRecognizer
import android.speech.RecognizerIntent
import android.content.Intent
import android.util.Log
import com.daylink.app.settings.AppSettings

/**
 * WakeWordDetector - Reusable wake word detection component
 *
 * Implements RecognitionListener to provide callback-based wake word detection.
 * Caller provides callback function invoked when wake word detected.
 *
 * **Usage Example**:
 * ```kotlin
 * val detector = WakeWordDetector(context) {
 *     // Wake word detected - launch app or start voice command processing
 *     launchVoiceAssistant()
 * }
 *
 * // Start listening
 * detector.startListening()
 *
 * // Stop listening when done
 * detector.stopListening()
 * ```
 *
 * **Configuration**:
 * - Wake word from AppSettings.getCustomWakeWord()
 * - Activation method from AppSettings.getActivationMethod()
 * - Partial results enabled for faster detection
 * - Silence timeout: 3000ms
 *
 * @param context Android context for SpeechRecognizer creation
 * @param onWakeWordDetected Callback invoked when wake word detected in speech
 */
class WakeWordDetector(
    private val context: Context,
    private val onWakeWordDetected: () -> Unit
) : RecognitionListener {
    
    private var speechRecognizer: SpeechRecognizer? = null
    private var isListening = false
    
    fun startListening() {
        if (AppSettings.getActivationMethod(context) != AppSettings.ActivationMethod.WAKE_WORD) {
            Log.d(TAG, "Wake word detection disabled - media button mode selected")
            return
        }
        
        if (isListening) {
            Log.d(TAG, "Already listening for wake word")
            return
        }
        
        try {
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
                setRecognitionListener(this@WakeWordDetector)
            }
            
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 3000)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 3000)
            }
            
            speechRecognizer?.startListening(intent)
            isListening = true
            Log.d(TAG, "Started listening for wake word: ${AppSettings.getCustomWakeWord(context)}")
            
        } catch (e: Exception) {
            Log.e(TAG, "Error starting wake word detection", e)
            isListening = false
        }
    }
    
    fun stopListening() {
        try {
            speechRecognizer?.stopListening()
            speechRecognizer?.destroy()
            speechRecognizer = null
            isListening = false
            Log.d(TAG, "Stopped listening for wake word")
        } catch (e: Exception) {
            Log.e(TAG, "Error stopping wake word detection", e)
        }
    }
    
    override fun onReadyForSpeech(params: Bundle?) {
        Log.d(TAG, "Ready for speech - listening for wake word")
    }
    
    override fun onBeginningOfSpeech() {
        Log.d(TAG, "Beginning of speech detected")
    }
    
    override fun onRmsChanged(rmsdB: Float) {
        // Optional: could use this for visual feedback
    }
    
    override fun onBufferReceived(buffer: ByteArray?) {
        // Not used in this implementation
    }
    
    override fun onEndOfSpeech() {
        Log.d(TAG, "End of speech")
    }
    
    override fun onError(error: Int) {
        val errorMessage = when (error) {
            SpeechRecognizer.ERROR_AUDIO -> "Audio recording error"
            SpeechRecognizer.ERROR_CLIENT -> "Client side error"
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Insufficient permissions"
            SpeechRecognizer.ERROR_NETWORK -> "Network error"
            SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network timeout"
            SpeechRecognizer.ERROR_NO_MATCH -> "No speech input"
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Recognition service busy"
            SpeechRecognizer.ERROR_SERVER -> "Server error"
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech input timeout"
            else -> "Unknown error: $error"
        }
        
        Log.d(TAG, "Speech recognition error: $errorMessage")
        
        // For non-critical errors, restart listening after a short delay
        when (error) {
            SpeechRecognizer.ERROR_NO_MATCH,
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                // These are normal - restart listening
                restartListening()
            }
            else -> {
                // More serious errors - stop listening
                isListening = false
            }
        }
    }
    
    override fun onResults(results: Bundle?) {
        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
        if (matches != null && matches.isNotEmpty()) {
            val spokenText = matches[0].lowercase()
            val wakeWord = AppSettings.getCustomWakeWord(context).lowercase()
            
            Log.d(TAG, "Speech detected: '$spokenText', looking for: '$wakeWord'")
            
            // Check if wake word is detected
            if (spokenText.contains(wakeWord)) {
                Log.i(TAG, "Wake word detected! Activating assistant...")
                onWakeWordDetected()
            }
        }
        
        // Restart listening for next wake word
        restartListening()
    }
    
    override fun onPartialResults(partialResults: Bundle?) {
        // Could be used for real-time wake word detection
        val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
        if (matches != null && matches.isNotEmpty()) {
            val spokenText = matches[0].lowercase()
            val wakeWord = AppSettings.getCustomWakeWord(context).lowercase()
            
            // Check partial results for wake word
            if (spokenText.contains(wakeWord)) {
                Log.i(TAG, "Wake word detected in partial results! Activating assistant...")
                onWakeWordDetected()
                return // Don't restart if we detected the wake word
            }
        }
    }
    
    override fun onEvent(eventType: Int, params: Bundle?) {
        // Not used in this implementation
    }
    
    private fun restartListening() {
        if (AppSettings.getActivationMethod(context) != AppSettings.ActivationMethod.WAKE_WORD) {
            return
        }
        
        try {
            // Small delay before restarting
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                if (isListening) {
                    stopListening()
                    startListening()
                }
            }, 1000)
        } catch (e: Exception) {
            Log.e(TAG, "Error restarting wake word detection", e)
        }
    }
    
    companion object {
        private const val TAG = "WakeWordDetector"
    }
}