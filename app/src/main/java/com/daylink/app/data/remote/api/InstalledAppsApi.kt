package com.daylink.app.data.remote.api

import com.daylink.app.data.remote.dto.InstalledAppsSyncRequest
import com.daylink.app.data.remote.dto.InstalledAppsSyncResponse
import com.daylink.app.data.remote.dto.UniqueAppsResponse
import retrofit2.Response
import retrofit2.http.*

/**
 * Retrofit API interface for Installed Apps sync
 *
 * All endpoints require JWT authentication (handled by AuthInterceptor)
 * Base URL configured in RetrofitClient
 *
 * Endpoints:
 * - POST /api/v1/workspaces/{workspace_id}/installed-apps/sync
 * - GET /api/v1/workspaces/{workspace_id}/installed-apps
 * - GET /api/v1/workspaces/{workspace_id}/installed-apps/unique
 */
interface InstalledAppsApi {

    /**
     * Sync installed apps for a device in bulk
     *
     * Performs a full sync of all installed apps on the device.
     * Backend will:
     * - Add new apps
     * - Update existing apps (name, icon)
     * - Remove apps not in the request (uninstalled)
     *
     * @param workspaceId UUID of the workspace
     * @param request Sync request with device_id and list of apps
     * @return Sync response with statistics
     */
    @POST("api/v1/workspaces/{workspace_id}/installed-apps/sync")
    suspend fun syncInstalledApps(
        @Path("workspace_id") workspaceId: String,
        @Body request: InstalledAppsSyncRequest
    ): Response<InstalledAppsSyncResponse>

    /**
     * Get unique installed apps across all devices in workspace
     *
     * Returns deduplicated list of apps with device count and last sync time.
     * Used for dropdown filters and app selection.
     *
     * @param workspaceId UUID of the workspace
     * @param search Optional search query to filter apps by name/package
     * @return List of unique apps
     */
    @GET("api/v1/workspaces/{workspace_id}/installed-apps/unique")
    suspend fun getUniqueApps(
        @Path("workspace_id") workspaceId: String,
        @Query("search") search: String? = null
    ): Response<UniqueAppsResponse>
}
