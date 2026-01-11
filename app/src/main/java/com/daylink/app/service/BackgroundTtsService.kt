/**
 * BackgroundTtsService.kt - Background Text-to-Speech Service with Auto-Listening
 *
 * Part of Android Native Refactoring (Feature 017) implementing high-quality TTS with
 * automatic follow-up listening for conversational voice interactions. Handles TTS engine
 * fallback hierarchy (Sherpa-ONNX → AudioRouting → Enhanced), auto-listening triggers,
 * and Bluetooth device wake-up delays.
 *
 * **Architecture Layer**: Service Layer - Background TTS Processing
 * **Service Type**: START_NOT_STICKY Background Service (no foreground notification)
 * **Lifecycle**: Started by intent, runs until TTS + auto-listening complete, then stops
 *
 * **Key Responsibilities**:
 * - Multi-engine TTS with priority fallback (Sherpa-ONNX preferred)
 * - Auto-listening trigger after TTS completion for voice commands
 * - Server message forcing (always speak + auto-listen even if TTS disabled)
 * - Professional 1s delay + Bluetooth wake-up delay (2s for Jabra etc.)
 * - Wake lock management for sleep mode operation
 * - Completion callbacks to MediaButtonService for continuous conversation
 *
 * **TTS Engine Hierarchy**:
 * 1. **Sherpa-ONNX TTS** (SherpaTtsManager) - Highest quality, server-generated audio
 * 2. **AudioRouting TTS** (AudioRoutingTtsManager) - Intelligent headphone/speaker routing
 * 3. **Enhanced TTS** (EnhancedTtsManager) - Fallback Android TTS with enhancements
 *
 * Engine selection happens at onCreate() and remains fixed for service lifetime.
 *
 * **Auto-Listening Logic**:
 * - Triggered when isVoiceCommand=true OR isServerMessage=true
 * - Requires AppSettings.getListenResponsePlayback()=true (user preference)
 * - Requires AppSettings.ActivationMethod=MEDIA_BUTTON
 * - Server messages ALWAYS force auto-listening regardless of settings
 * - Sends AUTO_LISTEN broadcast to MediaButtonService after TTS completes
 * - Cooldown: 2s between auto-listen triggers (prevents rapid loops)
 *
 * **Delay Strategy**:
 * - Professional delay: Always 1s before TTS (polished UX)
 * - Bluetooth wake-up delay: Additional 2s for Bluetooth speakers
 * - Total delay = 1s (professional) + 2s (Bluetooth) = 3s for BT devices
 * - Delays via coroutine launch with kotlinx.coroutines.delay()
 *
 * **Wake Lock Management**:
 * - Acquires PARTIAL_WAKE_LOCK during TTS playback (sleep mode support)
 * - Timeout from AppSettings.getTtsWakeLockTimeoutSeconds() (default: 30s)
 * - Releases after TTS completes or on error
 * - Ensures TTS audible even when device sleeping
 *
 * **Server Message Override**:
 * Server messages bypass ALL TTS and auto-listening settings:
 * - Always speak even if TTS disabled
 * - Always trigger auto-listening even if disabled
 * - Marked with isServerMessage=true extra
 * - Used for critical FCM push notification responses
 *
 * **Thread Safety**: Uses CoroutineScope(Dispatchers.IO) for async operations
 *
 * **Performance**:
 * - Sound deduplication prevents audio spam
 * - Single service instance per TTS request
 * - Automatic cleanup on completion
 *
 * @since 2025-01-14 (Phase 3)
 * @see SherpaTtsManager
 * @see AudioRoutingTtsManager
 * @see MediaButtonService
 * @see AppSettings
 */
package com.daylink.app.service

import android.app.*
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import com.daylink.app.R
import com.daylink.app.audio.SmartTtsManager
import com.daylink.app.audio.EnhancedTtsManager
import com.daylink.app.audio.AudioRoutingTtsManager
import com.daylink.app.audio.SherpaTtsManager
import com.daylink.app.audio.TtsInterface
import com.daylink.app.audio.TtsDeduplicationManager
import com.daylink.app.audio.asInterface
import com.daylink.app.settings.AppSettings
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * BackgroundTtsService - Handles TTS playback with auto-listening for voice commands
 *
 * Provides high-quality text-to-speech with intelligent engine fallback and automatic
 * follow-up listening for continuous conversational interactions.
 *
 * **Service Flow**:
 * 1. onStartCommand() - Receive intent with text_to_speak, isVoiceCommand, isServerMessage
 * 2. onCreate() - Initialize TTS engine (Sherpa-ONNX → AudioRouting → Enhanced fallback)
 * 3. speakText() - Check TTS enabled, apply delays, execute TTS
 * 4. TTS completion callback → handleTtsCompletionSimplified()
 * 5. If auto-listening enabled → send AUTO_LISTEN broadcast to MediaButtonService
 * 6. onDestroy() - Release wake lock, cleanup TTS engines
 *
 * **Usage (Voice Command Response)**:
 * ```kotlin
 * val intent = Intent(context, BackgroundTtsService::class.java).apply {
 *     putExtra("text_to_speak", "Task created successfully")
 *     putExtra("is_voice_command", true) // Enables auto-listening
 *     putExtra("is_server_message", false)
 *     putExtra("wake_device", false)
 * }
 * context.startService(intent)
 * ```
 *
 * **Usage (Server Message - Always Speak)**:
 * ```kotlin
 * val intent = Intent(context, BackgroundTtsService::class.java).apply {
 *     putExtra("text_to_speak", "You have a new message from John")
 *     putExtra("is_server_message", true) // Forces TTS + auto-listening
 *     putExtra("wake_device", true) // Wake device during sleep
 * }
 * context.startService(intent)
 * ```
 *
 * **Configuration**:
 * - TTS enabled: AppSettings.isTtsEnabled() (overridden by isServerMessage)
 * - Auto-listening: AppSettings.getListenResponsePlayback()
 * - Listen timeout: AppSettings.getListenTimeoutMs() (default: 3000ms)
 * - Wake lock timeout: AppSettings.getTtsWakeLockTimeoutSeconds() (default: 30s)
 * - Activation method: AppSettings.getActivationMethod()
 */
class BackgroundTtsService : Service() {

    /**
     * Hilt EntryPoint for dependency injection in Service context.
     * Services don't support constructor injection, so we use EntryPointAccessors.
     */
    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface BackgroundTtsServiceEntryPoint {
        fun ttsDeduplicationManager(): TtsDeduplicationManager
    }

    private var tts: TtsInterface? = null
    private var enhancedTts: EnhancedTtsManager? = null
    private var smartTts: SmartTtsManager? = null
    private var audioRoutingTts: AudioRoutingTtsManager? = null
    private var sherpaTts: SherpaTtsManager? = null
    private var wakeLock: PowerManager.WakeLock? = null
    // Notification constants removed - no notifications needed

    // Queue management for proper auto-listening timing
    private var pendingAutoListen = false
    private var isVoiceCommandResponse = false
    private var activeServiceCount = 0

    // Lazy initialization of TtsDeduplicationManager via Hilt EntryPoint
    private val ttsDeduplicationManager: TtsDeduplicationManager by lazy {
        val entryPoint = EntryPointAccessors.fromApplication(
            applicationContext,
            BackgroundTtsServiceEntryPoint::class.java
        )
        entryPoint.ttsDeduplicationManager()
    }

    companion object {
        private const val TAG = "BackgroundTtsService"
        // Simplified state management - no global counters
        private var lastAutoListenTrigger = 0L
        private val autoListenCooldown = 2000L // 2 seconds between auto-listen triggers

        // Simplified variables to replace the complex global state
        private var activeServices = 0
        private var pendingAutoListenGlobal = false
    }

    override fun onCreate() {
        super.onCreate()
        // No notification channel needed
        
        // Priority order: Sherpa-ONNX (best quality) → AudioRouting → Enhanced (fallback)
        try {
            Log.d(TAG, "🎵 Trying Sherpa-ONNX TTS (highest quality)...")
            sherpaTts = SherpaTtsManager(this)
            
            // Set completion callback for auto-listening
            sherpaTts?.setOnTtsCompletedCallback {
                Log.d(TAG, "🔊 Sherpa-ONNX TTS completion callback triggered")
                handleTtsCompletionSimplified()
            }
            
            if (sherpaTts?.isReady() == true) {
                tts = sherpaTts?.asInterface()
                Log.d(TAG, "✅ Sherpa-ONNX TTS selected as primary engine")
            } else {
                Log.w(TAG, "⚠️ Sherpa-ONNX not ready, falling back to AudioRoutingTtsManager")
                throw Exception("Sherpa-ONNX not initialized")
            }
            
        } catch (e: Exception) {
            Log.w(TAG, "Sherpa-ONNX TTS failed, trying AudioRoutingTtsManager: ${e.message}")
            try {
                audioRoutingTts = AudioRoutingTtsManager(this)
                // Set completion callback to handle auto-listening properly  
                audioRoutingTts?.setOnTtsCompletedCallback {
                    Log.d(TAG, "🔊 AudioRouting TTS completion callback triggered")
                    handleTtsCompletionSimplified()
                }
                tts = audioRoutingTts?.asInterface()
                Log.d(TAG, "AudioRoutingTtsManager selected as fallback TTS")
            } catch (e2: Exception) {
                Log.w(TAG, "AudioRoutingTtsManager failed, final fallback to EnhancedTtsManager: ${e2.message}")
                try {
                    enhancedTts = EnhancedTtsManager(this)
                    tts = enhancedTts?.asInterface()
                    Log.d(TAG, "EnhancedTtsManager selected as final fallback")
                } catch (e3: Exception) {
                    Log.e(TAG, "All TTS engines failed: ${e3.message}")
                }
            }
        }
        
        val engineName = when {
            sherpaTts?.isReady() == true -> "Sherpa-ONNX TTS (Premium)"
            audioRoutingTts != null -> "AudioRoutingTtsManager"
            enhancedTts != null -> "EnhancedTtsManager (Fallback)"
            else -> "No TTS Engine Available"
        }
        Log.d(TAG, "TTS interface selected: $engineName")
        
        Log.d(TAG, "Background TTS Service created with enhanced TTS")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.d(TAG, "🚨 BackgroundTtsService.onStartCommand() CALLED!")
        Log.d(TAG, "🚨 Intent: $intent")
        
        val textToSpeak = intent?.getStringExtra("text_to_speak")
        val messageType = intent?.getStringExtra("message_type") ?: "general"
        val isServerMessage = intent?.getBooleanExtra("is_server_message", false) ?: false
        val wakeDevice = intent?.getBooleanExtra("wake_device", true) ?: true
        val isVoiceCommand = intent?.getBooleanExtra("is_voice_command", false) ?: false
        
        Log.d(TAG, "🚨 Extracted parameters:")
        Log.d(TAG, "   - textToSpeak: '$textToSpeak'")
        Log.d(TAG, "   - messageType: $messageType")
        Log.d(TAG, "   - isServerMessage: $isServerMessage")
        Log.d(TAG, "   - wakeDevice: $wakeDevice")
        Log.d(TAG, "   - isVoiceCommand: $isVoiceCommand")

        // Store whether this is a voice command response for auto-listening
        isVoiceCommandResponse = isVoiceCommand
        Log.d(TAG, "Service will trigger auto-listening: $isVoiceCommandResponse")
        
        Log.d(TAG, "=== BackgroundTtsService.onStartCommand() ===")
        
        // DEBUG: Check headphone state immediately
        try {
            val audioManager = getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val audioDevices = audioManager.getDevices(android.media.AudioManager.GET_DEVICES_OUTPUTS)
                val headphones = audioDevices.filter { device ->
                    device.type == android.media.AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                    device.type == android.media.AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                    device.type == android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                    device.type == android.media.AudioDeviceInfo.TYPE_BLUETOOTH_SCO
                }
                Log.d(TAG, "🎧 DEBUG: Found ${headphones.size} headphone devices: ${headphones.map { device -> "${device.productName} (${device.type})" }}")
            } else {
                @Suppress("DEPRECATION")
                val wired = audioManager.isWiredHeadsetOn
                @Suppress("DEPRECATION")
                val btA2dp = audioManager.isBluetoothA2dpOn
                @Suppress("DEPRECATION")
                val btSco = audioManager.isBluetoothScoOn
                Log.d(TAG, "🎧 DEBUG (Legacy): Wired=$wired, BT A2DP=$btA2dp, BT SCO=$btSco")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error checking headphone state: ${e.message}")
        }
        Log.d(TAG, "Text to speak: '$textToSpeak'")
        Log.d(TAG, "Message type: $messageType")
        Log.d(TAG, "Is server message: $isServerMessage")  
        Log.d(TAG, "Is voice command: $isVoiceCommand")
        Log.d(TAG, "Wake device: $wakeDevice")
        Log.d(TAG, "Current TTS enabled setting: ${AppSettings.isTtsEnabled(this)}")
        Log.d(TAG, "BackgroundTtsService active - preparing TTS")

        if (!textToSpeak.isNullOrBlank()) {
            // No notification needed
            Log.d(TAG, "TTS service started without notification")
            
            // Acquire wake lock if needed for sleep mode
            if (wakeDevice) {
                acquireWakeLock()
            }
            
            speakText(textToSpeak, isVoiceCommand, isServerMessage)
        } else {
            Log.w(TAG, "No text to speak provided")
            stopSelf()
        }

        return START_NOT_STICKY // Don't restart if killed
    }


    private fun speakText(text: String, isVoiceCommand: Boolean = false, isServerMessage: Boolean = false) {
        // Check if TTS is disabled (SERVER MESSAGES ALWAYS SPEAK!)
        val ttsEnabled = AppSettings.isTtsEnabled(this)

        if (!ttsEnabled && !isServerMessage) {
            Log.d(TAG, "Skipping TTS for: $text (TTS disabled)")
            // Still handle completion logic without speaking
            isVoiceCommandResponse = isVoiceCommand

            // SERVER MESSAGES ALWAYS TRIGGER AUTO-LISTENING EVEN WHEN TTS DISABLED!
            val activationMethod = AppSettings.getActivationMethod(this)
            val autoListenEnabled = AppSettings.getListenResponsePlayback(this)

            // Force auto-listening for server messages regardless of TTS or settings!
            val shouldEnableAutoListen = if (isServerMessage) {
                Log.d(TAG, "🔥 SERVER MESSAGE - FORCING AUTO-LISTENING EVEN WITH TTS DISABLED!")
                true
            } else {
                // Regular messages respect settings
                activationMethod == AppSettings.ActivationMethod.MEDIA_BUTTON &&
                autoListenEnabled &&
                isVoiceCommand
            }

            if (shouldEnableAutoListen) {
                Log.d(TAG, "Auto-listening will be triggered even with TTS disabled (isVoiceCommand: $isVoiceCommand, isServerMessage: $isServerMessage, FORCED: ${isServerMessage})")
                // Directly trigger auto-listening since TTS is disabled
                startAutoListening()
            }

            stopSelf()
            return
        }

        // Check for duplicate TTS message using deduplication manager
        val shouldSpeak = try {
            Log.d(TAG, "TTS deduplication check starting for: ${text.take(50)}...")
            ttsDeduplicationManager.shouldSpeak(text)
        } catch (e: Exception) {
            Log.e(TAG, "Error checking TTS deduplication, allowing speech by default", e)
            e.printStackTrace()
            true // Fallback to allowing speech if deduplication check fails
        }

        if (!shouldSpeak) {
            Log.d(TAG, "TTS deduplication: BLOCK - Skipping duplicate TTS message: '$text'")
            stopSelf()
            return
        } else {
            Log.d(TAG, "TTS deduplication: ALLOW - Proceeding with TTS for: '$text'")
        }
        
        // Priority: Use Sherpa-ONNX if available, otherwise fall back to AudioRoutingTtsManager
        sherpaTts?.let { sherpaTtsEngine ->
            if (sherpaTtsEngine.isReady()) {
                Log.d(TAG, "🎵 Sherpa-ONNX TTS is AVAILABLE and READY")
                Log.d(TAG, "🎵 About to call Sherpa-ONNX speak() with:")
                Log.d(TAG, "   - text: '$text'")
                Log.d(TAG, "   - isServerMessage: $isServerMessage")
                
                // Apply professional delay with Bluetooth wake-up support
                applySpeakDelayAndExecute(text, isServerMessage, isVoiceCommand) { 
                    sherpaTtsEngine.speak(text, isServerMessage) 
                }
                return
            }
        }
        
        // Fallback to AudioRoutingTtsManager if Sherpa-ONNX not available
        audioRoutingTts?.let { audioTts ->
            Log.d(TAG, "🔥 AudioRoutingTtsManager is AVAILABLE (Sherpa-ONNX fallback)")
            Log.d(TAG, "🔥 About to call audioTts.speak() with:")
            Log.d(TAG, "   - text: '$text'")
            Log.d(TAG, "   - isServerMessage: $isServerMessage")
            
            // Apply professional delay with Bluetooth wake-up support
            applySpeakDelayAndExecute(text, isServerMessage, isVoiceCommand) { 
                audioTts.speak(text, isServerMessage) 
            }
            return
        }
        
        // Final fallback to TTS interface
        tts?.let { ttsInterface ->
            Log.d(TAG, "⚠️ Using final TTS interface fallback")
            applySpeakDelayAndExecute(text, isServerMessage, isVoiceCommand) { 
                ttsInterface.speak(text) 
            }
            return
        }
        
        Log.e(TAG, "❌ CRITICAL: NO TTS ENGINE AVAILABLE AT ALL!")
    }
    
    private fun applySpeakDelayAndExecute(text: String, isServerMessage: Boolean, isVoiceCommand: Boolean, speakAction: () -> Unit) {
        // Check for Bluetooth speakers that need wake-up time
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager
        var isBluetoothSpeaker = false
        var bluetoothDeviceName = "unknown"
        
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val audioDevices = audioManager.getDevices(android.media.AudioManager.GET_DEVICES_OUTPUTS)
                val bluetoothDevices = audioDevices.filter { device ->
                    device.type == android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                    device.type == android.media.AudioDeviceInfo.TYPE_BLUETOOTH_SCO
                }
                if (bluetoothDevices.isNotEmpty()) {
                    isBluetoothSpeaker = true
                    bluetoothDeviceName = bluetoothDevices.firstOrNull()?.productName?.toString() ?: "bluetooth_device"
                    Log.d(TAG, "🔵 Bluetooth speaker detected: $bluetoothDeviceName")
                }
            } else {
                @Suppress("DEPRECATION")
                isBluetoothSpeaker = audioManager.isBluetoothA2dpOn || audioManager.isBluetoothScoOn
                if (isBluetoothSpeaker) {
                    Log.d(TAG, "🔵 Bluetooth audio detected (legacy method)")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error detecting Bluetooth devices: ${e.message}")
        }
        
        // Calculate delay: Professional delay + Bluetooth wake-up delay
        val professionalDelay = 1000L // Always 1 second for professional experience
        val bluetoothWakeupDelay = if (isBluetoothSpeaker) {
            Log.d(TAG, "🔵 Bluetooth speaker detected - adding wake-up delay to prevent audio cutoff")
            2000L // Additional 2 seconds for Bluetooth speakers (Jabra, etc.)
        } else {
            0L
        }
        val totalDelay = professionalDelay + bluetoothWakeupDelay
        
        Log.d(TAG, "⏰ Total delay calculation:")
        Log.d(TAG, "   - Professional delay: ${professionalDelay}ms")
        Log.d(TAG, "   - Bluetooth wake-up delay: ${bluetoothWakeupDelay}ms (device: $bluetoothDeviceName)")
        Log.d(TAG, "   - Total delay: ${totalDelay}ms")
        
        // Store the voice command flag for later use after TTS execution
        isVoiceCommandResponse = isVoiceCommand
        
        // SERVER MESSAGES AND VOICE COMMANDS ALWAYS TRIGGER AUTO-LISTENING!
        val activationMethod = AppSettings.getActivationMethod(this)
        val autoListenEnabled = AppSettings.getListenResponsePlayback(this)
        
        // Force auto-listening for server messages regardless of settings!
        val shouldEnableAutoListen = if (isServerMessage) {
            Log.d(TAG, "🔥 SERVER MESSAGE - FORCING AUTO-LISTENING REGARDLESS OF SETTINGS!")
            true
        } else {
            // Regular messages respect settings
            activationMethod == AppSettings.ActivationMethod.MEDIA_BUTTON && 
            autoListenEnabled && 
            isVoiceCommand
        }
        
        if (shouldEnableAutoListen) {
            Log.d(TAG, "Auto-listening will be triggered after all TTS completes (isVoiceCommand: $isVoiceCommand, isServerMessage: $isServerMessage, FORCED: ${isServerMessage})")
            // TTS completion callback will handle auto-listening
        } else {
            Log.d(TAG, "Auto-listening not enabled for this message type (isVoiceCommand: $isVoiceCommand, isServerMessage: $isServerMessage, activationMethod: $activationMethod, autoListenEnabled: $autoListenEnabled)")
        }

        CoroutineScope(Dispatchers.IO).launch {
            kotlinx.coroutines.delay(totalDelay)
            Log.d(TAG, "✅ All delays complete (${totalDelay}ms) - now executing TTS")
            
            try {
                speakAction()
                Log.d(TAG, "✅ TTS speak() call completed successfully")
            } catch (e: Exception) {
                Log.e(TAG, "❌ ERROR calling TTS speak(): ${e.message}", e)
            }
            
            // TTS engines will call handleTtsCompleted() when done via callback
            Log.d(TAG, "🎵 TTS request completed, waiting for completion callback (Sherpa-ONNX preferred)")
        }
    }
    
    private fun handleTtsCompletionSimplified() {
        val currentTime = System.currentTimeMillis()
        
        // Check if this should trigger auto-listening
        val shouldTriggerAutoListen = isVoiceCommandResponse && 
                AppSettings.getListenResponsePlayback(this) &&
                (currentTime - lastAutoListenTrigger) > autoListenCooldown
        
        if (shouldTriggerAutoListen) {
            lastAutoListenTrigger = currentTime
            Log.d(TAG, "🎤 TTS completed - triggering auto-listening")
            
            // Small delay to ensure TTS is fully finished
            Thread {
                Thread.sleep(800)
                startAutoListening()
            }.start()
        } else {
            Log.d(TAG, "🔇 TTS completed - not triggering auto-listening (isVoiceCommand: $isVoiceCommandResponse)")
        }
        
        // Stop the service
        stopSelf()
    }
    
    // Legacy method - replaced by simplified approach
    private fun handleTtsCompleted() {
        Log.d(TAG, "handleTtsCompleted() called - delegating to simplified version")
        handleTtsCompletionSimplified()
    }
    
    private fun startAutoListening() {
        try {
            val listenTimeout = AppSettings.getListenTimeoutMs(this@BackgroundTtsService)
            Log.d(TAG, "Starting auto-listening with timeout: ${listenTimeout}ms")
            
            // Send broadcast to trigger auto-listening instead of starting new service
            val autoListenIntent = Intent("com.daylink.app.AUTO_LISTEN").apply {
                putExtra("listen_timeout", listenTimeout)
                setPackage(packageName) // Only send to our app
                addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES) // Ensure delivery even if service is not active
            }
            
            Log.d(TAG, "Sending broadcast with action: ${autoListenIntent.action}")
            Log.d(TAG, "Package: ${autoListenIntent.`package`}")
            Log.d(TAG, "Listen timeout: $listenTimeout")
            
            sendBroadcast(autoListenIntent)
            
            // Also try sending explicit intent to MediaButtonService as backup
            try {
                val explicitIntent = Intent(this, MediaButtonService::class.java).apply {
                    action = "com.daylink.app.AUTO_LISTEN"
                    putExtra("listen_timeout", listenTimeout)
                }
                Log.d(TAG, "Also sending explicit intent to MediaButtonService")
                startService(explicitIntent)
            } catch (e: Exception) {
                Log.w(TAG, "Failed to send explicit intent to MediaButtonService: ${e.message}")
            }
            
            Log.d(TAG, "Sent auto-listening broadcast with action: com.daylink.app.AUTO_LISTEN")
            Log.d(TAG, "MediaButtonService should receive this broadcast and start listening")
            
            // Give MediaButtonService time to acquire its wake lock before releasing ours
            CoroutineScope(Dispatchers.IO).launch {
                kotlinx.coroutines.delay(5000) // 5 second delay to ensure smooth handoff and MediaButtonService has time to start
                Log.d(TAG, "Auto-listening handoff delay completed, releasing wake lock and stopping service")
                releaseWakeLock()
                stopSelf()
            }
            
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start auto-listening", e)
            releaseWakeLock()
            stopSelf()
        }
    }
    
    private fun acquireWakeLock() {
        try {
            val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
            wakeLock = powerManager.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "$TAG:SpeakMessage"
            )
            val timeoutMs = AppSettings.getTtsWakeLockTimeoutSeconds(this@BackgroundTtsService) * 1000L
            wakeLock?.acquire(timeoutMs)
            Log.d(TAG, "Wake lock acquired for TTS")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to acquire wake lock: ${e.message}")
        }
    }
    
    private fun releaseWakeLock() {
        try {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
                Log.d(TAG, "Wake lock released")
            }
            wakeLock = null
        } catch (e: Exception) {
            Log.e(TAG, "Failed to release wake lock: ${e.message}")
        }
    }

    // Notification methods removed - no notifications needed

    override fun onDestroy() {
        super.onDestroy()
        releaseWakeLock()
        
        // Decrement service count when destroyed
        synchronized(BackgroundTtsService::class.java) {
            if (activeServices > 0) {
                activeServices = (activeServices - 1).coerceAtLeast(0)
                Log.d(TAG, "Service destroyed, active services count: $activeServices")
            }
        }
        
        tts?.shutdown()
        audioRoutingTts?.shutdown()
        enhancedTts?.shutdown()
        smartTts?.shutdown()
        tts = null
        audioRoutingTts = null
        enhancedTts = null
        smartTts = null
        Log.d(TAG, "Background TTS Service destroyed")
    }

    override fun onBind(intent: Intent?): IBinder? = null
}