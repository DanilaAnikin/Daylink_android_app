package com.daylink.app.network

import android.content.Context
import android.util.Log
import com.daylink.app.BuildConfig
import com.daylink.app.data.auth.TokenValidationApi
import com.daylink.app.data.config.ServerConfigDataSource
import com.daylink.app.settings.AppSettings
import com.daylink.app.util.DateTimeTypeAdapter
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit

/**
 * Dynamic Base URL Interceptor
 *
 * Reads base URL from ServerConfigDataSource on EVERY request to support runtime URL changes.
 * Supports both instance discovery (subdomain-based) and legacy (port-based) configurations.
 * This ensures all API calls use the user-configured server URL.
 */
class DynamicBaseUrlInterceptor(private val context: Context) : Interceptor {
    companion object {
        private const val TAG = "DynamicBaseUrlInterceptor"
    }

    override fun intercept(chain: Interceptor.Chain): okhttp3.Response {
        var request = chain.request()
        val originalUrl = request.url.toString()

        try {
            // STEP 1: Read current configuration from ServerConfigDataSource
            Log.d("DAYLINK_DEBUG", "RetrofitClient.DynamicBaseUrlInterceptor.intercept() CALLED for URL: $originalUrl")
            val dataSource = ServerConfigDataSource(context)
            val config = dataSource.getConfiguration()

            Log.d(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
            Log.d(TAG, "📡 INTERCEPTING API REQUEST (RetrofitClient)")
            Log.d(TAG, "Original URL: $originalUrl")
            Log.d(TAG, "Uses Instance Discovery: ${config.usesInstanceDiscovery}")
            Log.d(TAG, "Backend URL from config: '${config.backendUrl}'")
            Log.d(TAG, "Server IP from config: '${config.serverIp}'")

            // STEP 2: Determine backend URL based on discovery mode
            // If instance discovery is enabled, use the discovered backendUrl directly
            // Otherwise, use legacy port-based URL construction from server IP
            val backendUrl = if (config.usesInstanceDiscovery) {
                // Discovered URL (e.g., https://api.team.daylink.ai)
                Log.d(TAG, "Using discovered backend URL: '${config.backendUrl}'")
                config.backendUrl
            } else {
                // Legacy port-based URL construction
                if (config.serverIp.isNotBlank()) {
                    Log.d(TAG, "Using legacy port-based URL from server IP")
                    com.daylink.app.data.config.ServerConfiguration.constructBackendUrl(config.serverIp)
                } else {
                    // Fallback to default if serverIp is empty
                    Log.w(TAG, "⚠️ Server IP is empty, using BuildConfig.DEFAULT_BASE_URL")
                    BuildConfig.DEFAULT_BASE_URL
                }
            }

            Log.d(TAG, "Resolved backend URL: '$backendUrl'")
            Log.d("DAYLINK_DEBUG", "RetrofitClient.DynamicBaseUrlInterceptor using backendUrl='$backendUrl'")

            // STEP 3: Parse backend URL to HttpUrl
            val newBaseUrl = backendUrl.toHttpUrlOrNull()

            if (newBaseUrl != null) {
                Log.d(TAG, "Parsed Backend URL - Host: ${newBaseUrl.host}, Scheme: ${newBaseUrl.scheme}, Port: ${newBaseUrl.port}")

                // STEP 4: Determine if URL rewriting is needed
                val shouldRewrite = if (config.usesInstanceDiscovery) {
                    // Only rewrite if hosts don't match
                    val hostsMatch = request.url.host == newBaseUrl.host
                    Log.d(TAG, "Instance Discovery Mode - Request host: ${request.url.host}, Backend host: ${newBaseUrl.host}, Match: $hostsMatch")
                    !hostsMatch
                } else {
                    // Always rewrite for legacy mode (port-based URLs)
                    Log.d(TAG, "Legacy Mode: Always rewrite")
                    true
                }

                if (shouldRewrite) {
                    // STEP 5: Rewrite request URL with new base URL
                    val newUrlBuilder = request.url.newBuilder()
                        .scheme(newBaseUrl.scheme)
                        .host(newBaseUrl.host)

                    // Set port based on discovery mode
                    if (config.usesInstanceDiscovery) {
                        // For instance discovery, use default ports (443 for HTTPS, 80 for HTTP)
                        // This overrides any port from the original request
                        val defaultPort = if (newBaseUrl.scheme == "https") 443 else 80
                        newUrlBuilder.port(defaultPort)
                    } else {
                        // For legacy mode, use the explicit port from backend URL
                        newUrlBuilder.port(newBaseUrl.port)
                    }

                    val newUrl = newUrlBuilder.build()

                    request = request.newBuilder()
                        .url(newUrl)
                        .build()

                    Log.i(TAG, "✅ URL REWRITTEN SUCCESSFULLY")
                    Log.i(TAG, "FROM: $originalUrl")
                    Log.i(TAG, "TO:   ${request.url}")
                    Log.i("DAYLINK_DEBUG", "RetrofitClient.DynamicBaseUrlInterceptor REWRITTEN: '$originalUrl' -> '${request.url}'")
                } else {
                    Log.i(TAG, "✅ URL ALREADY CORRECT (no rewrite needed)")
                    Log.i(TAG, "URL: $originalUrl")
                    Log.i("DAYLINK_DEBUG", "RetrofitClient.DynamicBaseUrlInterceptor NO REWRITE: '$originalUrl'")
                }
                Log.d(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
            } else {
                Log.e(TAG, "❌ FAILED TO PARSE BACKEND URL: $backendUrl")
                Log.w(TAG, "⚠️ Using original URL: $originalUrl")
                Log.d(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
            }
        } catch (e: Exception) {
            // If reading config fails, log error and continue with original request
            Log.e(TAG, "❌ EXCEPTION IN INTERCEPTOR", e)
            Log.e(TAG, "Exception type: ${e.javaClass.simpleName}")
            Log.e(TAG, "Exception message: ${e.message}")
            Log.w(TAG, "⚠️ Using original URL: $originalUrl")
            Log.d(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
        }

        return chain.proceed(request)
    }
}

object RetrofitClient {

    private const val TAG = "RetrofitClient"

    private var apiServiceInstance: ChatService? = null
    private var chatApiServiceInstance: ChatApiService? = null
    private var authApiServiceInstance: AuthApiService? = null
    private var spaceApiServiceInstance: SpaceApiService? = null

    /**
     * Create custom Gson instance with datetime handling.
     *
     * Registers DateTimeTypeAdapter to handle ISO 8601 datetime strings
     * from the backend (e.g., "2025-10-11T12:29:31.756373+00:00")
     * and convert them to Unix timestamps (Long).
     */
    private fun createGson(): Gson {
        return GsonBuilder()
            .registerTypeAdapter(Long::class.java, DateTimeTypeAdapter())
            .registerTypeAdapter(Long::class.javaPrimitiveType, DateTimeTypeAdapter())
            .create()
    }

    /**
     * HTTP client for existing ChatService (without auth)
     * Updated with DynamicBaseUrlInterceptor (T027)
     */
    private fun httpClient(context: Context): OkHttpClient {
        val logging = HttpLoggingInterceptor().apply {
            level = if (BuildConfig.DEBUG) {
                HttpLoggingInterceptor.Level.BODY
            } else {
                HttpLoggingInterceptor.Level.NONE
            }
        }

        return OkHttpClient.Builder()
            .connectTimeout(120, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .writeTimeout(120, TimeUnit.SECONDS)
            .addInterceptor(DynamicBaseUrlInterceptor(context)) // Dynamic URL support with context
            .addInterceptor(logging)
            .build()
    }

    /**
     * HTTP client for ChatApiService (with JWT auth interceptor) - T026
     * Updated with DynamicBaseUrlInterceptor (T027)
     *
     * Features:
     * - DynamicBaseUrlInterceptor: Runtime URL changes
     * - AuthInterceptor: Adds JWT Bearer token to requests
     * - Silent token refresh on 401
     * - Logging in debug builds
     * - Timeouts: connect 10s, read 30s, write 30s
     *
     * IMPORTANT: Uses singleton OidcTokenStorage to ensure token consistency
     * across all AuthInterceptor instances. Fixes token injection issues.
     */
    private fun authenticatedHttpClient(context: Context): OkHttpClient {
        val logging = HttpLoggingInterceptor().apply {
            level = if (BuildConfig.DEBUG) {
                HttpLoggingInterceptor.Level.BODY
            } else {
                HttpLoggingInterceptor.Level.NONE
            }
        }

        // Create singleton instances for token management
        // CRITICAL: Use the same OidcTokenStorage instance across all components
        val oidcTokenStorage = com.daylink.app.auth.oidc.OidcTokenStorage(context)
        val serverConfigDataSource = ServerConfigDataSource(context)
        val oidcTokenRefreshManager = com.daylink.app.auth.oidc.OidcTokenRefreshManager(context, serverConfigDataSource)

        return OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS) // Per spec
            .readTimeout(30, TimeUnit.SECONDS)    // Per spec
            .writeTimeout(30, TimeUnit.SECONDS)   // Per spec
            .addInterceptor(DynamicBaseUrlInterceptor(context)) // Dynamic URL support (T027)
            .addInterceptor(AuthInterceptor(
                context = context,
                oidcTokenStorage = oidcTokenStorage,              // Explicit singleton
                oidcTokenRefreshManager = oidcTokenRefreshManager // Explicit singleton with dynamic URL resolution
            )) // JWT auth with explicit token storage
            .addInterceptor(logging)                  // Debug logging
            .build()
    }

    /**
     * Update base URL dynamically for all API calls (T027)
     *
     * NOTE: This method is now obsolete. The DynamicBaseUrlInterceptor automatically
     * reads the server IP from ServerConfigDataSource on EVERY request, so no manual
     * URL updates are needed. Changes to server IP take effect immediately.
     *
     * @param context Android context (unused, kept for compatibility)
     */
    @Deprecated("DynamicBaseUrlInterceptor now reads URL automatically on every request")
    fun updateBaseUrl(context: Context) {
        Log.i(TAG, "⚠️ updateBaseUrl() is deprecated - DynamicBaseUrlInterceptor handles URL updates automatically")
    }

    /**
     * Update base URL to specific value (T027)
     *
     * NOTE: This method is now obsolete. The DynamicBaseUrlInterceptor automatically
     * reads the server IP from ServerConfigDataSource on EVERY request.
     *
     * @param url New base URL (unused, kept for compatibility)
     */
    @Deprecated("DynamicBaseUrlInterceptor now reads URL automatically on every request")
    fun updateBaseUrl(url: String) {
        Log.i(TAG, "⚠️ updateBaseUrl() is deprecated - DynamicBaseUrlInterceptor handles URL updates automatically")
    }

    fun create(context: Context, baseUrl: String = BuildConfig.DEFAULT_BASE_URL): ChatService {
        val moshi = Moshi.Builder()
            .add(KotlinJsonAdapterFactory())
            .build()

        val retrofit = Retrofit.Builder()
            .baseUrl(baseUrl) // Ensure this ends with '/'
            .client(httpClient(context))
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()

        return retrofit.create(ChatService::class.java)
    }

    fun getApiService(context: Context): ChatService {
        if (apiServiceInstance == null) {
            Log.d("DAYLINK_DEBUG", "RetrofitClient.getApiService() creating NEW instance")
            val baseUrl = AppSettings.getServerUrl(context)
            Log.d("DAYLINK_DEBUG", "RetrofitClient.getApiService() baseUrl='$baseUrl'")
            apiServiceInstance = create(context, baseUrl)
        } else {
            Log.d("DAYLINK_DEBUG", "RetrofitClient.getApiService() returning CACHED instance")
        }
        return apiServiceInstance!!
    }

    fun refreshApiService(context: Context) {
        apiServiceInstance = null
        getApiService(context)
    }

    fun createTokenValidationApi(context: Context, baseUrl: String = BuildConfig.DEFAULT_BASE_URL): TokenValidationApi {
        val moshi = Moshi.Builder()
            .add(KotlinJsonAdapterFactory())
            .build()

        val retrofit = Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(httpClient(context))
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()

        return retrofit.create(TokenValidationApi::class.java)
    }

    /**
     * Get ChatApiService instance (T026)
     *
     * Uses Gson converter for JSON serialization (matches ChatApiService response models)
     * Includes AuthInterceptor for JWT token management
     * Uses custom Gson with DateTimeTypeAdapter for ISO 8601 datetime handling
     */
    fun getChatApiService(context: Context): ChatApiService {
        if (chatApiServiceInstance == null) {
            Log.d("DAYLINK_DEBUG", "RetrofitClient.getChatApiService() creating NEW instance")
            val baseUrl = AppSettings.getServerUrl(context)
            Log.d("DAYLINK_DEBUG", "RetrofitClient.getChatApiService() baseUrl='$baseUrl'")

            val retrofit = Retrofit.Builder()
                .baseUrl(baseUrl)
                .client(authenticatedHttpClient(context))
                .addConverterFactory(GsonConverterFactory.create(createGson()))
                .build()

            chatApiServiceInstance = retrofit.create(ChatApiService::class.java)
        } else {
            Log.d("DAYLINK_DEBUG", "RetrofitClient.getChatApiService() returning CACHED instance")
        }

        return chatApiServiceInstance!!
    }

    /**
     * Refresh ChatApiService instance (call when server URL changes)
     */
    fun refreshChatApiService(context: Context) {
        chatApiServiceInstance = null
        getChatApiService(context)
    }

    /**
     * Get AuthApiService instance (T023)
     *
     * Uses Gson converter for JSON serialization (matches AuthApiService response models)
     * Includes AuthInterceptor for JWT token management (for authenticated endpoints)
     * Uses dynamic base URL support for runtime configuration changes
     * Uses custom Gson with DateTimeTypeAdapter for ISO 8601 datetime handling
     *
     * @param context Android context for base URL configuration
     * @return AuthApiService instance for authentication API calls
     */
    fun getAuthApiService(context: Context): AuthApiService {
        if (authApiServiceInstance == null) {
            Log.d("DAYLINK_DEBUG", "RetrofitClient.getAuthApiService() creating NEW instance")
            val baseUrl = AppSettings.getServerUrl(context)
            Log.d("DAYLINK_DEBUG", "RetrofitClient.getAuthApiService() baseUrl='$baseUrl'")

            val retrofit = Retrofit.Builder()
                .baseUrl(baseUrl)
                .client(authenticatedHttpClient(context))
                .addConverterFactory(GsonConverterFactory.create(createGson()))
                .build()

            authApiServiceInstance = retrofit.create(AuthApiService::class.java)
        } else {
            Log.d("DAYLINK_DEBUG", "RetrofitClient.getAuthApiService() returning CACHED instance")
        }

        return authApiServiceInstance!!
    }

    /**
     * Refresh AuthApiService instance (call when server URL changes)
     */
    fun refreshAuthApiService(context: Context) {
        authApiServiceInstance = null
        getAuthApiService(context)
    }

    /**
     * Get SpaceApiService instance
     *
     * Uses Gson converter for JSON serialization (matches SpaceApiService response models)
     * Includes AuthInterceptor for JWT token management
     * Uses dynamic base URL support for runtime configuration changes
     * Uses custom Gson with DateTimeTypeAdapter for ISO 8601 datetime handling
     *
     * @param context Android context for base URL configuration
     * @return SpaceApiService instance for space API calls
     */
    fun getSpaceApiService(context: Context): SpaceApiService {
        if (spaceApiServiceInstance == null) {
            Log.d("DAYLINK_DEBUG", "RetrofitClient.getSpaceApiService() creating NEW instance")
            val baseUrl = AppSettings.getServerUrl(context)
            Log.d("DAYLINK_DEBUG", "RetrofitClient.getSpaceApiService() baseUrl='$baseUrl'")

            val retrofit = Retrofit.Builder()
                .baseUrl(baseUrl)
                .client(authenticatedHttpClient(context))
                .addConverterFactory(GsonConverterFactory.create(createGson()))
                .build()

            spaceApiServiceInstance = retrofit.create(SpaceApiService::class.java)
        } else {
            Log.d("DAYLINK_DEBUG", "RetrofitClient.getSpaceApiService() returning CACHED instance")
        }

        return spaceApiServiceInstance!!
    }

    /**
     * Refresh SpaceApiService instance (call when server URL changes)
     */
    fun refreshSpaceApiService(context: Context) {
        spaceApiServiceInstance = null
        getSpaceApiService(context)
    }

    /**
     * Reset SpaceApiService instance
     */
    fun resetSpaceApiService() {
        spaceApiServiceInstance = null
    }

    /**
     * Invalidate all cached API service instances
     * Call this when server configuration changes (e.g., after instance discovery)
     */
    fun invalidateAllCaches() {
        Log.d("DAYLINK_DEBUG", "RetrofitClient.invalidateAllCaches() CALLED")
        Log.i(TAG, "Invalidating all cached API service instances due to configuration change")
        apiServiceInstance = null
        chatApiServiceInstance = null
        authApiServiceInstance = null
        spaceApiServiceInstance = null
        Log.d("DAYLINK_DEBUG", "RetrofitClient.invalidateAllCaches() COMPLETED - all instances set to null")
    }
}
