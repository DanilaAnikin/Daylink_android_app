package com.daylink.app.domain.models

import com.daylink.app.data.chat.User
import com.daylink.app.data.local.entities.IssueEntity
import com.daylink.app.data.local.enums.IssueStatus
import com.daylink.app.data.local.enums.Severity
import com.daylink.app.data.local.enums.Impact
import com.daylink.app.data.local.enums.IssueQueue
import kotlinx.datetime.Instant

/**
 * Issue domain model - Business logic layer
 *
 * Computed fields (not in entity):
 * - commentCount: Number of comments on issue
 * - attachmentCount: Number of image attachments
 * - assignee: User object (joined query)
 */
data class Issue(
    val id: String,
    val workspaceId: String,
    val title: String,
    val description: String?,
    val status: IssueStatus,
    val severity: Severity,
    val impact: Impact,
    val queue: IssueQueue,
    val assigneeId: String?,
    val createdByUserId: String,
    val taskId: String?,
    val createdAt: Instant,
    val updatedAt: Instant,
    val commentCount: Int = 0,  // Computed field
    val attachmentCount: Int = 0,  // Computed field
    val assignee: User? = null  // Computed field
)

/**
 * Extension functions for mapping between entity and domain model
 */

fun IssueEntity.toDomain(): Issue = Issue(
    id = id,
    workspaceId = workspaceId,
    title = title,
    description = description,
    status = status,
    severity = severity,
    impact = impact,
    queue = queue,
    assigneeId = assigneeId,
    createdByUserId = createdByUserId,
    taskId = taskId,
    createdAt = Instant.fromEpochMilliseconds(createdAt),
    updatedAt = Instant.fromEpochMilliseconds(updatedAt)
)

fun Issue.toEntity(): IssueEntity = IssueEntity(
    id = id,
    workspaceId = workspaceId,
    title = title,
    description = description,
    status = status,
    severity = severity,
    impact = impact,
    queue = queue,
    assigneeId = assigneeId,
    createdByUserId = createdByUserId,
    taskId = taskId,
    createdAt = createdAt.toEpochMilliseconds(),
    updatedAt = updatedAt.toEpochMilliseconds()
)
