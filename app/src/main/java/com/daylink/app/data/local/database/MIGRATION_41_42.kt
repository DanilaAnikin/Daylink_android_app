package com.daylink.app.data.local.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.google.firebase.crashlytics.FirebaseCrashlytics
import timber.log.Timber

/**
 * Room database migration v41 → v42: Add Notes table for Feature 070: Notes Module
 *
 * **Purpose**: Add support for workspace-scoped notes with offline-first architecture.
 *
 * **Changes**:
 * 1. Create notes table with workspace_id, space_id, title, content, color, tags
 * 2. Add is_pinned flag for pinning important notes
 * 3. Add sync_status for offline-first synchronization
 * 4. Create indexes on workspace_id, space_id, is_pinned, updated_at, sync_status
 *
 * **Schema Details**:
 * - id: UUID primary key
 * - workspace_id: Foreign key to workspaces (CASCADE on delete)
 * - space_id: Workspace-specific space identifier
 * - title: Note title (required)
 * - content: Note content (default: empty string)
 * - color: Note color (default: DEFAULT)
 * - tags: JSON array of tags (default: [])
 * - is_pinned: Pinned status (default: false/0)
 * - created_by: User UUID who created the note
 * - created_at: Creation timestamp (milliseconds since epoch)
 * - updated_at: Last update timestamp (milliseconds since epoch)
 * - sync_status: Synchronization status (SYNCED, PENDING_CREATE, PENDING_UPDATE, PENDING_DELETE)
 * - local_id: Temporary UUID for offline-created notes
 *
 * **Indexes**:
 * - workspace_id: Fast workspace filtering
 * - space_id: Fast space filtering
 * - is_pinned: Fast pinned notes query
 * - updated_at: Fast recent notes query
 * - sync_status: Fast pending sync query
 *
 * **Feature**: Android Notes Module (Feature 070)
 */
val MIGRATION_41_42 = object : Migration(41, 42) {
    override fun migrate(db: SupportSQLiteDatabase) {
        try {
            Timber.i("Starting migration 41 → 42: Adding notes table for Notes Module")

            // Create notes table
            db.execSQL("""
                CREATE TABLE IF NOT EXISTS `notes` (
                    `id` TEXT NOT NULL PRIMARY KEY,
                    `workspace_id` TEXT NOT NULL,
                    `space_id` TEXT NOT NULL,
                    `title` TEXT NOT NULL,
                    `content` TEXT NOT NULL DEFAULT '',
                    `color` TEXT NOT NULL DEFAULT 'DEFAULT',
                    `tags` TEXT NOT NULL DEFAULT '[]',
                    `is_pinned` INTEGER NOT NULL DEFAULT 0,
                    `created_by` TEXT,
                    `created_at` INTEGER NOT NULL,
                    `updated_at` INTEGER NOT NULL,
                    `sync_status` TEXT NOT NULL DEFAULT 'SYNCED',
                    `local_id` TEXT,
                    FOREIGN KEY(`workspace_id`) REFERENCES `workspaces`(`id`) ON DELETE CASCADE
                )
            """.trimIndent())

            Timber.d("Created notes table with workspace foreign key")

            // Create indexes for performance
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_notes_workspace_id` ON `notes` (`workspace_id`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_notes_space_id` ON `notes` (`space_id`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_notes_is_pinned` ON `notes` (`is_pinned`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_notes_updated_at` ON `notes` (`updated_at`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_notes_sync_status` ON `notes` (`sync_status`)")

            Timber.d("Created indexes on notes table (workspace_id, space_id, is_pinned, updated_at, sync_status)")

            // Log success to Crashlytics
            FirebaseCrashlytics.getInstance().apply {
                setCustomKey("migration_event", "database_migration_success")
                setCustomKey("from_version", 41)
                setCustomKey("to_version", 42)
                setCustomKey("migration_timestamp", System.currentTimeMillis())
                setCustomKey("migration_type", "add_notes_table")
                log("Migration 41→42 completed successfully")
            }

            Timber.i("Migration 41 → 42 completed successfully")

        } catch (e: Exception) {
            // Log failure to Crashlytics with detailed context
            Timber.e(e, "Migration 41 → 42 failed")

            FirebaseCrashlytics.getInstance().apply {
                setCustomKey("migration_event", "database_migration_failed")
                setCustomKey("from_version", 41)
                setCustomKey("to_version", 42)
                setCustomKey("migration_type", "add_notes_table")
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
 * Downgrade migration v42 → v41: Remove notes table.
 *
 * **Purpose**: Allow downgrading app version (removes notes table).
 *
 * **Changes**:
 * 1. Drop notes table and all associated indexes
 *
 * **Data Retention**:
 * - All notes data is permanently deleted during downgrade
 * - User will need to re-create notes after upgrading again
 *
 * **Note**: This is a destructive operation. User data will be lost.
 */
val MIGRATION_42_41 = object : Migration(42, 41) {
    override fun migrate(db: SupportSQLiteDatabase) {
        try {
            Timber.i("Starting downgrade migration 42 → 41: Removing notes table")

            // Drop all indexes first
            db.execSQL("DROP INDEX IF EXISTS `index_notes_workspace_id`")
            db.execSQL("DROP INDEX IF EXISTS `index_notes_space_id`")
            db.execSQL("DROP INDEX IF EXISTS `index_notes_is_pinned`")
            db.execSQL("DROP INDEX IF EXISTS `index_notes_updated_at`")
            db.execSQL("DROP INDEX IF EXISTS `index_notes_sync_status`")

            Timber.d("Dropped notes table indexes")

            // Drop notes table
            db.execSQL("DROP TABLE IF EXISTS `notes`")

            Timber.d("Dropped notes table")

            // Log success to Crashlytics
            FirebaseCrashlytics.getInstance().apply {
                setCustomKey("migration_event", "database_downgrade_success")
                setCustomKey("from_version", 42)
                setCustomKey("to_version", 41)
                setCustomKey("migration_timestamp", System.currentTimeMillis())
                setCustomKey("migration_type", "remove_notes_table")
                log("Downgrade migration 42→41 completed successfully")
            }

            Timber.i("Downgrade migration 42 → 41 completed successfully")

        } catch (e: Exception) {
            // Log failure to Crashlytics
            Timber.e(e, "Downgrade migration 42 → 41 failed")

            FirebaseCrashlytics.getInstance().apply {
                setCustomKey("migration_event", "database_downgrade_failed")
                setCustomKey("from_version", 42)
                setCustomKey("to_version", 41)
                setCustomKey("migration_type", "remove_notes_table")
                setCustomKey("error_message", e.message ?: "Unknown error")
                setCustomKey("error_stacktrace", e.stackTraceToString())
                recordException(e)
            }

            // Re-throw to trigger Room migration failure
            throw e
        }
    }
}
