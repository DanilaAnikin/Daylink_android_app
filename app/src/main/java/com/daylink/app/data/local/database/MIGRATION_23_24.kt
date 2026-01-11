package com.daylink.app.data.local.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.google.firebase.crashlytics.FirebaseCrashlytics
import timber.log.Timber

/**
 * Room database migration v23 → v24: Add full notification schema with all 17+ fields.
 *
 * **Feature**: 031 - Fix Notification System (Phase 17 - User Story 3: Consistent Data Across Platforms)
 * **Task**: T133
 *
 * **Changes**:
 * 1. Create new "notifications" table with all 17+ fields matching backend schema
 * 2. Drop old "captured_notifications" table (replaced by new notifications table)
 * 3. Add indexes for performance: (workspace_id, created_at), (sync_status)
 *
 * **Schema Changes**:
 * - **New Table**: notifications (21 columns)
 * - **Dropped Table**: captured_notifications (7 columns, outdated schema)
 * - **New Indexes**: notifications(workspace_id, created_at), notifications(sync_status)
 *
 * **Backend Field Mapping**:
 * - id (UUID) → id (TEXT PRIMARY KEY)
 * - user_id (UUID) → user_id (TEXT NOT NULL)
 * - workspace_id (UUID) → workspace_id (TEXT NOT NULL)
 * - message (encrypted TEXT) → message (TEXT NOT NULL, encrypted via TypeConverter)
 * - original_message (encrypted TEXT) → original_message (TEXT, encrypted, nullable)
 * - searchable_content (TEXT) → searchable_content (TEXT, nullable)
 * - source_app (VARCHAR) → source_app (TEXT, nullable)
 * - source_channel (VARCHAR) → source_channel (TEXT NOT NULL)
 * - filtering_status (ENUM) → filtering_status (TEXT NOT NULL)
 * - filtering_reason (TEXT) → filtering_reason (TEXT, nullable)
 * - ai_processing_status (ENUM) → ai_processing_status (TEXT NOT NULL)
 * - ai_reasoning (TEXT) → ai_reasoning (TEXT, nullable)
 * - forwarding_destinations (JSONB array) → forwarding_destinations (TEXT NOT NULL, JSON)
 * - forwarding_status (JSONB object) → forwarding_status (TEXT NOT NULL, JSON)
 * - created_at (TIMESTAMP) → created_at (INTEGER NOT NULL, epoch milliseconds)
 * - updated_at (TIMESTAMP) → updated_at (INTEGER NOT NULL, epoch milliseconds)
 * - deleted_at (TIMESTAMP) → deleted_at (INTEGER, nullable, epoch milliseconds)
 * - retention_until (TIMESTAMP) → retention_until (INTEGER, nullable, epoch milliseconds)
 * - sync_status (Android-specific) → sync_status (TEXT NOT NULL)
 * - retry_count (Android-specific) → retry_count (INTEGER NOT NULL DEFAULT 0)
 * - last_error_message (Android-specific) → last_error_message (TEXT, nullable)
 *
 * **Data Migration**:
 * - captured_notifications NOT migrated (different schema, outdated data)
 * - New notifications will be synced from backend with full schema
 * - Old captured_notifications table dropped
 *
 * **Encryption**:
 * - message and original_message fields encrypted at rest via EncryptedStringConverter
 * - TypeConverter handles encryption/decryption transparently
 * - Old plaintext messages in captured_notifications NOT encrypted during migration
 *   (table dropped, data not migrated)
 *
 * **Reversibility**: Migration is reversible via downgrade migration (drop notifications, recreate captured_notifications)
 *
 * **Error Handling**:
 * - Migration failure logged to Firebase Crashlytics
 * - Exception re-thrown to trigger Room fallback migration
 *
 * @see NotificationEntity
 * @see EncryptedStringConverter
 * @see com.daylink.app.data.security.EncryptionManager
 */
val MIGRATION_23_24 = object : Migration(23, 24) {
    override fun migrate(db: SupportSQLiteDatabase) {
        try {
            Timber.i("Starting migration 23 → 24: Adding full notification schema")

            // Step 1: Create new notifications table with all 17+ fields
            db.execSQL("""
                CREATE TABLE IF NOT EXISTS `notifications` (
                    `id` TEXT PRIMARY KEY NOT NULL,
                    `user_id` TEXT NOT NULL,
                    `workspace_id` TEXT NOT NULL,
                    `message` TEXT NOT NULL,
                    `original_message` TEXT,
                    `searchable_content` TEXT,
                    `source_app` TEXT,
                    `source_channel` TEXT NOT NULL,
                    `filtering_status` TEXT NOT NULL,
                    `filtering_reason` TEXT,
                    `ai_processing_status` TEXT NOT NULL,
                    `ai_reasoning` TEXT,
                    `forwarding_destinations` TEXT NOT NULL,
                    `forwarding_status` TEXT NOT NULL,
                    `created_at` INTEGER NOT NULL,
                    `updated_at` INTEGER NOT NULL,
                    `deleted_at` INTEGER,
                    `retention_until` INTEGER,
                    `sync_status` TEXT NOT NULL,
                    `retry_count` INTEGER NOT NULL DEFAULT 0,
                    `last_error_message` TEXT
                )
            """.trimIndent())

            Timber.d("Created notifications table with 21 columns")

            // Step 2: Add indexes for performance
            // Composite index: (workspace_id, created_at) for querying notifications by workspace, ordered by time
            db.execSQL("""
                CREATE INDEX IF NOT EXISTS `index_notifications_workspace_created_at`
                ON `notifications` (`workspace_id`, `created_at`)
            """.trimIndent())

            Timber.d("Created index: index_notifications_workspace_created_at")

            // Index: (sync_status) for tracking pending/synced/failed notifications
            db.execSQL("""
                CREATE INDEX IF NOT EXISTS `index_notifications_sync_status`
                ON `notifications` (`sync_status`)
            """.trimIndent())

            Timber.d("Created index: index_notifications_sync_status")

            // Step 3: Drop old captured_notifications table
            // No data migration - old schema incompatible, new notifications synced from backend
            db.execSQL("DROP TABLE IF EXISTS `captured_notifications`")

            Timber.i("Dropped captured_notifications table (replaced by notifications)")

            // Log success to Crashlytics
            FirebaseCrashlytics.getInstance().apply {
                setCustomKey("migration_event", "database_migration_success")
                setCustomKey("from_version", 23)
                setCustomKey("to_version", 24)
                setCustomKey("migration_timestamp", System.currentTimeMillis())
                setCustomKey("migration_type", "notifications_schema_upgrade")
            }

            Timber.i("Migration 23 → 24 completed successfully")

        } catch (e: Exception) {
            // Log failure to Crashlytics with detailed context
            Timber.e(e, "Migration 23 → 24 failed")

            FirebaseCrashlytics.getInstance().apply {
                setCustomKey("migration_event", "database_migration_failed")
                setCustomKey("from_version", 23)
                setCustomKey("to_version", 24)
                setCustomKey("migration_type", "notifications_schema_upgrade")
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
 * Downgrade migration v24 → v23: Revert notification schema changes.
 *
 * **Purpose**: Allow downgrading app version without losing database.
 *
 * **Changes**:
 * 1. Drop new "notifications" table
 * 2. Recreate old "captured_notifications" table
 *
 * **Data Loss**: All notifications synced after upgrade will be lost on downgrade.
 *
 * **Note**: Downgrade migrations are optional but recommended for rollback capability.
 */
val MIGRATION_24_23 = object : Migration(24, 23) {
    override fun migrate(db: SupportSQLiteDatabase) {
        try {
            Timber.i("Starting downgrade migration 24 → 23: Reverting notification schema")

            // Step 1: Drop new notifications table
            db.execSQL("DROP TABLE IF EXISTS `notifications`")

            Timber.d("Dropped notifications table")

            // Step 2: Recreate old captured_notifications table (v23 schema)
            db.execSQL("""
                CREATE TABLE IF NOT EXISTS `captured_notifications` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `app_name` TEXT NOT NULL,
                    `message` TEXT NOT NULL,
                    `timestamp` INTEGER NOT NULL,
                    `workspace_id` TEXT,
                    `sync_status` TEXT NOT NULL,
                    `created_at` INTEGER NOT NULL
                )
            """.trimIndent())

            Timber.d("Recreated captured_notifications table (v23 schema)")

            // Step 3: Recreate indexes
            db.execSQL("""
                CREATE INDEX IF NOT EXISTS `index_captured_notifications_sync_status`
                ON `captured_notifications` (`sync_status`)
            """.trimIndent())

            db.execSQL("""
                CREATE INDEX IF NOT EXISTS `index_captured_notifications_timestamp`
                ON `captured_notifications` (`timestamp`)
            """.trimIndent())

            db.execSQL("""
                CREATE INDEX IF NOT EXISTS `index_captured_notifications_created_at`
                ON `captured_notifications` (`created_at`)
            """.trimIndent())

            Timber.d("Recreated indexes for captured_notifications")

            // Log success to Crashlytics
            FirebaseCrashlytics.getInstance().apply {
                setCustomKey("migration_event", "database_downgrade_success")
                setCustomKey("from_version", 24)
                setCustomKey("to_version", 23)
                setCustomKey("migration_timestamp", System.currentTimeMillis())
                setCustomKey("migration_type", "notifications_schema_downgrade")
            }

            Timber.i("Downgrade migration 24 → 23 completed successfully")

        } catch (e: Exception) {
            // Log failure to Crashlytics
            Timber.e(e, "Downgrade migration 24 → 23 failed")

            FirebaseCrashlytics.getInstance().apply {
                setCustomKey("migration_event", "database_downgrade_failed")
                setCustomKey("from_version", 24)
                setCustomKey("to_version", 23)
                setCustomKey("migration_type", "notifications_schema_downgrade")
                setCustomKey("error_message", e.message ?: "Unknown error")
                setCustomKey("error_stacktrace", e.stackTraceToString())
                recordException(e)
            }

            // Re-throw to trigger Room migration failure
            throw e
        }
    }
}
