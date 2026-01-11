package com.daylink.app.audio

import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.util.Log

/**
 * Manages shared audio session IDs for AEC (Acoustic Echo Cancellation).
 *
 * For proper AEC, AudioRecord and AudioTrack must share the same audio session ID.
 * This tells the AEC which playback audio to cancel from the recorded audio.
 *
 * API Level Considerations:
 * - API 29+: Both AudioRecord and AudioTrack support setSessionId() in Builder
 * - API 21-28: Only AudioTrack supports setSessionId() in Builder
 *   For these devices, AudioRecord must be created first, then its session ID
 *   is passed to AudioTrack.
 */
class AudioSessionManager(context: Context) {

    companion object {
        private const val TAG = "AudioSessionManager"
    }

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    @Volatile
    private var sharedSessionId: Int = 0

    /**
     * Generate a new shared audio session ID.
     * Call this before creating AudioRecord and AudioTrack.
     *
     * @return The generated session ID
     */
    fun generateSessionId(): Int {
        sharedSessionId = audioManager.generateAudioSessionId()
        Log.d(TAG, "Generated shared audio session ID: $sharedSessionId")
        return sharedSessionId
    }

    /**
     * Get the current shared session ID.
     *
     * @return The current session ID, or 0 if not yet generated
     */
    fun getSessionId(): Int = sharedSessionId

    /**
     * Set the session ID (used when AudioRecord creates the session on older APIs).
     *
     * @param sessionId The session ID from AudioRecord
     */
    fun setSessionId(sessionId: Int) {
        sharedSessionId = sessionId
        Log.d(TAG, "Set shared audio session ID from AudioRecord: $sharedSessionId")
    }

    /**
     * Check if AudioRecord.Builder supports setSessionId().
     * This is only available on API 29+.
     */
    fun supportsAudioRecordSessionId(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

    /**
     * Clear the session ID (call when session ends).
     */
    fun clearSessionId() {
        sharedSessionId = 0
        Log.d(TAG, "Cleared shared audio session ID")
    }
}
