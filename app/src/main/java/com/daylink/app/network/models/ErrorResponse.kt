package com.daylink.app.network.models

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.HttpException
import java.io.IOException

/**
 * Standard error response from backend API.
 * All API errors follow this structure for consistent error handling.
 */
@Serializable
data class ErrorResponse(
    /**
     * Human-readable error message for display to user.
     */
    val detail: String,

    /**
     * Optional machine-readable error code for specific error handling.
     */
    @SerialName("error_code")
    val errorCode: String? = null,

    /**
     * Optional field-specific validation errors.
     * Map of field name to list of error messages for that field.
     * Example: {"email": ["Invalid email format"], "password": ["Password too short"]}
     */
    @SerialName("field_errors")
    val fieldErrors: Map<String, List<String>>? = null,

    /**
     * Account lockout timestamp (milliseconds).
     * Present for 423 Locked responses.
     */
    @SerialName("locked_until")
    val lockedUntil: Long? = null,

    /**
     * Cooldown seconds before retry allowed.
     * Present for 429 Rate Limit responses.
     */
    @SerialName("cooldown_seconds")
    val cooldownSeconds: Int? = null,

    /**
     * Remaining attempts before lockout.
     * Present for authentication failure responses.
     */
    @SerialName("remaining_attempts")
    val remainingAttempts: Int? = null,

    /**
     * Whether OTP has expired.
     * Present for 410 Gone responses.
     */
    val expired: Boolean? = null,

    /**
     * Whether max attempts exceeded.
     * Present for 423 Locked responses (OTP verification).
     */
    @SerialName("max_attempts_exceeded")
    val maxAttemptsExceeded: Boolean? = null
)

/**
 * Sealed class representing different types of API errors.
 * Used for type-safe error handling and UI display.
 */
sealed class ApiError : Exception() {
    /**
     * Network connectivity error (no internet, timeout, DNS failure).
     */
    @Serializable
    data class NetworkError(
        override val message: String = "No internet connection. Please check your network and try again."
    ) : ApiError()

    /**
     * Unauthorized error (invalid credentials, expired token).
     * HTTP 401 Unauthorized.
     */
    @Serializable
    data class UnauthorizedError(
        override val message: String = "Invalid email or password",
        val shouldClearTokens: Boolean = false
    ) : ApiError()

    /**
     * Validation error (invalid input format, missing required fields).
     * HTTP 400 Bad Request.
     */
    @Serializable
    data class ValidationError(
        override val message: String,
        val fieldErrors: Map<String, List<String>>? = null
    ) : ApiError()

    /**
     * Rate limit exceeded (too many requests).
     * HTTP 429 Too Many Requests.
     */
    @Serializable
    data class RateLimitError(
        override val message: String,
        val cooldownSeconds: Int,
        val lockedUntil: String? = null // ISO 8601 timestamp when rate limit resets
    ) : ApiError()

    /**
     * Account locked due to failed login attempts.
     * HTTP 423 Locked.
     */
    @Serializable
    data class AccountLockedError(
        override val message: String,
        val lockedUntil: Long? = null
    ) : ApiError()

    /**
     * OTP expired (10 minutes passed).
     * HTTP 410 Gone.
     */
    @Serializable
    data class OtpExpiredError(
        override val message: String = "OTP code has expired. Request a new code."
    ) : ApiError()

    /**
     * Server error (backend 500 errors).
     * HTTP 500-599.
     */
    @Serializable
    data class ServerError(
        override val message: String = "Server error. Please try again later."
    ) : ApiError()

    /**
     * Unknown/unexpected error.
     */
    @Serializable
    data class UnknownError(
        override val message: String = "An unexpected error occurred"
    ) : ApiError()
}

/**
 * Extension function to convert Throwable to ApiError.
 * Parses HTTP exceptions and network errors into appropriate ApiError types.
 *
 * @return Typed ApiError for proper error handling and display
 */
fun Throwable.toApiError(): ApiError {
    return when (this) {
        is HttpException -> {
            val errorBody = try {
                response()?.errorBody()?.string()
                // In production, parse JSON errorBody to ErrorResponse
                // For now, use HTTP code and response message
            } catch (e: Exception) {
                null
            }

            when (code()) {
                400 -> ApiError.ValidationError(
                    message = message() ?: "Invalid request. Please check your input.",
                    fieldErrors = null // TODO: Parse from errorBody
                )

                401 -> ApiError.UnauthorizedError(
                    message = message() ?: "Invalid credentials",
                    shouldClearTokens = true
                )

                403 -> ApiError.UnauthorizedError(
                    message = "Access denied",
                    shouldClearTokens = false
                )

                404 -> ApiError.ValidationError(
                    message = "User not found",
                    fieldErrors = null
                )

                410 -> ApiError.OtpExpiredError()

                423 -> ApiError.AccountLockedError(
                    message = message() ?: "Account temporarily locked",
                    lockedUntil = null // TODO: Parse from errorBody
                )

                429 -> ApiError.RateLimitError(
                    message = message() ?: "Too many requests. Please wait before trying again.",
                    cooldownSeconds = 60 // TODO: Parse from errorBody
                )

                in 500..599 -> ApiError.ServerError(
                    message = "Server error. Please try again later."
                )

                else -> ApiError.UnknownError(
                    message = message() ?: "An unexpected error occurred"
                )
            }
        }

        is IOException -> ApiError.NetworkError(
            message = "No internet connection. Please check your network and try again."
        )

        else -> ApiError.UnknownError(
            message = message ?: "An unexpected error occurred"
        )
    }
}

/**
 * Get user-friendly error message from ApiError.
 * For display in UI error banners, toasts, or dialogs.
 */
fun ApiError.getUserMessage(): String {
    return when (this) {
        is ApiError.NetworkError -> message
        is ApiError.UnauthorizedError -> message
        is ApiError.ValidationError -> message
        is ApiError.RateLimitError -> "$message Please wait $cooldownSeconds seconds."
        is ApiError.AccountLockedError -> {
            if (lockedUntil != null) {
                val remainingMinutes = ((lockedUntil - System.currentTimeMillis()) / 60000).toInt()
                "$message Try again in $remainingMinutes minutes."
            } else {
                message
            }
        }
        is ApiError.OtpExpiredError -> message
        is ApiError.ServerError -> message
        is ApiError.UnknownError -> message
    }
}

/**
 * Check if error is retryable by user action.
 * Network errors and rate limits are retryable after some time.
 * Validation errors require user to fix input.
 */
fun ApiError.isRetryable(): Boolean {
    return when (this) {
        is ApiError.NetworkError -> true
        is ApiError.UnauthorizedError -> false
        is ApiError.ValidationError -> false
        is ApiError.RateLimitError -> true
        is ApiError.AccountLockedError -> true
        is ApiError.OtpExpiredError -> true
        is ApiError.ServerError -> true
        is ApiError.UnknownError -> false
    }
}
