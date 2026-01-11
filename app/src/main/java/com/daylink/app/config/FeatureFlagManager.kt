package com.daylink.app.config

import android.content.Context
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.google.firebase.remoteconfig.FirebaseRemoteConfigSettings
import kotlinx.coroutines.tasks.await
import timber.log.Timber

/**
 * FeatureFlagManager - T039
 *
 * Manages feature flags using Firebase Remote Config.
 * Enables/disables features dynamically without app updates.
 *
 * Features:
 * - Firebase Remote Config integration
 * - Default flag values for offline/fallback
 * - Automatic flag fetching and activation
 * - Listener interface for flag changes
 * - Automatic fallback for high failure rates
 *
 * Key Flags:
 * - native_auth_enabled: Enable/disable native authentication
 * - native_auth_failure_threshold: Failure rate threshold (default: 10%)
 * - webview_auth_enabled: Enable/disable WebView authentication
 *
 * Usage:
 * ```
 * val flagManager = FeatureFlagManager.getInstance(context)
 * val isNativeAuthEnabled = flagManager.isNativeAuthEnabled()
 * ```
 */
class FeatureFlagManager private constructor(context: Context) {

    private val remoteConfig: FirebaseRemoteConfig = FirebaseRemoteConfig.getInstance()
    private val listeners = mutableListOf<FeatureFlagListener>()
    
    // Metrics tracking for automatic fallback
    private var authAttemptCount = 0
    private var authFailureCount = 0

    init {
        // Configure Remote Config
        val configSettings = FirebaseRemoteConfigSettings.Builder()
            .setMinimumFetchIntervalInSeconds(FETCH_INTERVAL_SECONDS)
            .build()
        
        remoteConfig.setConfigSettingsAsync(configSettings)
        
        // Set default values
        remoteConfig.setDefaultsAsync(getDefaultFlags())
        
        Timber.d("FeatureFlagManager initialized")
    }

    /**
     * Fetch and activate latest feature flags from Firebase
     * 
     * @return Boolean indicating success
     */
    suspend fun fetchAndActivate(): Boolean {
        return try {
            val result = remoteConfig.fetchAndActivate().await()
            Timber.i("Feature flags fetched and activated: $result")
            
            // Notify listeners of flag changes
            notifyListeners()
            
            result
        } catch (e: Exception) {
            Timber.e(e, "Failed to fetch feature flags")
            false
        }
    }

    /**
     * Check if native authentication is enabled
     * 
     * Considers:
     * 1. Firebase Remote Config flag
     * 2. Automatic fallback based on failure rate
     * 
     * @return Boolean indicating if native auth should be used
     */
    fun isNativeAuthEnabled(): Boolean {
        // Check Remote Config flag
        val remoteConfigEnabled = remoteConfig.getBoolean(FLAG_NATIVE_AUTH_ENABLED)
        
        // Check if automatic fallback triggered
        val failureRate = calculateFailureRate()
        val failureThreshold = remoteConfig.getDouble(FLAG_NATIVE_AUTH_FAILURE_THRESHOLD)
        
        val automaticFallbackTriggered = failureRate > failureThreshold && authAttemptCount >= MIN_ATTEMPTS_FOR_FALLBACK
        
        if (automaticFallbackTriggered) {
            Timber.w("Automatic fallback triggered: failure rate $failureRate > threshold $failureThreshold")
        }
        
        return remoteConfigEnabled && !automaticFallbackTriggered
    }

    /**
     * Check if WebView authentication is enabled (fallback)
     * 
     * @return Boolean indicating if WebView auth should be available
     */
    fun isWebViewAuthEnabled(): Boolean {
        return remoteConfig.getBoolean(FLAG_WEBVIEW_AUTH_ENABLED)
    }

    /**
     * Get native auth failure threshold (0.0 - 1.0)
     * 
     * @return Double representing failure rate threshold (e.g., 0.10 = 10%)
     */
    fun getNativeAuthFailureThreshold(): Double {
        return remoteConfig.getDouble(FLAG_NATIVE_AUTH_FAILURE_THRESHOLD)
    }

    /**
     * Record authentication attempt for failure rate tracking
     * 
     * @param success Whether authentication succeeded
     */
    fun recordAuthAttempt(success: Boolean) {
        authAttemptCount++
        if (!success) {
            authFailureCount++
        }
        
        val failureRate = calculateFailureRate()
        Timber.d("Auth attempt recorded: success=$success, total=$authAttemptCount, failures=$authFailureCount, rate=$failureRate")
        
        // Check if fallback should be triggered
        if (failureRate > getNativeAuthFailureThreshold() && authAttemptCount >= MIN_ATTEMPTS_FOR_FALLBACK) {
            Timber.w("Native auth failure rate exceeded threshold, fallback recommended")
            notifyListeners()
        }
    }

    /**
     * Reset authentication metrics
     * Useful for testing or after app restart
     */
    fun resetAuthMetrics() {
        authAttemptCount = 0
        authFailureCount = 0
        Timber.d("Auth metrics reset")
    }

    /**
     * Calculate current authentication failure rate
     * 
     * @return Double representing failure rate (0.0 - 1.0)
     */
    private fun calculateFailureRate(): Double {
        return if (authAttemptCount == 0) {
            0.0
        } else {
            authFailureCount.toDouble() / authAttemptCount.toDouble()
        }
    }

    /**
     * Add listener for feature flag changes
     * 
     * @param listener FeatureFlagListener to notify
     */
    fun addListener(listener: FeatureFlagListener) {
        if (!listeners.contains(listener)) {
            listeners.add(listener)
            Timber.d("Feature flag listener added")
        }
    }

    /**
     * Remove listener
     * 
     * @param listener FeatureFlagListener to remove
     */
    fun removeListener(listener: FeatureFlagListener) {
        listeners.remove(listener)
        Timber.d("Feature flag listener removed")
    }

    /**
     * Notify all listeners of flag changes
     */
    private fun notifyListeners() {
        listeners.forEach { listener ->
            listener.onFlagsChanged()
        }
    }

    /**
     * Get all current flag values (for debugging)
     * 
     * @return Map of flag names to values
     */
    fun getAllFlags(): Map<String, Any> {
        return mapOf(
            FLAG_NATIVE_AUTH_ENABLED to isNativeAuthEnabled(),
            FLAG_WEBVIEW_AUTH_ENABLED to isWebViewAuthEnabled(),
            FLAG_NATIVE_AUTH_FAILURE_THRESHOLD to getNativeAuthFailureThreshold(),
            "auth_attempt_count" to authAttemptCount,
            "auth_failure_count" to authFailureCount,
            "failure_rate" to calculateFailureRate()
        )
    }

    companion object {
        // Feature flag keys
        private const val FLAG_NATIVE_AUTH_ENABLED = "native_auth_enabled"
        private const val FLAG_WEBVIEW_AUTH_ENABLED = "webview_auth_enabled"
        private const val FLAG_NATIVE_AUTH_FAILURE_THRESHOLD = "native_auth_failure_threshold"
        
        // Configuration
        private const val FETCH_INTERVAL_SECONDS = 3600L // 1 hour
        private const val MIN_ATTEMPTS_FOR_FALLBACK = 10 // Minimum attempts before considering fallback
        
        // Singleton instance
        @Volatile
        private var instance: FeatureFlagManager? = null

        /**
         * Get singleton instance of FeatureFlagManager
         * 
         * @param context Application context
         * @return FeatureFlagManager instance
         */
        fun getInstance(context: Context): FeatureFlagManager {
            return instance ?: synchronized(this) {
                instance ?: FeatureFlagManager(context.applicationContext).also {
                    instance = it
                }
            }
        }

        /**
         * Default flag values (used when Remote Config unavailable)
         *
         * @return Map of default flag values
         */
        private fun getDefaultFlags(): Map<String, Any> {
            return mapOf(
                FLAG_NATIVE_AUTH_ENABLED to true, // Enabled by default for native authentication
                FLAG_WEBVIEW_AUTH_ENABLED to true, // WebView always available as fallback
                FLAG_NATIVE_AUTH_FAILURE_THRESHOLD to 0.10 // 10% failure rate threshold
            )
        }
    }
}

/**
 * Listener interface for feature flag changes
 */
interface FeatureFlagListener {
    /**
     * Called when feature flags are updated
     */
    fun onFlagsChanged()
}
