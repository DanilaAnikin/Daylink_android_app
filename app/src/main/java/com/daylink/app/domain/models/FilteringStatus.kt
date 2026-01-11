package com.daylink.app.domain.models

/**
 * Filtering status for notifications.
 *
 * **Feature**: 033 - Android Notifications System
 * **Phase**: 1 - Setup Infrastructure (T005)
 *
 * Represents the result of applying filtering rules to a notification:
 * - PASSED: Notification passed all filtering rules (not blocked)
 * - FILTERED_WHITELIST: Notification allowed by whitelist rule (app or text pattern)
 * - FILTERED_BLACKLIST: Notification blocked by blacklist rule (app or text pattern)
 * - FILTERED_AI: Notification filtered by AI agent decision
 *
 * Whitelist takes precedence over blacklist.
 * Default behavior when no rules match: PASSED
 */
enum class FilteringStatus {
    PASSED,
    FILTERED_WHITELIST,
    FILTERED_BLACKLIST,
    FILTERED_AI;

    /**
     * Convert to database string representation.
     * Uses lowercase with underscores for database storage.
     */
    fun toDbString(): String = name.lowercase()

    /**
     * Check if notification was filtered (blocked).
     */
    fun isFiltered(): Boolean = this == FILTERED_BLACKLIST || this == FILTERED_AI

    companion object {
        /**
         * Parse from database string representation.
         * Handles case-insensitive parsing.
         */
        fun fromDbString(value: String): FilteringStatus {
            return values().firstOrNull {
                it.name.equals(value, ignoreCase = true)
            } ?: throw IllegalArgumentException("Invalid FilteringStatus: $value")
        }
    }
}
