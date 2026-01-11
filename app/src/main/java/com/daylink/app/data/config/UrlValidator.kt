package com.daylink.app.data.config

import android.util.Patterns
import com.daylink.app.BuildConfig
import java.net.URL

/**
 * URL Validator Utility
 *
 * Provides multi-layered URL validation with regex, security checks, production vs debug rules,
 * and domain mismatch detection.
 *
 * SECURITY CRITICAL: This component implements defense-in-depth against:
 * - XSS attacks (javascript://, data:// schemes)
 * - SSRF attacks (private IP ranges in production)
 * - Configuration errors (localhost in production)
 * - Invalid URL formats
 *
 * @see ValidationResult
 */
class UrlValidator {

    companion object {
        /** Regex pattern for HTTP/HTTPS URL validation */
        private val URL_PATTERN = Regex("^https?://[\\w\\.-]+(:\\d+)?(/.*)?$")

        /** Blocked URL schemes (XSS prevention) */
        private val BLOCKED_SCHEMES = setOf("javascript", "file", "content", "data", "about")

        /** Private IP range regex patterns */
        private val PRIVATE_IP_PATTERNS = listOf(
            Regex("^10\\..+"),                      // Class A private
            Regex("^172\\.(1[6-9]|2[0-9]|3[01])\\..+"),  // Class B private
            Regex("^192\\.168\\..+")                // Class C private
        )
    }

    /**
     * Validates URL with security checks
     *
     * Performs multi-layered validation:
     * 1. Empty check
     * 2. Scheme validation (block javascript://, file://, etc.)
     * 3. Format validation (regex + Android Patterns)
     * 4. Production-specific checks (localhost, private IPs)
     * 5. Port range validation
     * 6. IP address format validation
     *
     * @param url URL to validate
     * @param isProductionBuild Whether this is a production build (default: from BuildConfig)
     * @return ValidationResult indicating success or specific error
     */
    fun validate(url: String, isProductionBuild: Boolean = !BuildConfig.DEBUG): ValidationResult {
        // Layer 1: Empty check
        if (url.isBlank()) {
            return ValidationResult.InvalidFormat(
                message = "URL cannot be empty",
                field = ValidationResult.ValidationField.BOTH
            )
        }

        // Layer 2: Scheme validation (security)
        val scheme = try {
            URL(url).protocol.lowercase()
        } catch (e: Exception) {
            return ValidationResult.InvalidFormat(
                message = "Invalid URL format: ${e.message}",
                field = ValidationResult.ValidationField.BOTH
            )
        }

        if (scheme in BLOCKED_SCHEMES) {
            return ValidationResult.InvalidFormat(
                message = "Blocked URL scheme: $scheme (security risk)",
                field = ValidationResult.ValidationField.BOTH
            )
        }

        if (scheme !in setOf("http", "https")) {
            return ValidationResult.InvalidFormat(
                message = "Invalid URL scheme: $scheme (only HTTP/HTTPS allowed)",
                field = ValidationResult.ValidationField.BOTH
            )
        }

        // Layer 3: Format validation
        if (!URL_PATTERN.matches(url)) {
            return ValidationResult.InvalidFormat(
                message = "Invalid URL format",
                field = ValidationResult.ValidationField.BOTH
            )
        }

        if (!Patterns.WEB_URL.matcher(url).matches()) {
            return ValidationResult.InvalidFormat(
                message = "Invalid URL format (failed Android validation)",
                field = ValidationResult.ValidationField.BOTH
            )
        }

        // Layer 4: URL parsing validation
        val parsedUrl = try {
            URL(url)
        } catch (e: Exception) {
            return ValidationResult.InvalidFormat(
                message = "Invalid URL: ${e.message}",
                field = ValidationResult.ValidationField.BOTH
            )
        }

        val host = parsedUrl.host.lowercase()

        // Production-specific checks
        if (isProductionBuild) {
            // Block localhost/127.0.0.1 in production
            if (host in setOf("localhost", "127.0.0.1", "0.0.0.0")) {
                return ValidationResult.InvalidFormat(
                    message = "Localhost not allowed in production builds",
                    field = ValidationResult.ValidationField.BOTH
                )
            }

            // Block private IP ranges in production
            if (PRIVATE_IP_PATTERNS.any { it.matches(host) }) {
                return ValidationResult.InvalidFormat(
                    message = "Private IP addresses not allowed in production builds",
                    field = ValidationResult.ValidationField.BOTH
                )
            }
        }

        // Layer 5: Port validation
        val port = parsedUrl.port
        if (port != -1 && (port < 1 || port > 65535)) {
            return ValidationResult.InvalidFormat(
                message = "Invalid port number: $port (must be 1-65535)",
                field = ValidationResult.ValidationField.BOTH
            )
        }

        // Layer 6: IP address format validation
        if (isIpAddress(host)) {
            val octets = host.split(".")
            if (octets.size != 4) {
                return ValidationResult.InvalidFormat(
                    message = "Invalid IP address format",
                    field = ValidationResult.ValidationField.BOTH
                )
            }

            // Validate each octet
            octets.forEach { octet ->
                val value = octet.toIntOrNull()
                if (value == null || value < 0 || value > 255) {
                    return ValidationResult.InvalidFormat(
                        message = "Invalid IP address format (octet out of range)",
                        field = ValidationResult.ValidationField.BOTH
                    )
                }
            }
        }

        // T026: Normalize URL (trailing slash removal, lowercase domain)
        val normalizedUrl = normalizeUrl(url)

        // All validations passed
        return ValidationResult.Valid(latencyMs = 0, normalizedUrl = normalizedUrl)
    }

    /**
     * Normalize URL by removing trailing slashes and converting domain to lowercase
     *
     * Normalization rules:
     * - Remove all trailing slashes from path
     * - Convert domain to lowercase
     * - Preserve protocol (http/https)
     * - Preserve port numbers
     * - Preserve path segments (except trailing slashes)
     *
     * Examples:
     * - "HTTP://SERVER.COM:8000/" → "http://server.com:8000"
     * - "http://example.com:8000///" → "http://example.com:8000"
     * - "http://192.168.1.100:8000/api/" → "http://192.168.1.100:8000/api"
     *
     * @param url Original URL
     * @return Normalized URL
     */
    private fun normalizeUrl(url: String): String {
        return try {
            val parsed = URL(url)
            val normalizedHost = parsed.host.lowercase()
            val normalizedProtocol = parsed.protocol.lowercase()
            val port = if (parsed.port != -1) ":${parsed.port}" else ""

            // Remove trailing slashes from path
            var normalizedPath = parsed.path
            while (normalizedPath.endsWith("/")) {
                normalizedPath = normalizedPath.dropLast(1)
            }

            // Build normalized URL
            "$normalizedProtocol://$normalizedHost$port$normalizedPath"
        } catch (e: Exception) {
            // Fallback to original URL if normalization fails
            url
        }
    }

    /**
     * Validates that backend and frontend domains match
     *
     * Checks for domain mismatch between backend and frontend URLs.
     * Same root domain with different subdomains is allowed.
     * Completely different domains trigger a warning.
     *
     * @param backendUrl Backend API URL
     * @param frontendUrl Frontend WebView URL
     * @return ValidationResult.Valid if domains match, DomainMismatchWarning if different
     */
    fun validateDomainMatch(backendUrl: String, frontendUrl: String): ValidationResult {
        val backendDomain = try {
            extractDomain(backendUrl)
        } catch (e: Exception) {
            return ValidationResult.InvalidFormat(
                message = "Invalid backend URL",
                field = ValidationResult.ValidationField.BACKEND_URL
            )
        }

        val frontendDomain = try {
            extractDomain(frontendUrl)
        } catch (e: Exception) {
            return ValidationResult.InvalidFormat(
                message = "Invalid frontend URL",
                field = ValidationResult.ValidationField.FRONTEND_URL
            )
        }

        // Same domain - all good
        if (backendDomain == frontendDomain) {
            return ValidationResult.Valid(latencyMs = 0, normalizedUrl = backendUrl)
        }

        // Check if same root domain (different subdomains allowed)
        val backendRoot = extractRootDomain(backendDomain)
        val frontendRoot = extractRootDomain(frontendDomain)

        if (backendRoot == frontendRoot && backendRoot.isNotBlank()) {
            // Same root domain, different subdomains - acceptable
            return ValidationResult.Valid(latencyMs = 0, normalizedUrl = backendUrl)
        }

        // Completely different domains - warning
        return ValidationResult.DomainMismatchWarning(
            message = "Backend and frontend use different domains. This may cause issues if intentional (e.g., staging vs production).",
            backendDomain = backendDomain,
            frontendDomain = frontendDomain
        )
    }

    /**
     * Extracts domain from URL
     *
     * @param url URL to extract domain from
     * @return Domain name or IP address
     */
    private fun extractDomain(url: String): String {
        return URL(url).host
    }

    /**
     * Extracts root domain from domain name
     *
     * Examples:
     * - "api.example.com" -> "example.com"
     * - "example.com" -> "example.com"
     * - "your-server-ip" -> "your-server-ip" (IP addresses returned as-is)
     *
     * @param domain Full domain name
     * @return Root domain
     */
    private fun extractRootDomain(domain: String): String {
        // IP addresses don't have root domains
        if (isIpAddress(domain)) {
            return domain
        }

        // Split by dots and take last two parts (root domain)
        val parts = domain.split(".")
        return if (parts.size >= 2) {
            "${parts[parts.size - 2]}.${parts[parts.size - 1]}"
        } else {
            domain
        }
    }

    /**
     * Checks if string is an IP address
     *
     * Uses Android's built-in IP address pattern matcher.
     *
     * @param host Host string to check
     * @return true if IP address, false otherwise
     */
    private fun isIpAddress(host: String): Boolean {
        return Patterns.IP_ADDRESS.matcher(host).matches()
    }
}
