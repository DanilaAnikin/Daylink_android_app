// utils/NotificationFilterEngine.kt
package com.daylink.app.utils

import com.daylink.app.domain.models.FilteringRules
import com.daylink.app.domain.models.FilteringStatus
import com.daylink.app.utils.AppNameParser
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * NotificationFilterEngine - Applies whitelist/blacklist filtering rules
 *
 * **Feature**: 033 - Android Notifications System
 * **Phase**: 2 - Foundational Infrastructure (T026)
 *
 * Evaluates notifications against workspace filtering rules with whitelist precedence.
 *
 * **Filtering Logic** (in order of precedence):
 * 1. If filteringEnabled = false → PASSED (skip all rules)
 * 2. Text Whitelist Check:
 *    - If ANY textWhitelist pattern matches → FILTERED_WHITELIST
 *    - (Overrides app blacklist and text blacklist)
 * 3. Text Blacklist Check:
 *    - If ANY textBlacklist pattern matches → FILTERED_BLACKLIST
 * 4. App Whitelist Check:
 *    - If app in appWhitelist → FILTERED_WHITELIST
 * 5. App Blacklist Check:
 *    - If app in appBlacklist → FILTERED_BLACKLIST
 * 6. Default → PASSED (no rule matched)
 *
 * **Pattern Matching**:
 * - Case-insensitive substring matching
 * - Example: pattern "urgent" matches "URGENT MESSAGE" and "Is this urgent?"
 *
 * **Performance**: ~2ms per notification evaluation (typical rules)
 *
 * @see FilteringRules Filtering configuration
 * @see FilteringStatus Result enum
 */
@Singleton
class NotificationFilterEngine @Inject constructor() {

    /**
     * Apply filtering rules to notification
     *
     * Returns filtering result with status and human-readable reason.
     *
     * @param message Notification message content
     * @param sourceApp App package name (e.g., "com.whatsapp"), null for non-app sources
     * @param rules Workspace filtering rules
     * @return FilteringResult with status and reason
     */
    fun applyFilteringRules(
        message: String,
        sourceApp: String?,
        rules: FilteringRules
    ): FilteringResult {
        // Step 1: Check if filtering disabled
        if (!rules.filteringEnabled) {
            return FilteringResult(
                status = FilteringStatus.PASSED,
                reason = null
            )
        }

        // Step 2: Text Whitelist Check (highest precedence)
        rules.textWhitelist.forEach { pattern ->
            if (message.contains(pattern, ignoreCase = true)) {
                val reason = "Text pattern whitelisted: \"$pattern\""
                Timber.d("Notification passed filtering: $reason")
                return FilteringResult(
                    status = FilteringStatus.FILTERED_WHITELIST,
                    reason = reason
                )
            }
        }

        // Step 3: Text Blacklist Check
        rules.textBlacklist.forEach { pattern ->
            if (message.contains(pattern, ignoreCase = true)) {
                val reason = "Text pattern blacklisted: \"$pattern\""
                Timber.d("Notification filtered: $reason")
                return FilteringResult(
                    status = FilteringStatus.FILTERED_BLACKLIST,
                    reason = reason
                )
            }
        }

        // Step 4: App Whitelist Check
        if (sourceApp != null && rules.appWhitelist.contains(sourceApp)) {
            val friendlyAppName = AppNameParser.getFriendlyName(sourceApp) ?: sourceApp
            val reason = "App whitelisted: $friendlyAppName"
            Timber.d("Notification passed filtering: $reason")
            return FilteringResult(
                status = FilteringStatus.FILTERED_WHITELIST,
                reason = reason
            )
        }

        // Step 5: App Blacklist Check
        if (sourceApp != null && rules.appBlacklist.contains(sourceApp)) {
            val friendlyAppName = AppNameParser.getFriendlyName(sourceApp) ?: sourceApp
            val reason = "App blacklisted: $friendlyAppName"
            Timber.d("Notification filtered: $reason")
            return FilteringResult(
                status = FilteringStatus.FILTERED_BLACKLIST,
                reason = reason
            )
        }

        // Step 6: Default - No rule matched
        return FilteringResult(
            status = FilteringStatus.PASSED,
            reason = null
        )
    }

    /**
     * Filtering result with status and reason
     */
    data class FilteringResult(
        /**
         * Filtering status
         * - PASSED: No rule matched, pass through
         * - FILTERED_WHITELIST: Matched whitelist rule, pass through
         * - FILTERED_BLACKLIST: Matched blacklist rule, filter out
         */
        val status: FilteringStatus,

        /**
         * Human-readable reason for filtering
         * Example: "Text pattern blacklisted: \"promotional\""
         * Null if passed with no rule match
         */
        val reason: String?
    ) {
        /**
         * Check if notification should be filtered out
         */
        val isFiltered: Boolean
            get() = status == FilteringStatus.FILTERED_BLACKLIST

        /**
         * Check if notification was whitelisted
         */
        val isWhitelisted: Boolean
            get() = status == FilteringStatus.FILTERED_WHITELIST
    }
}
