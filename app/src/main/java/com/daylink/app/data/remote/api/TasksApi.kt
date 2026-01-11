package com.daylink.app.data.remote.api

import com.daylink.app.data.remote.models.*
import retrofit2.Response
import retrofit2.http.*

/**
 * Retrofit API interface for Tasks module
 *
 * All endpoints require JWT authentication (handled by AuthInterceptor)
 */
interface TasksApi {

    /**
     * Get all tasks in a project with pagination
     *
     * @param projectId UUID of the project
     * @param limit Number of tasks per page (default: 50)
     * @param cursor Pagination cursor (null for first page)
     * @param status Optional status filter (TODO, IN_PROGRESS, DONE, ARCHIVED)
     * @param assigneeId Optional assignee filter (user UUID)
     * @return Paginated list of tasks
     */
    @GET("api/v1/projects/{projectId}/tasks")
    suspend fun getTasks(
        @Path("projectId") projectId: String,
        @Query("limit") limit: Int = 50,
        @Query("cursor") cursor: String? = null,
        @Query("status") status: String? = null,
        @Query("assignee_id") assigneeId: String? = null
    ): Response<TasksResponse>

    /**
     * Get a single task by ID
     *
     * @param taskId UUID of the task
     * @return Task details with subtasks
     */
    @GET("api/v1/tasks/{id}")
    suspend fun getTask(
        @Path("id") taskId: String
    ): Response<TaskResponse>

    /**
     * Create a new task in a project
     *
     * @param projectId UUID of the project
     * @param request Task creation request body
     * @return Created task
     */
    @POST("api/v1/projects/{projectId}/tasks")
    suspend fun createTask(
        @Path("projectId") projectId: String,
        @Body request: CreateTaskRequest
    ): Response<TaskResponse>

    /**
     * Update an existing task
     *
     * @param taskId UUID of the task
     * @param request Task update request body
     * @return Updated task
     */
    @PUT("api/v1/tasks/{id}")
    suspend fun updateTask(
        @Path("id") taskId: String,
        @Body request: UpdateTaskRequest
    ): Response<TaskResponse>

    /**
     * Update task status only (lightweight endpoint)
     *
     * @param taskId UUID of the task
     * @param request Status update request
     * @return Updated task
     */
    @POST("api/v1/tasks/{id}/status")
    suspend fun updateTaskStatus(
        @Path("id") taskId: String,
        @Body request: UpdateTaskStatusRequest
    ): Response<TaskResponse>

    /**
     * Delete a task
     *
     * @param taskId UUID of the task
     * @return Empty response (204 No Content)
     */
    @DELETE("api/v1/tasks/{id}")
    suspend fun deleteTask(
        @Path("id") taskId: String
    ): Response<Unit>

    /**
     * Reorder tasks within a project
     *
     * @param projectId UUID of the project
     * @param request List of task IDs in desired order
     * @return Empty response (204 No Content)
     */
    @POST("api/v1/projects/{projectId}/tasks/reorder")
    suspend fun reorderTasks(
        @Path("projectId") projectId: String,
        @Body request: ReorderTasksRequest
    ): Response<Unit>

    /**
     * Get subtasks for a parent task
     *
     * @param taskId UUID of the parent task
     * @return List of subtasks (up to 3 levels deep)
     */
    @GET("api/v1/tasks/{id}/subtasks")
    suspend fun getSubtasks(
        @Path("id") taskId: String
    ): Response<List<TaskResponse>>

    /**
     * Add comment to a task
     *
     * @param taskId UUID of the task
     * @param request Comment creation request
     * @return Created comment
     */
    @POST("api/v1/tasks/{id}/comments")
    suspend fun addComment(
        @Path("id") taskId: String,
        @Body request: CreateCommentRequest
    ): Response<CommentResponse>

    /**
     * Get comments for a task
     *
     * @param taskId UUID of the task
     * @param limit Number of comments per page (default: 50)
     * @param cursor Pagination cursor
     * @return Paginated list of comments
     */
    @GET("api/v1/tasks/{id}/comments")
    suspend fun getComments(
        @Path("id") taskId: String,
        @Query("limit") limit: Int = 50,
        @Query("cursor") cursor: String? = null
    ): Response<CommentsResponse>

    /**
     * Upload attachment to a task
     *
     * @param taskId UUID of the task
     * @param file Multipart file (image)
     * @return Attachment URL
     */
    @Multipart
    @POST("api/v1/tasks/{id}/attachments")
    suspend fun uploadAttachment(
        @Path("id") taskId: String,
        @Part file: okhttp3.MultipartBody.Part
    ): Response<AttachmentResponse>
}
