package com.daylink.app.analytics

import com.daylink.app.auth.oidc.OidcAuthException
import com.google.firebase.crashlytics.FirebaseCrashlytics
import com.google.firebase.perf.FirebasePerformance
import com.google.firebase.perf.metrics.Trace
import timber.log.Timber
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * AuthMonitoring - Centralized monitoring for authentication operations
 *
 * **Purpose**: Integrates Firebase Crashlytics and Performance Monitoring for auth flows.
 *
 * **Features** (Feature 032 - Phase 12):
 * - T075: Firebase Crashlytics error logging with context
 * - T076: Firebase Performance Monitoring traces
 *
 * **Usage**:
 * ```kotlin
 * val monitor = AuthMonitoring(authMetrics)
 *
 * // Start performance trace
 * val trace = monitor.startTrace(AuthMonitoring.TRACE_TOKEN_EXCHANGE)
 *
 * try {
 *     // Perform operation
 *     trace.putAttribute("client_id", "daylink-android")
 *     monitor.trackOperationSuccess(AuthMetrics.OPERATION_LOGIN, durationMs)
 * } catch (e: Exception) {
 *     monitor.trackError(e, AuthMetrics.OPERATION_LOGIN, mapOf("step" to "token_exchange"))
 *     throw e
 * } finally {
 *     trace.stop()
 * }
 * ```
 */
@Singleton
class AuthMonitoring @Inject constructor(
    private val authMetrics: AuthMetrics
) {
    private val crashlytics: FirebaseCrashlytics = FirebaseCrashlytics.getInstance()
    private val performance: FirebasePerformance = FirebasePerformance.getInstance()

    companion object {
        // Performance trace names
        const val TRACE_CHROME_LAUNCH = "auth_chrome_launch"
        const val TRACE_TOKEN_EXCHANGE = "auth_token_exchange"
        const val TRACE_TOKEN_REFRESH = "auth_token_refresh"
        const val TRACE_LOGOUT = "auth_logout"
        const val TRACE_OIDC_DISCOVERY = "auth_oidc_discovery"

        // Performance targets (milliseconds)
        const val TARGET_CHROME_LAUNCH_MS = 500L
        const val TARGET_TOKEN_EXCHANGE_MS = 2000L
        const val TARGET_TOKEN_REFRESH_MS = 1000L
        const val TARGET_LOGOUT_MS = 3000L

        // Error types for categorization
        private const val KEY_OPERATION = "operation"
        private const val KEY_ERROR_TYPE = "error_type"
        private const val KEY_NETWORK_TYPE = "network_type"
        private const val KEY_DURATION_MS = "duration_ms"
    }

    /**
     * Start a performance trace for an auth operation.
     *
     * @param traceName Trace identifier (use TRACE_* constants)
     * @return Trace instance (caller must call stop())
     */
    fun startTrace(traceName: String): Trace {
        val trace = performance.newTrace(traceName)
        trace.start()
        Timber.d("AuthMonitoring: Started trace: $traceName")
        return trace
    }

    /**
     * Track error with Crashlytics logging and metrics.
     *
     * **T075**: Records non-fatal exception to Crashlytics with context:
     * - operation: Which auth operation failed (login, refresh, logout)
     * - error_type: Categorized error (network, credentials, server, timeout, client)
     * - network_type: WiFi/Cellular/None (from ConnectivityManager)
     * - duration_ms: How long before failure occurred
     *
     * @param exception Exception that occurred
     * @param operation Operation name (e.g., "login", "token_refresh")
     * @param context Additional context (e.g., step, server_url)
     * @param durationMs Duration before failure (optional)
     */
    fun trackError(
        exception: Exception,
        operation: String,
        context: Map<String, String> = emptyMap(),
        durationMs: Long = 0
    ) {
        // Categorize error type
        val errorType = categorizeError(exception)

        // Set Crashlytics keys
        crashlytics.setCustomKey(KEY_OPERATION, operation)
        crashlytics.setCustomKey(KEY_ERROR_TYPE, errorType)
        crashlytics.setCustomKey(KEY_DURATION_MS, durationMs)

        // Add custom context
        context.forEach { (key, value) ->
            crashlytics.setCustomKey(key, value)
        }

        // TODO: Add network type detection
        // val networkType = getNetworkType()
        // crashlytics.setCustomKey(KEY_NETWORK_TYPE, networkType)

        // Record non-fatal exception
        crashlytics.recordException(exception)

        Timber.w(
            exception,
            "AuthMonitoring: Error tracked - operation=$operation, type=$errorType, duration=${durationMs}ms"
        )

        // Update metrics
        when (operation) {
            "login" -> authMetrics.trackLoginFailure(errorType, exception.message, durationMs)
            "token_refresh" -> authMetrics.trackRefreshFailure(errorType, exception.message, durationMs)
            "logout" -> {} // Logout failures don't affect metrics counters
        }
    }

    /**
     * Track successful operation.
     *
     * @param operation Operation name
     * @param durationMs Operation duration
     */
    fun trackOperationSuccess(operation: String, durationMs: Long) {
        when (operation) {
            "login" -> authMetrics.trackLoginSuccess(durationMs)
            "token_refresh" -> authMetrics.trackRefreshSuccess(durationMs)
            "logout" -> authMetrics.trackLogout(success = true, durationMs)
        }

        Timber.d("AuthMonitoring: Success tracked - operation=$operation, duration=${durationMs}ms")
    }

    /**
     * Categorize exception into error type for metrics.
     *
     * @param exception Exception to categorize
     * @return Error type string (network, credentials, server, timeout, client, unknown)
     */
    private fun categorizeError(exception: Exception): String {
        return when (exception) {
            is UnknownHostException,
            is IOException -> AuthMetrics.ERROR_NETWORK

            is SocketTimeoutException -> AuthMetrics.ERROR_TIMEOUT

            is OidcAuthException.NetworkException -> AuthMetrics.ERROR_NETWORK
            is OidcAuthException.ServiceUnavailableException -> AuthMetrics.ERROR_SERVER
            is OidcAuthException.TokenExchangeException -> AuthMetrics.ERROR_SERVER
            is OidcAuthException.PkceVerificationException -> AuthMetrics.ERROR_CLIENT
            is OidcAuthException.InvalidCallbackException -> AuthMetrics.ERROR_CLIENT
            is OidcAuthException.RefreshTokenExpiredException -> AuthMetrics.ERROR_INVALID_TOKEN

            else -> {
                // Check exception message for hints
                val message = exception.message?.lowercase() ?: ""
                when {
                    message.contains("401") || message.contains("unauthorized") -> AuthMetrics.ERROR_CREDENTIALS
                    message.contains("5") && message.contains("server") -> AuthMetrics.ERROR_SERVER
                    message.contains("network") || message.contains("connection") -> AuthMetrics.ERROR_NETWORK
                    message.contains("timeout") -> AuthMetrics.ERROR_TIMEOUT
                    else -> AuthMetrics.ERROR_UNKNOWN
                }
            }
        }
    }

    /**
     * Check if trace duration exceeded target and log warning.
     *
     * @param traceName Trace name
     * @param durationMs Actual duration
     * @param targetMs Target duration
     */
    fun checkPerformanceTarget(traceName: String, durationMs: Long, targetMs: Long) {
        if (durationMs > targetMs) {
            Timber.w(
                "AuthMonitoring: Performance target exceeded - " +
                        "trace=$traceName, actual=${durationMs}ms, target=${targetMs}ms, " +
                        "exceeded by ${durationMs - targetMs}ms"
            )

            // Set Crashlytics breadcrumb
            crashlytics.log("PERF: $traceName exceeded target by ${durationMs - targetMs}ms")
        } else {
            Timber.d(
                "AuthMonitoring: Performance target met - " +
                        "trace=$traceName, actual=${durationMs}ms, target=${targetMs}ms"
            )
        }
    }

    /**
     * Log breadcrumb to Crashlytics for debugging.
     *
     * @param message Breadcrumb message
     */
    fun logBreadcrumb(message: String) {
        crashlytics.log(message)
        Timber.d("AuthMonitoring: Breadcrumb - $message")
    }
}
