package com.daylink.app.network

import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.http.GET
import java.util.concurrent.TimeUnit

/**
 * Instance Discovery API response model.
 *
 * Returned from GET /api/v1/instance/discovery endpoint.
 * Contains all service URLs for the Daylink instance.
 *
 * Reference: specs/044-migrate-android-subdomain/spec.md - Phase 1.2
 */
@Serializable
data class InstanceDiscoveryResponse(
    @SerialName("api_url") val apiUrl: String,
    @SerialName("auth_url") val authUrl: String,
    @SerialName("authclient_url") val authclientUrl: String,
    @SerialName("gitea_url") val giteaUrl: String,
    @SerialName("ai_gateway_url") val aiGatewayUrl: String? = null,
    @SerialName("instance_name") val instanceName: String? = null,
    @SerialName("version") val version: String = "3.3.0"
)

/**
 * Retrofit API service interface for instance discovery endpoint.
 *
 * Provides access to the instance discovery endpoint which returns
 * all service URLs configured for the Daylink instance.
 */
interface InstanceDiscoveryService {
    /**
     * Get instance discovery information.
     *
     * Endpoint: GET /api/v1/instance/discovery
     * No authentication required (public endpoint)
     *
     * @return Instance discovery response with all service URLs
     *
     * Possible responses:
     * - 200 OK: Discovery information retrieved successfully
     * - 503 Service Unavailable: Backend temporarily unavailable
     */
    @GET("/api/v1/instance/discovery")
    suspend fun getInstanceDiscovery(): InstanceDiscoveryResponse
}

/**
 * Standalone Instance Discovery API client.
 *
 * Creates a dedicated Retrofit instance for the instance discovery endpoint.
 * Does NOT use DynamicBaseUrlInterceptor to avoid circular dependency
 * (discovery is used to set the base URL in the first place).
 *
 * Usage:
 * ```kotlin
 * val client = InstanceDiscoveryClient("https://api.example.com")
 * val response = client.service.getInstanceDiscovery()
 * // Use response.apiUrl, response.authUrl, etc.
 * ```
 *
 * @param baseUrl The base API URL to query (e.g., "https://api.example.com")
 */
class InstanceDiscoveryClient(private val baseUrl: String) {

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        isLenient = true
    }

    /**
     * HTTP client with short timeouts (10 seconds).
     * No authentication or dynamic URL interceptors.
     */
    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    /**
     * Retrofit instance configured for instance discovery.
     * Uses kotlinx.serialization for JSON conversion.
     */
    private val retrofit: Retrofit by lazy {
        Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(httpClient)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
    }

    /**
     * Instance discovery service for API calls.
     */
    val service: InstanceDiscoveryService by lazy {
        retrofit.create(InstanceDiscoveryService::class.java)
    }
}
