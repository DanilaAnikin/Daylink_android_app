package com.daylink.app.data.local.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.google.firebase.crashlytics.FirebaseCrashlytics
import timber.log.Timber

/**
 * Room database migration v37 → v38: Add is_personal column to workspaces table.
 *
 * **Purpose**: Track whether a workspace is a personal workspace (one user) or organizational.
 *
 * **Changes**:
 * 1. Add is_personal column to workspaces table (default: 0 = organizational)
 *
 * **Data Retention**:
 * - All existing workspaces preserved
 * - Default value of 0 (false) applied to existing workspaces
 * - Personal workspaces will need to be identified and updated by application logic
 *
 * **Rationale**:
 * Personal workspaces require different UI/UX treatment and filtering logic.
 * This flag allows the app to distinguish between personal and organizational workspaces
 * without requiring additional API calls.
 */
val MIGRATION_37_38 = object : Migration(37, 38) {
    override fun migrate(db: SupportSQLiteDatabase) {
        try {
            Timber.i("Starting migration 37 → 38: Adding is_personal column to workspaces")

            // Add is_personal column to workspaces table
            // Default: 0 (false) - organizational workspace
            // Personal workspaces will be marked by application logic after sync
            db.execSQL("ALTER TABLE workspaces ADD COLUMN is_personal INTEGER NOT NULL DEFAULT 0")

            Timber.d("Added is_personal column to workspaces table")

            // Log success to Crashlytics
            FirebaseCrashlytics.getInstance().apply {
                setCustomKey("migration_event", "database_migration_success")
                setCustomKey("from_version", 37)
                setCustomKey("to_version", 38)
                setCustomKey("migration_timestamp", System.currentTimeMillis())
                setCustomKey("migration_type", "add_workspace_is_personal")
                log("Migration 37→38 completed successfully")
            }

            Timber.i("Migration 37 → 38 completed successfully")

        } catch (e: Exception) {
            // Log failure to Crashlytics with detailed context
            Timber.e(e, "Migration 37 → 38 failed")

            FirebaseCrashlytics.getInstance().apply {
                setCustomKey("migration_event", "database_migration_failed")
                setCustomKey("from_version", 37)
                setCustomKey("to_version", 38)
                setCustomKey("migration_type", "add_workspace_is_personal")
                setCustomKey("error_message", e.message ?: "Unknown error")
                setCustomKey("error_stacktrace", e.stackTraceToString())
                recordException(e)
            }

            // Re-throw to trigger Room migration failure
            throw e
        }
    }
}

/**
 * Downgrade migration v38 → v37: Remove is_personal column from workspaces table.
 *
 * **Purpose**: Allow downgrading app version (removes is_personal column).
 *
 * **Changes**:
 * 1. Recreate workspaces table without is_personal column
 * 2. Migrate existing data to new table structure
 * 3. Drop old table
 *
 * **Data Retention**:
 * - All workspace data preserved except is_personal flag
 * - Personal workspace designation will be lost (can be re-synced from backend)
 *
 * **Note**: SQLite doesn't support DROP COLUMN, so we recreate the table.
 */
val MIGRATION_38_37 = object : Migration(38, 37) {
    override fun migrate(db: SupportSQLiteDatabase) {
        try {
            Timber.i("Starting downgrade migration 38 → 37: Removing is_personal column from workspaces")

            // Step 1: Create new workspaces table without is_personal column
            db.execSQL("""
                CREATE TABLE IF NOT EXISTS `workspaces_new` (
                    `id` TEXT PRIMARY KEY NOT NULL,
                    `name` TEXT NOT NULL,
                    `icon` TEXT,
                    `storage_quota_gb` REAL NOT NULL,
                    `owner_id` TEXT NOT NULL,
                    `created_at` INTEGER NOT NULL,
                    `is_archived` INTEGER NOT NULL,
                    `last_fetched_at` INTEGER
                )
            """.trimIndent())

            Timber.d("Created new workspaces table without is_personal column")

            // Step 2: Copy data from old table to new table
            db.execSQL("""
                INSERT INTO workspaces_new
                    (id, name, icon, storage_quota_gb, owner_id, created_at, is_archived, last_fetched_at)
                SELECT id, name, icon, storage_quota_gb, owner_id, created_at, is_archived, last_fetched_at
                FROM workspaces
            """.trimIndent())

            Timber.d("Copied workspace data to new table")

            // Step 3: Drop old table
            db.execSQL("DROP TABLE workspaces")

            Timber.d("Dropped old workspaces table")

            // Step 4: Rename new table to original name
            db.execSQL("ALTER TABLE workspaces_new RENAME TO workspaces")

            Timber.d("Renamed workspaces_new to workspaces")

            // Step 5: Recreate indexes (if any exist on workspaces table)
            // Note: Based on schema review, no explicit indexes were found for workspaces table
            // If indexes are added in the future, they should be recreated here

            // Log success to Crashlytics
            FirebaseCrashlytics.getInstance().apply {
                setCustomKey("migration_event", "database_downgrade_success")
                setCustomKey("from_version", 38)
                setCustomKey("to_version", 37)
                setCustomKey("migration_timestamp", System.currentTimeMillis())
                setCustomKey("migration_type", "remove_workspace_is_personal")
                log("Downgrade migration 38→37 completed successfully")
            }

            Timber.i("Downgrade migration 38 → 37 completed successfully")

        } catch (e: Exception) {
            // Log failure to Crashlytics
            Timber.e(e, "Downgrade migration 38 → 37 failed")

            FirebaseCrashlytics.getInstance().apply {
                setCustomKey("migration_event", "database_downgrade_failed")
                setCustomKey("from_version", 38)
                setCustomKey("to_version", 37)
                setCustomKey("migration_type", "remove_workspace_is_personal")
                setCustomKey("error_message", e.message ?: "Unknown error")
                setCustomKey("error_stacktrace", e.stackTraceToString())
                recordException(e)
            }

            // Re-throw to trigger Room migration failure
            throw e
        }
    }
}
