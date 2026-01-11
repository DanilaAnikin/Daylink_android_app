// app/src/main/java/com/danila/voiceassistant/audio/EnhancedTtsManager.kt
package com.daylink.app.audio

import android.content.Context
import android.speech.tts.TextToSpeech
import android.util.Log
import com.daylink.app.settings.AppSettings
import java.util.*

class EnhancedTtsManager(private val context: Context) {
    
    private var tts: TextToSpeech? = null
    private var isInitialized = false
    private var useNeuralTts = false
    
    companion object {
        private const val TAG = "EnhancedTtsManager"
        private const val SHERPA_ONNX_ENGINE = "com.k2fsa.sherpaonnx"
        private const val SHERPA_ONNX_ENGINE_ALT = "com.k2fsa.sherpa_onnx_tts"
        private val SHERPA_ENGINE_PACKAGES = listOf(
            SHERPA_ONNX_ENGINE,
            SHERPA_ONNX_ENGINE_ALT,
            "com.k2fsa.sherpaonnx.tts",
            "ai.k2fsa.sherpa_onnx"
        )
    }
    
    init {
        initializeTts()
    }
    
    private fun initializeTts() {
        Log.d(TAG, "Initializing Enhanced TTS Manager")
        
        // Check if device supports neural TTS (high-end device check)
        val isHighEndDevice = checkDeviceCapability()
        
        if (isHighEndDevice) {
            // Try to find and use Sherpa-ONNX engine
            tryInitializeSherpaOnnx()
        } else {
            Log.d(TAG, "Low-end device detected, using default TTS")
            initializeDefaultTts()
        }
    }
    
    private fun checkDeviceCapability(): Boolean {
        val runtime = Runtime.getRuntime()
        val maxMemory = runtime.maxMemory() / (1024 * 1024) // MB
        val numCores = runtime.availableProcessors()
        
        // High-end device criteria: >4GB RAM and >4 cores
        val isHighEnd = maxMemory > 512 && numCores >= 4
        Log.d(TAG, "Device check - RAM: ${maxMemory}MB, Cores: $numCores, HighEnd: $isHighEnd")
        return isHighEnd
    }
    
    private fun tryInitializeSherpaOnnx() {
        Log.d(TAG, "Attempting to initialize Sherpa-ONNX TTS")
        
        // Check available TTS engines
        val ttsCheck = TextToSpeech(context, null)
        val availableEngines = ttsCheck.engines
        ttsCheck.shutdown()
        
        val sherpaEngine = availableEngines.find { engine ->
            SHERPA_ENGINE_PACKAGES.any { pkg -> engine.name.contains(pkg, ignoreCase = true) }
        }
        
        if (sherpaEngine != null) {
            Log.i(TAG, "Found Sherpa-ONNX engine: ${sherpaEngine.name}")
            initializeTtsWithEngine(sherpaEngine.name, true)
        } else {
            Log.w(TAG, "Sherpa-ONNX engine not found, using default TTS")
            initializeDefaultTts()
        }
    }
    
    private fun initializeTtsWithEngine(enginePackage: String, isNeural: Boolean) {
        tts = TextToSpeech(context, { status ->
            if (status == TextToSpeech.SUCCESS) {
                setupTtsSettings()
                isInitialized = true
                useNeuralTts = isNeural
                Log.i(TAG, "TTS initialized successfully with ${if (isNeural) "Neural" else "Default"} engine: $enginePackage")
            } else {
                Log.e(TAG, "TTS initialization failed with engine: $enginePackage")
                if (isNeural) {
                    Log.d(TAG, "Falling back to default TTS")
                    initializeDefaultTts()
                }
            }
        }, enginePackage)
    }
    
    private fun initializeDefaultTts() {
        tts = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                setupTtsSettings()
                isInitialized = true
                useNeuralTts = false
                Log.i(TAG, "Default TTS initialized successfully")
            } else {
                Log.e(TAG, "Default TTS initialization failed")
            }
        }
    }
    
    private fun setupTtsSettings() {
        tts?.let { ttsEngine ->
            // Set language to US English
            val result = ttsEngine.setLanguage(Locale.US)
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                Log.w(TAG, "US English not supported, using default language")
            }
            
            // Apply voice profile settings
            val voiceProfile = AppSettings.getVoiceProfile(context)
            val baseSpeed = AppSettings.getVoiceSpeed(context)
            
            // Combine base speed with profile rate
            val finalRate = baseSpeed * voiceProfile.rate
            ttsEngine.setSpeechRate(finalRate)
            ttsEngine.setPitch(voiceProfile.pitch)
            
            Log.d(TAG, "TTS settings configured - Base Speed: $baseSpeed, Profile: ${voiceProfile.displayName}, Final Rate: $finalRate, Pitch: ${voiceProfile.pitch}, Neural: $useNeuralTts")
        }
    }
    
    fun updateVoiceSettings() {
        if (isInitialized) {
            setupTtsSettings()
        }
    }
    
    fun speak(text: String) {
        if (!isInitialized) {
            Log.w(TAG, "TTS not initialized, cannot speak")
            return
        }
        
        Log.d(TAG, "Speaking with ${if (useNeuralTts) "Neural" else "Default"} TTS: $text")
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "utteranceId_${System.currentTimeMillis()}")
    }
    
    fun stop() {
        tts?.stop()
    }
    
    fun isSpeaking(): Boolean {
        return tts?.isSpeaking ?: false
    }
    
    fun updateVoiceSpeed(speed: Float) {
        tts?.setSpeechRate(speed)
        Log.d(TAG, "Voice speed updated to: $speed")
    }
    
    fun isUsingNeuralTts(): Boolean {
        return useNeuralTts
    }
    
    fun getEngineInfo(): String {
        return if (useNeuralTts) "Neural TTS (Sherpa-ONNX)" else "Android Default TTS"
    }
    
    fun shutdown() {
        Log.d(TAG, "Shutting down Enhanced TTS Manager")
        tts?.shutdown()
        isInitialized = false
        useNeuralTts = false
    }
}