// data/chat/exceptions/ChatExceptions.kt
package com.daylink.app.data.chat.exceptions

/**
 * Base exception for chat-related errors
 *
 * ## Feature 096: Android Chat Frontend - Phase 9 (T098)
 * Comprehensive error messages for better debugging and user feedback.
 */
sealed class ChatException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Exception for network-related errors
 *
 * Thrown when network operations fail (API calls, Matrix sync, etc.)
 */
class NetworkException(
    message: String,
    cause: Throwable? = null
) : ChatException("Network error: $message", cause)

/**
 * Exception for authentication and authorization errors
 *
 * Thrown when authentication fails or user lacks permissions.
 */
class AuthException(
    message: String,
    cause: Throwable? = null
) : ChatException("Authentication error: $message", cause)

/**
 * Exception for database operations
 *
 * Thrown when local database operations fail.
 */
class DatabaseException(
    message: String,
    cause: Throwable? = null
) : ChatException("Database error: $message", cause)

/**
 * Exception for Matrix SDK errors
 *
 * Thrown when Matrix SDK operations fail.
 */
class MatrixSdkException(
    message: String,
    cause: Throwable? = null
) : ChatException("Matrix SDK error: $message", cause)

/**
 * Exception for validation errors
 *
 * Thrown when input validation fails.
 */
class ValidationException(
    message: String,
    cause: Throwable? = null
) : ChatException("Validation error: $message", cause)

/**
 * Exception for not found errors
 *
 * Thrown when requested resource does not exist.
 */
class NotFoundException(
    message: String,
    cause: Throwable? = null
) : ChatException("Not found: $message", cause)
