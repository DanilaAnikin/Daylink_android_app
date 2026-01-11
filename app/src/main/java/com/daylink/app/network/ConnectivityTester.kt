package com.daylink.app.network

import android.util.Log
import com.daylink.app.data.config.ServerConfiguration
import com.daylink.app.data.config.ValidationResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Connectivity Tester Service
 *
 * Tests server reachability using HTTP GET requests to /health endpoint with 5 second timeout.
 * Runs on background thread (Dispatchers.IO) to prevent ANR.
 *
 * Hilt @Singleton ensures single instance across app lifecycle.
 *
 * @property okHttpClient OkHttpClient configured with timeouts (injected via Hilt or default)
 *
 * @see ValidationResult
 * @see ServerConfiguration
 */
@Singleton
class ConnectivityTester @Inject constructor(
    private val okHttpClient: OkHttpClient
) {

    companion object {
        private const val TAG = "ConnectivityTester"
        private const val TIMEOUT_MS = 5000L
        private const val HEALTH_ENDPOINT = "/health"
    }

    /** OkHttpClient with configured timeouts */
    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .readTimeout(TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .writeTimeout(TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .callTimeout(TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .build()
    }

    /**
     * Tests connection to specified URL
     *
     * Makes HTTP GET request to /health endpoint with 5 second timeout.
     * Runs on IO dispatcher (background thread).
     *
     * @param url Server URL to test (e.g., "http://your-server-ip:8000")
     * @return ValidationResult indicating success or specific error
     */
    suspend fun testConnection(url: String): ValidationResult = withContext(Dispatchers.IO) {
        try {
            // Validate URL format first (basic check)
            if (!url.matches(Regex("^https?://.+"))) {
                return@withContext ValidationResult.InvalidFormat(
                    message = "Invalid URL format",
                    field = ValidationResult.ValidationField.BOTH
                )
            }

            // Build URL with health endpoint
            val healthUrl = if (url.endsWith("/")) {
                "${url}health"
            } else {
                "$url$HEALTH_ENDPOINT"
            }

            // Build GET request (HEAD not always supported by backends)
            val request = Request.Builder()
                .url(healthUrl)
                .get()
                .build()

            // Measure latency
            val startTime = System.currentTimeMillis()

            // Execute request
            val response = client.newCall(request).execute()
            val latencyMs = System.currentTimeMillis() - startTime

            response.use {
                when {
                    it.isSuccessful -> {
                        // Parse server version from headers (optional)
                        val serverVersion = it.header("X-API-Version")

                        Log.d(TAG, "Server reachable: $url (${latencyMs}ms)")

                        ValidationResult.Valid(
                            latencyMs = latencyMs,
                            normalizedUrl = url, // Already normalized by caller
                            serverVersion = serverVersion
                        )
                    }
                    it.code in 400..499 -> {
                        // Client error (4xx)
                        ValidationResult.Unreachable(
                            message = "Server returned client error: ${it.code}",
                            errorType = ValidationResult.ConnectivityError.CONNECTION_REFUSED,
                            retryable = false
                        )
                    }
                    it.code in 500..599 -> {
                        // Server error (5xx)
                        ValidationResult.Unreachable(
                            message = "Server returned error: ${it.code}",
                            errorType = ValidationResult.ConnectivityError.SERVER_ERROR,
                            retryable = true
                        )
                    }
                    else -> {
                        // Unexpected response
                        ValidationResult.Unreachable(
                            message = "Unexpected response code: ${it.code}",
                            errorType = ValidationResult.ConnectivityError.CONNECTION_REFUSED,
                            retryable = true
                        )
                    }
                }
            }
        } catch (e: SocketTimeoutException) {
            Log.w(TAG, "Connection timeout: $url", e)
            ValidationResult.Timeout(
                message = "Connection timeout after ${TIMEOUT_MS}ms",
                attemptedUrl = url
            )
        } catch (e: UnknownHostException) {
            Log.w(TAG, "DNS failure: $url", e)
            ValidationResult.Unreachable(
                message = "Unable to resolve host: ${e.message}",
                errorType = ValidationResult.ConnectivityError.DNS_FAILURE,
                retryable = true
            )
        } catch (e: IOException) {
            Log.w(TAG, "Network error: $url", e)
            ValidationResult.Unreachable(
                message = "Network error: ${e.message}",
                errorType = ValidationResult.ConnectivityError.NETWORK_UNAVAILABLE,
                retryable = true
            )
        } catch (e: Exception) {
            Log.e(TAG, "Unexpected error testing connection: $url", e)
            ValidationResult.Unreachable(
                message = "Unexpected error: ${e.message}",
                errorType = ValidationResult.ConnectivityError.CONNECTION_REFUSED,
                retryable = false
            )
        }
    }

    /**
     * Tests both backend and frontend URLs concurrently
     *
     * Runs both tests in parallel using async for better performance.
     *
     * @param config ServerConfiguration with backend and frontend URLs
     * @return Pair of ValidationResults (backend, frontend)
     */
    suspend fun testBackendAndFrontend(
        config: ServerConfiguration
    ): Pair<ValidationResult, ValidationResult> = withContext(Dispatchers.IO) {
        // Run both tests concurrently
        val backendDeferred = async { testConnection(config.backendUrl) }
        val frontendDeferred = async { testConnection(config.frontendUrl) }

        // Await results
        val backendResult = backendDeferred.await()
        val frontendResult = frontendDeferred.await()

        Pair(backendResult, frontendResult)
    }
}
