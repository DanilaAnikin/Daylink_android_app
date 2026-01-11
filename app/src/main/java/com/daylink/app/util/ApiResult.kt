package com.daylink.app.util

import retrofit2.Response
import java.io.IOException

/**
 * ApiResult sealed class - Wraps API responses with success/error handling
 *
 * Usage:
 * - Success: API call succeeded, data available
 * - Error: API call failed with HTTP error code or permission denied
 * - NetworkError: Network connectivity issue (IOException)
 */
sealed class ApiResult<out T> {
    data class Success<T>(val data: T) : ApiResult<T>()
    data class Error(
        val code: Int,
        val message: String? = null,
        val exception: Exception? = null
    ) : ApiResult<Nothing>()
    object NetworkError : ApiResult<Nothing>()
}

/**
 * safeApiCall - Helper function to wrap Retrofit API calls with error handling
 *
 * **T047: 503/504 errors are treated as NetworkError for offline behavior**.
 * This triggers outbox queuing and "Working offline" indicator.
 *
 * Usage:
 * ```kotlin
 * val result = safeApiCall {
 *     projectsApi.getProjects(workspaceId)
 * }
 * when (result) {
 *     is ApiResult.Success -> // handle success
 *     is ApiResult.Error -> // handle API error (4xx errors)
 *     is ApiResult.NetworkError -> // handle network error (no connection, 503/504)
 * }
 * ```
 *
 * @param apiCall Suspend function that calls Retrofit API and returns Response<T>
 * @return ApiResult wrapping success data or error details
 */
suspend fun <T> safeApiCall(apiCall: suspend () -> Response<T>): ApiResult<T> {
    return try {
        val response = apiCall()
        if (response.isSuccessful && response.body() != null) {
            ApiResult.Success(response.body()!!)
        } else {
            // T047: Treat 503/504 as NetworkError (temporary server unavailability)
            val errorCode = response.code()
            if (errorCode == 503 || errorCode == 504) {
                // Service Unavailable (503) or Gateway Timeout (504)
                // Treat as offline - queue to outbox with exponential backoff
                ApiResult.NetworkError
            } else {
                val errorMessage = response.errorBody()?.string() ?: "Unknown error"
                ApiResult.Error(errorCode, errorMessage)
            }
        }
    } catch (e: IOException) {
        // Network connectivity issue (no internet, timeout, etc.)
        ApiResult.NetworkError
    } catch (e: Exception) {
        // Other unexpected errors (parsing, etc.)
        ApiResult.Error(-1, e.message ?: "Unknown error")
    }
}

/**
 * Extension function to check if ApiResult is successful
 */
fun <T> ApiResult<T>.isSuccess(): Boolean = this is ApiResult.Success

/**
 * Extension function to get data from ApiResult (null if not successful)
 */
fun <T> ApiResult<T>.dataOrNull(): T? = when (this) {
    is ApiResult.Success -> data
    else -> null
}

/**
 * Extension function to get error message from ApiResult
 */
fun <T> ApiResult<T>.errorMessage(): String? = when (this) {
    is ApiResult.Error -> message ?: exception?.message ?: "Unknown error"
    is ApiResult.NetworkError -> "No internet connection"
    else -> null
}
