package com.daylink.app.viewmodels

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.daylink.app.DaylinkApplication
import com.daylink.app.auth.oidc.OidcAuthManager
import com.daylink.app.auth.oidc.OidcAuthException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * AuthViewModel - ViewModel for OIDC authentication
 *
 * Purpose: Manages OIDC authentication state and coordinates with OidcAuthManager.
 * Handles login flow initiation and error states.
 *
 * Feature: 032-fix-android-authentication
 * Task: T021
 */
class AuthViewModel(
    private val application: DaylinkApplication
) : ViewModel() {

    companion object {
        private const val TAG = "AuthViewModel"
        private const val PREF_NAME = "oidc_perf_metrics"
        private const val KEY_AUTH_START_TIME = "auth_start_time"
    }

    private val oidcAuthManager = OidcAuthManager(application)

    // T040: Migration manager (Feature 032 - Phase 7)
    private val migrationManager = com.daylink.app.auth.MigrationManager(
        context = application,
        legacyStorage = com.daylink.app.data.auth.SecureTokenStorage(application),
        oidcStorage = com.daylink.app.auth.oidc.OidcTokenStorage(application)
    )

    // Server configuration data source for IP management
    private val serverConfigDataSource = com.daylink.app.data.config.ServerConfigDataSource(application)

    private val _uiState = MutableStateFlow(AuthUiState())
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    // Server IP state
    private val _serverIp = MutableStateFlow(serverConfigDataSource.getConfiguration().serverIp)
    val serverIp: StateFlow<String> = _serverIp.asStateFlow()

    // T040: Migration state (show migration dialog)
    private val _showMigrationDialog = MutableStateFlow(false)
    val showMigrationDialog: StateFlow<Boolean> = _showMigrationDialog.asStateFlow()

    init {
        // T040: Check for migration on initialization
        viewModelScope.launch {
            try {
                val action = migrationManager.handleMigration()
                when (action) {
                    com.daylink.app.auth.MigrationAction.SHOW_MESSAGE -> {
                        _showMigrationDialog.value = true
                        Log.d(TAG, "Migration dialog will be shown to user")
                    }
                    com.daylink.app.auth.MigrationAction.NONE -> {
                        Log.d(TAG, "No migration needed")
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Migration check failed, continuing normally", e)
            }
        }

        // Check if user is already authenticated
        checkAuthenticationStatus()
    }

    /**
     * Check if user is already authenticated
     */
    private fun checkAuthenticationStatus() {
        viewModelScope.launch {
            try {
                val isAuthenticated = oidcAuthManager.isAuthenticated()
                if (isAuthenticated) {
                    val authState = oidcAuthManager.getAuthState()
                    // Bug fix: Check refresh token expiry, not access token expiry
                    // Access tokens expire after 24h but refresh tokens last 360 days
                    // User should stay authenticated as long as refresh token is valid
                    // (access tokens are automatically refreshed via OidcTokenRefreshManager)
                    if (authState != null && !authState.isRefreshTokenExpired()) {
                        _uiState.value = _uiState.value.copy(
                            isAuthenticated = true,
                            userEmail = authState.userEmail,
                            userName = authState.userName
                        )
                        Log.d(TAG, "User already authenticated: ${authState.userEmail}")
                    } else {
                        Log.d(TAG, "Refresh token expired, need to re-authenticate")
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to check authentication status", e)
            }
        }
    }

    /**
     * Update server IP in local state
     *
     * Updates the server IP value in the ViewModel state.
     * Does not persist to storage until startOidcLogin is called.
     *
     * @param newIp New server IP address or domain name
     */
    fun updateServerIp(newIp: String) {
        _serverIp.value = newIp
        Log.d(TAG, "Server IP updated to: $newIp")

        // Check if input is a domain name (not an IP address)
        if (isDomainName(newIp)) {
            Log.d(TAG, "Detected domain name: $newIp - will use instance discovery")
        } else {
            Log.d(TAG, "Detected IP address: $newIp - will use legacy port-based URLs")
        }
    }

    /**
     * Check if input string is a domain name (not an IP address)
     *
     * @param input Input string to check
     * @return true if input is a domain name, false if IP address
     */
    private fun isDomainName(input: String): Boolean {
        val trimmed = input.trim()

        // IPv4 pattern: 4 octets separated by dots
        val ipv4Pattern = Regex("""^\d{1,3}\.\d{1,3}\.\d{1,3}\.\d{1,3}$""")

        // IPv6 pattern: colon-separated hex groups (simplified)
        val ipv6Pattern = Regex("""^([0-9a-fA-F]{0,4}:){2,7}[0-9a-fA-F]{0,4}$""")

        // Check for localhost
        if (trimmed.equals("localhost", ignoreCase = true)) {
            return false
        }

        // If matches IP pattern, it's not a domain
        if (ipv4Pattern.matches(trimmed) || ipv6Pattern.matches(trimmed)) {
            return false
        }

        // If contains a dot and doesn't match IP patterns, likely a domain
        return trimmed.contains(".")
    }

    /**
     * Save server IP to persistent storage
     *
     * Saves the current server IP to ServerConfigDataSource.
     * This ensures OidcAuthManager reads the correct IP when constructing auth URLs.
     *
     * @return true if save successful, false otherwise
     */
    private fun saveServerIp(): Boolean {
        return try {
            val currentConfig = serverConfigDataSource.getConfiguration()
            val newConfig = currentConfig.withServerIp(_serverIp.value)
            val success = serverConfigDataSource.saveConfiguration(newConfig)

            if (success) {
                Log.d(TAG, "Server IP saved to storage: ${_serverIp.value}")
            } else {
                Log.e(TAG, "Failed to save server IP to storage")
            }

            success
        } catch (e: Exception) {
            Log.e(TAG, "Error saving server IP", e)
            false
        }
    }

    /**
     * Start OIDC login flow
     *
     * For domain names: performs instance discovery to get service URLs
     * For IP addresses: uses legacy port-based URL construction
     * Then initiates OAuth2 authorization flow with Chrome Custom Tabs.
     * Stores start time for performance tracking.
     *
     * @param context Activity context for launching Chrome Custom Tabs
     * @param onIntentReady Callback with authorization intent to launch
     */
    suspend fun startOidcLogin(context: Context, onIntentReady: (Intent) -> Unit) {
        viewModelScope.launch {
            try {
                _uiState.value = _uiState.value.copy(isLoading = true, error = null)

                val serverIpValue = _serverIp.value

                // Check if input is a domain name (requires instance discovery)
                if (isDomainName(serverIpValue)) {
                    Log.d(TAG, "Domain name detected: $serverIpValue - performing instance discovery")

                    // Normalize the domain URL
                    val normalizedUrl = try {
                        com.daylink.app.data.config.ServerConfiguration.normalizeInstanceUrl(serverIpValue)
                    } catch (e: IllegalArgumentException) {
                        Log.e(TAG, "URL normalization failed", e)
                        _uiState.value = _uiState.value.copy(
                            isLoading = false,
                            error = "Invalid domain format: ${e.message}"
                        )
                        return@launch
                    }

                    Log.d(TAG, "Normalized URL: $normalizedUrl")

                    // Perform instance discovery
                    val discoveryClient = com.daylink.app.network.InstanceDiscoveryClient(normalizedUrl)
                    val discoveryResponse = try {
                        discoveryClient.service.getInstanceDiscovery()
                    } catch (e: Exception) {
                        Log.e(TAG, "Instance discovery failed", e)
                        _uiState.value = _uiState.value.copy(
                            isLoading = false,
                            error = "Failed to connect to $serverIpValue. Please check the URL and try again."
                        )
                        return@launch
                    }

                    Log.d(TAG, "Instance discovery successful: $discoveryResponse")

                    // Create configuration from discovery response
                    val configuration = com.daylink.app.data.config.ServerConfiguration.fromInstanceDiscovery(
                        normalizedUrl,
                        discoveryResponse
                    )

                    // Save discovered configuration
                    val saveSuccess = serverConfigDataSource.saveConfiguration(configuration)
                    if (!saveSuccess) {
                        Log.e(TAG, "Failed to save discovered configuration")
                        _uiState.value = _uiState.value.copy(
                            isLoading = false,
                            error = "Failed to save server configuration. Please try again."
                        )
                        return@launch
                    }

                    Log.d(TAG, "Discovered configuration saved successfully")
                } else {
                    Log.d(TAG, "IP address detected: $serverIpValue - using legacy port-based URLs")

                    // CRITICAL: Save server IP BEFORE starting OAuth flow
                    // This ensures OidcAuthManager reads the correct IP when constructing auth URLs
                    if (!saveServerIp()) {
                        Log.w(TAG, "Failed to save server IP, but continuing with OAuth flow")
                    }
                }

                // Store authentication start time for performance tracking
                val startTime = System.currentTimeMillis()
                context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putLong(KEY_AUTH_START_TIME, startTime)
                    .apply()

                Log.d(TAG, "Starting OIDC authentication flow with server: ${_serverIp.value}")

                // Generate authorization request and get intent
                val authIntent = oidcAuthManager.performAuthorizationRequest(context)

                // Return intent to UI for launching
                onIntentReady(authIntent)

                // Loading state continues until callback is received
                Log.d(TAG, "Chrome Custom Tabs intent prepared, waiting for callback")

            } catch (e: OidcAuthException) {
                Log.e(TAG, "OIDC authentication error: ${e.message}", e)
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    error = e.message
                )
            } catch (e: Exception) {
                Log.e(TAG, "Unexpected error during authentication", e)
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    error = "Failed to start authentication. Please try again."
                )
            }
        }
    }

    /**
     * T040: Dismiss migration dialog and mark as shown
     *
     * Called when user taps "Continue to Login" button in migration dialog.
     * Marks migration message as shown to prevent showing again.
     */
    fun dismissMigrationDialog() {
        viewModelScope.launch {
            try {
                migrationManager.markMigrationMessageShown()
                _showMigrationDialog.value = false
                Log.d(TAG, "Migration dialog dismissed and marked as shown")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to mark migration message shown", e)
                // Still hide dialog even if database update fails
                _showMigrationDialog.value = false
            }
        }
    }

    /**
     * Handle authentication success
     *
     * Called when OidcCallbackActivity successfully exchanges tokens.
     * Updates UI state to reflect authenticated user.
     * Registers device for FCM push notifications.
     */
    fun onAuthenticationSuccess() {
        viewModelScope.launch {
            try {
                val authState = oidcAuthManager.getAuthState()
                if (authState != null) {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        isAuthenticated = true,
                        userEmail = authState.userEmail,
                        userName = authState.userName,
                        error = null
                    )
                    Log.d(TAG, "Authentication successful for user: ${authState.userEmail}")

                    // NOTE: Device registration is REMOVED from here due to race condition
                    // The workspace ID is not available yet when this method executes.
                    // Device registration now happens in MainActivity.syncWorkspacesIfNeeded()
                    // after workspaces are synced and the workspace ID is set via WorkspaceManager.
                    // See: MainActivity.registerDeviceAfterWorkspaceSync()
                    // registerDeviceForNotifications() // REMOVED - causes race condition
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to get auth state after successful authentication", e)
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    error = "Authentication succeeded but failed to load user info"
                )
            }
        }
    }

    /**
     * Register device for FCM push notifications after successful authentication.
     *
     * Called automatically after login to register device with backend API.
     * Runs in background and doesn't block authentication flow.
     *
     * **Flow:**
     * 1. Get FCM token from Firebase
     * 2. Get current workspace ID from WorkspaceManager
     * 3. Call DeviceRegistrationHelper.registerDevice()
     * 4. Log success or failure (errors are non-fatal)
     *
     * **Error Handling:**
     * - Device registration failures are logged but don't block authentication
     * - Device will be re-registered on next app launch or FCM token refresh
     * - User can use app normally even if device registration fails
     */
    private fun registerDeviceForNotifications() {
        viewModelScope.launch {
            try {
                Log.d(TAG, "Registering device for push notifications after login")

                // Register device using DeviceRegistrationHelper
                val success = com.daylink.app.util.DeviceRegistrationHelper.registerDevice(
                    context = application
                )

                if (success) {
                    Log.i(TAG, "Device registered for push notifications successfully")
                } else {
                    Log.w(TAG, "Device registration failed (will retry on next launch)")
                }

            } catch (e: Exception) {
                // Log error but don't crash or block authentication
                Log.e(TAG, "Failed to register device for notifications: ${e.message}", e)
                // Device will be registered on next app launch or FCM token refresh
            }
        }
    }

    /**
     * Handle authentication error
     *
     * Called when authentication fails at any stage.
     * Special handling for refresh token expiration [T027].
     *
     * @param errorMessage User-friendly error message
     */
    fun onAuthenticationError(errorMessage: String) {
        _uiState.value = _uiState.value.copy(
            isLoading = false,
            error = errorMessage,
            isAuthenticated = false // Force re-authentication
        )
        Log.e(TAG, "Authentication error: $errorMessage")
    }

    /**
     * Handle refresh token expiration [T027]
     *
     * Called when refresh token expires and user needs to re-authenticate.
     * Shows specific error message to inform user about session expiry.
     */
    fun onRefreshTokenExpired() {
        _uiState.value = _uiState.value.copy(
            isLoading = false,
            isAuthenticated = false,
            error = "Your session has expired. Please log in again.", // T028
            userEmail = "",
            userName = ""
        )
        Log.w(TAG, "Refresh token expired, user needs to re-authenticate")
    }

    /**
     * Clear error message
     */
    fun clearError() {
        _uiState.value = _uiState.value.copy(error = null)
    }

    /**
     * Logout user
     *
     * Revokes tokens and clears authentication state.
     */
    fun logout() {
        viewModelScope.launch {
            try {
                _uiState.value = _uiState.value.copy(isLoading = true)

                val success = oidcAuthManager.revokeTokens()

                if (success) {
                    _uiState.value = AuthUiState() // Reset to initial state
                    Log.d(TAG, "Logout successful")
                } else {
                    Log.w(TAG, "Logout completed but token revocation may have failed")
                    _uiState.value = AuthUiState() // Still reset state
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error during logout", e)
                // Still clear local state even if revocation fails
                _uiState.value = AuthUiState()
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        oidcAuthManager.dispose()
        Log.d(TAG, "AuthViewModel cleared and resources disposed")
    }
}

/**
 * UI state for authentication screen
 */
data class AuthUiState(
    val isLoading: Boolean = false,
    val isAuthenticated: Boolean = false,
    val userEmail: String = "",
    val userName: String = "",
    val error: String? = null
)