// domain/usecases/filter/FilterEvaluationEngine.kt
package com.daylink.app.domain.usecases.filter

import com.daylink.app.di.DefaultDispatcher
import com.daylink.app.domain.models.*
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.time.Instant
import java.time.ZoneId
import java.util.Collections
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Filter evaluation engine for notification filtering.
 *
 * Evaluates notifications against a list of filters and determines
 * the appropriate action (ACCEPT or DENY) based on priority-based
 * conflict resolution.
 *
 * **Performance Target**: <100ms p99 for evaluation
 *
 * **Priority Resolution Rules**:
 * 1. Higher priority filter wins
 * 2. Equal priority: DENY takes precedence over ACCEPT
 * 3. No matching filters: defaults to ACCEPT
 *
 * **Architecture**: Extracted from T020 notification processing pipeline
 * to support both real-time filtering and batch evaluation.
 */
@Singleton
class FilterEvaluationEngine @Inject constructor(
    @DefaultDispatcher private val defaultDispatcher: CoroutineDispatcher
) {
    // Thread-safe regex cache with LRU eviction (max 50 patterns)
    // Uses synchronized wrapper to prevent ConcurrentModificationException
    // when multiple NotificationListenerService coroutines evaluate filters concurrently
    private val regexCache: MutableMap<String, Regex> = Collections.synchronizedMap(
        object : LinkedHashMap<String, Regex>(50, 0.75f, true) {
            override fun removeEldestEntry(eldest: Map.Entry<String, Regex>): Boolean = size > 50
        }
    )

    /**
     * Evaluate filters against a notification.
     *
     * @param notification The notification to evaluate
     * @param filters List of filters to check (should already be sorted by priority)
     * @return Evaluation result with action and matched filter
     */
    suspend fun evaluateFilters(
        notification: Notification,
        filters: List<AdvancedNotificationFilter>
    ): FilterEvaluationResult = withContext(defaultDispatcher) {
        // If no filters, default to ACCEPT
        if (filters.isEmpty()) {
            return@withContext FilterEvaluationResult(
                action = FilterAction.ACCEPT,
                matchedFilter = null,
                reason = "No filters configured"
            )
        }

        // Sort filters by priority DESC, then DENY before ACCEPT for equal priority
        val sortedFilters = filters
            .filter { it.isEnabled }
            .sortedWith(
                compareByDescending<AdvancedNotificationFilter> { it.priority }
                    .thenBy { if (it.action == FilterAction.DENY) 0 else 1 }
            )

        // Evaluate filters in sorted order (first match wins)
        for (filter in sortedFilters) {
            if (matchesCriteria(notification, filter.criteria)) {
                return@withContext FilterEvaluationResult(
                    action = filter.action,
                    matchedFilter = filter,
                    reason = buildReason(filter, notification)
                )
            }
        }

        // No filters matched, default to ACCEPT
        return@withContext FilterEvaluationResult(
            action = FilterAction.ACCEPT,
            matchedFilter = null,
            reason = "No matching filters"
        )
    }

    /**
     * Check if notification matches filter criteria.
     * ALL non-null criteria must match (AND logic).
     */
    private fun matchesCriteria(
        notification: Notification,
        criteria: FilterCriteria
    ): Boolean {
        // If no criteria defined, filter doesn't match
        if (!criteria.hasAnyCriteria()) {
            return false
        }

        // Text pattern criterion
        criteria.textPattern?.let {
            if (!matchesTextPattern(notification.message, it)) {
                return false
            }
        }

        // Source app criterion
        criteria.sourceApp?.let {
            if (!matchesSourceApp(notification, it)) {
                return false
            }
        }

        // Date range criterion
        criteria.dateRange?.let {
            if (!matchesDateRange(notification.createdAt, it)) {
                return false
            }
        }

        // Days of week criterion
        criteria.daysOfWeek?.let {
            if (!matchesDaysOfWeek(notification.createdAt, it)) {
                return false
            }
        }

        // Source type criterion
        criteria.sourceType?.let {
            if (!matchesSourceType(notification.sourceChannel, it)) {
                return false
            }
        }

        // All criteria matched
        return true
    }

    /**
     * Match text pattern criterion with null safety.
     */
    private fun matchesTextPattern(
        message: String?,
        criterion: TextPatternCriteria
    ): Boolean {
        // Null safety check
        if (message.isNullOrEmpty()) return false
        if (criterion.pattern.isEmpty()) return false

        return when (criterion.type) {
            TextPatternType.CONTAINS -> {
                message.contains(criterion.pattern, ignoreCase = true)
            }
            TextPatternType.REGEX -> {
                try {
                    val regex = regexCache.getOrPut(criterion.pattern) {
                        Regex(criterion.pattern, RegexOption.IGNORE_CASE)
                    }
                    regex.containsMatchIn(message)
                } catch (e: Exception) {
                    Timber.e(e, "Invalid regex pattern: ${criterion.pattern}")
                    false
                }
            }
            TextPatternType.EXACT -> {
                message.equals(criterion.pattern, ignoreCase = true)
            }
            TextPatternType.STARTS_WITH -> {
                message.startsWith(criterion.pattern, ignoreCase = true)
            }
            TextPatternType.ENDS_WITH -> {
                message.endsWith(criterion.pattern, ignoreCase = true)
            }
        }
    }

    /**
     * Match source app criterion (OR logic - matches either package OR friendly name).
     */
    private fun matchesSourceApp(
        notification: Notification,
        criterion: SourceAppCriteria
    ): Boolean {
        val notificationPackage = notification.packageName
        val notificationFriendlyName = notification.friendlySourceApp

        // If notification has no source app info, can't match
        if (notificationPackage == null && notificationFriendlyName == null) {
            return false
        }

        // Match package name
        if (notificationPackage != null &&
            notificationPackage.equals(criterion.packageName, ignoreCase = true)) {
            return true
        }

        // Match friendly name if available
        if (criterion.friendlyName != null &&
            notificationFriendlyName != null &&
            notificationFriendlyName.equals(criterion.friendlyName, ignoreCase = true)) {
            return true
        }

        return false
    }

    /**
     * Match date range criterion (inclusive).
     */
    private fun matchesDateRange(
        timestamp: Long,
        criterion: DateRangeCriteria
    ): Boolean {
        return timestamp >= criterion.start && timestamp <= criterion.end
    }

    /**
     * Match days of week criterion (timezone-aware).
     */
    private fun matchesDaysOfWeek(
        timestamp: Long,
        criterion: DaysOfWeekCriteria
    ): Boolean {
        // Use system default timezone
        val zoneId = ZoneId.systemDefault()
        val localDate = Instant.ofEpochMilli(timestamp).atZone(zoneId).toLocalDate()
        val dayOfWeek = localDate.dayOfWeek

        // Convert java.time.DayOfWeek to our DayOfWeekFilter enum
        val ourDayOfWeek = DayOfWeekFilter.fromJavaTimeDayOfWeek(dayOfWeek)

        return criterion.days.contains(ourDayOfWeek)
    }

    /**
     * Match source type criterion.
     */
    private fun matchesSourceType(
        sourceChannel: SourceChannel,
        criterion: SourceTypeCriteria
    ): Boolean {
        return when (criterion.type) {
            NotificationSourceType.ANDROID_SYSTEM -> {
                sourceChannel == SourceChannel.MOBILE_NOTIFICATION ||
                sourceChannel == SourceChannel.MOBILE_VOICE ||
                sourceChannel == SourceChannel.BROWSER
            }
            NotificationSourceType.CLI_API -> {
                sourceChannel == SourceChannel.API
            }
            NotificationSourceType.DAYLINK_INTERNAL -> {
                sourceChannel == SourceChannel.INTERNAL
            }
        }
    }

    /**
     * Build human-readable reason for filter match.
     */
    private fun buildReason(
        filter: AdvancedNotificationFilter,
        notification: Notification
    ): String {
        val parts = mutableListOf<String>()

        parts.add("Filter '${filter.name}' (Priority ${filter.priority})")

        filter.criteria.textPattern?.let {
            val truncatedPattern = if (it.pattern.length > 30) "${it.pattern.take(30)}..." else it.pattern
            parts.add("matched text pattern: $truncatedPattern")
        }

        filter.criteria.sourceApp?.let {
            parts.add("from app: ${it.friendlyName ?: it.packageName}")
        }

        filter.criteria.sourceType?.let {
            parts.add("source type: ${it.type.getDisplayName()}")
        }

        filter.criteria.daysOfWeek?.let {
            parts.add("on: ${it.days.joinToString { d -> d.name.take(3) }}")
        }

        filter.criteria.dateRange?.let {
            parts.add("within date range")
        }

        return parts.joinToString(", ")
    }
}
