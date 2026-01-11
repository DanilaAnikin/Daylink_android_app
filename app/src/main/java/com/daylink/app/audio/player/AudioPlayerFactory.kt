package com.daylink.app.audio.player

import android.content.Context
import android.util.Log

/**
 * Factory for creating AudioPlayer instances.
 * Provides a clean API for creating and managing audio players.
 */
object AudioPlayerFactory {

    private const val TAG = "AudioPlayerFactory"

    /**
     * Create and initialize an AudioPlayer instance.
     *
     * @param context Android context for audio focus management
     * @param audioSessionId Optional shared audio session ID for AEC (Acoustic Echo Cancellation)
     * @param onAudioFocusLost Optional callback for when audio focus is lost permanently
     * @return Initialized AudioPlayer instance
     * @throws IllegalStateException if AudioPlayer initialization fails
     */
    fun create(
        context: Context,
        audioSessionId: Int = 0,
        onAudioFocusLost: (() -> Unit)? = null
    ): AudioPlayer {
        return try {
            val player = AudioPlayer(context, audioSessionId, onAudioFocusLost)
            player.initialize()
            Log.d(TAG, "AudioPlayer created with session ID: $audioSessionId")
            player
        } catch (e: Exception) {
            Log.e(TAG, "Failed to create AudioPlayer", e)
            throw e
        }
    }

    /**
     * Create an AudioPlayer instance without automatic initialization.
     * Caller must call initialize() before use.
     *
     * @param context Android context for audio focus management
     * @param audioSessionId Optional shared audio session ID for AEC (Acoustic Echo Cancellation)
     * @param onAudioFocusLost Optional callback for when audio focus is lost permanently
     * @return Uninitialized AudioPlayer instance
     */
    fun createUninitialized(
        context: Context,
        audioSessionId: Int = 0,
        onAudioFocusLost: (() -> Unit)? = null
    ): AudioPlayer {
        return AudioPlayer(context, audioSessionId, onAudioFocusLost)
    }
}
