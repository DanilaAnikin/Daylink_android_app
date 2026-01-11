/**
 * ServerConfigChangeListener.kt - Server Configuration Change Monitor
 *
 * Part of Android Native Refactoring (Feature 017) implementing dynamic server URL
 * configuration with automatic token validation. Monitors ServerConfiguration changes
 * via Flow and validates JWT tokens against new backend URLs.
 *
 * **Architecture Layer**: Service Layer - Configuration Change Monitoring
 * **Service Type**: Singleton Business Logic Component (Hilt-injected)
 * **Lifecycle**: Started manually, runs until stopped or coroutine scope canceled
 *
 * **Key Responsibilities**:
 * - Monitor ServerConfiguration.backendUrl changes via Flow (T029)
 * - Detect backend URL changes and trigger token validation (FR-007c)
 * - Preserve authentication tokens when backend changes (FR-007b)
 * - Prompt re-authentication if token invalid with new backend
 * - Launch AuthWebViewActivity for re-auth flow
 *
 * **Token Validation Flow**:
 * 1. ServerConfigRepository emits new ServerConfiguration
 * 2. Compare newBackendUrl with lastBackendUrl
 * 3. If changed → validate token against new backend
 * 4. TokenValidator.validateToken() checks with new URL
 * 5. If valid → continue normally
 * 6. If invalid/expired → launch AuthWebViewActivity
 * 7. If network error → allow continuation (user may be testing unreachable URL)
 *
 * **Token Preservation**:
 * Token remains in SecureTokenStorage during backend URL change. Only validation
 * status changes - token data preserved for re-auth convenience.
 *
 * **Re-Authentication Prompt**:
 * Launches AuthWebViewActivity with NEW_TASK + CLEAR_TOP flags when token invalid.
 * User can re-authenticate with new backend without losing stored token.
 *
 * **Thread Safety**: Uses CoroutineScope for Flow collection on Dispatchers.IO
 *
 * @since 2025-01-14 (Phase 3 - T029)
 * @see ServerConfigRepository
 * @see TokenValidator
 * @see SecureTokenStorage
 * @see AuthWebViewActivity
 */
package com.daylink.app.service

import android.content.Context
import android.content.Intent
import android.util.Log
import com.daylink.app.data.auth.SecureTokenStorage
import com.daylink.app.data.auth.TokenValidator
import com.daylink.app.data.auth.ValidationResult
import com.daylink.app.data.config.ServerConfiguration
import com.daylink.app.repository.ServerConfigRepository
import com.daylink.app.ui.auth.AuthWebViewActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * ServerConfigChangeListener - Monitors server configuration and validates tokens on change
 *
 * Observes ServerConfiguration Flow and automatically validates authentication tokens
 * when backend URL changes, prompting re-auth if needed.
 *
 * Features:
 * - Observes ServerConfiguration changes via Flow
 * - Detects backend URL changes
 * - Automatically validates token against new backend
 * - Prompts re-authentication if token invalid
 * - Non-blocking background operation
 *
 * Usage:
 * ```kotlin
 * val listener = ServerConfigChangeListener(context, repository, scope)
 * listener.startListening()
 * ```
 */
@Singleton
class ServerConfigChangeListener @Inject constructor(
    private val context: Context,
    private val serverConfigRepository: ServerConfigRepository
) {
    private val TAG = "ServerConfigChangeListener"

    private var isListening = false
    private var lastBackendUrl: String? = null

    /**
     * Start listening for configuration changes (T029)
     *
     * @param scope CoroutineScope for launching coroutines
     */
    fun startListening(scope: CoroutineScope) {
        if (isListening) {
            Log.w(TAG, "Already listening for configuration changes")
            return
        }

        isListening = true
        Log.i(TAG, "Starting configuration change listener")

        scope.launch {
            try {
                // Initialize with current backend URL
                val currentConfig = serverConfigRepository.getCurrentConfiguration().getOrNull()
                lastBackendUrl = currentConfig?.backendUrl

                // Observe configuration changes
                serverConfigRepository.observeConfiguration().collectLatest { newConfig ->
                    handleConfigurationChange(newConfig)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error in configuration change listener", e)
                isListening = false
            }
        }
    }

    /**
     * Stop listening for configuration changes
     */
    fun stopListening() {
        isListening = false
        Log.i(TAG, "Stopped configuration change listener")
    }

    /**
     * Handle configuration change (T029)
     *
     * Detects if backend URL changed and triggers token validation.
     *
     * @param newConfig New server configuration
     */
    private suspend fun handleConfigurationChange(newConfig: ServerConfiguration) {
        val newBackendUrl = newConfig.backendUrl

        // Check if backend URL changed
        if (lastBackendUrl != null && lastBackendUrl != newBackendUrl) {
            Log.i(TAG, "Backend URL changed: $lastBackendUrl -> $newBackendUrl")

            // Update last known URL
            lastBackendUrl = newBackendUrl

            // Trigger token validation (FR-007c)
            validateTokenAgainstNewBackend(newBackendUrl)
        } else if (lastBackendUrl == null) {
            // First initialization
            lastBackendUrl = newBackendUrl
            Log.d(TAG, "Initialized with backend URL: $newBackendUrl")
        }
    }

    /**
     * Validate token against new backend URL (FR-007c)
     *
     * Flow:
     * 1. Get stored token
     * 2. Validate against new backend URL
     * 3. If invalid/expired -> prompt re-authentication
     * 4. If valid -> continue normally
     *
     * @param newBackendUrl New backend URL to validate against
     */
    private suspend fun validateTokenAgainstNewBackend(newBackendUrl: String) {
        Log.i(TAG, "Validating token against new backend: $newBackendUrl")

        try {
            val tokenStorage = SecureTokenStorage(context)
            val tokenValidator = TokenValidator(context, tokenStorage)

            // Check if token exists
            if (!tokenStorage.hasToken()) {
                Log.d(TAG, "No token to validate, skipping")
                return
            }

            // Validate token
            when (val result = tokenValidator.validateToken()) {
                is ValidationResult.Valid -> {
                    Log.i(TAG, "Token valid with new backend URL")
                }

                is ValidationResult.NoToken,
                is ValidationResult.Expired,
                is ValidationResult.Invalid,
                is ValidationResult.Revoked -> {
                    Log.w(TAG, "Token invalid with new backend: ${result.javaClass.simpleName}")
                    promptReAuthentication()
                }

                is ValidationResult.NetworkError -> {
                    Log.w(TAG, "Network error validating token: ${result.message}")
                    // Don't prompt re-auth on network error, let user continue
                    // They may be testing an unreachable URL intentionally
                }
            }

        } catch (e: Exception) {
            Log.e(TAG, "Error validating token against new backend", e)
        }
    }

    /**
     * Prompt user to re-authenticate (T029)
     *
     * Launches AuthWebViewActivity to allow user to log in again with new server.
     * The token will be preserved (FR-007b) but needs to be validated.
     */
    private fun promptReAuthentication() {
        Log.i(TAG, "Prompting re-authentication due to invalid token with new backend")

        try {
            val intent = Intent(context, AuthWebViewActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to launch AuthWebViewActivity", e)
        }
    }
}
