package com.daylink.app.audio

import android.content.Context
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.daylink.app.settings.AppSettings
import java.util.*
import java.util.concurrent.ConcurrentHashMap

class AudioRoutingTtsManager(private val context: Context) {
    
    private var tts: TextToSpeech? = null
    private var audioManager: AudioManager? = null
    private var isInitialized = false
    private var onTtsCompleted: (() -> Unit)? = null
    private val activeUtterances = ConcurrentHashMap<String, Boolean>()
    private var audioFocusRequest: AudioFocusRequest? = null
    private var hasAudioFocus = false
    private val messageQueue = mutableListOf<Pair<String, Boolean>>() // Queue for messages while TTS initializes
    
    companion object {
        private const val TAG = "AudioRoutingTtsManager"
    }
    
    init {
        audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        initializeTts()
    }
    
    private fun initializeTts() {
        Log.d(TAG, "Initializing simplified TTS with proper volume")
        
        // Initialize single TTS engine with proper configuration
        tts = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                setupTts()
                isInitialized = true
                Log.d(TAG, "✅ TTS initialized successfully - processing queued messages")
                
                // Process any messages that were queued while TTS was initializing
                processMessageQueue()
            } else {
                Log.e(TAG, "TTS initialization failed")
            }
        }
    }
    
    private fun setupTts() {
        tts?.let { ttsEngine ->
            try {
                // Set language to US English
                val result = ttsEngine.setLanguage(Locale.US)
                if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                    Log.w(TAG, "US English not supported, using default language")
                }
                
                // Set speech rate from settings
                val voiceSpeed = AppSettings.getVoiceSpeed(context)
                ttsEngine.setSpeechRate(voiceSpeed)
                
                // Set volume to maximum for the TTS engine
                ttsEngine.setSpeechRate(voiceSpeed)
                
                // Set audio attributes - try both MEDIA and ASSISTANCE to see which works
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.LOLLIPOP) {
                    try {
                        // First try MEDIA usage for headphones
                        val audioAttributes = android.media.AudioAttributes.Builder()
                            .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                            .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                        
                        ttsEngine.setAudioAttributes(audioAttributes)
                        Log.d(TAG, "✅ TTS audio attributes set to USAGE_MEDIA")
                    } catch (e: Exception) {
                        Log.e(TAG, "❌ Failed to set MEDIA attributes, trying ASSISTANCE: ${e.message}")
                        try {
                            // Fallback to ASSISTANCE
                            val audioAttributes = android.media.AudioAttributes.Builder()
                                .setUsage(android.media.AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                                .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH)
                                .build()
                            
                            ttsEngine.setAudioAttributes(audioAttributes)
                            Log.d(TAG, "✅ TTS audio attributes set to USAGE_ASSISTANCE_ACCESSIBILITY (fallback)")
                        } catch (e2: Exception) {
                            Log.e(TAG, "❌ Failed to set any audio attributes: ${e2.message}")
                        }
                    }
                }
                
                // Set utterance progress listener to track completion
                ttsEngine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        utteranceId?.let { id ->
                            activeUtterances[id] = true
                            Log.d(TAG, "TTS started for utterance: $id")
                        }
                    }
                    
                    override fun onDone(utteranceId: String?) {
                        utteranceId?.let { id ->
                            activeUtterances.remove(id)
                            Log.d(TAG, "TTS completed for utterance: $id")
                            Log.d(TAG, "Active utterances remaining: ${activeUtterances.size}")
                            
                            // Check if this was the last utterance
                            if (activeUtterances.isEmpty()) {
                                Log.d(TAG, "All TTS utterances completed, calling completion callback")
                                onTtsCompleted?.invoke()
                            }
                        }
                    }
                    
                    override fun onError(utteranceId: String?) {
                        utteranceId?.let { id ->
                            activeUtterances.remove(id)
                            Log.e(TAG, "TTS error for utterance: $id")
                            
                            // Check if this was the last utterance
                            if (activeUtterances.isEmpty()) {
                                Log.d(TAG, "All TTS utterances completed (with error), calling completion callback")
                                onTtsCompleted?.invoke()
                            }
                        }
                    }
                })
                
                // Force TTS to use MEDIA stream for headphone routing
                try {
                    val currentVolume = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0
                    val maxVolume = audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15
                    
                    Log.d(TAG, "TTS configured for MEDIA stream routing - Speed: $voiceSpeed, Volume: $currentVolume/$maxVolume")
                    Log.d(TAG, "🎧 TTS should now route to headphones when connected via MEDIA stream")
                } catch (e: Exception) {
                    Log.w(TAG, "Could not check MEDIA stream volume: ${e.message}")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error setting up TTS: ${e.message}")
            }
        }
    }
    
    fun speak(text: String, isServerMessage: Boolean = false) {
        Log.d(TAG, "speak() called with text: '$text', isServerMessage: $isServerMessage")
        Log.d(TAG, "TTS initialized: $isInitialized, TTS null: ${tts == null}")
        Log.d(TAG, "Current audio focus: $hasAudioFocus")
        
        if (!isInitialized || tts == null) {
            Log.d(TAG, "🕐 TTS not ready yet - QUEUEING message: '$text'")
            // Queue the message for when TTS becomes ready
            synchronized(messageQueue) {
                messageQueue.add(Pair(text, isServerMessage))
            }
            Log.d(TAG, "📝 Message added to queue. Queue size: ${messageQueue.size}")
            return
        }
        
        // Check audio routing and force headphones when connected
        val isHeadphonesConnected = isHeadphonesConnected()
        val silentPhone = AppSettings.getSilentModePhone(context)
        val silentHeadphones = AppSettings.getSilentModeHeadphones(context)
        
        Log.d(TAG, "Audio routing - Headphones connected: $isHeadphonesConnected")
        Log.d(TAG, "Silent settings - Phone: $silentPhone, Headphones: $silentHeadphones")
        Log.d(TAG, "Server message override: $isServerMessage")
        
        // All messages (including server messages) respect silent settings
        if (isHeadphonesConnected) {
            Log.d(TAG, "HEADPHONES CONNECTED - checking headphone silent settings")
            if (silentHeadphones) {
                Log.d(TAG, "🔇 Headphones are silent, skipping TTS but calling completion callback")
                onTtsCompleted?.invoke()
                return
            }
            Log.d(TAG, "🎧 Audio route: HEADPHONES (enabled)")
        } else {
            // No headphones, use phone speakers (respect phone silent setting)
            Log.d(TAG, "NO HEADPHONES - checking phone speaker silent settings")
            if (silentPhone) {
                Log.d(TAG, "🔇 Phone speakers are silent, skipping TTS but calling completion callback")
                onTtsCompleted?.invoke()
                return
            }
            Log.d(TAG, "🔊 Audio route: PHONE SPEAKERS (enabled)")
        }
        
        if (isServerMessage) {
            Log.d(TAG, "📢 SERVER MESSAGE - respecting silent mode settings like regular messages")
        } else {
            Log.d(TAG, "💬 REGULAR MESSAGE - respecting silent mode settings")
        }
        
        // Always request audio focus for TTS playbook (especially important in foreground)
        Log.d(TAG, "Requesting audio focus for TTS playback")
        requestAudioFocus()
        Log.d(TAG, "Audio focus after request: $hasAudioFocus")
        
        // Check current audio routing without forcing changes initially  
        try {
            Log.d(TAG, "🎧 Checking audio routing - Headphones: $isHeadphonesConnected")
            
            // Log current volume levels for debugging
            val musicVolume = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0
            val musicMaxVolume = audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15
            val voiceVolume = audioManager?.getStreamVolume(AudioManager.STREAM_VOICE_CALL) ?: 0
            val voiceMaxVolume = audioManager?.getStreamMaxVolume(AudioManager.STREAM_VOICE_CALL) ?: 15
            
            Log.d(TAG, "📊 MUSIC stream (headphone): $musicVolume/$musicMaxVolume")
            Log.d(TAG, "📊 VOICE_CALL stream: $voiceVolume/$voiceMaxVolume")
            
            // Log audio manager state for debugging
            audioManager?.let { am ->
                Log.d(TAG, "🔊 Audio mode: ${am.mode}")
                Log.d(TAG, "🔊 Speakerphone: ${am.isSpeakerphoneOn}")
                try {
                    @Suppress("DEPRECATION")
                    Log.d(TAG, "🔊 Wired headset: ${am.isWiredHeadsetOn}")
                    @Suppress("DEPRECATION")
                    Log.d(TAG, "🔊 Bluetooth A2DP: ${am.isBluetoothA2dpOn}")
                    @Suppress("DEPRECATION")
                    Log.d(TAG, "🔊 Bluetooth SCO: ${am.isBluetoothScoOn}")
                } catch (e: Exception) {
                    Log.d(TAG, "Could not check deprecated audio states: ${e.message}")
                }
            }
            
        } catch (e: Exception) {
            Log.w(TAG, "Could not check audio routing: ${e.message}")
        }
        
        // Use simple TTS with queue to avoid interruptions
        tts?.let { ttsEngine ->
            val utteranceId = "tts_${System.currentTimeMillis()}_${activeUtterances.size}"
            Log.d(TAG, "🗣️ ATTEMPTING TTS SPEAK: '$text'")
            Log.d(TAG, "🗣️ Utterance ID: $utteranceId")
            Log.d(TAG, "🗣️ Active utterances before: ${activeUtterances.size}")
            Log.d(TAG, "🗣️ TTS Engine ready: ${ttsEngine != null}")
            
            // Add to active utterances before speaking
            activeUtterances[utteranceId] = true
            
            // Use QUEUE_ADD to avoid interrupting previous messages
            try {
                val result = ttsEngine.speak(text, TextToSpeech.QUEUE_ADD, null, utteranceId)
                Log.d(TAG, "🗣️ TTS speak() result: $result")
                Log.d(TAG, "🗣️ SUCCESS = ${TextToSpeech.SUCCESS}, QUEUE_FLUSH = ${TextToSpeech.QUEUE_FLUSH}, QUEUE_ADD = ${TextToSpeech.QUEUE_ADD}")
                
                if (result == TextToSpeech.SUCCESS) {
                    Log.d(TAG, "✅ TTS speak() call was SUCCESSFUL!")
                } else {
                    Log.e(TAG, "❌ TTS speak() FAILED with result: $result")
                    // Remove from active utterances if failed
                    activeUtterances.remove(utteranceId)
                }
            } catch (e: Exception) {
                Log.e(TAG, "❌ TTS speak() threw exception: ${e.message}", e)
                activeUtterances.remove(utteranceId)
            }
        } ?: run {
            Log.e(TAG, "❌ TTS ENGINE IS NULL - cannot speak!")
        }
    }
    
    
    fun stop() {
        tts?.stop()
        activeUtterances.clear()
        Log.d(TAG, "TTS stopped and queue cleared")
    }
    
    fun clearQueue() {
        tts?.stop()
        activeUtterances.clear()
        Log.d(TAG, "TTS queue cleared")
    }
    
    fun isSpeaking(): Boolean {
        return tts?.isSpeaking == true
    }
    
    fun updateVoiceSpeed(speed: Float) {
        tts?.setSpeechRate(speed)
        Log.d(TAG, "Voice speed updated to: $speed")
    }
    
    fun getEngineInfo(): String {
        val ready = tts != null && isInitialized
        return "AudioRouting TTS - Ready: $ready"
    }
    
    private fun requestAudioFocus() {
        try {
            audioManager?.let { am ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    // Android O and above - use AudioFocusRequest with more aggressive focus
                    val focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                        .setAudioAttributes(
                            android.media.AudioAttributes.Builder()
                                .setUsage(android.media.AudioAttributes.USAGE_MEDIA) // Match TTS attributes
                                .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH)
                                .build()
                        )
                        .setOnAudioFocusChangeListener { focusChange ->
                            Log.d(TAG, "Audio focus changed: $focusChange")
                            when (focusChange) {
                                AudioManager.AUDIOFOCUS_LOSS -> {
                                    hasAudioFocus = false
                                    Log.d(TAG, "Lost audio focus permanently")
                                }
                                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                                    hasAudioFocus = false
                                    Log.d(TAG, "Lost audio focus temporarily")
                                }
                                AudioManager.AUDIOFOCUS_GAIN -> {
                                    hasAudioFocus = true
                                    Log.d(TAG, "Gained audio focus")
                                }
                            }
                        }
                        .setAcceptsDelayedFocusGain(false) // Don't wait for focus
                        .setWillPauseWhenDucked(false) // Don't pause when other audio ducks
                        .build()
                    
                    audioFocusRequest = focusRequest
                    val result = am.requestAudioFocus(focusRequest)
                    hasAudioFocus = result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
                    Log.d(TAG, "Audio focus request result: $result, hasAudioFocus: $hasAudioFocus")
                } else {
                    // Pre-Android O - use legacy API with stronger focus request
                    @Suppress("DEPRECATION")
                    val result = am.requestAudioFocus(
                        { focusChange ->
                            Log.d(TAG, "Audio focus changed (legacy): $focusChange")
                            hasAudioFocus = focusChange == AudioManager.AUDIOFOCUS_GAIN
                        },
                        AudioManager.STREAM_MUSIC,
                        AudioManager.AUDIOFOCUS_GAIN // Use GAIN instead of transient for stronger focus
                    )
                    hasAudioFocus = result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
                    Log.d(TAG, "Audio focus request result (legacy): $result, hasAudioFocus: $hasAudioFocus")
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error requesting audio focus: ${e.message}")
            hasAudioFocus = false
        }
    }
    
    private fun releaseAudioFocus() {
        try {
            audioManager?.let { am ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && audioFocusRequest != null) {
                    am.abandonAudioFocusRequest(audioFocusRequest!!)
                } else {
                    @Suppress("DEPRECATION")
                    am.abandonAudioFocus { }
                }
                hasAudioFocus = false
                Log.d(TAG, "Released audio focus")
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error releasing audio focus: ${e.message}")
        }
    }
    
    private fun isHeadphonesConnected(): Boolean {
        return try {
            audioManager?.let { am ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    // Modern method - check audio devices
                    val audioDevices = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
                    val hasHeadphones = audioDevices.any { device ->
                        device.type == android.media.AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                        device.type == android.media.AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                        device.type == android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                        device.type == android.media.AudioDeviceInfo.TYPE_BLUETOOTH_SCO
                    }
                    Log.d(TAG, "Audio routing check (modern): Headphones connected = $hasHeadphones")
                    hasHeadphones
                } else {
                    // Legacy method for older Android versions
                    @Suppress("DEPRECATION")
                    val isWiredHeadset = am.isWiredHeadsetOn
                    @Suppress("DEPRECATION") 
                    val isBluetoothA2dp = am.isBluetoothA2dpOn
                    @Suppress("DEPRECATION")
                    val isBluetoothSco = am.isBluetoothScoOn
                    
                    Log.d(TAG, "Audio routing check (legacy) - Wired: $isWiredHeadset, BT A2DP: $isBluetoothA2dp, BT SCO: $isBluetoothSco")
                    
                    isWiredHeadset || isBluetoothA2dp || isBluetoothSco
                }
            } ?: false
        } catch (e: Exception) {
            Log.w(TAG, "Error checking headphone connection: ${e.message}")
            false
        }
    }
    
    private fun processMessageQueue() {
        synchronized(messageQueue) {
            if (messageQueue.isNotEmpty()) {
                Log.d(TAG, "🔄 Processing ${messageQueue.size} queued messages")
                val messages = messageQueue.toList() // Create copy to avoid modification during iteration
                messageQueue.clear()
                
                // Process each queued message
                messages.forEach { (text, isServerMessage) ->
                    Log.d(TAG, "🎯 Speaking queued message: '$text'")
                    speak(text, isServerMessage) // Recursive call, but TTS is now ready
                }
            }
        }
    }
    
    fun setOnTtsCompletedCallback(callback: (() -> Unit)?) {
        onTtsCompleted = callback
        Log.d(TAG, "TTS completion callback set: ${callback != null}")
    }
    
    fun shutdown() {
        Log.d(TAG, "Shutting down AudioRoutingTtsManager")
        releaseAudioFocus()
        tts?.shutdown()
        tts = null
        isInitialized = false
        activeUtterances.clear()
        onTtsCompleted = null
        audioFocusRequest = null
    }
}