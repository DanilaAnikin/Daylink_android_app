package com.daylink.app.data.local.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.google.firebase.crashlytics.FirebaseCrashlytics
import timber.log.Timber

/**
 * Room database migration v36 → v37: Remove app filters system.
 *
 * **Purpose**: Remove deprecated app filter functionality, keeping only advanced notification filters.
 *
 * **Changes**:
 * 1. Drop notification_filters table (deprecated app-level filtering)
 * 2. Drop related indexes
 *
 * **Data Retention**:
 * - Advanced notification filters preserved (advanced_notification_filters table remains)
 * - Core notifications, workspaces, and other tables preserved
 * - App filter configuration lost (deprecated functionality)
 *
 * **Rationale**:
 * App filters (notification_filters table) provided basic per-app enable/disable filtering.
 * This has been superseded by advanced notification filters which provide sophisticated
 * rule-based filtering with multiple criteria (text patterns, source app, date range, etc.).
 *
 * @see AdvancedNotificationFilterEntity
 * @see AdvancedNotificationFilterDao
 */
val MIGRATION_36_37 = object : Migration(36, 37) {
    override fun migrate(db: SupportSQLiteDatabase) {
        try {
            Timber.i("Starting migration 36 → 37: Removing app filters system")

            // Step 1: Drop indexes first (must drop before table)
            db.execSQL("DROP INDEX IF EXISTS idx_notification_filters_workspace")
            db.execSQL("DROP INDEX IF EXISTS idx_notification_filters_workspace_package")

            Timber.d("Dropped notification filter indexes")

            // Step 2: Drop notification_filters table
            db.execSQL("DROP TABLE IF EXISTS notification_filters")

            Timber.d("Dropped notification_filters table")

            // Log success to Crashlytics
            FirebaseCrashlytics.getInstance().apply {
                setCustomKey("migration_event", "database_migration_success")
                setCustomKey("from_version", 36)
                setCustomKey("to_version", 37)
                setCustomKey("migration_timestamp", System.currentTimeMillis())
                setCustomKey("migration_type", "remove_app_filters")
                log("Migration 36→37 completed successfully")
            }

            Timber.i("Migration 36 → 37 completed successfully")

        } catch (e: Exception) {
            // Log failure to Crashlytics with detailed context
            Timber.e(e, "Migration 36 → 37 failed")

            FirebaseCrashlytics.getInstance().apply {
                setCustomKey("migration_event", "database_migration_failed")
                setCustomKey("from_version", 36)
                setCustomKey("to_version", 37)
                setCustomKey("migration_type", "remove_app_filters")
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
 * Downgrade migration v37 → v36: Restore app filters system.
 *
 * **Purpose**: Allow downgrading app version (restores table structure, not data).
 *
 * **Changes**:
 * 1. Recreate notification_filters table
 * 2. Recreate related indexes
 *
 * **Data Retention**:
 * - Table structure restored but empty (data must be re-synced from backend)
 * - Advanced notification filters preserved
 *
 * **Note**: This recreates the schema only. Historical app filter configuration
 * will need to be re-synced from the backend after downgrade.
 */
val MIGRATION_37_36 = object : Migration(37, 36) {
    override fun migrate(db: SupportSQLiteDatabase) {
        try {
            Timber.i("Starting downgrade migration 37 → 36: Restoring app filters system")

            // Step 1: Recreate notification_filters table
            db.execSQL("""
                CREATE TABLE IF NOT EXISTS `notification_filters` (
                    `id` TEXT NOT NULL PRIMARY KEY,
                    `user_id` TEXT NOT NULL,
                    `workspace_id` TEXT NOT NULL,
                    `package_name` TEXT NOT NULL,
                    `app_name` TEXT NOT NULL,
                    `is_enabled` INTEGER NOT NULL DEFAULT 1,
                    `created_at` INTEGER NOT NULL,
                    `updated_at` INTEGER NOT NULL,
                    FOREIGN KEY(`workspace_id`) REFERENCES `workspaces`(`id`) ON DELETE CASCADE
                )
            """.trimIndent())

            Timber.d("Recreated notification_filters table")

            // Step 2: Recreate indexes
            db.execSQL("""
                CREATE UNIQUE INDEX IF NOT EXISTS `idx_notification_filters_workspace_package`
                ON `notification_filters` (`workspace_id`, `package_name`)
            """.trimIndent())

            db.execSQL("""
                CREATE INDEX IF NOT EXISTS `idx_notification_filters_workspace`
                ON `notification_filters` (`workspace_id`)
            """.trimIndent())

            Timber.d("Recreated notification filter indexes")

            // Log success to Crashlytics
            FirebaseCrashlytics.getInstance().apply {
                setCustomKey("migration_event", "database_downgrade_success")
                setCustomKey("from_version", 37)
                setCustomKey("to_version", 36)
                setCustomKey("migration_timestamp", System.currentTimeMillis())
                setCustomKey("migration_type", "restore_app_filters")
            }

            Timber.i("Downgrade migration 37 → 36 completed successfully")

        } catch (e: Exception) {
            // Log failure to Crashlytics
            Timber.e(e, "Downgrade migration 37 → 36 failed")

            FirebaseCrashlytics.getInstance().apply {
                setCustomKey("migration_event", "database_downgrade_failed")
                setCustomKey("from_version", 37)
                setCustomKey("to_version", 36)
                setCustomKey("migration_type", "restore_app_filters")
                setCustomKey("error_message", e.message ?: "Unknown error")
                setCustomKey("error_stacktrace", e.stackTraceToString())
                recordException(e)
            }

            // Re-throw to trigger Room migration failure
            throw e
        }
    }
}
