package com.daylink.app.domain.models

/**
 * AI processing status for notifications.
 *
 * **Feature**: 033 - Android Notifications System
 * **Phase**: 1 - Setup Infrastructure (T005)
 *
 * Represents the state of AI processing for a notification:
 * - NOT_PROCESSED: AI agent disabled or notification not yet processed
 * - PROCESSING: AI processing request sent to backend (in-flight)
 * - PROCESSED: AI successfully processed notification (refactored message available)
 * - TIMEOUT: AI processing exceeded 10-second timeout
 * - ERROR: AI processing failed with error
 *
 * When processed successfully:
 * - message field contains refactored message
 * - originalMessage field contains original message (before AI)
 * - aiReasoning field contains AI explanation
 *
 * When timeout/error:
 * - message field contains original message (unchanged)
 * - originalMessage field is null
 * - Manual retry available in UI
 */
enum class AIProcessingStatus {
    NOT_PROCESSED,
    PROCESSING,
    PROCESSED,
    TIMEOUT,
    ERROR;

    /**
     * Convert to database string representation.
     * Uses lowercase with underscores for database storage.
     */
    fun toDbString(): String = name.lowercase()

    /**
     * Check if notification was successfully processed by AI.
     */
    fun isProcessed(): Boolean = this == PROCESSED

    /**
     * Check if AI processing is in a terminal failure state (can be retried).
     */
    fun canRetry(): Boolean = this == TIMEOUT || this == ERROR

    companion object {
        /**
         * Parse from database string representation.
         * Handles case-insensitive parsing.
         */
        fun fromDbString(value: String): AIProcessingStatus {
            return values().firstOrNull {
                it.name.equals(value, ignoreCase = true)
            } ?: throw IllegalArgumentException("Invalid AIProcessingStatus: $value")
        }
    }
}
