package com.daylink.app.network.models

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Authentication method enum
 * Represents the configured authentication method for a user
 */
enum class AuthMethod {
    @SerialName("password_only")
    PASSWORD_ONLY,      // User can only use password

    @SerialName("otp_only")
    OTP_ONLY,           // User can only use OTP (passwordless)

    @SerialName("password_or_otp")
    PASSWORD_OR_OTP,    // User can choose password or OTP

    @SerialName("password_then_otp")
    PASSWORD_THEN_OTP   // User must provide password AND OTP (2FA)
}

/**
 * User data class (from Backend API)
 * Represents authenticated user information returned from backend
 */
@Serializable
data class User(
    val id: String, // Backend returns UUID string ID
    val email: String,
    val username: String? = null,
    @SerialName("first_name") val firstName: String? = null,
    @SerialName("last_name") val lastName: String? = null,
    @SerialName("is_email_verified") val isEmailVerified: Boolean = false,
    @SerialName("authentication_method") val authenticationMethod: String?,
    @SerialName("is_admin") val isAdmin: Boolean = false,
    @SerialName("created_at") val createdAt: String, // ISO 8601 datetime string from backend
    @SerialName("last_login_at") val lastLoginAt: String? = null // ISO 8601 datetime string from backend
) {
    /**
     * Get display name from user data
     * Priority: firstName + lastName > username > email
     */
    fun getDisplayName(): String {
        return when {
            !firstName.isNullOrBlank() && !lastName.isNullOrBlank() -> "$firstName $lastName"
            !username.isNullOrBlank() -> username
            else -> email
        }
    }
}

/**
 * User authentication configuration (from Backend API)
 * Fetched from /otp/check-auth-config
 */
@Serializable
data class UserAuthConfig(
    val email: String,
    @SerialName("authentication_method") val authenticationMethod: String?,
    @SerialName("is_email_verified") val isEmailVerified: Boolean = false,
    @SerialName("requires_email_verification") val requiresEmailVerification: Boolean = true,
    @SerialName("account_locked") val accountLocked: Boolean = false,
    @SerialName("locked_until") val lockedUntil: String? = null, // ISO 8601 datetime string
    @SerialName("next_step") val nextStep: String? = null // "password", "otp", "account_locked", "user_not_found"
)

/**
 * Login request data class (API Request Model)
 * Request payload for password or OTP-based login
 */
@Serializable
data class LoginRequest(
    val email: String,
    val password: String? = null,
    @SerialName("otp_code") val otpCode: String? = null,
    @SerialName("remember_me") val rememberMe: Boolean = false
)

/**
 * Login response data class (API Response Model)
 * Response payload after successful authentication
 */
@Serializable
data class LoginResponse(
    @SerialName("access_token") val accessToken: String?,
    @SerialName("refresh_token") val refreshToken: String?,
    @SerialName("token_type") val tokenType: String = "Bearer",
    @SerialName("expires_in") val expiresIn: Long, // seconds
    val user: User,
    @SerialName("next_step") val nextStep: String? = null, // "email_verification", "otp_required", "account_locked", "complete", or null
    @SerialName("account_locked") val accountLocked: Boolean = false,
    @SerialName("locked_until") val lockedUntil: String? = null // ISO 8601 datetime string
)

/**
 * OTP request response data class (API Response Model)
 * Response after requesting OTP code via email
 */
@Serializable
data class OtpRequestResponse(
    val message: String,
    @SerialName("expires_at") val expiresAt: Long,
    @SerialName("delivery_method") val deliveryMethod: String,
    @SerialName("cooldown_seconds") val cooldownSeconds: Int = 0
) {
    /**
     * Format countdown timer as MM:SS string
     */
    fun formatCountdown(): String {
        val remainingSeconds = (expiresAt - System.currentTimeMillis()) / 1000
        val minutes = remainingSeconds / 60
        val seconds = remainingSeconds % 60
        return String.format("%02d:%02d", minutes, seconds)
    }
}

/**
 * OTP verification request data class (API Request Model)
 * Request payload for OTP code verification
 */
@Serializable
data class OtpVerificationRequest(
    val email: String,
    @SerialName("otp_code") val otpCode: String,
    val purpose: String // "login", "two_factor", "email_verification"
)

/**
 * OTP verification response data class (API Response Model)
 * Response payload after OTP verification
 */
@Serializable
data class OtpVerificationResponse(
    val success: Boolean,
    val message: String,
    @SerialName("access_token") val accessToken: String? = null,
    @SerialName("refresh_token") val refreshToken: String? = null,
    @SerialName("token_type") val tokenType: String? = null,
    @SerialName("expires_in") val expiresIn: Long? = null,
    val user: User? = null,
    @SerialName("remaining_attempts") val remainingAttempts: Int? = null,
    val expired: Boolean? = null,
    @SerialName("max_attempts_exceeded") val maxAttemptsExceeded: Boolean? = null
)

/**
 * Refresh token request data class (API Request Model)
 * Request payload for token refresh
 */
@Serializable
data class RefreshTokenRequest(
    @SerialName("refresh_token") val refreshToken: String
)

/**
 * Refresh token response data class (API Response Model)
 * Response payload after token refresh
 */
@Serializable
data class RefreshTokenResponse(
    @SerialName("access_token") val accessToken: String,
    @SerialName("refresh_token") val refreshToken: String,
    @SerialName("token_type") val tokenType: String,
    @SerialName("expires_in") val expiresIn: Long,
    @SerialName("refresh_token_expires_in") val refreshTokenExpiresIn: Long? = null
)

/**
 * Logout request data class (API Request Model)
 */
@Serializable
data class LogoutRequest(
    @SerialName("refresh_token") val refreshToken: String
)

/**
 * Logout response data class (API Response Model)
 */
@Serializable
data class LogoutResponse(
    val message: String
)

/**
 * Email check request (for /otp/check-auth-config)
 */
@Serializable
data class EmailCheckRequest(
    val email: String
)

/**
 * Change password request data class (API Request Model)
 */
@Serializable
data class ChangePasswordRequest(
    @SerialName("current_password") val currentPassword: String,
    @SerialName("new_password") val newPassword: String,
    @SerialName("confirm_new_password") val confirmNewPassword: String
)

/**
 * Change password response data class (API Response Model)
 */
@Serializable
data class ChangePasswordResponse(
    val message: String
)

/**
 * Update username request data class (API Request Model)
 */
@Serializable
data class UpdateUsernameRequest(
    @SerialName("new_username") val newUsername: String
)

/**
 * Update username response data class (API Response Model)
 */
@Serializable
data class UpdateUsernameResponse(
    val message: String,
    @SerialName("new_username") val newUsername: String
)

/**
 * Registration request data class (API Request Model)
 * Request payload for new user registration
 *
 * Note: Backend determines authentication_method automatically:
 * - If password is null/empty → "otp" (passwordless)
 * - If password is provided → "password"
 */
@Serializable
data class RegistrationRequest(
    val email: String,
    @SerialName("first_name") val firstName: String,
    @SerialName("last_name") val lastName: String,
    val password: String? = null, // null for OTP-only authentication
    @SerialName("confirm_password") val confirmPassword: String? = null // Required if password provided
)

/**
 * Registration response data class (API Response Model)
 * Response payload after successful registration
 */
@Serializable
data class RegistrationResponse(
    val message: String,
    @SerialName("user_id") val userId: String,
    val email: String,
    @SerialName("first_name") val firstName: String,
    @SerialName("last_name") val lastName: String,
    @SerialName("verification_required") val verificationRequired: Boolean = true,
    @SerialName("verification_id") val verificationId: String? = null,
    @SerialName("expires_at") val expiresAt: String? = null, // ISO 8601 datetime
    @SerialName("workspace_id") val workspaceId: String? = null
) {
    // Helper property for backward compatibility
    val otpSent: Boolean get() = verificationRequired
}

// Device registration models moved to ChatService.kt to avoid duplication
// See: com.daylink.app.network.DeviceRegistrationRequest
// See: com.daylink.app.network.DeviceRegistrationResponse
