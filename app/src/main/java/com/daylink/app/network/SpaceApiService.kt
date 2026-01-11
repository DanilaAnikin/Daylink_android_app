package com.daylink.app.network

import com.daylink.app.network.models.SpaceDto
import com.daylink.app.network.models.SelectSpaceResponse
import retrofit2.Response
import retrofit2.http.*

/**
 * Retrofit API service interface for space endpoints.
 * Spaces are organizational units within workspaces.
 */
interface SpaceApiService {

    /**
     * Get all spaces in a workspace.
     * @param workspaceId Workspace UUID
     * @param includeArchived Include archived spaces (default: false)
     */
    @GET("/api/v1/workspaces/{workspace_id}/spaces")
    suspend fun getSpaces(
        @Path("workspace_id") workspaceId: String,
        @Query("include_archived") includeArchived: Boolean = false
    ): Response<List<SpaceDto>>

    /**
     * Get user's selected space for a workspace.
     * Falls back to first space if no selection.
     */
    @GET("/api/v1/workspaces/{workspace_id}/selected-space")
    suspend fun getSelectedSpace(
        @Path("workspace_id") workspaceId: String
    ): Response<SpaceDto>

    /**
     * Select a space (update user's selected_space_id).
     */
    @POST("/api/v1/spaces/{space_id}/select")
    suspend fun selectSpace(
        @Path("space_id") spaceId: String
    ): Response<SelectSpaceResponse>
}
