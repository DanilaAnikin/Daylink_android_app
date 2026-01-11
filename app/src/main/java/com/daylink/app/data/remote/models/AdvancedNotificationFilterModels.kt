package com.daylink.app.data.remote.models

import com.daylink.app.data.local.entities.AdvancedNotificationFilterEntity
import com.daylink.app.domain.models.AdvancedNotificationFilter
import com.daylink.app.domain.models.DayOfWeekFilter
import com.daylink.app.domain.models.FilterAction
import com.daylink.app.domain.models.NotificationSourceType
import com.daylink.app.domain.models.TextPatternType
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerialName
import kotlinx.serialization.json.Json
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer

/**
 * API models for Advanced Notification Filters
 *
 * Request/response DTOs for network communication matching backend OpenAPI schema
 */

// JSON instance for serialization
private val json = Json {
    ignoreUnknownKeys = true
    isLenient = true
    encodeDefaults = true
}

/**
 * Request to create a new advanced notification filter
 */
@Serializable
data class AdvancedFilterCreateRequest(
    @SerialName("name")
    val name: String,

    @SerialName("description")
    val description: String? = null,

    @SerialName("action")
    val action: String,  // "accept" or "deny"

    @SerialName("priority")
    val priority: Int,  // 1-10

    @SerialName("is_enabled")
    val isEnabled: Boolean = true,

    // Criteria fields
    @SerialName("text_pattern")
    val textPattern: String? = null,

    @SerialName("text_pattern_type")
    val textPatternType: String? = null,  // "contains" or "regex"

    @SerialName("source_app_package")
    val sourceAppPackage: String? = null,

    @SerialName("source_app_name")
    val sourceAppName: String? = null,

    @SerialName("date_range_start")
    val dateRangeStart: String? = null,  // ISO 8601 timestamp

    @SerialName("date_range_end")
    val dateRangeEnd: String? = null,  // ISO 8601 timestamp

    @SerialName("days_of_week")
    val daysOfWeek: List<String>? = null,  // ["monday", "friday"]

    @SerialName("source_type")
    val sourceType: String? = null  // "android_system", "cli_api", "daylink_internal"
)

/**
 * Request to update an existing advanced notification filter (partial update)
 */
@Serializable
data class AdvancedFilterUpdateRequest(
    @SerialName("name")
    val name: String? = null,

    @SerialName("description")
    val description: String? = null,

    @SerialName("action")
    val action: String? = null,

    @SerialName("priority")
    val priority: Int? = null,

    @SerialName("is_enabled")
    val isEnabled: Boolean? = null,

    // Criteria fields
    @SerialName("text_pattern")
    val textPattern: String? = null,

    @SerialName("text_pattern_type")
    val textPatternType: String? = null,

    @SerialName("source_app_package")
    val sourceAppPackage: String? = null,

    @SerialName("source_app_name")
    val sourceAppName: String? = null,

    @SerialName("date_range_start")
    val dateRangeStart: String? = null,

    @SerialName("date_range_end")
    val dateRangeEnd: String? = null,

    @SerialName("days_of_week")
    val daysOfWeek: List<String>? = null,

    @SerialName("source_type")
    val sourceType: String? = null
)

/**
 * Response for a single advanced notification filter
 */
@Serializable
data class AdvancedFilterResponse(
    @SerialName("id")
    val id: String,

    @SerialName("workspace_id")
    val workspaceId: String,

    @SerialName("user_id")
    val userId: String,

    @SerialName("name")
    val name: String,

    @SerialName("description")
    val description: String? = null,

    @SerialName("action")
    val action: String,

    @SerialName("priority")
    val priority: Int,

    @SerialName("is_enabled")
    val isEnabled: Boolean,

    // Criteria fields
    @SerialName("text_pattern")
    val textPattern: String? = null,

    @SerialName("text_pattern_type")
    val textPatternType: String? = null,

    @SerialName("source_app_package")
    val sourceAppPackage: String? = null,

    @SerialName("source_app_name")
    val sourceAppName: String? = null,

    @SerialName("date_range_start")
    val dateRangeStart: String? = null,  // ISO 8601 timestamp

    @SerialName("date_range_end")
    val dateRangeEnd: String? = null,  // ISO 8601 timestamp

    @SerialName("days_of_week")
    val daysOfWeek: List<String>? = null,

    @SerialName("source_type")
    val sourceType: String? = null,

    // Metadata
    @SerialName("created_at")
    val createdAt: String,  // ISO 8601 timestamp

    @SerialName("updated_at")
    val updatedAt: String,  // ISO 8601 timestamp

    @SerialName("deleted_at")
    val deletedAt: String? = null  // ISO 8601 timestamp
)

/**
 * Response for paginated list of advanced notification filters
 */
@Serializable
data class AdvancedFilterListResponse(
    @SerialName("filters")
    val filters: List<AdvancedFilterResponse>,

    @SerialName("total")
    val total: Int,

    @SerialName("limit")
    val limit: Int,

    @SerialName("offset")
    val offset: Int
)

/**
 * Response for filter deletion
 */
@Serializable
data class AdvancedFilterDeleteResponse(
    @SerialName("success")
    val success: Boolean,

    @SerialName("deleted_at")
    val deletedAt: String  // ISO 8601 timestamp
)

/**
 * Extension functions for API → domain → entity transformations
 */

/**
 * Convert AdvancedFilterResponse to domain model
 */
fun AdvancedFilterResponse.toDomain(): AdvancedNotificationFilter {
    return AdvancedNotificationFilter(
        id = id,
        workspaceId = workspaceId,
        userId = userId,
        name = name,
        description = description,
        action = FilterAction.fromDbString(action),
        priority = priority,
        isEnabled = isEnabled,
        criteria = com.daylink.app.domain.models.FilterCriteria(
            textPattern = if (textPattern != null && textPatternType != null) {
                com.daylink.app.domain.models.TextPatternCriteria(
                    pattern = textPattern,
                    type = TextPatternType.fromDbString(textPatternType)
                )
            } else null,
            sourceApp = if (sourceAppPackage != null) {
                com.daylink.app.domain.models.SourceAppCriteria(
                    packageName = sourceAppPackage,
                    friendlyName = sourceAppName
                )
            } else null,
            dateRange = if (dateRangeStart != null && dateRangeEnd != null) {
                com.daylink.app.domain.models.DateRangeCriteria(
                    start = parseIso8601ToMillis(dateRangeStart),
                    end = parseIso8601ToMillis(dateRangeEnd)
                )
            } else null,
            daysOfWeek = daysOfWeek?.let { days ->
                com.daylink.app.domain.models.DaysOfWeekCriteria(
                    days.map { DayOfWeekFilter.fromDbString(it) }.toSet()
                )
            },
            sourceType = sourceType?.let {
                com.daylink.app.domain.models.SourceTypeCriteria(
                    NotificationSourceType.fromDbString(it)
                )
            }
        ),
        createdAt = parseIso8601ToMillis(createdAt),
        updatedAt = parseIso8601ToMillis(updatedAt),
        deletedAt = deletedAt?.let { parseIso8601ToMillis(it) }
    )
}

/**
 * Convert AdvancedFilterResponse to entity
 */
fun AdvancedFilterResponse.toEntity(): AdvancedNotificationFilterEntity {
    return AdvancedNotificationFilterEntity(
        id = id,
        workspaceId = workspaceId,
        userId = userId,
        name = name,
        description = description,
        action = action,
        priority = priority,
        isEnabled = isEnabled,
        textPattern = textPattern,
        textPatternType = textPatternType,
        sourceAppPackage = sourceAppPackage,
        sourceAppName = sourceAppName,
        dateRangeStart = dateRangeStart?.let { parseIso8601ToMillis(it) },
        dateRangeEnd = dateRangeEnd?.let { parseIso8601ToMillis(it) },
        daysOfWeek = daysOfWeek?.let { json.encodeToString(ListSerializer(String.serializer()), it) },
        sourceType = sourceType,
        createdAt = parseIso8601ToMillis(createdAt),
        updatedAt = parseIso8601ToMillis(updatedAt),
        deletedAt = deletedAt?.let { parseIso8601ToMillis(it) }
    )
}

/**
 * Convert domain model to create request
 */
fun AdvancedNotificationFilter.toCreateRequest(): AdvancedFilterCreateRequest {
    return AdvancedFilterCreateRequest(
        name = name,
        description = description,
        action = action.toDbString(),
        priority = priority,
        isEnabled = isEnabled,
        textPattern = criteria.textPattern?.pattern,
        textPatternType = criteria.textPattern?.type?.toDbString(),
        sourceAppPackage = criteria.sourceApp?.packageName,
        sourceAppName = criteria.sourceApp?.friendlyName,
        dateRangeStart = criteria.dateRange?.start?.let { formatMillisToIso8601(it) },
        dateRangeEnd = criteria.dateRange?.end?.let { formatMillisToIso8601(it) },
        daysOfWeek = criteria.daysOfWeek?.days?.map { it.toDbString() },
        sourceType = criteria.sourceType?.type?.toDbString()
    )
}

/**
 * Convert domain model to update request (only changed fields)
 */
fun AdvancedNotificationFilter.toUpdateRequest(): AdvancedFilterUpdateRequest {
    return AdvancedFilterUpdateRequest(
        name = name,
        description = description,
        action = action.toDbString(),
        priority = priority,
        isEnabled = isEnabled,
        textPattern = criteria.textPattern?.pattern,
        textPatternType = criteria.textPattern?.type?.toDbString(),
        sourceAppPackage = criteria.sourceApp?.packageName,
        sourceAppName = criteria.sourceApp?.friendlyName,
        dateRangeStart = criteria.dateRange?.start?.let { formatMillisToIso8601(it) },
        dateRangeEnd = criteria.dateRange?.end?.let { formatMillisToIso8601(it) },
        daysOfWeek = criteria.daysOfWeek?.days?.map { it.toDbString() },
        sourceType = criteria.sourceType?.type?.toDbString()
    )
}

/**
 * Parse ISO 8601 timestamp string to Unix timestamp (milliseconds)
 */
private fun parseIso8601ToMillis(iso8601: String): Long {
    return try {
        // Use kotlinx-datetime for proper ISO 8601 parsing
        kotlinx.datetime.Instant.parse(iso8601).toEpochMilliseconds()
    } catch (e: Exception) {
        // Fallback to current time if parsing fails
        System.currentTimeMillis()
    }
}

/**
 * Format Unix timestamp (milliseconds) to ISO 8601 string
 */
private fun formatMillisToIso8601(millis: Long): String {
    return kotlinx.datetime.Instant.fromEpochMilliseconds(millis).toString()
}
