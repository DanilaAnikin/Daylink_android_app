/**
 * Status values for issue triage workflow.
 *
 * Tracks the current state of an issue (bug, support request, or change request)
 * through the triage and resolution process. Supports formal triage workflow
 * with severity assignment before work begins.
 *
 * ## Status Values
 * - **NEW**: Issue just created, awaiting triage (default for new issues)
 * - **TRIAGED**: Issue has been reviewed, severity/priority assigned
 * - **ASSIGNED**: Issue has been assigned to a team member
 * - **IN_PROGRESS**: Work on the issue has started
 * - **RESOLVED**: Issue has been fixed or addressed
 * - **CLOSED**: Issue resolution verified and accepted
 *
 * ## Triage Workflow Transitions
 * ```
 * NEW → (assign severity/priority) → TRIAGED
 *   ↓
 * TRIAGED → (assign to user) → ASSIGNED
 *   ↓
 * ASSIGNED → (start work) → IN_PROGRESS
 *   ↓
 * IN_PROGRESS → (fix complete) → RESOLVED
 *   ↓
 * RESOLVED → (verify fix) → CLOSED
 * ```
 *
 * ## Usage Example
 * ```kotlin
 * // Create new issue (starts as NEW)
 * val issue = IssueEntity(
 *     id = "issue-123",
 *     title = "App crashes on login",
 *     status = IssueStatus.NEW,
 *     severity = Severity.HIGH,
 *     queue = IssueQueue.BUGS,
 *     // ... other fields
 * )
 *
 * // Triage issue by assigning severity and moving to TRIAGED
 * issueDao.updateStatus(
 *     issueId = issue.id,
 *     status = IssueStatus.TRIAGED.name,
 *     updatedAt = System.currentTimeMillis()
 * )
 *
 * // Assign to team member
 * issueDao.assignToUser(
 *     issueId = issue.id,
 *     assigneeId = "user-456",
 *     updatedAt = System.currentTimeMillis()
 * )
 * // Status automatically transitions to ASSIGNED
 * ```
 *
 * ## Filtering and Views
 * - **Triage Queue**: Shows NEW issues sorted by severity
 * - **My Issues**: Shows ASSIGNED and IN_PROGRESS issues for current user
 * - **Recently Resolved**: Shows RESOLVED and CLOSED issues from last 7 days
 *
 * ## Storage
 * Stored in Room database as String (enum name) via TypeConverter.
 * See [Converters.fromIssueStatus] and [Converters.toIssueStatus].
 *
 * @see IssueEntity
 * @see IssueDao.updateStatus
 * @see IssueDao.assignToUser
 * @see Severity
 */
package com.daylink.app.data.local.enums

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class IssueStatus {
    /** Issue just created, awaiting triage */
    @SerialName("new")
    NEW,

    /** Issue has been reviewed, severity/priority assigned */
    @SerialName("triaged")
    TRIAGED,

    /** Issue has been assigned to a team member */
    @SerialName("assigned")
    ASSIGNED,

    /** Work on the issue has started */
    @SerialName("in_progress")
    IN_PROGRESS,

    /** Issue has been fixed or addressed */
    @SerialName("resolved")
    RESOLVED,

    /** Issue resolution verified and accepted */
    @SerialName("closed")
    CLOSED
}
