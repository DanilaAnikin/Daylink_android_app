package com.daylink.app.analytics

import android.content.Context
import android.os.Bundle
import com.google.firebase.analytics.FirebaseAnalytics
import com.google.firebase.analytics.ktx.analytics
import com.google.firebase.analytics.ktx.logEvent
import com.google.firebase.ktx.Firebase
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import timber.log.Timber
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Tracks authentication-related metrics and reports to Firebase Analytics.
 *
 * **Features**:
 * - Login success/failure tracking with error categorization
 * - Token refresh success/failure tracking
 * - Timeout rate monitoring for all auth operations
 * - Batching: Reports metrics every 5 events or 30 seconds (whichever comes first)
 *
 * **Error Categories**:
 * - `network`: Network connectivity issues (timeout, connection refused, DNS)
 * - `credentials`: Invalid credentials (401 from auth service)
 * - `server`: Server errors (5xx responses)
 * - `timeout`: Operation exceeded 30-second timeout
 * - `client`: Client-side errors (PKCE failure, storage error)
 * - `unknown`: Unexpected errors
 *
 * **Firebase Analytics Events**:
 * - `auth_login_attempt`: User initiated login
 * - `auth_login_success`: Login completed successfully
 * - `auth_login_failure`: Login failed with error
 * - `auth_token_refresh_success`: Token refresh succeeded
 * - `auth_token_refresh_failure`: Token refresh failed
 * - `auth_logout`: User logged out
 * - `auth_timeout`: Operation timed out
 * - `auth_metrics_batch`: Aggregated metrics batch
 *
 * **Implementation** (Feature 032 - Phase 12, Task T074):
 * - T074A: Login success/failure counters by error type
 * - T074B: Token refresh tracking with error categorization
 * - T074C: Timeout rate tracking
 * - T074D: Batching and Firebase Analytics reporting
 */
@Singleton
class AuthMetrics @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val firebaseAnalytics: FirebaseAnalytics = Firebase.analytics

    // Login metrics
    private val loginAttempts = AtomicInteger(0)
    private val loginSuccesses = AtomicInteger(0)
    private val loginFailuresNetwork = AtomicInteger(0)
    private val loginFailuresCredentials = AtomicInteger(0)
    private val loginFailuresServer = AtomicInteger(0)
    private val loginFailuresTimeout = AtomicInteger(0)
    private val loginFailuresClient = AtomicInteger(0)
    private val loginFailuresUnknown = AtomicInteger(0)

    // Token refresh metrics
    private val refreshAttempts = AtomicInteger(0)
    private val refreshSuccesses = AtomicInteger(0)
    private val refreshFailuresNetwork = AtomicInteger(0)
    private val refreshFailuresInvalidToken = AtomicInteger(0)
    private val refreshFailuresServer = AtomicInteger(0)
    private val refreshFailuresTimeout = AtomicInteger(0)
    private val refreshFailuresUnknown = AtomicInteger(0)

    // Logout metrics
    private val logoutSuccesses = AtomicInteger(0)
    private val logoutFailures = AtomicInteger(0)

    // Timeout tracking
    private val totalTimeouts = AtomicInteger(0)

    // Event counter for batching
    private val eventsSinceLastBatch = AtomicInteger(0)

    // Batch reporting
    private val batchScope = CoroutineScope(Dispatchers.IO + Job())
    private var batchJob: Job? = null

    companion object {
        private const val BATCH_SIZE = 5 // Report after 5 events
        private const val BATCH_INTERVAL_MS = 30_000L // Report after 30 seconds

        // Event names
        private const val EVENT_LOGIN_ATTEMPT = "auth_login_attempt"
        private const val EVENT_LOGIN_SUCCESS = "auth_login_success"
        private const val EVENT_LOGIN_FAILURE = "auth_login_failure"
        private const val EVENT_REFRESH_SUCCESS = "auth_token_refresh_success"
        private const val EVENT_REFRESH_FAILURE = "auth_token_refresh_failure"
        private const val EVENT_LOGOUT = "auth_logout"
        private const val EVENT_TIMEOUT = "auth_timeout"
        private const val EVENT_METRICS_BATCH = "auth_metrics_batch"

        // Parameter names
        private const val PARAM_ERROR_TYPE = "error_type"
        private const val PARAM_OPERATION = "operation"
        private const val PARAM_DURATION_MS = "duration_ms"
        private const val PARAM_SUCCESS = "success"

        // Error types
        const val ERROR_NETWORK = "network"
        const val ERROR_CREDENTIALS = "credentials"
        const val ERROR_SERVER = "server"
        const val ERROR_TIMEOUT = "timeout"
        const val ERROR_CLIENT = "client"
        const val ERROR_UNKNOWN = "unknown"
        const val ERROR_INVALID_TOKEN = "invalid_token"

        // Operations
        private const val OPERATION_LOGIN = "login"
        private const val OPERATION_TOKEN_REFRESH = "token_refresh"
        private const val OPERATION_LOGOUT = "logout"
    }

    init {
        // Start periodic batch reporting
        startBatchReporting()
    }

    // ==================== Login Tracking ====================

    /**
     * Track login attempt initiated by user.
     */
    fun trackLoginAttempt() {
        loginAttempts.incrementAndGet()
        firebaseAnalytics.logEvent(EVENT_LOGIN_ATTEMPT) {
            param(PARAM_OPERATION, OPERATION_LOGIN)
        }
        Timber.d("AuthMetrics: Login attempt tracked (total: ${loginAttempts.get()})")
        checkBatchThreshold()
    }

    /**
     * Track successful login with duration.
     *
     * @param durationMs Time from login button tap to token storage completion
     */
    fun trackLoginSuccess(durationMs: Long) {
        loginSuccesses.incrementAndGet()
        firebaseAnalytics.logEvent(EVENT_LOGIN_SUCCESS) {
            param(PARAM_OPERATION, OPERATION_LOGIN)
            param(PARAM_DURATION_MS, durationMs)
            param(PARAM_SUCCESS, "true")
        }
        Timber.d("AuthMetrics: Login success tracked (duration: ${durationMs}ms, total: ${loginSuccesses.get()})")
        checkBatchThreshold()
    }

    /**
     * Track login failure with error categorization.
     *
     * @param errorType Error category (network, credentials, server, timeout, client, unknown)
     * @param errorMessage Optional error message for debugging
     * @param durationMs Duration before failure occurred
     */
    fun trackLoginFailure(errorType: String, errorMessage: String? = null, durationMs: Long = 0) {
        when (errorType) {
            ERROR_NETWORK -> loginFailuresNetwork.incrementAndGet()
            ERROR_CREDENTIALS -> loginFailuresCredentials.incrementAndGet()
            ERROR_SERVER -> loginFailuresServer.incrementAndGet()
            ERROR_TIMEOUT -> {
                loginFailuresTimeout.incrementAndGet()
                totalTimeouts.incrementAndGet()
            }
            ERROR_CLIENT -> loginFailuresClient.incrementAndGet()
            else -> loginFailuresUnknown.incrementAndGet()
        }

        firebaseAnalytics.logEvent(EVENT_LOGIN_FAILURE) {
            param(PARAM_OPERATION, OPERATION_LOGIN)
            param(PARAM_ERROR_TYPE, errorType)
            param(PARAM_DURATION_MS, durationMs)
            param(PARAM_SUCCESS, "false")
        }

        Timber.w("AuthMetrics: Login failure tracked (type: $errorType, message: $errorMessage, duration: ${durationMs}ms)")
        checkBatchThreshold()
    }

    // ==================== Token Refresh Tracking ====================

    /**
     * Track token refresh attempt.
     */
    fun trackRefreshAttempt() {
        refreshAttempts.incrementAndGet()
        Timber.d("AuthMetrics: Refresh attempt tracked (total: ${refreshAttempts.get()})")
    }

    /**
     * Track successful token refresh.
     *
     * @param durationMs Time from refresh initiation to new token storage
     */
    fun trackRefreshSuccess(durationMs: Long) {
        refreshSuccesses.incrementAndGet()
        firebaseAnalytics.logEvent(EVENT_REFRESH_SUCCESS) {
            param(PARAM_OPERATION, OPERATION_TOKEN_REFRESH)
            param(PARAM_DURATION_MS, durationMs)
            param(PARAM_SUCCESS, "true")
        }
        Timber.d("AuthMetrics: Refresh success tracked (duration: ${durationMs}ms, total: ${refreshSuccesses.get()})")
        checkBatchThreshold()
    }

    /**
     * Track token refresh failure with error categorization.
     *
     * @param errorType Error category (network, invalid_token, server, timeout, unknown)
     * @param errorMessage Optional error message
     * @param durationMs Duration before failure
     */
    fun trackRefreshFailure(errorType: String, errorMessage: String? = null, durationMs: Long = 0) {
        when (errorType) {
            ERROR_NETWORK -> refreshFailuresNetwork.incrementAndGet()
            ERROR_INVALID_TOKEN -> refreshFailuresInvalidToken.incrementAndGet()
            ERROR_SERVER -> refreshFailuresServer.incrementAndGet()
            ERROR_TIMEOUT -> {
                refreshFailuresTimeout.incrementAndGet()
                totalTimeouts.incrementAndGet()
            }
            else -> refreshFailuresUnknown.incrementAndGet()
        }

        firebaseAnalytics.logEvent(EVENT_REFRESH_FAILURE) {
            param(PARAM_OPERATION, OPERATION_TOKEN_REFRESH)
            param(PARAM_ERROR_TYPE, errorType)
            param(PARAM_DURATION_MS, durationMs)
            param(PARAM_SUCCESS, "false")
        }

        Timber.w("AuthMetrics: Refresh failure tracked (type: $errorType, message: $errorMessage, duration: ${durationMs}ms)")
        checkBatchThreshold()
    }

    // ==================== Logout Tracking ====================

    /**
     * Track logout operation.
     *
     * @param success Whether logout completed successfully
     * @param durationMs Time to complete logout
     */
    fun trackLogout(success: Boolean, durationMs: Long = 0) {
        if (success) {
            logoutSuccesses.incrementAndGet()
        } else {
            logoutFailures.incrementAndGet()
        }

        firebaseAnalytics.logEvent(EVENT_LOGOUT) {
            param(PARAM_OPERATION, OPERATION_LOGOUT)
            param(PARAM_SUCCESS, success.toString())
            param(PARAM_DURATION_MS, durationMs)
        }

        Timber.d("AuthMetrics: Logout tracked (success: $success, duration: ${durationMs}ms)")
        checkBatchThreshold()
    }

    // ==================== Timeout Tracking ====================

    /**
     * Track timeout event for any auth operation.
     *
     * @param operation Operation that timed out (login, token_refresh, logout)
     */
    fun trackTimeout(operation: String) {
        totalTimeouts.incrementAndGet()
        firebaseAnalytics.logEvent(EVENT_TIMEOUT) {
            param(PARAM_OPERATION, operation)
        }
        Timber.w("AuthMetrics: Timeout tracked for operation: $operation (total timeouts: ${totalTimeouts.get()})")
        checkBatchThreshold()
    }

    // ==================== Batching & Reporting ====================

    /**
     * Check if batch threshold reached and report if needed.
     */
    private fun checkBatchThreshold() {
        val eventCount = eventsSinceLastBatch.incrementAndGet()
        if (eventCount >= BATCH_SIZE) {
            reportBatch()
        }
    }

    /**
     * Start periodic batch reporting (every 30 seconds).
     */
    private fun startBatchReporting() {
        batchJob?.cancel()
        batchJob = batchScope.launch {
            while (true) {
                delay(BATCH_INTERVAL_MS)
                if (eventsSinceLastBatch.get() > 0) {
                    reportBatch()
                }
            }
        }
    }

    /**
     * Report aggregated metrics batch to Firebase Analytics.
     */
    private fun reportBatch() {
        val bundle = Bundle().apply {
            // Login metrics
            putInt("login_attempts", loginAttempts.get())
            putInt("login_successes", loginSuccesses.get())
            putInt("login_failures_network", loginFailuresNetwork.get())
            putInt("login_failures_credentials", loginFailuresCredentials.get())
            putInt("login_failures_server", loginFailuresServer.get())
            putInt("login_failures_timeout", loginFailuresTimeout.get())
            putInt("login_failures_client", loginFailuresClient.get())
            putInt("login_failures_unknown", loginFailuresUnknown.get())

            // Refresh metrics
            putInt("refresh_attempts", refreshAttempts.get())
            putInt("refresh_successes", refreshSuccesses.get())
            putInt("refresh_failures_network", refreshFailuresNetwork.get())
            putInt("refresh_failures_invalid_token", refreshFailuresInvalidToken.get())
            putInt("refresh_failures_server", refreshFailuresServer.get())
            putInt("refresh_failures_timeout", refreshFailuresTimeout.get())
            putInt("refresh_failures_unknown", refreshFailuresUnknown.get())

            // Logout metrics
            putInt("logout_successes", logoutSuccesses.get())
            putInt("logout_failures", logoutFailures.get())

            // Timeout metrics
            putInt("total_timeouts", totalTimeouts.get())

            // Success rates (avoid division by zero)
            val loginTotal = loginAttempts.get()
            if (loginTotal > 0) {
                putDouble("login_success_rate", loginSuccesses.get().toDouble() / loginTotal)
            }

            val refreshTotal = refreshAttempts.get()
            if (refreshTotal > 0) {
                putDouble("refresh_success_rate", refreshSuccesses.get().toDouble() / refreshTotal)
            }

            // Timeout rate
            val totalOps = loginAttempts.get() + refreshAttempts.get()
            if (totalOps > 0) {
                putDouble("timeout_rate", totalTimeouts.get().toDouble() / totalOps)
            }
        }

        firebaseAnalytics.logEvent(EVENT_METRICS_BATCH, bundle)
        eventsSinceLastBatch.set(0)

        Timber.i(
            "AuthMetrics: Batch reported - " +
                    "Login(${loginSuccesses.get()}/${loginAttempts.get()}), " +
                    "Refresh(${refreshSuccesses.get()}/${refreshAttempts.get()}), " +
                    "Timeouts(${totalTimeouts.get()})"
        )
    }

    /**
     * Reset all metrics (useful for testing).
     */
    fun reset() {
        loginAttempts.set(0)
        loginSuccesses.set(0)
        loginFailuresNetwork.set(0)
        loginFailuresCredentials.set(0)
        loginFailuresServer.set(0)
        loginFailuresTimeout.set(0)
        loginFailuresClient.set(0)
        loginFailuresUnknown.set(0)

        refreshAttempts.set(0)
        refreshSuccesses.set(0)
        refreshFailuresNetwork.set(0)
        refreshFailuresInvalidToken.set(0)
        refreshFailuresServer.set(0)
        refreshFailuresTimeout.set(0)
        refreshFailuresUnknown.set(0)

        logoutSuccesses.set(0)
        logoutFailures.set(0)
        totalTimeouts.set(0)
        eventsSinceLastBatch.set(0)

        Timber.d("AuthMetrics: All metrics reset")
    }

    /**
     * Get current metrics as map (for debugging/testing).
     */
    fun getMetrics(): Map<String, Int> = mapOf(
        "login_attempts" to loginAttempts.get(),
        "login_successes" to loginSuccesses.get(),
        "login_failures_network" to loginFailuresNetwork.get(),
        "login_failures_credentials" to loginFailuresCredentials.get(),
        "login_failures_server" to loginFailuresServer.get(),
        "login_failures_timeout" to loginFailuresTimeout.get(),
        "login_failures_client" to loginFailuresClient.get(),
        "login_failures_unknown" to loginFailuresUnknown.get(),
        "refresh_attempts" to refreshAttempts.get(),
        "refresh_successes" to refreshSuccesses.get(),
        "refresh_failures_network" to refreshFailuresNetwork.get(),
        "refresh_failures_invalid_token" to refreshFailuresInvalidToken.get(),
        "refresh_failures_server" to refreshFailuresServer.get(),
        "refresh_failures_timeout" to refreshFailuresTimeout.get(),
        "refresh_failures_unknown" to refreshFailuresUnknown.get(),
        "logout_successes" to logoutSuccesses.get(),
        "logout_failures" to logoutFailures.get(),
        "total_timeouts" to totalTimeouts.get()
    )
}
