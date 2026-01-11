/**
 * TokenExpirationMonitor.kt - Active Token Expiration Monitoring Service
 *
 * Part of Android Native Refactoring (Feature 017) implementing real-time token expiration
 * detection during active app usage. Monitors JWT token validity every 60 seconds and emits
 * events when token expires to trigger re-authentication flow.
 *
 * **Architecture Layer**: Service Layer - Active Monitoring Component
 * **Service Type**: Non-blocking coroutine-based monitor with Flow emissions
 * **Lifecycle**: Tied to caller's CoroutineScope (typically activity/fragment lifecycle)
 *
 * **Key Responsibilities**:
 * - Monitor JWT token expiration during active app usage (T025)
 * - Check token validity every 60 seconds (MONITORING_INTERVAL_MS)
 * - Emit TokenExpirationEvent when token expires or removed
 * - Stop monitoring automatically after expiration event
 * - Provide lifecycle management (start/stop) for foreground monitoring
 *
 * **Monitoring Strategy**:
 * - Active monitoring: Only runs while app in foreground
 * - Polling interval: 60 seconds (MONITORING_INTERVAL_MS)
 * - Stops after first expiration/no-token event (single-shot behavior)
 * - Does NOT replace TokenRefreshWorker (complementary)
 *
 * **Event Emissions**:
 * - TokenExpirationEvent.Expired - Refresh token (session) expired during active use
 * - TokenExpirationEvent.NoToken - Token removed from storage
 *
 * **Usage Pattern**:
 * This monitor is for ACTIVE foreground detection. For background proactive refresh,
 * use TokenRefreshWorker instead. Both services work together:
 * - TokenRefreshWorker: Proactively refreshes before expiry (background)
 * - TokenExpirationMonitor: Detects expiration during active use (foreground)
 *
 * **Thread Safety**:
 * - Uses Dispatchers.IO for coroutine execution
 * - SharedFlow for thread-safe event emission
 * - Concurrent collection safe via Flow API
 *
 * @since 2025-01-14 (Phase 3 - T025)
 * @see TokenRefreshWorker
 * @see SecureTokenStorage
 * @see TokenExpirationEvent
 */
package com.daylink.app.service

import android.util.Log
import com.daylink.app.data.auth.SecureTokenStorage
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * TokenExpirationMonitor - Monitors JWT token expiration during active app usage
 *
 * Provides Flow-based event emission when token expires while user actively using the app.
 * Designed for foreground monitoring (activity/fragment lifecycle).
 *
 * **Lifecycle**:
 * 1. Create monitor with SecureTokenStorage dependency
 * 2. startMonitoring(scope) - Begin 60s polling loop
 * 3. Collect expirationEvents Flow in UI layer
 * 4. stopMonitoring() - Cancel monitoring when UI destroyed
 * 5. Auto-stop after first expiration event
 *
 * **Usage Example**:
 * ```kotlin
 * class MainActivity : ComponentActivity() {
 *     private val tokenStorage by lazy { SecureTokenStorage(this) }
 *     private val expirationMonitor by lazy { TokenExpirationMonitor(tokenStorage) }
 *
 *     override fun onResume() {
 *         super.onResume()
 *         expirationMonitor.startMonitoring(lifecycleScope)
 *
 *         lifecycleScope.launch {
 *             expirationMonitor.expirationEvents.collect { event ->
 *                 when (event) {
 *                     is TokenExpirationEvent.Expired -> navigateToAuth()
 *                     is TokenExpirationEvent.NoToken -> navigateToAuth()
 *                 }
 *             }
 *         }
 *     }
 *
 *     override fun onPause() {
 *         super.onPause()
 *         expirationMonitor.stopMonitoring()
 *     }
 * }
 * ```
 *
 * **Configuration**:
 * - Monitoring interval: 60 seconds (MONITORING_INTERVAL_MS)
 * - Stops automatically after first event emission
 * - Requires CoroutineScope from caller for lifecycle management
 *
 * @param tokenStorage SecureTokenStorage instance for token access
 */
class TokenExpirationMonitor(
    private val tokenStorage: SecureTokenStorage
) {
    private var monitoringJob: Job? = null
    private val _expirationEvents = MutableSharedFlow<TokenExpirationEvent>()
    val expirationEvents: SharedFlow<TokenExpirationEvent> = _expirationEvents.asSharedFlow()

    /**
     * Start monitoring token expiration
     * Only runs while app is in foreground
     *
     * @param scope CoroutineScope tied to activity/fragment lifecycle
     */
    fun startMonitoring(scope: CoroutineScope) {
        if (monitoringJob?.isActive == true) {
            Log.d(TAG, "Token expiration monitoring already active")
            return
        }

        Log.i(TAG, "Starting token expiration monitoring (60s interval)")

        monitoringJob = scope.launch(Dispatchers.IO) {
            while (isActive) {
                try {
                    val token = tokenStorage.getToken()

                    if (token == null) {
                        Log.w(TAG, "No token found during monitoring - token removed")
                        _expirationEvents.emit(TokenExpirationEvent.NoToken)
                        break // Stop monitoring if no token
                    }

                    if (token.isRefreshTokenExpired()) {
                        Log.i(TAG, "Token expired during active use - emitting expiration event")
                        _expirationEvents.emit(TokenExpirationEvent.Expired)
                        break // Stop monitoring after expiration
                    }

                    // Check again in 60 seconds
                    delay(MONITORING_INTERVAL_MS)

                } catch (e: Exception) {
                    Log.e(TAG, "Error during token expiration monitoring", e)
                    // Continue monitoring despite errors
                    delay(MONITORING_INTERVAL_MS)
                }
            }
        }
    }

    /**
     * Stop monitoring token expiration
     * Called when app goes to background or activity is destroyed
     */
    fun stopMonitoring() {
        Log.i(TAG, "Stopping token expiration monitoring")
        monitoringJob?.cancel()
        monitoringJob = null
    }

    /**
     * Check if monitoring is currently active
     */
    fun isMonitoring(): Boolean = monitoringJob?.isActive == true

    companion object {
        private const val TAG = "TokenExpirationMonitor"
        private const val MONITORING_INTERVAL_MS = 60_000L // 60 seconds
    }
}

/**
 * Events emitted by TokenExpirationMonitor
 */
sealed class TokenExpirationEvent {
    object Expired : TokenExpirationEvent()
    object NoToken : TokenExpirationEvent()
}
