package com.daylink.app.data.remote.api

import com.daylink.app.data.remote.models.*
import retrofit2.Response
import retrofit2.http.*

/**
 * Retrofit API interface for Issues module
 *
 * All endpoints require JWT authentication (handled by AuthInterceptor)
 */
interface IssuesApi {

    /**
     * Get all issues in a workspace with pagination and filtering
     *
     * @param workspaceId UUID of the workspace
     * @param limit Number of issues per page (default: 50)
     * @param cursor Pagination cursor (null for first page)
     * @param status Optional status filter (NEW, TRIAGED, ASSIGNED, IN_PROGRESS, RESOLVED, CLOSED)
     * @param queue Optional queue filter (BUGS, SUPPORT_REQUESTS, CHANGE_REQUESTS)
     * @param severity Optional severity filter (CRITICAL, HIGH, MEDIUM, LOW)
     * @param assigneeId Optional assignee filter (user UUID)
     * @return Paginated list of issues
     */
    @GET("api/modules/issues")
    suspend fun getIssues(
        @Query("workspace_id") workspaceId: String,
        @Query("limit") limit: Int = 50,
        @Query("cursor") cursor: String? = null,
        @Query("status") status: String? = null,
        @Query("queue") queue: String? = null,
        @Query("severity") severity: String? = null,
        @Query("assignee_id") assigneeId: String? = null
    ): Response<IssuesResponse>

    /**
     * Get a single issue by ID
     *
     * @param issueId UUID of the issue
     * @return Issue details with comments
     */
    @GET("api/modules/issues/{id}")
    suspend fun getIssue(
        @Path("id") issueId: String
    ): Response<IssueResponse>

    /**
     * Create a new issue
     *
     * @param request Issue creation request body
     * @return Created issue
     */
    @POST("api/modules/issues")
    suspend fun createIssue(
        @Body request: CreateIssueRequest
    ): Response<IssueResponse>

    /**
     * Update an existing issue
     *
     * @param issueId UUID of the issue
     * @param request Issue update request body
     * @return Updated issue
     */
    @PUT("api/modules/issues/{id}")
    suspend fun updateIssue(
        @Path("id") issueId: String,
        @Body request: UpdateIssueRequest
    ): Response<IssueResponse>

    /**
     * Update issue status only (triage workflow)
     *
     * @param issueId UUID of the issue
     * @param request Status update request
     * @return Updated issue
     */
    @POST("api/modules/issues/{id}/status")
    suspend fun updateIssueStatus(
        @Path("id") issueId: String,
        @Body request: UpdateIssueStatusRequest
    ): Response<IssueResponse>

    /**
     * Assign issue to a user
     *
     * @param issueId UUID of the issue
     * @param request Assignment request with user ID
     * @return Updated issue
     */
    @POST("api/modules/issues/{id}/assign")
    suspend fun assignIssue(
        @Path("id") issueId: String,
        @Body request: AssignIssueRequest
    ): Response<IssueResponse>

    /**
     * Convert issue to task in a project
     *
     * @param issueId UUID of the issue
     * @param request Conversion request with target project ID
     * @return Created task
     */
    @POST("api/modules/issues/{id}/convert-to-task")
    suspend fun convertIssueToTask(
        @Path("id") issueId: String,
        @Body request: ConvertIssueRequest
    ): Response<TaskResponse>

    /**
     * Delete an issue
     *
     * @param issueId UUID of the issue
     * @return Empty response (204 No Content)
     */
    @DELETE("api/modules/issues/{id}")
    suspend fun deleteIssue(
        @Path("id") issueId: String
    ): Response<Unit>

    /**
     * Add comment to an issue
     *
     * @param issueId UUID of the issue
     * @param request Comment creation request
     * @return Created comment
     */
    @POST("api/modules/issues/{id}/comments")
    suspend fun addComment(
        @Path("id") issueId: String,
        @Body request: CreateCommentRequest
    ): Response<CommentResponse>

    /**
     * Get comments for an issue
     *
     * @param issueId UUID of the issue
     * @param limit Number of comments per page (default: 50)
     * @param cursor Pagination cursor
     * @return Paginated list of comments
     */
    @GET("api/modules/issues/{id}/comments")
    suspend fun getComments(
        @Path("id") issueId: String,
        @Query("limit") limit: Int = 50,
        @Query("cursor") cursor: String? = null
    ): Response<CommentsResponse>

    /**
     * Upload attachment to an issue
     *
     * @param issueId UUID of the issue
     * @param file Multipart file (image)
     * @return Attachment URL
     */
    @Multipart
    @POST("api/modules/issues/{id}/attachments")
    suspend fun uploadAttachment(
        @Path("id") issueId: String,
        @Part file: okhttp3.MultipartBody.Part
    ): Response<AttachmentResponse>
}
