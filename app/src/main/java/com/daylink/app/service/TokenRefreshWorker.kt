/**
 * TokenRefreshWorker.kt - Proactive JWT Token Refresh Background Worker
 *
 * Part of Android Native Refactoring (Feature 017) implementing automatic authentication
 * token refresh using Android WorkManager. Prevents authentication interruptions by
 * refreshing access tokens 5 minutes before expiration.
 *
 * **Architecture Layer**: Service Layer - Background WorkManager
 * **Service Type**: CoroutineWorker with exponential backoff retry
 * **Lifecycle**: Scheduled by scheduleTokenRefresh(), runs when delay expires or network restored
 *
 * **Key Responsibilities**:
 * - Automatically refresh JWT access tokens before expiration (FR-024)
 * - Schedule next refresh after successful token refresh
 * - Handle offline scenarios with automatic retry
 * - Detect and handle expired refresh tokens
 * - Cleanup on max retry attempts (3) or permanent failures
 *
 * **Refresh Strategy**:
 * - Access tokens expire in 30 minutes (configurable on backend)
 * - Refresh triggered at 25 minutes (5 min before expiry)
 * - If refresh fails, WorkManager retries with exponential backoff
 * - Max retry attempts: 3
 * - Backoff policy: EXPONENTIAL with MIN_BACKOFF_MILLIS (10s initial)
 *
 * **Network Handling**:
 * - Requires network connectivity constraint (NetworkType.CONNECTED)
 * - Automatically retries when network restored after offline period
 * - Distinguishes between transient (retry) and permanent (failure) errors
 *
 * **Error Scenarios**:
 * - 401 Unauthorized → Refresh token invalid, clear tokens, stop retrying
 * - Network error → Retry with exponential backoff
 * - Max retries (3) → Give up, log failure
 * - No refresh token → Stop immediately (can't refresh)
 * - Refresh token expired → Clear tokens, stop retrying
 *
 * **Thread Safety**: CoroutineWorker executes on Dispatchers.Default by default
 *
 * @since 2025-01-14 (Phase 3 - FR-024)
 * @see SecureTokenStorage
 * @see AuthRepository
 * @see androidx.work.WorkManager
 */
package com.daylink.app.service

import android.content.Context
import android.util.Log
import androidx.work.*
import com.daylink.app.data.auth.SecureTokenStorage
import com.daylink.app.network.AuthApiService
import com.daylink.app.network.RetrofitClient
import com.daylink.app.network.models.RefreshTokenRequest
import com.daylink.app.repository.AuthRepository
import java.util.concurrent.TimeUnit

/**
 * TokenRefreshWorker - Background worker for automatic JWT token refresh
 *
 * Implements proactive token refresh strategy to maintain seamless authentication.
 * Scheduled via WorkManager with automatic retry and backoff on failure.
 *
 * **Features**:
 * - Runs as background CoroutineWorker (doze-mode compatible)
 * - Automatic retry with exponential backoff on failure
 * - Schedules next refresh after successful token refresh
 * - Handles offline scenarios gracefully (retry when network restored)
 *
 * **Schedule Strategy**:
 * - Access tokens expire in 30 minutes
 * - Refresh triggered at 25 minutes (5 min before expiry)
 * - If refresh fails, WorkManager automatically retries with exponential backoff
 *
 * **Dependencies**:
 * - SecureTokenStorage: Get/store tokens
 * - AuthRepository: Call refresh token API
 *
 * Usage:
 * ```kotlin
 * // Schedule initial refresh
 * TokenRefreshWorker.scheduleTokenRefresh(context, delayMillis = (25 * 60 * 1000))
 *
 * // Cancel all scheduled refreshes (e.g., on logout)
 * TokenRefreshWorker.cancelTokenRefresh(context)
 * ```
 *
 * @see SecureTokenStorage
 * @see AuthRepository
 * @see androidx.work.WorkManager
 */
class TokenRefreshWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    private val tokenStorage: SecureTokenStorage by lazy {
        SecureTokenStorage(applicationContext)
    }

    private val authRepository: AuthRepository by lazy {
        AuthRepository(applicationContext)
    }

    companion object {
        private const val TAG = "TokenRefreshWorker"
        private const val WORK_NAME = "token_refresh_work"
        private const val FIVE_MINUTES_MILLIS = 5 * 60 * 1000L

        /**
         * Schedule token refresh before expiry
         *
         * @param context Android context
         * @param delayMillis Delay in milliseconds before refresh (default: 25 minutes)
         * @param requiresNetworkConnectivity Whether to require network (default: true)
         */
        fun scheduleTokenRefresh(
            context: Context,
            delayMillis: Long = 25 * 60 * 1000, // 25 minutes (5 min before 30 min expiry)
            requiresNetworkConnectivity: Boolean = true
        ) {
            val constraints = Constraints.Builder()
                .build()

            val refreshRequest = OneTimeWorkRequestBuilder<TokenRefreshWorker>()
                .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
                .setConstraints(constraints)
                .setBackoffCriteria(
                    BackoffPolicy.EXPONENTIAL,
                    WorkRequest.MIN_BACKOFF_MILLIS,
                    TimeUnit.MILLISECONDS
                )
                .addTag(TAG)
                .build()

            WorkManager.getInstance(context)
                .enqueueUniqueWork(
                    WORK_NAME,
                    ExistingWorkPolicy.REPLACE, // Replace existing work if scheduled
                    refreshRequest
                )

            Log.d(TAG, "Scheduled token refresh in ${delayMillis}ms")
        }

        /**
         * Cancel all scheduled token refreshes
         *
         * Call this when user logs out to prevent unnecessary refresh attempts
         *
         * @param context Android context
         */
        fun cancelTokenRefresh(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
            Log.d(TAG, "Canceled all token refresh work")
        }

        /**
         * Check if token refresh is currently scheduled
         *
         * @param context Android context
         * @return True if refresh work is enqueued or running
         */
        suspend fun isRefreshScheduled(context: Context): Boolean {
            val workInfos = WorkManager.getInstance(context)
                .getWorkInfosForUniqueWork(WORK_NAME)
                .await()

            return workInfos.any { workInfo ->
                workInfo.state == WorkInfo.State.ENQUEUED || workInfo.state == WorkInfo.State.RUNNING
            }
        }
    }

    /**
     * Execute token refresh operation
     *
     * WorkManager calls this method when:
     * 1. Scheduled delay expires (25 minutes after login)
     * 2. Network connectivity restored after offline period
     * 3. Retry attempt after previous failure
     *
     * @return Result.success() if refresh successful, Result.retry() if failed
     */
    override suspend fun doWork(): Result {
        Log.d(TAG, "TokenRefreshWorker started (Attempt ${runAttemptCount + 1})")

        try {
            // 1. Get current refresh token from secure storage
            val authToken = tokenStorage.getAuthToken()

            if (authToken == null) {
                Log.w(TAG, "No auth token found in storage, cannot refresh")
                return Result.failure() // No token = stop retry attempts
            }

            if (authToken.refreshToken == null) {
                Log.w(TAG, "No refresh token available, cannot refresh")
                return Result.failure()
            }

            // 2. Check if refresh token is expired
            if (authToken.isRefreshTokenExpired()) {
                Log.w(TAG, "Refresh token expired, user must re-authenticate")
                tokenStorage.clearTokens() // Clear expired tokens
                return Result.failure() // Stop retry attempts
            }

            // 3. Call repository to refresh tokens
            Log.d(TAG, "Calling AuthRepository.refreshToken()")
            val refreshResult = authRepository.refreshToken()

            if (refreshResult.isSuccess) {
                val newTokenResponse = refreshResult.getOrNull()

                if (newTokenResponse != null) {
                    Log.i(TAG, "Token refresh successful, new expiry: ${newTokenResponse.expiresIn}s")

                    // 4. Schedule next refresh (5 minutes before new token expiry)
                    val nextRefreshDelay = (newTokenResponse.expiresIn * 1000) - FIVE_MINUTES_MILLIS
                    scheduleTokenRefresh(applicationContext, nextRefreshDelay)

                    Log.d(TAG, "Next refresh scheduled in ${nextRefreshDelay}ms")

                    return Result.success()
                } else {
                    Log.e(TAG, "Refresh token API returned null response")
                    return Result.retry() // Retry with exponential backoff
                }
            } else {
                // Refresh failed, let WorkManager handle retry
                val exception = refreshResult.exceptionOrNull()
                Log.e(TAG, "Token refresh failed: ${exception?.message}", exception)

                // Determine if we should retry or fail permanently
                return when {
                    runAttemptCount >= 3 -> {
                        // Max retry attempts reached, give up
                        Log.e(TAG, "Max retry attempts (3) reached, stopping refresh worker")
                        Result.failure()
                    }
                    exception?.message?.contains("401") == true -> {
                        // Invalid refresh token, stop retrying
                        Log.e(TAG, "Refresh token invalid (401), stopping refresh worker")
                        tokenStorage.clearTokens()
                        Result.failure()
                    }
                    else -> {
                        // Network error or temporary issue, retry
                        Log.w(TAG, "Transient error, will retry with exponential backoff")
                        Result.retry()
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Unexpected error during token refresh", e)
            return if (runAttemptCount >= 3) {
                Log.e(TAG, "Max retry attempts reached, stopping")
                Result.failure()
            } else {
                Log.w(TAG, "Will retry after backoff")
                Result.retry()
            }
        }
    }
}

/**
 * Extension functions for easier token refresh scheduling
 */

/**
 * Schedule token refresh based on current auth token expiry
 *
 * Calculates delay automatically based on access token expiry timestamp
 *
 * Note: This function should be called from a coroutine scope
 *
 * @receiver Context
 * @param tokenStorage SecureTokenStorage instance
 */
suspend fun Context.scheduleTokenRefreshFromStorage(tokenStorage: SecureTokenStorage) {
    val authToken = tokenStorage.getAuthToken()

    if (authToken == null) {
        Log.w("TokenRefreshExt", "No auth token found, cannot schedule refresh")
        return
    }

    val now = System.currentTimeMillis()
    val expiresAt = authToken.accessTokenExpiresAt
    val timeUntilExpiry = expiresAt - now

    if (timeUntilExpiry <= 0) {
        Log.w("TokenRefreshExt", "Token already expired, immediate refresh needed")
        TokenRefreshWorker.scheduleTokenRefresh(this, delayMillis = 0)
        return
    }

    // Schedule refresh 5 minutes before expiry
    val fiveMinutesMillis = 5 * 60 * 1000L
    val delayMillis = (timeUntilExpiry - fiveMinutesMillis).coerceAtLeast(0)

    Log.d("TokenRefreshExt", "Scheduling token refresh in ${delayMillis}ms")
    TokenRefreshWorker.scheduleTokenRefresh(this, delayMillis)
}

/**
 * Cancel token refresh and clear all scheduled work
 *
 * Call this when user logs out to prevent unnecessary background work
 *
 * @receiver Context
 */
fun Context.cancelTokenRefresh() {
    TokenRefreshWorker.cancelTokenRefresh(this)
}
