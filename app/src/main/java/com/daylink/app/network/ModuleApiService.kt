package com.daylink.app.network

import com.daylink.app.data.modules.Module
import com.daylink.app.data.modules.ModulesResponse
import com.daylink.app.data.modules.EnabledModulesResponse
import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Path

/**
 * Retrofit API service for pluggable modules endpoints.
 *
 * All endpoints require authentication (JWT token automatically injected
 * by AuthInterceptor).
 */
interface ModuleApiService {

    /**
     * List all detected modules with enabled/disabled status.
     *
     * GET /api/v1/modules
     *
     * @return Response containing list of all modules
     */
    @GET("/api/v1/modules")
    suspend fun getModules(): Response<ModulesResponse>

    /**
     * List only enabled module identifiers (lightweight).
     *
     * GET /api/v1/modules/enabled
     *
     * @return Response containing list of enabled identifiers
     */
    @GET("/api/v1/modules/enabled")
    suspend fun getEnabledModules(): Response<EnabledModulesResponse>

    /**
     * Get detailed information about a specific module.
     *
     * GET /api/v1/modules/{identifier}
     *
     * @param identifier Module identifier (e.g., "agents")
     * @return Response containing module details
     */
    @GET("/api/v1/modules/{identifier}")
    suspend fun getModule(
        @Path("identifier") identifier: String
    ): Response<Module>
}
