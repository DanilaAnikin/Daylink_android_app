package com.daylink.app.data.remote.api

import com.daylink.app.data.remote.models.*
import retrofit2.Response
import retrofit2.http.*

/**
 * Retrofit API interface for Projects module
 *
 * All endpoints require JWT authentication (handled by AuthInterceptor)
 * Base URL configured in RetrofitClient
 */
interface ProjectsApi {

    /**
     * Get all projects in a workspace with pagination
     *
     * @param workspaceId UUID of the workspace
     * @param limit Number of projects per page (default: 50, max: 100)
     * @param cursor Pagination cursor (null for first page)
     * @param status Optional status filter (ACTIVE, ON_HOLD, COMPLETED, ARCHIVED)
     * @param priority Optional priority filter (HIGH, MEDIUM, LOW)
     * @return Paginated list of projects
     */
    @GET("api/modules/projects")
    suspend fun getProjects(
        @Query("workspace_id") workspaceId: String,
        @Query("limit") limit: Int = 50,
        @Query("cursor") cursor: String? = null,
        @Query("status") status: String? = null,
        @Query("priority") priority: String? = null
    ): Response<ProjectsResponse>

    /**
     * Get a single project by ID
     *
     * @param projectId UUID of the project
     * @return Project details
     */
    @GET("api/modules/projects/{id}")
    suspend fun getProject(
        @Path("id") projectId: String
    ): Response<ProjectResponse>

    /**
     * Create a new project
     *
     * @param request Project creation request body
     * @return Created project
     */
    @POST("api/modules/projects")
    suspend fun createProject(
        @Body request: CreateProjectRequest
    ): Response<ProjectResponse>

    /**
     * Update an existing project
     *
     * @param projectId UUID of the project
     * @param request Project update request body
     * @return Updated project
     */
    @PUT("api/modules/projects/{id}")
    suspend fun updateProject(
        @Path("id") projectId: String,
        @Body request: UpdateProjectRequest
    ): Response<ProjectResponse>

    /**
     * Delete a project (soft delete)
     *
     * @param projectId UUID of the project
     * @return Empty response (204 No Content)
     */
    @DELETE("api/modules/projects/{id}")
    suspend fun deleteProject(
        @Path("id") projectId: String
    ): Response<Unit>

    /**
     * Archive a project
     *
     * @param projectId UUID of the project
     * @return Updated project with ARCHIVED status
     */
    @POST("api/modules/projects/{id}/archive")
    suspend fun archiveProject(
        @Path("id") projectId: String
    ): Response<ProjectResponse>

    /**
     * Get project statistics (task counts by status)
     *
     * @param projectId UUID of the project
     * @return Project statistics
     */
    @GET("api/modules/projects/{id}/stats")
    suspend fun getProjectStats(
        @Path("id") projectId: String
    ): Response<ProjectStatsResponse>
}
