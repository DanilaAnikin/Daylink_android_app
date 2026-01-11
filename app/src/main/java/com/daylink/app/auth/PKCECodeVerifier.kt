package com.daylink.app.auth

import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * PKCECodeVerifier - Utility class for PKCE (Proof Key for Code Exchange) generation
 *
 * Purpose: Generates cryptographically secure PKCE code verifier and challenge pairs
 * for OAuth2 Authorization Code Flow with PKCE (RFC 7636).
 *
 * PKCE prevents authorization code interception attacks by requiring the client
 * to prove possession of the original code_verifier that created the code_challenge.
 *
 * Feature: 032-fix-android-authentication
 * Reference: specs/032-fix-android-authentication/data-model.md
 *
 * Security:
 * - Uses SecureRandom for cryptographically secure random generation
 * - Code verifier: 64 URL-safe random characters (exceeds RFC 7636 minimum of 43)
 * - Code challenge: Base64URL-encoded SHA-256 hash of verifier
 * - No sensitive data logged
 */
data class PKCECodeVerifier(
    val codeVerifier: String,
    val codeChallenge: String,
    val method: String = "S256"
) {
    companion object {
        private const val CODE_VERIFIER_LENGTH = 64
        private val ALLOWED_CHARS = ('A'..'Z') + ('a'..'z') + ('0'..'9') + listOf('-', '.', '_', '~')

        /**
         * Generate a new PKCE code verifier and challenge pair
         *
         * Generates a cryptographically secure random code_verifier and its
         * corresponding SHA-256 code_challenge for use in OAuth2 PKCE flow.
         *
         * @return PKCECodeVerifier containing verifier, challenge, and method
         * @throws IllegalStateException if SHA-256 algorithm is not available
         */
        fun generate(): PKCECodeVerifier {
            val verifier = generateCodeVerifier()
            val challenge = generateCodeChallenge(verifier)
            return PKCECodeVerifier(verifier, challenge)
        }

        /**
         * Generate a cryptographically secure code verifier
         *
         * Creates a 64-character URL-safe random string using SecureRandom.
         * Conforms to RFC 7636 requirements: [A-Z] / [a-z] / [0-9] / "-" / "." / "_" / "~"
         *
         * @return 64-character URL-safe random string
         */
        private fun generateCodeVerifier(): String {
            val secureRandom = SecureRandom()
            return (1..CODE_VERIFIER_LENGTH)
                .map { ALLOWED_CHARS[secureRandom.nextInt(ALLOWED_CHARS.size)] }
                .joinToString("")
        }

        /**
         * Generate SHA-256 code challenge from verifier
         *
         * Creates a Base64URL-encoded SHA-256 hash of the code verifier.
         * This challenge is sent with the authorization request and later
         * verified when the verifier is sent with the token request.
         *
         * @param verifier The code verifier to hash
         * @return Base64URL-encoded SHA-256 hash of verifier
         * @throws IllegalStateException if SHA-256 algorithm is not available
         */
        private fun generateCodeChallenge(verifier: String): String {
            return try {
                val digest = MessageDigest.getInstance("SHA-256")
                val hash = digest.digest(verifier.toByteArray(Charsets.US_ASCII))
                // Use Base64 URL-safe encoding without padding
                Base64.encodeToString(hash, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
            } catch (e: Exception) {
                throw IllegalStateException("SHA-256 algorithm not available", e)
            }
        }

        /**
         * Verify that a code verifier matches a code challenge
         *
         * Used for testing and validation. In production, this verification
         * is performed by the authorization server.
         *
         * @param verifier The code verifier to verify
         * @param challenge The code challenge to verify against
         * @return true if SHA256(verifier) == challenge, false otherwise
         */
        fun verify(verifier: String, challenge: String): Boolean {
            return try {
                val computedChallenge = generateCodeChallenge(verifier)
                computedChallenge == challenge
            } catch (e: Exception) {
                false
            }
        }
    }
}