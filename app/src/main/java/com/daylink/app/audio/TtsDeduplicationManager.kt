// app/src/main/java/com/danila/voiceassistant/audio/TtsDeduplicationManager.kt
package com.daylink.app.audio

import android.util.Log
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Global TTS deduplication manager to prevent duplicate TTS readings
 * within a 5-second window.
 *
 * This singleton tracks recently spoken messages using content fingerprints
 * and provides thread-safe deduplication across all TTS paths in the app.
 *
 * Usage:
 * ```
 * if (ttsDeduplicationManager.shouldSpeak(message)) {
 *     ttsManager.speak(message)
 * }
 * ```
 */
@Singleton
class TtsDeduplicationManager @Inject constructor() {
    companion object {
        private const val TAG = "TtsDeduplicationMgr"
        private const val DEDUPLICATION_WINDOW_MS = 5000L
    }

    // Map of message fingerprint to timestamp (when it was last spoken)
    private val recentMessages = ConcurrentHashMap<String, Long>()

    /**
     * Checks if a message should be spoken based on deduplication rules.
     *
     * @param message The message content to check
     * @return true if the message should be spoken (not a duplicate), false otherwise
     */
    fun shouldSpeak(message: String): Boolean {
        if (message.isBlank()) {
            Log.d(TAG, "Empty message, skipping TTS")
            return false
        }

        val fingerprint = hashMessage(message)
        val currentTime = System.currentTimeMillis()

        Log.d(TAG, "Checking message (fingerprint: ${fingerprint.take(8)}..., cache size: ${recentMessages.size})")

        // Clean up old entries before checking
        cleanupOldEntries(currentTime)

        // Check if message was recently spoken
        val lastSpokenTime = recentMessages[fingerprint]
        if (lastSpokenTime != null) {
            val timeSinceLastSpoken = currentTime - lastSpokenTime
            if (timeSinceLastSpoken < DEDUPLICATION_WINDOW_MS) {
                Log.d(TAG, "❌ Duplicate TTS detected within ${timeSinceLastSpoken}ms, skipping (message: '${message.take(50)}...')")
                return false
            } else {
                Log.d(TAG, "Message was spoken ${timeSinceLastSpoken}ms ago (outside window), allowing")
            }
        } else {
            Log.d(TAG, "Message not in cache, first time speaking")
        }

        // Mark message as spoken
        recentMessages[fingerprint] = currentTime
        Log.d(TAG, "✅ TTS allowed for message (fingerprint: ${fingerprint.take(8)}..., message: '${message.take(50)}...')")
        return true
    }

    /**
     * Removes entries older than the deduplication window.
     *
     * @param currentTime The current timestamp in milliseconds
     */
    private fun cleanupOldEntries(currentTime: Long) {
        val threshold = currentTime - DEDUPLICATION_WINDOW_MS
        val iterator = recentMessages.entries.iterator()
        var removedCount = 0

        while (iterator.hasNext()) {
            val entry = iterator.next()
            if (entry.value < threshold) {
                iterator.remove()
                removedCount++
            }
        }

        if (removedCount > 0) {
            Log.d(TAG, "Cleaned up $removedCount old TTS entries")
        }
    }

    /**
     * Creates a SHA-256 fingerprint of the message for deduplication.
     *
     * @param message The message content to hash
     * @return Hex string representation of the hash
     */
    private fun hashMessage(message: String): String {
        return try {
            val digest = MessageDigest.getInstance("SHA-256")
            val hashBytes = digest.digest(message.toByteArray(Charsets.UTF_8))
            hashBytes.joinToString("") { "%02x".format(it) }
        } catch (e: Exception) {
            Log.e(TAG, "Error hashing message, using fallback", e)
            // Fallback to simple string hash if SHA-256 fails
            message.hashCode().toString()
        }
    }

    /**
     * Clears all tracked messages (useful for testing or manual reset).
     */
    fun clear() {
        recentMessages.clear()
        Log.d(TAG, "TTS deduplication cache cleared")
    }
}
