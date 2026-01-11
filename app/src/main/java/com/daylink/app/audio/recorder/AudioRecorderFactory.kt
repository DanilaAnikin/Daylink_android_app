package com.daylink.app.audio.recorder

import android.content.Context
import android.content.pm.PackageManager
import android.Manifest

/**
 * Factory for creating AudioRecorder instances.
 * Handles permission checking and provides a clean API for creating recorders.
 *
 * Note: AudioRecord auto-generates its session ID on creation. The session ID
 * cannot be set externally on AudioRecord. To enable AEC (Acoustic Echo Cancellation),
 * create the AudioRecorder first, get its session ID via getAudioSessionId(), then
 * pass that session ID to AudioPlayer/AudioTrack.
 */
object AudioRecorderFactory {

    /**
     * Create an AudioRecorder instance.
     *
     * Note: AudioRecord auto-generates its audio session ID. To enable AEC,
     * call getAudioSessionId() after creation and pass it to AudioPlayer.
     *
     * @param context Android context for permission checking and audio focus management
     * @param onAudioData Callback for receiving audio chunks (4800 bytes / 100ms)
     * @param onError Callback for handling errors
     * @param onAudioFocusLost Optional callback for when audio focus is lost permanently
     * @return AudioRecorder instance
     * @throws SecurityException if RECORD_AUDIO permission not granted
     */
    fun create(
        context: Context,
        onAudioData: (ByteArray) -> Unit,
        onError: (Throwable) -> Unit,
        onAudioFocusLost: (() -> Unit)? = null
    ): AudioRecorder {
        // Check for RECORD_AUDIO permission
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED) {
            throw SecurityException("RECORD_AUDIO permission not granted")
        }

        return AudioRecorder(
            context = context,
            onAudioData = onAudioData,
            onError = onError,
            onAudioFocusLost = onAudioFocusLost
        )
    }

    /**
     * Check if RECORD_AUDIO permission is granted.
     *
     * @param context Android context
     * @return true if permission granted, false otherwise
     */
    fun hasRecordPermission(context: Context): Boolean {
        return context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    }
}
