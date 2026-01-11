/**
 * Priority levels for tasks, projects, and issues.
 *
 * Used to indicate the relative importance and urgency of work items across
 * the application. Priority affects sorting, filtering, and visual presentation.
 *
 * ## Priority Levels
 * - **CRITICAL**: Immediate attention required, highest priority
 * - **HIGH**: Important work that should be completed soon
 * - **MEDIUM**: Normal priority work (default for most items)
 * - **LOW**: Nice-to-have items that can be deferred
 *
 * ## Usage Example
 * ```kotlin
 * val task = TaskEntity(
 *     id = "task-123",
 *     title = "Fix production bug",
 *     priority = Priority.CRITICAL,
 *     // ... other fields
 * )
 * ```
 *
 * ## Storage
 * Stored in Room database as String (enum name) via TypeConverter.
 * See [Converters.fromPriority] and [Converters.toPriority].
 *
 * @see TaskEntity
 * @see ProjectEntity
 * @see IssueEntity
 */
package com.daylink.app.data.local.enums

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class Priority {
    /** Immediate attention required, highest priority */
    @SerialName("critical")
    CRITICAL,

    /** Important work that should be completed soon */
    @SerialName("high")
    HIGH,

    /** Normal priority work (default for most items) */
    @SerialName("medium")
    MEDIUM,

    /** Nice-to-have items that can be deferred */
    @SerialName("low")
    LOW
}
