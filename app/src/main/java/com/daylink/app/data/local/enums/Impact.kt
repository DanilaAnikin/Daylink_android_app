/**
 * Business impact levels for issues in the triage system.
 *
 * Indicates the business and user impact of an issue, complementing technical
 * [Severity]. Used for prioritization decisions and resource allocation.
 *
 * ## Impact Levels
 * - **HIGH**: Affects many users, revenue impact, brand damage risk
 * - **MEDIUM**: Affects some users, moderate business impact
 * - **LOW**: Affects few users, minimal business impact
 *
 * ## Impact vs Severity
 * - **Impact** (this enum): Business and user scope
 * - **Severity** (separate enum): Technical urgency
 * - Both factors combined determine overall issue priority
 *
 * ## Priority Matrix Example
 * ```
 * Severity/Impact | HIGH Impact | MEDIUM Impact | LOW Impact
 * ----------------|-------------|---------------|------------
 * CRITICAL        | P0 (Drop)   | P0 (Drop)     | P1 (Urgent)
 * HIGH            | P1 (Urgent) | P2 (High)     | P3 (Medium)
 * MEDIUM          | P2 (High)   | P3 (Medium)   | P4 (Low)
 * LOW             | P3 (Medium) | P4 (Low)      | P5 (Backlog)
 * ```
 *
 * ## Usage Example
 * ```kotlin
 * // High severity bug affecting all enterprise customers
 * val issue = IssueEntity(
 *     id = "issue-123",
 *     title = "Login broken for enterprise SSO",
 *     severity = Severity.CRITICAL,  // Technical severity
 *     impact = Impact.HIGH,          // Many users affected
 *     queue = IssueQueue.BUGS,
 *     // ... other fields
 * )
 * // Results in P0 priority: drop everything and fix now
 *
 * // Low severity cosmetic issue in rarely-used admin panel
 * val minorIssue = IssueEntity(
 *     id = "issue-456",
 *     title = "Button alignment off in admin settings",
 *     severity = Severity.LOW,     // Technical severity
 *     impact = Impact.LOW,         // Few users affected
 *     queue = IssueQueue.BUGS,
 *     // ... other fields
 * )
 * // Results in P5 priority: add to backlog
 * ```
 *
 * ## Triage Guidelines
 * - **HIGH**: Production issues, security vulnerabilities, data integrity problems
 * - **MEDIUM**: Feature degradation, performance issues, UX problems
 * - **LOW**: Edge cases, cosmetic issues, non-critical enhancement requests
 *
 * ## Storage
 * Stored in Room database as String (enum name) via TypeConverter.
 * See [Converters.fromImpact] and [Converters.toImpact].
 *
 * @see IssueEntity
 * @see Severity
 * @see IssueStatus
 */
package com.daylink.app.data.local.enums

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class Impact {
    /** Affects many users, revenue impact, brand damage risk */
    @SerialName("high")
    HIGH,

    /** Affects some users, moderate business impact */
    @SerialName("medium")
    MEDIUM,

    /** Affects few users, minimal business impact */
    @SerialName("low")
    LOW
}
