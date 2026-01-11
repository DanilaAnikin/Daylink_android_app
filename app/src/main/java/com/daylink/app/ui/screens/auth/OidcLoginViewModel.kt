package com.daylink.app.ui.screens.auth

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.daylink.app.auth.migration.MigrationDecision
import com.daylink.app.auth.migration.WebViewToOidcMigration
import com.daylink.app.auth.oidc.OidcAuthManager
import com.daylink.app.data.config.ServerConfiguration
import com.daylink.app.data.config.ServerConfigDataSource
import com.daylink.app.data.config.ServerHistoryDataSource
import com.daylink.app.network.InstanceDiscoveryClient
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * OidcLoginViewModel - ViewModel for OIDC login screen
 *
 * Purpose: Manages UI state and orchestrates OIDC authentication flow for OidcLoginScreen.
 * Handles Chrome Custom Tabs launch, loading states, error handling, and migration flow.
 *
 * Responsibilities:
 * - Manage UI state (loading, error, authenticated, migration)
 * - Orchestrate OidcAuthManager for authorization request
 * - Launch Chrome Custom Tabs with authorization request intent
 * - Handle authentication errors
 * - Manage WebView-to-OIDC migration flow (Phase 5 - User Story 3)
 *
 * Feature: 029-android-oidc-authentication (User Story 1 - Task T017, User Story 3 - Phase 5)
 * Reference: specs/029-android-oidc-authentication/spec.md
 */
@HiltViewModel
class OidcLoginViewModel @Inject constructor(
    private val serverHistoryDataSource: ServerHistoryDataSource
) : ViewModel() {
    companion object {
        private const val TAG = "OidcLoginViewModel"
        private const val PREF_NAME = "oidc_perf_metrics"
        private const val KEY_AUTH_START_TIME = "auth_start_time"
    }

    // UI state
    private val _uiState = MutableStateFlow(OidcLoginUiState())
    val uiState: StateFlow<OidcLoginUiState> = _uiState.asStateFlow()

    // Server history - exposed as StateFlow for UI consumption
    // Using Eagerly to ensure history is loaded immediately when ViewModel is created
    val serverHistory: StateFlow<List<String>> = serverHistoryDataSource.getHistory()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /**
     * Start OIDC login flow with instance discovery
     *
     * Performs instance discovery before authentication to support subdomain-based URLs.
     * Prepares authorization request with PKCE and launches Chrome Custom Tabs.
     * Updates UI state to show loading indicator while preparing request.
     *
     * Flow:
     * 1. Determine instance URL (custom or default "team.daylink.ai")
     * 2. Normalize and validate instance URL
     * 3. Perform instance discovery to get service endpoints
     * 4. Save server configuration
     * 5. Set loading state
     * 6. Generate authorization request with PKCE (OidcAuthManager)
     * 7. Get Chrome Custom Tabs intent with Daylink branding
     * 8. Launch Chrome Custom Tabs
     * 9. User authenticates in browser
     * 10. Auth service redirects to callback URI (deep link to OidcCallbackActivity)
     * 11. OidcCallbackActivity handles token exchange and navigation
     *
     * Performance tracking (T074, T077):
     * - Chrome Custom Tabs launch < 500ms (SC-002, T074)
     * - Total authentication time < 10s (SC-001, T077)
     *
     * @param activity Activity context for launching Chrome Custom Tabs
     * @param customInstanceUrl Optional custom instance URL (e.g., "team.daylink.ai" or "https://api.daylink.ai")
     */
    fun startOidcLogin(activity: Activity, customInstanceUrl: String? = null) {
        viewModelScope.launch {
            try {
                // T077: Record start time for total authentication time tracking (target: <10s) - SC-001
                val authStartTime = System.currentTimeMillis()
                Log.d(TAG, "Starting OIDC login flow at ${authStartTime}")

                // DEBUG: Log user input
                Log.d("DAYLINK_DEBUG", "=== OidcLoginViewModel.startOidcLogin START ===")
                Log.d("DAYLINK_DEBUG", "customInstanceUrl parameter (user input): '$customInstanceUrl'")
                Log.d("DAYLINK_DEBUG", "customInstanceUrl?.ifBlank { null }: '${customInstanceUrl?.ifBlank { null }}'")

                _uiState.update { it.copy(isLoading = true, error = null, urlValidationError = null) }

                // Determine instance URL (custom or default)
                val instanceUrl = customInstanceUrl?.ifBlank { null } ?: "team.daylink.ai"
                Log.d(TAG, "Using instance URL: $instanceUrl")
                Log.d("DAYLINK_DEBUG", "Determined instanceUrl: '$instanceUrl'")

                // Normalize and validate instance URL
                val normalizedUrl = try {
                    ServerConfiguration.normalizeInstanceUrl(instanceUrl)
                } catch (e: IllegalArgumentException) {
                    Log.e(TAG, "URL validation failed", e)
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            urlValidationError = e.message ?: "Invalid URL format"
                        )
                    }
                    return@launch
                }

                Log.d(TAG, "Normalized URL: $normalizedUrl")
                Log.d("DAYLINK_DEBUG", "Normalized URL: '$normalizedUrl'")

                // Perform instance discovery
                _uiState.update { it.copy(isDiscoveringInstance = true) }
                val discoveryClient = InstanceDiscoveryClient(normalizedUrl)

                val discoveryResponse = try {
                    discoveryClient.service.getInstanceDiscovery()
                } catch (e: Exception) {
                    Log.e(TAG, "Instance discovery failed", e)
                    Log.e("DAYLINK_DEBUG", "Instance discovery FAILED for '$normalizedUrl': ${e.message}")
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isDiscoveringInstance = false,
                            error = "Failed to connect to server. Check URL and try again."
                        )
                    }
                    return@launch
                }

                Log.d(TAG, "Instance discovery successful: $discoveryResponse")
                Log.d("DAYLINK_DEBUG", "Instance discovery SUCCESS for '$normalizedUrl'")
                Log.d("DAYLINK_DEBUG", "Discovery response API URL: '${discoveryResponse.apiUrl}'")
                Log.d("DAYLINK_DEBUG", "Discovery response Auth URL: '${discoveryResponse.authUrl}'")

                // Create configuration from discovery response
                val configuration = ServerConfiguration.fromInstanceDiscovery(normalizedUrl, discoveryResponse)
                Log.d("DAYLINK_DEBUG", "Created ServerConfiguration:")
                Log.d("DAYLINK_DEBUG", "  config.instanceUrl = '${configuration.instanceUrl}'")
                Log.d("DAYLINK_DEBUG", "  config.backendUrl = '${configuration.backendUrl}'")
                Log.d("DAYLINK_DEBUG", "  config.authUrl = '${configuration.authUrl}'")
                Log.d("DAYLINK_DEBUG", "  config.usesInstanceDiscovery = ${configuration.usesInstanceDiscovery}")

                // Save configuration
                val configDataSource = ServerConfigDataSource(activity.applicationContext)
                try {
                    Log.d("DAYLINK_DEBUG", "About to save configuration to ServerConfigDataSource")
                    val saveSuccess = configDataSource.saveConfiguration(configuration)
                    Log.d(TAG, "Configuration saved successfully")
                    Log.d("DAYLINK_DEBUG", "Configuration save result: $saveSuccess")

                    if (!saveSuccess) {
                        Log.e("DAYLINK_DEBUG", "WARNING: saveConfiguration returned false!")
                    }

                    // Invalidate cached Retrofit instances to force rebuild with new URLs
                    com.daylink.app.network.RetrofitClient.invalidateAllCaches()
                    Log.d(TAG, "Invalidated all cached Retrofit instances")
                    Log.d("DAYLINK_DEBUG", "=== OidcLoginViewModel.startOidcLogin - Configuration save complete ===")

                    // Add server URL to history after successful discovery
                    serverHistoryDataSource.addServer(instanceUrl)
                    Log.d(TAG, "Added server to history: $instanceUrl")
                    // Force a refresh to verify the save worked
                    viewModelScope.launch {
                        serverHistoryDataSource.getHistory().first().let { history ->
                            Log.d(TAG, "Server history after add: $history")
                        }
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to save configuration", e)
                    Log.e("DAYLINK_DEBUG", "EXCEPTION during saveConfiguration: ${e.message}", e)
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isDiscoveringInstance = false,
                            error = "Failed to save configuration. Try again."
                        )
                    }
                    return@launch
                }

                _uiState.update { it.copy(isDiscoveringInstance = false) }

                // Store start time for OidcCallbackActivity to calculate total time
                activity.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit()
                    .putLong(KEY_AUTH_START_TIME, authStartTime)
                    .apply()

                // Initialize OidcAuthManager
                val authManager = OidcAuthManager(activity.applicationContext)

                // Prepare authorization request with PKCE
                val authIntent = authManager.performAuthorizationRequest(activity)
                val prepareTime = System.currentTimeMillis() - authStartTime

                Log.d(TAG, "Authorization request prepared in ${prepareTime}ms")

                // T074: Launch Chrome Custom Tabs (target: <500ms from button tap) - SC-002
                activity.startActivity(authIntent)

                val launchTime = System.currentTimeMillis() - authStartTime
                Log.i(TAG, "Performance: Chrome Custom Tabs launched in ${launchTime}ms (target: <500ms)")

                // Log warning if exceeds target
                if (launchTime > 500) {
                    Log.w(TAG, "Performance: Chrome Custom Tabs launch exceeded target (${launchTime}ms > 500ms)")
                }

                // Loading state continues until callback is received
                // (OidcCallbackActivity will handle success/error and total time calculation)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start OIDC login", e)

                // Clear stored start time on error
                activity.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit()
                    .remove(KEY_AUTH_START_TIME)
                    .apply()

                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isDiscoveringInstance = false,
                        error = "Failed to start authentication: ${e.message}"
                    )
                }
            }
        }
    }

    /**
     * Check if user is already authenticated
     *
     * Used by SplashScreen to skip login screen if user already has valid tokens.
     *
     * @param context Application context
     * @return true if user has valid authentication state
     */
    fun checkAuthentication(activity: Activity): Boolean {
        return try {
            val authManager = OidcAuthManager(activity.applicationContext)
            val isAuthenticated = authManager.isAuthenticated()
            Log.d(TAG, "Authentication check: $isAuthenticated")

            _uiState.update { it.copy(isAuthenticated = isAuthenticated) }
            isAuthenticated
        } catch (e: Exception) {
            Log.e(TAG, "Error checking authentication", e)
            false
        }
    }

    /**
     * Check for migration from WebView to OIDC (Phase 5 - User Story 3)
     *
     * Called on app startup to determine if migration message should be shown.
     * Implements delayed migration logic to avoid interrupting valid sessions.
     *
     * Migration decision flow:
     * 1. Check if migration message already shown
     * 2. Detect legacy WebView tokens
     * 3. Check token validity (delayed migration for valid tokens)
     * 4. Return decision: ShowMessage, Delay, or Skip
     *
     * State updates:
     * - showMigrationMessage = true if migration needed
     * - migrationDecision = decision result for UI logic
     *
     * @param context Application context
     */
    fun checkForMigration(context: Context) {
        viewModelScope.launch {
            try {
                Log.d(TAG, "Checking for WebView-to-OIDC migration")

                val migration = WebViewToOidcMigration(context)
                val decision = migration.checkForMigration()

                when (decision) {
                    is MigrationDecision.ShowMessage -> {
                        Log.i(TAG, "Migration message should be shown")
                        _uiState.update {
                            it.copy(
                                showMigrationMessage = true,
                                migrationDecision = decision
                            )
                        }
                    }
                    is MigrationDecision.Delay -> {
                        Log.i(TAG, "Migration delayed: ${decision.reason}")
                        _uiState.update {
                            it.copy(
                                showMigrationMessage = false,
                                migrationDecision = decision
                            )
                        }
                    }
                    is MigrationDecision.Skip -> {
                        Log.d(TAG, "Migration skipped: ${decision.reason}")
                        _uiState.update {
                            it.copy(
                                showMigrationMessage = false,
                                migrationDecision = decision
                            )
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error checking migration", e)
                // On error, skip migration to prevent blocking app
                _uiState.update {
                    it.copy(
                        showMigrationMessage = false,
                        migrationDecision = MigrationDecision.Skip("Error: ${e.message}")
                    )
                }
            }
        }
    }

    /**
     * Handle migration "Continue" button tap (Phase 5 - User Story 3)
     *
     * Called when user taps "Continue to Sign In" on migration message.
     *
     * Steps:
     * 1. Mark migration message as shown (prevent showing again)
     * 2. Clear legacy WebView tokens
     * 3. Hide migration message
     * 4. Launch OIDC login flow
     *
     * @param context Application context
     * @param activity Activity for launching Chrome Custom Tabs
     */
    fun continueMigration(context: Context, activity: Activity) {
        viewModelScope.launch {
            try {
                Log.d(TAG, "User tapped Continue on migration message")

                val migration = WebViewToOidcMigration(context)

                // Mark migration message as shown
                migration.markMigrationShown()

                // Clear legacy WebView tokens
                val tokensCleared = migration.clearLegacyTokens()
                if (!tokensCleared) {
                    Log.w(TAG, "Failed to clear legacy tokens, but proceeding with migration")
                }

                // Hide migration message
                _uiState.update { it.copy(showMigrationMessage = false) }

                // Launch OIDC login
                startOidcLogin(activity)

                Log.i(TAG, "Migration continued, launching OIDC login")
            } catch (e: Exception) {
                Log.e(TAG, "Error continuing migration", e)
                _uiState.update {
                    it.copy(
                        error = "Migration failed: ${e.message}",
                        showMigrationMessage = false
                    )
                }
            }
        }
    }

    /**
     * Mark migration as completed (Phase 5 - User Story 3)
     *
     * Called after successful OIDC authentication following migration.
     * Updates migration state to prevent showing message again.
     *
     * @param context Application context
     */
    fun completeMigration(context: Context) {
        viewModelScope.launch {
            try {
                Log.d(TAG, "Marking migration as completed")

                val migration = WebViewToOidcMigration(context)
                migration.markMigrationCompleted()

                Log.i(TAG, "Migration marked as completed successfully")
            } catch (e: Exception) {
                Log.e(TAG, "Error marking migration as completed", e)
                // Non-critical error, don't show to user
            }
        }
    }

    /**
     * Clear error message
     */
    fun clearError() {
        _uiState.update { it.copy(error = null) }
    }
}

/**
 * UI state for OIDC login screen
 *
 * @property isLoading True when preparing authorization request or launching Chrome Custom Tabs
 * @property isAuthenticated True when user has valid tokens (navigates to MainActivity)
 * @property error Error message to display (null if no error)
 * @property showMigrationMessage True when WebView-to-OIDC migration message should be shown (Phase 5)
 * @property migrationDecision Migration decision result from WebViewToOidcMigration (Phase 5)
 * @property urlValidationError Error message for URL validation (null if URL is valid)
 * @property isDiscoveringInstance True when performing instance discovery
 */
data class OidcLoginUiState(
    val isLoading: Boolean = false,
    val isAuthenticated: Boolean = false,
    val error: String? = null,
    val showMigrationMessage: Boolean = false,
    val migrationDecision: MigrationDecision? = null,
    val urlValidationError: String? = null,
    val isDiscoveringInstance: Boolean = false
)
