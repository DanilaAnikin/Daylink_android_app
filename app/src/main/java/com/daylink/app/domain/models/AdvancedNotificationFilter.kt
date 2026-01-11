package com.daylink.app.domain.models

import com.daylink.app.data.local.entities.AdvancedNotificationFilterEntity
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Domain model for advanced notification filter.
 */
data class AdvancedNotificationFilter(
    val id: String,
    val workspaceId: String,
    val userId: String,
    val name: String,
    val description: String?,
    val action: FilterAction,
    val priority: Int,
    val isEnabled: Boolean,
    val criteria: FilterCriteria,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long?
) {
    fun toEntity(): AdvancedNotificationFilterEntity {
        return AdvancedNotificationFilterEntity(
            id = id,
            workspaceId = workspaceId,
            userId = userId,
            name = name,
            description = description,
            action = action.toDbString(),
            priority = priority,
            isEnabled = isEnabled,
            textPattern = criteria.textPattern?.pattern,
            textPatternType = criteria.textPattern?.type?.toDbString(),
            sourceAppPackage = criteria.sourceApp?.packageName,
            sourceAppName = criteria.sourceApp?.friendlyName,
            dateRangeStart = criteria.dateRange?.start,
            dateRangeEnd = criteria.dateRange?.end,
            daysOfWeek = criteria.daysOfWeek?.let {
                Json.encodeToString(it.days.map { day -> day.toDbString() })
            },
            sourceType = criteria.sourceType?.type?.toDbString(),
            createdAt = createdAt,
            updatedAt = updatedAt,
            deletedAt = deletedAt
        )
    }

    companion object {
        fun fromEntity(entity: AdvancedNotificationFilterEntity): AdvancedNotificationFilter {
            val daysOfWeek = entity.daysOfWeek?.let { json ->
                try {
                    val days = Json.decodeFromString<List<String>>(json)
                    DaysOfWeekCriteria(days.map { DayOfWeekFilter.fromDbString(it) }.toSet())
                } catch (e: Exception) {
                    null
                }
            }

            return AdvancedNotificationFilter(
                id = entity.id,
                workspaceId = entity.workspaceId,
                userId = entity.userId,
                name = entity.name,
                description = entity.description,
                action = FilterAction.fromDbString(entity.action),
                priority = entity.priority,
                isEnabled = entity.isEnabled,
                criteria = FilterCriteria(
                    textPattern = if (entity.textPattern != null && entity.textPatternType != null) {
                        TextPatternCriteria(
                            pattern = entity.textPattern,
                            type = TextPatternType.fromDbString(entity.textPatternType)
                        )
                    } else null,
                    sourceApp = if (entity.sourceAppPackage != null) {
                        SourceAppCriteria(
                            packageName = entity.sourceAppPackage,
                            friendlyName = entity.sourceAppName
                        )
                    } else null,
                    dateRange = if (entity.dateRangeStart != null && entity.dateRangeEnd != null) {
                        DateRangeCriteria(
                            start = entity.dateRangeStart,
                            end = entity.dateRangeEnd
                        )
                    } else null,
                    daysOfWeek = daysOfWeek,
                    sourceType = entity.sourceType?.let {
                        SourceTypeCriteria(NotificationSourceType.fromDbString(it))
                    }
                ),
                createdAt = entity.createdAt,
                updatedAt = entity.updatedAt,
                deletedAt = entity.deletedAt
            )
        }
    }
}

/**
 * Filter criteria container - all non-null criteria must match (AND logic).
 */
data class FilterCriteria(
    val textPattern: TextPatternCriteria?,
    val sourceApp: SourceAppCriteria?,
    val dateRange: DateRangeCriteria?,
    val daysOfWeek: DaysOfWeekCriteria?,
    val sourceType: SourceTypeCriteria?
) {
    fun hasAnyCriteria(): Boolean {
        return textPattern != null ||
               sourceApp != null ||
               dateRange != null ||
               daysOfWeek != null ||
               sourceType != null
    }
}

data class TextPatternCriteria(
    val pattern: String,
    val type: TextPatternType
)

data class SourceAppCriteria(
    val packageName: String,
    val friendlyName: String?
)

data class DateRangeCriteria(
    val start: Long,
    val end: Long
) {
    init {
        require(end >= start) { "Date range end must be >= start" }
    }
}

data class DaysOfWeekCriteria(
    val days: Set<DayOfWeekFilter>
) {
    init {
        require(days.isNotEmpty()) { "At least one day of week required" }
    }
}

data class SourceTypeCriteria(
    val type: NotificationSourceType
)

/**
 * Result of filter evaluation.
 */
data class FilterEvaluationResult(
    val action: FilterAction,
    val matchedFilter: AdvancedNotificationFilter?,
    val reason: String
)
