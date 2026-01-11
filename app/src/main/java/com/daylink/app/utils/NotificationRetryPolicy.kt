// utils/NotificationRetryPolicy.kt
package com.daylink.app.utils

import kotlin.math.pow
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * NotificationRetryPolicy - Exponential backoff calculation for retry logic
 *
 * **Feature**: 033 - Android Notifications System
 * **Phase**: 2 - Foundational Infrastructure (T027)
 *
 * Provides exponential backoff delays for notification sync and forwarding retry.
 *
 * **Sync Retry Delays** (7 attempts):
 * - Attempt 1: 1 second
 * - Attempt 2: 2 seconds
 * - Attempt 3: 4 seconds
 * - Attempt 4: 8 seconds
 * - Attempt 5: 16 seconds
 * - Attempt 6: 32 seconds
 * - Attempt 7: 64 seconds
 * - Total: ~127 seconds (2.1 minutes)
 *
 * **Forwarding Retry Delays** (3 attempts):
 * - Attempt 1: 1 second
 * - Attempt 2: 2 seconds
 * - Attempt 3: 4 seconds
 * - Total: ~7 seconds
 *
 * **Formula**: delay = baseDelay * 2^attemptCount
 *
 * **Usage**:
 * ```kotlin
 * val nextRetryAt = NotificationRetryPolicy.calculateNextRetryDelay(attemptCount)
 * ```
 *
 * @see NotificationSyncState Sync retry tracking
 * @see ForwardingStatus Forwarding retry tracking
 */
object NotificationRetryPolicy {

    /**
     * Base delay for exponential backoff (1 second)
     */
    private val BASE_DELAY = 1.seconds

    /**
     * Max sync retry attempts before marking as failed
     */
    const val MAX_SYNC_RETRY_ATTEMPTS = 7

    /**
     * Max forwarding retry attempts before marking as failed
     */
    const val MAX_FORWARDING_RETRY_ATTEMPTS = 3

    /**
     * Calculate next retry delay using exponential backoff
     *
     * Formula: delay = 1 * 2^attemptCount seconds
     *
     * Examples:
     * - attemptCount=0: 1s
     * - attemptCount=1: 2s
     * - attemptCount=2: 4s
     * - attemptCount=3: 8s
     * - attemptCount=4: 16s
     * - attemptCount=5: 32s
     * - attemptCount=6: 64s
     *
     * @param attemptCount Number of retry attempts made (0-indexed)
     * @return Delay duration before next retry
     */
    fun calculateNextRetryDelay(attemptCount: Int): Duration {
        require(attemptCount >= 0) { "attemptCount must be >= 0" }

        val multiplier = 2.0.pow(attemptCount)
        return BASE_DELAY * multiplier
    }

    /**
     * Calculate next retry timestamp (Unix milliseconds)
     *
     * @param attemptCount Number of retry attempts made (0-indexed)
     * @param currentTimeMillis Current timestamp (default: now)
     * @return Next retry timestamp (Unix milliseconds)
     */
    fun calculateNextRetryTimestamp(
        attemptCount: Int,
        currentTimeMillis: Long = System.currentTimeMillis()
    ): Long {
        val delay = calculateNextRetryDelay(attemptCount)
        return currentTimeMillis + delay.inWholeMilliseconds
    }

    /**
     * Check if sync retry attempts exceeded
     *
     * @param attemptCount Number of retry attempts made
     * @return true if max sync retries exceeded
     */
    fun isSyncMaxRetriesExceeded(attemptCount: Int): Boolean {
        return attemptCount >= MAX_SYNC_RETRY_ATTEMPTS
    }

    /**
     * Check if forwarding retry attempts exceeded
     *
     * @param attemptCount Number of retry attempts made
     * @return true if max forwarding retries exceeded
     */
    fun isForwardingMaxRetriesExceeded(attemptCount: Int): Boolean {
        return attemptCount >= MAX_FORWARDING_RETRY_ATTEMPTS
    }

    /**
     * Get all sync retry delays
     *
     * @return List of delays for all 7 sync attempts
     */
    fun getAllSyncRetryDelays(): List<Duration> {
        return (0 until MAX_SYNC_RETRY_ATTEMPTS).map { calculateNextRetryDelay(it) }
    }

    /**
     * Get all forwarding retry delays
     *
     * @return List of delays for all 3 forwarding attempts
     */
    fun getAllForwardingRetryDelays(): List<Duration> {
        return (0 until MAX_FORWARDING_RETRY_ATTEMPTS).map { calculateNextRetryDelay(it) }
    }

    /**
     * Get total retry duration for sync
     *
     * @return Total duration across all 7 sync attempts (~127s)
     */
    fun getTotalSyncRetryDuration(): Duration {
        return getAllSyncRetryDelays().fold(Duration.ZERO) { acc, delay -> acc + delay }
    }

    /**
     * Get total retry duration for forwarding
     *
     * @return Total duration across all 3 forwarding attempts (~7s)
     */
    fun getTotalForwardingRetryDuration(): Duration {
        return getAllForwardingRetryDelays().fold(Duration.ZERO) { acc, delay -> acc + delay }
    }
}
