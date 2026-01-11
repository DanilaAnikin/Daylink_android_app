package com.daylink.app.audio.player

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.util.Log
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.atomic.AtomicBoolean

/**
 * AudioPlayer for playing PCM 16-bit audio at 24kHz mono.
 * Designed for OpenAI Realtime API compatibility.
 *
 * Audio Specifications:
 * - Sample Rate: 24000 Hz (24kHz)
 * - Channel: MONO
 * - Encoding: PCM 16-bit
 * - Streaming mode with queued playback
 *
 * Audio Focus Management:
 * - Requests AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK before playback
 * - Handles focus loss gracefully (pauses playback)
 * - Releases audio focus when playback stops
 */
class AudioPlayer(
    private val context: Context,
    private val audioSessionId: Int = 0,  // Optional shared session ID for AEC
    private val onAudioFocusLost: (() -> Unit)? = null
) {
    private var audioTrack: AudioTrack? = null
    private val audioQueue = LinkedBlockingQueue<ByteArray>()
    private var playbackThread: Thread? = null
    private val isPlaying = AtomicBoolean(false)
    private val isPaused = AtomicBoolean(false)

    // Track total frames written to AudioTrack for accurate playback completion detection
    @Volatile
    private var totalFramesWritten: Long = 0L

    // Track when playback thread is actively processing a chunk to prevent race conditions
    @Volatile
    private var isProcessingChunk: Boolean = false

    // Audio focus management
    private val audioManager: AudioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var audioFocusRequest: AudioFocusRequest? = null
    private var hasAudioFocus = false

    // Audio attributes for media playback
    // USAGE_MEDIA is used to ensure proper audio routing:
    // - Routes to speaker or headphones depending on connection
    // - Does not require communication mode which can cause routing issues
    // - Echo prevention is handled by pausing recording when no headphones connected
    private val audioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    /**
     * Audio focus change listener to handle focus changes from other apps/calls
     */
    private val audioFocusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS -> {
                // Permanent loss - stop playback completely
                Log.d(TAG, "Audio focus lost permanently")
                stop()
                onAudioFocusLost?.invoke()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                // Temporary loss (e.g., phone call) - pause playback
                Log.d(TAG, "Audio focus lost transiently, pausing")
                pausePlayback()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                // Another app wants focus - duck or pause
                // For voice assistant, we should pause as overlapping audio is confusing
                Log.d(TAG, "Audio focus lost with duck request, pausing")
                pausePlayback()
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                // Regained focus - resume playback if paused
                Log.d(TAG, "Audio focus regained")
                resumePlayback()
            }
        }
    }

    companion object {
        private const val TAG = "AudioPlayer"
        private const val SAMPLE_RATE = 24000 // 24kHz for OpenAI Realtime
        private const val CHANNEL_CONFIG = AudioFormat.CHANNEL_OUT_MONO
        private const val AUDIO_FORMAT = AudioFormat.ENCODING_PCM_16BIT
    }

    /**
     * Request audio focus for playback.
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
            audioFocusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(audioAttributes)
                .setOnAudioFocusChangeListener(audioFocusChangeListener)
                .build()

            result = audioManager.requestAudioFocus(audioFocusRequest!!)
        } else {
            // Legacy audio focus request for older devices
            // Use STREAM_MUSIC to route to main speaker (not STREAM_VOICE_CALL which routes to earpiece)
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
     * Check if wired headphones or bluetooth audio device is connected.
     * Used to determine if recording should be paused during playback
     * to prevent echo (when playing through speaker).
     */
    fun isHeadphonesConnected(): Boolean {
        val audioDevices = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        return audioDevices.any { device ->
            device.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
            device.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
            device.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
            device.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
            device.type == AudioDeviceInfo.TYPE_USB_HEADSET
        }
    }

    /**
     * Pause playback (used during transient audio focus loss).
     * Playback can be resumed when focus is regained.
     */
    private fun pausePlayback() {
        if (!isPlaying.get() || isPaused.get()) {
            return
        }

        isPaused.set(true)
        try {
            audioTrack?.pause()
        } catch (e: Exception) {
            Log.w(TAG, "Error pausing AudioTrack", e)
        }
        Log.d(TAG, "Playback paused")
    }

    /**
     * Resume playback after a transient pause.
     */
    private fun resumePlayback() {
        if (!isPlaying.get() || !isPaused.get()) {
            return
        }

        isPaused.set(false)
        try {
            audioTrack?.play()
        } catch (e: Exception) {
            Log.w(TAG, "Error resuming AudioTrack", e)
        }
        Log.d(TAG, "Playback resumed")
    }

    /**
     * Initialize the AudioPlayer.
     * Must be called before play().
     *
     * @throws IllegalStateException if AudioTrack fails to initialize
     */
    fun initialize() {
        if (audioTrack != null) {
            Log.w(TAG, "AudioPlayer already initialized")
            return
        }

        try {
            // Calculate minimum buffer size
            val minBufferSize = AudioTrack.getMinBufferSize(
                SAMPLE_RATE,
                CHANNEL_CONFIG,
                AUDIO_FORMAT
            )

            if (minBufferSize == AudioTrack.ERROR || minBufferSize == AudioTrack.ERROR_BAD_VALUE) {
                throw IllegalStateException("Invalid AudioTrack configuration")
            }

            // Use larger buffer (4x minimum) for robust streaming of long audio
            val bufferSize = minBufferSize * 4

            // Create AudioTrack instance using shared audio attributes
            val trackBuilder = AudioTrack.Builder()
                .setAudioAttributes(audioAttributes)
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(CHANNEL_CONFIG)
                        .setEncoding(AUDIO_FORMAT)
                        .build()
                )
                .setBufferSizeInBytes(bufferSize)
                .setTransferMode(AudioTrack.MODE_STREAM)

            // Set session ID if provided (for AEC coordination with AudioRecord)
            if (audioSessionId != 0) {
                trackBuilder.setSessionId(audioSessionId)
                Log.d(TAG, "AudioTrack using shared session ID for AEC: $audioSessionId")
            }

            audioTrack = trackBuilder.build()

            if (audioTrack?.state != AudioTrack.STATE_INITIALIZED) {
                throw IllegalStateException("AudioTrack failed to initialize")
            }

            Log.d(TAG, "AudioPlayer initialized - Sample Rate: $SAMPLE_RATE Hz, Buffer: $bufferSize bytes")

        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize AudioPlayer", e)
            cleanup()
            throw e
        }
    }

    /**
     * Queue audio data for playback.
     * If not already playing, starts playback and requests audio focus.
     *
     * @param audioData PCM 16-bit audio data to play
     * @return true if audio was queued successfully, false if audio focus was not granted
     */
    fun play(audioData: ByteArray): Boolean {
        if (audioTrack == null) {
            throw IllegalStateException("AudioPlayer not initialized. Call initialize() first.")
        }

        // Add to queue
        audioQueue.offer(audioData)

        // Start playback if not already playing
        if (!isPlaying.getAndSet(true)) {
            // Request audio focus before starting playback
            if (!requestAudioFocus()) {
                Log.e(TAG, "Audio focus not granted, cannot start playback")
                isPlaying.set(false)
                audioQueue.clear()
                return false
            }
            startPlayback()
        }
        return true
    }

    /**
     * Stop playback and clear the queue.
     * Safe to call multiple times.
     * Releases audio focus when stopping.
     */
    fun stop() {
        if (!isPlaying.getAndSet(false)) {
            return
        }

        isPaused.set(false)
        isProcessingChunk = false
        Log.d(TAG, "Stopping playback")

        // Clear queue
        audioQueue.clear()

        // Reset frames counter
        totalFramesWritten = 0L

        // Stop playback thread
        playbackThread?.interrupt()
        playbackThread = null

        // Pause and flush AudioTrack
        try {
            audioTrack?.pause()
            audioTrack?.flush()
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping AudioTrack", e)
        }

        // Release audio focus when playback stops
        releaseAudioFocus()
    }

    /**
     * Check if currently playing.
     */
    fun isPlaying(): Boolean = isPlaying.get()

    /**
     * Check if playback is currently paused (due to audio focus loss).
     */
    fun isPaused(): Boolean = isPaused.get()

    /**
     * Get the audio session ID of the AudioTrack.
     * This can be used to coordinate with AudioRecord for AEC.
     *
     * @return The audio session ID, or 0 if not initialized
     */
    fun getAudioSessionId(): Int = audioTrack?.audioSessionId ?: 0

    /**
     * Get the number of queued audio chunks.
     */
    fun getQueueSize(): Int = audioQueue.size

    /**
     * Signal that no more audio will be added and playback should finish gracefully.
     * The playback will continue until all queued audio is played, then stop.
     * Audio focus is released only after the queue is drained.
     *
     * This is different from stop() which immediately clears the queue.
     * Use this when you want to let all audio finish playing naturally.
     *
     * @param onComplete callback invoked when all audio has finished playing
     */
    fun finishPlayback(onComplete: (() -> Unit)? = null) {
        if (!isPlaying.get()) {
            Log.d(TAG, "finishPlayback called but not playing")
            onComplete?.invoke()
            return
        }

        Log.d(TAG, "Finishing playback - waiting for queue to drain (${audioQueue.size} chunks)")

        // Start a thread to wait for the queue to drain
        Thread {
            try {
                // Wait for queue to drain AND current chunk to finish processing
                // No fixed timeout - queue WILL drain as playback consumes at real-time speed
                // The loop exits when: queue empty AND not processing a chunk
                // If stop() is called, isPlaying becomes false and loop exits immediately
                Log.d(TAG, "Waiting for audio queue to drain...")
                while (isPlaying.get() && (audioQueue.isNotEmpty() || isProcessingChunk)) {
                    Thread.sleep(50)
                }
                Log.d(TAG, "Audio queue drained")

                // Wait for AudioTrack to actually finish playing all written frames
                val track = audioTrack
                if (track != null && isPlaying.get()) {
                    val targetFrames = totalFramesWritten
                    Log.d(TAG, "Waiting for AudioTrack to finish playing $targetFrames frames")

                    // Variables for stuck detection
                    var lastPosition = 0L
                    var stuckTime = 0
                    var lastLogTime = 0L

                    // Wait for playback to catch up - no fixed timeout since we track progress
                    while (isPlaying.get()) {
                        val playbackHeadPosition = track.playbackHeadPosition.toLong() and 0xFFFFFFFFL

                        // Check if playback has caught up to all written frames
                        if (playbackHeadPosition >= targetFrames) {
                            Log.d(TAG, "Playback caught up: position=$playbackHeadPosition, target=$targetFrames")
                            break
                        }

                        // Also handle the case where position wrapped around
                        // If target is very large and position is small, we may have wrapped
                        if (targetFrames > Int.MAX_VALUE && playbackHeadPosition < Int.MAX_VALUE / 2) {
                            Log.d(TAG, "Playback position likely wrapped around, considering complete")
                            break
                        }

                        // Check if playback is stuck (position not advancing)
                        if (playbackHeadPosition == lastPosition) {
                            stuckTime += 50
                            if (stuckTime > 5000) {  // Stuck for 5 seconds
                                Log.w(TAG, "Playback appears stuck at position $playbackHeadPosition, breaking out")
                                break
                            }
                        } else {
                            stuckTime = 0
                            lastPosition = playbackHeadPosition
                        }

                        // Log progress periodically (every 5 seconds)
                        val remainingFrames = targetFrames - playbackHeadPosition
                        val remainingSeconds = remainingFrames / SAMPLE_RATE
                        val currentTime = System.currentTimeMillis()
                        if (currentTime - lastLogTime >= 5000) {
                            Log.d(TAG, "Playback progress: ${remainingSeconds}s remaining (position=$playbackHeadPosition, target=$targetFrames)")
                            lastLogTime = currentTime
                        }

                        Thread.sleep(50)
                    }

                    // Add buffer for audio hardware latency (AudioTrack internal buffer)
                    // 300ms provides sufficient margin for hardware processing
                    if (isPlaying.get()) {
                        Thread.sleep(300)
                    }

                    Log.d(TAG, "AudioTrack playback completed")
                }

                Log.d(TAG, "Stopping playback gracefully")

                // Now stop cleanly
                isPlaying.set(false)
                isPaused.set(false)

                // Reset frames counter
                totalFramesWritten = 0L

                // Interrupt the playback thread
                playbackThread?.interrupt()
                playbackThread = null

                // Pause and flush AudioTrack
                try {
                    audioTrack?.pause()
                    audioTrack?.flush()
                } catch (e: Exception) {
                    Log.w(TAG, "Error stopping AudioTrack", e)
                }

                // Release audio focus after playback is complete
                releaseAudioFocus()

                Log.d(TAG, "Playback finished gracefully")
                onComplete?.invoke()

            } catch (e: InterruptedException) {
                Log.d(TAG, "finishPlayback interrupted")
                stop() // Fall back to immediate stop
                onComplete?.invoke()
            } catch (e: Exception) {
                Log.e(TAG, "Error in finishPlayback", e)
                stop() // Fall back to immediate stop
                onComplete?.invoke()
            }
        }.apply {
            name = "AudioPlayer-Finish-Thread"
            start()
        }
    }

    /**
     * Start the playback thread.
     */
    private fun startPlayback() {
        // Reset frames counter for new playback session
        totalFramesWritten = 0L

        playbackThread = Thread {
            playAudio()
        }.apply {
            name = "AudioPlayer-Thread"
            priority = Thread.MAX_PRIORITY
            start()
        }

        // Start AudioTrack playback
        try {
            audioTrack?.play()
            Log.d(TAG, "Playback started")
        } catch (e: Exception) {
            Log.e(TAG, "Error starting AudioTrack", e)
            isPlaying.set(false)
        }
    }

    /**
     * Playback loop - reads from queue and writes to AudioTrack.
     * Handles paused state during transient audio focus loss.
     * Uses retry loop to ensure all bytes are written even with partial writes.
     */
    private fun playAudio() {
        try {
            while (isPlaying.get()) {
                // Skip writing when paused (during audio focus loss)
                if (isPaused.get()) {
                    Thread.sleep(50) // Brief sleep to avoid busy waiting
                    continue
                }

                // Poll with timeout to allow thread interruption
                val audioData = audioQueue.poll(100, java.util.concurrent.TimeUnit.MILLISECONDS)

                if (audioData != null && audioData.isNotEmpty()) {
                    // Mark that we are processing a chunk (for finishPlayback synchronization)
                    isProcessingChunk = true

                    try {
                        // Only write if not paused
                        if (!isPaused.get()) {
                            // Retry loop to ensure all bytes are written even with partial writes
                            var offset = 0
                            var remaining = audioData.size

                            while (remaining > 0 && isPlaying.get() && !isPaused.get()) {
                                val bytesWritten = audioTrack?.write(audioData, offset, remaining) ?: 0

                                if (bytesWritten > 0) {
                                    offset += bytesWritten
                                    remaining -= bytesWritten

                                    // Track frames written for accurate playback completion detection
                                    // For 16-bit mono: 1 frame = 2 bytes (16 bits per sample, 1 channel)
                                    val framesWritten = bytesWritten / 2
                                    totalFramesWritten += framesWritten

                                    if (remaining > 0) {
                                        Log.d(TAG, "Partial write: $bytesWritten bytes, $remaining remaining, retrying")
                                    }
                                } else if (bytesWritten < 0) {
                                    Log.e(TAG, "AudioTrack write error: $bytesWritten")
                                    break
                                } else {
                                    // bytesWritten == 0, AudioTrack buffer is full, wait a bit
                                    Log.d(TAG, "AudioTrack buffer full, waiting before retry")
                                    Thread.sleep(10)
                                }
                            }

                            // If we got paused mid-write and have remaining data, re-queue
                            if (remaining > 0 && isPaused.get()) {
                                val remainingData = audioData.copyOfRange(offset, audioData.size)
                                audioQueue.offer(remainingData)
                                Log.d(TAG, "Re-queued $remaining bytes due to pause")
                            }
                        } else {
                            // Re-queue the audio data if we got paused before writing
                            audioQueue.offer(audioData)
                        }
                    } finally {
                        // Always clear the processing flag when done with this chunk
                        isProcessingChunk = false
                    }
                }
            }
        } catch (e: InterruptedException) {
            Log.d(TAG, "Playback thread interrupted")
        } catch (e: Exception) {
            Log.e(TAG, "Error in playback loop", e)
        } finally {
            // Clear processing flag in case of exception
            isProcessingChunk = false

            // Ensure AudioTrack is paused
            try {
                audioTrack?.pause()
            } catch (e: Exception) {
                Log.w(TAG, "Error pausing AudioTrack", e)
            }
            // Release audio focus when playback loop ends
            releaseAudioFocus()
            Log.d(TAG, "Playback loop ended")
        }
    }

    /**
     * Clean up resources.
     */
    private fun cleanup() {
        // Stop playback thread
        playbackThread?.interrupt()
        playbackThread = null

        // Clear queue
        audioQueue.clear()

        // Stop and release AudioTrack
        try {
            audioTrack?.stop()
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping AudioTrack", e)
        }

        try {
            audioTrack?.release()
        } catch (e: Exception) {
            Log.w(TAG, "Error releasing AudioTrack", e)
        }

        audioTrack = null
        Log.d(TAG, "AudioPlayer cleanup complete")
    }

    /**
     * Release all resources.
     * Call when the player is no longer needed.
     * Also releases audio focus if held.
     */
    fun release() {
        stop()
        cleanup()
        releaseAudioFocus()
    }
}
