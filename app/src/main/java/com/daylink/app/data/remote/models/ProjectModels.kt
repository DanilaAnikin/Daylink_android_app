package com.daylink.app.data.remote.models

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerialName
import com.daylink.app.data.local.enums.Priority
import com.daylink.app.data.local.entities.ProjectEntity
import com.daylink.app.data.local.enums.ProjectStatus
import com.daylink.app.domain.models.Project
import kotlinx.datetime.Instant

/**
 * API models for Projects module
 *
 * Request/response DTOs for network communication matching OpenAPI schema
 */

@Serializable
data class CreateProjectRequest(
    val title: String,

    @SerialName("workspace_id")
    val workspaceId: String,  // REQUIRED: workspace ID for data isolation

    val description: String? = null,

    val status: ProjectStatus = ProjectStatus.ACTIVE,  // Default: ACTIVE

    val priority: Priority = Priority.MEDIUM  // Default: MEDIUM
)

@Serializable
data class UpdateProjectRequest(
    val title: String? = null,
    val description: String? = null,
    val status: ProjectStatus? = null,
    val priority: Priority? = null,
    val progress: Int? = null
)

@Serializable
data class ProjectResponse(
    val id: String,

    @SerialName("workspace_id")
    val workspaceId: String,

    val title: String,

    val description: String?,

    val status: String,

    val priority: String,

    val progress: Double,  // Backend returns float, not int

    @SerialName("created_by")
    val createdByUserId: String,  // Backend uses "created_by" not "created_by_user_id"

    @SerialName("created_at")
    val createdAt: String,  // ISO 8601 timestamp from server

    @SerialName("updated_at")
    val updatedAt: String
)

@Serializable
data class ProjectsResponse(
    val projects: List<ProjectResponse>,
    val cursor: String?,  // Pagination cursor
    val total: Int
)

@Serializable
data class ProjectStatsResponse(
    @SerialName("project_id")
    val projectId: String,

    @SerialName("total_tasks")
    val totalTasks: Int,

    @SerialName("todo_tasks")
    val todoTasks: Int,

    @SerialName("in_progress_tasks")
    val inProgressTasks: Int,

    @SerialName("done_tasks")
    val doneTasks: Int,

    @SerialName("archived_tasks")
    val archivedTasks: Int,

    val progress: Int  // 0-100
)

/**
 * Extension functions for API → domain → entity transformations
 */

fun ProjectResponse.toDomain(): Project = Project(
    id = id,
    workspaceId = workspaceId,
    title = title,
    description = description,
    status = ProjectStatus.valueOf(status.uppercase()),  // Backend sends lowercase
    priority = Priority.valueOf(priority.uppercase()),  // Backend sends lowercase
    progress = progress.toInt(),  // Convert Double to Int
    createdByUserId = createdByUserId,
    createdAt = Instant.parse(createdAt),
    updatedAt = Instant.parse(updatedAt)
)

fun ProjectResponse.toEntity(): ProjectEntity = ProjectEntity(
    id = id,
    workspaceId = workspaceId,
    title = title,
    description = description,
    status = ProjectStatus.valueOf(status.uppercase()),  // Backend sends lowercase
    priority = Priority.valueOf(priority.uppercase()),  // Backend sends lowercase
    progress = progress.toInt(),  // Convert Double to Int
    createdByUserId = createdByUserId,
    createdAt = Instant.parse(createdAt).toEpochMilliseconds(),
    updatedAt = Instant.parse(updatedAt).toEpochMilliseconds()
)
