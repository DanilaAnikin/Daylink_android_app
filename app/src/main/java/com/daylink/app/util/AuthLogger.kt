package com.daylink.app.util

import android.util.Log
import com.daylink.app.network.models.AuthMethod
import com.daylink.app.ui.screens.auth.ErrorType
import com.google.firebase.crashlytics.FirebaseCrashlytics
import java.util.concurrent.TimeUnit

/**
 * AuthLogger - Structured logging for authentication events
 *
 * **Purpose**: Centralized, structured logging for all authentication operations
 * with Firebase Crashlytics integration for production monitoring (FR-052-FR-056)
 *
 * **Features**:
 * - Structured log format with consistent fields (operation, method, duration, error_type)
 * - Automatic PII redaction (passwords, tokens never logged)
 * - Firebase Crashlytics integration for error aggregation
 * - Performance metric tracking (slow operations logged separately)
 * - Custom keys for better Crashlytics filtering and analysis
 *
 * **Log Levels**:
 * - DEBUG: Routine operations (auth config check, OTP request)
 * - INFO: Successful authentication events
 * - WARN: Non-critical issues (timeouts, retries)
 * - ERROR: Authentication failures, critical errors
 *
 * **Security**:
 * - NEVER logs passwords, tokens, or OTP codes
 * - Only logs email addresses (non-sensitive identifier)
 * - Error messages sanitized to avoid leaking sensitive info
 *
 * Usage:
 * ```kotlin
 * // Success logging
 * AuthLogger.logAuthSuccess(AuthMethod.PASSWORD_ONLY, durationMs = 1250)
 *
 * // Failure logging
 * AuthLogger.logAuthFailure(AuthMethod.OTP_ONLY, ErrorType.INVALID_CREDENTIALS, timestamp = System.currentTimeMillis())
 *
 * // Performance monitoring
 * AuthLogger.logPerformanceMetric("token_refresh", latencyMs = 850)
 *
 * // Timeout tracking
 * AuthLogger.logTimeout("/auth/refresh", durationMs = 15000)
 * ```
 *
 * @see FirebaseCrashlytics
 * @see com.daylink.app.network.models.AuthMethod
 * @see com.daylink.app.ui.screens.auth.ErrorType
 */
object AuthLogger {
    private const val TAG = "AuthLogger"
    private val crashlytics: FirebaseCrashlytics by lazy { FirebaseCrashlytics.getInstance() }

    // Performance thresholds (FR-027, FR-055)
    private const val TOKEN_VALIDATION_THRESHOLD_MS = 3000L // 3 seconds
    private const val AUTH_API_THRESHOLD_MS = 5000L // 5 seconds
    private const val TOKEN_REFRESH_THRESHOLD_MS = 2000L // 2 seconds

    /**
     * Log successful authentication event
     *
     * Records authentication success with method and duration for monitoring
     *
     * @param method Authentication method used (PASSWORD_ONLY, OTP_ONLY, etc.)
     * @param durationMs Time taken for authentication in milliseconds
     * @param email User email (optional, for correlation analysis)
     */
    fun logAuthSuccess(
        method: AuthMethod,
        durationMs: Long,
        email: String? = null
    ) {
        val logMessage = buildLogMessage(
            operation = "AUTH_SUCCESS",
            method = method.name,
            duration = durationMs,
            email = email
        )

        Log.i(TAG, logMessage)

        // Send to Crashlytics for aggregation
        crashlytics.log(logMessage)
        crashlytics.setCustomKey("auth_method", method.name)
        crashlytics.setCustomKey("auth_duration_ms", durationMs)

        // Flag slow authentication
        if (durationMs > AUTH_API_THRESHOLD_MS) {
            logSlowOperation("authentication", durationMs, AUTH_API_THRESHOLD_MS)
        }
    }

    /**
     * Log authentication failure event
     *
     * Records authentication failure with method, error type, and timestamp
     *
     * @param method Authentication method attempted
     * @param errorType Type of error encountered (NETWORK_ERROR, INVALID_CREDENTIALS, etc.)
     * @param timestamp When the failure occurred (default: current time)
     * @param email User email (optional)
     * @param additionalContext Additional context for debugging (sanitized)
     */
    fun logAuthFailure(
        method: AuthMethod,
        errorType: ErrorType,
        timestamp: Long = System.currentTimeMillis(),
        email: String? = null,
        additionalContext: String? = null
    ) {
        val logMessage = buildLogMessage(
            operation = "AUTH_FAILURE",
            method = method.name,
            errorType = errorType.name,
            timestamp = timestamp,
            email = email,
            additionalContext = additionalContext
        )

        Log.e(TAG, logMessage)

        // Send to Crashlytics for aggregation and alerting
        crashlytics.log(logMessage)
        crashlytics.setCustomKey("auth_method", method.name)
        crashlytics.setCustomKey("error_type", errorType.name)
        crashlytics.setCustomKey("error_timestamp", timestamp)

        // Record non-fatal exception for Crashlytics reporting
        crashlytics.recordException(AuthenticationException(errorType, method, additionalContext))
    }

    /**
     * Log performance metric for authentication operations
     *
     * Tracks operation latency for performance monitoring (FR-055)
     *
     * @param operation Operation name (e.g., "token_validation", "otp_request")
     * @param latencyMs Operation latency in milliseconds
     * @param threshold Optional threshold in milliseconds (logs warning if exceeded)
     */
    fun logPerformanceMetric(
        operation: String,
        latencyMs: Long,
        threshold: Long? = null
    ) {
        val logMessage = "PERFORMANCE|operation=$operation|latency=${latencyMs}ms"

        if (threshold != null && latencyMs > threshold) {
            Log.w(TAG, "$logMessage (exceeded threshold: ${threshold}ms)")
            logSlowOperation(operation, latencyMs, threshold)
        } else {
            Log.d(TAG, logMessage)
        }

        // Send to Crashlytics for aggregation
        crashlytics.log(logMessage)
        crashlytics.setCustomKey("performance_operation", operation)
        crashlytics.setCustomKey("performance_latency_ms", latencyMs)
    }

    /**
     * Log API timeout event
     *
     * Records timeout with endpoint and duration for debugging
     *
     * @param endpoint API endpoint that timed out (e.g., "/auth/refresh")
     * @param durationMs Time taken before timeout in milliseconds
     */
    fun logTimeout(
        endpoint: String,
        durationMs: Long
    ) {
        val logMessage = "AUTH_TIMEOUT|endpoint=$endpoint|duration=${durationMs}ms"

        Log.w(TAG, logMessage)

        // Send to Crashlytics
        crashlytics.log(logMessage)
        crashlytics.setCustomKey("timeout_endpoint", endpoint)
        crashlytics.setCustomKey("timeout_duration_ms", durationMs)

        // Record exception for alerting
        crashlytics.recordException(
            TimeoutException("Auth timeout: $endpoint after ${durationMs}ms")
        )
    }

    /**
     * Log OTP request event
     *
     * Records OTP request with delivery method and cooldown
     *
     * @param email User email
     * @param deliveryMethod Delivery method (email/SMS)
     * @param cooldownSeconds Cooldown remaining before next request
     */
    fun logOtpRequest(
        email: String,
        deliveryMethod: String,
        cooldownSeconds: Int
    ) {
        val logMessage = "OTP_REQUEST|email=${sanitizeEmail(email)}|delivery=$deliveryMethod|cooldown=${cooldownSeconds}s"

        Log.d(TAG, logMessage)
        crashlytics.log(logMessage)
    }

    /**
     * Log OTP verification attempt
     *
     * Records OTP verification with remaining attempts
     *
     * @param email User email
     * @param success Whether verification succeeded
     * @param remainingAttempts Attempts remaining (if failed)
     */
    fun logOtpVerification(
        email: String,
        success: Boolean,
        remainingAttempts: Int? = null
    ) {
        val logMessage = "OTP_VERIFY|email=${sanitizeEmail(email)}|success=$success|remaining_attempts=${remainingAttempts ?: "N/A"}"

        if (success) {
            Log.i(TAG, logMessage)
        } else {
            Log.w(TAG, logMessage)
        }

        crashlytics.log(logMessage)
        crashlytics.setCustomKey("otp_verification_success", success)
        remainingAttempts?.let { crashlytics.setCustomKey("otp_remaining_attempts", it) }
    }

    /**
     * Log token refresh event
     *
     * Records token refresh with success status and duration
     *
     * @param success Whether refresh succeeded
     * @param durationMs Duration of refresh operation
     * @param reason Reason for refresh (e.g., "proactive", "401_response")
     */
    fun logTokenRefresh(
        success: Boolean,
        durationMs: Long,
        reason: String = "proactive"
    ) {
        val logMessage = "TOKEN_REFRESH|success=$success|duration=${durationMs}ms|reason=$reason"

        if (success) {
            Log.i(TAG, logMessage)
        } else {
            Log.w(TAG, logMessage)
        }

        crashlytics.log(logMessage)
        crashlytics.setCustomKey("token_refresh_success", success)
        crashlytics.setCustomKey("token_refresh_duration_ms", durationMs)

        // Flag slow token refresh
        if (success && durationMs > TOKEN_REFRESH_THRESHOLD_MS) {
            logSlowOperation("token_refresh", durationMs, TOKEN_REFRESH_THRESHOLD_MS)
        }
    }

    /**
     * Log account lockout event
     *
     * Records account lockout with lockout duration and reason
     *
     * @param email User email
     * @param lockoutUntil Timestamp when lockout expires
     * @param failedAttempts Number of failed attempts that triggered lockout
     */
    fun logAccountLockout(
        email: String,
        lockoutUntil: Long,
        failedAttempts: Int
    ) {
        val lockoutDurationMin = TimeUnit.MILLISECONDS.toMinutes(lockoutUntil - System.currentTimeMillis())
        val logMessage = "ACCOUNT_LOCKOUT|email=${sanitizeEmail(email)}|lockout_minutes=$lockoutDurationMin|failed_attempts=$failedAttempts"

        Log.w(TAG, logMessage)

        crashlytics.log(logMessage)
        crashlytics.setCustomKey("lockout_failed_attempts", failedAttempts)
        crashlytics.recordException(AccountLockoutException(email, failedAttempts))
    }

    /**
     * Log feature flag change
     *
     * Records feature flag toggle for native auth
     *
     * @param nativeAuthEnabled Whether native auth is enabled
     * @param reason Reason for toggle (e.g., "manual", "automatic_fallback")
     */
    fun logFeatureFlagChange(
        nativeAuthEnabled: Boolean,
        reason: String
    ) {
        val logMessage = "FEATURE_FLAG|native_auth_enabled=$nativeAuthEnabled|reason=$reason"

        Log.i(TAG, logMessage)
        crashlytics.log(logMessage)
        crashlytics.setCustomKey("native_auth_enabled", nativeAuthEnabled)
    }

    // ========== Private Helper Methods ==========

    /**
     * Build structured log message with consistent format
     */
    private fun buildLogMessage(
        operation: String,
        method: String? = null,
        duration: Long? = null,
        errorType: String? = null,
        timestamp: Long? = null,
        email: String? = null,
        additionalContext: String? = null
    ): String {
        val parts = mutableListOf<String>()
        parts.add(operation)
        method?.let { parts.add("method=$it") }
        duration?.let { parts.add("duration=${it}ms") }
        errorType?.let { parts.add("error=$it") }
        timestamp?.let { parts.add("timestamp=$it") }
        email?.let { parts.add("email=${sanitizeEmail(it)}") }
        additionalContext?.let { parts.add("context=${sanitize(it)}") }

        return parts.joinToString("|")
    }

    /**
     * Log slow operation warning
     */
    private fun logSlowOperation(
        operation: String,
        actualDurationMs: Long,
        thresholdMs: Long
    ) {
        val logMessage = "SLOW_AUTH|operation=$operation|actual=${actualDurationMs}ms|threshold=${thresholdMs}ms"

        Log.w(TAG, logMessage)
        crashlytics.log(logMessage)
        crashlytics.setCustomKey("slow_operation", operation)
        crashlytics.setCustomKey("slow_operation_duration_ms", actualDurationMs)
    }

    /**
     * Sanitize email for logging (keep domain, mask username)
     *
     * Example: test@example.com → t***@example.com
     */
    private fun sanitizeEmail(email: String): String {
        val parts = email.split("@")
        if (parts.size != 2) return "invalid_email"

        val username = parts[0]
        val domain = parts[1]

        val masked = if (username.length > 2) {
            "${username.first()}***"
        } else {
            "***"
        }

        return "$masked@$domain"
    }

    /**
     * Sanitize generic strings for logging (remove potential PII)
     */
    private fun sanitize(input: String): String {
        // Remove anything that looks like tokens, passwords, or codes
        return input
            .replace(Regex("""ey[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+"""), "[REDACTED_TOKEN]")
            .replace(Regex("""\b\d{6}\b"""), "[REDACTED_OTP]")
            .take(200) // Limit length
    }

    // ========== Custom Exceptions for Crashlytics ==========

    /**
     * Custom exception for authentication failures
     */
    private class AuthenticationException(
        val errorType: ErrorType,
        val method: AuthMethod,
        additionalContext: String?
    ) : Exception("Auth failed: $errorType via $method${additionalContext?.let { " ($it)" } ?: ""}")

    /**
     * Custom exception for account lockout
     */
    private class AccountLockoutException(
        email: String,
        failedAttempts: Int
    ) : Exception("Account locked for ${sanitizeEmail(email)} after $failedAttempts failed attempts")

    /**
     * Custom exception for timeouts
     */
    private class TimeoutException(message: String) : Exception(message)
}

/**
 * Extension functions for easier logging
 */

/**
 * Log authentication operation with automatic timing
 *
 * Example:
 * ```kotlin
 * val result = withAuthLogging(AuthMethod.PASSWORD_ONLY, "test@example.com") {
 *     authRepository.login(loginRequest)
 * }
 * ```
 */
suspend inline fun <T> withAuthLogging(
    method: AuthMethod,
    email: String? = null,
    crossinline block: suspend () -> Result<T>
): Result<T> {
    val startTime = System.currentTimeMillis()

    return try {
        val result = block()
        val duration = System.currentTimeMillis() - startTime

        if (result.isSuccess) {
            AuthLogger.logAuthSuccess(method, duration, email)
        } else {
            val exception = result.exceptionOrNull()
            val errorType = exception?.let {
                // Map exception to ErrorType
                ErrorType.UNKNOWN_ERROR // Default, should be properly mapped
            } ?: ErrorType.UNKNOWN_ERROR

            AuthLogger.logAuthFailure(method, errorType, email = email)
        }

        result
    } catch (e: Exception) {
        val duration = System.currentTimeMillis() - startTime
        AuthLogger.logAuthFailure(
            method,
            ErrorType.UNKNOWN_ERROR,
            email = email,
            additionalContext = e.message
        )
        return Result.failure(e)
    }
}

/**
 * Log performance metric with automatic timing
 *
 * Example:
 * ```kotlin
 * withPerformanceLogging("token_validation", threshold = 3000) {
 *     tokenStorage.validateToken()
 * }
 * ```
 */
inline fun <T> withPerformanceLogging(
    operation: String,
    threshold: Long? = null,
    block: () -> T
): T {
    val startTime = System.currentTimeMillis()
    return try {
        block()
    } finally {
        val latency = System.currentTimeMillis() - startTime
        AuthLogger.logPerformanceMetric(operation, latency, threshold)
    }
}
