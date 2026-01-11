package com.daylink.app.auth

import kotlinx.serialization.Serializable
import java.util.Date

/**
 * AuthState - Data class for OIDC token storage
 *
 * Purpose: Represents the complete authentication state including tokens,
 * expiration times, and user information extracted from ID token claims.
 *
 * Feature: 032-fix-android-authentication
 * Reference: specs/032-fix-android-authentication/data-model.md
 *
 * Security:
 * - Tokens should be stored using EncryptedSharedPreferences
 * - Access token used for API requests (Bearer authorization)
 * - Refresh token used for obtaining new access tokens
 * - ID token contains user information but not used for authorization
 *
 * @property accessToken JWT access token for API authorization
 * @property accessTokenExpiration Unix timestamp (milliseconds) when access token expires
 * @property refreshToken Opaque refresh token for token renewal
 * @property refreshTokenExpiration Unix timestamp (milliseconds) when refresh token expires
 * @property idToken JWT ID token containing user claims
 * @property userId User's UUID extracted from 'sub' claim
 * @property userEmail User's email extracted from 'email' claim
 * @property userName User's display name extracted from 'name' claim
 */
@Serializable
data class AuthState(
    val accessToken: String,
    val accessTokenExpiration: Long,
    val refreshToken: String,
    val refreshTokenExpiration: Long,
    val idToken: String,
    val userId: String,
    val userEmail: String,
    val userName: String
) {
    /**
     * Check if the access token is expired
     *
     * @param bufferSeconds Number of seconds before actual expiry to consider token expired (default 60)
     * @return true if token is expired or will expire within buffer period
     */
    fun isAccessTokenExpired(bufferSeconds: Int = 60): Boolean {
        val bufferMillis = bufferSeconds * 1000L
        val now = System.currentTimeMillis()
        return now >= (accessTokenExpiration - bufferMillis)
    }

    /**
     * Check if the refresh token is expired
     *
     * @param bufferSeconds Number of seconds before actual expiry to consider token expired (default 300)
     * @return true if refresh token is expired or will expire within buffer period
     */
    fun isRefreshTokenExpired(bufferSeconds: Int = 300): Boolean {
        val bufferMillis = bufferSeconds * 1000L
        val now = System.currentTimeMillis()
        return now >= (refreshTokenExpiration - bufferMillis)
    }

    /**
     * Get remaining time until access token expires
     *
     * @return Remaining time in milliseconds, or 0 if already expired
     */
    fun getAccessTokenRemainingTime(): Long {
        val now = System.currentTimeMillis()
        val remaining = accessTokenExpiration - now
        return if (remaining > 0) remaining else 0
    }

    /**
     * Get remaining time until refresh token expires
     *
     * @return Remaining time in milliseconds, or 0 if already expired
     */
    fun getRefreshTokenRemainingTime(): Long {
        val now = System.currentTimeMillis()
        val remaining = refreshTokenExpiration - now
        return if (remaining > 0) remaining else 0
    }

    /**
     * Create a copy with updated tokens
     *
     * Used when refreshing tokens to preserve user information while updating tokens.
     * When a new refresh token is provided (token rotation), also updates the refresh
     * token expiration to a fresh 360-day window.
     *
     * @param newAccessToken New access token
     * @param newAccessTokenExpiration New access token expiration timestamp
     * @param newRefreshToken New refresh token (optional, may not rotate)
     * @param newRefreshTokenExpiration New refresh token expiration timestamp (optional)
     * @param newIdToken New ID token (optional)
     * @return Updated AuthState with new tokens
     */
    fun withUpdatedTokens(
        newAccessToken: String,
        newAccessTokenExpiration: Long,
        newRefreshToken: String? = null,
        newRefreshTokenExpiration: Long? = null,
        newIdToken: String? = null
    ): AuthState {
        return copy(
            accessToken = newAccessToken,
            accessTokenExpiration = newAccessTokenExpiration,
            refreshToken = newRefreshToken ?: refreshToken,
            // Update refresh token expiration when a new refresh token is provided
            refreshTokenExpiration = newRefreshTokenExpiration ?: refreshTokenExpiration,
            idToken = newIdToken ?: idToken
        )
    }

    /**
     * Format expiration time for display
     *
     * @param expirationTime Unix timestamp in milliseconds
     * @return Human-readable expiration time
     */
    private fun formatExpiration(expirationTime: Long): String {
        return Date(expirationTime).toString()
    }

    /**
     * Get debug information (excludes sensitive token values)
     *
     * @return Debug string with non-sensitive information
     */
    fun toDebugString(): String {
        return """
            AuthState:
            - User ID: $userId
            - User Email: $userEmail
            - User Name: $userName
            - Access Token Expired: ${isAccessTokenExpired()}
            - Access Token Expires: ${formatExpiration(accessTokenExpiration)}
            - Refresh Token Expired: ${isRefreshTokenExpired()}
            - Refresh Token Expires: ${formatExpiration(refreshTokenExpiration)}
            - Has ID Token: ${idToken.isNotEmpty()}
        """.trimIndent()
    }

    companion object {
        /**
         * Calculate expiration timestamp from expires_in seconds
         *
         * @param expiresIn Number of seconds until expiration
         * @return Unix timestamp in milliseconds when token expires
         */
        fun calculateExpiration(expiresIn: Long): Long {
            return System.currentTimeMillis() + (expiresIn * 1000L)
        }

        /**
         * Create AuthState from token response
         *
         * This is typically used after token exchange or refresh.
         * User information should be extracted from ID token claims.
         *
         * @param accessToken Access token from response
         * @param expiresIn Access token lifetime in seconds
         * @param refreshToken Refresh token from response
         * @param refreshExpiresIn Refresh token lifetime in seconds (default 360 days)
         * @param idToken ID token from response
         * @param userId User ID from 'sub' claim
         * @param userEmail User email from 'email' claim
         * @param userName User name from 'name' claim
         * @return New AuthState instance
         */
        fun fromTokenResponse(
            accessToken: String,
            expiresIn: Long,
            refreshToken: String,
            refreshExpiresIn: Long = 360 * 24 * 60 * 60, // 360 days in seconds
            idToken: String,
            userId: String,
            userEmail: String,
            userName: String
        ): AuthState {
            return AuthState(
                accessToken = accessToken,
                accessTokenExpiration = calculateExpiration(expiresIn),
                refreshToken = refreshToken,
                refreshTokenExpiration = calculateExpiration(refreshExpiresIn),
                idToken = idToken,
                userId = userId,
                userEmail = userEmail,
                userName = userName
            )
        }
    }
}