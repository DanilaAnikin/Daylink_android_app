package com.daylink.app.audio

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.daylink.app.settings.AppSettings
import java.util.*

class SmartTtsManager(private val context: Context) : TextToSpeech.OnInitListener {

    private var defaultTts: TextToSpeech? = null
    private var sherpaTtsAvailable = false
    private var isInitialized = false

    init {
        initializeTts()
    }

    private fun initializeTts() {
        // Check if Sherpa-ONNX TTS is available
        checkSherpaOnnxAvailability()
        
        // Initialize default TTS as fallback
        defaultTts = TextToSpeech(context, this)
    }

    private fun checkSherpaOnnxAvailability() {
        try {
            // Create a temporary TTS instance to get engine list
            val tempTts = TextToSpeech(context, null)
            val engines = tempTts.engines
            tempTts.shutdown()
            
            sherpaTtsAvailable = engines?.any { engine ->
                engine.name.contains("sherpa", ignoreCase = true) ||
                engine.name.contains("onnx", ignoreCase = true) ||
                engine.name.contains("k2fsa", ignoreCase = true)
            } ?: false
            
            Log.d("SmartTtsManager", "Sherpa-ONNX TTS available: $sherpaTtsAvailable")
            
            if (sherpaTtsAvailable && engines != null) {
                Log.d("SmartTtsManager", "Available engines: ${engines.map { it.name }}")
            }
            
        } catch (e: Exception) {
            Log.e("SmartTtsManager", "Error checking Sherpa-ONNX availability", e)
            sherpaTtsAvailable = false
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            defaultTts?.let { tts ->
                val result = tts.setLanguage(Locale.US)
                if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                    Log.e("SmartTtsManager", "Language not supported by default TTS")
                } else {
                    isInitialized = true
                    Log.d("SmartTtsManager", "Default TTS initialized successfully")
                }
            }
        } else {
            Log.e("SmartTtsManager", "TTS initialization failed")
        }
    }

    fun speak(
        text: String, 
        queueMode: Int = TextToSpeech.QUEUE_FLUSH,
        onComplete: (() -> Unit)? = null
    ) {
        if (!isInitialized) {
            Log.w("SmartTtsManager", "TTS not initialized, queuing text: $text")
            // Queue for later when initialized
            return
        }

        val preferredEngine = AppSettings.getTtsEngine(context)
        val shouldUseSherpa = preferredEngine == "sherpa" && sherpaTtsAvailable

        if (shouldUseSherpa) {
            speakWithSherpa(text, queueMode, onComplete)
        } else {
            speakWithDefault(text, queueMode, onComplete)
        }
    }

    private fun speakWithDefault(
        text: String, 
        queueMode: Int, 
        onComplete: (() -> Unit)?
    ) {
        defaultTts?.let { tts ->
            val utteranceId = "default_${System.currentTimeMillis()}"
            
            if (onComplete != null) {
                tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        Log.d("SmartTtsManager", "Started speaking with default TTS")
                    }

                    override fun onDone(utteranceId: String?) {
                        Log.d("SmartTtsManager", "Finished speaking with default TTS")
                        onComplete()
                    }

                    override fun onError(utteranceId: String?) {
                        Log.e("SmartTtsManager", "Default TTS error")
                        onComplete()
                    }
                })
            }

            val result = tts.speak(text, queueMode, null, utteranceId)
            if (result == TextToSpeech.ERROR) {
                Log.e("SmartTtsManager", "Failed to speak with default TTS: $text")
                onComplete?.invoke()
            } else {
                Log.d("SmartTtsManager", "Speaking with default TTS: $text")
            }
        } ?: run {
            Log.e("SmartTtsManager", "Default TTS not available")
            onComplete?.invoke()
        }
    }

    private fun speakWithSherpa(
        text: String, 
        queueMode: Int, 
        onComplete: (() -> Unit)?
    ) {
        try {
            // Create Sherpa-ONNX TTS instance
            val sherpaPackageName = getSherpaPackageName()
            if (sherpaPackageName != null) {
                var sherpaTts: TextToSpeech? = null
                sherpaTts = TextToSpeech(context, { status ->
                    val tts = sherpaTts ?: return@TextToSpeech
                    if (status == TextToSpeech.SUCCESS) {
                        Log.d("SmartTtsManager", "Sherpa-ONNX TTS initialized")
                        
                        tts.setLanguage(Locale.US)
                        
                        if (onComplete != null) {
                            tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                                override fun onStart(utteranceId: String?) {
                                    Log.d("SmartTtsManager", "Started speaking with Sherpa-ONNX")
                                }

                                override fun onDone(utteranceId: String?) {
                                    Log.d("SmartTtsManager", "Finished speaking with Sherpa-ONNX")
                                    tts.shutdown()
                                    onComplete()
                                }

                                override fun onError(utteranceId: String?) {
                                    Log.e("SmartTtsManager", "Sherpa-ONNX TTS error, falling back to default")
                                    tts.shutdown()
                                    speakWithDefault(text, queueMode, onComplete)
                                }
                            })
                        }

                        val utteranceId = "sherpa_${System.currentTimeMillis()}"
                        val result = tts.speak(text, queueMode, null, utteranceId)
                        
                        if (result == TextToSpeech.ERROR) {
                            Log.e("SmartTtsManager", "Sherpa-ONNX speak failed, falling back")
                            tts.shutdown()
                            speakWithDefault(text, queueMode, onComplete)
                        } else {
                            Log.d("SmartTtsManager", "Speaking with Sherpa-ONNX: $text")
                        }
                        
                    } else {
                        Log.e("SmartTtsManager", "Sherpa-ONNX init failed, using default TTS")
                        speakWithDefault(text, queueMode, onComplete)
                    }
                }, sherpaPackageName)
                
            } else {
                Log.w("SmartTtsManager", "Sherpa-ONNX package not found, using default")
                speakWithDefault(text, queueMode, onComplete)
            }
            
        } catch (e: Exception) {
            Log.e("SmartTtsManager", "Error with Sherpa-ONNX, falling back to default", e)
            speakWithDefault(text, queueMode, onComplete)
        }
    }

    private fun getSherpaPackageName(): String? {
        return try {
            val tempTts = TextToSpeech(context, null)
            val engines = tempTts.engines
            tempTts.shutdown()
            
            engines?.firstOrNull { engine ->
                engine.name.contains("sherpa", ignoreCase = true) ||
                engine.name.contains("onnx", ignoreCase = true) ||
                engine.name.contains("k2fsa", ignoreCase = true)
            }?.name
        } catch (e: Exception) {
            Log.e("SmartTtsManager", "Error getting Sherpa package name", e)
            null
        }
    }

    fun isSherpaAvailable(): Boolean = sherpaTtsAvailable

    fun getAvailableEngines(): List<String> {
        val engines = mutableListOf("default")
        if (sherpaTtsAvailable) {
            engines.add("sherpa")
        }
        return engines
    }

    fun shutdown() {
        defaultTts?.apply {
            stop()
            shutdown()
        }
        defaultTts = null
        isInitialized = false
        Log.d("SmartTtsManager", "TTS shutdown complete")
    }
}