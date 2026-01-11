package com.daylink.app.auth

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import com.daylink.app.auth.oidc.OidcTokenStorage
import com.daylink.app.data.auth.SecureTokenStorage
import com.daylink.app.repository.AuthRepository
import com.daylink.app.util.LogoutHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * SessionExpiryHandler - Centralized session expiry handling
 *
 * Purpose: Detects and handles session expiry scenarios where both access token
 * AND refresh token are expired/invalid. Ensures consistent behavior across the app.
 *
 * Features:
 * - Clears all auth state (OIDC tokens, legacy tokens, user data)
 * - Broadcasts SESSION_EXPIRED event to notify UI components
 * - Logs expiry reason for debugging
 * - Thread-safe with coroutine support
 *
 * Usage:
 * ```kotlin
 * val handler = SessionExpiryHandler(context)
 *
 * // Handle session expiry
 * handler.handleSessionExpiry(SessionExpiryReason.RefreshTokenExpired)
 *
 * // Listen for expiry events (in Activity/ViewModel)
 * LocalBroadcastManager.getInstance(context).registerReceiver(
 *     object : BroadcastReceiver() {
 *         override fun onReceive(context: Context, intent: Intent) {
 *             if (intent.action == SessionExpiryHandler.ACTION_SESSION_EXPIRED) {
 *                 val reason = intent.getStringExtra(SessionExpiryHandler.EXTRA_REASON)
 *                 // Navigate to login screen
 *             }
 *         }
 *     },
 *     IntentFilter(SessionExpiryHandler.ACTION_SESSION_EXPIRED)
 * )
 * ```
 *
 * Integration Points:
 * - AuthInterceptor: Calls handleSessionExpiry() after MAX_REFRESH_ATTEMPTS
 * - OidcTokenRefreshManager: Calls handleSessionExpiry() when refresh token expired
 * - MainActivity: Listens for SESSION_EXPIRED broadcast and navigates to login
 *
 * @param context Application context (not Activity context to avoid memory leaks)
 */
class SessionExpiryHandler(context: Context) {
    companion object {
        private const val TAG = "SessionExpiryHandler"

        // Broadcast action for session expiry events
        const val ACTION_SESSION_EXPIRED = "com.daylink.app.SESSION_EXPIRED"
        const val EXTRA_REASON = "reason"
        const val EXTRA_MESSAGE = "message"
    }

    private val applicationContext = context.applicationContext
    private val oidcTokenStorage = OidcTokenStorage(applicationContext)
    private val legacyTokenStorage = SecureTokenStorage(applicationContext)
    private val authRepository = AuthRepository(applicationContext)

    /**
     * Handle session expiry
     *
     * Clears all auth state and broadcasts SESSION_EXPIRED event to UI.
     * Should be called when:
     * - Refresh token is expired/invalid (OIDC or legacy)
     * - Max refresh attempts exceeded (AuthInterceptor)
     * - Backend returns 401 after token refresh
     * - User explicitly logs out
     *
     * Flow:
     * 1. Log expiry reason
     * 2. Perform comprehensive logout cleanup via LogoutHelper (preserving server config)
     *    - This preserves the server URL so user can re-login to the same server
     *    - Clears tokens, database, preferences, but NOT server configuration
     * 3. Broadcast SESSION_EXPIRED event to MainActivity/ViewModels
     * 4. MainActivity receives broadcast and navigates to login screen
     *
     * @param reason Reason for session expiry (for logging and UI display)
     */
    suspend fun handleSessionExpiry(reason: SessionExpiryReason) {
        withContext(Dispatchers.IO) {
            Log.w(TAG, "Session expired: ${reason.name} - ${reason.message}")

            try {
                // Use LogoutHelper for comprehensive cleanup, but PRESERVE server config
                // This is critical: when session expires, user wants to re-login to the SAME server
                // Not clearing server config means they don't have to re-enter the server URL
                Log.d(TAG, "Performing comprehensive logout cleanup (preserving server config)")
                val cleanupSuccess = LogoutHelper.performCompleteLogout(
                    context = applicationContext,
                    workspaceManager = null,
                    webSocketManager = null,
                    preserveServerConfig = true  // CRITICAL: Preserve server URL for session expiry
                )

                if (cleanupSuccess) {
                    Log.d(TAG, "Comprehensive logout cleanup completed successfully")
                } else {
                    Log.w(TAG, "Comprehensive logout cleanup completed with some errors")
                }

                // Broadcast SESSION_EXPIRED event to UI
                val intent = Intent(ACTION_SESSION_EXPIRED).apply {
                    putExtra(EXTRA_REASON, reason.name)
                    putExtra(EXTRA_MESSAGE, reason.message)
                }
                LocalBroadcastManager.getInstance(applicationContext).sendBroadcast(intent)

                Log.i(TAG, "Session expiry handled successfully, broadcast sent to UI")
            } catch (e: Exception) {
                Log.e(TAG, "Error handling session expiry", e)
                // Still broadcast expiry event even if cleanup fails
                val intent = Intent(ACTION_SESSION_EXPIRED).apply {
                    putExtra(EXTRA_REASON, reason.name)
                    putExtra(EXTRA_MESSAGE, reason.message)
                }
                LocalBroadcastManager.getInstance(applicationContext).sendBroadcast(intent)
            }
        }
    }

    /**
     * T048: Handle session expiry from non-coroutine contexts (Phase 9 - User Story 7)
     *
     * Launches session expiry handling in a coroutine scope instead of blocking.
     * Uses GlobalScope with Dispatchers.IO to avoid blocking the caller thread.
     *
     * This is safe because:
     * - Session expiry is a fire-and-forget operation (we don't need to wait for completion)
     * - Broadcast to UI happens asynchronously
     * - Token clearing is idempotent (safe to call multiple times)
     * - No risk of ANR since we're not blocking
     *
     * @param reason Reason for session expiry
     */
    fun handleSessionExpiryAsync(reason: SessionExpiryReason) {
        Log.d(TAG, "Launching async session expiry handling for reason: ${reason.name}")

        // Launch in GlobalScope with IO dispatcher (won't block caller thread)
        // This is appropriate for session expiry because it's a fire-and-forget operation
        GlobalScope.launch(Dispatchers.IO) {
            try {
                handleSessionExpiry(reason)
            } catch (e: Exception) {
                Log.e(TAG, "Error in async session expiry handling", e)
                // Still try to broadcast expiry event
                val intent = Intent(ACTION_SESSION_EXPIRED).apply {
                    putExtra(EXTRA_REASON, reason.name)
                    putExtra(EXTRA_MESSAGE, reason.message)
                }
                LocalBroadcastManager.getInstance(applicationContext).sendBroadcast(intent)
            }
        }
    }
}

/**
 * Session expiry reasons
 *
 * Categorizes different scenarios that trigger session expiry.
 * Each reason has a user-friendly message for display.
 */
enum class SessionExpiryReason(val message: String) {
    /**
     * OIDC refresh token expired
     * User needs to re-authenticate via OIDC flow
     */
    OidcRefreshTokenExpired("Your session has expired. Please log in again."),

    /**
     * Legacy (WebView) refresh token expired
     * User needs to re-authenticate via WebView
     */
    LegacyRefreshTokenExpired("Your session has expired. Please log in again."),

    /**
     * Maximum token refresh attempts exceeded
     * Network error or server issue prevented refresh
     */
    MaxRefreshAttemptsExceeded("Unable to refresh your session. Please log in again."),

    /**
     * Backend returned 401 Unauthorized after token refresh
     * Token may have been revoked server-side
     */
    UnauthorizedAfterRefresh("Your session is no longer valid. Please log in again."),

    /**
     * User explicitly logged out
     * No error, just normal logout flow
     */
    UserLogout("You have been logged out successfully."),

    /**
     * OIDC configuration missing
     * User needs to authenticate to create OIDC state
     */
    OidcConfigMissing("Authentication required. Please log in."),

    /**
     * Network error during token refresh (after retries)
     * User should check internet connection
     */
    NetworkError("Network error prevented session refresh. Please check your connection and try again."),

    /**
     * Unknown/generic error
     * Fallback for unexpected scenarios
     */
    Unknown("An error occurred with your session. Please log in again.")
}
