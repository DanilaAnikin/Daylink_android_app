package com.daylink.app.data.remote.models

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerialName
import com.daylink.app.data.local.entities.IssueEntity
import com.daylink.app.data.local.entities.CommentEntity
import com.daylink.app.data.local.enums.*
import com.daylink.app.domain.models.Issue
import kotlinx.datetime.Instant

/**
 * API models for Issues module
 */

@Serializable
data class CreateIssueRequest(
    val title: String,

    @SerialName("workspace_id")
    val workspaceId: String,  // REQUIRED: workspace ID for data isolation

    val description: String? = null,
    val severity: Severity = Severity.MEDIUM,
    val impact: Impact = Impact.MEDIUM,
    val queue: IssueQueue = IssueQueue.BUGS,

    @SerialName("assignee_id")
    val assigneeId: String? = null  // Optional: assign to user on creation
)

@Serializable
data class UpdateIssueRequest(
    val title: String? = null,
    val description: String? = null,
    val status: IssueStatus? = null,
    val severity: Severity? = null,
    val impact: Impact? = null,
    val queue: IssueQueue? = null,
    @SerialName("assignee_id")
    val assigneeId: String? = null
)

@Serializable
data class UpdateIssueStatusRequest(
    val status: IssueStatus
)

@Serializable
data class AssignIssueRequest(
    @SerialName("assignee_id")
    val assigneeId: String
)

@Serializable
data class ConvertIssueRequest(
    @SerialName("project_id")
    val projectId: String
)

@Serializable
data class IssueResponse(
    val id: String,

    @SerialName("workspace_id")
    val workspaceId: String,

    val title: String,
    val description: String?,
    val status: String,
    val severity: String,
    val impact: String,
    val queue: String,

    @SerialName("assignee_id")
    val assigneeId: String? = null,

    @SerialName("created_by")
    val createdByUserId: String,  // Backend uses "created_by" not "created_by_user_id"

    @SerialName("task_id")
    val taskId: String? = null,  // Backend doesn't always return this field

    @SerialName("created_at")
    val createdAt: String,

    @SerialName("updated_at")
    val updatedAt: String
)

@Serializable
data class IssuesResponse(
    val issues: List<IssueResponse>,
    val cursor: String?,
    val total: Int
)

@Serializable
data class CreateCommentRequest(
    val content: String,  // Markdown text
    val mentions: List<String> = emptyList()  // User IDs
)

@Serializable
data class CommentResponse(
    val id: String,

    @SerialName("issue_id")
    val issueId: String?,

    @SerialName("project_id")
    val projectId: String?,

    @SerialName("user_id")
    val userId: String,

    val content: String,
    val mentions: List<String>,

    @SerialName("created_at")
    val createdAt: String,

    @SerialName("updated_at")
    val updatedAt: String
)

@Serializable
data class CommentsResponse(
    val comments: List<CommentResponse>,
    val cursor: String?,
    val total: Int
)

@Serializable
data class AttachmentResponse(
    val url: String,  // S3 URL
    @SerialName("file_name")
    val fileName: String,
    @SerialName("file_size")
    val fileSize: Long,
    @SerialName("content_type")
    val contentType: String
)

/**
 * Extension functions for API → domain → entity transformations
 */

fun IssueResponse.toDomain(): Issue = Issue(
    id = id,
    workspaceId = workspaceId,
    title = title,
    description = description,
    status = IssueStatus.valueOf(status.uppercase()),  // Backend sends lowercase
    severity = Severity.valueOf(severity.uppercase()),  // Backend sends lowercase
    impact = Impact.valueOf(impact.uppercase()),  // Backend sends lowercase
    queue = IssueQueue.valueOf(queue.uppercase()),  // Backend sends lowercase
    assigneeId = assigneeId,
    createdByUserId = createdByUserId,
    taskId = taskId,
    createdAt = Instant.parse(createdAt),
    updatedAt = Instant.parse(updatedAt)
)

fun IssueResponse.toEntity(): IssueEntity = IssueEntity(
    id = id,
    workspaceId = workspaceId,
    title = title,
    description = description,
    status = IssueStatus.valueOf(status.uppercase()),  // Backend sends lowercase
    severity = Severity.valueOf(severity.uppercase()),  // Backend sends lowercase
    impact = Impact.valueOf(impact.uppercase()),  // Backend sends lowercase
    queue = IssueQueue.valueOf(queue.uppercase()),  // Backend sends lowercase
    assigneeId = assigneeId,
    createdByUserId = createdByUserId,
    taskId = taskId,
    createdAt = Instant.parse(createdAt).toEpochMilliseconds(),
    updatedAt = Instant.parse(updatedAt).toEpochMilliseconds()
)

fun CommentResponse.toEntity(workspaceId: String): CommentEntity = CommentEntity(
    id = id,
    workspaceId = workspaceId,
    issueId = issueId,
    projectId = projectId,
    userId = userId,
    content = content,
    mentions = mentions,
    createdAt = Instant.parse(createdAt).toEpochMilliseconds(),
    updatedAt = Instant.parse(updatedAt).toEpochMilliseconds()
)
