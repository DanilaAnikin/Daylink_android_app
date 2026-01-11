package com.daylink.app.util

import android.content.Context
import android.content.Intent
import android.util.Log
import com.daylink.app.DaylinkApplication
import com.daylink.app.data.AppDatabase
import com.daylink.app.data.config.ServerConfigDataSource
import com.daylink.app.data.config.WorkspaceManager
import com.daylink.app.data.config.WorkspacePreferences
import com.daylink.app.network.RetrofitClient
import com.daylink.app.network.WebSocketManager
import com.daylink.app.settings.AppSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * LogoutHelper - Comprehensive logout cleanup utility
 *
 * Purpose: Ensures complete application state cleanup when user logs out and
 * potentially re-logs with a different server. This prevents stale data from
 * the previous server from appearing after login to a new server.
 *
 * **Problem Solved**:
 * When a user logs out and logs in with a different server (e.g., switching from
 * dev2.daylink.ai to staging.daylink.ai), the app was showing stale data because:
 * 1. Hilt singleton API services retained old server URLs
 * 2. RetrofitClient cached instances pointed to old server
 * 3. WorkspaceManager singleton held stale workspace/space IDs in memory
 * 4. OIDC config cache retained old server endpoints
 * 5. Room database retained cached data from old server
 * 6. NotificationListenerService cached workspace ID in separate SharedPreferences
 * 7. Other services cached server-specific data in separate SharedPreferences files
 *
 * **Solution**:
 * This helper performs comprehensive cleanup of ALL state layers:
 * - Server configuration (API URLs, auth URLs)
 * - RetrofitClient cached instances
 * - Room database (all cached data)
 * - App settings (SharedPreferences)
 * - WorkspaceManager singleton state (in-memory + persistent)
 * - OIDC tokens and config cache
 * - ALL SharedPreferences files (notification_listener_prefs, notification_sync_prefs,
 *   auth_metrics_prefs, oidc_perf_metrics, notification_settings, oidc_auth_prefs)
 *
 * **Usage**:
 * Called from SettingsScreen logout flow after OIDC token revocation.
 *
 * Feature: Fix re-login with different server issue
 * Reference: apps/android/RELOGIN_ANALYSIS.md
 */
object LogoutHelper {
    private const val TAG = "LogoutHelper"

    /**
     * Perform comprehensive logout cleanup.
     *
     * Clears ALL application state to ensure a fresh start when user logs in again,
     * even if they log in with a different server URL.
     *
     * **Cleanup Order** (CRITICAL - prevents race condition):
     * 1. Clear OIDC tokens and config cache (FIRST - prevents background syncs!)
     * 2. Clear server configuration (stops new API calls from using old URLs) - SKIPPED if preserveServerConfig=true
     * 3. Invalidate RetrofitClient caches (forces recreation of API services)
     * 4. Clear Room database (removes all cached data from old server)
     * 5. Clear app settings (removes user preferences and cached IDs)
     *    5a. Reset setup wizard state
     *    5b. Clear NotificationListenerService prefs (cached workspace ID)
     *    5c. Clear NotificationSyncWorker prefs
     *    5d. Clear AuthMetrics prefs
     *    5e. Clear OIDC performance metrics
     *    5f. Clear notification settings
     *    5g. Clear OIDC auth prefs
     * 6. Clear WorkspaceManager singleton state (clears in-memory workspace/space)
     * 7. Clear WebSocketManager state (clears cached URLs and tokens)
     *
     * @param context Application context (required for storage access)
     * @param workspaceManager Optional WorkspaceManager instance for clearing singleton state
     * @param webSocketManager Optional WebSocketManager instance for clearing cached state
     * @param preserveServerConfig If true, preserves the server URL configuration (useful for session expiry
     *                             where user wants to re-login to the same server). Defaults to false for
     *                             backward compatibility with explicit user logout which may want to switch servers.
     * @return true if all cleanup succeeded, false if any step failed
     */
    suspend fun performCompleteLogout(
        context: Context,
        workspaceManager: WorkspaceManager? = null,
        webSocketManager: WebSocketManager? = null,
        preserveServerConfig: Boolean = false
    ): Boolean {
        Log.d("DAYLINK_DEBUG", "LogoutHelper.performCompleteLogout() CALLED (preserveServerConfig=$preserveServerConfig)")
        Log.d(TAG, "=== Starting comprehensive logout cleanup (preserveServerConfig=$preserveServerConfig) ===")
        var allSucceeded = true

        try {
            // CRITICAL FIX: Clear OIDC tokens FIRST to prevent background syncs from re-populating database
            // This was the root cause of workspace data appearing after logout+re-login
            // OLD ORDER: Database cleared in STEP 3, tokens cleared in STEP 7 (race condition!)
            // NEW ORDER: Tokens cleared in STEP 1, database cleared in STEP 4 (safe!)

            // 1. Clear OIDC tokens and config cache (MOVED FROM OLD STEP 7)
            // This prevents any background workspace sync from using old auth tokens
            try {
                Log.d("DAYLINK_DEBUG", "LogoutHelper STEP 1: Clearing OIDC tokens and config (CRITICAL - MOVED TO STEP 1)")
                val oidcTokenStorage = com.daylink.app.auth.oidc.OidcTokenStorage(context)
                oidcTokenStorage.clearTokens()
                oidcTokenStorage.clearOidcConfig()
                Log.d(TAG, "✓ Cleared OIDC tokens and config cache")
                Log.d("DAYLINK_DEBUG", "LogoutHelper STEP 1 COMPLETE")
            } catch (e: Exception) {
                Log.e(TAG, "✗ Failed to clear OIDC tokens/config", e)
                Log.e("DAYLINK_DEBUG", "LogoutHelper STEP 1 FAILED", e)
                allSucceeded = false
            }

            // 2. Clear server configuration (API URLs, auth URLs, etc.)
            // SKIPPED if preserveServerConfig=true (e.g., session expiry where user re-logins to same server)
            if (preserveServerConfig) {
                Log.d("DAYLINK_DEBUG", "LogoutHelper STEP 2: SKIPPING server configuration clear (preserveServerConfig=true)")
                Log.d(TAG, "⊘ Skipped clearing server configuration (preserveServerConfig=true)")
            } else {
                try {
                    Log.d("DAYLINK_DEBUG", "LogoutHelper STEP 2: Clearing server configuration")
                    val serverConfigDataSource = ServerConfigDataSource(context)
                    serverConfigDataSource.clearConfiguration()
                    Log.d(TAG, "✓ Cleared server configuration")
                    Log.d("DAYLINK_DEBUG", "LogoutHelper STEP 2 COMPLETE")
                } catch (e: Exception) {
                    Log.e(TAG, "✗ Failed to clear server configuration", e)
                    Log.e("DAYLINK_DEBUG", "LogoutHelper STEP 2 FAILED", e)
                    allSucceeded = false
                }
            }

            // 3. Invalidate all RetrofitClient cached instances
            // This forces recreation of API services with new URLs on next use
            try {
                Log.d("DAYLINK_DEBUG", "LogoutHelper STEP 3: Invalidating RetrofitClient caches")
                RetrofitClient.invalidateAllCaches()
                Log.d(TAG, "✓ Invalidated RetrofitClient caches")
                Log.d("DAYLINK_DEBUG", "LogoutHelper STEP 3 COMPLETE")
            } catch (e: Exception) {
                Log.e(TAG, "✗ Failed to invalidate RetrofitClient caches", e)
                Log.e("DAYLINK_DEBUG", "LogoutHelper STEP 3 FAILED", e)
                allSucceeded = false
            }

            // 4. Clear Room database (all cached data from old server)
            // CRITICAL: This is now AFTER clearing OIDC tokens to prevent race condition
            try {
                Log.d("DAYLINK_DEBUG", "LogoutHelper STEP 4: Clearing Room database")
                withContext(Dispatchers.IO) {
                    try {
                        val db = AppDatabase.get(context)

                        // CRITICAL FIX: Log workspace count BEFORE clearing to verify clear is working
                        try {
                            val workspaceCountBefore = db.workspaceDao().count()
                            Log.d(TAG, "Room database BEFORE clear: $workspaceCountBefore workspaces")
                            Log.d("DAYLINK_DEBUG", "LogoutHelper STEP 4: workspaceCountBefore=$workspaceCountBefore")
                        } catch (e: Exception) {
                            Log.w(TAG, "Could not count workspaces before clear", e)
                            Log.w("DAYLINK_DEBUG", "LogoutHelper STEP 4: Could not count workspaces before clear: ${e.message}", e)
                        }

                        // CRITICAL FIX: Delete workspace and space data FIRST (most critical for re-login bug)
                        // This ensures these tables are cleared even if clearAllTables() fails
                        try {
                            db.workspaceDao().deleteAll()
                            Log.d(TAG, "Explicitly deleted all workspaces")
                            Log.d("DAYLINK_DEBUG", "LogoutHelper STEP 4: Deleted all workspaces via deleteAll()")
                        } catch (e: Exception) {
                            Log.e(TAG, "Failed to delete workspaces explicitly", e)
                            Log.e("DAYLINK_DEBUG", "LogoutHelper STEP 4: Failed to delete workspaces: ${e.message}", e)
                        }

                        try {
                            db.spaceDao().deleteAll()
                            Log.d(TAG, "Explicitly deleted all spaces")
                            Log.d("DAYLINK_DEBUG", "LogoutHelper STEP 4: Deleted all spaces via deleteAll()")
                        } catch (e: Exception) {
                            Log.e(TAG, "Failed to delete spaces explicitly", e)
                            Log.e("DAYLINK_DEBUG", "LogoutHelper STEP 4: Failed to delete spaces: ${e.message}", e)
                        }

                        // Then try clearAllTables for everything else
                        db.clearAllTables()
                        Log.d(TAG, "Called clearAllTables()")
                        Log.d("DAYLINK_DEBUG", "LogoutHelper STEP 4: clearAllTables() called")

                        // CRITICAL FIX: Log workspace count AFTER clearing to verify clear worked
                        try {
                            val workspaceCountAfter = db.workspaceDao().count()
                            Log.d(TAG, "Room database AFTER clear: $workspaceCountAfter workspaces")
                            Log.d("DAYLINK_DEBUG", "LogoutHelper STEP 4: workspaceCountAfter=$workspaceCountAfter")

                            if (workspaceCountAfter > 0) {
                                Log.e(TAG, "⚠️ CRITICAL: clearAllTables() failed - $workspaceCountAfter workspaces still in database")
                                Log.e("DAYLINK_DEBUG", "LogoutHelper STEP 4: clearAllTables() FAILED - workspaces still present")
                                allSucceeded = false
                            } else {
                                Log.d(TAG, "✓ Room database successfully cleared (0 workspaces)")
                            }
                        } catch (e: Exception) {
                            Log.w(TAG, "Could not count workspaces after clear", e)
                            Log.w("DAYLINK_DEBUG", "LogoutHelper STEP 4: Could not count workspaces after clear: ${e.message}", e)
                        }

                        Log.d(TAG, "✓ Cleared Room database")
                        Log.d("DAYLINK_DEBUG", "LogoutHelper STEP 4 COMPLETE")
                    } catch (e: Exception) {
                        Log.e(TAG, "✗ Failed to clear Room database (inner exception)", e)
                        Log.e("DAYLINK_DEBUG", "LogoutHelper STEP 4 FAILED (inner): ${e.message}", e)
                        throw e  // Re-throw to outer catch block
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "✗ Failed to clear Room database (outer exception)", e)
                Log.e("DAYLINK_DEBUG", "LogoutHelper STEP 4 FAILED (outer): ${e.message}", e)
                allSucceeded = false
            }

            // 5. Clear all app settings (SharedPreferences)
            try {
                Log.d("DAYLINK_DEBUG", "LogoutHelper STEP 5: Clearing app settings")
                AppSettings.clearAllData(context)
                Log.d(TAG, "✓ Cleared app settings")
                Log.d("DAYLINK_DEBUG", "LogoutHelper STEP 5 COMPLETE")
            } catch (e: Exception) {
                Log.e(TAG, "✗ Failed to clear app settings", e)
                Log.e("DAYLINK_DEBUG", "LogoutHelper STEP 5 FAILED", e)
                allSucceeded = false
            }

            // 4a. Reset setup wizard state (user should see wizard on next login)
            try {
                Log.d("DAYLINK_DEBUG", "LogoutHelper STEP 5a: Resetting setup wizard state")
                AppSettings.setSetupWizardCompleted(context, false)
                Log.d(TAG, "✓ Reset setup wizard state")
                Log.d("DAYLINK_DEBUG", "LogoutHelper STEP 4a COMPLETE")
            } catch (e: Exception) {
                Log.e(TAG, "✗ Failed to reset setup wizard state", e)
                Log.e("DAYLINK_DEBUG", "LogoutHelper STEP 4a FAILED", e)
                allSucceeded = false
            }

            // 4b. Clear NotificationListenerService cached workspace ID (CRITICAL FIX)
            // This prefs file caches workspace ID separately from AppSettings
            // Bug: NotificationListenerService retained old workspace ID after logout,
            // causing 403 errors when user logged into a different server
            try {
                Log.d("DAYLINK_DEBUG", "LogoutHelper STEP 5b: Clearing NotificationListenerService prefs")
                val notifListenerPrefs = context.getSharedPreferences("notification_listener_prefs", Context.MODE_PRIVATE)
                notifListenerPrefs.edit().clear().commit() // Use commit() for synchronous clear
                Log.d(TAG, "✓ Cleared NotificationListenerService prefs (workspace cache)")
                Log.d("DAYLINK_DEBUG", "LogoutHelper STEP 4b COMPLETE")
            } catch (e: Exception) {
                Log.e(TAG, "✗ Failed to clear NotificationListenerService prefs", e)
                Log.e("DAYLINK_DEBUG", "LogoutHelper STEP 4b FAILED", e)
                allSucceeded = false
            }

            // 4c. Clear NotificationSyncWorker cached data
            try {
                Log.d("DAYLINK_DEBUG", "LogoutHelper STEP 5c: Clearing NotificationSyncWorker prefs")
                val notifSyncPrefs = context.getSharedPreferences("notification_sync_prefs", Context.MODE_PRIVATE)
                notifSyncPrefs.edit().clear().commit()
                Log.d(TAG, "✓ Cleared NotificationSyncWorker prefs")
                Log.d("DAYLINK_DEBUG", "LogoutHelper STEP 4c COMPLETE")
            } catch (e: Exception) {
                Log.e(TAG, "✗ Failed to clear NotificationSyncWorker prefs", e)
                Log.e("DAYLINK_DEBUG", "LogoutHelper STEP 4c FAILED", e)
                allSucceeded = false
            }

            // 4d. Clear AuthMetrics cached data
            try {
                Log.d("DAYLINK_DEBUG", "LogoutHelper STEP 5d: Clearing AuthMetrics prefs")
                val authMetricsPrefs = context.getSharedPreferences("auth_metrics_prefs", Context.MODE_PRIVATE)
                authMetricsPrefs.edit().clear().commit()
                Log.d(TAG, "✓ Cleared AuthMetrics prefs")
                Log.d("DAYLINK_DEBUG", "LogoutHelper STEP 4d COMPLETE")
            } catch (e: Exception) {
                Log.e(TAG, "✗ Failed to clear AuthMetrics prefs", e)
                Log.e("DAYLINK_DEBUG", "LogoutHelper STEP 4d FAILED", e)
                allSucceeded = false
            }

            // 4e. Clear OIDC performance metrics
            try {
                Log.d("DAYLINK_DEBUG", "LogoutHelper STEP 5e: Clearing OIDC perf metrics")
                val oidcPerfPrefs = context.getSharedPreferences("oidc_perf_metrics", Context.MODE_PRIVATE)
                oidcPerfPrefs.edit().clear().commit()
                Log.d(TAG, "✓ Cleared OIDC performance metrics")
                Log.d("DAYLINK_DEBUG", "LogoutHelper STEP 4e COMPLETE")
            } catch (e: Exception) {
                Log.e(TAG, "✗ Failed to clear OIDC performance metrics", e)
                Log.e("DAYLINK_DEBUG", "LogoutHelper STEP 4e FAILED", e)
                allSucceeded = false
            }

            // 4f. Clear notification settings
            try {
                Log.d("DAYLINK_DEBUG", "LogoutHelper STEP 5f: Clearing notification settings")
                val notifSettingsPrefs = context.getSharedPreferences("notification_settings", Context.MODE_PRIVATE)
                notifSettingsPrefs.edit().clear().commit()
                Log.d(TAG, "✓ Cleared notification settings")
                Log.d("DAYLINK_DEBUG", "LogoutHelper STEP 4f COMPLETE")
            } catch (e: Exception) {
                Log.e(TAG, "✗ Failed to clear notification settings", e)
                Log.e("DAYLINK_DEBUG", "LogoutHelper STEP 4f FAILED", e)
                allSucceeded = false
            }

            // 4g. Clear OIDC auth prefs
            try {
                Log.d("DAYLINK_DEBUG", "LogoutHelper STEP 5g: Clearing OIDC auth prefs")
                val oidcAuthPrefs = context.getSharedPreferences("oidc_auth_prefs", Context.MODE_PRIVATE)
                oidcAuthPrefs.edit().clear().commit()
                Log.d(TAG, "✓ Cleared OIDC auth prefs")
                Log.d("DAYLINK_DEBUG", "LogoutHelper STEP 4g COMPLETE")
            } catch (e: Exception) {
                Log.e(TAG, "✗ Failed to clear OIDC auth prefs", e)
                Log.e("DAYLINK_DEBUG", "LogoutHelper STEP 4g FAILED", e)
                allSucceeded = false
            }

            // 6. Clear workspace manager singleton state (CRITICAL FIX)
            // This was the primary bug causing stale data after re-login
            try {
                Log.d("DAYLINK_DEBUG", "LogoutHelper STEP 6: Clearing workspace manager state")
                if (workspaceManager != null) {
                    // Use injected WorkspaceManager if available (clears in-memory + persistent)
                    workspaceManager.clearAllData()
                    Log.d(TAG, "✓ Cleared WorkspaceManager singleton state (via injection)")
                    Log.d("DAYLINK_DEBUG", "LogoutHelper STEP 6: Used injected WorkspaceManager")
                } else {
                    // Fallback: Try to get from Application if available
                    val app = context.applicationContext
                    if (app is DaylinkApplication) {
                        try {
                            val manager = app.getWorkspaceManager()
                            manager?.clearAllData()
                            Log.d(TAG, "✓ Cleared WorkspaceManager singleton state (via Application)")
                            Log.d("DAYLINK_DEBUG", "LogoutHelper STEP 6: Used Application.getWorkspaceManager()")
                        } catch (e: Exception) {
                            Log.w(TAG, "Could not get WorkspaceManager from Application, clearing preferences directly")
                            // Fallback: Clear preferences directly (clears persistent, but not in-memory)
                            val workspacePreferences = WorkspacePreferences(context)
                            workspacePreferences.clearAllData()
                            Log.d(TAG, "✓ Cleared WorkspacePreferences (fallback)")
                            Log.d("DAYLINK_DEBUG", "LogoutHelper STEP 6: Used WorkspacePreferences fallback")
                        }
                    } else {
                        // Last resort fallback
                        val workspacePreferences = WorkspacePreferences(context)
                        workspacePreferences.clearAllData()
                        Log.d(TAG, "✓ Cleared WorkspacePreferences (fallback)")
                        Log.d("DAYLINK_DEBUG", "LogoutHelper STEP 6: Used WorkspacePreferences last resort")
                    }
                }
                Log.d("DAYLINK_DEBUG", "LogoutHelper STEP 6 COMPLETE")
            } catch (e: Exception) {
                Log.e(TAG, "✗ Failed to clear workspace state", e)
                Log.e("DAYLINK_DEBUG", "LogoutHelper STEP 6 FAILED", e)
                allSucceeded = false
            }

            // 7. Clear WebSocketManager state (cached URLs, tokens, connection state)
            // CRITICAL FIX: This was missing, causing old server URLs to persist after logout
            try {
                Log.d("DAYLINK_DEBUG", "LogoutHelper STEP 7: Clearing WebSocketManager state")
                if (webSocketManager != null) {
                    // Use injected WebSocketManager if available
                    webSocketManager.clearAllState()
                    Log.d(TAG, "✓ Cleared WebSocketManager state (via injection)")
                    Log.d("DAYLINK_DEBUG", "LogoutHelper STEP 7: Used injected WebSocketManager")
                } else {
                    // Fallback: Try to get from Application if available
                    val app = context.applicationContext
                    if (app is DaylinkApplication) {
                        try {
                            val manager = app.getWebSocketManager()
                            manager?.clearAllState()
                            Log.d(TAG, "✓ Cleared WebSocketManager state (via Application)")
                            Log.d("DAYLINK_DEBUG", "LogoutHelper STEP 7: Used Application.getWebSocketManager()")
                        } catch (e: Exception) {
                            Log.w(TAG, "Could not get WebSocketManager from Application, skipping WebSocket cleanup")
                            Log.w("DAYLINK_DEBUG", "LogoutHelper STEP 7: Could not get WebSocketManager")
                        }
                    } else {
                        Log.w(TAG, "Application is not DaylinkApplication, skipping WebSocket cleanup")
                        Log.w("DAYLINK_DEBUG", "LogoutHelper STEP 7: Application is not DaylinkApplication")
                    }
                }
                Log.d("DAYLINK_DEBUG", "LogoutHelper STEP 7 COMPLETE")
            } catch (e: Exception) {
                Log.e(TAG, "✗ Failed to clear WebSocketManager state", e)
                Log.e("DAYLINK_DEBUG", "LogoutHelper STEP 7 FAILED", e)
                allSucceeded = false
            }

            Log.d(TAG, "=== Comprehensive logout cleanup ${if (allSucceeded) "COMPLETED SUCCESSFULLY" else "COMPLETED WITH ERRORS"} ===")
            Log.d("DAYLINK_DEBUG", "LogoutHelper.performCompleteLogout() RETURNING allSucceeded=$allSucceeded")
            return allSucceeded

        } catch (e: Exception) {
            Log.e(TAG, "=== Comprehensive logout cleanup FAILED ===", e)
            return false
        }
    }

    /**
     * Force app restart to clear all Hilt singletons.
     *
     * @deprecated This function is no longer needed. The performCompleteLogout() method
     * now properly clears all state including WebSocketManager, WorkspaceManager, and
     * RetrofitClient caches. App restart is not necessary for complete cleanup.
     *
     * This is the nuclear option - kills the app process to ensure ALL singletons
     * are recreated when the app restarts. Use this after performCompleteLogout()
     * for the most reliable cleanup.
     *
     * **When to Use**:
     * - After logout when user is switching to a different server
     * - When you need to guarantee ALL state is cleared
     *
     * **Behavior**:
     * - Kills the current process
     * - On next app launch, all Hilt singletons will be recreated
     * - User will see the login screen
     *
     * @param context Application context
     */
    @Deprecated(
        message = "App restart is no longer needed for logout. Use performCompleteLogout() instead.",
        replaceWith = ReplaceWith("performCompleteLogout(context, workspaceManager, webSocketManager)"),
        level = DeprecationLevel.WARNING
    )
    fun forceAppRestart(context: Context) {
        Log.d(TAG, "Forcing app restart to clear all singletons")

        // Schedule a restart via PendingIntent before killing the process
        try {
            val packageManager = context.packageManager
            val intent = packageManager.getLaunchIntentForPackage(context.packageName)
            if (intent != null) {
                val pendingIntent = android.app.PendingIntent.getActivity(
                    context,
                    0,
                    intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK),
                    android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
                )

                // Schedule the restart
                val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as android.app.AlarmManager
                alarmManager.set(
                    android.app.AlarmManager.RTC,
                    System.currentTimeMillis() + 500, // 500ms delay
                    pendingIntent
                )

                Log.d(TAG, "App restart scheduled, killing process...")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to schedule restart", e)
        }

        // Kill the process
        android.os.Process.killProcess(android.os.Process.myPid())
    }
}
