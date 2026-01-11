package com.daylink.app.data.config

import com.daylink.app.BuildConfig
import com.daylink.app.network.InstanceDiscoveryResponse

/**
 * Server Configuration Data Class
 *
 * Represents complete server configuration including backend API URL and frontend WebView URL.
 * This configuration is persisted in EncryptedSharedPreferences and can be modified by users
 * through the Settings UI.
 *
 * Supports two configuration modes:
 * 1. Legacy port-based: serverIp with port-based URLs (backward compatibility)
 * 2. Instance discovery: instanceUrl with subdomain-based URLs (new)
 *
 * @property serverIp VM IP address or hostname (legacy, e.g., "staging.daylink.ai" or "localhost")
 * @property backendUrl Backend API URL (auto-constructed from serverIp or discovered)
 * @property frontendUrl Frontend WebView URL (auto-constructed from serverIp or discovered)
 * @property protocol Communication protocol (HTTP or HTTPS)
 * @property lastValidated Unix timestamp in milliseconds when last validated, null if never validated
 * @property instanceUrl User-entered URL for instance discovery (e.g., "team.daylink.ai")
 * @property authUrl Auth service URL (discovered from /api/v1/instance/discovery)
 * @property authclientUrl Authclient service URL (discovered from /api/v1/instance/discovery)
 * @property giteaUrl Gitea service URL (discovered from /api/v1/instance/discovery)
 * @property aiGatewayUrl AI Gateway service URL for voice sessions (discovered from /api/v1/instance/discovery)
 * @property usesInstanceDiscovery Flag to indicate new (true) vs legacy (false) config mode
 *
 * @see ServerConfigDataSource
 * @see ServerConfigRepository
 */
data class ServerConfiguration(
    val serverIp: String = DEFAULT_SERVER_IP,
    val backendUrl: String = DEFAULT_BACKEND_URL,
    val frontendUrl: String = DEFAULT_FRONTEND_URL,
    val protocol: Protocol = Protocol.HTTPS,
    val lastValidated: Long? = null,
    val instanceUrl: String? = null,
    val authUrl: String? = BuildConfig.AUTH_SERVICE_URL.takeIf { it.isNotBlank() },
    val authclientUrl: String? = null,
    val giteaUrl: String? = null,
    val aiGatewayUrl: String? = null,
    val usesInstanceDiscovery: Boolean = false
) {

    /**
     * Protocol Enum
     *
     * Defines communication protocol for server connections.
     */
    enum class Protocol {
        HTTP,
        HTTPS
    }

    companion object {
        /**
         * Default server IP address
         *
         * DEPRECATED: Use BuildConfig.DEFAULT_BASE_URL instead for new configurations.
         * This constant is kept for backward compatibility with legacy port-based configs.
         */
        @Deprecated(
            message = "Use BuildConfig.DEFAULT_BASE_URL instead",
            replaceWith = ReplaceWith("BuildConfig.DEFAULT_BASE_URL"),
            level = DeprecationLevel.WARNING
        )
        const val DEFAULT_SERVER_IP = ""

        /**
         * Default backend API URL
         *
         * Uses BuildConfig.DEFAULT_BASE_URL for production deployment (https://api.team.daylink.ai).
         * Fallback: https://api.staging.daylink.ai/ for staging deployment.
         */
        val DEFAULT_BACKEND_URL: String
            get() = BuildConfig.DEFAULT_BASE_URL.takeIf { it.isNotBlank() } ?: "https://api.staging.daylink.ai/"

        /**
         * Default frontend WebView URL
         *
         * Uses BuildConfig.FRONTEND_URL for production deployment (https://team.daylink.ai).
         * Fallback: https://staging.daylink.ai for staging deployment.
         */
        val DEFAULT_FRONTEND_URL: String
            get() = BuildConfig.FRONTEND_URL.takeIf { it.isNotBlank() } ?: "https://staging.daylink.ai"

        /**
         * Construct backend URL from server IP
         *
         * Format: http://{ip}:8000/ (with trailing slash for Retrofit compatibility)
         *
         * @param serverIp Server IP address or hostname
         * @return Backend API URL with trailing slash
         */
        @Deprecated(
            message = "Port-based URL construction is deprecated. Use instance discovery instead.",
            replaceWith = ReplaceWith("normalizeInstanceUrl(instanceUrl)"),
            level = DeprecationLevel.WARNING
        )
        fun constructBackendUrl(serverIp: String): String {
            // Ensure trailing slash for Retrofit compatibility
            return "http://${serverIp}:8000/"
        }

        /**
         * Construct frontend URL from server IP
         *
         * Format: http://{ip}:3000
         *
         * @param serverIp Server IP address or hostname
         * @return Frontend WebView URL
         */
        @Deprecated(
            message = "Port-based URL construction is deprecated. Use instance discovery instead.",
            replaceWith = ReplaceWith("normalizeInstanceUrl(instanceUrl)"),
            level = DeprecationLevel.WARNING
        )
        fun constructFrontendUrl(serverIp: String): String {
            return "http://${serverIp}:3000"
        }

        /**
         * Construct auth service URL from server IP
         *
         * Format: http://{ip}:8001
         *
         * @param serverIp Server IP address or hostname
         * @return Auth service URL
         */
        @Deprecated(
            message = "Port-based URL construction is deprecated. Use instance discovery instead.",
            replaceWith = ReplaceWith("normalizeInstanceUrl(instanceUrl)"),
            level = DeprecationLevel.WARNING
        )
        fun constructAuthServiceUrl(serverIp: String): String {
            return "http://${serverIp}:8001"
        }

        /**
         * Construct terminal manager URL from server IP
         *
         * Format: http://{ip}:8002
         *
         * @param serverIp Server IP address or hostname
         * @return Terminal manager URL
         */
        @Deprecated(
            message = "Port-based URL construction is deprecated. Use instance discovery instead.",
            replaceWith = ReplaceWith("normalizeInstanceUrl(instanceUrl)"),
            level = DeprecationLevel.WARNING
        )
        fun constructTerminalManagerUrl(serverIp: String): String {
            return "http://${serverIp}:8002"
        }

        /**
         * Normalize instance URL for discovery
         *
         * Performs the following transformations:
         * 1. Trims whitespace
         * 2. Removes trailing slashes
         * 3. Prepends "https://" if no protocol specified
         * 4. Validates URL format (must be valid domain with TLD)
         *
         * @param url User-entered instance URL (e.g., "team.daylink.ai" or "https://team.daylink.ai/")
         * @return Normalized URL (e.g., "https://team.daylink.ai")
         * @throws IllegalArgumentException if URL is invalid or empty
         *
         * @see fromInstanceDiscovery
         */
        fun normalizeInstanceUrl(url: String): String {
            // 1. Trim whitespace
            val trimmed = url.trim()

            // Check for empty string after trimming
            if (trimmed.isEmpty()) {
                throw IllegalArgumentException("Instance URL cannot be empty")
            }

            // 2. Remove trailing slashes
            val withoutTrailingSlash = trimmed.trimEnd('/')

            // 3. Prepend "https://" if no protocol specified
            val withProtocol = if (!withoutTrailingSlash.startsWith("http://") &&
                                   !withoutTrailingSlash.startsWith("https://")) {
                "https://$withoutTrailingSlash"
            } else {
                withoutTrailingSlash
            }

            // 4. Validate URL format (must be valid domain with TLD)
            try {
                val url = java.net.URL(withProtocol)
                val host = url.host

                // Check if host is valid (must contain at least one dot for TLD)
                if (host.isEmpty() || !host.contains(".")) {
                    throw IllegalArgumentException("Invalid domain: must include TLD (e.g., .com, .ai)")
                }

                // Check for localhost or IP addresses (not allowed in instance URLs)
                if (host == "localhost" || host.matches(Regex("^\\d+\\.\\d+\\.\\d+\\.\\d+$"))) {
                    throw IllegalArgumentException("Instance URL must be a domain name, not localhost or IP address")
                }

                return withProtocol
            } catch (e: java.net.MalformedURLException) {
                throw IllegalArgumentException("Invalid URL format: ${e.message}", e)
            }
        }

        /**
         * Create ServerConfiguration from instance discovery response
         *
         * Constructs a new ServerConfiguration using discovered URLs from the
         * /api/v1/instance/discovery endpoint. The resulting configuration will have
         * usesInstanceDiscovery=true and all service URLs populated.
         *
         * @param instanceUrl Normalized instance URL (e.g., "https://team.daylink.ai")
         * @param discoveryResponse Instance discovery response containing all service URLs
         * @return New ServerConfiguration with discovered URLs
         *
         * @see normalizeInstanceUrl
         * @see usesInstanceDiscovery
         */
        fun fromInstanceDiscovery(
            instanceUrl: String,
            discoveryResponse: InstanceDiscoveryResponse
        ): ServerConfiguration {
            return ServerConfiguration(
                // Legacy fields (empty for new configs)
                serverIp = "",
                backendUrl = discoveryResponse.apiUrl,
                frontendUrl = instanceUrl, // Use instance URL as frontend
                protocol = Protocol.HTTPS, // Instance discovery always uses HTTPS
                lastValidated = System.currentTimeMillis(), // Mark as validated immediately

                // New instance discovery fields
                instanceUrl = instanceUrl,
                authUrl = discoveryResponse.authUrl,
                authclientUrl = discoveryResponse.authclientUrl,
                giteaUrl = discoveryResponse.giteaUrl,
                aiGatewayUrl = discoveryResponse.aiGatewayUrl,
                usesInstanceDiscovery = true
            )
        }
    }

    /**
     * Returns configuration with updated server IP, preserving other fields
     *
     * This method creates a new ServerConfiguration instance with updated server IP
     * and auto-constructs all service URLs from the new IP.
     *
     * @param newServerIp New server IP address or hostname
     * @return New ServerConfiguration instance with updated IP and URLs
     *
     * @see copy
     */
    fun withServerIp(newServerIp: String): ServerConfiguration {
        return if (newServerIp.isNotBlank()) {
            copy(
                serverIp = newServerIp,
                backendUrl = constructBackendUrl(newServerIp),
                frontendUrl = constructFrontendUrl(newServerIp),
                authUrl = constructAuthServiceUrl(newServerIp),
                usesInstanceDiscovery = false // Legacy mode uses port-based URLs
            )
        } else {
            // If newServerIp is blank, use defaults instead of constructing invalid URLs
            copy(
                serverIp = newServerIp,
                backendUrl = DEFAULT_BACKEND_URL,
                frontendUrl = DEFAULT_FRONTEND_URL,
                authUrl = BuildConfig.AUTH_SERVICE_URL.takeIf { it.isNotBlank() },
                usesInstanceDiscovery = false
            )
        }
    }

    /**
     * Returns configuration with updated URLs, preserving other fields
     *
     * DEPRECATED: Use withServerIp() instead for consistency
     *
     * @param newBackendUrl New backend API URL
     * @param newFrontendUrl New frontend WebView URL
     * @return New ServerConfiguration instance with updated URLs
     *
     * @see copy
     */
    @Deprecated("Use withServerIp() for consistency", ReplaceWith("withServerIp(newServerIp)"))
    fun withUrls(newBackendUrl: String, newFrontendUrl: String): ServerConfiguration {
        return copy(
            backendUrl = newBackendUrl,
            frontendUrl = newFrontendUrl
        )
    }

    /**
     * Marks configuration as validated with current timestamp
     *
     * This method is called after successful connectivity testing to record
     * when the configuration was last verified as reachable.
     *
     * @return New ServerConfiguration instance with updated lastValidated timestamp
     *
     * @see ConnectivityTester
     */
    fun markValidated(): ServerConfiguration {
        return copy(lastValidated = System.currentTimeMillis())
    }
}
