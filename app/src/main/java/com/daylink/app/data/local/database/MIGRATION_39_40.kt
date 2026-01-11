package com.daylink.app.data.local.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.google.firebase.crashlytics.FirebaseCrashlytics
import timber.log.Timber

/**
 * Room database migration v39 → v40: Add is_from_backend column to notifications table.
 *
 * **Purpose**: Track whether notification is from backend (plaintext) or locally captured (needs encryption).
 *
 * **Changes**:
 * 1. Add is_from_backend column to notifications table (default: 0 = false)
 *
 * **Data Retention**:
 * - All existing notifications preserved
 * - Default value of 0 (false) applied to existing notifications (treated as locally captured)
 * - This is safe: existing notifications with decryption errors will continue to show errors (no regression)
 * - New notifications from backend will have is_from_backend = true
 * - New local notifications will have is_from_backend = false
 *
 * **Rationale**:
 * Backend sends DECRYPTED plaintext messages. Android app incorrectly re-encrypts them,
 * causing decryption failures. This field tracks the source:
 * - true: From backend (FCM, WebSocket, API) - message is plaintext, no encryption needed
 * - false: Captured locally (NotificationListenerService) - needs local encryption
 *
 * **Feature**: Android Notification Decryption Fix - Part 1
 */
val MIGRATION_39_40 = object : Migration(39, 40) {
    override fun migrate(db: SupportSQLiteDatabase) {
        try {
            Timber.i("Starting migration 39 → 40: Adding is_from_backend column to notifications")

            // Add is_from_backend column to notifications table
            // Default: 0 (false) - notification captured locally, needs encryption
            // Backend notifications will set this to true (1) - message is already plaintext
            db.execSQL("ALTER TABLE notifications ADD COLUMN is_from_backend INTEGER NOT NULL DEFAULT 0")

            Timber.d("Added is_from_backend column to notifications table")

            // Log success to Crashlytics
            FirebaseCrashlytics.getInstance().apply {
                setCustomKey("migration_event", "database_migration_success")
                setCustomKey("from_version", 39)
                setCustomKey("to_version", 40)
                setCustomKey("migration_timestamp", System.currentTimeMillis())
                setCustomKey("migration_type", "add_notification_is_from_backend")
                log("Migration 39→40 completed successfully")
            }

            Timber.i("Migration 39 → 40 completed successfully")

        } catch (e: Exception) {
            // Log failure to Crashlytics with detailed context
            Timber.e(e, "Migration 39 → 40 failed")

            FirebaseCrashlytics.getInstance().apply {
                setCustomKey("migration_event", "database_migration_failed")
                setCustomKey("from_version", 39)
                setCustomKey("to_version", 40)
                setCustomKey("migration_type", "add_notification_is_from_backend")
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
 * Downgrade migration v40 → v39: Remove is_from_backend column from notifications table.
 *
 * **Purpose**: Allow downgrading app version (removes is_from_backend column).
 *
 * **Changes**:
 * 1. Recreate notifications table without is_from_backend column
 * 2. Migrate existing data to new table structure
 * 3. Drop old table
 *
 * **Data Retention**:
 * - All notification data preserved except is_from_backend flag
 * - App will revert to old behavior (re-encrypting backend notifications)
 *
 * **Note**: SQLite doesn't support DROP COLUMN, so we recreate the table.
 */
val MIGRATION_40_39 = object : Migration(40, 39) {
    override fun migrate(db: SupportSQLiteDatabase) {
        try {
            Timber.i("Starting downgrade migration 40 → 39: Removing is_from_backend column from notifications")

            // Step 1: Create new notifications table without is_from_backend column
            db.execSQL("""
                CREATE TABLE IF NOT EXISTS `notifications_new` (
                    `id` TEXT PRIMARY KEY NOT NULL,
                    `workspace_id` TEXT NOT NULL,
                    `encrypted_message` BLOB NOT NULL,
                    `searchable_content` TEXT NOT NULL,
                    `source_app` TEXT,
                    `source_channel` TEXT NOT NULL,
                    `filtering_status` TEXT NOT NULL,
                    `filtering_reason` TEXT,
                    `filtered_out` INTEGER NOT NULL,
                    `applied_filter_id` TEXT,
                    `ai_processing_status` TEXT NOT NULL,
                    `ai_reasoning` TEXT,
                    `original_message` TEXT,
                    `forwarded_channels` TEXT NOT NULL,
                    `created_at` INTEGER NOT NULL,
                    `updated_at` INTEGER NOT NULL,
                    `deleted_at` INTEGER,
                    `last_accessed_at` INTEGER NOT NULL,
                    `retention_period_days` INTEGER NOT NULL
                )
            """.trimIndent())

            Timber.d("Created new notifications table without is_from_backend column")

            // Step 2: Copy data from old table to new table
            db.execSQL("""
                INSERT INTO notifications_new
                    (id, workspace_id, encrypted_message, searchable_content, source_app, source_channel,
                     filtering_status, filtering_reason, filtered_out, applied_filter_id, ai_processing_status,
                     ai_reasoning, original_message, forwarded_channels, created_at, updated_at,
                     deleted_at, last_accessed_at, retention_period_days)
                SELECT id, workspace_id, encrypted_message, searchable_content, source_app, source_channel,
                       filtering_status, filtering_reason, filtered_out, applied_filter_id, ai_processing_status,
                       ai_reasoning, original_message, forwarded_channels, created_at, updated_at,
                       deleted_at, last_accessed_at, retention_period_days
                FROM notifications
            """.trimIndent())

            Timber.d("Copied notification data to new table")

            // Step 3: Drop old table
            db.execSQL("DROP TABLE notifications")

            Timber.d("Dropped old notifications table")

            // Step 4: Rename new table to original name
            db.execSQL("ALTER TABLE notifications_new RENAME TO notifications")

            Timber.d("Renamed notifications_new to notifications")

            // Step 5: Recreate indexes
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_notifications_workspace_id_created_at` ON `notifications` (`workspace_id`, `created_at`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_notifications_workspace_id_filtering_status` ON `notifications` (`workspace_id`, `filtering_status`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_notifications_last_accessed_at` ON `notifications` (`last_accessed_at`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_notifications_applied_filter_id` ON `notifications` (`applied_filter_id`)")

            Timber.d("Recreated notifications table indexes")

            // Log success to Crashlytics
            FirebaseCrashlytics.getInstance().apply {
                setCustomKey("migration_event", "database_downgrade_success")
                setCustomKey("from_version", 40)
                setCustomKey("to_version", 39)
                setCustomKey("migration_timestamp", System.currentTimeMillis())
                setCustomKey("migration_type", "remove_notification_is_from_backend")
                log("Downgrade migration 40→39 completed successfully")
            }

            Timber.i("Downgrade migration 40 → 39 completed successfully")

        } catch (e: Exception) {
            // Log failure to Crashlytics
            Timber.e(e, "Downgrade migration 40 → 39 failed")

            FirebaseCrashlytics.getInstance().apply {
                setCustomKey("migration_event", "database_downgrade_failed")
                setCustomKey("from_version", 40)
                setCustomKey("to_version", 39)
                setCustomKey("migration_type", "remove_notification_is_from_backend")
                setCustomKey("error_message", e.message ?: "Unknown error")
                setCustomKey("error_stacktrace", e.stackTraceToString())
                recordException(e)
            }

            // Re-throw to trigger Room migration failure
            throw e
        }
    }
}
