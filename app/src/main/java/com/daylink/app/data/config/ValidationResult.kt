package com.daylink.app.data.config

/**
 * Validation Result Sealed Class
 *
 * Represents the outcome of URL validation and connectivity testing.
 * Sealed class ensures exhaustive when expressions and type-safe error handling.
 *
 * Variants:
 * - [Valid]: Server is reachable and responding correctly
 * - [InvalidFormat]: URL format is invalid (failed regex validation)
 * - [Unreachable]: Server URL is valid but not reachable
 * - [Timeout]: Server did not respond within timeout period
 * - [DomainMismatchWarning]: Backend and frontend have different domains
 *
 * @see UrlValidator
 * @see ConnectivityTester
 */
sealed class ValidationResult {

    /**
     * Server is reachable and responding correctly
     *
     * @property latencyMs Round-trip time in milliseconds
     * @property normalizedUrl URL after normalization (trailing slash removed, lowercase domain)
     * @property serverVersion API version from response headers (optional)
     */
    data class Valid(
        val latencyMs: Long,
        val normalizedUrl: String,
        val serverVersion: String? = null
    ) : ValidationResult()

    /**
     * URL format is invalid (failed regex validation)
     *
     * @property message Human-readable error message
     * @property field Which field failed validation (backend, frontend, or both)
     */
    data class InvalidFormat(
        val message: String,
        val field: ValidationField
    ) : ValidationResult()

    /**
     * Server URL is valid but not reachable
     *
     * Network error, DNS failure, connection refused, or server error.
     *
     * @property message Human-readable error message
     * @property errorType Categorized error type
     * @property retryable Whether user should retry
     */
    data class Unreachable(
        val message: String,
        val errorType: ConnectivityError,
        val retryable: Boolean
    ) : ValidationResult()

    /**
     * Server did not respond within timeout period (5 seconds)
     *
     * @property message Human-readable error message
     * @property attemptedUrl The URL that timed out
     */
    data class Timeout(
        val message: String,
        val attemptedUrl: String
    ) : ValidationResult()

    /**
     * Backend and frontend URLs use completely different domains
     *
     * Requires user confirmation as this may be intentional (e.g., different
     * staging/production servers) or a configuration error.
     *
     * @property message Human-readable warning message
     * @property backendDomain Extracted domain from backend URL
     * @property frontendDomain Extracted domain from frontend URL
     */
    data class DomainMismatchWarning(
        val message: String,
        val backendDomain: String,
        val frontendDomain: String
    ) : ValidationResult()

    /**
     * Validation Field Enum
     *
     * Indicates which field failed validation.
     */
    enum class ValidationField {
        BACKEND_URL,
        FRONTEND_URL,
        BOTH
    }

    /**
     * Connectivity Error Enum
     *
     * Categorizes different types of connectivity errors.
     */
    enum class ConnectivityError {
        /** Domain name could not be resolved */
        DNS_FAILURE,

        /** Connection refused (port closed or server down) */
        CONNECTION_REFUSED,

        /** Request exceeded timeout period */
        TIMEOUT,

        /** HTTPS certificate invalid or expired */
        SSL_ERROR,

        /** Device has no network connection */
        NETWORK_UNAVAILABLE,

        /** Server returned 5xx error */
        SERVER_ERROR
    }

    /**
     * Returns true if validation was successful
     *
     * Convenience method for checking if result is [Valid].
     *
     * @return true if result is Valid, false otherwise
     */
    fun isSuccess(): Boolean = this is Valid

    /**
     * Returns true if validation failed
     *
     * Convenience method for checking if result is not [Valid].
     *
     * @return true if result is not Valid, false otherwise
     */
    fun isError(): Boolean = !isSuccess()

    /**
     * Returns true if result requires user confirmation
     *
     * User confirmation is required for:
     * - [Unreachable]: Server cannot be reached, but format is valid
     * - [DomainMismatchWarning]: Different domains may be intentional
     *
     * @return true if user confirmation required, false otherwise
     */
    fun requiresUserConfirmation(): Boolean {
        return when (this) {
            is Unreachable -> true
            is DomainMismatchWarning -> true
            else -> false
        }
    }
}
