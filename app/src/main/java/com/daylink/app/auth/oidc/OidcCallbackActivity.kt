package com.daylink.app.auth.oidc

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.daylink.app.MainActivity
import com.google.firebase.crashlytics.FirebaseCrashlytics
import dagger.hilt.android.AndroidEntryPoint
import net.openid.appauth.AuthorizationException
import net.openid.appauth.AuthorizationResponse
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * OidcCallbackActivity - Handles OAuth 2.0 callback deep link
 *
 * Purpose: Receives deep link callback from auth service after user authentication.
 * Extracts authorization code and state parameter, validates state for CSRF protection,
 * exchanges code for tokens, and navigates to MainActivity on success.
 *
 * Deep link scheme: com.daylink.app:/oauth2redirect/callback
 * Example callback: com.daylink.app:/oauth2redirect/callback?code=abc123&state=xyz789
 *
 * Flow:
 * 1. User completes authentication in Chrome Custom Tabs
 * 2. Auth service redirects to callback URL (this activity)
 * 3. Activity receives intent with authorization code and state
 * 4. Extract and validate callback parameters
 * 5. Exchange authorization code for tokens (via OidcAuthManager)
 * 6. Save tokens to encrypted storage
 * 7. Navigate to MainActivity (authenticated user)
 * 8. Finish this activity (cleanup)
 *
 * Error handling:
 * - Invalid callback parameters: Show error toast, return to login
 * - State validation failure (CSRF attack): Show error, return to login
 * - Token exchange failure: Show error, return to login
 * - Network errors: Show error with retry option
 *
 * Feature: 029-android-oidc-authentication
 * Reference: specs/029-android-oidc-authentication/spec.md (User Story 1)
 *
 * Manifest configuration (already configured in Phase 1):
 * ```xml
 * <activity
 *     android:name=".auth.oidc.OidcCallbackActivity"
 *     android:exported="true"
 *     android:launchMode="singleTop">
 *     <intent-filter>
 *         <action android:name="android.intent.action.VIEW" />
 *         <category android:name="android.intent.category.DEFAULT" />
 *         <category android:name="android.intent.category.BROWSABLE" />
 *         <data
 *             android:scheme="com.daylink.app"
 *             android:host="oauth2redirect"
 *             android:path="/callback" />
 *     </intent-filter>
 * </activity>
 * ```
 */
@AndroidEntryPoint
class OidcCallbackActivity : ComponentActivity() {
    companion object {
        private const val TAG = "OidcCallbackActivity"
        private const val PREF_NAME = "oidc_perf_metrics"
        private const val KEY_AUTH_START_TIME = "auth_start_time"
    }

    @Inject
    lateinit var authManager: OidcAuthManager

    private val crashlytics = FirebaseCrashlytics.getInstance()
    private var authStartTime: Long = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        Log.d("DAYLINK_DEBUG", "=== OidcCallbackActivity.onCreate ===")

        // Check what server configuration is currently in use
        try {
            val configDataSource = com.daylink.app.data.config.ServerConfigDataSource(applicationContext)
            val currentConfig = configDataSource.getConfiguration()
            Log.d("DAYLINK_DEBUG", "Current server configuration at callback:")
            Log.d("DAYLINK_DEBUG", "  usesInstanceDiscovery = ${currentConfig.usesInstanceDiscovery}")
            Log.d("DAYLINK_DEBUG", "  instanceUrl = '${currentConfig.instanceUrl}'")
            Log.d("DAYLINK_DEBUG", "  backendUrl = '${currentConfig.backendUrl}'")
            Log.d("DAYLINK_DEBUG", "  authUrl = '${currentConfig.authUrl}'")
        } catch (e: Exception) {
            Log.e("DAYLINK_DEBUG", "Failed to read config in OidcCallbackActivity: ${e.message}")
        }

        // Load auth start time for total authentication time calculation (T077)
        authStartTime = getSharedPreferences(PREF_NAME, MODE_PRIVATE)
            .getLong(KEY_AUTH_START_TIME, 0L)

        // Handle callback intent
        handleAuthorizationCallback(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleAuthorizationCallback(intent)
    }

    /**
     * Handle authorization callback
     *
     * Extracts authorization response from callback intent.
     * Validates state parameter for CSRF protection.
     * Exchanges authorization code for tokens.
     * Navigates to MainActivity on success or login screen on failure.
     *
     * @param intent Intent containing callback parameters (code, state, error)
     */
    private fun handleAuthorizationCallback(intent: Intent?) {
        if (intent == null) {
            Log.e(TAG, "Intent is null, cannot handle callback")
            handleError("Invalid callback: no intent data")
            return
        }

        try {
            // First try AppAuth's parsing (if coming from RedirectUriReceiverActivity)
            var authResponse = AuthorizationResponse.fromIntent(intent)
            var authException = AuthorizationException.fromIntent(intent)

            // If AppAuth parsing failed, manually parse the deep link URI
            if (authResponse == null && authException == null) {
                val uri = intent.data
                if (uri != null) {
                    Log.d(TAG, "Parsing deep link URI: $uri")

                    // Extract authorization code and state from URI
                    val code = uri.getQueryParameter("code")
                    val state = uri.getQueryParameter("state")
                    val error = uri.getQueryParameter("error")

                    if (error != null) {
                        // OAuth error response
                        val errorDescription = uri.getQueryParameter("error_description")
                        Log.e(TAG, "OAuth error: $error - $errorDescription")
                        handleError("Authentication failed: $error")
                        return
                    }

                    if (code != null && state != null) {
                        // Successful authorization - exchange code for tokens manually
                        Log.d(TAG, "Authorization successful, code: ${code.take(10)}..., state: $state")
                        lifecycleScope.launch {
                            try {
                                val authState = authManager.performTokenExchange(code, state)
                                Log.d(TAG, "Token exchange successful")
                                navigateToMain()
                            } catch (e: OidcAuthException) {
                                Log.e(TAG, "Token exchange failed: ${e.message}", e)
                                handleError(e.message ?: "Authentication failed. Please try again.")
                            } catch (e: Exception) {
                                Log.e(TAG, "Token exchange failed with unexpected error", e)
                                handleError("Authentication failed. Please try again.")
                            }
                        }
                        return
                    } else {
                        Log.e(TAG, "Missing code or state in callback URI")
                        handleError("Invalid callback parameters")
                        return
                    }
                }
            }

            when {
                authException != null -> {
                    // Handle authorization error (user cancelled, network error, etc.)
                    handleAuthorizationException(authException)
                }
                authResponse != null -> {
                    // Handle successful authorization (exchange code for tokens)
                    handleAuthorizationResponse(authResponse)
                }
                else -> {
                    // Invalid callback (missing required parameters)
                    Log.e(TAG, "Invalid callback: no response or exception found")
                    Log.e(TAG, "Intent data: ${intent.data}")
                    Log.e(TAG, "Intent action: ${intent.action}")
                    Log.e(TAG, "Intent extras: ${intent.extras}")
                    handleError("Invalid callback parameters")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error processing callback", e)
            handleError("Failed to process callback: ${e.message}")
        }
    }

    /**
     * Handle authorization response (successful authorization)
     *
     * Exchanges authorization code for tokens via OidcAuthManager.
     * Saves tokens to encrypted storage.
     * Navigates to MainActivity on success.
     *
     * Performance tracking (T077): Measures total authentication time from button tap to completion
     *
     * @param authResponse AuthorizationResponse containing authorization code and state
     */
    private fun handleAuthorizationResponse(authResponse: AuthorizationResponse) {
        Log.d(TAG, "Authorization successful, exchanging code for tokens")
        Log.d(TAG, "Authorization code: ${authResponse.authorizationCode?.take(10)}... (truncated)")
        Log.d(TAG, "State parameter: ${authResponse.state}")

        Log.d("DAYLINK_DEBUG", "=== handleAuthorizationResponse - About to exchange token ===")

        // Exchange authorization code for tokens (async)
        lifecycleScope.launch {
            try {
                Log.d("DAYLINK_DEBUG", "Calling authManager.performTokenExchange...")
                val authState = authManager.performTokenExchange(authResponse)
                Log.d("DAYLINK_DEBUG", "Token exchange completed successfully")

                Log.d(TAG, "Token exchange successful")
                Log.d(TAG, "Access token expiry: ${authState.accessTokenExpiration}")

                // T077: Log total authentication time (target: <10s) - SC-001
                if (authStartTime > 0) {
                    val totalAuthTime = System.currentTimeMillis() - authStartTime
                    Log.i(TAG, "Performance: Total authentication time: ${totalAuthTime}ms (target: <10000ms)")
                    crashlytics.log("Performance: Total authentication time: ${totalAuthTime}ms")

                    // Clear stored start time
                    getSharedPreferences(PREF_NAME, MODE_PRIVATE).edit()
                        .remove(KEY_AUTH_START_TIME)
                        .apply()

                    // Log warning if exceeds target
                    if (totalAuthTime > 10000) {
                        Log.w(TAG, "Performance: Total authentication time exceeded target (${totalAuthTime}ms > 10000ms)")
                        crashlytics.log("Performance WARNING: Total auth time exceeded target: ${totalAuthTime}ms")
                    }
                }

                // Navigate to MainActivity (authenticated user)
                navigateToMain()
            } catch (e: OidcAuthException) {
                // Handle OIDC-specific errors with user-friendly messages
                Log.e(TAG, "Token exchange failed: ${e.message}", e)
                crashlytics.log("OIDC Callback: Token exchange failed - ${e.javaClass.simpleName}")
                crashlytics.recordException(e)
                handleError(e.message ?: "Authentication failed. Please try again.")
            } catch (e: Exception) {
                // Handle unexpected errors
                Log.e(TAG, "Token exchange failed with unexpected error", e)
                crashlytics.log("OIDC Callback: Unexpected token exchange error")
                crashlytics.recordException(e)
                handleError("Authentication failed. Please try again.")
            }
        }
    }

    /**
     * Handle authorization exception (authorization error)
     *
     * Handles errors from authorization flow:
     * - User cancelled authentication (no error message shown)
     * - Network errors
     * - Invalid request parameters
     * - Server errors
     *
     * @param exception AuthorizationException containing error details
     */
    private fun handleAuthorizationException(exception: AuthorizationException) {
        // Check if user cancelled authentication (user closed Chrome Custom Tabs)
        if (isUserCancellation(exception)) {
            Log.d(TAG, "User cancelled authentication (closed Chrome Custom Tabs)")
            crashlytics.log("OIDC Callback: User cancelled authentication")
            // Return to login screen without showing error message
            returnToLoginScreen(showError = false)
            return
        }

        // Check if this is invalid callback parameters
        if (isInvalidCallback(exception)) {
            Log.e(TAG, "Invalid callback parameters", exception)
            crashlytics.log("OIDC Callback: Invalid callback parameters")
            crashlytics.recordException(exception)
            handleError("Authentication failed. Invalid callback. Please try again.")
            return
        }

        // Handle other error types
        when (exception.type) {
            AuthorizationException.TYPE_GENERAL_ERROR -> {
                // General error (network, server, etc.)
                val errorMessage = exception.errorDescription ?: "Unknown error"
                Log.e(TAG, "Authorization failed: $errorMessage", exception)
                crashlytics.log("OIDC Callback: General error - $errorMessage")
                crashlytics.recordException(exception)
                handleError("Authentication failed: $errorMessage")
            }
            AuthorizationException.TYPE_OAUTH_AUTHORIZATION_ERROR -> {
                // OAuth error from auth service
                val errorMessage = exception.error ?: "Unknown OAuth error"
                Log.e(TAG, "OAuth error: $errorMessage", exception)
                crashlytics.log("OIDC Callback: OAuth error - $errorMessage")
                crashlytics.recordException(exception)
                handleError("Authentication failed: $errorMessage")
            }
            AuthorizationException.TYPE_OAUTH_TOKEN_ERROR -> {
                // Token exchange error (should not happen in callback)
                Log.e(TAG, "Token error in callback: ${exception.error}", exception)
                crashlytics.log("OIDC Callback: Token error - ${exception.error}")
                crashlytics.recordException(exception)
                handleError("Authentication failed: ${exception.error}")
            }
            AuthorizationException.TYPE_RESOURCE_SERVER_AUTHORIZATION_ERROR -> {
                // Resource server error (should not happen in callback)
                Log.e(TAG, "Resource server error in callback: ${exception.error}", exception)
                crashlytics.log("OIDC Callback: Resource server error - ${exception.error}")
                crashlytics.recordException(exception)
                handleError("Authentication failed: ${exception.error}")
            }
            else -> {
                // Unknown error type
                Log.e(TAG, "Unknown authorization error: ${exception.error}", exception)
                crashlytics.log("OIDC Callback: Unknown error - ${exception.error}")
                crashlytics.recordException(exception)
                handleError("Authentication failed: Unknown error")
            }
        }
    }

    /**
     * Check if exception represents user cancellation
     *
     * Detects when user closed Chrome Custom Tabs or pressed back button.
     * User cancellation is not an error - just return to login screen.
     *
     * @param exception AuthorizationException to check
     * @return true if user cancelled, false otherwise
     */
    private fun isUserCancellation(exception: AuthorizationException): Boolean {
        // User cancellation is indicated by:
        // - General error type
        // - Error code: "user_cancelled_authorization" or similar
        // - Error description contains "user" and "cancel"
        val errorCode = exception.error ?: ""
        val errorDescription = exception.errorDescription ?: ""

        return exception.type == AuthorizationException.TYPE_GENERAL_ERROR &&
                (errorCode.contains("user", ignoreCase = true) ||
                 errorCode.contains("cancel", ignoreCase = true) ||
                 errorDescription.contains("user", ignoreCase = true) && errorDescription.contains("cancel", ignoreCase = true))
    }

    /**
     * Check if exception represents invalid callback parameters
     *
     * Detects when callback is missing required parameters (code, state).
     *
     * @param exception AuthorizationException to check
     * @return true if invalid callback, false otherwise
     */
    private fun isInvalidCallback(exception: AuthorizationException): Boolean {
        val errorCode = exception.error ?: ""
        val errorDescription = exception.errorDescription ?: ""

        return errorCode.contains("invalid", ignoreCase = true) ||
                errorDescription.contains("invalid", ignoreCase = true)
    }

    /**
     * Handle error
     *
     * Shows error message to user (toast).
     * Returns to login screen.
     * Finishes this activity.
     *
     * @param errorMessage Error message to display
     */
    private fun handleError(errorMessage: String) {
        Log.e(TAG, "Callback error: $errorMessage")

        // Show error toast to user
        Toast.makeText(this, errorMessage, Toast.LENGTH_LONG).show()

        // Return to login screen with error
        returnToLoginScreen(showError = true)
    }

    /**
     * Return to login screen
     *
     * Navigates back to login screen.
     * If showError is false, no error message is shown (e.g., user cancellation).
     * If showError is true, error toast is already shown by handleError().
     *
     * @param showError Whether error message was shown to user
     */
    private fun returnToLoginScreen(showError: Boolean) {
        if (!showError) {
            Log.d(TAG, "Returning to login screen (no error)")
        } else {
            Log.d(TAG, "Returning to login screen (error shown)")
        }

        // Navigate to MainActivity which will detect no authentication and show login screen
        val intent = Intent(this, com.daylink.app.MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            putExtra("AUTH_FAILED", true)
            if (showError) {
                putExtra("ERROR_MESSAGE", "Authentication failed. Please try again.")
            }
        }
        startActivity(intent)
        finish()
    }

    /**
     * Navigate to MainActivity
     *
     * Launches MainActivity with flags to clear navigation stack.
     * Finishes this activity to prevent back navigation to callback.
     *
     * **Device Registration Flow**:
     * Device registration is handled in MainActivity.onResume() AFTER workspace sync completes.
     * This ensures we have a workspace ID available when registering the device.
     *
     * **Why not register here?**:
     * - Workspace sync happens in MainActivity.initializeMainApp()
     * - If we register here, workspace might not be synced yet
     * - DeviceRegistrationManager requires workspace ID to register
     * - Registration would fail with "No workspace selected"
     */
    private fun navigateToMain() {
        Log.d(TAG, "Navigating to MainActivity (authenticated)")
        Log.d(TAG, "Device registration will occur in MainActivity after workspace sync")

        // Launch MainActivity (device registration happens in onResume after workspace sync)
        val intent = Intent(this, MainActivity::class.java)
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        startActivity(intent)
        finish()
    }

    override fun onDestroy() {
        super.onDestroy()
        // Don't dispose AuthorizationService here because:
        // 1. OidcAuthManager is a singleton that may still be in use
        // 2. Token exchange is async and may still be running when activity is destroyed
        // 3. AuthorizationService will be disposed when truly needed (e.g., on logout)
        Log.d(TAG, "OidcCallbackActivity destroyed (AuthorizationService NOT disposed, still needed for token exchange)")
    }
}
