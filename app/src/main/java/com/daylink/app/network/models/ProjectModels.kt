package com.daylink.app.network.models

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Network models for Projects Module API (T067)
 *
 * Based on contracts/projects-api.yaml schemas
 */

// ============================================================================
// Project Models
// ============================================================================

@Serializable
data class ProjectResponse(
    @SerialName("id") val id: String,
    @SerialName("workspace_id") val workspaceId: String,
    @SerialName("type") val type: String, // "project"
    @SerialName("properties") val properties: ProjectProperties,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String
) {
    @Serializable
    data class ProjectProperties(
        @SerialName("title") val title: String,
        @SerialName("description") val description: String,
        @SerialName("status") val status: String,
        @SerialName("start_date") val startDate: String,
        @SerialName("end_date") val endDate: String,
        @SerialName("owner_id") val ownerId: Int,
        @SerialName("team_members") val teamMembers: List<Int>,
        @SerialName("progress") val progress: Float,
        @SerialName("priority") val priority: String,
        @SerialName("tags") val tags: List<String>
    )
}

@Serializable
data class CreateProjectRequest(
    @SerialName("workspace_id") val workspaceId: String,
    @SerialName("title") val title: String,
    @SerialName("description") val description: String,
    @SerialName("status") val status: String = "active",
    @SerialName("start_date") val startDate: String,
    @SerialName("end_date") val endDate: String,
    @SerialName("owner_id") val ownerId: Int,
    @SerialName("team_members") val teamMembers: List<Int> = emptyList(),
    @SerialName("priority") val priority: String,
    @SerialName("tags") val tags: List<String> = emptyList()
)

@Serializable
data class UpdateProjectRequest(
    @SerialName("title") val title: String? = null,
    @SerialName("description") val description: String? = null,
    @SerialName("status") val status: String? = null,
    @SerialName("start_date") val startDate: String? = null,
    @SerialName("end_date") val endDate: String? = null,
    @SerialName("owner_id") val ownerId: Int? = null,
    @SerialName("team_members") val teamMembers: List<Int>? = null,
    @SerialName("priority") val priority: String? = null,
    @SerialName("tags") val tags: List<String>? = null
)

// ============================================================================
// Task Models
// ============================================================================

@Serializable
data class TaskResponse(
    @SerialName("id") val id: String,
    @SerialName("project_id") val projectId: String,
    @SerialName("type") val type: String, // "task"
    @SerialName("properties") val properties: TaskProperties,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String
) {
    @Serializable
    data class TaskProperties(
        @SerialName("title") val title: String,
        @SerialName("description") val description: String,
        @SerialName("status") val status: String,
        @SerialName("assignee_id") val assigneeId: Int,
        @SerialName("due_date") val dueDate: String?,
        @SerialName("priority") val priority: String,
        @SerialName("estimated_hours") val estimatedHours: Double,
        @SerialName("actual_hours") val actualHours: Double,
        @SerialName("dependencies") val dependencies: List<String>,
        @SerialName("tags") val tags: List<String>
    )
}

@Serializable
data class CreateTaskRequest(
    @SerialName("title") val title: String,
    @SerialName("description") val description: String,
    @SerialName("status") val status: String = "to_do",
    @SerialName("assignee_id") val assigneeId: Int,
    @SerialName("due_date") val dueDate: String?,
    @SerialName("priority") val priority: String,
    @SerialName("estimated_hours") val estimatedHours: Double = 0.0,
    @SerialName("dependencies") val dependencies: List<String> = emptyList(),
    @SerialName("tags") val tags: List<String> = emptyList()
)

@Serializable
data class UpdateTaskRequest(
    @SerialName("title") val title: String? = null,
    @SerialName("description") val description: String? = null,
    @SerialName("status") val status: String? = null,
    @SerialName("assignee_id") val assigneeId: Int? = null,
    @SerialName("due_date") val dueDate: String? = null,
    @SerialName("priority") val priority: String? = null,
    @SerialName("estimated_hours") val estimatedHours: Double? = null,
    @SerialName("actual_hours") val actualHours: Double? = null,
    @SerialName("dependencies") val dependencies: List<String>? = null,
    @SerialName("tags") val tags: List<String>? = null
)
