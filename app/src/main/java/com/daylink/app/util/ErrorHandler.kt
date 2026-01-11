package com.daylink.app.util

import android.util.Log
import retrofit2.HttpException
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/**
 * ErrorHandler - Centralized error handling utility for API calls and network operations.
 *
 * Part of Feature 019 Phase 10 (T106-T109): Error handling improvements
 *
 * **Features**:
 * - Network error detection and user-friendly messages
 * - HTTP status code handling (403, 404, 400, 500)
 * - Permission error handling (403 Forbidden)
 * - Not found error handling (404)
 * - Validation error handling (400 Bad Request)
 * - Automatic logging with Timber/Log
 *
 * **Usage Example**:
 * ```
 * suspend fun getProjects(workspaceId: String): ApiResult<List<Project>> {
 *     return try {
 *         val response = api.getProjects(workspaceId)
 *         ApiResult.Success(response)
 *     } catch (e: Exception) {
 *         ErrorHandler.handleApiError(e, TAG)
 *     }
 * }
 * ```
 *
 * @since 2025-10-18
 */
object ErrorHandler {

    /**
     * Handle API errors and convert to user-friendly ApiResult.Error.
     *
     * Categorizes errors into:
     * - Network errors (no internet, timeout)
     * - HTTP errors (403, 404, 400, 500)
     * - Unknown errors
     *
     * @param exception The caught exception
     * @param tag Log tag for debugging (usually class name)
     * @return ApiResult.Error with appropriate message
     */
    fun <T> handleApiError(exception: Exception, tag: String): ApiResult<T> {
        Log.e(tag, "API error occurred", exception)

        return when (exception) {
            // T106: Network errors
            is UnknownHostException -> {
                Log.w(tag, "Network error: No internet connection")
                ApiResult.Error(-1, "No internet connection. Please check your network settings.", exception)
            }
            is SocketTimeoutException -> {
                Log.w(tag, "Network error: Request timed out")
                ApiResult.Error(-2, "Request timed out. Please try again.", exception)
            }
            is IOException -> {
                Log.w(tag, "Network error: IO exception", exception)
                ApiResult.Error(-3, "Network error. Please check your connection and try again.", exception)
            }

            // HTTP errors
            is HttpException -> {
                handleHttpException(exception, tag)
            }

            // Unknown errors
            else -> {
                Log.e(tag, "Unknown error: ${exception.message}", exception)
                ApiResult.Error(-999, "An unexpected error occurred. Please try again later.", exception)
            }
        }
    }

    /**
     * Handle HTTP exceptions based on status code.
     *
     * T107: 403 Forbidden - Permission denied
     * T108: 404 Not Found - Resource doesn't exist
     * T109: 400 Bad Request - Validation errors
     *
     * @param exception HttpException from Retrofit
     * @param tag Log tag for debugging
     * @return ApiResult.Error with appropriate message
     */
    private fun <T> handleHttpException(exception: HttpException, tag: String): ApiResult<T> {
        val code = exception.code()
        val errorBody = exception.response()?.errorBody()?.string()

        return when (code) {
            // T109: 400 Bad Request - Validation errors
            400 -> {
                Log.w(tag, "Validation error (400): $errorBody")
                val message = parseValidationError(errorBody) ?: "Invalid request. Please check your input."
                ApiResult.Error(code, message, exception)
            }

            // 401 Unauthorized - Authentication required
            401 -> {
                Log.w(tag, "Authentication error (401): $errorBody")
                ApiResult.Error(code, "Authentication required. Please log in again.", exception)
            }

            // T107: 403 Forbidden - Permission denied
            403 -> {
                Log.w(tag, "Permission denied (403): $errorBody")
                ApiResult.Error(code, "You don't have permission to access this resource.", exception)
            }

            // T108: 404 Not Found - Resource doesn't exist
            404 -> {
                Log.w(tag, "Resource not found (404): $errorBody")
                ApiResult.Error(code, "Resource not found. It may have been deleted or moved.", exception)
            }

            // 409 Conflict - Resource conflict
            409 -> {
                Log.w(tag, "Conflict error (409): $errorBody")
                ApiResult.Error(code, "Conflict detected. The resource may have been modified by another user.", exception)
            }

            // 422 Unprocessable Entity - Semantic validation error
            422 -> {
                Log.w(tag, "Semantic validation error (422): $errorBody")
                val message = parseValidationError(errorBody) ?: "Unable to process request. Please check your input."
                ApiResult.Error(code, message, exception)
            }

            // 500 Internal Server Error
            in 500..599 -> {
                Log.e(tag, "Server error ($code): $errorBody")
                ApiResult.Error(code, "Server error. Please try again later.", exception)
            }

            // Other HTTP errors
            else -> {
                Log.e(tag, "HTTP error ($code): $errorBody")
                ApiResult.Error(code, "Request failed (Error $code). Please try again.", exception)
            }
        }
    }

    /**
     * Parse validation error response to extract user-friendly message.
     *
     * T109: Extract field-specific validation errors from API response
     *
     * Expected JSON format:
     * ```json
     * {
     *   "detail": "Validation error",
     *   "errors": {
     *     "title": "Title is required",
     *     "workspace_id": "Invalid workspace ID"
     *   }
     * }
     * ```
     *
     * @param errorBody JSON error response body
     * @return User-friendly error message or null
     */
    private fun parseValidationError(errorBody: String?): String? {
        if (errorBody.isNullOrBlank()) return null

        return try {
            // Simple parsing - extract first error message
            // TODO: Use JSON parser (kotlinx.serialization or Gson) for complex cases
            when {
                errorBody.contains("title", ignoreCase = true) -> "Invalid title"
                errorBody.contains("description", ignoreCase = true) -> "Invalid description"
                errorBody.contains("workspace", ignoreCase = true) -> "Invalid workspace"
                errorBody.contains("space", ignoreCase = true) -> "Invalid space"
                errorBody.contains("name", ignoreCase = true) -> "Invalid name"
                else -> null
            }
        } catch (e: Exception) {
            Log.e("ErrorHandler", "Failed to parse validation error", e)
            null
        }
    }

    /**
     * Check if error is due to permission denial (403).
     *
     * T107: Helper for detecting permission errors
     *
     * @param exception The caught exception
     * @return true if 403 Forbidden, false otherwise
     */
    fun isPermissionError(exception: Exception): Boolean {
        return (exception is HttpException) && exception.code() == 403
    }

    /**
     * Check if error is due to resource not found (404).
     *
     * T108: Helper for detecting not found errors
     *
     * @param exception The caught exception
     * @return true if 404 Not Found, false otherwise
     */
    fun isNotFoundError(exception: Exception): Boolean {
        return (exception is HttpException) && exception.code() == 404
    }

    /**
     * Check if error is due to network issues.
     *
     * T106: Helper for detecting network errors
     *
     * @param exception The caught exception
     * @return true if network error, false otherwise
     */
    fun isNetworkError(exception: Exception): Boolean {
        return exception is UnknownHostException ||
                exception is SocketTimeoutException ||
                exception is IOException
    }

    /**
     * Get user-friendly error message for display.
     *
     * Convenience method to extract message from Exception or ApiResult.
     *
     * @param exception The caught exception
     * @return User-friendly error message
     */
    fun getUserMessage(exception: Exception): String {
        return when (exception) {
            is HttpException -> {
                when (exception.code()) {
                    400 -> "Invalid request. Please check your input."
                    401 -> "Authentication required. Please log in again."
                    403 -> "You don't have permission to access this resource."
                    404 -> "Resource not found."
                    409 -> "Conflict detected. Please refresh and try again."
                    in 500..599 -> "Server error. Please try again later."
                    else -> "Request failed. Please try again."
                }
            }
            is UnknownHostException -> "No internet connection. Please check your network."
            is SocketTimeoutException -> "Request timed out. Please try again."
            is IOException -> "Network error. Please check your connection."
            else -> exception.message ?: "An unexpected error occurred."
        }
    }
}
