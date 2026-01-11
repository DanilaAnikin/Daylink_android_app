package com.daylink.app.data.config

import android.content.Context
import android.util.Log

/**
 * Server Configuration Migration
 *
 * Handles migration from legacy port-based configuration to instance discovery configuration.
 * Provides methods to check if migration should be prompted and detect first-time app launches.
 *
 * This object is used during app initialization to determine if users should be guided to
 * update their configuration to the new subdomain-based architecture.
 *
 * @see ServerConfiguration
 * @see ServerConfigDataSource
 */
object ServerConfigMigration {
    private const val TAG = "ServerConfigMigration"

    /**
     * Check if user should be prompted to migrate to instance discovery
     *
     * Returns true if all of the following conditions are met:
     * - User has legacy configuration (serverIp is not empty)
     * - User has not yet migrated to instance discovery
     * - serverIp looks like production IP (not localhost/127.0.0.1/10.0.2.2)
     *
     * This method is used during app startup to determine if the migration prompt dialog
     * should be shown to the user.
     *
     * @param context Android application context
     * @return true if migration prompt should be shown, false otherwise
     *
     * @see ServerConfiguration.usesInstanceDiscovery
     * @see isFirstLaunch
     */
    fun shouldPromptMigration(context: Context): Boolean {
        val dataSource = ServerConfigDataSource(context)
        val config = dataSource.getConfiguration()

        // Already using instance discovery
        if (config.usesInstanceDiscovery) {
            Log.d(TAG, "Already using instance discovery, no migration needed")
            return false
        }

        // Using local development config (don't migrate)
        val serverIp = config.serverIp
        if (serverIp.contains("localhost") ||
            serverIp.contains("127.0.0.1") ||
            serverIp.contains("10.0.2.2")) {
            Log.d(TAG, "Local development IP detected, skipping migration prompt")
            return false
        }

        // Has production-like IP, should migrate
        val shouldMigrate = serverIp.isNotBlank()
        Log.d(TAG, "Should prompt migration: $shouldMigrate (serverIp: $serverIp)")
        return shouldMigrate
    }

    /**
     * Check if this is first app launch (no configuration saved)
     *
     * Returns true if the user has never configured the app before. This is used to
     * differentiate between:
     * - First-time users (show onboarding/setup)
     * - Existing users with legacy config (show migration prompt)
     * - Existing users with new config (no prompt needed)
     *
     * Detection logic:
     * - First launch if using default server IP and no instance discovery config exists
     *
     * @param context Android application context
     * @return true if this is the first app launch, false otherwise
     *
     * @see ServerConfiguration.DEFAULT_SERVER_IP
     * @see shouldPromptMigration
     */
    fun isFirstLaunch(context: Context): Boolean {
        val dataSource = ServerConfigDataSource(context)
        val config = dataSource.getConfiguration()

        // First launch if using default server IP and no instance discovery
        val isFirst = !config.usesInstanceDiscovery &&
                      config.serverIp == ServerConfiguration.DEFAULT_SERVER_IP

        Log.d(TAG, "Is first launch: $isFirst (serverIp: ${config.serverIp}, usesInstanceDiscovery: ${config.usesInstanceDiscovery})")
        return isFirst
    }
}
