package com.daylink.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.daylink.app.data.local.entity.MigrationStateEntity

/**
 * MigrationStateDao - Data Access Object for migration state tracking
 *
 * Purpose: Provides database operations for tracking WebView-to-OIDC migration progress.
 * Used by WebViewToOidcMigration coordinator to check migration status and update state.
 *
 * Feature: 029-android-oidc-authentication
 * Reference: specs/029-android-oidc-authentication/data-model.md
 */
@Dao
interface MigrationStateDao {
    /**
     * Get migration state for WebView-to-OIDC migration
     *
     * Returns null if migration state has never been created (first launch of OIDC version).
     * Returns MigrationStateEntity with current state if exists.
     *
     * @return MigrationStateEntity or null if not exists
     */
    @Query("SELECT * FROM migration_state WHERE id = 'webview_to_oidc' LIMIT 1")
    suspend fun getMigrationState(): MigrationStateEntity?

    /**
     * Insert or replace migration state
     *
     * Uses REPLACE strategy to handle both initial creation and updates.
     * Typically used to create initial state on first OIDC version launch.
     *
     * @param state MigrationStateEntity to insert or replace
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMigrationState(state: MigrationStateEntity)

    /**
     * Mark migration message as shown
     *
     * Sets migrationShown = true to prevent showing migration message multiple times.
     * Called after user sees and dismisses migration message.
     */
    @Query("UPDATE migration_state SET migration_shown = 1 WHERE id = 'webview_to_oidc'")
    suspend fun markMigrationShown()

    /**
     * Mark migration as completed
     *
     * Sets migrationCompletedAt to current timestamp and webviewTokenCleared to true.
     * Called after user successfully completes OIDC login.
     *
     * @param timestamp Unix timestamp (milliseconds) when migration completed (defaults to current time)
     */
    @Query("""
        UPDATE migration_state
        SET migration_completed_at = :timestamp, webview_token_cleared = 1
        WHERE id = 'webview_to_oidc'
    """)
    suspend fun markMigrationCompleted(timestamp: Long = System.currentTimeMillis())
}
