package com.daylink.app.auth.oidc

import android.net.Uri
import android.util.Log
import com.daylink.app.BuildConfig
import net.openid.appauth.AuthorizationServiceConfiguration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * OidcConfiguration - OIDC service configuration data class
 *
 * Purpose: Represents OIDC provider configuration obtained from discovery endpoint
 * (/.well-known/openid-configuration) or hardcoded fallback.
 *
 * Used by OidcAuthManager to construct AuthorizationServiceConfiguration for AppAuth library.
 *
 * Feature: 029-android-oidc-authentication
 * Reference: specs/029-android-oidc-authentication/data-model.md
 *
 * @property issuer OIDC issuer identifier (auth service URL)
 * @property authorizationEndpoint OAuth 2.0 authorization endpoint URL
 * @property tokenEndpoint OAuth 2.0 token endpoint URL
 * @property userInfoEndpoint OIDC UserInfo endpoint URL
 * @property jwksUri JSON Web Key Set endpoint URL
 * @property scopesSupported OAuth scopes supported by auth service
 * @property responseTypesSupported OAuth response types supported (must include "code")
 * @property grantTypesSupported OAuth grant types supported (must include "authorization_code", "refresh_token")
 * @property codeChallengeMethodsSupported PKCE methods supported (must include "S256")
 */
data class OidcConfiguration(
    val issuer: String,
    val authorizationEndpoint: String,
    val tokenEndpoint: String,
    val userInfoEndpoint: String,
    val jwksUri: String,
    val scopesSupported: List<String>,
    val responseTypesSupported: List<String>,
    val grantTypesSupported: List<String>,
    val codeChallengeMethodsSupported: List<String>
) {
    companion object {
        private const val TAG = "OidcConfiguration"

        /**
         * Validate BuildConfig OIDC settings
         *
         * Validates all OIDC configuration values from BuildConfig to ensure they are properly set.
         * This should be called on app initialization to fail fast if configuration is missing.
         *
         * Feature 032 T046: Configuration validation for BuildConfig fields
         *
         * Validation Rules:
         * - CLIENT_ID must be non-empty
         * - REDIRECT_URI must be valid URI format
         * - AUTH_SERVICE_URL must be valid URL (HTTP for debug, HTTPS for release)
         * - SCOPES must include "openid" at minimum
         *
         * @throws IllegalStateException if any critical configuration is missing or invalid
         */
        fun validateBuildConfig() {
            // Validate CLIENT_ID
            require(BuildConfig.CLIENT_ID.isNotBlank()) {
                "OIDC Configuration Error: CLIENT_ID must not be blank. " +
                "Check buildConfigField in build.gradle.kts."
            }

            // Validate REDIRECT_URI
            require(BuildConfig.REDIRECT_URI.isNotBlank()) {
                "OIDC Configuration Error: REDIRECT_URI must not be blank. " +
                "Check buildConfigField in build.gradle.kts."
            }

            // Validate REDIRECT_URI format
            try {
                val redirectUri = Uri.parse(BuildConfig.REDIRECT_URI)
                require(redirectUri.scheme != null && redirectUri.host != null) {
                    "OIDC Configuration Error: REDIRECT_URI must be valid URI with scheme and host. " +
                    "Got: ${BuildConfig.REDIRECT_URI}"
                }
            } catch (e: Exception) {
                throw IllegalStateException(
                    "OIDC Configuration Error: REDIRECT_URI is not a valid URI. " +
                    "Got: ${BuildConfig.REDIRECT_URI}", e
                )
            }

            // Validate AUTH_SERVICE_URL
            require(BuildConfig.AUTH_SERVICE_URL.isNotBlank()) {
                "OIDC Configuration Error: AUTH_SERVICE_URL must not be blank. " +
                "Check buildConfigField in build.gradle.kts."
            }

            // Validate AUTH_SERVICE_URL format
            try {
                val authServiceUri = Uri.parse(BuildConfig.AUTH_SERVICE_URL)
                require(authServiceUri.scheme != null && authServiceUri.host != null) {
                    "OIDC Configuration Error: AUTH_SERVICE_URL must be valid URL with scheme and host. " +
                    "Got: ${BuildConfig.AUTH_SERVICE_URL}"
                }

                // Validate HTTPS for production (allow HTTP for localhost/emulator)
                val developmentHosts = listOf("localhost", "10.0.2.2", "127.0.0.1") + listOfNotNull(Uri.parse(BuildConfig.DEFAULT_BASE_URL).host)
                val isDevelopment = authServiceUri.host in developmentHosts
                if (!isDevelopment && authServiceUri.scheme != "https") {
                    throw IllegalStateException(
                        "OIDC Configuration Error: AUTH_SERVICE_URL must use HTTPS in production. " +
                        "HTTP is only allowed for development hosts (localhost, 10.0.2.2, etc.). " +
                        "Got: ${BuildConfig.AUTH_SERVICE_URL}"
                    )
                }
            } catch (e: IllegalStateException) {
                // Re-throw IllegalStateException with our message
                throw e
            } catch (e: Exception) {
                throw IllegalStateException(
                    "OIDC Configuration Error: AUTH_SERVICE_URL is not a valid URL. " +
                    "Got: ${BuildConfig.AUTH_SERVICE_URL}", e
                )
            }

            // Validate SCOPES
            require(BuildConfig.SCOPES.isNotBlank()) {
                "OIDC Configuration Error: SCOPES must not be blank. " +
                "Check buildConfigField in build.gradle.kts."
            }

            // Validate SCOPES includes "openid"
            val scopes = BuildConfig.SCOPES.split(" ")
            require("openid" in scopes) {
                "OIDC Configuration Error: SCOPES must include 'openid' at minimum. " +
                "Got: ${BuildConfig.SCOPES}"
            }

            Log.i(TAG, "BuildConfig OIDC configuration validated successfully")
            Log.d(TAG, "CLIENT_ID: ${BuildConfig.CLIENT_ID}")
            Log.d(TAG, "REDIRECT_URI: ${BuildConfig.REDIRECT_URI}")
            Log.d(TAG, "AUTH_SERVICE_URL: ${BuildConfig.AUTH_SERVICE_URL}")
            Log.d(TAG, "SCOPES: ${BuildConfig.SCOPES}")
        }

        /**
         * Fetch OIDC configuration from discovery endpoint
         *
         * Fetches configuration from /.well-known/openid-configuration using AppAuth library.
         * Falls back to hardcoded configuration if network request fails.
         *
         * Discovery endpoint URL: {issuer}/.well-known/openid-configuration
         * Example: http://localhost:8001/.well-known/openid-configuration
         *
         * Caching: Result should be cached for 24 hours to avoid repeated network requests.
         *
         * @param issuerUri OIDC issuer URI (e.g., "http://localhost:8001")
         * @param connectionBuilder Custom ConnectionBuilder for HTTP support in development
         * @return OidcConfiguration from discovery or hardcoded fallback
         */
        suspend fun fromDiscovery(
            issuerUri: String,
            connectionBuilder: net.openid.appauth.connectivity.ConnectionBuilder? = null
        ): OidcConfiguration = withContext(Dispatchers.IO) {
            try {
                Log.d(TAG, "Attempting OIDC discovery for: $issuerUri")
                val issuerUrl = Uri.parse(issuerUri)

                // Perform discovery using AppAuth with custom connection builder (allows HTTP for development)
                // Use withTimeout to prevent hanging forever if callback never fires
                return@withContext kotlinx.coroutines.withTimeout(10000L) { // 10 second timeout
                    kotlin.coroutines.suspendCoroutine { continuation ->
                        try {
                            Log.d(TAG, "Starting fetchFromIssuer callback setup...")
                            if (connectionBuilder != null) {
                                Log.d(TAG, "Using custom ConnectionBuilder for HTTP support")
                                AuthorizationServiceConfiguration.fetchFromIssuer(
                                    issuerUrl,
                                    AuthorizationServiceConfiguration.RetrieveConfigurationCallback { config, ex ->
                                        Log.d(TAG, "fetchFromIssuer callback invoked! config=${config != null}, ex=${ex != null}")
                                        handleDiscoveryResult(config, ex, issuerUri, continuation)
                                    },
                                    connectionBuilder
                                )
                            } else {
                                Log.d(TAG, "Using default ConnectionBuilder")
                                AuthorizationServiceConfiguration.fetchFromIssuer(issuerUrl) { config, ex ->
                                    Log.d(TAG, "fetchFromIssuer callback invoked! config=${config != null}, ex=${ex != null}")
                                    handleDiscoveryResult(config, ex, issuerUri, continuation)
                                }
                            }
                            Log.d(TAG, "fetchFromIssuer call initiated, waiting for callback (10s timeout)...")
                            // fetchFromIssuer is async, continuation will be resumed in callback
                        } catch (e: Exception) {
                            Log.e(TAG, "Exception during fetchFromIssuer setup", e)
                            continuation.resumeWith(Result.failure(e))
                        }
                    }
                }
            } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
                Log.e(TAG, "OIDC discovery timed out after 10 seconds, using hardcoded config", e)
                getHardcodedConfiguration(issuerUri)
            } catch (e: Exception) {
                Log.e(TAG, "OIDC discovery error: ${e.message}, using hardcoded config", e)
                getHardcodedConfiguration(issuerUri)
            }
        }

        /**
         * Handle OIDC discovery result
         */
        private fun handleDiscoveryResult(
            config: AuthorizationServiceConfiguration?,
            ex: net.openid.appauth.AuthorizationException?,
            issuerUri: String,
            continuation: kotlin.coroutines.Continuation<OidcConfiguration>
        ) {
            if (config != null) {
                Log.d(TAG, "OIDC discovery successful")

                // Feature 032: Override discovery endpoints to use configured issuerUri
                // instead of what the auth service returns (fixes localhost:8000 issue)
                // Use hardcoded configuration to ensure correct VM IP is used
                Log.d(TAG, "Using hardcoded configuration instead of discovery to override issuer")
                val oidcConfig = getHardcodedConfiguration(issuerUri)
                continuation.resumeWith(Result.success(oidcConfig))
            } else {
                Log.w(TAG, "OIDC discovery failed: ${ex?.message}, falling back to hardcoded config")
                continuation.resumeWith(Result.success(getHardcodedConfiguration(issuerUri)))
            }
        }


        /**
         * Get hardcoded OIDC configuration (fallback)
         *
         * Used when discovery endpoint is unreachable (network offline, server down).
         * Configuration matches auth service's OIDC endpoints.
         *
         * Security note: HTTP is allowed for localhost/10.0.2.2 (development).
         * Production must use HTTPS.
         *
         * @param issuerUri OIDC issuer URI
         * @return OidcConfiguration with hardcoded endpoints
         */
        private fun getHardcodedConfiguration(issuerUri: String): OidcConfiguration {
            Log.d(TAG, "Using hardcoded OIDC configuration for: $issuerUri")

            return OidcConfiguration(
                issuer = issuerUri,
                authorizationEndpoint = "$issuerUri/oauth2/authorize",
                tokenEndpoint = "$issuerUri/oauth2/token",
                userInfoEndpoint = "$issuerUri/oauth2/userinfo",
                jwksUri = "$issuerUri/.well-known/jwks.json",
                scopesSupported = listOf("openid", "profile", "email", "offline_access"),
                responseTypesSupported = listOf("code"),
                grantTypesSupported = listOf("authorization_code", "refresh_token"),
                codeChallengeMethodsSupported = listOf("S256", "plain")
            )
        }

        /**
         * Validate OIDC configuration
         *
         * Validates that configuration contains required endpoints and parameters.
         * Ensures HTTPS in production (HTTP allowed for localhost/10.0.2.2).
         *
         * @param config OidcConfiguration to validate
         * @throws IllegalArgumentException if validation fails
         */
        fun validate(config: OidcConfiguration) {
            require(config.issuer.isNotBlank()) { "Issuer must not be blank" }
            require(config.authorizationEndpoint.isNotBlank()) { "Authorization endpoint must not be blank" }
            require(config.tokenEndpoint.isNotBlank()) { "Token endpoint must not be blank" }
            require(config.userInfoEndpoint.isNotBlank()) { "UserInfo endpoint must not be blank" }
            require(config.jwksUri.isNotBlank()) { "JWKS URI must not be blank" }

            // Validate HTTPS in production (allow HTTP for localhost/emulator/development VM)
            val issuerUri = Uri.parse(config.issuer)
            val developmentHosts = listOf("localhost", "10.0.2.2", "127.0.0.1") + listOfNotNull(Uri.parse(BuildConfig.DEFAULT_BASE_URL).host)
            val isDevelopment = issuerUri.host in developmentHosts
            if (!isDevelopment && issuerUri.scheme != "https") {
                throw IllegalArgumentException("HTTPS required for production (non-development) OIDC issuer")
            }

            // Validate required grant types
            require("authorization_code" in config.grantTypesSupported) {
                "authorization_code grant type must be supported"
            }
            require("refresh_token" in config.grantTypesSupported) {
                "refresh_token grant type must be supported"
            }

            // Validate required response types
            require("code" in config.responseTypesSupported) {
                "code response type must be supported"
            }

            // Validate PKCE support
            require("S256" in config.codeChallengeMethodsSupported) {
                "S256 code challenge method (PKCE) must be supported"
            }

            Log.d(TAG, "OIDC configuration validated successfully")
        }
    }

    /**
     * Convert to AppAuth AuthorizationServiceConfiguration
     *
     * Converts OidcConfiguration to AppAuth's AuthorizationServiceConfiguration for use with
     * AuthorizationRequest and TokenRequest.
     *
     * @return AuthorizationServiceConfiguration for AppAuth library
     */
    fun toAuthorizationServiceConfiguration(): AuthorizationServiceConfiguration {
        return AuthorizationServiceConfiguration(
            Uri.parse(authorizationEndpoint),
            Uri.parse(tokenEndpoint),
            null, // registrationEndpoint (not used)
            Uri.parse(userInfoEndpoint)
        )
    }
}
