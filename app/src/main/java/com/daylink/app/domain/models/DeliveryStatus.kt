package com.daylink.app.domain.models

/**
 * Delivery status for notification forwarding attempts.
 *
 * **Feature**: 033 - Android Notifications System
 * **Phase**: 1 - Setup Infrastructure (T005)
 *
 * Represents the delivery state of a notification to a specific channel:
 * - PENDING: Forwarding attempt not yet made or queued for retry
 * - SUCCESS: Successfully forwarded to channel
 * - FAILED: Forwarding failed (after max retry attempts)
 *
 * Retry policy (exponential backoff):
 * - Attempt 1: 1 second
 * - Attempt 2: 2 seconds
 * - Attempt 3: 4 seconds
 * - After 3 attempts: mark as FAILED
 *
 * Success rate target: 95% success on first attempt
 * Overall success rate target: 99% within 3 attempts
 *
 * Failure reasons may include:
 * - Browser not connected (WebSocket closed)
 * - TTS disabled by user settings
 * - Silent mode active (for mobile voice)
 * - Network connectivity issues
 * - Backend API unavailable
 */
enum class DeliveryStatus {
    PENDING,
    SUCCESS,
    FAILED;

    /**
     * Convert to database string representation.
     * Uses lowercase with underscores for database storage.
     */
    fun toDbString(): String = name.lowercase()

    /**
     * Check if delivery needs retry (pending with attempts < max).
     */
    fun needsRetry(attemptCount: Int): Boolean =
        this == PENDING && attemptCount < MAX_RETRY_ATTEMPTS

    /**
     * Check if delivery is complete (success or max retries exceeded).
     */
    fun isComplete(): Boolean = this == SUCCESS || this == FAILED

    companion object {
        /**
         * Parse from database string representation.
         * Handles case-insensitive parsing.
         */
        fun fromDbString(value: String): DeliveryStatus {
            return values().firstOrNull {
                it.name.equals(value, ignoreCase = true)
            } ?: throw IllegalArgumentException("Invalid DeliveryStatus: $value")
        }

        /**
         * Maximum retry attempts per forwarding channel before marking as failed.
         */
        const val MAX_RETRY_ATTEMPTS = 3
    }
}
