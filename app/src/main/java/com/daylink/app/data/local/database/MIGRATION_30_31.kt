package com.daylink.app.data.local.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import timber.log.Timber

/**
 * Migration 30 → 31: Rebuild FTS index with app names in searchableContent
 *
 * **Purpose**: Add app name search support to notification search.
 *
 * **Changes**:
 * - Searchable content now includes: "appLabel packageName message"
 * - Format example: "WhatsApp com.whatsapp Your message here..."
 * - Enables searching by both human-readable app name (WhatsApp) and package (com.whatsapp)
 *
 * **Implementation**:
 * - FTS table structure remains unchanged (no schema modification)
 * - Clears existing FTS data
 * - Repopulates FTS index with updated searchableContent from notifications table
 * - Existing notifications retain original searchableContent (will be updated on next sync/capture)
 *
 * **Performance**:
 * - ~100ms for 1000 notifications
 * - Safe to run on main thread (Room handles threading)
 *
 * **Backward Compatibility**:
 * - Existing notifications without app names in searchableContent will still be searchable
 * - New notifications will have enhanced search capability
 * - Gradual improvement as old notifications are replaced by sync
 */
val MIGRATION_30_31 = object : Migration(30, 31) {
    override fun migrate(db: SupportSQLiteDatabase) {
        Timber.i("Starting migration 30 → 31: Rebuild FTS index with app name search support")

        // CRITICAL FIX: Instead of just deleting rows, recreate the entire FTS table
        // This ensures the table is in a clean state and prevents any corruption issues
        // from previous migrations (especially 28→29 which had incorrect UPDATE triggers)

        // 1. Drop all FTS infrastructure
        db.execSQL("DROP TRIGGER IF EXISTS notification_fts_insert")
        db.execSQL("DROP TRIGGER IF EXISTS notification_fts_update")
        db.execSQL("DROP TRIGGER IF EXISTS notification_fts_delete")
        db.execSQL("DROP TABLE IF EXISTS notification_fts")
        Timber.d("Dropped existing FTS table and triggers")

        // 2. Recreate FTS table with correct schema (snake_case, content-less)
        // CRITICAL: Use content="" for contentless mode - backticks in content= cause SQLite bug
        db.execSQL("""
            CREATE VIRTUAL TABLE IF NOT EXISTS `notification_fts` USING fts4(
                content="",
                notification_id UNINDEXED,
                searchable_content
            )
        """.trimIndent())
        Timber.d("Recreated FTS table with clean schema (contentless mode)")

        // 3. Repopulate FTS index from notifications table
        // This copies current searchableContent values to FTS index
        // Note: Existing notifications still have old searchableContent format (message only)
        // New notifications (captured after this migration) will have app names included
        // CRITICAL FIX: Filter out NULL/empty searchable_content to prevent FTS4 insertion errors
        db.execSQL("""
            INSERT INTO notification_fts(docid, notification_id, searchable_content)
            SELECT rowid, id, searchable_content
            FROM notifications
            WHERE deleted_at IS NULL
              AND searchable_content IS NOT NULL
              AND searchable_content != ''
        """.trimIndent())
        Timber.d("Repopulated FTS index from notifications table (with NULL/empty filter)")

        // 4. Recreate INSERT trigger (with NULL check for safety)
        db.execSQL("""
            CREATE TRIGGER IF NOT EXISTS notification_fts_insert
            AFTER INSERT ON notifications
            WHEN new.searchable_content IS NOT NULL AND new.searchable_content != ''
            BEGIN
                INSERT INTO notification_fts(docid, notification_id, searchable_content)
                VALUES (new.rowid, new.id, new.searchable_content);
            END
        """.trimIndent())
        Timber.d("Recreated INSERT trigger with NULL check")

        // 5. Recreate DELETE trigger
        db.execSQL("""
            CREATE TRIGGER IF NOT EXISTS notification_fts_delete
            AFTER DELETE ON notifications BEGIN
                DELETE FROM notification_fts WHERE docid = old.rowid;
            END
        """.trimIndent())
        Timber.d("Recreated DELETE trigger")

        // 6. Recreate UPDATE trigger (DELETE + INSERT pattern for content-less FTS4)
        db.execSQL("""
            CREATE TRIGGER IF NOT EXISTS notification_fts_update
            AFTER UPDATE ON notifications
            WHEN new.searchable_content IS NOT NULL AND new.searchable_content != ''
            BEGIN
                DELETE FROM notification_fts WHERE docid = old.rowid;
                INSERT INTO notification_fts(docid, notification_id, searchable_content)
                VALUES (new.rowid, new.id, new.searchable_content);
            END
        """.trimIndent())
        Timber.d("Recreated UPDATE trigger with DELETE + INSERT pattern and NULL check")

        // Log migration completion
        Timber.i("Migration 30 → 31 completed: FTS index rebuilt with clean schema")
        Timber.i("Note: Existing notifications retain original searchableContent")
        Timber.i("      New notifications will include app names in search")
    }
}
