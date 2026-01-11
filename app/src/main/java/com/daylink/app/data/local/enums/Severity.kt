/**
 * Severity levels for issues in the triage system.
 *
 * Indicates the technical impact and urgency of an issue (bug, support request,
 * or change request). Used for prioritization, routing, and SLA management.
 *
 * ## Severity Levels
 * - **CRITICAL**: System down, data loss, security breach - immediate action required
 * - **HIGH**: Major functionality broken, significant user impact - urgent fix needed
 * - **MEDIUM**: Important feature degraded, moderate user impact - fix soon
 * - **LOW**: Minor issue, cosmetic problem, workaround available
 *
 * ## Severity vs Priority
 * - **Severity** (this enum): Technical impact and urgency
 * - **Priority** (separate enum): Business importance
 * - Example: A typo in CEO email might have LOW severity but HIGH priority
 *
 * ## Usage Example
 * ```kotlin
 * val issue = IssueEntity(
 *     id = "issue-123",
 *     title = "Production API returns 500 errors",
 *     severity = Severity.CRITICAL,
 *     impact = Impact.HIGH,
 *     queue = IssueQueue.BUGS,
 *     // ... other fields
 * )
 * ```
 *
 * ## Triage Process
 * Issues start with a default severity (usually MEDIUM) and are adjusted during
 * triage based on impact analysis. CRITICAL severity issues trigger immediate
 * notifications and escalation.
 *
 * ## Storage
 * Stored in Room database as String (enum name) via TypeConverter.
 * See [Converters.fromSeverity] and [Converters.toSeverity].
 *
 * @see IssueEntity
 * @see Impact
 * @see IssueStatus
 */
package com.daylink.app.data.local.enums

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class Severity {
    /** System down, data loss, security breach - immediate action required */
    @SerialName("critical")
    CRITICAL,

    /** Major functionality broken, significant user impact - urgent fix needed */
    @SerialName("high")
    HIGH,

    /** Important feature degraded, moderate user impact - fix soon */
    @SerialName("medium")
    MEDIUM,

    /** Minor issue, cosmetic problem, workaround available */
    @SerialName("low")
    LOW
}
