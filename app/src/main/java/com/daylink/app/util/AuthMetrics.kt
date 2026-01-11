package com.daylink.app.util

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import com.daylink.app.network.models.AuthMethod
import com.google.firebase.analytics.FirebaseAnalytics
import com.google.firebase.analytics.ktx.analytics
import com.google.firebase.analytics.ktx.logEvent
import com.google.firebase.ktx.Firebase
import java.util.concurrent.atomic.AtomicInteger

/**
 * AuthMetrics - Authentication success rate monitoring and metrics tracking
 *
 * **Purpose**: Track authentication attempts and success rates for feature flag
 * monitoring and automatic WebView fallback (FR-051, FR-056)
 *
 * **Features**:
 * - Real-time authentication success/failure counting
 * - Success rate calculation for automatic fallback triggering
 * - Firebase Analytics integration for aggregate metrics
 * - Persistent metrics storage (survives app restarts)
 * - Configurable success rate threshold (default: 90%)
 *
 * **Automatic Fallback Logic (FR-051)**:
 * - If success rate drops below 90% (configurable), trigger WebView fallback
 * - Sample size: Minimum 100 attempts before triggering fallback
 * - Metrics reset: Every 24 hours or on manual reset
 *
 * **Firebase Analytics Events**:
 * - `auth_attempt`: Every authentication attempt
 * - `auth_success`: Successful authentication
 * - `auth_failure`: Failed authentication
 * - `auth_fallback_triggered`: Automatic fallback to WebView
 *
 * Usage:
 * ```kotlin
 * // Initialize in Application or MainActivity
 * val authMetrics = AuthMetrics.getInstance(context)
 *
 * // Record authentication attempt
 * authMetrics.recordAuthAttempt(AuthMethod.PASSWORD_ONLY, success = true)
 *
 * // Check success rate
 * val successRate = authMetrics.getSuccessRate()
 * if (successRate < 0.90 && authMetrics.getTotalAttempts() >= 100) {
 *     // Trigger fallback
 *     authMetrics.triggerWebViewFallback("success_rate_threshold")
 * }
 * ```
 *
 * @see FeatureFlagManager
 * @see AuthLogger
 * @see FirebaseAnalytics
 */
class AuthMetrics private constructor(context: Context) {

    private val prefs: SharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val analytics: FirebaseAnalytics by lazy { Firebase.analytics }

    // In-memory counters for performance
    private val successCount = AtomicInteger(prefs.getInt(KEY_SUCCESS_COUNT, 0))
    private val failureCount = AtomicInteger(prefs.getInt(KEY_FAILURE_COUNT, 0))

    companion object {
        private const val TAG = "AuthMetrics"
        private const val PREFS_NAME = "auth_metrics_prefs"

        // SharedPreferences keys
        private const val KEY_SUCCESS_COUNT = "success_count"
        private const val KEY_FAILURE_COUNT = "failure_count"
        private const val KEY_LAST_RESET_TIME = "last_reset_time"
        private const val KEY_FALLBACK_TRIGGERED = "fallback_triggered"
        private const val KEY_FALLBACK_REASON = "fallback_reason"

        // Metrics configuration
        private const val DEFAULT_SUCCESS_THRESHOLD = 0.90 // 90%
        private const val MIN_SAMPLE_SIZE = 100 // Minimum attempts before triggering fallback
        private const val METRICS_RESET_INTERVAL_MS = 24 * 60 * 60 * 1000L // 24 hours

        @Volatile
        private var INSTANCE: AuthMetrics? = null

        /**
         * Get singleton instance of AuthMetrics
         *
         * @param context Android context
         * @return AuthMetrics instance
         */
        fun getInstance(context: Context): AuthMetrics {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: AuthMetrics(context.applicationContext).also {
                    INSTANCE = it
                }
            }
        }
    }

    /**
     * Record authentication attempt
     *
     * Tracks success/failure and sends event to Firebase Analytics
     *
     * @param method Authentication method used
     * @param success Whether authentication succeeded
     * @param durationMs Optional duration in milliseconds
     */
    fun recordAuthAttempt(
        method: AuthMethod,
        success: Boolean,
        durationMs: Long? = null
    ) {
        // Update counters
        if (success) {
            successCount.incrementAndGet()
        } else {
            failureCount.incrementAndGet()
        }

        // Persist to SharedPreferences
        persistCounters()

        // Send to Firebase Analytics
        analytics.logEvent(if (success) "auth_success" else "auth_failure") {
            param("method", method.name)
            durationMs?.let { param("duration_ms", it) }
            param("success_rate", getSuccessRate())
        }

        // Also log general auth_attempt event
        analytics.logEvent("auth_attempt") {
            param("method", method.name)
            param("success", if (success) 1L else 0L)
        }

        Log.d(TAG, "Recorded auth attempt: method=$method, success=$success, total=${getTotalAttempts()}, rate=${getSuccessRate()}")

        // Check if automatic fallback should be triggered
        checkAutoFallback()
    }

    /**
     * Get current success rate
     *
     * @return Success rate as double (0.0 to 1.0), or 1.0 if no attempts
     */
    fun getSuccessRate(): Double {
        val total = getTotalAttempts()
        if (total == 0) return 1.0 // No data yet, assume success

        return successCount.get().toDouble() / total
    }

    /**
     * Get total authentication attempts
     *
     * @return Total attempts (success + failure)
     */
    fun getTotalAttempts(): Int {
        return successCount.get() + failureCount.get()
    }

    /**
     * Get successful authentication count
     *
     * @return Number of successful authentications
     */
    fun getSuccessCount(): Int {
        return successCount.get()
    }

    /**
     * Get failed authentication count
     *
     * @return Number of failed authentications
     */
    fun getFailureCount(): Int {
        return failureCount.get()
    }

    /**
     * Check if automatic fallback should be triggered
     *
     * Triggers WebView fallback if:
     * 1. Success rate < threshold (default 90%)
     * 2. Sample size >= minimum (default 100 attempts)
     * 3. Fallback not already triggered
     *
     * @param successThreshold Success rate threshold (default: 0.90)
     * @param minSampleSize Minimum sample size (default: 100)
     * @return True if fallback triggered, false otherwise
     */
    fun checkAutoFallback(
        successThreshold: Double = DEFAULT_SUCCESS_THRESHOLD,
        minSampleSize: Int = MIN_SAMPLE_SIZE
    ): Boolean {
        val total = getTotalAttempts()
        val successRate = getSuccessRate()
        val alreadyTriggered = prefs.getBoolean(KEY_FALLBACK_TRIGGERED, false)

        if (alreadyTriggered) {
            Log.d(TAG, "Fallback already triggered, skipping check")
            return false
        }

        if (total < minSampleSize) {
            Log.d(TAG, "Insufficient sample size: $total < $minSampleSize")
            return false
        }

        if (successRate < successThreshold) {
            Log.w(TAG, "Success rate ($successRate) below threshold ($successThreshold), triggering fallback")
            triggerWebViewFallback("success_rate_threshold")
            return true
        }

        return false
    }

    /**
     * Trigger WebView fallback
     *
     * Marks fallback as triggered and sends analytics event
     *
     * @param reason Reason for fallback (e.g., "success_rate_threshold", "manual")
     */
    fun triggerWebViewFallback(reason: String) {
        Log.w(TAG, "Triggering WebView fallback: reason=$reason")

        // Mark fallback as triggered
        prefs.edit()
            .putBoolean(KEY_FALLBACK_TRIGGERED, true)
            .putString(KEY_FALLBACK_REASON, reason)
            .apply()

        // Send analytics event
        analytics.logEvent("auth_fallback_triggered") {
            param("reason", reason)
            param("success_rate", getSuccessRate())
            param("total_attempts", getTotalAttempts().toLong())
            param("success_count", getSuccessCount().toLong())
            param("failure_count", getFailureCount().toLong())
        }

        // Log to AuthLogger for Crashlytics
        AuthLogger.logFeatureFlagChange(nativeAuthEnabled = false, reason = reason)
    }

    /**
     * Check if WebView fallback has been triggered
     *
     * @return True if fallback triggered, false otherwise
     */
    fun isFallbackTriggered(): Boolean {
        return prefs.getBoolean(KEY_FALLBACK_TRIGGERED, false)
    }

    /**
     * Get fallback trigger reason
     *
     * @return Reason string if fallback triggered, null otherwise
     */
    fun getFallbackReason(): String? {
        return prefs.getString(KEY_FALLBACK_REASON, null)
    }

    /**
     * Reset metrics counters
     *
     * Clears success/failure counts and fallback status
     *
     * @param resetFallback Whether to reset fallback trigger status (default: false)
     */
    fun resetMetrics(resetFallback: Boolean = false) {
        Log.i(TAG, "Resetting metrics: resetFallback=$resetFallback")

        successCount.set(0)
        failureCount.set(0)

        prefs.edit()
            .putInt(KEY_SUCCESS_COUNT, 0)
            .putInt(KEY_FAILURE_COUNT, 0)
            .putLong(KEY_LAST_RESET_TIME, System.currentTimeMillis())
            .apply {
                if (resetFallback) {
                    remove(KEY_FALLBACK_TRIGGERED)
                    remove(KEY_FALLBACK_REASON)
                }
            }
            .apply()

        // Send analytics event
        analytics.logEvent("auth_metrics_reset") {
            param("reset_fallback", if (resetFallback) 1L else 0L)
        }
    }

    /**
     * Check if metrics should be automatically reset (24 hour interval)
     *
     * Automatically resets metrics every 24 hours to prevent stale data
     *
     * @return True if reset performed, false otherwise
     */
    fun checkAutoReset(): Boolean {
        val lastResetTime = prefs.getLong(KEY_LAST_RESET_TIME, 0)
        val timeSinceReset = System.currentTimeMillis() - lastResetTime

        if (timeSinceReset >= METRICS_RESET_INTERVAL_MS) {
            Log.i(TAG, "Auto-resetting metrics after 24 hours")
            resetMetrics(resetFallback = false) // Don't reset fallback status
            return true
        }

        return false
    }

    /**
     * Get metrics summary for debugging
     *
     * @return Map of metric key-value pairs
     */
    fun getMetricsSummary(): Map<String, Any> {
        return mapOf(
            "success_count" to getSuccessCount(),
            "failure_count" to getFailureCount(),
            "total_attempts" to getTotalAttempts(),
            "success_rate" to getSuccessRate(),
            "fallback_triggered" to isFallbackTriggered(),
            "fallback_reason" to (getFallbackReason() ?: "N/A"),
            "last_reset_time" to prefs.getLong(KEY_LAST_RESET_TIME, 0)
        )
    }

    /**
     * Persist counters to SharedPreferences
     *
     * Called after each auth attempt to ensure data persists across app restarts
     */
    private fun persistCounters() {
        prefs.edit()
            .putInt(KEY_SUCCESS_COUNT, successCount.get())
            .putInt(KEY_FAILURE_COUNT, failureCount.get())
            .apply()
    }

    /**
     * Log metrics summary to Logcat
     *
     * Useful for debugging metrics tracking
     */
    fun logMetricsSummary() {
        val summary = getMetricsSummary()
        Log.i(TAG, "Auth Metrics Summary: $summary")
    }
}

/**
 * Extension functions for easier metrics tracking
 */

/**
 * Record authentication result from Result<T> wrapper
 *
 * Example:
 * ```kotlin
 * val result = authRepository.login(loginRequest)
 * result.trackAuthMetrics(context, AuthMethod.PASSWORD_ONLY)
 * ```
 */
fun <T> Result<T>.trackAuthMetrics(
    context: Context,
    method: AuthMethod,
    durationMs: Long? = null
) {
    val authMetrics = AuthMetrics.getInstance(context)
    authMetrics.recordAuthAttempt(method, success = isSuccess, durationMs = durationMs)
}

/**
 * Execute authentication with automatic metrics tracking
 *
 * Example:
 * ```kotlin
 * val result = withAuthMetricsTracking(context, AuthMethod.PASSWORD_ONLY) {
 *     authRepository.login(loginRequest)
 * }
 * ```
 */
inline fun <T> withAuthMetricsTracking(
    context: Context,
    method: AuthMethod,
    crossinline block: () -> Result<T>
): Result<T> {
    val startTime = System.currentTimeMillis()
    val authMetrics = AuthMetrics.getInstance(context)

    return try {
        val result = block()
        val duration = System.currentTimeMillis() - startTime

        authMetrics.recordAuthAttempt(method, success = result.isSuccess, durationMs = duration)
        return result
    } catch (e: Exception) {
        val duration = System.currentTimeMillis() - startTime
        authMetrics.recordAuthAttempt(method, success = false, durationMs = duration)
        return Result.failure(e)
    }
}
