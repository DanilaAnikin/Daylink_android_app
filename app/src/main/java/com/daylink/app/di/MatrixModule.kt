// di/MatrixModule.kt
package com.daylink.app.di

import android.content.Context
import com.daylink.app.BuildConfig
import com.daylink.app.data.chat.MatrixAuthIntegration
import com.daylink.app.data.chat.MatrixCredentialsStorage
import com.daylink.app.data.chat.remote.MatrixApiService
import com.daylink.app.data.chat.remote.MatrixClient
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
import timber.log.Timber
import java.util.concurrent.TimeUnit
import javax.inject.Named
import javax.inject.Singleton

/**
 * Hilt DI module for Matrix HTTP API integration
 *
 * ## Feature 096: Android Chat Frontend
 * Provides Matrix HTTP client, credentials storage, and authentication integration.
 *
 * ## Provided Dependencies
 * - MatrixCredentialsStorage: Secure credential storage with AES-256-GCM encryption
 * - MatrixApiService: Retrofit interface for Matrix Client-Server API
 * - MatrixClient: HTTP client wrapper for Matrix operations
 * - MatrixAuthIntegration: Bridge between Daylink OIDC and Matrix authentication
 *
 * ## Security
 * - Credentials stored in EncryptedSharedPreferences
 * - AES-256-GCM encryption at rest
 * - Automatic key generation via Android Keystore
 * - Bearer token authentication for Matrix API
 *
 * ## Logging (T099 - Phase 9)
 * - DEBUG level in development builds
 * - ERROR level in production builds
 *
 * ## Architecture
 * Uses direct HTTP API calls to Matrix Synapse homeserver (NO Matrix Rust SDK).
 * Backend reference: /daylink/apps/backend/src/services/matrix_client.py
 */
@Module
@InstallIn(SingletonComponent::class)
object MatrixModule {

    /**
     * Derive Matrix homeserver URL from backend API URL
     *
     * Transforms API URL to Matrix URL by replacing subdomain:
     * - https://api.staging.daylink.ai -> https://matrix.staging.daylink.ai
     * - https://api.team.daylink.ai -> https://matrix.team.daylink.ai
     * - http://localhost:8000 -> https://matrix.daylink.local (local dev)
     *
     * @param apiUrl The backend API URL
     * @return Matrix homeserver URL
     */
    private fun deriveMatrixUrl(apiUrl: String): String {
        try {
            val url = java.net.URL(apiUrl)
            val host = url.host

            // Handle localhost case - use .local domain for local dev
            if (host.contains("localhost") || host.contains("127.0.0.1")) {
                return "https://matrix.daylink.local"
            }

            // Handle subdomain pattern: api.X.daylink.ai -> matrix.X.daylink.ai
            if (host.startsWith("api.")) {
                val newHost = "matrix." + host.substring(4)  // Remove 'api.' and prepend 'matrix.'
                return "${url.protocol}://$newHost"
            }

            // If no api. prefix, prepend matrix.
            val newHost = "matrix.$host"
            return "${url.protocol}://$newHost"
        } catch (e: Exception) {
            Timber.e(e, "MatrixModule: Failed to derive Matrix URL from API URL: $apiUrl, using default")
            // Fallback to .local for local dev
            return "https://matrix.daylink.local"
        }
    }

    init {
        // T099: Configure logging for Matrix operations
        configureLogging()
    }

    /**
     * Configure Timber logging for Matrix operations
     *
     * DEBUG level in development for detailed logs.
     * ERROR level in production to reduce noise.
     */
    private fun configureLogging() {
        if (BuildConfig.DEBUG) {
            // Development: Enable verbose logging
            Timber.plant(object : Timber.DebugTree() {
                override fun log(priority: Int, tag: String?, message: String, t: Throwable?) {
                    // Add "Matrix:" prefix to all Matrix-related logs
                    if (tag?.contains("Matrix") == true || message.contains("Matrix")) {
                        super.log(priority, "Matrix:$tag", message, t)
                    } else {
                        super.log(priority, tag, message, t)
                    }
                }
            })
            Timber.d("MatrixModule: DEBUG logging enabled for Matrix operations")
        } else {
            // Production: Only log errors
            Timber.plant(object : Timber.Tree() {
                override fun log(priority: Int, tag: String?, message: String, t: Throwable?) {
                    // Only log ERROR and above in production
                    if (priority >= android.util.Log.ERROR) {
                        if (tag?.contains("Matrix") == true || message.contains("Matrix")) {
                            android.util.Log.println(priority, "Matrix:$tag", message)
                            t?.let { android.util.Log.println(priority, "Matrix:$tag", it.stackTraceToString()) }
                        }
                    }
                }
            })
            Timber.i("MatrixModule: ERROR-only logging enabled for Matrix operations")
        }
    }

    /**
     * Matrix Dynamic Base URL Interceptor
     *
     * Dynamically updates Matrix homeserver URL based on current server settings.
     * This ensures Matrix requests go to the correct homeserver when user switches servers.
     *
     * The interceptor derives Matrix URL from backend API URL:
     * - https://api.staging.daylink.ai -> https://matrix.staging.daylink.ai
     * - https://api.team.daylink.ai -> https://matrix.team.daylink.ai
     * - http://localhost:8000 -> https://matrix.daylink.local
     */
    private class MatrixDynamicBaseUrlInterceptor(
        private val context: Context
    ) : Interceptor {
        override fun intercept(chain: Interceptor.Chain): okhttp3.Response {
            val originalRequest = chain.request()

            // Get current backend API URL from settings
            val apiUrl = com.daylink.app.settings.AppSettings.getServerUrl(context)

            // Derive Matrix homeserver URL
            val matrixUrl = deriveMatrixUrl(apiUrl)

            // Parse the new Matrix base URL using extension function
            val newBaseUrl = matrixUrl.toHttpUrlOrNull()
                ?: return chain.proceed(originalRequest)  // Fallback if URL parsing fails

            // Rebuild request with new Matrix base URL
            val newUrl = originalRequest.url.newBuilder()
                .scheme(newBaseUrl.scheme)
                .host(newBaseUrl.host)
                .port(newBaseUrl.port)
                .build()

            val newRequest = originalRequest.newBuilder()
                .url(newUrl)
                .build()

            Timber.d("MatrixDynamicBaseUrlInterceptor: Redirecting request to Matrix homeserver: ${newUrl.host}")

            return chain.proceed(newRequest)
        }
    }

    /**
     * Matrix Authorization Interceptor
     *
     * Adds Bearer token to Matrix API requests from credentials storage.
     */
    private class MatrixAuthInterceptor(
        private val credentialsStorage: MatrixCredentialsStorage
    ) : Interceptor {
        override fun intercept(chain: Interceptor.Chain): okhttp3.Response {
            val originalRequest = chain.request()

            // Get access token from credentials storage
            val accessToken = credentialsStorage.getAccessToken()

            // If no token, proceed without Authorization header
            if (accessToken.isNullOrBlank()) {
                Timber.w("MatrixAuthInterceptor: No access token available for Matrix API request")
                return chain.proceed(originalRequest)
            }

            // Add Authorization header with Bearer token
            val authenticatedRequest = originalRequest.newBuilder()
                .header("Authorization", "Bearer $accessToken")
                .build()

            return chain.proceed(authenticatedRequest)
        }
    }

    /**
     * Provide MatrixCredentialsStorage singleton
     *
     * Manages secure storage of Matrix credentials using EncryptedSharedPreferences.
     *
     * @param context Application context
     * @return MatrixCredentialsStorage for credential management
     */
    @Provides
    @Singleton
    fun provideMatrixCredentialsStorage(
        @ApplicationContext context: Context
    ): MatrixCredentialsStorage {
        return MatrixCredentialsStorage(context)
    }

    /**
     * Provide dedicated OkHttpClient for Matrix homeserver
     *
     * Separate from main app OkHttpClient with dynamic URL resolution.
     * Matrix homeserver URL is derived from backend API URL on each request.
     *
     * @param context Application context for reading server settings
     * @param credentialsStorage Credentials storage for auth token
     * @return OkHttpClient configured for Matrix homeserver
     */
    @Provides
    @Singleton
    @Named("matrix")
    fun provideMatrixOkHttpClient(
        @ApplicationContext context: Context,
        credentialsStorage: MatrixCredentialsStorage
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
            .readTimeout(60, TimeUnit.SECONDS) // Long polling for sync
            .writeTimeout(30, TimeUnit.SECONDS)
            .addInterceptor(MatrixDynamicBaseUrlInterceptor(context))  // Must be first to rewrite URL
            .addInterceptor(MatrixAuthInterceptor(credentialsStorage))
            .addInterceptor(logging)
            .build()
    }

    /**
     * Provide Retrofit instance for Matrix homeserver
     *
     * Uses dummy base URL since actual URL is dynamically resolved by
     * MatrixDynamicBaseUrlInterceptor on each request.
     *
     * @param matrixOkHttpClient Dedicated OkHttpClient with dynamic URL interceptor
     * @return Retrofit instance for Matrix API
     */
    @Provides
    @Singleton
    @Named("matrix")
    fun provideMatrixRetrofit(
        @Named("matrix") matrixOkHttpClient: OkHttpClient
    ): Retrofit {
        val json = Json {
            ignoreUnknownKeys = true
            isLenient = true
            encodeDefaults = true
            coerceInputValues = true
        }

        val contentType = "application/json".toMediaType()

        // Dummy base URL - actual URL is set by MatrixDynamicBaseUrlInterceptor
        // This is required by Retrofit but will be replaced by the interceptor
        return Retrofit.Builder()
            .baseUrl("https://matrix.daylink.local")  // Placeholder, overridden by interceptor
            .client(matrixOkHttpClient)
            .addConverterFactory(json.asConverterFactory(contentType))
            .build()
    }

    /**
     * Provide MatrixApiService singleton
     *
     * Retrofit interface for Matrix Client-Server API.
     *
     * @param matrixRetrofit Retrofit instance configured for Matrix homeserver
     * @return MatrixApiService for Matrix API operations
     */
    @Provides
    @Singleton
    fun provideMatrixApiService(
        @Named("matrix") matrixRetrofit: Retrofit
    ): MatrixApiService {
        return matrixRetrofit.create(MatrixApiService::class.java)
    }

    /**
     * Provide MatrixClient singleton
     *
     * HTTP client wrapper for Matrix operations using MatrixApiService.
     *
     * @param context Application context
     * @param matrixApiService Retrofit API service for Matrix
     * @param credentialsStorage Credentials storage for session management
     * @return MatrixClient for Matrix operations
     */
    @Provides
    @Singleton
    fun provideMatrixClient(
        @ApplicationContext context: Context,
        matrixApiService: MatrixApiService,
        credentialsStorage: MatrixCredentialsStorage
    ): MatrixClient {
        return MatrixClient(context, matrixApiService, credentialsStorage)
    }

    /**
     * Provide MatrixAuthIntegration singleton
     *
     * Bridges Daylink OIDC authentication with Matrix login.
     *
     * @param context Application context
     * @param matrixClient Matrix client for authentication
     * @param credentialsStorage Credentials storage for saving Matrix session
     * @return MatrixAuthIntegration for OIDC-Matrix auth flow
     */
    @Provides
    @Singleton
    fun provideMatrixAuthIntegration(
        @ApplicationContext context: Context,
        matrixClient: MatrixClient,
        credentialsStorage: MatrixCredentialsStorage
    ): MatrixAuthIntegration {
        return MatrixAuthIntegration(context, matrixClient, credentialsStorage)
    }
}
