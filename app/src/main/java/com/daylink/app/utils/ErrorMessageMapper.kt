package com.daylink.app.utils

/**
 * Error Message Mapper (Feature 009 - T024)
 *
 * Maps API error codes and network exceptions to user-friendly error messages
 *
 * Provides actionable feedback for conversation creation failures
 */
object ErrorMessageMapper {

    /**
     * Map API error code and message to user-friendly error message
     *
     * @param httpCode HTTP status code from API response
     * @param message Optional error message from API or exception
     * @return User-friendly error message with actionable feedback
     */
    fun mapApiError(httpCode: Int, message: String? = null): String {
        return when (httpCode) {
            // User errors (4xx)
            400 -> "Invalid request. Please try again or contact support."
            401, 403 -> "Session expired. Please log in again."
            404 -> "User not found. Please try a different search."
            408 -> "Request timed out. Check your connection and retry."
            422 -> "Invalid data. Please check your input and try again."

            // Server errors (5xx)
            500 -> "Server error. We're working on it. Please retry."
            502 -> "Service temporarily unavailable. Please retry in a moment."
            503 -> "Service overloaded. Please retry in a moment."
            504 -> "Request timed out. Check your connection and retry."

            // Network errors (no HTTP code)
            -1 -> when {
                message?.contains("offline", ignoreCase = true) == true ->
                    "You're offline. Conversation will be created when online."
                message?.contains("timeout", ignoreCase = true) == true ->
                    "Connection timed out. Check your network and retry."
                message?.contains("no internet", ignoreCase = true) == true ->
                    "No internet connection. Please check your network."
                else -> "Network error. Please check your connection and retry."
            }

            // Default fallback
            else -> message?.let {
                if (it.length > 100) {
                    "Failed to create conversation. Please try again."
                } else {
                    it
                }
            } ?: "Failed to create conversation. Please try again."
        }
    }

    /**
     * Map exception to user-friendly error message
     *
     * @param exception The exception that occurred
     * @return User-friendly error message
     */
    fun mapException(exception: Exception): String {
        return when {
            // Network exceptions
            exception is java.net.SocketTimeoutException ->
                "Connection timed out. Check your network and retry."
            exception is java.net.UnknownHostException ->
                "No internet connection. Please check your network."
            exception is java.io.IOException ->
                "Network error. Please check your connection and retry."

            // Authentication exceptions
            exception is IllegalArgumentException && exception.message?.contains("token", ignoreCase = true) == true ->
                "Session expired. Please log in again."
            exception is IllegalArgumentException && exception.message?.contains("expired", ignoreCase = true) == true ->
                "Session expired. Please log in again."

            // API exceptions
            exception.message?.contains("404", ignoreCase = true) == true ->
                "User not found. Please try a different search."
            exception.message?.contains("400", ignoreCase = true) == true ->
                "Invalid request. Please try again."
            exception.message?.contains("offline", ignoreCase = true) == true ->
                "You're offline. Conversation will be created when online."

            // Default fallback
            else -> exception.message?.let {
                if (it.length > 100) {
                    "Failed to create conversation. Please try again."
                } else {
                    it
                }
            } ?: "Failed to create conversation. Please try again."
        }
    }

    /**
     * Map retry exhaustion (5 retries failed) to user-friendly message
     *
     * @return User-friendly error message for max retries exhausted
     */
    fun mapRetryExhausted(): String {
        return "Failed after multiple attempts. Please try again later."
    }
}
