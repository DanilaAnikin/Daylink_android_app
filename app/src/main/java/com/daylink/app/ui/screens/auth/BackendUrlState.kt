package com.daylink.app.ui.screens.auth

/**
 * Sealed class representing backend URL configuration states.
 * Used for reactive UI updates during URL validation and connectivity testing.
 *
 * State Transitions:
 * - Idle → Validating → Valid/InvalidFormat
 * - Valid → Testing → Reachable/Unreachable
 *
 * @see AuthViewModel.validateBackendUrl
 * @see AuthViewModel.testBackendUrl
 */
sealed class BackendUrlState {
    /**
     * Initial state - no URL validation/testing in progress.
     * Also used after resetting state or navigating away.
     */
    object Idle : BackendUrlState()

    /**
     * Validating URL format (http/https, localhost check, etc.).
     * This state is typically short-lived as format validation is synchronous.
     *
     * @param url The URL being validated
     */
    data class Validating(val url: String) : BackendUrlState()

    /**
     * URL format is valid.
     * User can now proceed with connectivity testing or authentication.
     *
     * @param url The validated URL (normalized: trailing slashes removed, lowercase domain)
     */
    data class Valid(val url: String) : BackendUrlState()

    /**
     * URL format is invalid.
     * Displays error message to user below TextField.
     *
     * @param url The invalid URL
     * @param reason User-friendly error message explaining validation failure
     *               Examples: "Invalid URL format. Use http:// or https://",
     *                        "Localhost URLs won't work on Android. Use your computer's IP address instead."
     */
    data class InvalidFormat(
        val url: String,
        val reason: String
    ) : BackendUrlState()

    /**
     * Testing server connectivity (5s timeout).
     * Shows loading indicator on "Test Connection" button.
     *
     * @param url The URL being tested
     */
    data class Testing(val url: String) : BackendUrlState()

    /**
     * Server is reachable.
     * Displays success message with response time.
     *
     * @param url The tested URL
     * @param latencyMs Response time in milliseconds (round-trip time)
     */
    data class Reachable(
        val url: String,
        val latencyMs: Long
    ) : BackendUrlState()

    /**
     * Server is unreachable.
     * User can choose to proceed anyway with explicit confirmation.
     *
     * @param url The tested URL
     * @param reason User-friendly error message explaining connectivity failure
     *               Examples: "Connection timed out (5s)",
     *                        "Connection refused - server may be down",
     *                        "DNS lookup failed - check URL"
     * @param canProceed If true, user can save unreachable URL with confirmation dialog
     *                   If false, URL must be corrected before proceeding
     */
    data class Unreachable(
        val url: String,
        val reason: String,
        val canProceed: Boolean = true
    ) : BackendUrlState()
}
