package com.daylink.app.audio.recorder

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.os.Build
import android.util.Log
import java.util.concurrent.atomic.AtomicBoolean

/**
 * AudioRecorder for recording PCM 16-bit audio at 24kHz mono.
 * Designed for OpenAI Realtime API compatibility.
 *
 * Audio Specifications:
 * - Sample Rate: 24000 Hz (24kHz)
 * - Channel: MONO
 * - Encoding: PCM 16-bit
 * - Chunk Size: 4800 bytes (100ms at 24kHz = 2400 samples * 2 bytes/sample)
 *
 * Audio Focus Management:
 * - Requests AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK before recording
 * - For voice assistant mode: continues recording during transient focus loss
 *   and ducking requests (allows user to interrupt while assistant speaks)
 * - Only stops recording on permanent focus loss (e.g., incoming phone call)
 * - Releases audio focus when recording stops
 *
 * Acoustic Echo Cancellation (AEC):
 * - Uses VOICE_COMMUNICATION audio source for hardware-level echo cancellation
 * - Enables AcousticEchoCanceler for software AEC when available
 * - Enables NoiseSuppressor for additional noise reduction
 * - These features prevent the assistant from hearing its own audio output
 *   through the speaker and triggering false VAD interruptions
 */
class AudioRecorder(
    private val context: Context,
    private val onAudioData: (ByteArray) -> Unit,
    private val onError: (Throwable) -> Unit,
    private val onAudioFocusLost: (() -> Unit)? = null
) {
    private var audioRecord: AudioRecord? = null
    private var recordingThread: Thread? = null
    private val isRecording = AtomicBoolean(false)
    private val isPaused = AtomicBoolean(false)

    // Acoustic Echo Cancellation and Noise Suppression
    private var acousticEchoCanceler: AcousticEchoCanceler? = null
    private var noiseSuppressor: NoiseSuppressor? = null

    // Audio focus management
    private val audioManager: AudioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var audioFocusRequest: AudioFocusRequest? = null
    private var hasAudioFocus = false

    /**
     * Audio focus change listener to handle focus changes from other apps/calls.
     *
     * For voice assistant mode, we continue recording during transient focus loss
     * and ducking requests. This allows the user to interrupt the assistant while
     * it is speaking (via AudioPlayer). Only permanent focus loss (e.g., incoming
     * phone call taking over) should stop recording.
     */
    private val audioFocusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS -> {
                // Permanent loss (e.g., incoming phone call) - stop recording completely
                Log.d(TAG, "Audio focus lost permanently, stopping recording")
                stopRecording()
                onAudioFocusLost?.invoke()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                // Temporary loss - for voice assistant mode, we want to keep recording
                // to detect user speech/interruptions. Only pause for permanent focus loss.
                Log.d(TAG, "Audio focus lost transiently, continuing recording for voice assistant")
                // Do NOT pause - keep recording to capture user interruptions
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                // Another audio source (like our own AudioPlayer) wants to play.
                // For voice assistant, continue recording even when another audio source
                // wants to duck. We need to capture user interruptions while assistant
                // is speaking.
                Log.d(TAG, "Audio focus lost with duck request, continuing recording for voice assistant")
                // Do NOT pause - keep recording to capture user interruptions
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                // Regained focus - resume recording if paused
                Log.d(TAG, "Audio focus regained")
                resumeRecording()
            }
        }
    }

    companion object {
        private const val TAG = "AudioRecorder"
        private const val SAMPLE_RATE = 24000 // 24kHz for OpenAI Realtime
        private const val CHANNEL_CONFIG = AudioFormat.CHANNEL_IN_MONO
        private const val AUDIO_FORMAT = AudioFormat.ENCODING_PCM_16BIT
        private const val CHUNK_SIZE = 4800 // 100ms at 24kHz = 2400 samples * 2 bytes

        /**
         * Check if Acoustic Echo Canceler is available on this device.
         */
        fun isAcousticEchoCancelerAvailable(): Boolean = AcousticEchoCanceler.isAvailable()

        /**
         * Check if Noise Suppressor is available on this device.
         */
        fun isNoiseSuppressorAvailable(): Boolean = NoiseSuppressor.isAvailable()
    }

    /**
     * Request audio focus for recording.
     *
     * @return true if audio focus was granted, false otherwise
     */
    private fun requestAudioFocus(): Boolean {
        if (hasAudioFocus) {
            return true
        }

        val result: Int

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            // Use AudioFocusRequest for API 26+
            // Use USAGE_MEDIA to maintain consistency with AudioPlayer and ensure
            // proper headphone routing across all devices
            audioFocusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setOnAudioFocusChangeListener(audioFocusChangeListener)
                .build()

            result = audioManager.requestAudioFocus(audioFocusRequest!!)
        } else {
            // Legacy audio focus request for older devices
            // Use STREAM_MUSIC to avoid voice call mode which routes to earpiece
            @Suppress("DEPRECATION")
            result = audioManager.requestAudioFocus(
                audioFocusChangeListener,
                AudioManager.STREAM_MUSIC,
                AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
            )
        }

        hasAudioFocus = (result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED)
        Log.d(TAG, "Audio focus request result: $result, granted: $hasAudioFocus")
        return hasAudioFocus
    }

    /**
     * Release audio focus.
     */
    private fun releaseAudioFocus() {
        if (!hasAudioFocus) {
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            audioFocusRequest?.let {
                audioManager.abandonAudioFocusRequest(it)
            }
            audioFocusRequest = null
        } else {
            @Suppress("DEPRECATION")
            audioManager.abandonAudioFocus(audioFocusChangeListener)
        }

        hasAudioFocus = false
        Log.d(TAG, "Audio focus released")
    }

    /**
     * Pause recording.
     *
     * Used during:
     * - Transient audio focus loss
     * - Assistant speech (to prevent echo from being picked up)
     *
     * Recording can be resumed with resumeRecording().
     * While paused, audio is still being read from the microphone (to keep the
     * hardware active), but it is not delivered via the onAudioData callback.
     */
    fun pauseRecording() {
        if (!isRecording.get() || isPaused.get()) {
            return
        }

        isPaused.set(true)
        Log.d(TAG, "Recording paused")
    }

    /**
     * Resume recording after a pause.
     *
     * Used after:
     * - Audio focus is regained
     * - Assistant finishes speaking
     * - User intentionally interrupts the assistant
     */
    fun resumeRecording() {
        if (!isRecording.get() || !isPaused.get()) {
            return
        }

        isPaused.set(false)
        Log.d(TAG, "Recording resumed")
    }

    /**
     * Start recording audio.
     * Audio data will be delivered via the onAudioData callback in 100ms chunks.
     *
     * @throws IllegalStateException if already recording or audio focus not granted
     * @throws SecurityException if RECORD_AUDIO permission not granted
     */
    fun startRecording() {
        if (isRecording.get()) {
            throw IllegalStateException("Already recording")
        }

        // Request audio focus before starting recording
        if (!requestAudioFocus()) {
            Log.e(TAG, "Audio focus not granted, cannot start recording")
            onError(IllegalStateException("Audio focus not granted. Another app may be using the microphone."))
            return
        }

        try {
            // Calculate minimum buffer size
            val minBufferSize = AudioRecord.getMinBufferSize(
                SAMPLE_RATE,
                CHANNEL_CONFIG,
                AUDIO_FORMAT
            )

            if (minBufferSize == AudioRecord.ERROR || minBufferSize == AudioRecord.ERROR_BAD_VALUE) {
                throw IllegalStateException("Invalid AudioRecord configuration")
            }

            // Use larger buffer (at least 2x chunk size) to prevent overflow
            val bufferSize = maxOf(minBufferSize, CHUNK_SIZE * 2)

            // Create AudioRecord instance with VOICE_COMMUNICATION source
            // VOICE_COMMUNICATION enables hardware-level acoustic echo cancellation (AEC)
            // on most Android devices. This is critical for voice assistants to prevent
            // the assistant from hearing its own audio output through the speaker and
            // triggering false VAD (Voice Activity Detection) interruptions.
            // Create AudioRecord instance
            // Note: AudioRecord session ID is auto-generated and cannot be set externally.
            // The session ID should be read from AudioRecord after creation and passed to
            // AudioTrack if AEC coordination is needed.
            audioRecord = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                // API 23+: Use Builder for better control
                AudioRecord.Builder()
                    .setAudioSource(MediaRecorder.AudioSource.VOICE_COMMUNICATION)
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setSampleRate(SAMPLE_RATE)
                            .setChannelMask(CHANNEL_CONFIG)
                            .setEncoding(AUDIO_FORMAT)
                            .build()
                    )
                    .setBufferSizeInBytes(bufferSize)
                    .build()
                    .also {
                        Log.d(TAG, "AudioRecord created with session ID: ${it.audioSessionId}")
                    }
            } else {
                // Legacy constructor for API < 23
                AudioRecord(
                    MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                    SAMPLE_RATE,
                    CHANNEL_CONFIG,
                    AUDIO_FORMAT,
                    bufferSize
                ).also {
                    Log.d(TAG, "AudioRecord created with session ID: ${it.audioSessionId}")
                }
            }

            if (audioRecord?.state != AudioRecord.STATE_INITIALIZED) {
                throw IllegalStateException("AudioRecord failed to initialize")
            }

            // Enable Acoustic Echo Canceler (AEC) if available
            // AEC removes audio output (speaker playback) from the recorded audio input
            // This is essential to prevent the assistant from responding to its own voice
            val audioSessionId = audioRecord?.audioSessionId ?: 0
            if (AcousticEchoCanceler.isAvailable()) {
                try {
                    acousticEchoCanceler = AcousticEchoCanceler.create(audioSessionId)
                    acousticEchoCanceler?.enabled = true
                    Log.d(TAG, "AcousticEchoCanceler enabled successfully")
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to enable AcousticEchoCanceler", e)
                    // Continue without AEC - not a fatal error
                }
            } else {
                Log.w(TAG, "AcousticEchoCanceler not available on this device")
            }

            // Enable Noise Suppressor if available
            // Reduces background noise which can also trigger false VAD
            if (NoiseSuppressor.isAvailable()) {
                try {
                    noiseSuppressor = NoiseSuppressor.create(audioSessionId)
                    noiseSuppressor?.enabled = true
                    Log.d(TAG, "NoiseSuppressor enabled successfully")
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to enable NoiseSuppressor", e)
                    // Continue without NS - not a fatal error
                }
            } else {
                Log.w(TAG, "NoiseSuppressor not available on this device")
            }

            // Start recording
            audioRecord?.startRecording()
            isRecording.set(true)

            // Start recording thread
            recordingThread = Thread {
                recordAudio()
            }.apply {
                name = "AudioRecorder-Thread"
                priority = Thread.MAX_PRIORITY
                start()
            }

            Log.d(TAG, "Recording started - Sample Rate: $SAMPLE_RATE Hz, Chunk Size: $CHUNK_SIZE bytes")

        } catch (e: SecurityException) {
            Log.e(TAG, "Missing RECORD_AUDIO permission", e)
            cleanup()
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start recording", e)
            cleanup()
            onError(e)
        }
    }

    /**
     * Stop recording audio.
     * Safe to call multiple times.
     * Releases audio focus when stopping.
     */
    fun stopRecording() {
        if (!isRecording.getAndSet(false)) {
            return
        }

        isPaused.set(false)
        Log.d(TAG, "Stopping recording")
        cleanup()

        // Release audio focus when recording stops
        releaseAudioFocus()
    }

    /**
     * Check if currently recording.
     */
    fun isRecording(): Boolean = isRecording.get()

    /**
     * Check if recording is currently paused (due to audio focus loss).
     */
    fun isPaused(): Boolean = isPaused.get()

    /**
     * Get the audio session ID for this recorder.
     * This can be used to coordinate with AudioPlayer for proper AEC.
     *
     * @return The audio session ID, or 0 if not recording
     */
    fun getAudioSessionId(): Int = audioRecord?.audioSessionId ?: 0

    /**
     * Check if Acoustic Echo Canceler is currently enabled.
     */
    fun isAecEnabled(): Boolean = acousticEchoCanceler?.enabled == true

    /**
     * Check if Noise Suppressor is currently enabled.
     */
    fun isNsEnabled(): Boolean = noiseSuppressor?.enabled == true

    /**
     * Recording loop - reads audio data in chunks and delivers via callback.
     * Handles paused state during transient audio focus loss.
     */
    private fun recordAudio() {
        val buffer = ByteArray(CHUNK_SIZE)

        try {
            while (isRecording.get()) {
                // Skip reading when paused (during audio focus loss)
                if (isPaused.get()) {
                    Thread.sleep(50) // Brief sleep to avoid busy waiting
                    continue
                }

                val bytesRead = audioRecord?.read(buffer, 0, CHUNK_SIZE) ?: 0

                when {
                    bytesRead == AudioRecord.ERROR_INVALID_OPERATION -> {
                        Log.e(TAG, "Invalid operation while reading audio")
                        onError(IllegalStateException("AudioRecord invalid operation"))
                        break
                    }
                    bytesRead == AudioRecord.ERROR_BAD_VALUE -> {
                        Log.e(TAG, "Bad value while reading audio")
                        onError(IllegalArgumentException("AudioRecord bad value"))
                        break
                    }
                    bytesRead > 0 -> {
                        // Deliver audio data to callback (only if not paused)
                        if (!isPaused.get()) {
                            // Create a copy to avoid buffer reuse issues
                            val audioData = buffer.copyOf(bytesRead)
                            onAudioData(audioData)
                        }
                    }
                    bytesRead == 0 -> {
                        Log.w(TAG, "No audio data read")
                    }
                }
            }
        } catch (e: InterruptedException) {
            Log.d(TAG, "Recording thread interrupted")
        } catch (e: Exception) {
            Log.e(TAG, "Error in recording loop", e)
            onError(e)
        } finally {
            Log.d(TAG, "Recording loop ended")
        }
    }

    /**
     * Clean up resources.
     */
    private fun cleanup() {
        // Stop recording thread
        recordingThread?.interrupt()
        recordingThread = null

        // Release Acoustic Echo Canceler
        try {
            acousticEchoCanceler?.release()
            acousticEchoCanceler = null
            Log.d(TAG, "AcousticEchoCanceler released")
        } catch (e: Exception) {
            Log.w(TAG, "Error releasing AcousticEchoCanceler", e)
        }

        // Release Noise Suppressor
        try {
            noiseSuppressor?.release()
            noiseSuppressor = null
            Log.d(TAG, "NoiseSuppressor released")
        } catch (e: Exception) {
            Log.w(TAG, "Error releasing NoiseSuppressor", e)
        }

        // Stop and release AudioRecord
        try {
            audioRecord?.stop()
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping AudioRecord", e)
        }

        try {
            audioRecord?.release()
        } catch (e: Exception) {
            Log.w(TAG, "Error releasing AudioRecord", e)
        }

        audioRecord = null
        Log.d(TAG, "AudioRecorder cleanup complete")
    }

    /**
     * Release all resources.
     * Call when the recorder is no longer needed.
     * Also releases audio focus if held.
     */
    fun release() {
        stopRecording()
        releaseAudioFocus()
    }
}
