package com.daylink.app.data.config

import java.net.URL

/**
 * Configuration Change Data Class
 *
 * Tracks configuration changes for logging, analytics, and token validation triggering.
 * When the backend URL changes, token validation is automatically triggered.
 *
 * @property oldConfig Previous server configuration
 * @property newConfig New server configuration
 * @property timestamp Unix timestamp in milliseconds when change occurred
 * @property requiresTokenValidation True if backend URL changed (triggers token re-validation)
 * @property changedFields Set of fields that changed
 *
 * @see ServerConfiguration
 * @see ServerConfigRepository
 */
data class ConfigurationChange(
    val oldConfig: ServerConfiguration,
    val newConfig: ServerConfiguration,
    val timestamp: Long = System.currentTimeMillis(),
    val requiresTokenValidation: Boolean = oldConfig.backendUrl != newConfig.backendUrl,
    val changedFields: Set<ChangeType> = detectChanges(oldConfig, newConfig)
) {

    /**
     * Change Type Enum
     *
     * Indicates which fields changed in the configuration.
     */
    enum class ChangeType {
        /** Backend API URL changed */
        BACKEND_URL,

        /** Frontend WebView URL changed */
        FRONTEND_URL,

        /** Communication protocol changed (HTTP/HTTPS) */
        PROTOCOL,

        /** All fields changed */
        ALL
    }

    companion object {
        /**
         * Detects which fields changed between old and new configuration
         *
         * @param old Previous configuration
         * @param new New configuration
         * @return Set of ChangeType indicating which fields changed
         */
        private fun detectChanges(
            old: ServerConfiguration,
            new: ServerConfiguration
        ): Set<ChangeType> {
            return buildSet {
                if (old.backendUrl != new.backendUrl) add(ChangeType.BACKEND_URL)
                if (old.frontendUrl != new.frontendUrl) add(ChangeType.FRONTEND_URL)
                if (old.protocol != new.protocol) add(ChangeType.PROTOCOL)

                // If all three changed, mark as ALL
                if (size == 3) {
                    clear()
                    add(ChangeType.ALL)
                }
            }
        }
    }

    /**
     * Returns sanitized log string with sensitive data redacted
     *
     * Removes query parameters from URLs to prevent logging sensitive data
     * like API keys or tokens that may be in URL parameters.
     *
     * @return Log-safe string representation of the configuration change
     */
    fun toLogString(): String {
        return buildString {
            append("ConfigurationChange(")
            append("backend: ${sanitizeUrl(oldConfig.backendUrl)} -> ${sanitizeUrl(newConfig.backendUrl)}, ")
            append("frontend: ${sanitizeUrl(oldConfig.frontendUrl)} -> ${sanitizeUrl(newConfig.frontendUrl)}, ")
            append("protocol: ${oldConfig.protocol} -> ${newConfig.protocol}, ")
            append("requiresTokenValidation: $requiresTokenValidation, ")
            append("changedFields: ${changedFields.joinToString(", ") { it.name }}")
            append(")")
        }
    }

    /**
     * Sanitizes URL for logging by removing query parameters
     *
     * Strips everything after '?' to remove sensitive data.
     * Example: "http://example.com/api?token=secret" -> "http://example.com/api"
     *
     * @param url URL to sanitize
     * @return URL without query parameters
     */
    private fun sanitizeUrl(url: String): String {
        return try {
            // Remove query parameters
            url.substringBefore('?')
        } catch (e: Exception) {
            // If URL parsing fails, return as-is (better than logging nothing)
            url
        }
    }
}
