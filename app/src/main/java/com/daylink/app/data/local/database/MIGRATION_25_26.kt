package com.daylink.app.data.local.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.google.firebase.crashlytics.FirebaseCrashlytics
import timber.log.Timber

/**
 * Room database migration v25 → v26: Add workspace-specific notification app filtering.
 *
 * **Feature**: 039 - Workspace-Specific Notification App Filtering (Phase 7 - Room Database Setup)
 * **Tasks**: T072-T080
 *
 * **Changes**:
 * 1. Create notification_filters table for app filter configuration
 * 2. Add composite unique index on (workspace_id, package_name)
 * 3. Add workspace foreign key with CASCADE delete
 * 4. Add performance indexes for fast lookups
 *
 * **Schema Additions**:
 * - **New Table**: notification_filters (workspace-specific app filtering)
 * - **New Indexes**: Composite index for O(log n) lookups
 * - **Foreign Key**: workspace_id → workspaces(id) with CASCADE delete
 *
 * **Performance Targets**:
 * - Synchronous DAO lookup: <5ms p99 (with composite index)
 * - In-memory cache lookup: <0.12ms p99 (via NotificationFilterCache)
 * - Cache warming: ~20-50ms for 100 filters
 *
 * **Sync Strategy**:
 * - Initial sync: GET /api/v1/workspaces/{id}/notification-app-filters on app launch
 * - Periodic sync: WorkManager every 5 minutes via AppFilterSyncWorker
 * - Real-time sync: WebSocket events (notification_filter.created/updated/deleted)
 *
 * **Error Handling**:
 * - Migration failure logged to Firebase Crashlytics
 * - Exception re-thrown to trigger Room fallback migration
 *
 * @see NotificationFilterEntity
 * @see NotificationFilterDao
 * @see NotificationFilterCache
 * @see AppFilterSyncWorker
 */
val MIGRATION_25_26 = object : Migration(25, 26) {
    override fun migrate(db: SupportSQLiteDatabase) {
        try {
            Timber.i("Starting migration 25 → 26: Adding notification app filtering")

            // Step 1: Create notification_filters table
            db.execSQL("""
                CREATE TABLE IF NOT EXISTS `notification_filters` (
                    `id` TEXT PRIMARY KEY NOT NULL,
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

            Timber.d("Created notification_filters table")

            // Step 2: Create composite unique index on (workspace_id, package_name)
            // This is the primary query path for filter lookups in NotificationListenerService
            db.execSQL("""
                CREATE UNIQUE INDEX IF NOT EXISTS `idx_notification_filters_workspace_package`
                ON `notification_filters` (`workspace_id`, `package_name`)
            """.trimIndent())

            Timber.d("Created composite unique index on (workspace_id, package_name)")

            // Step 3: Create index on workspace_id for cache warming queries
            db.execSQL("""
                CREATE INDEX IF NOT EXISTS `idx_notification_filters_workspace`
                ON `notification_filters` (`workspace_id`)
            """.trimIndent())

            Timber.d("Created index on workspace_id")

            // Log success to Crashlytics
            FirebaseCrashlytics.getInstance().apply {
                setCustomKey("migration_event", "database_migration_success")
                setCustomKey("from_version", 25)
                setCustomKey("to_version", 26)
                setCustomKey("migration_timestamp", System.currentTimeMillis())
                setCustomKey("migration_type", "notification_app_filtering")
            }

            Timber.i("Migration 25 → 26 completed successfully")

        } catch (e: Exception) {
            // Log failure to Crashlytics with detailed context
            Timber.e(e, "Migration 25 → 26 failed")

            FirebaseCrashlytics.getInstance().apply {
                setCustomKey("migration_event", "database_migration_failed")
                setCustomKey("from_version", 25)
                setCustomKey("to_version", 26)
                setCustomKey("migration_type", "notification_app_filtering")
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
 * Downgrade migration v26 → v25: Revert notification app filtering.
 *
 * **Purpose**: Allow downgrading app version without losing core notification data.
 *
 * **Changes**:
 * 1. Drop notification_filters table
 * 2. Drop all related indexes
 *
 * **Data Retention**:
 * - Core notifications, workspaces, and other tables preserved
 * - Filter configuration lost (must re-sync from backend after upgrade)
 *
 * **Note**: Downgrade migrations are optional but recommended for rollback capability.
 */
val MIGRATION_26_25 = object : Migration(26, 25) {
    override fun migrate(db: SupportSQLiteDatabase) {
        try {
            Timber.i("Starting downgrade migration 26 → 25: Reverting notification app filtering")

            // Step 1: Drop indexes (must drop before table)
            db.execSQL("DROP INDEX IF EXISTS idx_notification_filters_workspace_package")
            db.execSQL("DROP INDEX IF EXISTS idx_notification_filters_workspace")

            Timber.d("Dropped notification filter indexes")

            // Step 2: Drop notification_filters table
            db.execSQL("DROP TABLE IF EXISTS notification_filters")

            Timber.d("Dropped notification_filters table")

            // Log success to Crashlytics
            FirebaseCrashlytics.getInstance().apply {
                setCustomKey("migration_event", "database_downgrade_success")
                setCustomKey("from_version", 26)
                setCustomKey("to_version", 25)
                setCustomKey("migration_timestamp", System.currentTimeMillis())
                setCustomKey("migration_type", "notification_app_filtering_downgrade")
            }

            Timber.i("Downgrade migration 26 → 25 completed successfully")

        } catch (e: Exception) {
            // Log failure to Crashlytics
            Timber.e(e, "Downgrade migration 26 → 25 failed")

            FirebaseCrashlytics.getInstance().apply {
                setCustomKey("migration_event", "database_downgrade_failed")
                setCustomKey("from_version", 26)
                setCustomKey("to_version", 25)
                setCustomKey("migration_type", "notification_app_filtering_downgrade")
                setCustomKey("error_message", e.message ?: "Unknown error")
                setCustomKey("error_stacktrace", e.stackTraceToString())
                recordException(e)
            }

            // Re-throw to trigger Room migration failure
            throw e
        }
    }
}
