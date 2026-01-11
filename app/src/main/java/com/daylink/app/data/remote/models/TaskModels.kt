package com.daylink.app.data.remote.models

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerialName
import com.daylink.app.data.local.enums.Priority
import com.daylink.app.data.local.entities.TaskEntity
import com.daylink.app.data.local.enums.TaskStatus
import com.daylink.app.domain.models.Task
import kotlinx.datetime.Instant

/**
 * API models for Tasks module
 */

@Serializable
data class CreateTaskRequest(
    @SerialName("project_id")
    val projectId: String,

    @SerialName("parent_task_id")
    val parentTaskId: String? = null,

    val title: String,

    val description: String? = null,

    val priority: Priority = Priority.MEDIUM,

    @SerialName("assignee_id")
    val assigneeId: String? = null,

    @SerialName("due_date")
    val dueDate: String? = null,  // ISO 8601

    @SerialName("estimated_hours")
    val estimatedHours: Float? = null
)

@Serializable
data class UpdateTaskRequest(
    val title: String? = null,
    val description: String? = null,
    val status: TaskStatus? = null,
    val priority: Priority? = null,
    @SerialName("assignee_id")
    val assigneeId: String? = null,
    @SerialName("due_date")
    val dueDate: String? = null,
    @SerialName("estimated_hours")
    val estimatedHours: Float? = null,
    @SerialName("sort_order")
    val sortOrder: Int? = null
)

@Serializable
data class UpdateTaskStatusRequest(
    val status: TaskStatus
)

@Serializable
data class TaskResponse(
    val id: String,

    @SerialName("project_id")
    val projectId: String,

    @SerialName("parent_task_id")
    val parentTaskId: String?,

    val title: String,
    val description: String?,
    val status: String,
    val priority: String,

    @SerialName("assignee_id")
    val assigneeId: String?,

    @SerialName("due_date")
    val dueDate: String?,

    @SerialName("estimated_hours")
    val estimatedHours: Float?,

    @SerialName("sort_order")
    val sortOrder: Int,

    @SerialName("created_at")
    val createdAt: String,

    @SerialName("updated_at")
    val updatedAt: String
)

@Serializable
data class TasksResponse(
    val tasks: List<TaskResponse>,
    val cursor: String?,
    val total: Int
)

@Serializable
data class ReorderTasksRequest(
    @SerialName("task_ids")
    val taskIds: List<String>
)

/**
 * Extension functions for API → domain → entity transformations
 */

fun TaskResponse.toDomain(): Task = Task(
    id = id,
    projectId = projectId,
    parentTaskId = parentTaskId,
    title = title,
    description = description,
    status = TaskStatus.valueOf(status),
    priority = Priority.valueOf(priority),
    assigneeId = assigneeId,
    dueDate = dueDate?.let { Instant.parse(it) },
    estimatedHours = estimatedHours,
    sortOrder = sortOrder,
    createdAt = Instant.parse(createdAt),
    updatedAt = Instant.parse(updatedAt)
)

fun TaskResponse.toEntity(workspaceId: String): TaskEntity = TaskEntity(
    id = id,
    workspaceId = workspaceId,
    projectId = projectId,
    parentTaskId = parentTaskId,
    title = title,
    description = description,
    status = TaskStatus.valueOf(status),
    priority = Priority.valueOf(priority),
    assigneeId = assigneeId,
    dueDate = dueDate?.let { Instant.parse(it).toEpochMilliseconds() },
    estimatedHours = estimatedHours,
    sortOrder = sortOrder,
    createdAt = Instant.parse(createdAt).toEpochMilliseconds(),
    updatedAt = Instant.parse(updatedAt).toEpochMilliseconds()
)
