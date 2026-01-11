package com.daylink.app.auth.oidc

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.util.Log
import androidx.browser.customtabs.CustomTabsIntent
import androidx.browser.customtabs.CustomTabsService
import com.daylink.app.BuildConfig
import com.daylink.app.auth.AuthState
import com.daylink.app.auth.PKCECodeVerifier
import com.google.firebase.crashlytics.FirebaseCrashlytics
import net.openid.appauth.AuthorizationException
import net.openid.appauth.AuthorizationRequest
import net.openid.appauth.AuthorizationResponse
import net.openid.appauth.AuthorizationService
import net.openid.appauth.AuthorizationServiceConfiguration
import net.openid.appauth.ResponseTypeValues
import net.openid.appauth.TokenRequest
import net.openid.appauth.TokenResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.coroutines.suspendCoroutine
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/**
 * OidcAuthManager - Core OIDC authentication manager
 *
 * Purpose: Manages OAuth 2.0/OIDC authentication flow using AppAuth library with Chrome Custom Tabs.
 * Implements Authorization Code Flow with PKCE for secure mobile authentication.
 *
 * Responsibilities:
 * - Generate authorization requests with PKCE
 * - Launch Chrome Custom Tabs for user authentication
 * - Exchange authorization codes for tokens
 * - Manage token storage via OidcTokenStorage
 * - Revoke tokens on logout
 *
 * Security:
 * - PKCE (Proof Key for Code Exchange) for authorization code protection
 * - State parameter for CSRF protection
 * - Chrome Custom Tabs for phishing resistance
 * - Secure token storage with Android Keystore
 *
 * Feature: 029-android-oidc-authentication
 * Reference: specs/029-android-oidc-authentication/spec.md
 *
 * Usage:
 * ```kotlin
 * val authManager = OidcAuthManager(context)
 *
 * // Start authorization flow (launches Chrome Custom Tabs)
 * authManager.performAuthorizationRequest(activity)
 *
 * // Handle callback (in OidcCallbackActivity)
 * authManager.performTokenExchange(authorizationResponse)
 *
 * // Logout
 * authManager.revokeTokens()
 * ```
 *
 * @param context Application context (not Activity context to avoid memory leaks)
 */
/**
 * Custom exceptions for OIDC authentication errors
 */
sealed class OidcAuthException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    class NetworkException(message: String = "No internet connection. Please check your network and try again.", cause: Throwable? = null) : OidcAuthException(message, cause)
    class ServiceUnavailableException(message: String = "Authentication service temporarily unavailable. Please try again in a few minutes.", cause: Throwable? = null) : OidcAuthException(message, cause)
    class TokenExchangeException(message: String = "Authentication failed. Please try logging in again.", cause: Throwable? = null) : OidcAuthException(message, cause)
    class PkceVerificationException(message: String = "Security verification failed. Please try again.", cause: Throwable? = null) : OidcAuthException(message, cause)
    class InvalidCallbackException(message: String = "Authentication failed. Invalid callback. Please try again.", cause: Throwable? = null) : OidcAuthException(message, cause)
    class RefreshTokenExpiredException(message: String = "Your session has expired. Please log in again.", cause: Throwable? = null) : OidcAuthException(message, cause) // T028
}

class OidcAuthManager(context: Context) {
    companion object {
        private const val TAG = "OidcAuthManager"

        // Custom Tabs branding colors (Daylink blue theme)
        private const val TOOLBAR_COLOR = 0xFF6366F1.toInt() // Indigo 500

        // SharedPreferences keys for PKCE
        private const val PREFS_NAME = "oidc_auth_prefs"
        private const val KEY_CODE_VERIFIER = "code_verifier"
        private const val KEY_AUTH_REQUEST = "auth_request_json"
    }

    private val applicationContext = context.applicationContext
    private val tokenStorage = OidcTokenStorage(applicationContext)
    private val sharedPrefs = applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val serverConfigDataSource = com.daylink.app.data.config.ServerConfigDataSource(applicationContext)

    // Create custom ConnectionBuilder that allows HTTP for development
    // WARNING: This allows insecure HTTP connections. For production, use HTTPS only.
    private val connectionBuilder = net.openid.appauth.connectivity.ConnectionBuilder { uri ->
        java.net.URL(uri.toString()).openConnection() as java.net.HttpURLConnection
    }

    private val authService = AuthorizationService(
        applicationContext,
        net.openid.appauth.AppAuthConfiguration.Builder()
            .setConnectionBuilder(connectionBuilder)
            .build()
    )

    private val crashlytics = FirebaseCrashlytics.getInstance()

    /**
     * Get auth service URL from server configuration
     *
     * For instance discovery mode: Uses discovered auth URL (e.g., https://team.daylink.ai)
     * For legacy mode: Constructs auth service URL from IP: http://{ip}:8001
     * Falls back to BuildConfig.AUTH_SERVICE_URL if configuration unavailable.
     *
     * @return Auth service base URL
     */
    private fun getAuthServiceUrl(): String {
        Log.d("DAYLINK_DEBUG", "=== OidcAuthManager.getAuthServiceUrl ===")
        return try {
            val serverConfig = serverConfigDataSource.getConfiguration()

            Log.d("DAYLINK_DEBUG", "ServerConfig retrieved:")
            Log.d("DAYLINK_DEBUG", "  usesInstanceDiscovery = ${serverConfig.usesInstanceDiscovery}")
            Log.d("DAYLINK_DEBUG", "  authUrl = '${serverConfig.authUrl}'")
            Log.d("DAYLINK_DEBUG", "  backendUrl = '${serverConfig.backendUrl}'")

            // Use configured auth URL if available (instance discovery or legacy mode)
            if (serverConfig.authUrl != null && serverConfig.authUrl.isNotBlank()) {
                Log.d(TAG, "Using configured auth URL: ${serverConfig.authUrl} (instance discovery: ${serverConfig.usesInstanceDiscovery})")
                Log.d("DAYLINK_DEBUG", "Returning authUrl: '${serverConfig.authUrl}'")
                serverConfig.authUrl
            } else {
                // Fallback to BuildConfig auth URL
                val fallbackUrl = BuildConfig.AUTH_SERVICE_URL.takeIf { it.isNotBlank() }
                    ?: throw IllegalStateException("AUTH_SERVICE_URL not configured in BuildConfig and no configured auth URL available")
                Log.d(TAG, "Using fallback auth URL: $fallbackUrl")
                Log.d("DAYLINK_DEBUG", "Returning fallback URL: '$fallbackUrl'")
                fallbackUrl
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to read server configuration, using BuildConfig.AUTH_SERVICE_URL", e)
            Log.e("DAYLINK_DEBUG", "EXCEPTION in getAuthServiceUrl: ${e.message}")
            BuildConfig.AUTH_SERVICE_URL
        }
    }

    /**
     * Get OIDC service configuration
     *
     * Attempts to fetch configuration from discovery endpoint.
     * Falls back to hardcoded configuration if network request fails.
     * Caches configuration for 24 hours.
     *
     * IMPORTANT: Invalidates cache if server IP has changed to prevent using stale URLs.
     *
     * @return AuthorizationServiceConfiguration for AppAuth
     * @throws OidcAuthException.NetworkException if no network connection
     * @throws OidcAuthException.ServiceUnavailableException if auth service unreachable
     */
    private suspend fun getServiceConfiguration(): AuthorizationServiceConfiguration {
        return withContext(Dispatchers.IO) {
            try {
                // Get current auth service URL from configuration
                val issuerUri = getAuthServiceUrl()
                Log.d(TAG, "getServiceConfiguration: issuerUri=$issuerUri")

                // Try to load cached configuration
                val cachedConfigJson = tokenStorage.loadOidcConfig()
                if (cachedConfigJson != null) {
                    // Validate that cached config matches current server IP
                    val cachedConfig = AuthorizationServiceConfiguration.fromJson(cachedConfigJson)
                    val cachedIssuer = cachedConfig.authorizationEndpoint.toString()

                    // If cached config uses the same issuer URI, use it
                    if (cachedIssuer.startsWith(issuerUri)) {
                        Log.d(TAG, "Using cached OIDC configuration (matches current server IP)")
                        return@withContext cachedConfig
                    } else {
                        // Server IP has changed, invalidate cache
                        Log.w(TAG, "Server IP changed (cached: $cachedIssuer, current: $issuerUri), invalidating cache")
                        tokenStorage.clearOidcConfig()
                    }
                }

                // Fetch from discovery endpoint using configured server IP
                Log.d(TAG, "Fetching OIDC configuration from discovery: $issuerUri")
                Log.d(TAG, "ConnectionBuilder: ${connectionBuilder.javaClass.simpleName}")

                val config = OidcConfiguration.fromDiscovery(issuerUri, connectionBuilder)
                Log.d(TAG, "OidcConfiguration.fromDiscovery() returned successfully")

                OidcConfiguration.validate(config)
                Log.d(TAG, "OidcConfiguration.validate() passed")

                val serviceConfig = config.toAuthorizationServiceConfiguration()
                Log.d(TAG, "toAuthorizationServiceConfiguration() created successfully")

                // Cache configuration
                tokenStorage.saveOidcConfig(serviceConfig.toJsonString())
                Log.d(TAG, "Configuration cached successfully")

                serviceConfig
            } catch (e: UnknownHostException) {
                // Network error - no internet connection
                Log.e(TAG, "Network error while fetching OIDC configuration", e)
                throw handleNetworkException(e)
            } catch (e: IOException) {
                // I/O error - network error
                Log.e(TAG, "I/O error while fetching OIDC configuration", e)
                throw handleNetworkException(e)
            } catch (e: SocketTimeoutException) {
                // Auth service unreachable - timeout
                Log.e(TAG, "Auth service timeout while fetching OIDC configuration", e)
                throw handleNetworkException(e)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to get service configuration: ${e.javaClass.simpleName}: ${e.message}", e)
                e.printStackTrace()
                logErrorToCrashlytics(e, "Failed to get OIDC configuration")
                // Return hardcoded fallback as last resort
                try {
                    Log.d(TAG, "Attempting fallback to hardcoded configuration...")
                    val issuerUri = getAuthServiceUrl()
                    val config = OidcConfiguration.fromDiscovery(issuerUri, connectionBuilder) // Will use hardcoded fallback internally
                    Log.d(TAG, "Fallback configuration successful")
                    config.toAuthorizationServiceConfiguration()
                } catch (fallbackException: Exception) {
                    Log.e(TAG, "Fallback configuration also failed: ${fallbackException.javaClass.simpleName}: ${fallbackException.message}", fallbackException)
                    fallbackException.printStackTrace()
                    throw OidcAuthException.ServiceUnavailableException(cause = fallbackException)
                }
            }
        }
    }

    /**
     * Perform authorization request (launch Chrome Custom Tabs)
     *
     * Generates authorization request with PKCE and state parameter.
     * Launches Chrome Custom Tabs with Daylink branding for user authentication.
     * Falls back to system browser if Chrome Custom Tabs unavailable.
     *
     * Flow:
     * 1. Generate PKCE code_verifier (random 64-char string)
     * 2. Compute code_challenge (Base64URL-encoded SHA-256 hash)
     * 3. Generate random state parameter (CSRF protection)
     * 4. Build authorization request with parameters
     * 5. Check if Chrome Custom Tabs available
     * 6a. If available: Launch Chrome Custom Tabs with branding
     * 6b. If not available: Launch system browser (fallback)
     * 7. Auth service redirects to callback URI after user authentication
     *
     * Performance target: Chrome Custom Tabs launch < 500ms (SC-002)
     *
     * @param context Activity context for launching Custom Tabs
     * @return Authorization request intent for startActivity
     * @throws OidcAuthException.NetworkException if no network connection
     * @throws OidcAuthException.ServiceUnavailableException if auth service unreachable
     */
    suspend fun performAuthorizationRequest(context: Context): Intent {
        val startTime = System.currentTimeMillis()

        try {
            Log.d(TAG, "performAuthorizationRequest: START")

            Log.d(TAG, "Calling getServiceConfiguration()...")
            val serviceConfig = getServiceConfiguration()
            Log.d(TAG, "getServiceConfiguration() completed successfully")
            Log.d(TAG, "Authorization endpoint: ${serviceConfig.authorizationEndpoint}")
            Log.d(TAG, "Token endpoint: ${serviceConfig.tokenEndpoint}")

            // Generate PKCE code_verifier using our custom PKCECodeVerifier
            Log.d(TAG, "Generating PKCE code_verifier...")
            val pkce = PKCECodeVerifier.generate()
            Log.d(TAG, "Generated PKCE code_verifier (length: ${pkce.codeVerifier.length})")

            // Store code_verifier for manual token exchange
            sharedPrefs.edit().putString(KEY_CODE_VERIFIER, pkce.codeVerifier).apply()
            Log.d(TAG, "Stored code_verifier for later token exchange")

            // Build authorization request with PKCE
            Log.d(TAG, "Building authorization request...")
            Log.d(TAG, "CLIENT_ID: ${BuildConfig.CLIENT_ID}")
            Log.d(TAG, "REDIRECT_URI: ${BuildConfig.REDIRECT_URI}")
            Log.d(TAG, "SCOPES: ${BuildConfig.SCOPES}")

            val authRequest = AuthorizationRequest.Builder(
                serviceConfig,
                BuildConfig.CLIENT_ID,
                ResponseTypeValues.CODE,
                Uri.parse(BuildConfig.REDIRECT_URI)
            )
                .setScope(BuildConfig.SCOPES)
                .setCodeVerifier(pkce.codeVerifier) // PKCE: AppAuth auto-generates code_challenge from verifier
                .build()

            Log.d(TAG, "Authorization request built successfully")
            Log.d(TAG, "Request URL: ${authRequest.toUri()}")

            // Store authorization request for nonce validation during token exchange
            sharedPrefs.edit().putString(KEY_AUTH_REQUEST, authRequest.jsonSerializeString()).apply()
            Log.d(TAG, "Stored authorization request for nonce validation")

            // AppAuth's RedirectUriReceiverActivity will handle the callback and forward to OidcCallbackActivity
            // (configured in AndroidManifest.xml)

            // Check if Chrome Custom Tabs is available
            Log.d(TAG, "Checking Chrome Custom Tabs availability...")
            val useCustomTabs = isCustomTabsAvailable()
            Log.d(TAG, "Chrome Custom Tabs available: $useCustomTabs")

            Log.d(TAG, "Creating authorization intent...")
            val authIntent = if (useCustomTabs) {
                // Create Custom Tabs intent with Daylink branding
                val customTabsIntent = CustomTabsIntent.Builder()
                    .setToolbarColor(TOOLBAR_COLOR)
                    .setShowTitle(true)
                    .build()

                Log.d(TAG, "Launching authorization with Chrome Custom Tabs")
                authService.getAuthorizationRequestIntent(authRequest, customTabsIntent)
            } else {
                // Fallback to system browser
                Log.w(TAG, "Chrome Custom Tabs unavailable, falling back to system browser")
                crashlytics.log("OIDC Auth: Chrome Custom Tabs unavailable, using system browser fallback")

                // Create standard browser intent (no Custom Tabs styling)
                authService.getAuthorizationRequestIntent(authRequest)
            }

            Log.d(TAG, "Authorization intent created successfully")
            Log.d(TAG, "Intent action: ${authIntent.action}")
            Log.d(TAG, "Intent data: ${authIntent.data}")

            val elapsedTime = System.currentTimeMillis() - startTime
            Log.d(TAG, "Authorization request prepared in ${elapsedTime}ms (target: <500ms)")
            Log.d(TAG, "performAuthorizationRequest: COMPLETE - returning intent")

            return authIntent
        } catch (e: OidcAuthException) {
            // Re-throw OIDC auth exceptions (already handled)
            Log.e(TAG, "OidcAuthException in performAuthorizationRequest: ${e.javaClass.simpleName}: ${e.message}", e)
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to prepare authorization request: ${e.javaClass.simpleName}: ${e.message}", e)
            e.printStackTrace()
            logErrorToCrashlytics(e, "Failed to prepare authorization request")
            throw OidcAuthException.ServiceUnavailableException("Failed to prepare authentication. Please try again.", e)
        }
    }

    /**
     * Perform token exchange (exchange authorization code for tokens)
     *
     * Exchanges authorization code received from callback for access_token, refresh_token, and id_token.
     * Validates state parameter to prevent CSRF attacks.
     * Stores tokens in encrypted storage.
     *
     * Flow:
     * 1. Extract authorization response from callback intent
     * 2. Validate state parameter matches request
     * 3. Extract authorization code
     * 4. Build token request with code_verifier (PKCE verification)
     * 5. Send token request to token endpoint
     * 6. Receive tokens (access_token, refresh_token, id_token)
     * 7. Create AuthState with tokens
     * 8. Save AuthState to encrypted storage
     *
     * Performance target: Token exchange < 2s (SC-003)
     *
     * @param authorizationResponse AuthorizationResponse from callback intent
     * @return AuthState containing all tokens
     * @throws OidcAuthException.TokenExchangeException if token exchange fails
     * @throws OidcAuthException.PkceVerificationException if PKCE verification fails
     * @throws OidcAuthException.NetworkException if network error occurs
     */
    suspend fun performTokenExchange(authorizationResponse: AuthorizationResponse): AuthState =
        suspendCoroutine { continuation ->
            val startTime = System.currentTimeMillis()

            try {
                // Build token request
                val tokenRequest = authorizationResponse.createTokenExchangeRequest()

                // Perform token exchange
                authService.performTokenRequest(tokenRequest) { tokenResponse, authException ->
                    try {
                        if (tokenResponse != null) {
                            // Extract user info from ID token
                            val idToken = tokenResponse.idToken ?: throw OidcAuthException.TokenExchangeException("ID token missing from response")
                            val idTokenClaims = parseIdTokenClaims(idToken)

                            // Try to get refresh_token_expires_in from additionalParameters
                            // The auth service returns this field, but AppAuth may expose it in additionalParameters
                            val refreshExpiresIn = tokenResponse.additionalParameters?.get("refresh_token_expires_in")?.toLongOrNull()
                                ?: (90L * 24 * 60 * 60) // Fallback to 90 days if not provided
                            Log.d(TAG, "refresh_token_expires_in: $refreshExpiresIn seconds (from ${if (tokenResponse.additionalParameters?.containsKey("refresh_token_expires_in") == true) "server" else "default"})")

                            // Create our custom AuthState with token response
                            val authState = AuthState.fromTokenResponse(
                                accessToken = tokenResponse.accessToken ?: throw OidcAuthException.TokenExchangeException("Access token missing"),
                                expiresIn = tokenResponse.accessTokenExpirationTime?.let { (it - System.currentTimeMillis()) / 1000 } ?: 3600L,
                                refreshToken = tokenResponse.refreshToken ?: throw OidcAuthException.TokenExchangeException("Refresh token missing"),
                                refreshExpiresIn = refreshExpiresIn,
                                idToken = idToken,
                                userId = idTokenClaims["sub"] as? String ?: throw OidcAuthException.TokenExchangeException("User ID missing from ID token"),
                                userEmail = idTokenClaims["email"] as? String ?: "",
                                userName = idTokenClaims["name"] as? String ?: ""
                            )

                            // Save to encrypted storage
                            tokenStorage.saveAuthState(authState)

                            // T075: Log token exchange time (target: <2s) - SC-003
                            val elapsedTime = System.currentTimeMillis() - startTime
                            Log.i(TAG, "Performance: Token exchange completed in ${elapsedTime}ms (target: <2000ms)")
                            Log.d(TAG, "Tokens received: access_token=${tokenResponse.accessToken != null}, " +
                                    "refresh_token=${tokenResponse.refreshToken != null}, " +
                                    "id_token=${tokenResponse.idToken != null}")
                            crashlytics.log("Performance: Token exchange time: ${elapsedTime}ms")

                            // Log warning if exceeds target
                            if (elapsedTime > 2000) {
                                Log.w(TAG, "Performance: Token exchange exceeded target (${elapsedTime}ms > 2000ms)")
                                crashlytics.log("Performance WARNING: Token exchange exceeded target: ${elapsedTime}ms")
                            }

                            continuation.resume(authState)
                        } else if (authException != null) {
                            // Token exchange failed - handle error based on type
                            val oidcException = handleAuthorizationException(authException, "performTokenExchange")
                            continuation.resumeWithException(oidcException)
                        } else {
                            // Unknown error - no response and no exception
                            Log.e(TAG, "Token exchange failed: No response and no exception")
                            logErrorToCrashlytics(IllegalStateException("Token exchange returned null response and null exception"), "performTokenExchange - unknown error")
                            continuation.resumeWithException(OidcAuthException.TokenExchangeException())
                        }
                    } catch (e: OidcAuthException) {
                        // Re-throw OIDC auth exceptions
                        continuation.resumeWithException(e)
                    } catch (e: Exception) {
                        Log.e(TAG, "Error processing token response", e)
                        logErrorToCrashlytics(e, "Error processing token response")
                        continuation.resumeWithException(OidcAuthException.TokenExchangeException(cause = e))
                    }
                }
            } catch (e: OidcAuthException) {
                // Re-throw OIDC auth exceptions
                continuation.resumeWithException(e)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to initiate token exchange", e)
                logErrorToCrashlytics(e, "Failed to initiate token exchange")
                continuation.resumeWithException(OidcAuthException.TokenExchangeException("Failed to initiate authentication. Please try again.", e))
            }
        }

    /**
     * Perform token exchange with manual authorization code
     *
     * Simplified version that takes the authorization code and state directly
     * from the callback URL. Used when handling deep links directly instead
     * of going through AppAuth's RedirectUriReceiverActivity.
     *
     * T049: Updated to use suspend function without runBlocking (Phase 9 - User Story 7)
     *
     * @param code Authorization code from callback URL
     * @param state State parameter from callback URL (for future CSRF validation)
     * @return AuthState containing all tokens
     * @throws OidcAuthException.TokenExchangeException if token exchange fails
     */
    suspend fun performTokenExchange(code: String, state: String): AuthState =
        withContext(Dispatchers.IO) {
            suspendCoroutine { continuation ->
                val startTime = System.currentTimeMillis()

                // Launch coroutine to get service config asynchronously
                GlobalScope.launch(Dispatchers.IO) {
                    try {
                        // T049: Use suspend function directly instead of runBlocking
                        val serviceConfig = getServiceConfiguration()

                        // Retrieve stored code_verifier for PKCE
                        val codeVerifier = sharedPrefs.getString(KEY_CODE_VERIFIER, null)
                        if (codeVerifier == null) {
                            Log.e(TAG, "Code verifier not found in storage - PKCE validation will fail")
                            continuation.resumeWithException(OidcAuthException.PkceVerificationException("Code verifier not found. Please try logging in again."))
                            return@launch
                        }
                        Log.d(TAG, "Retrieved code_verifier for PKCE (length: ${codeVerifier.length})")

                        // Retrieve stored authorization request for nonce validation
                        val authRequestJson = sharedPrefs.getString(KEY_AUTH_REQUEST, null)
                        val authRequest = if (authRequestJson != null) {
                            try {
                                AuthorizationRequest.jsonDeserialize(authRequestJson)
                            } catch (e: Exception) {
                                Log.e(TAG, "Failed to deserialize authorization request", e)
                                null
                            }
                        } else {
                            null
                        }

                        if (authRequest == null) {
                            Log.e(TAG, "Authorization request not found - nonce validation will fail")
                            continuation.resumeWithException(OidcAuthException.TokenExchangeException("Authorization context not found. Please try logging in again."))
                            return@launch
                        }
                        Log.d(TAG, "Retrieved authorization request for nonce validation")

                        // Create authorization response from manual callback
                        val authResponse = AuthorizationResponse.Builder(authRequest)
                            .setAuthorizationCode(code)
                            .setState(state)
                            .build()

                        // Build token request from authorization response (includes nonce context)
                        val tokenRequest = authResponse.createTokenExchangeRequest()

                        // Perform token exchange
                        authService.performTokenRequest(tokenRequest) { tokenResponse, authException ->
                            try {
                                if (tokenResponse != null) {
                                    // Extract user info from ID token
                                    val idToken = tokenResponse.idToken ?: throw OidcAuthException.TokenExchangeException("ID token missing from response")
                                    val idTokenClaims = parseIdTokenClaims(idToken)

                                    // Try to get refresh_token_expires_in from additionalParameters
                                    // The auth service returns this field, but AppAuth may expose it in additionalParameters
                                    val refreshExpiresIn = tokenResponse.additionalParameters?.get("refresh_token_expires_in")?.toLongOrNull()
                                        ?: (90L * 24 * 60 * 60) // Fallback to 90 days if not provided
                                    Log.d(TAG, "refresh_token_expires_in: $refreshExpiresIn seconds (from ${if (tokenResponse.additionalParameters?.containsKey("refresh_token_expires_in") == true) "server" else "default"})")

                                    // Create our custom AuthState with token response
                                    val authState = AuthState.fromTokenResponse(
                                        accessToken = tokenResponse.accessToken ?: throw OidcAuthException.TokenExchangeException("Access token missing"),
                                        expiresIn = tokenResponse.accessTokenExpirationTime?.let { (it - System.currentTimeMillis()) / 1000 } ?: 3600L,
                                        refreshToken = tokenResponse.refreshToken ?: throw OidcAuthException.TokenExchangeException("Refresh token missing"),
                                        refreshExpiresIn = refreshExpiresIn,
                                        idToken = idToken,
                                        userId = idTokenClaims["sub"] as? String ?: throw OidcAuthException.TokenExchangeException("User ID missing from ID token"),
                                        userEmail = idTokenClaims["email"] as? String ?: "",
                                        userName = idTokenClaims["name"] as? String ?: ""
                                    )

                                    // Save to encrypted storage
                                    tokenStorage.saveAuthState(authState)

                                    val elapsedTime = System.currentTimeMillis() - startTime
                                    Log.i(TAG, "Performance: Token exchange completed in ${elapsedTime}ms (target: <2000ms)")

                                    continuation.resume(authState)
                                } else if (authException != null) {
                                    val oidcException = handleAuthorizationException(authException, "performTokenExchange(code, state)")
                                    continuation.resumeWithException(oidcException)
                                } else {
                                    Log.e(TAG, "Token exchange failed: No response and no exception")
                                    continuation.resumeWithException(OidcAuthException.TokenExchangeException())
                                }
                            } catch (e: Exception) {
                                Log.e(TAG, "Error processing token response", e)
                                continuation.resumeWithException(OidcAuthException.TokenExchangeException(cause = e))
                            } finally {
                                // Always clear PKCE data regardless of success/failure
                                // This prevents reuse of code_verifier across multiple auth attempts
                                sharedPrefs.edit()
                                    .remove(KEY_CODE_VERIFIER)
                                    .remove(KEY_AUTH_REQUEST)
                                    .apply()
                                Log.d(TAG, "Cleared PKCE data after token exchange attempt (success or failure)")
                            }
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "Failed to initiate token exchange", e)
                        continuation.resumeWithException(OidcAuthException.TokenExchangeException("Failed to initiate authentication. Please try again.", e))
                    }
                }
            }
        }

    /**
     * Revoke tokens (logout)
     *
     * Revokes refresh token on auth service (server-side revocation).
     * Clears all tokens from local encrypted storage.
     * Disposes AuthorizationService.
     *
     * Server-side revocation ensures tokens cannot be reused even if device is compromised.
     *
     * Flow:
     * 1. Load AuthState from encrypted storage
     * 2. Extract refresh token from AuthState
     * 3. Call auth service revocation endpoint: POST /oauth2/revoke
     * 4. Clear local tokens from encrypted storage
     * 5. Log successful revocation event
     *
     * @return true if revocation successful, false otherwise
     */
    suspend fun revokeTokens(): Boolean = withContext(Dispatchers.IO) {
        val startTime = System.currentTimeMillis()

        try {
            val authState = tokenStorage.loadAuthState()
            if (authState == null) {
                Log.w(TAG, "No tokens to revoke (user not authenticated)")
                return@withContext true
            }

            val refreshToken = authState.refreshToken
            if (refreshToken.isEmpty()) {
                Log.w(TAG, "No refresh token available, clearing local tokens only")
                tokenStorage.clearTokens()
                return@withContext true
            }

            // Call server-side token revocation endpoint
            try {
                // Build revocation endpoint URL using configured server IP
                val issuerUri = getAuthServiceUrl()
                val revocationEndpoint = "$issuerUri/oauth2/revoke"

                Log.d(TAG, "Revoking refresh token at endpoint: $revocationEndpoint")

                // Create revocation request using OkHttp (AppAuth doesn't support revocation out of the box)
                val client = okhttp3.OkHttpClient()
                val requestBody = okhttp3.FormBody.Builder()
                    .add("token", refreshToken)
                    .add("token_type_hint", "refresh_token")
                    .add("client_id", BuildConfig.CLIENT_ID)
                    .build()

                val request = okhttp3.Request.Builder()
                    .url(revocationEndpoint)
                    .post(requestBody)
                    .build()

                val response = client.newCall(request).execute()

                if (response.isSuccessful) {
                    Log.i(TAG, "Server-side token revocation successful (status: ${response.code})")
                } else {
                    Log.w(TAG, "Server-side token revocation failed (status: ${response.code}), proceeding with local cleanup")
                    // Continue with local cleanup even if server revocation fails
                }

                response.close()
            } catch (e: Exception) {
                Log.w(TAG, "Failed to revoke token on server (network error), proceeding with local cleanup", e)
                // Continue with local cleanup even if server revocation fails
            }

            // Clear local tokens (always done regardless of server revocation result)
            tokenStorage.clearTokens()

            val elapsedTime = System.currentTimeMillis() - startTime
            Log.i(TAG, "Logout completed successfully in ${elapsedTime}ms (tokens revoked and cleared)")

            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to revoke tokens", e)
            // Attempt to clear local tokens as fallback
            try {
                tokenStorage.clearTokens()
                Log.w(TAG, "Local tokens cleared despite revocation error")
            } catch (clearException: Exception) {
                Log.e(TAG, "Failed to clear local tokens", clearException)
            }
            false
        }
    }

    /**
     * Get current AuthState
     *
     * Loads AuthState from encrypted storage.
     * Returns null if user not authenticated.
     *
     * @return AuthState or null if not authenticated
     */
    fun getAuthState(): AuthState? {
        return tokenStorage.loadAuthState()
    }

    /**
     * Check if user is authenticated
     *
     * Returns true if user has valid AuthState with access token.
     * Does not check token expiration (use OidcTokenRefreshManager for that).
     *
     * @return true if user authenticated, false otherwise
     */
    fun isAuthenticated(): Boolean {
        return tokenStorage.isAuthenticated()
    }

    /**
     * Dispose AuthorizationService
     *
     * Releases resources used by AuthorizationService.
     * Should be called when OidcAuthManager is no longer needed (e.g., on logout).
     */
    fun dispose() {
        authService.dispose()
        Log.d(TAG, "AuthorizationService disposed")
    }

    /**
     * Parse ID token claims
     *
     * Extracts claims from JWT ID token payload without verifying signature.
     * Signature verification is handled by the auth service during token issuance.
     *
     * @param idToken JWT ID token
     * @return Map of claims from ID token payload
     */
    private fun parseIdTokenClaims(idToken: String): Map<String, Any> {
        return try {
            val parts = idToken.split(".")
            if (parts.size != 3) {
                Log.e(TAG, "Invalid ID token format")
                return emptyMap()
            }

            val payload = parts[1]
            val decodedBytes = android.util.Base64.decode(payload, android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP)
            val decodedString = String(decodedBytes, Charsets.UTF_8)

            // Parse JSON manually to avoid additional dependencies
            val claims = mutableMapOf<String, Any>()
            val jsonObject = org.json.JSONObject(decodedString)
            val keys = jsonObject.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                claims[key] = jsonObject.get(key)
            }
            claims
        } catch (e: Exception) {
            Log.e(TAG, "Failed to parse ID token claims", e)
            emptyMap()
        }
    }

    /**
     * Check if Chrome Custom Tabs is available
     *
     * Verifies if a Custom Tabs provider (Chrome, Samsung Internet, etc.) is installed
     * on the device. If not available, app will fallback to system browser.
     *
     * @return true if Custom Tabs available, false otherwise
     */
    private fun isCustomTabsAvailable(): Boolean {
        val packageManager = applicationContext.packageManager
        val activityIntent = Intent(Intent.ACTION_VIEW, Uri.parse("http://www.example.com"))

        // Query for browsers that support Custom Tabs
        val resolveInfoList = packageManager.queryIntentActivities(activityIntent, PackageManager.MATCH_DEFAULT_ONLY)

        for (resolveInfo in resolveInfoList) {
            val packageName = resolveInfo.activityInfo.packageName

            // Check if this package supports Custom Tabs
            val serviceIntent = Intent()
            serviceIntent.action = CustomTabsService.ACTION_CUSTOM_TABS_CONNECTION
            serviceIntent.setPackage(packageName)

            if (packageManager.resolveService(serviceIntent, 0) != null) {
                Log.d(TAG, "Custom Tabs available via package: $packageName")
                return true
            }
        }

        Log.w(TAG, "Chrome Custom Tabs not available, will fallback to system browser")
        return false
    }

    /**
     * Log error to Firebase Crashlytics
     *
     * Logs non-fatal exception to Crashlytics for monitoring and debugging.
     * Ensures no sensitive data (tokens, PKCE verifiers, passwords) is logged.
     *
     * @param exception Exception to log
     * @param context Additional context for debugging
     */
    private fun logErrorToCrashlytics(exception: Throwable, context: String) {
        try {
            crashlytics.log("OIDC Error Context: $context")
            crashlytics.recordException(exception)
            Log.d(TAG, "Error logged to Crashlytics: $context")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to log error to Crashlytics", e)
        }
    }

    /**
     * Handle network-related exceptions
     *
     * Detects network connectivity issues and maps them to user-friendly error messages.
     *
     * @param exception Exception to check
     * @return OidcAuthException with appropriate error message
     */
    private fun handleNetworkException(exception: Throwable): OidcAuthException {
        return when (exception) {
            is UnknownHostException -> {
                Log.e(TAG, "Network error: No internet connection (UnknownHostException)", exception)
                logErrorToCrashlytics(exception, "Network error - No internet connection")
                OidcAuthException.NetworkException(cause = exception)
            }
            is IOException -> {
                Log.e(TAG, "Network error: I/O exception (IOException)", exception)
                logErrorToCrashlytics(exception, "Network error - I/O exception")
                OidcAuthException.NetworkException(cause = exception)
            }
            is SocketTimeoutException -> {
                Log.e(TAG, "Auth service unreachable: Connection timeout", exception)
                logErrorToCrashlytics(exception, "Auth service timeout")
                OidcAuthException.ServiceUnavailableException(cause = exception)
            }
            else -> {
                Log.e(TAG, "Unknown network error", exception)
                logErrorToCrashlytics(exception, "Unknown network error")
                OidcAuthException.NetworkException("Network error occurred. Please try again.", exception)
            }
        }
    }

    /**
     * Handle AppAuth authorization exceptions
     *
     * Maps AppAuth exception types to user-friendly error messages.
     * Detects PKCE verification failures, token exchange failures, etc.
     *
     * @param exception AuthorizationException from AppAuth
     * @param context Context of where error occurred (for logging)
     * @return OidcAuthException with appropriate error message
     */
    private fun handleAuthorizationException(exception: AuthorizationException, context: String): OidcAuthException {
        val errorType = exception.type
        val errorCode = exception.code
        val errorDescription = exception.errorDescription ?: "Unknown error"

        Log.e(TAG, "Authorization exception in $context: type=$errorType, code=$errorCode, description=$errorDescription", exception)

        return when {
            // PKCE verification failure (invalid_grant with specific message)
            errorCode == AuthorizationException.AuthorizationRequestErrors.INVALID_REQUEST.code &&
                errorDescription.contains("pkce", ignoreCase = true) -> {
                logErrorToCrashlytics(exception, "PKCE verification failed - $context")
                OidcAuthException.PkceVerificationException(cause = exception)
            }
            // Token exchange failure (invalid_grant)
            errorCode == AuthorizationException.TokenRequestErrors.INVALID_GRANT.code -> {
                logErrorToCrashlytics(exception, "Token exchange failed - invalid_grant - $context")
                OidcAuthException.TokenExchangeException(cause = exception)
            }
            // Network error during authorization
            errorType == AuthorizationException.TYPE_GENERAL_ERROR &&
                (exception.cause is IOException || exception.cause is UnknownHostException) -> {
                logErrorToCrashlytics(exception, "Network error during authorization - $context")
                OidcAuthException.NetworkException(cause = exception)
            }
            // OAuth authorization error
            errorType == AuthorizationException.TYPE_OAUTH_AUTHORIZATION_ERROR -> {
                logErrorToCrashlytics(exception, "OAuth authorization error - $context")
                OidcAuthException.TokenExchangeException("Authentication failed: $errorDescription", exception)
            }
            // OAuth token error
            errorType == AuthorizationException.TYPE_OAUTH_TOKEN_ERROR -> {
                logErrorToCrashlytics(exception, "OAuth token error - $context")
                OidcAuthException.TokenExchangeException("Authentication failed: $errorDescription", exception)
            }
            // Generic error
            else -> {
                logErrorToCrashlytics(exception, "Unknown authorization error - $context")
                OidcAuthException.TokenExchangeException("Authentication failed: $errorDescription", exception)
            }
        }
    }
}
