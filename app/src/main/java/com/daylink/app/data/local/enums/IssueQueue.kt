/**
 * Issue queue categories for classification and routing.
 *
 * Groups issues into distinct queues for specialized handling and team assignment.
 * Each queue may have different workflows, SLAs, and responsible teams.
 *
 * ## Queue Types
 * - **BUGS**: Software defects, errors, crashes, incorrect behavior
 * - **SUPPORT_REQUESTS**: User questions, how-to requests, configuration help
 * - **CHANGE_REQUESTS**: Feature requests, enhancements, improvements
 *
 * ## Queue Characteristics
 *
 * ### BUGS Queue
 * - **Handling**: Engineering team, code fixes required
 * - **Priority**: Based on severity + impact
 * - **SLA**: CRITICAL bugs <2h, HIGH bugs <1 day, others <1 week
 * - **Workflow**: NEW → TRIAGED → ASSIGNED → IN_PROGRESS → RESOLVED → CLOSED
 *
 * ### SUPPORT_REQUESTS Queue
 * - **Handling**: Support team, no code changes typically needed
 * - **Priority**: Based on customer tier + urgency
 * - **SLA**: Enterprise <4h, Standard <24h, Free <48h
 * - **Workflow**: NEW → ASSIGNED → IN_PROGRESS → RESOLVED → CLOSED
 *
 * ### CHANGE_REQUESTS Queue
 * - **Handling**: Product team reviews, prioritizes for roadmap
 * - **Priority**: Based on business value + user demand
 * - **SLA**: No strict SLA, reviewed in quarterly planning
 * - **Workflow**: NEW → TRIAGED → (convert to task or close)
 *
 * ## Usage Example
 * ```kotlin
 * // Bug report
 * val bug = IssueEntity(
 *     id = "issue-123",
 *     title = "App crashes when uploading large files",
 *     queue = IssueQueue.BUGS,
 *     severity = Severity.HIGH,
 *     impact = Impact.MEDIUM,
 *     // ... other fields
 * )
 *
 * // Support request
 * val supportRequest = IssueEntity(
 *     id = "issue-456",
 *     title = "How do I export data to CSV?",
 *     queue = IssueQueue.SUPPORT_REQUESTS,
 *     severity = Severity.LOW,
 *     impact = Impact.LOW,
 *     // ... other fields
 * )
 *
 * // Feature request
 * val changeRequest = IssueEntity(
 *     id = "issue-789",
 *     title = "Add dark mode support",
 *     queue = IssueQueue.CHANGE_REQUESTS,
 *     severity = Severity.MEDIUM,
 *     impact = Impact.MEDIUM,
 *     // ... other fields
 * )
 * ```
 *
 * ## Routing and Filtering
 * Issues can be filtered by queue in the UI:
 * - **Bugs View**: Shows only BUGS queue items
 * - **Support View**: Shows only SUPPORT_REQUESTS queue items
 * - **Roadmap View**: Shows CHANGE_REQUESTS for planning
 *
 * ## Storage
 * Stored in Room database as String (enum name) via TypeConverter.
 * See [Converters.fromIssueQueue] and [Converters.toIssueQueue].
 *
 * @see IssueEntity
 * @see IssueStatus
 * @see Severity
 */
package com.daylink.app.data.local.enums

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class IssueQueue {
    /** Software defects, errors, crashes, incorrect behavior */
    @SerialName("bugs")
    BUGS,

    /** User questions, how-to requests, configuration help */
    @SerialName("support")
    SUPPORT_REQUESTS,

    /** Feature requests, enhancements, improvements */
    @SerialName("change_requests")
    CHANGE_REQUESTS
}
