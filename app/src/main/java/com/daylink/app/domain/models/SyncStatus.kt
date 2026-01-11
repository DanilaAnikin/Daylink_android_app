package com.daylink.app.domain.models

/**
 * Sync status for notification offline queue.
 *
 * **Feature**: 033 - Android Notifications System
 * **Phase**: 1 - Setup Infrastructure (T005)
 *
 * Represents the synchronization state of a locally captured notification:
 * - PENDING: Notification captured locally, waiting for backend sync
 * - SYNCED: Successfully synced to backend API
 * - FAILED: Sync failed, will retry with exponential backoff
 * - ABANDONED: Max retry attempts (7) exceeded, sync abandoned
 *
 * Retry policy (exponential backoff):
 * - Attempt 1: 1 second
 * - Attempt 2: 2 seconds
 * - Attempt 3: 4 seconds
 * - Attempt 4: 8 seconds
 * - Attempt 5: 16 seconds
 * - Attempt 6: 32 seconds
 * - Attempt 7: 64 seconds
 * - After 7 attempts: ABANDONED
 *
 * Success rate target: 99% within 7 attempts
 */
enum class SyncStatus {
    PENDING,
    SYNCED,
    FAILED,
    ABANDONED;

    /**
     * Convert to database string representation.
     * Uses lowercase with underscores for database storage.
     */
    fun toDbString(): String = name.lowercase()

    /**
     * Check if notification needs sync (pending or failed).
     */
    fun needsSync(): Boolean = this == PENDING || this == FAILED

    /**
     * Check if sync is complete (synced or abandoned).
     */
    fun isComplete(): Boolean = this == SYNCED || this == ABANDONED

    companion object {
        /**
         * Parse from database string representation.
         * Handles case-insensitive parsing.
         */
        fun fromDbString(value: String): SyncStatus {
            return values().firstOrNull {
                it.name.equals(value, ignoreCase = true)
            } ?: throw IllegalArgumentException("Invalid SyncStatus: $value")
        }

        /**
         * Maximum retry attempts before marking as abandoned.
         */
        const val MAX_RETRY_ATTEMPTS = 7
    }
}
