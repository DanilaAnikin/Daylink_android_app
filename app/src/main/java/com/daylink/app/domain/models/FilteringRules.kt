// domain/models/FilteringRules.kt
package com.daylink.app.domain.models

/**
 * Domain model for workspace notification filtering rules
 *
 * **Feature**: 033 - Android Notifications System
 * **Phase**: 2 - Foundational Infrastructure (T020)
 *
 * Configures app/text whitelist/blacklist for notification filtering.
 *
 * **Filtering Logic**:
 * 1. If filteringEnabled = false → PASS (skip filtering)
 * 2. Check text patterns:
 *    - If textWhitelist matches → PASS (override app blacklist)
 *    - If textBlacklist matches → FILTER
 * 3. Check app patterns:
 *    - If appWhitelist matches → PASS
 *    - If appBlacklist matches → FILTER
 * 4. Default → PASS (no rule matched)
 *
 * **Whitelist Precedence**: Text whitelist overrides all blacklists
 *
 * @see com.daylink.app.data.local.entities.FilteringRulesEntity Database entity
 * @see com.daylink.app.utils.NotificationFilterEngine Filter engine
 */
data class FilteringRules(
    /**
     * Workspace UUID
     */
    val workspaceId: String,

    /**
     * Whether filtering is active
     * - true: Apply filtering rules
     * - false: Pass all notifications
     */
    val filteringEnabled: Boolean = false,

    /**
     * App package names to always pass
     * Example: ["com.whatsapp", "com.slack"]
     */
    val appWhitelist: List<String> = emptyList(),

    /**
     * App package names to always filter
     * Example: ["com.facebook.katana", "com.twitter.android"]
     */
    val appBlacklist: List<String> = emptyList(),

    /**
     * Text patterns to always pass (case-insensitive substring)
     * Example: ["urgent", "password reset"]
     */
    val textWhitelist: List<String> = emptyList(),

    /**
     * Text patterns to always filter (case-insensitive substring)
     * Example: ["promotional", "sale"]
     */
    val textBlacklist: List<String> = emptyList(),

    /**
     * Last update timestamp (Unix milliseconds)
     */
    val updatedAt: Long
) {
    /**
     * Check if any filtering rules are configured
     */
    val hasAnyRules: Boolean
        get() = appWhitelist.isNotEmpty() ||
                appBlacklist.isNotEmpty() ||
                textWhitelist.isNotEmpty() ||
                textBlacklist.isNotEmpty()

    /**
     * Check if filtering is effectively enabled
     */
    val isEffectivelyEnabled: Boolean
        get() = filteringEnabled && hasAnyRules

    companion object {
        /**
         * Create default filtering rules (all disabled)
         */
        fun default(workspaceId: String): FilteringRules {
            return FilteringRules(
                workspaceId = workspaceId,
                filteringEnabled = false,
                updatedAt = System.currentTimeMillis()
            )
        }
    }
}
