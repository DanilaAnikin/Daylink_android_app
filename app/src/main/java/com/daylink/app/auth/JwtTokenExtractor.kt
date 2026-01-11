package com.daylink.app.auth

import android.util.Base64
import com.google.gson.Gson
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * JWT Token Extractor (Feature 009 - T018)
 *
 * Extracts current user ID from JWT token claims without signature verification
 * (signature validation is server's responsibility)
 *
 * Caches decoded user ID for performance
 */
object JwtTokenExtractor {

    private val gson = Gson()
    private val userIdCache = mutableMapOf<String, String>()

    /**
     * Extract user ID from JWT token
     *
     * @param jwtToken JWT token string (format: header.payload.signature)
     * @return User ID extracted from token payload (UUID string)
     * @throws IllegalArgumentException if token is invalid or expired
     */
    fun extractUserIdFromToken(jwtToken: String): String {
        require(jwtToken.isNotBlank()) { "JWT token cannot be empty" }

        // Check cache first
        userIdCache[jwtToken]?.let { return it }

        try {
            // JWT structure: header.payload.signature
            val parts = jwtToken.split(".")
            require(parts.size == 3) { "Invalid JWT token format. Expected 3 parts, got ${parts.size}" }

            val payload = parts[1]

            // Decode Base64 payload
            val decodedBytes = Base64.decode(payload, Base64.URL_SAFE or Base64.NO_WRAP)
            val decodedPayload = String(decodedBytes, Charsets.UTF_8)

            // Parse JSON payload
            val claims = gson.fromJson(decodedPayload, JwtClaims::class.java)
                ?: throw IllegalArgumentException("Failed to parse JWT payload")

            // Validate expiration
            claims.exp?.let { expTimestamp ->
                val currentTimestamp = System.currentTimeMillis() / 1000
                if (currentTimestamp > expTimestamp) {
                    throw IllegalArgumentException("JWT token has expired")
                }
            }

            // Extract user_id (prefer user_id claim, fallback to sub)
            val userId = claims.userId
                ?: claims.sub
                ?: throw IllegalArgumentException("Missing user_id claim in JWT token")

            // Cache and return
            userIdCache[jwtToken] = userId
            return userId

        } catch (e: Exception) {
            when (e) {
                is IllegalArgumentException -> throw e
                else -> throw IllegalArgumentException("Failed to decode JWT token: ${e.message}", e)
            }
        }
    }

    /**
     * Clear cache (useful for testing or logout)
     */
    fun clearCache() {
        userIdCache.clear()
    }

    /**
     * JWT Claims data class
     * Backend returns user_id as UUID string
     */
    private data class JwtClaims(
        @SerialName("sub")
        val sub: String? = null,

        @SerialName("user_id")
        private val userIdRaw: Any? = null, // Can be String or Number (for backwards compatibility)

        @SerialName("email")
        val email: String? = null,

        @SerialName("exp")
        val exp: Long? = null
    ) {
        // Convert userIdRaw to String (handle both String and Number for backwards compatibility)
        val userId: String?
            get() = when (userIdRaw) {
                is String -> userIdRaw
                is Number -> userIdRaw.toString()
                else -> null
            }
    }
}
