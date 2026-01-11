package com.daylink.app.ui.wizard

import android.content.Context
import android.util.Log
import com.daylink.app.services.NotificationListenerService
import com.daylink.app.settings.AppSettings

/**
 * Handles migration logic for existing users who already have the app installed.
 *
 * When an existing user updates the app, we need to:
 * 1. Check if they have the notification listener permission already granted
 * 2. If yes, auto-enable notification capture and cloud sync (to preserve their experience)
 * 3. Mark the wizard as completed so they don't see it
 * 4. If no, they'll see the setup wizard on next launch
 */
object MigrationHelper {

    private const val TAG = "MigrationHelper"

    /**
     * Check if this is an existing user who should bypass the setup wizard.
     *
     * An existing user is identified by:
     * - Having the notification listener permission already granted
     * - The wizard hasn't been completed yet (first run after update)
     *
     * @return true if migration was performed, false otherwise
     */
    fun migrateExistingUserIfNeeded(context: Context): Boolean {
        // If wizard is already completed, no migration needed
        if (AppSettings.isSetupWizardCompleted(context)) {
            Log.d(TAG, "Wizard already completed, no migration needed")
            return false
        }

        // Check if user has notification listener permission (indicates existing user)
        val hasNotificationListenerPermission = NotificationListenerService.isPermissionGranted(context)

        if (hasNotificationListenerPermission) {
            Log.i(TAG, "Existing user detected with notification permission, migrating...")
            performMigration(context)
            return true
        }

        // Check if this was a previous version user by looking for any app data
        // This handles edge cases where permission was revoked but user was still active
        val hasAppData = checkForExistingAppData(context)

        if (hasAppData) {
            Log.i(TAG, "Existing user detected with app data, partial migration...")
            // Don't auto-enable features, but skip wizard for returning users
            // They can configure features in Settings
            markWizardAsCompleted(context, partialMigration = true)
            return true
        }

        Log.d(TAG, "New user detected, will show setup wizard")
        return false
    }

    /**
     * Perform full migration for existing users with active notification capture.
     */
    private fun performMigration(context: Context) {
        // Enable notification capture (they were already using it)
        AppSettings.setNotificationCaptureEnabled(context, true)
        Log.d(TAG, "Enabled notification capture")

        // Enable cloud sync (they were already syncing)
        AppSettings.setNotificationBackendSyncEnabled(context, true)
        Log.d(TAG, "Enabled cloud sync")

        // Check if they had TTS enabled
        val hadTtsEnabled = AppSettings.isTtsEnabled(context)
        if (hadTtsEnabled) {
            AppSettings.setTtsNotificationsEnabled(context, true)
            Log.d(TAG, "Enabled TTS for notifications")
        }

        // Mark wizard as completed
        markWizardAsCompleted(context, partialMigration = false)
    }

    /**
     * Mark the setup wizard as completed.
     */
    private fun markWizardAsCompleted(context: Context, partialMigration: Boolean) {
        AppSettings.setSetupWizardCompleted(context, true)
        AppSettings.setSetupWizardVersion(context, SetupWizardViewModel.CURRENT_WIZARD_VERSION)

        if (partialMigration) {
            Log.i(TAG, "Partial migration completed - user can configure features in Settings")
        } else {
            Log.i(TAG, "Full migration completed - existing features preserved")
        }
    }

    /**
     * Check if there's existing app data indicating a returning user.
     *
     * This checks for presence of:
     * - Saved workspace ID
     * - Authentication tokens
     * - Previous settings
     */
    private fun checkForExistingAppData(context: Context): Boolean {
        // Check for workspace ID (would be set if user used the app before)
        val hasWorkspaceId = AppSettings.getCurrentWorkspaceId(context)?.isNotBlank() == true

        // Check for server configuration
        val hasServerConfig = AppSettings.getServerUrl(context).isNotBlank()

        // Check for previous user ID
        val hasUserId = AppSettings.getCurrentUserId(context)?.isNotBlank() == true

        // Check for authentication status
        val wasAuthenticated = AppSettings.isAuthenticated(context)

        return hasWorkspaceId || hasUserId || wasAuthenticated
    }

    /**
     * Reset migration state (for testing or re-onboarding).
     */
    fun resetMigration(context: Context) {
        AppSettings.setSetupWizardCompleted(context, false)
        AppSettings.setSetupWizardVersion(context, 0)
        Log.d(TAG, "Migration state reset")
    }

    /**
     * Check if the user needs to see a migration update (new wizard version).
     *
     * This can be used to show new features or re-run parts of the wizard
     * when the wizard version is updated.
     */
    fun needsWizardUpdate(context: Context): Boolean {
        val currentVersion = AppSettings.getSetupWizardVersion(context)
        return currentVersion < SetupWizardViewModel.CURRENT_WIZARD_VERSION
    }
}
