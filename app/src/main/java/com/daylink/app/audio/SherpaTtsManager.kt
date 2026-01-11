package com.daylink.app.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.util.Log
import kotlinx.coroutines.*
// import com.k2fsa.sherpa.onnx.* // Temporarily commented until AAR classes are resolved
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/**
 * Sherpa-ONNX TTS Manager for high-quality offline text-to-speech
 * Currently a placeholder until AAR integration is complete
 */
class SherpaTtsManager(private val context: Context) : TtsInterface {
    
    companion object {
        private const val TAG = "SherpaTtsManager"
        private const val SAMPLE_RATE = 22050
        private const val MODEL_DIR = "sherpa_tts_models"
    }
    
    private var tts: Any? = null // Using Any temporarily until OfflineTts is available
    private var isInitialized = false
    private var onCompletedCallback: (() -> Unit)? = null
    private val coroutineScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var currentAudioTrack: AudioTrack? = null
    
    init {
        initializeSherpaOnnx()
    }
    
    private fun initializeSherpaOnnx() {
        try {
            // Copy assets to internal storage first
            val internalDir = File(context.filesDir, MODEL_DIR)
            if (!internalDir.exists()) {
                internalDir.mkdirs()
                copyAssetsToInternal()
            }
            
            // TODO: Replace this placeholder with actual Sherpa-ONNX initialization
            // when AAR classes are properly resolved
            Log.w(TAG, "⚠️ Sherpa-ONNX AAR classes not resolved - using placeholder")
            Log.w(TAG, "⚠️ Models are ready at: ${internalDir.absolutePath}")
            isInitialized = false // Set to false until AAR is working
            
            /* Actual code to use when AAR is working:
            val config = OfflineTtsConfig(
                model = OfflineTtsModelConfig(
                    vits = OfflineTtsVitsModelConfig(
                        model = "${internalDir.absolutePath}/model.onnx",
                        lexicon = "${internalDir.absolutePath}/lexicon.txt",
                        tokens = "${internalDir.absolutePath}/tokens.txt"
                    ),
                    numThreads = 2,
                    debug = false,
                    provider = "cpu"
                ),
                ruleFsts = "", // Not using rule.fst for this model
                maxNumSentences = 1
            )
            
            tts = OfflineTts(config)
            isInitialized = true
            Log.d(TAG, "✅ Sherpa-ONNX TTS initialized successfully")
            */
        } catch (e: Exception) {
            Log.e(TAG, "❌ Failed to initialize Sherpa-ONNX: ${e.message}")
            isInitialized = false
        }
    }
    
    private fun copyAssetsToInternal() {
        try {
            val assetManager = context.assets
            val assetsPath = "sherpa_tts_models"
            val internalDir = File(context.filesDir, MODEL_DIR)
            
            val files = listOf("model.onnx", "lexicon.txt", "tokens.txt")
            for (fileName in files) {
                val inputStream = assetManager.open("$assetsPath/$fileName")
                val outputFile = File(internalDir, fileName)
                
                outputFile.outputStream().use { outputStream ->
                    inputStream.copyTo(outputStream)
                }
                inputStream.close()
                Log.d(TAG, "📄 Copied asset: $fileName")
            }
        } catch (e: Exception) {
            Log.e(TAG, "❌ Failed to copy assets: ${e.message}")
            throw e
        }
    }
    
    // TtsInterface implementation
    override fun speak(text: String) {
        if (!isInitialized || tts == null) {
            Log.w(TAG, "⚠️ Sherpa-ONNX not initialized, cannot speak: '$text'")
            coroutineScope.launch {
                kotlinx.coroutines.delay(100)
                onCompletedCallback?.invoke()
            }
            return
        }
        
        Log.d(TAG, "🎵 Sherpa-ONNX speaking: '$text'")
        
        coroutineScope.launch {
            try {
                // TODO: Replace with actual Sherpa-ONNX generation when AAR is working
                Log.w(TAG, "⚠️ Sherpa-ONNX placeholder - falling back to AudioRoutingTtsManager")
                kotlinx.coroutines.delay(100) // Simulate async behavior
            } catch (e: Exception) {
                Log.e(TAG, "❌ Sherpa-ONNX TTS error: ${e.message}")
            } finally {
                onCompletedCallback?.invoke()
            }
        }
    }
    
    // Additional method for server message flag (used by BackgroundTtsService)
    fun speak(text: String, isServerMessage: Boolean) {
        Log.d(TAG, "🎵 Sherpa-ONNX called with server flag: $isServerMessage")
        speak(text) // Delegate to main speak method
    }
    
    override fun stop() {
        Log.d(TAG, "🛑 Stopping Sherpa-ONNX TTS")
        currentAudioTrack?.stop()
        currentAudioTrack?.release()
        currentAudioTrack = null
    }
    
    override fun isSpeaking(): Boolean {
        return currentAudioTrack?.playState == AudioTrack.PLAYSTATE_PLAYING
    }
    
    override fun shutdown() {
        Log.d(TAG, "🔌 Shutting down Sherpa-ONNX TTS")
        stop()
        isInitialized = false
        coroutineScope.cancel()
    }
    
    fun setOnTtsCompletedCallback(callback: (() -> Unit)?) {
        onCompletedCallback = callback
    }
    
    fun isReady(): Boolean = isInitialized && tts != null
    
    private fun playAudio(samples: FloatArray, sampleRate: Int) {
        try {
            stop() // Stop any existing playback
            
            val audioFormat = AudioFormat.Builder()
                .setSampleRate(sampleRate)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build()
            
            val audioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
            
            val bufferSize = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            
            currentAudioTrack = AudioTrack(
                audioAttributes,
                audioFormat,
                bufferSize,
                AudioTrack.MODE_STREAM,
                AudioManager.AUDIO_SESSION_ID_GENERATE
            )
            
            // Convert float samples to 16-bit PCM
            val pcmData = ShortArray(samples.size)
            for (i in samples.indices) {
                pcmData[i] = (samples[i] * 32767.0f).toInt().toShort()
            }
            
            currentAudioTrack?.play()
            currentAudioTrack?.write(pcmData, 0, pcmData.size)
            
        } catch (e: Exception) {
            Log.e(TAG, "❌ Audio playback error: ${e.message}")
        }
    }
}