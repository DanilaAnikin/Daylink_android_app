package com.daylink.app.network

import com.daylink.app.network.models.*
import retrofit2.Response
import retrofit2.http.*

/**
 * Retrofit API service interface for workspace endpoints.
 * Defines all workspace-related API calls to the FastAPI backend.
 *
 * All endpoints support organizational workspaces (not group chat conversations).
 * Endpoints use JWT Bearer token authentication via AuthInterceptor.
 *
 * Reference: contracts/workspace-api.md
 * Feature: 018-fix-android-app
 */
interface WorkspaceApiService {

    /**
     * Get all workspaces the authenticated user is a member of.
     * Called on app launch to detect personal workspace (FR-016a).
     *
     * @return List of workspaces with user's role in each
     *
     * Possible responses:
     * - 200 OK: Workspaces retrieved successfully
     * - 401 Unauthorized: Invalid or expired JWT token
     * - 503 Service Unavailable: Backend temporarily unavailable
     *
     * Usage: syncPersonalWorkspace() uses this to find workspace where owner_id == user.id
     */
    @GET("/api/v1/workspaces")
    suspend fun getWorkspaces(): Response<WorkspaceListResponse>

    /**
     * Get details of a specific workspace including members.
     *
     * @param workspaceId Workspace UUID
     * @return Workspace details with member list
     *
     * Possible responses:
     * - 200 OK: Workspace details retrieved
     * - 401 Unauthorized: Invalid JWT token
     * - 403 Forbidden: User not a member of workspace
     * - 404 Not Found: Workspace does not exist
     */
    @GET("/api/v1/workspaces/{workspace_id}")
    suspend fun getWorkspace(
        @Path("workspace_id") workspaceId: String
    ): Response<WorkspaceDetailResponse>

    /**
     * Create new workspace.
     * Creator automatically becomes owner.
     *
     * @param request Workspace creation request with name and optional members
     * @return Created workspace details
     *
     * Possible responses:
     * - 201 Created: Workspace created successfully
     * - 400 Bad Request: Invalid request (name too long, etc.)
     * - 401 Unauthorized: Invalid JWT token
     * - 409 Conflict: Workspace name already exists for user
     * - 503 Service Unavailable: Backend temporarily unavailable
     *
     * Offline handling: Queued to outbox with "Syncing..." badge (FR-043, FR-046)
     */
    @POST("/api/v1/workspaces")
    suspend fun createWorkspace(
        @Body request: CreateOrgWorkspaceRequest
    ): Response<WorkspaceDto>

    /**
     * Update workspace properties (owner only).
     *
     * @param workspaceId Workspace UUID
     * @param request Update request with new name and/or archived status
     * @return Updated workspace details
     *
     * Possible responses:
     * - 200 OK: Workspace updated successfully
     * - 400 Bad Request: Invalid request body
     * - 401 Unauthorized: Invalid JWT token
     * - 403 Forbidden: User is not owner
     * - 404 Not Found: Workspace does not exist
     */
    @PUT("/api/v1/workspaces/{workspace_id}")
    suspend fun updateWorkspace(
        @Path("workspace_id") workspaceId: String,
        @Body request: UpdateWorkspaceRequest
    ): Response<WorkspaceDto>

    /**
     * Delete workspace (owner only, soft delete with 30-day retention).
     *
     * @param workspaceId Workspace UUID
     * @return No content on success
     *
     * Possible responses:
     * - 204 No Content: Workspace deleted successfully
     * - 401 Unauthorized: Invalid JWT token
     * - 403 Forbidden: User is not owner
     * - 404 Not Found: Workspace does not exist
     *
     * Note: Server retains data for 30 days. App removes from local DB immediately.
     */
    @DELETE("/api/v1/workspaces/{workspace_id}")
    suspend fun deleteWorkspace(
        @Path("workspace_id") workspaceId: String
    ): Response<Unit>

    /**
     * Add member to workspace (owner/admin only).
     *
     * @param workspaceId Workspace UUID
     * @param request Add member request with user ID and role
     * @return Added member details
     *
     * Possible responses:
     * - 201 Created: Member added successfully
     * - 400 Bad Request: Invalid role
     * - 401 Unauthorized: Invalid JWT token
     * - 403 Forbidden: User is not owner/admin
     * - 404 Not Found: Workspace or user does not exist
     * - 409 Conflict: User already a member
     */
    @POST("/api/v1/workspaces/{workspace_id}/members")
    suspend fun addMember(
        @Path("workspace_id") workspaceId: String,
        @Body request: AddOrgMemberRequest
    ): Response<AddMemberResponse>

    /**
     * Remove member from workspace (owner/admin only).
     * Cannot remove workspace owner.
     *
     * @param workspaceId Workspace UUID
     * @param userId User UUID to remove
     * @return No content on success
     *
     * Possible responses:
     * - 204 No Content: Member removed successfully
     * - 401 Unauthorized: Invalid JWT token
     * - 403 Forbidden: User is not owner/admin, or attempting to remove owner
     * - 404 Not Found: Workspace or member does not exist
     */
    @DELETE("/api/v1/workspaces/{workspace_id}/members/{user_id}")
    suspend fun removeMember(
        @Path("workspace_id") workspaceId: String,
        @Path("user_id") userId: String
    ): Response<Unit>
}
