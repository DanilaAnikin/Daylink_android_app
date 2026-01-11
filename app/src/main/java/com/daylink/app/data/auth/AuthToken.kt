package com.daylink.app.data.auth

/**
 * Represents JWT access and refresh tokens stored locally in Android Keystore.
 *
 * Storage: EncryptedSharedPreferences (Android Keystore-backed)
 *
 * @property accessToken Short-lived authentication token (30 min expiry)
 * @property accessTokenExpiresAt Access token expiration timestamp in milliseconds
 * @property refreshToken Long-lived session token (730 days for Remember Me)
 * @property refreshTokenExpiresAt Refresh token expiration timestamp in milliseconds
 * @property tokenType Token type for Authorization header
 * @property rememberMe User preference for extended session
 */
data class AuthToken(
    val accessToken: String,
    val accessTokenExpiresAt: Long,
    val refreshToken: String? = null,
    val refreshTokenExpiresAt: Long? = null,
    val tokenType: String = "Bearer",
    val rememberMe: Boolean = false
) {
    /**
     * Check if access token has expired.
     *
     * @return true if current time >= expiration time
     */
    fun isAccessTokenExpired(): Boolean {
        return System.currentTimeMillis() >= accessTokenExpiresAt
    }

    /**
     * Check if refresh token has expired.
     *
     * @return true if refresh token is null or current time >= expiration time
     */
    fun isRefreshTokenExpired(): Boolean {
        return refreshTokenExpiresAt?.let { System.currentTimeMillis() >= it } ?: true
    }

    /**
     * Check if token needs refresh (5 minutes before expiry).
     *
     * @return true if current time >= (expiration time - 5 minutes)
     */
    fun needsRefresh(): Boolean {
        val fiveMinutesInMillis = 5 * 60 * 1000
        return System.currentTimeMillis() >= (accessTokenExpiresAt - fiveMinutesInMillis)
    }
}
