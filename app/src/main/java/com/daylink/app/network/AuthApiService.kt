package com.daylink.app.network

import com.daylink.app.network.models.*
import retrofit2.http.*

/**
 * Retrofit API service interface for authentication endpoints.
 * Defines all authentication-related API calls to the FastAPI backend.
 *
 * All endpoints match the Next.js frontend implementation to ensure
 * compatibility with the existing PostgreSQL database and backend.
 *
 * Reference: contracts/auth-api-contract.md
 */
interface AuthApiService {

    /**
     * Check user's authentication method configuration.
     * Determines which authentication flow to use (password, OTP, or both).
     *
     * @param request Email check request containing user's email
     * @return User authentication configuration
     *
     * Possible responses:
     * - 200 OK: Valid user configuration
     * - 400 Bad Request: Invalid email format
     * - 404 Not Found: User not found
     */
    @POST("/otp/check-auth-config")
    suspend fun checkAuthConfig(@Body request: EmailCheckRequest): UserAuthConfig

    /**
     * Authenticate user with password or OTP code.
     * Supports multiple authentication methods based on user configuration.
     *
     * @param request Login request with email and either password or OTP code
     * @return Login response with tokens or next step indicator
     *
     * Possible responses:
     * - 200 OK: Authentication successful (with/without tokens)
     * - 400 Bad Request: Missing or invalid credentials
     * - 401 Unauthorized: Invalid email or password
     * - 423 Locked: Account locked due to failed attempts
     *
     * Next step values:
     * - null: Authentication complete, tokens provided
     * - "email_verification": Email verification required
     * - "otp_required": OTP required for 2FA
     */
    @POST("/otp/login")
    suspend fun login(@Body request: LoginRequest): LoginResponse

    /**
     * Request OTP code delivery via email.
     * Used for OTP-only authentication or 2FA.
     *
     * @param email User's email address
     * @param deliveryMethod Delivery method (always "email" in MVP)
     * @return OTP request response with expiry time and cooldown
     *
     * Possible responses:
     * - 200 OK: OTP sent successfully
     * - 404 Not Found: User not found
     * - 429 Too Many Requests: Rate limit exceeded (60s cooldown)
     */
    @POST("/otp/request-login-otp")
    suspend fun requestLoginOtp(
        @Query("email") email: String,
        @Query("delivery_method") deliveryMethod: String = "email"
    ): OtpRequestResponse

    /**
     * Verify OTP code for login, 2FA, or email verification.
     *
     * @param request OTP verification request with code and purpose
     * @return Verification response with tokens (for login/2FA) or success message
     *
     * Possible responses:
     * - 200 OK: OTP verified successfully
     * - 401 Unauthorized: Invalid OTP code
     * - 410 Gone: OTP expired (10 minutes passed)
     * - 423 Locked: Max verification attempts exceeded (3 attempts)
     */
    @POST("/otp/verify")
    suspend fun verifyOtp(@Body request: OtpVerificationRequest): OtpVerificationResponse

    /**
     * Refresh access token using refresh token.
     * Implements token family rotation: new refresh token returned with each refresh.
     *
     * @param request Refresh token request
     * @return New access and refresh tokens
     *
     * Possible responses:
     * - 200 OK: Tokens refreshed successfully
     * - 401 Unauthorized: Invalid or expired refresh token
     *
     * Note: Old refresh token is invalidated after successful refresh (token rotation).
     */
    @POST("/auth/refresh")
    suspend fun refreshToken(@Body request: RefreshTokenRequest): RefreshTokenResponse

    /**
     * Get current authenticated user's information.
     * Also serves as token validation endpoint.
     *
     * @return Current user details
     *
     * Possible responses:
     * - 200 OK: Valid token, user details returned
     * - 401 Unauthorized: Invalid or expired access token
     *
     * Note: Authorization header automatically added by AuthInterceptor.
     */
    @GET("/auth/me")
    suspend fun getCurrentUser(): User

    /**
     * Logout user and revoke refresh token.
     * Invalidates the current session on the backend.
     *
     * @param request Logout request with refresh token to revoke
     * @return Logout response with success message
     *
     * Possible responses:
     * - 200 OK: Logout successful
     * - 401 Unauthorized: Invalid access token
     *
     * Note: After logout, client must clear local tokens using SecureTokenStorage.
     */
    @POST("/auth/logout")
    suspend fun logout(@Body request: LogoutRequest): LogoutResponse

    /**
     * Change user's password.
     * Requires current password verification for security.
     *
     * @param request Change password request with current and new passwords
     * @return Success message
     *
     * Possible responses:
     * - 200 OK: Password changed successfully
     * - 400 Bad Request: Invalid password format or passwords don't match
     * - 401 Unauthorized: Current password incorrect or invalid access token
     */
    @POST("/auth/change-password")
    suspend fun changePassword(@Body request: ChangePasswordRequest): ChangePasswordResponse

    /**
     * Update user's username.
     * Username must be unique and follow format requirements.
     *
     * @param request Update username request with new username
     * @return Success message with new username
     *
     * Possible responses:
     * - 200 OK: Username updated successfully
     * - 400 Bad Request: Username already taken or invalid format
     * - 401 Unauthorized: Invalid access token
     */
    @POST("/auth/update-username")
    suspend fun updateUsername(@Body request: UpdateUsernameRequest): UpdateUsernameResponse

    /**
     * Register new user account with OTP verification.
     * Creates account and sends OTP code for email verification.
     *
     * @param request Registration request with user details
     * @return Registration response with user ID and OTP sent confirmation
     *
     * Possible responses:
     * - 201 Created: Registration successful, OTP sent
     * - 409 Conflict: Email already registered
     * - 400 Bad Request: Invalid input data
     */
    @POST("/auth/register")
    suspend fun register(@Body request: RegistrationRequest): RegistrationResponse

    /**
     * Register device for FCM push notifications.
     *
     * Endpoint: POST /api/v1/devices/register?workspace_id={workspace_id}
     * Requires JWT authentication token in Authorization header.
     *
     * @param request Device registration request with device info and FCM token
     * @param workspaceId Workspace UUID to register device in (query parameter)
     * @return Device registration response with device details
     */
    @POST("/api/v1/devices/register")
    suspend fun registerDevice(
        @Body request: DeviceRegistrationRequest,
        @Query("workspace_id") workspaceId: String
    ): DeviceRegistrationResponse
}

