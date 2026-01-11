package com.daylink.app.di

import android.content.Context
import com.daylink.app.BuildConfig
import com.daylink.app.data.config.ServerConfiguration
import com.daylink.app.data.config.ServerConfigDataSource
import com.daylink.app.data.remote.api.IssuesApi
import com.daylink.app.data.remote.api.NotesApi
import com.daylink.app.data.remote.api.ProjectsApi
import com.daylink.app.data.remote.api.TasksApi
import com.daylink.app.settings.AppSettings
import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

/**
 * NetworkModule - Hilt module for network dependencies
 *
 * Provides:
 * - OkHttpClient with dynamic base URL support
 * - Retrofit instance with kotlinx.serialization for JSON conversion
 * - API service interfaces (ProjectsApi, TasksApi, IssuesApi)
 *
 * IMPORTANT: Uses dynamic base URL from ServerConfigDataSource to support
 * user-configurable backend URLs (Feature 009 - Server Configuration).
 * Uses kotlinx.serialization with @SerialName annotations for enum serialization.
 */
@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    /**
     * Dynamic Base URL Interceptor
     *
     * Allows changing the base URL at runtime without recreating Retrofit instance.
     * Reads base URL from ServerConfigDataSource on each request.
     *
     * CRITICAL FIX: This interceptor MUST be the FIRST interceptor in the chain
     * to ensure all API calls use the user-configured server IP.
     */
    private class DynamicBaseUrlInterceptor(private val context: Context) : Interceptor {
        companion object {
            private const val TAG = "DynamicBaseUrlInterceptor"
        }

        override fun intercept(chain: Interceptor.Chain): okhttp3.Response {
            var request = chain.request()
            val originalUrl = request.url.toString()
            val originalHost = request.url.host

            // Skip URL rewriting for AI Gateway requests - they should go directly to ai-gateway host
            if (originalHost.contains("ai-gateway")) {
                android.util.Log.d(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
                android.util.Log.d(TAG, "📡 AI GATEWAY REQUEST - SKIPPING URL REWRITE")
                android.util.Log.d(TAG, "URL: $originalUrl")
                android.util.Log.d(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
                return chain.proceed(request)
            }

            try {
                // STEP 1: Read current configuration from ServerConfigDataSource
                android.util.Log.d("DAYLINK_DEBUG", "NetworkModule.DynamicBaseUrlInterceptor.intercept() CALLED for URL: $originalUrl")
                val dataSource = ServerConfigDataSource(context)
                val config = dataSource.getConfiguration()

                android.util.Log.d(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
                android.util.Log.d(TAG, "📡 INTERCEPTING API REQUEST")
                android.util.Log.d(TAG, "Original URL: $originalUrl")
                android.util.Log.d(TAG, "Request Host: ${request.url.host}")
                android.util.Log.d(TAG, "Request Scheme: ${request.url.scheme}")
                android.util.Log.d(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
                android.util.Log.d(TAG, "Configuration:")
                android.util.Log.d(TAG, "  Server IP: '${config.serverIp}'")
                android.util.Log.d(TAG, "  Backend URL: '${config.backendUrl}'")
                android.util.Log.d(TAG, "  Instance URL: '${config.instanceUrl}'")
                android.util.Log.d(TAG, "  Auth URL: '${config.authUrl}'")
                android.util.Log.d(TAG, "  Uses Discovery: ${config.usesInstanceDiscovery}")
                android.util.Log.d(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")

                // STEP 2: Determine backend URL based on discovery mode
                // If instance discovery is enabled, use the discovered backendUrl directly
                // Otherwise, use legacy port-based URL construction from server IP
                val backendUrl = if (config.usesInstanceDiscovery) {
                    // Discovered URL (e.g., https://team.daylink.ai)
                    android.util.Log.d(TAG, "Using discovered backend URL: '${config.backendUrl}'")
                    config.backendUrl
                } else {
                    // Legacy port-based URL construction
                    if (config.serverIp.isNotBlank()) {
                        android.util.Log.d(TAG, "Using legacy port-based URL from server IP")
                        ServerConfiguration.constructBackendUrl(config.serverIp)
                    } else {
                        // Fallback to default if serverIp is empty
                        android.util.Log.w(TAG, "⚠️ Server IP is empty, using BuildConfig.DEFAULT_BASE_URL")
                        BuildConfig.DEFAULT_BASE_URL
                    }
                }

                android.util.Log.d(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
                android.util.Log.d(TAG, "Resolved Backend URL: '$backendUrl'")
                android.util.Log.d("DAYLINK_DEBUG", "NetworkModule.DynamicBaseUrlInterceptor using backendUrl='$backendUrl'")
                android.util.Log.d(TAG, "Request Path: ${request.url.encodedPath}")
                android.util.Log.d(TAG, "Request Method: ${request.method}")

                // STEP 3: Parse backend URL to HttpUrl
                val newBaseUrl = backendUrl.toHttpUrlOrNull()

                if (newBaseUrl != null) {
                    android.util.Log.d(TAG, "Parsed Backend URL:")
                    android.util.Log.d(TAG, "  Host: ${newBaseUrl.host}")
                    android.util.Log.d(TAG, "  Scheme: ${newBaseUrl.scheme}")
                    android.util.Log.d(TAG, "  Port: ${newBaseUrl.port}")

                    // STEP 4: Determine if URL rewriting is needed
                    // For instance discovery: Only rewrite if request URL doesn't match backend URL host
                    // For legacy mode: Always rewrite to ensure port-based URL is used
                    val shouldRewrite = if (config.usesInstanceDiscovery) {
                        // Only rewrite if hosts don't match (e.g., request to old IP vs new domain)
                        val hostsMatch = request.url.host == newBaseUrl.host
                        android.util.Log.d(TAG, "Instance Discovery Mode:")
                        android.util.Log.d(TAG, "  Request host: ${request.url.host}")
                        android.util.Log.d(TAG, "  Backend host: ${newBaseUrl.host}")
                        android.util.Log.d(TAG, "  Hosts match: $hostsMatch")
                        !hostsMatch
                    } else {
                        android.util.Log.d(TAG, "Legacy Mode: Always rewrite")
                        // Always rewrite for legacy mode (port-based URLs)
                        true
                    }

                    if (shouldRewrite) {
                        // STEP 5: Rewrite request URL with new base URL
                        val newUrlBuilder = request.url.newBuilder()
                            .scheme(newBaseUrl.scheme)
                            .host(newBaseUrl.host)

                        // Set port based on mode:
                        // - Instance discovery: Use default ports (443 for HTTPS, 80 for HTTP)
                        // - Legacy mode: Use explicit port from backend URL (e.g., 8000)
                        if (config.usesInstanceDiscovery) {
                            // Use default port for the scheme (443 for https, 80 for http)
                            val defaultPort = if (newBaseUrl.scheme == "https") 443 else 80
                            newUrlBuilder.port(defaultPort)
                        } else {
                            // Legacy mode: Use explicit port from backend URL
                            newUrlBuilder.port(newBaseUrl.port)
                        }

                        val newUrl = newUrlBuilder.build()

                        request = request.newBuilder()
                            .url(newUrl)
                            .build()

                        android.util.Log.i(TAG, "✅ URL REWRITTEN SUCCESSFULLY")
                        android.util.Log.i(TAG, "FROM: $originalUrl")
                        android.util.Log.i(TAG, "TO:   ${request.url}")
                        android.util.Log.i("DAYLINK_DEBUG", "NetworkModule.DynamicBaseUrlInterceptor REWRITTEN: '$originalUrl' -> '${request.url}'")
                        android.util.Log.i(TAG, "FINAL URL COMPONENTS:")
                        android.util.Log.i(TAG, "  Scheme: ${request.url.scheme}")
                        android.util.Log.i(TAG, "  Host: ${request.url.host}")
                        android.util.Log.i(TAG, "  Port: ${request.url.port}")
                        android.util.Log.i(TAG, "  Path: ${request.url.encodedPath}")
                        android.util.Log.i(TAG, "  Full URL: ${request.url}")
                    } else {
                        android.util.Log.i(TAG, "✅ URL ALREADY CORRECT (no rewrite needed)")
                        android.util.Log.i(TAG, "URL: $originalUrl")
                        android.util.Log.i("DAYLINK_DEBUG", "NetworkModule.DynamicBaseUrlInterceptor NO REWRITE: '$originalUrl'")
                        android.util.Log.i(TAG, "FINAL URL COMPONENTS:")
                        android.util.Log.i(TAG, "  Scheme: ${request.url.scheme}")
                        android.util.Log.i(TAG, "  Host: ${request.url.host}")
                        android.util.Log.i(TAG, "  Port: ${request.url.port}")
                        android.util.Log.i(TAG, "  Path: ${request.url.encodedPath}")
                        android.util.Log.i(TAG, "  Full URL: ${request.url}")
                    }
                    android.util.Log.d(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
                } else {
                    android.util.Log.e(TAG, "❌ FAILED TO PARSE BACKEND URL: $backendUrl")
                    android.util.Log.w(TAG, "⚠️ Using original URL: $originalUrl")
                    android.util.Log.d(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
                }
            } catch (e: Exception) {
                // If reading config fails, log error and continue with original request
                android.util.Log.e(TAG, "❌ EXCEPTION IN INTERCEPTOR", e)
                android.util.Log.e(TAG, "Exception type: ${e.javaClass.simpleName}")
                android.util.Log.e(TAG, "Exception message: ${e.message}")
                android.util.Log.w(TAG, "⚠️ Using original URL: $originalUrl")
                android.util.Log.d(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
            }

            return chain.proceed(request)
        }
    }

    /**
     * Provide OkHttpClient with dynamic base URL and authentication support
     *
     * Features:
     * - DynamicBaseUrlInterceptor: Reads base URL from ServerConfigDataSource
     * - AuthInterceptor: Adds JWT Bearer token to requests (with injected OidcTokenRefreshManager)
     * - Logging: HTTP request/response logging in debug builds
     *
     * T058: Updated to use Hilt-injected OidcTokenRefreshManager singleton
     * Ensures same singleton instance is used across AuthInterceptor and ViewModels
     */
    /**
     * Chat API Response Logger
     *
     * Logs raw JSON responses for chat API endpoints to help debug parsing issues
     */
    private class ChatApiResponseLogger : Interceptor {
        companion object {
            private const val TAG = "ChatApiResponseLogger"
        }

        override fun intercept(chain: Interceptor.Chain): okhttp3.Response {
            val request = chain.request()
            val response = chain.proceed(request)

            // Only log chat API responses
            if (request.url.encodedPath.contains("/applications/chat/")) {
                try {
                    val responseBody = response.body
                    val source = responseBody?.source()
                    source?.request(Long.MAX_VALUE) // Buffer the entire body
                    val buffer = source?.buffer

                    val bodyString = buffer?.clone()?.readString(Charsets.UTF_8) ?: ""

                    android.util.Log.d(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
                    android.util.Log.d(TAG, "📦 CHAT API RESPONSE")
                    android.util.Log.d(TAG, "URL: ${request.url}")
                    android.util.Log.d(TAG, "Status: ${response.code}")
                    android.util.Log.d(TAG, "Raw JSON Response:")
                    android.util.Log.d(TAG, bodyString)
                    android.util.Log.d(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
                } catch (e: Exception) {
                    android.util.Log.e(TAG, "Failed to log chat API response", e)
                }
            }

            return response
        }
    }

    @Provides
    @Singleton
    fun provideOkHttpClient(
        @ApplicationContext context: Context,
        oidcTokenStorage: com.daylink.app.auth.oidc.OidcTokenStorage,
        oidcTokenRefreshManager: com.daylink.app.auth.oidc.OidcTokenRefreshManager
    ): OkHttpClient {
        val logging = HttpLoggingInterceptor().apply {
            level = if (BuildConfig.DEBUG) {
                HttpLoggingInterceptor.Level.BODY
            } else {
                HttpLoggingInterceptor.Level.NONE
            }
        }

        return OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .addInterceptor(DynamicBaseUrlInterceptor(context)) // Dynamic URL support
            .addInterceptor(com.daylink.app.network.AuthInterceptor(
                context = context,
                oidcTokenStorage = oidcTokenStorage, // Injected singleton
                oidcTokenRefreshManager = oidcTokenRefreshManager // Injected singleton
            )) // JWT auth with singleton token refresh manager
            .addInterceptor(ChatApiResponseLogger()) // Log chat API responses for debugging
            .addInterceptor(logging)
            .build()
    }

    /**
     * Provide Retrofit instance (Singleton)
     * Creates Retrofit instance with dynamic base URL support and kotlinx.serialization
     *
     * NOTE: baseUrl() requires a valid URL, but the actual URL is determined
     * by DynamicBaseUrlInterceptor at request time. This baseUrl is just a placeholder.
     */
    @Provides
    @Singleton
    fun provideRetrofit(
        @ApplicationContext context: Context,
        okHttpClient: OkHttpClient
    ): Retrofit {
        // Create Json instance with kotlinx.serialization configuration
        val json = Json {
            ignoreUnknownKeys = true // Ignore unknown JSON fields
            isLenient = true // Accept non-standard JSON
            encodeDefaults = true // Encode default values
            prettyPrint = false // Compact JSON output
        }

        // Use configured base URL or fallback to default
        val baseUrl = try {
            val dataSource = ServerConfigDataSource(context)
            val config = dataSource.getConfiguration()
            config.backendUrl
        } catch (e: Exception) {
            AppSettings.getServerUrl(context)
        }

        val contentType = "application/json".toMediaType()

        return Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(okHttpClient)
            .addConverterFactory(json.asConverterFactory(contentType))
            .build()
    }

    // ============================================================================
    // NEW API services for Feature 017 (Projects, Tasks, Issues) and Feature 018 (Workspaces)
    // ============================================================================

    @Provides
    @Singleton
    fun provideWorkspaceApiService(retrofit: Retrofit): com.daylink.app.network.WorkspaceApiService {
        return retrofit.create(com.daylink.app.network.WorkspaceApiService::class.java)
    }

    @Provides
    @Singleton
    fun provideProjectsApi(retrofit: Retrofit): ProjectsApi {
        return retrofit.create(ProjectsApi::class.java)
    }

    @Provides
    @Singleton
    fun provideTasksApi(retrofit: Retrofit): TasksApi {
        return retrofit.create(TasksApi::class.java)
    }

    @Provides
    @Singleton
    fun provideIssuesApi(retrofit: Retrofit): IssuesApi {
        return retrofit.create(IssuesApi::class.java)
    }

    @Provides
    @Singleton
    fun provideNotificationApiService(retrofit: Retrofit): com.daylink.app.network.NotificationApiService {
        return retrofit.create(com.daylink.app.network.NotificationApiService::class.java)
    }

    @Provides
    @Singleton
    fun provideAdvancedNotificationFiltersApi(retrofit: Retrofit): com.daylink.app.data.remote.api.AdvancedNotificationFiltersApi {
        return retrofit.create(com.daylink.app.data.remote.api.AdvancedNotificationFiltersApi::class.java)
    }

    @Provides
    @Singleton
    fun provideInstalledAppsApi(retrofit: Retrofit): com.daylink.app.data.remote.api.InstalledAppsApi {
        return retrofit.create(com.daylink.app.data.remote.api.InstalledAppsApi::class.java)
    }

    @Provides
    @Singleton
    fun provideModuleApiService(retrofit: Retrofit): com.daylink.app.network.ModuleApiService {
        return retrofit.create(com.daylink.app.network.ModuleApiService::class.java)
    }

    @Provides
    @Singleton
    fun provideModulePreferences(@ApplicationContext context: Context): com.daylink.app.data.preferences.ModulePreferences {
        return com.daylink.app.data.preferences.ModulePreferences(context)
    }

    @Provides
    @Singleton
    fun provideNotesApi(retrofit: Retrofit): NotesApi {
        return retrofit.create(NotesApi::class.java)
    }

    @Provides
    @Singleton
    fun provideSpaceApiService(retrofit: Retrofit): com.daylink.app.network.SpaceApiService {
        return retrofit.create(com.daylink.app.network.SpaceApiService::class.java)
    }
}
