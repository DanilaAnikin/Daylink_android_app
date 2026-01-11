// data/local/database/MIGRATION_26_27.kt
package com.daylink.app.data.local.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Migration from version 26 to 27: Remove foreign key constraint from notifications table
 *
 * **Feature**: 031 - Fix Notification System
 * **Phase**: Hotfix - Remove workspace foreign key constraint
 *
 * **Problem**: NotificationEntity had a required foreign key to WorkspaceEntity, causing
 * SQLiteConstraintException when saving notifications because workspaces might not exist
 * in the local database yet.
 *
 * **Solution**: Remove the foreign key constraint. The workspace_id field remains as a
 * reference field, but notifications can exist independently of workspace records.
 *
 * **Changes**:
 * 1. Create new notifications table without foreign key constraint
 * 2. Copy all existing data to new table
 * 3. Drop old table
 * 4. Rename new table to notifications
 * 5. Recreate all indexes
 *
 * **Impact**: Existing notification data is preserved, but foreign key enforcement is removed
 */
val MIGRATION_26_27 = object : Migration(26, 27) {
    override fun migrate(db: SupportSQLiteDatabase) {
        try {
            // Step 1: Create new notifications table without foreign key constraint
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
                    `ai_processing_status` TEXT NOT NULL,
                    `ai_reasoning` TEXT,
                    `original_message` TEXT,
                    `forwarded_channels` TEXT NOT NULL DEFAULT '[]',
                    `created_at` INTEGER NOT NULL,
                    `updated_at` INTEGER NOT NULL,
                    `deleted_at` INTEGER,
                    `last_accessed_at` INTEGER NOT NULL,
                    `retention_period_days` INTEGER NOT NULL DEFAULT 7
                )
            """.trimIndent())

            // Step 2: Copy all existing data from old table to new table
            db.execSQL("""
                INSERT INTO `notifications_new`
                SELECT * FROM `notifications`
            """.trimIndent())

            // Step 3: Drop the old table
            db.execSQL("DROP TABLE `notifications`")

            // Step 4: Rename new table to notifications
            db.execSQL("ALTER TABLE `notifications_new` RENAME TO `notifications`")

            // Step 5: Recreate all indexes
            db.execSQL("""
                CREATE INDEX IF NOT EXISTS `idx_notifications_workspace_created`
                ON `notifications` (`workspace_id`, `created_at`)
            """.trimIndent())

            db.execSQL("""
                CREATE INDEX IF NOT EXISTS `idx_notifications_workspace_filtering`
                ON `notifications` (`workspace_id`, `filtering_status`)
            """.trimIndent())

            db.execSQL("""
                CREATE INDEX IF NOT EXISTS `idx_notifications_last_accessed`
                ON `notifications` (`last_accessed_at`)
            """.trimIndent())

            android.util.Log.d("MIGRATION_26_27", "Successfully removed foreign key constraint from notifications table")

        } catch (e: Exception) {
            android.util.Log.e("MIGRATION_26_27", "Migration failed: ${e.message}", e)
            throw e
        }
    }
}

/**
 * Downgrade migration from version 27 to 26: Restore foreign key constraint
 *
 * **Warning**: This migration will FAIL if there are notifications with workspace_id values
 * that don't exist in the workspaces table. This is intentional - the foreign key constraint
 * cannot be restored if data violates the constraint.
 *
 * **Recommendation**: Only use this downgrade migration for development/testing purposes.
 * In production, perform a clean reinstall instead.
 */
val MIGRATION_27_26 = object : Migration(27, 26) {
    override fun migrate(db: SupportSQLiteDatabase) {
        try {
            // Step 1: Create new notifications table WITH foreign key constraint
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
                    `ai_processing_status` TEXT NOT NULL,
                    `ai_reasoning` TEXT,
                    `original_message` TEXT,
                    `forwarded_channels` TEXT NOT NULL DEFAULT '[]',
                    `created_at` INTEGER NOT NULL,
                    `updated_at` INTEGER NOT NULL,
                    `deleted_at` INTEGER,
                    `last_accessed_at` INTEGER NOT NULL,
                    `retention_period_days` INTEGER NOT NULL DEFAULT 7,
                    FOREIGN KEY(`workspace_id`) REFERENCES `workspaces`(`id`) ON DELETE CASCADE
                )
            """.trimIndent())

            // Step 2: Copy data (will fail if foreign key constraint is violated)
            db.execSQL("""
                INSERT INTO `notifications_new`
                SELECT * FROM `notifications`
            """.trimIndent())

            // Step 3: Drop the old table
            db.execSQL("DROP TABLE `notifications`")

            // Step 4: Rename new table to notifications
            db.execSQL("ALTER TABLE `notifications_new` RENAME TO `notifications`")

            // Step 5: Recreate all indexes
            db.execSQL("""
                CREATE INDEX IF NOT EXISTS `idx_notifications_workspace_created`
                ON `notifications` (`workspace_id`, `created_at`)
            """.trimIndent())

            db.execSQL("""
                CREATE INDEX IF NOT EXISTS `idx_notifications_workspace_filtering`
                ON `notifications` (`workspace_id`, `filtering_status`)
            """.trimIndent())

            db.execSQL("""
                CREATE INDEX IF NOT EXISTS `idx_notifications_last_accessed`
                ON `notifications` (`last_accessed_at`)
            """.trimIndent())

            android.util.Log.d("MIGRATION_27_26", "Successfully restored foreign key constraint to notifications table")

        } catch (e: Exception) {
            android.util.Log.e("MIGRATION_27_26", "Migration failed: ${e.message}", e)
            throw e
        }
    }
}
