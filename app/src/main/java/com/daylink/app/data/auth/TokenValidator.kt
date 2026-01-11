package com.daylink.app.data.auth

import android.util.Log
import com.daylink.app.network.RetrofitClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import retrofit2.Response
import retrofit2.http.Header
import retrofit2.http.POST

/**
 * Token validation service with local + remote validation and caching (T021)
 *
 * Performance target: <3 seconds total validation time
 * Caching: 5-minute cache for validation results
 */
class TokenValidator(
    private val context: android.content.Context,
    private val storage: SecureTokenStorage,
    private val apiService: TokenValidationApi = RetrofitClient.createTokenValidationApi(context)
) {

    // Cache for validation results (token hash -> validation result + timestamp)
    private val validationCache = mutableMapOf<String, ValidationCacheEntry>()

    /**
     * Validate token with local + remote validation and caching
     * @return ValidationResult with status and details
     */
    suspend fun validateToken(): ValidationResult = withContext(Dispatchers.IO) {
        try {
            // Get stored token
            val token = storage.getToken()
            if (token == null) {
                Log.d(TAG, "No token found in storage")
                return@withContext ValidationResult.NoToken
            }

            // Check local expiration first (fast path)
            if (token.isAccessTokenExpired()) {
                Log.i(TAG, "Token expired locally")
                storage.clearToken() // Clear expired token
                return@withContext ValidationResult.Expired
            }

            // Check cache (5-minute TTL)
            val cached = getCachedValidation(token.accessToken)
            if (cached != null) {
                Log.d(TAG, "Using cached validation result")
                return@withContext cached
            }

            // Remote validation with timeout
            val remoteResult = withTimeout(VALIDATION_TIMEOUT_MS) {
                validateTokenRemotely(token.accessToken)
            }

            // Cache the result
            cacheValidation(token.accessToken, remoteResult)

            remoteResult

        } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
            Log.e(TAG, "Token validation timeout (>3s)")
            ValidationResult.NetworkError("Validation timeout")
        } catch (e: Exception) {
            Log.e(TAG, "Token validation error", e)
            ValidationResult.NetworkError(e.message ?: "Unknown error")
        }
    }

    /**
     * Validate token via backend API
     */
    private suspend fun validateTokenRemotely(token: String): ValidationResult {
        return try {
            val response = apiService.validateToken("Bearer $token")

            when {
                response.isSuccessful && response.body() != null -> {
                    val body = response.body()!!
                    if (body.valid) {
                        Log.i(TAG, "Token validated successfully, userId: ${body.userId}")
                        ValidationResult.Valid(
                            userId = body.userId ?: "",
                            expiresAt = body.expiresAt ?: 0L
                        )
                    } else {
                        Log.w(TAG, "Token validation failed: ${body.errorCode}")
                        when (body.errorCode) {
                            "EXPIRED" -> ValidationResult.Expired
                            "REVOKED" -> ValidationResult.Revoked
                            else -> ValidationResult.Invalid
                        }
                    }
                }
                response.code() == 401 -> {
                    Log.w(TAG, "Token validation returned 401")
                    ValidationResult.Invalid
                }
                else -> {
                    Log.e(TAG, "Token validation failed: ${response.code()}")
                    ValidationResult.NetworkError("HTTP ${response.code()}")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Remote validation error", e)
            ValidationResult.NetworkError(e.message ?: "Network error")
        }
    }

    /**
     * Get cached validation result if fresh
     */
    private fun getCachedValidation(token: String): ValidationResult? {
        val hash = token.hashCode().toString()
        val cached = validationCache[hash] ?: return null

        val age = System.currentTimeMillis() - cached.timestamp
        return if (age < CACHE_TTL_MS) {
            cached.result
        } else {
            validationCache.remove(hash)
            null
        }
    }

    /**
     * Cache validation result
     */
    private fun cacheValidation(token: String, result: ValidationResult) {
        val hash = token.hashCode().toString()
        validationCache[hash] = ValidationCacheEntry(
            result = result,
            timestamp = System.currentTimeMillis()
        )
    }

    /**
     * Clear validation cache
     */
    fun clearCache() {
        validationCache.clear()
    }

    companion object {
        private const val TAG = "TokenValidator"
        private const val VALIDATION_TIMEOUT_MS = 3000L  // 3 seconds
        private const val CACHE_TTL_MS = 30 * 1000L  // 30 seconds - reduced from 5 minutes to fix notification processing delay
    }
}

/**
 * Validation result sealed class
 */
sealed class ValidationResult {
    data class Valid(val userId: String, val expiresAt: Long) : ValidationResult()
    object Expired : ValidationResult()
    object Invalid : ValidationResult()
    object Revoked : ValidationResult()
    object NoToken : ValidationResult()
    data class NetworkError(val message: String) : ValidationResult()
}

/**
 * Cache entry for validation results
 */
private data class ValidationCacheEntry(
    val result: ValidationResult,
    val timestamp: Long
)

/**
 * Token validation API interface (Retrofit)
 */
interface TokenValidationApi {
    @POST("/auth/validate-token")
    suspend fun validateToken(
        @Header("Authorization") authorization: String
    ): Response<TokenValidationResponse>
}

/**
 * Token validation response models
 */
data class TokenValidationResponse(
    val valid: Boolean,
    val userId: String? = null,
    val expiresAt: Long? = null,
    val errorCode: String? = null
)
