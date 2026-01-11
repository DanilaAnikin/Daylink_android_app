package com.daylink.app.network.models

import kotlinx.serialization.SerialName
import kotlinx.serialization.Contextual
import kotlinx.serialization.Serializable

/**
 * Network models for Issues Module API
 *
 * Based on contracts/issues-api.yaml schemas
 */

// ============================================================================
// Issue Models
// ============================================================================

@Serializable
data class IssueResponse(
    @SerialName("id") val id: String,
    @SerialName("workspace_id") val workspaceId: String,
    @SerialName("type") val type: String, // "issue"
    @SerialName("properties") val properties: IssueProperties,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String
) {
    @Serializable
    data class IssueProperties(
        @SerialName("title") val title: String,
        @SerialName("description") val description: String,
        @SerialName("status") val status: String,
        @SerialName("severity") val severity: String,
        @SerialName("impact") val impact: String? = null,
        @SerialName("reporter_id") val reporterId: Int,
        @SerialName("assignee_id") val assigneeId: Int? = null,
        @SerialName("queue") val queue: String,
        @SerialName("related_project_id") val relatedProjectId: String? = null,
        @SerialName("related_task_ids") val relatedTaskIds: List<String> = emptyList(),
        @SerialName("resolution") val resolution: String? = null,
        @SerialName("tags") val tags: List<String> = emptyList()
    )
}

@Serializable
data class CreateIssueRequest(
    @SerialName("workspace_id") val workspaceId: String,
    @SerialName("title") val title: String,
    @SerialName("description") val description: String,
    @SerialName("severity") val severity: String = "medium",
    @SerialName("queue") val queue: String = "support",
    @SerialName("related_project_id") val relatedProjectId: String? = null,
    @SerialName("tags") val tags: List<String> = emptyList()
)

@Serializable
data class UpdateIssueRequest(
    @SerialName("title") val title: String? = null,
    @SerialName("description") val description: String? = null,
    @SerialName("status") val status: String? = null,
    @SerialName("severity") val severity: String? = null,
    @SerialName("impact") val impact: String? = null,
    @SerialName("assignee_id") val assigneeId: Int? = null,
    @SerialName("queue") val queue: String? = null,
    @SerialName("related_project_id") val relatedProjectId: String? = null,
    @SerialName("related_task_ids") val relatedTaskIds: List<String>? = null,
    @SerialName("resolution") val resolution: String? = null,
    @SerialName("tags") val tags: List<String>? = null
)

@Serializable
data class TriageIssueRequest(
    @SerialName("severity") val severity: String,
    @SerialName("impact") val impact: String? = null,
    @SerialName("queue") val queue: String
)

@Serializable
data class AssignIssueRequest(
    @SerialName("assignee_id") val assigneeId: Int
)

@Serializable
data class ConvertToTaskRequest(
    @SerialName("project_id") val projectId: String,
    @SerialName("assignee_id") val assigneeId: Int? = null
)

@Serializable
data class IssueListResponse(
    @SerialName("items") val items: List<IssueResponse>,
    @SerialName("next_cursor") val nextCursor: String? = null,
    @SerialName("has_more") val hasMore: Boolean = false,
    @SerialName("total_count") val totalCount: Int = 0
)

// ============================================================================
// Comment Models
// ============================================================================

@Serializable
data class CommentResponse(
    @SerialName("id") val id: String,
    @SerialName("issue_id") val issueId: String,
    @SerialName("user_id") val userId: Int,
    @SerialName("content") val content: String,
    @SerialName("created_at") val createdAt: String
)

@Serializable
data class AddCommentRequest(
    @SerialName("content") val content: String
)

@Serializable
data class CommentListResponse(
    @SerialName("items") val items: List<CommentResponse>,
    @SerialName("total") val total: Int = 0
)

// ============================================================================
// Queue Models
// ============================================================================

@Serializable
data class QueueResponse(
    @SerialName("key") val key: String,
    @SerialName("name") val name: String,
    @SerialName("count") val count: Int
)

@Serializable
data class QueuesResponse(
    @SerialName("queues") val queues: List<QueueResponse>
)

// ============================================================================
// Bulk Operations
// ============================================================================

@Serializable
data class BulkIssueUpdateRequest(
    @SerialName("ids") val ids: List<String>,
    @SerialName("updates") val updates: kotlinx.serialization.json.JsonObject
)

@Serializable
data class BulkUpdateResult(
    @SerialName("updated") val updated: Int,
    @SerialName("failed") val failed: Int,
    @SerialName("errors") val errors: List<BulkUpdateError> = emptyList()
)

@Serializable
data class BulkUpdateError(
    @SerialName("id") val id: String,
    @SerialName("error") val error: String
)
