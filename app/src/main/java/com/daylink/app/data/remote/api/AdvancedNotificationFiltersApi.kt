package com.daylink.app.data.remote.api

import com.daylink.app.data.remote.models.AdvancedFilterCreateRequest
import com.daylink.app.data.remote.models.AdvancedFilterDeleteResponse
import com.daylink.app.data.remote.models.AdvancedFilterListResponse
import com.daylink.app.data.remote.models.AdvancedFilterResponse
import com.daylink.app.data.remote.models.AdvancedFilterUpdateRequest
import retrofit2.Response
import retrofit2.http.*

/**
 * Retrofit API interface for Advanced Notification Filters
 *
 * All endpoints require JWT authentication (handled by AuthInterceptor)
 * Base URL configured in RetrofitClient
 *
 * Endpoints:
 * - POST /api/v1/workspaces/{workspace_id}/advanced-notification-filters
 * - GET /api/v1/workspaces/{workspace_id}/advanced-notification-filters
 * - GET /api/v1/workspaces/{workspace_id}/advanced-notification-filters/{filter_id}
 * - PATCH /api/v1/workspaces/{workspace_id}/advanced-notification-filters/{filter_id}
 * - DELETE /api/v1/workspaces/{workspace_id}/advanced-notification-filters/{filter_id}
 */
interface AdvancedNotificationFiltersApi {

    /**
     * Create a new advanced notification filter
     *
     * @param workspaceId UUID of the workspace
     * @param request Filter creation request body
     * @return Created filter
     */
    @POST("api/v1/workspaces/{workspace_id}/advanced-notification-filters")
    suspend fun createFilter(
        @Path("workspace_id") workspaceId: String,
        @Body request: AdvancedFilterCreateRequest
    ): Response<AdvancedFilterResponse>

    /**
     * Get all advanced notification filters in a workspace with pagination
     *
     * @param workspaceId UUID of the workspace
     * @param enabledOnly Show only enabled filters (default: false)
     * @param limit Number of filters per page (default: 50, max: 200)
     * @param offset Pagination offset (default: 0)
     * @return Paginated list of filters
     */
    @GET("api/v1/workspaces/{workspace_id}/advanced-notification-filters")
    suspend fun getFilters(
        @Path("workspace_id") workspaceId: String,
        @Query("enabled_only") enabledOnly: Boolean = false,
        @Query("limit") limit: Int = 50,
        @Query("offset") offset: Int = 0
    ): Response<AdvancedFilterListResponse>

    /**
     * Get a single advanced notification filter by ID
     *
     * @param workspaceId UUID of the workspace
     * @param filterId UUID of the filter
     * @return Filter details
     */
    @GET("api/v1/workspaces/{workspace_id}/advanced-notification-filters/{filter_id}")
    suspend fun getFilter(
        @Path("workspace_id") workspaceId: String,
        @Path("filter_id") filterId: String
    ): Response<AdvancedFilterResponse>

    /**
     * Update an existing advanced notification filter
     *
     * @param workspaceId UUID of the workspace
     * @param filterId UUID of the filter
     * @param request Filter update request body (partial update)
     * @return Updated filter
     */
    @PATCH("api/v1/workspaces/{workspace_id}/advanced-notification-filters/{filter_id}")
    suspend fun updateFilter(
        @Path("workspace_id") workspaceId: String,
        @Path("filter_id") filterId: String,
        @Body request: AdvancedFilterUpdateRequest
    ): Response<AdvancedFilterResponse>

    /**
     * Delete an advanced notification filter (soft delete)
     *
     * @param workspaceId UUID of the workspace
     * @param filterId UUID of the filter
     * @return Delete confirmation with timestamp
     */
    @DELETE("api/v1/workspaces/{workspace_id}/advanced-notification-filters/{filter_id}")
    suspend fun deleteFilter(
        @Path("workspace_id") workspaceId: String,
        @Path("filter_id") filterId: String
    ): Response<AdvancedFilterDeleteResponse>
}
