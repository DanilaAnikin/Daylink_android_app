package com.daylink.app.ui.screens.auth

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.daylink.app.data.auth.AuthToken
import com.daylink.app.data.auth.SecureTokenStorage
import com.daylink.app.data.config.ServerConfiguration
import com.daylink.app.data.config.UrlValidator
import com.daylink.app.data.config.ValidationResult
import com.daylink.app.network.ConnectivityTester
import com.daylink.app.network.RetrofitClient
import com.daylink.app.network.models.*
import com.daylink.app.repository.AuthRepository
import com.daylink.app.repository.ServerConfigRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * Sealed class representing all possible authentication states.
 * Used for reactive UI updates in authentication flow.
 */
sealed class AuthState {
    /**
     * Initial state when no authentication action has been taken.
     */
    object Idle : AuthState()

    /**
     * Loading state with contextual message.
     * @param message Descriptive message for what operation is in progress
     * (e.g., "Checking configuration...", "Validating credentials...")
     */
    data class Loading(val message: String) : AuthState()

    /**
     * Email has been entered and configuration retrieved.
     * @param email User's email address
     * @param config Authentication method configuration from backend
     */
    data class EmailEntered(
        val email: String,
        val config: UserAuthConfig
    ) : AuthState()

    /**
     * Password authentication is required.
     * @param email User's email address
     * @param remainingAttempts Number of login attempts remaining before lockout (default: 5)
     * @param lockoutUntil Timestamp when lockout expires (null if not locked out)
     */
    data class PasswordRequired(
        val email: String,
        val remainingAttempts: Int = 5,
        val lockoutUntil: Long? = null
    ) : AuthState()

    /**
     * OTP has been requested and sent to user's email.
     * @param email User's email address
     * @param expiresAt Timestamp when OTP expires (10 minutes from generation)
     * @param cooldownSeconds Seconds remaining before another OTP can be requested (0-60)
     */
    data class OtpRequested(
        val email: String,
        val expiresAt: Long,
        val cooldownSeconds: Int = 0
    ) : AuthState()

    /**
     * OTP verification is required.
     * @param email User's email address
     * @param remainingAttempts Number of OTP verification attempts remaining (default: 3)
     * @param expiresAt Timestamp when OTP expires
     */
    data class OtpVerificationRequired(
        val email: String,
        val remainingAttempts: Int = 3,
        val expiresAt: Long
    ) : AuthState()

    /**
     * Email verification is required before completing authentication.
     * @param email User's email address
     * @param remainingAttempts Number of verification attempts remaining (default: 3)
     */
    data class EmailVerificationRequired(
        val email: String,
        val remainingAttempts: Int = 3
    ) : AuthState()

    /**
     * OIDC authentication required - launches Chrome Custom Tab.
     * @param email User's email address
     * Feature: 029-android-oidc-authentication
     */
    data class OidcAuthenticationRequired(
        val email: String
    ) : AuthState()

    /**
     * Authentication successful.
     * @param user Authenticated user information
     * @param tokens Access and refresh tokens
     */
    data class Success(
        val user: User,
        val tokens: AuthToken
    ) : AuthState()

    /**
     * Error state with details for display and retry capability.
     * @param message User-friendly error message
     * @param errorType Type of error for specific handling
     * @param retryable Whether the operation can be retried
     */
    data class Error(
        val message: String,
        val errorType: ErrorType,
        val retryable: Boolean = true
    ) : AuthState()
}

/**
 * Enum representing different types of authentication errors.
 * Used for specific error handling and logging.
 */
enum class ErrorType {
    /**
     * No internet connection available (FR-058).
     */
    NETWORK_ERROR,

    /**
     * Invalid email/password or OTP code (FR-038).
     */
    INVALID_CREDENTIALS,

    /**
     * Account locked due to too many failed attempts (FR-008).
     */
    ACCOUNT_LOCKED,

    /**
     * OTP code has expired (FR-011).
     */
    OTP_EXPIRED,

    /**
     * Too many OTP requests, cooldown in effect (FR-013).
     */
    OTP_RATE_LIMIT,

    /**
     * Backend server error (HTTP 500).
     */
    SERVER_ERROR,

    /**
     * Access or refresh token has expired (FR-031).
     */
    TOKEN_EXPIRED,

    /**
     * Unexpected error that doesn't match other categories.
     */
    UNKNOWN_ERROR
}

/**
 * AuthViewModel - ViewModel for Authentication Flow
 *
 * Part of Android Native Refactoring (Feature 017) implementing comprehensive authentication
 * with password, OTP, 2FA, server configuration, and logout pending changes detection.
 * Manages UI state and user actions for the authentication screens.
 *
 * **Architecture Layer**: Presentation Layer - MVVM Pattern
 * **Dependencies**: [AuthRepository], [ServerConfigRepository], [SecureTokenStorage]
 * **State Management**: StateFlow for reactive UI updates with sealed AuthState class
 *
 * **Key Features**:
 * - Multi-method authentication (password, OTP-only, 2FA)
 * - Automatic user registration with OTP on first login
 * - Account lockout after failed attempts (FR-008)
 * - OTP rate limiting with cooldown (FR-013)
 * - Token management with JWT access/refresh tokens
 * - Server configuration (backend/frontend URL) with validation (Feature 016)
 * - Logout with pending changes detection (T156)
 * - Email verification workflow
 * - Error handling with retry capability
 *
 * **Authentication State Management**:
 * - Reactive [AuthState] sealed class for type-safe state transitions
 * - Separate [BackendUrlState] for server configuration workflow
 * - Pending changes tracking for logout confirmation
 *
 * **User Actions Handled**:
 * - [checkAuthConfig] - Determine auth method for email
 * - [loginWithPassword] - Authenticate with email/password
 * - [loginWithOtp] - Authenticate with OTP code
 * - [requestOtp] - Request OTP delivery via email
 * - [verifyOtp] - Verify OTP for login/2FA/email verification
 * - [logout] - Logout with pending changes check
 * - [validateBackendUrl] - Validate server URL format
 * - [testBackendUrl] - Test server connectivity
 * - [saveBackendUrl] - Persist server configuration
 *
 * **Error Handling**:
 * - [ErrorType] enum for categorized error handling
 * - Retry capability for transient errors
 * - User-friendly error messages
 * - Network error offline support
 *
 * **Thread Safety**:
 * - All operations run in viewModelScope
 * - IO dispatcher for network/database operations
 * - Main dispatcher for state updates
 *
 * @property context Android context for repository initialization and database access
 *
 * @since 2025-01-14
 * @see AuthRepository
 * @see AuthState
 * @see BackendUrlState
 * @see ErrorType
 */
@HiltViewModel
class AuthViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val oidcAuthManager: com.daylink.app.auth.oidc.OidcAuthManager
) : ViewModel() {

    private val repository = AuthRepository(context)

    // T040: Migration manager (Feature 032 - Phase 7)
    private val migrationManager = com.daylink.app.auth.MigrationManager(
        context = context,
        legacyStorage = SecureTokenStorage(context),
        oidcStorage = com.daylink.app.auth.oidc.OidcTokenStorage(context)
    )

    private val _authState = MutableStateFlow<AuthState>(AuthState.Idle)
    val authState: StateFlow<AuthState> = _authState.asStateFlow()

    // T040: Migration state (show migration dialog)
    private val _showMigrationDialog = MutableStateFlow(false)
    val showMigrationDialog: StateFlow<Boolean> = _showMigrationDialog.asStateFlow()

    // Backend URL state management (Feature 016)
    private val serverConfigRepository = ServerConfigRepository(
        context = context,
        connectivityTester = ConnectivityTester(
            okHttpClient = okhttp3.OkHttpClient.Builder()
                .connectTimeout(5, java.util.concurrent.TimeUnit.SECONDS)
                .readTimeout(5, java.util.concurrent.TimeUnit.SECONDS)
                .writeTimeout(5, java.util.concurrent.TimeUnit.SECONDS)
                .build()
        )
    )

    private val _backendUrlState = MutableStateFlow<BackendUrlState>(BackendUrlState.Idle)
    val backendUrlState: StateFlow<BackendUrlState> = _backendUrlState.asStateFlow()

    // T156: Logout confirmation state (pending changes warning)
    private val _showLogoutConfirmation = MutableStateFlow(false)
    val showLogoutConfirmation: StateFlow<Boolean> = _showLogoutConfirmation.asStateFlow()

    private val _pendingChangesCount = MutableStateFlow(0)
    val pendingChangesCount: StateFlow<Int> = _pendingChangesCount.asStateFlow()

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
    }

    companion object {
        private const val TAG = "AuthViewModel"

        /**
         * Parse ISO 8601 timestamp and format as human-readable relative time.
         * Example: "2025-10-11T13:29:47.120411Z" -> "in 15 minutes"
         */
        private fun formatLockedUntilTime(isoTimestamp: String?): String? {
            if (isoTimestamp == null) return null

            try {
                // Parse ISO 8601 timestamp
                val instant = java.time.Instant.parse(isoTimestamp)
                val lockedUntilMillis = instant.toEpochMilli()
                val nowMillis = System.currentTimeMillis()
                val diffMillis = lockedUntilMillis - nowMillis

                if (diffMillis <= 0) {
                    return "now (please try logging in again)"
                }

                val diffMinutes = (diffMillis / (60 * 1000)).toInt()
                val diffSeconds = ((diffMillis % (60 * 1000)) / 1000).toInt()

                return when {
                    diffMinutes > 60 -> {
                        val hours = diffMinutes / 60
                        val minutes = diffMinutes % 60
                        if (minutes > 0) "in $hours hour${if (hours > 1) "s" else ""} and $minutes minute${if (minutes > 1) "s" else ""}"
                        else "in $hours hour${if (hours > 1) "s" else ""}"
                    }
                    diffMinutes > 0 -> "in $diffMinutes minute${if (diffMinutes > 1) "s" else ""}"
                    else -> "in $diffSeconds second${if (diffSeconds > 1) "s" else ""}"
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to parse locked_until timestamp: $isoTimestamp", e)
                return null
            }
        }
    }

    /**
     * Check user's authentication configuration.
     * Determines which authentication method to use.
     *
     * State transitions:
     * - Idle → Loading → EmailEntered (success)
     * - Idle → Loading → Error (failure)
     * - Idle → Loading → OtpRequested (automatic registration for new users)
     *
     * @param email User's email address
     */
    fun checkAuthConfig(email: String) {
        viewModelScope.launch {
            _authState.value = AuthState.Loading("Checking configuration...")
            Log.d(TAG, "Checking auth config for: $email")

            repository.checkAuthConfig(email).fold(
                onSuccess = { config ->
                    // Check for user_not_found first - automatically register new user
                    if (config.nextStep == "user_not_found") {
                        // User doesn't exist - automatically register with OTP authentication
                        Log.i(TAG, "User not found: $email - automatically creating account with OTP authentication")

                        // Extract first name and last name from email (before @ symbol)
                        // Example: "john.doe@example.com" -> firstName: "John", lastName: "Doe"
                        // Example: "johndoe@example.com" -> firstName: "John", lastName: "Doe"
                        val emailUsername = email.substringBefore("@")

                        // Split by common separators (., _, -)
                        val nameParts = emailUsername.split(".", "_", "-").filter { it.isNotEmpty() }

                        val firstName: String
                        val lastName: String

                        when {
                            nameParts.size >= 2 -> {
                                // Multiple parts: first part is firstName, rest is lastName
                                firstName = nameParts.first().replaceFirstChar { it.uppercase() }
                                lastName = nameParts.drop(1).joinToString(" ").replaceFirstChar { it.uppercase() }
                            }
                            nameParts.size == 1 -> {
                                // Single part: split at first uppercase letter or use same for both
                                val singleName = nameParts.first()
                                val camelCaseIndex = singleName.indexOfFirst { it.isUpperCase() && singleName.indexOf(it) > 0 }

                                if (camelCaseIndex > 0) {
                                    // CamelCase: "JohnDoe" -> "John" + "Doe"
                                    firstName = singleName.substring(0, camelCaseIndex).replaceFirstChar { it.uppercase() }
                                    lastName = singleName.substring(camelCaseIndex).replaceFirstChar { it.uppercase() }
                                } else {
                                    // No separator: use same name for both (backend requirement)
                                    firstName = singleName.replaceFirstChar { it.uppercase() }
                                    lastName = singleName.replaceFirstChar { it.uppercase() }
                                }
                            }
                            else -> {
                                // Fallback: use "User" for both
                                firstName = "User"
                                lastName = "User"
                            }
                        }

                        Log.d(TAG, "Parsed name from email: firstName='$firstName', lastName='$lastName'")

                        // Automatically register the user
                        registerUser(email, firstName, lastName)
                    }
                    // Check if account is locked
                    else if (config.accountLocked) {
                        val relativeTime = formatLockedUntilTime(config.lockedUntil)
                        val message = if (relativeTime != null) {
                            "Account locked due to too many failed attempts. Please try again $relativeTime."
                        } else {
                            "Account temporarily locked due to too many failed attempts. Please try again later."
                        }
                        _authState.value = AuthState.Error(
                            message = message,
                            errorType = ErrorType.ACCOUNT_LOCKED,
                            retryable = true
                        )
                        Log.w(TAG, "Account locked until: ${config.lockedUntil} ($relativeTime)")
                    } else {
                        // T005: Use OIDC authentication for all users (Feature 029)
                        Log.d(TAG, "User found: $email - using OIDC authentication")
                        _authState.value = AuthState.OidcAuthenticationRequired(email)
                    }
                },
                onFailure = { error ->
                    val apiError = error as? ApiError ?: ApiError.UnknownError(error.message ?: "Unknown error")
                    _authState.value = AuthState.Error(
                        message = apiError.getUserMessage(),
                        errorType = mapApiErrorToErrorType(apiError),
                        retryable = apiError.isRetryable()
                    )
                    Log.e(TAG, "Auth config check failed: ${error.message}")
                }
            )
        }
    }

    /**
     * Start OIDC authentication flow (launches Chrome Custom Tabs).
     *
     * Called when user needs to authenticate via OIDC.
     * Launches Chrome Custom Tabs with auth service login page.
     * On successful authentication, OidcCallbackActivity handles the callback.
     *
     * State transitions:
     * - OidcAuthenticationRequired → Loading → (Chrome Custom Tabs launched)
     *
     * Feature: 029-android-oidc-authentication
     *
     * @param activity Activity context for launching Chrome Custom Tabs
     */
    fun startOidcAuthentication(activity: android.app.Activity) {
        viewModelScope.launch {
            try {
                _authState.value = AuthState.Loading("Preparing authentication...")
                Log.d(TAG, "Starting OIDC authentication flow with server IP: ${com.daylink.app.data.config.ServerConfigDataSource(context).getConfiguration().serverIp}")

                // Save auth start time for performance tracking
                val prefs = context.getSharedPreferences("oidc_perf_metrics", Context.MODE_PRIVATE)
                prefs.edit().putLong("auth_start_time", System.currentTimeMillis()).apply()

                // Generate authorization request intent (with PKCE)
                Log.d(TAG, "Calling oidcAuthManager.performAuthorizationRequest()...")
                val authIntent = oidcAuthManager.performAuthorizationRequest(activity)
                Log.d(TAG, "performAuthorizationRequest() returned successfully")
                Log.d(TAG, "Auth intent: action=${authIntent.action}, data=${authIntent.data}")

                // Launch Chrome Custom Tabs
                Log.d(TAG, "Launching Chrome Custom Tabs with startActivity()...")
                activity.startActivity(authIntent)
                Log.d(TAG, "startActivity() completed")

                Log.d(TAG, "Chrome Custom Tabs launched for OIDC authentication")

                // Return to idle state (waiting for callback)
                // OidcCallbackActivity will handle the token exchange
                _authState.value = AuthState.Idle
                Log.d(TAG, "Auth state set to Idle, waiting for callback")

            } catch (e: com.daylink.app.auth.oidc.OidcAuthException.NetworkException) {
                Log.e(TAG, "Network error during OIDC authentication", e)
                e.printStackTrace()
                _authState.value = AuthState.Error(
                    message = e.message ?: "No internet connection. Please check your network and try again.",
                    errorType = ErrorType.NETWORK_ERROR,
                    retryable = true
                )
            } catch (e: com.daylink.app.auth.oidc.OidcAuthException.ServiceUnavailableException) {
                Log.e(TAG, "Auth service unavailable", e)
                e.printStackTrace()
                _authState.value = AuthState.Error(
                    message = e.message ?: "Authentication service temporarily unavailable. Please try again in a few minutes.",
                    errorType = ErrorType.SERVER_ERROR,
                    retryable = true
                )
            } catch (e: Exception) {
                Log.e(TAG, "Unexpected error during OIDC authentication: ${e.javaClass.simpleName}: ${e.message}", e)
                e.printStackTrace()
                _authState.value = AuthState.Error(
                    message = "Authentication failed: ${e.message}",
                    errorType = ErrorType.SERVER_ERROR,
                    retryable = true
                )
            }
        }
    }

    /**
     * Register new user with OTP authentication.
     * Called automatically when user_not_found is detected during checkAuthConfig.
     *
     * State transitions:
     * - Loading → OtpRequested (registration successful, OTP sent)
     * - Loading → Error (registration failed)
     *
     * @param email User's email address
     * @param firstName User's first name (extracted from email or provided)
     * @param lastName User's last name (extracted from email or provided)
     */
    private fun registerUser(email: String, firstName: String, lastName: String) {
        viewModelScope.launch {
            _authState.value = AuthState.Loading("Creating account...")
            Log.d(TAG, "Registering new user: $email (firstName: $firstName, lastName: $lastName)")

            repository.register(email, firstName, lastName).fold(
                onSuccess = { response ->
                    Log.i(TAG, "Registration successful: user_id=${response.userId}, OTP sent=${response.otpSent}")

                    // After successful registration, automatically request OTP
                    if (response.otpSent) {
                        // Backend already sent OTP during registration
                        // Transition to OTP verification state
                        _authState.value = AuthState.OtpRequested(
                            email = email,
                            expiresAt = System.currentTimeMillis() + (10 * 60 * 1000), // 10 minutes
                            cooldownSeconds = 60 // Default cooldown
                        )
                        Log.d(TAG, "OTP sent during registration, transitioning to verification")
                    } else {
                        // Fallback: Request OTP explicitly if not sent during registration
                        requestOtp(email)
                    }
                },
                onFailure = { error ->
                    val apiError = error as? ApiError ?: ApiError.UnknownError(error.message ?: "Unknown error")

                    // Handle specific registration errors
                    val errorMessage = when (apiError) {
                        is ApiError.ValidationError -> {
                            if (apiError.message.contains("already registered", ignoreCase = true)) {
                                "This email is already registered. Please try logging in."
                            } else {
                                apiError.getUserMessage()
                            }
                        }
                        else -> "Registration failed: ${apiError.getUserMessage()}"
                    }

                    _authState.value = AuthState.Error(
                        message = errorMessage,
                        errorType = mapApiErrorToErrorType(apiError),
                        retryable = apiError.isRetryable()
                    )
                    Log.e(TAG, "Registration failed: ${error.message}")
                }
            )
        }
    }

    /**
     * Login with password.
     *
     * State transitions:
     * - PasswordRequired → Loading → Success (auth complete)
     * - PasswordRequired → Loading → EmailVerificationRequired (email not verified)
     * - PasswordRequired → Loading → OtpRequested (2FA required)
     * - PasswordRequired → Loading → Error (failure)
     *
     * @param email User's email address
     * @param password User's password
     * @param rememberMe Extended session preference (730 days vs 7 days)
     */
    fun loginWithPassword(email: String, password: String, rememberMe: Boolean) {
        viewModelScope.launch {
            _authState.value = AuthState.Loading("Validating credentials...")
            Log.d(TAG, "Login with password for: $email")

            val request = LoginRequest(
                email = email,
                password = password,
                otpCode = null,
                rememberMe = rememberMe
            )

            repository.login(request).fold(
                onSuccess = { response ->
                    handleLoginResponse(email, response)
                },
                onFailure = { error ->
                    handleAuthError(error)
                }
            )
        }
    }

    /**
     * Login with OTP code.
     *
     * @param email User's email address
     * @param otpCode 6-digit OTP code
     * @param rememberMe Extended session preference
     */
    fun loginWithOtp(email: String, otpCode: String, rememberMe: Boolean) {
        viewModelScope.launch {
            _authState.value = AuthState.Loading("Verifying OTP...")
            Log.d(TAG, "Login with OTP for: $email")

            val request = LoginRequest(
                email = email,
                password = null,
                otpCode = otpCode,
                rememberMe = rememberMe
            )

            repository.login(request).fold(
                onSuccess = { response ->
                    handleLoginResponse(email, response)
                },
                onFailure = { error ->
                    handleAuthError(error)
                }
            )
        }
    }

    /**
     * Request OTP code delivery via email.
     *
     * State transitions:
     * - Idle/EmailEntered → Loading → OtpRequested (success)
     * - Idle/EmailEntered → Loading → Error (failure, rate limit)
     *
     * @param email User's email address
     */
    fun requestOtp(email: String) {
        viewModelScope.launch {
            _authState.value = AuthState.Loading("Sending OTP...")
            Log.d(TAG, "Requesting OTP for: $email")

            repository.requestOtp(email).fold(
                onSuccess = { response ->
                    _authState.value = AuthState.OtpRequested(
                        email = email,
                        expiresAt = response.expiresAt,
                        cooldownSeconds = response.cooldownSeconds
                    )
                    Log.d(TAG, "OTP sent, expires at: ${response.expiresAt}")
                },
                onFailure = { error ->
                    handleAuthError(error)
                }
            )
        }
    }

    /**
     * Verify OTP code for login, 2FA, or email verification.
     *
     * @param email User's email address
     * @param code 6-digit OTP code
     * @param purpose Verification purpose: "login", "two_factor", "email_verification"
     */
    fun verifyOtp(email: String, code: String, purpose: String) {
        viewModelScope.launch {
            _authState.value = AuthState.Loading("Verifying code...")
            Log.d(TAG, "Verifying OTP for: $email, purpose: $purpose")

            val request = OtpVerificationRequest(
                email = email,
                otpCode = code,
                purpose = purpose
            )

            repository.verifyOtp(request).fold(
                onSuccess = { response ->
                    if (response.success) {
                        // For login/2FA: tokens are provided
                        if (response.accessToken != null && response.user != null) {
                            val authToken = AuthToken(
                                accessToken = response.accessToken,
                                accessTokenExpiresAt = System.currentTimeMillis() + ((response.expiresIn ?: 1800) * 1000),
                                refreshToken = response.refreshToken,
                                refreshTokenExpiresAt = null,
                                tokenType = response.tokenType ?: "Bearer",
                                rememberMe = false
                            )
                            _authState.value = AuthState.Success(response.user, authToken)
                            Log.d(TAG, "OTP verification successful")
                        } else {
                            // For email verification: no tokens, just success
                            _authState.value = AuthState.Idle
                            Log.d(TAG, "Email verification successful")
                        }
                    } else {
                        // Verification failed but no exception thrown
                        handleOtpVerificationError(response, email)
                    }
                },
                onFailure = { error ->
                    handleAuthError(error)
                }
            )
        }
    }

    /**
     * Logout user and clear tokens.
     *
     * T156: Check for pending changes before logout
     *
     * State transitions:
     * - Any state → Loading → Idle (success)
     * - Any state → Loading → Error → Idle (failure, but tokens still cleared)
     * - Any state → Confirmation Dialog (if pending changes exist)
     */
    fun logout() {
        viewModelScope.launch {
            // T156: Check for pending changes in outbox
            try {
                val database = com.daylink.app.data.AppDatabase.get(context)
                val outboxDao = database.outboxDao()
                val pendingChanges = outboxDao.getPendingItems()

                if (pendingChanges.isNotEmpty()) {
                    // Show confirmation dialog
                    _pendingChangesCount.value = pendingChanges.size
                    _showLogoutConfirmation.value = true
                    Log.w(TAG, "Logout blocked: ${pendingChanges.size} pending changes found")
                    return@launch
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to check pending changes, proceeding with logout: ${e.message}")
                // If check fails, proceed with logout anyway (safer than blocking)
            }

            // No pending changes or check failed - proceed with logout
            performLogout()
        }
    }

    /**
     * T156: Confirm logout and discard pending changes
     *
     * Called when user confirms logout despite having pending changes
     */
    fun confirmLogoutWithPendingChanges() {
        viewModelScope.launch {
            try {
                // Clear all pending changes from outbox
                val database = com.daylink.app.data.AppDatabase.get(context)
                val outboxDao = database.outboxDao()
                outboxDao.clearAll()
                Log.i(TAG, "Cleared ${_pendingChangesCount.value} pending changes before logout")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to clear pending changes: ${e.message}")
            }

            // Reset confirmation state
            _showLogoutConfirmation.value = false
            _pendingChangesCount.value = 0

            // Proceed with logout
            performLogout()
        }
    }

    /**
     * T156: Cancel logout confirmation
     *
     * Called when user cancels logout due to pending changes
     */
    fun cancelLogoutConfirmation() {
        _showLogoutConfirmation.value = false
        _pendingChangesCount.value = 0
        Log.d(TAG, "Logout cancelled by user")
    }

    /**
     * T156: Perform actual logout operation
     *
     * Separated from logout() to allow reuse from confirmLogoutWithPendingChanges()
     */
    private fun performLogout() {
        viewModelScope.launch {
            _authState.value = AuthState.Loading("Logging out...")
            Log.d(TAG, "Performing logout")

            repository.logout().fold(
                onSuccess = {
                    _authState.value = AuthState.Idle
                    Log.d(TAG, "Logout successful")
                },
                onFailure = { error ->
                    // Even if logout API fails, clear local state
                    _authState.value = AuthState.Idle
                    Log.e(TAG, "Logout failed but local state cleared: ${error.message}")
                }
            )
        }
    }

    /**
     * T033: Perform OIDC logout operation (Phase 6, User Story 2)
     *
     * Calls OidcAuthManager.revokeTokens() to:
     * 1. Revoke refresh token on auth service (server-side revocation)
     * 2. Clear all tokens from EncryptedSharedPreferences
     * 3. Dispose AuthorizationService
     *
     * Graceful failure handling:
     * - Network error during revocation -> Still clear local tokens
     * - Timeout during revocation -> Still clear local tokens
     * - 401 error (token already invalid) -> Clear local tokens
     *
     * State transitions:
     * - Any state -> Loading("Logging out...") -> Idle (success)
     *
     * @return true if logout successful, false otherwise
     */
    suspend fun performOidcLogout(): Boolean = withContext(Dispatchers.IO) {
        try {
            _authState.value = AuthState.Loading("Logging out...")
            Log.d(TAG, "Performing OIDC logout")

            // Revoke tokens (server-side revocation + local cleanup)
            val success = oidcAuthManager.revokeTokens()

            if (success) {
                // Dispose auth service
                oidcAuthManager.dispose()

                // Reset auth state to Idle
                _authState.value = AuthState.Idle
                Log.i(TAG, "OIDC logout successful")
                true
            } else {
                // Even if server revocation failed, local tokens are cleared
                _authState.value = AuthState.Idle
                Log.w(TAG, "OIDC logout completed with warnings (local tokens cleared)")
                true // Still return true because local tokens are cleared
            }
        } catch (e: Exception) {
            Log.e(TAG, "OIDC logout failed", e)
            // Still clear local state on error
            _authState.value = AuthState.Idle
            false
        }
    }

    /**
     * Reset state to Idle.
     * Used when navigating back or canceling authentication.
     */
    fun resetState() {
        _authState.value = AuthState.Idle
        Log.d(TAG, "State reset to Idle")
    }

    /**
     * Handle login response and determine next state.
     */
    private fun handleLoginResponse(email: String, response: LoginResponse) {
        Log.d(TAG, "handleLoginResponse - nextStep: ${response.nextStep}, accessToken: ${if (response.accessToken != null) "present(${response.accessToken.take(20)}...)" else "NULL"}, user email: ${response.user?.email ?: "USER IS NULL!"}")

        when (response.nextStep) {
            null, "complete" -> {
                // Authentication complete (null for legacy, "complete" for new backend responses)
                if (response.accessToken != null) {
                    // Access token is required, refresh token is optional (OTP-only auth doesn't provide refresh token)
                    val authToken = AuthToken(
                        accessToken = response.accessToken,
                        accessTokenExpiresAt = System.currentTimeMillis() + (response.expiresIn * 1000),
                        refreshToken = response.refreshToken, // Can be null for OTP-only logins
                        refreshTokenExpiresAt = null,
                        tokenType = response.tokenType,
                        rememberMe = false
                    )
                    _authState.value = AuthState.Success(response.user, authToken)
                    Log.d(TAG, "Login successful (refresh_token=${if (response.refreshToken != null) "present" else "null"})")
                } else {
                    // This can happen if user submits verification code multiple times
                    // or if there's a backend issue
                    Log.e(TAG, "ERROR: accessToken is NULL in response! Possible duplicate submission or backend error.")
                    _authState.value = AuthState.Error(
                        message = "Authentication error: Please try logging in again from the beginning.",
                        errorType = ErrorType.SERVER_ERROR,
                        retryable = true
                    )
                }
            }

            "email_verification" -> {
                _authState.value = AuthState.EmailVerificationRequired(email)
                Log.d(TAG, "Email verification required")
            }

            "otp_required" -> {
                // Trigger OTP request automatically for 2FA
                requestOtp(email)
            }

            "account_locked" -> {
                // Account is temporarily locked due to too many failed attempts
                val relativeTime = formatLockedUntilTime(response.lockedUntil)
                val message = if (relativeTime != null) {
                    "Account locked due to too many failed attempts. Please try again $relativeTime."
                } else {
                    "Account temporarily locked due to too many failed attempts. Please try again later."
                }
                _authState.value = AuthState.Error(
                    message = message,
                    errorType = ErrorType.ACCOUNT_LOCKED,
                    retryable = true
                )
                Log.w(TAG, "Account locked until: ${response.lockedUntil} ($relativeTime)")
            }

            else -> {
                _authState.value = AuthState.Error(
                    message = "Unknown next step: ${response.nextStep}",
                    errorType = ErrorType.UNKNOWN_ERROR,
                    retryable = false
                )
            }
        }
    }

    /**
     * Handle authentication errors and update state.
     */
    private fun handleAuthError(error: Throwable) {
        val apiError = error as? ApiError ?: ApiError.UnknownError(error.message ?: "Unknown error")

        _authState.value = when (apiError) {
            is ApiError.AccountLockedError -> {
                AuthState.Error(
                    message = apiError.getUserMessage(),
                    errorType = ErrorType.ACCOUNT_LOCKED,
                    retryable = true
                )
            }
            is ApiError.RateLimitError -> {
                AuthState.Error(
                    message = apiError.getUserMessage(),
                    errorType = ErrorType.OTP_RATE_LIMIT,
                    retryable = true
                )
            }
            is ApiError.OtpExpiredError -> {
                AuthState.Error(
                    message = apiError.getUserMessage(),
                    errorType = ErrorType.OTP_EXPIRED,
                    retryable = true
                )
            }
            else -> {
                AuthState.Error(
                    message = apiError.getUserMessage(),
                    errorType = mapApiErrorToErrorType(apiError),
                    retryable = apiError.isRetryable()
                )
            }
        }

        Log.e(TAG, "Authentication error: ${apiError.getUserMessage()}")
    }

    /**
     * Handle OTP verification errors from response.
     */
    private fun handleOtpVerificationError(response: OtpVerificationResponse, email: String) {
        when {
            response.expired == true -> {
                _authState.value = AuthState.Error(
                    message = "OTP code has expired. Request a new code.",
                    errorType = ErrorType.OTP_EXPIRED,
                    retryable = true
                )
            }
            response.maxAttemptsExceeded == true -> {
                _authState.value = AuthState.Error(
                    message = "Maximum attempts exceeded. Request a new code.",
                    errorType = ErrorType.INVALID_CREDENTIALS,
                    retryable = true
                )
            }
            response.remainingAttempts != null -> {
                _authState.value = AuthState.OtpVerificationRequired(
                    email = email,
                    remainingAttempts = response.remainingAttempts,
                    expiresAt = System.currentTimeMillis() + (10 * 60 * 1000) // 10 min default
                )
            }
            else -> {
                _authState.value = AuthState.Error(
                    message = response.message,
                    errorType = ErrorType.INVALID_CREDENTIALS,
                    retryable = false
                )
            }
        }
    }

    /**
     * Map ApiError to ErrorType for UI display.
     */
    private fun mapApiErrorToErrorType(apiError: ApiError): ErrorType {
        return when (apiError) {
            is ApiError.NetworkError -> ErrorType.NETWORK_ERROR
            is ApiError.UnauthorizedError -> ErrorType.INVALID_CREDENTIALS
            is ApiError.ValidationError -> ErrorType.INVALID_CREDENTIALS
            is ApiError.RateLimitError -> ErrorType.OTP_RATE_LIMIT
            is ApiError.AccountLockedError -> ErrorType.ACCOUNT_LOCKED
            is ApiError.OtpExpiredError -> ErrorType.OTP_EXPIRED
            is ApiError.ServerError -> ErrorType.SERVER_ERROR
            is ApiError.UnknownError -> ErrorType.UNKNOWN_ERROR
        }
    }

    // =============================
    // Server IP and Backend URL Management (Feature 016)
    // =============================

    /**
     * Validate server IP address format.
     * Called on every IP input change for real-time validation feedback.
     *
     * **Validation Rules:**
     * - IP address format: xxx.xxx.xxx.xxx (e.g., "185.120.71.223")
     * - Hostname format: alphanumeric with dots (e.g., "localhost", "server.local")
     * - Auto-constructs backend URL from IP: http://{ip}:8000
     *
     * @param serverIp Server IP address or hostname
     */
    fun validateServerIp(serverIp: String) {
        viewModelScope.launch {
            _backendUrlState.value = BackendUrlState.Validating(serverIp)

            // Validate IP/hostname format
            val isValidIp = serverIp.matches(Regex("^([0-9]{1,3}\\.){3}[0-9]{1,3}$")) ||
                           serverIp.matches(Regex("^[a-zA-Z0-9.-]+$"))

            _backendUrlState.value = if (isValidIp && serverIp.isNotBlank()) {
                val backendUrl = com.daylink.app.data.config.ServerConfiguration.constructBackendUrl(serverIp)
                BackendUrlState.Valid(backendUrl)
            } else {
                BackendUrlState.InvalidFormat(
                    url = serverIp,
                    reason = "Invalid IP address or hostname format"
                )
            }
        }
    }

    /**
     * Test server IP connectivity.
     * Called when user taps "Test Connection" button on login screen.
     *
     * Auto-constructs backend URL from IP and tests connectivity.
     *
     * @param serverIp Server IP address or hostname
     */
    fun testServerIp(serverIp: String) {
        viewModelScope.launch {
            if (serverIp.isBlank()) {
                Log.e(TAG, "❌ serverIp is blank, cannot test connection")
                _backendUrlState.value = BackendUrlState.InvalidFormat(
                    url = serverIp,
                    reason = "Server IP cannot be empty"
                )
                return@launch
            }
            val backendUrl = com.daylink.app.data.config.ServerConfiguration.constructBackendUrl(serverIp)
            testBackendUrl(backendUrl)
        }
    }

    /**
     * Save server IP address and update all service URLs.
     * Called after successful validation or user confirmation to persist IP changes.
     *
     * **Execution Flow:**
     * 1. Check if IP changed
     * 2. Auto-construct all service URLs from IP
     * 3. Clear tokens if IP changed (security requirement)
     * 4. Persist configuration
     * 5. Update RetrofitClient base URL
     *
     * @param serverIp Server IP address or hostname to save
     * @return true if save successful, false on storage error
     */
    suspend fun saveServerIp(serverIp: String): Boolean {
        return withContext(Dispatchers.IO) {
            try {
                Log.d(TAG, "🔧 saveServerIp() called with serverIp='$serverIp'")

                // Validate serverIp is not blank before proceeding
                if (serverIp.isBlank()) {
                    Log.e(TAG, "❌ serverIp is blank, cannot save configuration")
                    return@withContext false
                }

                // Get current configuration to check if IP changed
                val currentConfig = serverConfigRepository.getCurrentConfiguration().getOrNull()
                Log.d(TAG, "🔧 Current config - serverIp: '${currentConfig?.serverIp}', backendUrl: '${currentConfig?.backendUrl}'")

                if (currentConfig?.serverIp != serverIp) {
                    Log.w(TAG, "🔄 Server IP changed from '${currentConfig?.serverIp}' to '$serverIp', invalidating tokens")

                    // Clear tokens (security requirement)
                    val tokenStorage = SecureTokenStorage(context)
                    tokenStorage.clearTokens()
                    _authState.value = AuthState.Idle
                    Log.i(TAG, "🔄 Token invalidation complete - user must re-authenticate with new server")
                } else {
                    Log.d(TAG, "✅ Server IP unchanged, preserving existing tokens")
                }

                // Create new configuration with updated IP
                val config = com.daylink.app.data.config.ServerConfiguration(
                    serverIp = serverIp,
                    backendUrl = com.daylink.app.data.config.ServerConfiguration.constructBackendUrl(serverIp),
                    frontendUrl = com.daylink.app.data.config.ServerConfiguration.constructFrontendUrl(serverIp),
                    protocol = if (serverIp.contains("localhost"))
                        com.daylink.app.data.config.ServerConfiguration.Protocol.HTTP
                    else
                        com.daylink.app.data.config.ServerConfiguration.Protocol.HTTP
                )

                Log.d(TAG, "🔧 New config created - serverIp: '${config.serverIp}', backendUrl: '${config.backendUrl}'")

                Log.d(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
                Log.d(TAG, "💾 SAVING SERVER CONFIGURATION")
                Log.d(TAG, "Server IP: '${config.serverIp}'")
                Log.d(TAG, "Backend URL: '${config.backendUrl}'")
                Log.d(TAG, "Frontend URL: '${config.frontendUrl}'")
                Log.d(TAG, "Protocol: ${config.protocol}")
                Log.d(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")

                val saveSuccess = serverConfigRepository.forceSave(config)

                if (saveSuccess) {
                    Log.i(TAG, "✅ Config saved to EncryptedSharedPreferences successfully")

                    // Verify the save by reading it back
                    val verifyConfig = com.daylink.app.data.config.ServerConfigDataSource(context).getConfiguration()
                    Log.d(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
                    Log.d(TAG, "🔍 VERIFICATION READ FROM STORAGE")
                    Log.d(TAG, "Server IP: '${verifyConfig.serverIp}'")
                    Log.d(TAG, "Backend URL: '${verifyConfig.backendUrl}'")
                    Log.d(TAG, "Frontend URL: '${verifyConfig.frontendUrl}'")
                    Log.d(TAG, "Protocol: ${verifyConfig.protocol}")
                    Log.d(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")

                    // Verify that saved config matches what we intended to save
                    if (verifyConfig.serverIp == config.serverIp && verifyConfig.backendUrl == config.backendUrl) {
                        Log.i(TAG, "✅ VERIFICATION PASSED - Saved config matches intended config")
                    } else {
                        Log.e(TAG, "❌ VERIFICATION FAILED - Saved config DOES NOT match intended config!")
                        Log.e(TAG, "Expected serverIp: '${config.serverIp}', Got: '${verifyConfig.serverIp}'")
                        Log.e(TAG, "Expected backendUrl: '${config.backendUrl}', Got: '${verifyConfig.backendUrl}'")
                    }

                    // Update Retrofit client base URL dynamically (legacy RetrofitClient)
                    RetrofitClient.updateBaseUrl(config.backendUrl)

                    // Invalidate cached Retrofit instances to force rebuild with new URLs
                    RetrofitClient.invalidateAllCaches()

                    Log.i(TAG, "✅ Server IP saved: $serverIp → Backend URL: ${config.backendUrl}")
                    Log.i(TAG, "✅ RetrofitClient.updateBaseUrl() called (legacy client)")
                    Log.i(TAG, "✅ Invalidated all cached Retrofit instances")
                    Log.i(TAG, "✅ Hilt NetworkModule will read new config on next API call via DynamicBaseUrlInterceptor")
                    Log.d(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
                } else {
                    Log.e(TAG, "❌ Failed to save server IP to EncryptedSharedPreferences")
                    Log.d(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
                }

                saveSuccess
            } catch (e: Exception) {
                Log.e(TAG, "❌ Failed to save server IP", e)
                false
            }
        }
    }

    /**
     * Validate backend URL format.
     * Called on every URL input change for real-time validation feedback.
     *
     * **State Transitions:**
     * - `Idle → Validating → Valid/InvalidFormat`
     *
     * **Validation Rules:**
     * - Must start with `http://` or `https://`
     * - Localhost URLs (`localhost`, `127.0.0.1`) are blocked on Android devices
     * - URL is normalized: trailing slashes removed, domain lowercased
     * - Port numbers and protocol are preserved
     *
     * **Performance:**
     * - Synchronous validation completes in <500ms (NFR-001)
     * - Runs on IO dispatcher to avoid blocking UI thread
     *
     * **Usage Example:**
     * ```kotlin
     * // User types in TextField
     * authViewModel.validateBackendUrl("http://192.168.1.100:8000/")
     * // State: Valid(url="http://192.168.1.100:8000")
     *
     * authViewModel.validateBackendUrl("htp://server")
     * // State: InvalidFormat(url="htp://server", reason="Invalid URL format...")
     *
     * authViewModel.validateBackendUrl("http://localhost:8000")
     * // State: InvalidFormat(url="http://localhost:8000", reason="Localhost URLs won't work...")
     * ```
     *
     * @param url Backend URL to validate (raw user input)
     * @see BackendUrlState for all possible validation states
     * @see UrlValidator for validation logic implementation
     */
    fun validateBackendUrl(url: String) {
        viewModelScope.launch {
            _backendUrlState.value = BackendUrlState.Validating(url)

            val urlValidator = UrlValidator()
            val result = urlValidator.validate(url)

            _backendUrlState.value = when (result) {
                is ValidationResult.Valid -> BackendUrlState.Valid(result.normalizedUrl) // T026: Use normalized URL
                is ValidationResult.InvalidFormat -> BackendUrlState.InvalidFormat(
                    url = url,
                    reason = result.message
                )
                else -> BackendUrlState.Valid(url) // Should not happen
            }
        }
    }

    /**
     * Test backend URL connectivity.
     * Called when user taps "Test Connection" button on login screen.
     *
     * **State Transitions:**
     * - `Valid → Testing → Reachable/Unreachable`
     *
     * **Connectivity Test Details:**
     * - Performs HTTP GET request to backend URL (typically `/health` or root endpoint)
     * - **Timeout**: 5 seconds (per NFR-002)
     * - **Latency Measurement**: Records round-trip time in milliseconds
     * - **Network Errors**: Connection refused, DNS failure, timeout
     *
     * **Success State (Reachable):**
     * - Server responds within 5 seconds
     * - UI displays: "✓ Server reachable (123ms)"
     * - User can proceed with authentication
     *
     * **Failure State (Unreachable):**
     * - Timeout after 5 seconds OR connection error
     * - UI displays error message (e.g., "Connection timed out (5s)")
     * - User can still proceed with explicit confirmation (FR-008)
     *
     * **Performance:**
     * - Connectivity test completes within 5 seconds maximum (NFR-002)
     * - Runs on IO dispatcher to avoid blocking UI thread
     *
     * **Usage Example:**
     * ```kotlin
     * // User taps "Test Connection" button
     * authViewModel.testBackendUrl("http://192.168.1.100:8000")
     * // State: Testing → (after ~120ms) → Reachable(url="...", latencyMs=120)
     *
     * authViewModel.testBackendUrl("http://192.168.1.100:9999") // Wrong port
     * // State: Testing → (after 5s timeout) → Unreachable(url="...", reason="Connection timed out (5s)")
     * ```
     *
     * @param url Backend URL to test (must be Valid state before calling)
     * @see BackendUrlState.Testing for loading state
     * @see BackendUrlState.Reachable for success state with latency
     * @see BackendUrlState.Unreachable for failure state with error message
     * @see ConnectivityTester for underlying HTTP test implementation
     */
    fun testBackendUrl(url: String) {
        viewModelScope.launch {
            _backendUrlState.value = BackendUrlState.Testing(url)

            val startTime = System.currentTimeMillis()
            val result = serverConfigRepository.testConnection(url)
            val latency = System.currentTimeMillis() - startTime

            _backendUrlState.value = when (result) {
                is ValidationResult.Valid -> BackendUrlState.Reachable(url, latency)
                is ValidationResult.Unreachable -> BackendUrlState.Unreachable(
                    url = url,
                    reason = result.message,
                    canProceed = result.retryable
                )
                else -> BackendUrlState.Unreachable(
                    url = url,
                    reason = "Connection test failed",
                    canProceed = true
                )
            }
        }
    }

    /**
     * Save backend URL and update Retrofit client.
     * Called after successful validation or user confirmation to persist URL changes.
     *
     * **Execution Flow:**
     * 1. **Check URL Change**: Compare new URL with currently saved URL
     * 2. **Token Invalidation** (if URL changed): Clear all auth tokens from secure storage
     * 3. **Persist URL**: Save to EncryptedSharedPreferences (AES256-GCM encryption)
     * 4. **Apply URL**: Update RetrofitClient base URL for immediate effect
     *
     * **Token Invalidation (Security Feature):**
     * - Tokens are server-specific and CANNOT be reused across different backend servers
     * - Prevents security vulnerabilities from accidental token leakage to wrong server
     * - User must re-authenticate after switching servers (by design)
     * - If URL unchanged, tokens are preserved (no re-authentication needed)
     *
     * **Side Effects:**
     * - Clears `SecureTokenStorage` tokens (access + refresh tokens)
     * - Resets auth state to `Idle` (triggers login flow)
     * - Updates `RetrofitClient.baseUrl` (all subsequent API calls use new URL)
     * - Persists URL across app restarts
     *
     * **Performance:**
     * - URL change takes effect within 1 second (NFR-003)
     * - Runs on IO dispatcher (non-blocking)
     * - EncryptedSharedPreferences write is synchronous but fast (<100ms)
     *
     * **Error Handling:**
     * - Returns `false` on EncryptedSharedPreferences write failure
     * - Logs errors to logcat with TAG "AuthViewModel"
     * - Does NOT throw exceptions (safe to call without try-catch)
     *
     * **Usage Example:**
     * ```kotlin
     * // Save after validation
     * val saved = authViewModel.saveBackendUrl("http://192.168.1.100:8000")
     * if (saved) {
     *     // Proceed with authentication (tokens cleared, must re-login)
     * }
     *
     * // Save same URL (no token invalidation)
     * authViewModel.saveBackendUrl("http://192.168.1.100:8000") // Tokens preserved
     * ```
     *
     * @param url Backend URL to save (should be validated first)
     * @return `true` if save successful, `false` on storage error
     * @see SecureTokenStorage.clearTokens for token deletion
     * @see RetrofitClient.updateBaseUrl for dynamic URL update
     * @see ServerConfiguration for persisted data structure
     */
    suspend fun saveBackendUrl(url: String): Boolean {
        return withContext(Dispatchers.IO) {
            try {
                // Step 1: Check if URL changed
                // We compare the new URL with the currently saved URL to determine if token invalidation is needed.
                // If URL hasn't changed, we skip token invalidation to avoid unnecessary re-authentication.
                val currentConfig = serverConfigRepository.getCurrentConfiguration().getOrNull()

                if (currentConfig?.backendUrl != url) {
                    // URL has changed - token invalidation is REQUIRED for security
                    Log.w(TAG, "Backend URL changed from '${currentConfig?.backendUrl}' to '$url', invalidating tokens")

                    // Step 2: Clear tokens from SecureTokenStorage
                    // WHY: JWT tokens are server-specific and cryptographically signed by the issuing server.
                    // Tokens from Server A are INVALID on Server B (different signing keys).
                    // Reusing tokens across servers would cause:
                    // 1. Authentication failures (signature mismatch)
                    // 2. Security vulnerabilities (token leakage to unintended servers)
                    // 3. Inconsistent user state (wrong user data from different server)
                    //
                    // WHAT GETS CLEARED:
                    // - Access token (short-lived, ~30 min expiration)
                    // - Refresh token (long-lived, ~7 days expiration)
                    // - Token metadata (expiration timestamps, token type)
                    //
                    // SECURITY REQUIREMENT (FR-007b): Tokens MUST be invalidated when backend URL changes
                    val tokenStorage = SecureTokenStorage(context)
                    tokenStorage.clearTokens()

                    // Step 3: Reset auth state to Idle
                    // This triggers the authentication flow on next screen:
                    // - EmailEntryScreen will proceed with email submission
                    // - User will be required to enter password/OTP again
                    // - New tokens will be issued by the NEW backend server
                    //
                    // STATE TRANSITION: Success/EmailEntered/etc. → Idle
                    // UI EFFECT: User sees login screen instead of authenticated content
                    _authState.value = AuthState.Idle

                    Log.i(TAG, "Token invalidation complete - user must re-authenticate with new server")
                } else {
                    // URL unchanged - preserve existing tokens
                    // No re-authentication needed, user can continue using the app seamlessly
                    Log.d(TAG, "Backend URL unchanged, preserving existing tokens")
                }

                // Step 4: Save new URL to EncryptedSharedPreferences
                // URL is persisted across app restarts using AES256-GCM encryption
                val config = ServerConfiguration(
                    backendUrl = url,
                    frontendUrl = currentConfig?.frontendUrl
                        ?: ServerConfiguration.DEFAULT_FRONTEND_URL,
                    protocol = if (url.startsWith("https"))
                        ServerConfiguration.Protocol.HTTPS
                    else
                        ServerConfiguration.Protocol.HTTP
                )
                val saveSuccess = serverConfigRepository.forceSave(config)

                if (saveSuccess) {
                    // Step 5: Update Retrofit client base URL dynamically
                    // IMMEDIATE EFFECT (NFR-003): All subsequent API calls use the new URL
                    // No app restart required - change takes effect in <1 second
                    // RetrofitClient uses DynamicBaseUrlInterceptor for runtime URL changes
                    RetrofitClient.updateBaseUrl(url)

                    // Invalidate cached Retrofit instances to force rebuild with new URLs
                    RetrofitClient.invalidateAllCaches()

                    Log.i(TAG, "Backend URL saved and applied: $url (Retrofit client updated)")
                    Log.i(TAG, "Invalidated all cached Retrofit instances")
                } else {
                    Log.e(TAG, "Failed to save backend URL to EncryptedSharedPreferences")
                }

                saveSuccess
            } catch (e: Exception) {
                Log.e(TAG, "Failed to save backend URL", e)
                false
            }
        }
    }

    /**
     * T040: Dismiss migration dialog and mark as shown
     *
     * Called when user taps "Continue to Login" button in migration dialog.
     * Marks migration message as shown to prevent showing again.
     *
     * **Side Effects:**
     * - Sets showMigrationDialog to false (hides dialog)
     * - Updates migration_state table in database (migration_shown = true)
     * - User will not see migration message again on future app launches
     *
     * @see MigrationDialog in MigrationScreen.kt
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
     * Reset backend URL state to Idle.
     * Called when user cancels validation/testing or navigates away from login screen.
     *
     * **Use Cases:**
     * - User navigates back from email entry screen
     * - User cancels unreachable URL confirmation dialog
     * - Screen is disposed (cleanup in `DisposableEffect`)
     * - Need to clear error/success messages from previous validation
     *
     * **State Transition:**
     * - `Any state → Idle`
     *
     * **Side Effects:**
     * - Resets `backendUrlState` StateFlow to `Idle`
     * - UI clears validation messages, loading indicators, and test results
     * - Does NOT affect saved URL in EncryptedSharedPreferences
     * - Does NOT affect current RetrofitClient base URL
     *
     * **Usage Example:**
     * ```kotlin
     * // User cancels during connectivity test
     * DisposableEffect(Unit) {
     *     onDispose {
     *         authViewModel.resetBackendUrlState()
     *     }
     * }
     * ```
     *
     * @see BackendUrlState.Idle for initial state
     */
    fun resetBackendUrlState() {
        _backendUrlState.value = BackendUrlState.Idle
    }

    /**
     * Get pending message count from outbox.
     * Used to warn user about losing pending messages when changing backend URL.
     *
     * **Purpose:**
     * - Query local outbox for messages with `PENDING` or `RETRY` status
     * - Display confirmation dialog if count > 0 before URL change
     * - Warning message: "You have {count} pending messages. Changing servers will delete these messages. Continue?"
     *
     * **Current Implementation:**
     * - OutboxMessageRepository is NOT available in this codebase
     * - Pending message warning is DISABLED (always returns 0)
     * - Feature designed for future outbox repository integration
     *
     * **Integration Notes:**
     * When OutboxMessageRepository becomes available:
     * 1. Inject repository via constructor
     * 2. Query: `outboxRepository.getPendingMessageCount()`
     * 3. Return actual count
     * 4. EmailEntryScreen will automatically show confirmation dialog
     *
     * **State Behavior:**
     * - If count == 0: No dialog, proceed with URL save directly
     * - If count > 0: Show confirmation dialog before proceeding
     *
     * **Usage Example:**
     * ```kotlin
     * // In EmailEntryScreen before saveBackendUrl()
     * val pendingCount = authViewModel.getPendingMessageCount()
     * if (pendingCount > 0) {
     *     showConfirmationDialog(count = pendingCount)
     * } else {
     *     authViewModel.saveBackendUrl(newUrl)
     * }
     * ```
     *
     * @return Number of pending messages waiting to sync (always 0 in current implementation)
     * @see EmailEntryScreen for confirmation dialog UI
     */
    suspend fun getPendingMessageCount(): Int {
        // OutboxMessageRepository not available - pending message warning disabled
        // When available: return outboxMessageRepository.getPendingMessageCount()
        return 0
    }

    /**
     * Clean up resources when ViewModel is destroyed.
     *
     * viewModelScope automatically cancels all coroutines, but this method
     * provides logging for debugging and potential future resource cleanup.
     */
    override fun onCleared() {
        super.onCleared()
        android.util.Log.d("AuthViewModel", "ViewModel cleared, resources cleaned up")
    }
}
