package com.daylink.app.data.local.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import timber.log.Timber

/**
 * Migration 28 -> 29
 *
 * Fixes FTS4 table column name mismatch.
 * The FTS table was created with camelCase (notificationId, searchableContent)
 * but the source table uses snake_case (id, searchable_content).
 * This caused incorrect FTS index population and search failures.
 *
 * Solution: Recreate FTS table with snake_case column names to match source table.
 */
val MIGRATION_28_29 = object : Migration(28, 29) {
    override fun migrate(db: SupportSQLiteDatabase) {
        Timber.i("Starting migration 28 → 29: Fix FTS table column names")

        // 1. Drop existing FTS infrastructure
        db.execSQL("DROP TRIGGER IF EXISTS notification_fts_insert")
        db.execSQL("DROP TRIGGER IF EXISTS notification_fts_delete")
        db.execSQL("DROP TRIGGER IF EXISTS notification_fts_update")
        db.execSQL("DROP TABLE IF EXISTS notification_fts")

        // 2. Recreate FTS table with snake_case column names (matching source table)
        db.execSQL("""
            CREATE VIRTUAL TABLE IF NOT EXISTS `notification_fts` USING fts4(
                content=`notifications`,
                notification_id,
                searchable_content
            )
        """.trimIndent())

        // 3. Recreate INSERT trigger
        db.execSQL("""
            CREATE TRIGGER IF NOT EXISTS notification_fts_insert AFTER INSERT ON notifications BEGIN
                INSERT INTO notification_fts(docid, notification_id, searchable_content)
                VALUES (new.rowid, new.id, new.searchable_content);
            END
        """.trimIndent())

        // 4. Recreate DELETE trigger
        db.execSQL("""
            CREATE TRIGGER IF NOT EXISTS notification_fts_delete AFTER DELETE ON notifications BEGIN
                DELETE FROM notification_fts WHERE docid = old.rowid;
            END
        """.trimIndent())

        // 5. Recreate UPDATE trigger (DELETE + INSERT pattern for content-less FTS4)
        // CRITICAL FIX: FTS4 content-less tables do NOT support UPDATE
        // Must use DELETE old row + INSERT new row pattern
        db.execSQL("""
            CREATE TRIGGER IF NOT EXISTS notification_fts_update AFTER UPDATE ON notifications BEGIN
                DELETE FROM notification_fts WHERE docid = old.rowid;
                INSERT INTO notification_fts(docid, notification_id, searchable_content)
                VALUES (new.rowid, new.id, new.searchable_content);
            END
        """.trimIndent())

        // 6. Backfill FTS data from existing notifications
        db.execSQL("""
            INSERT INTO notification_fts(docid, notification_id, searchable_content)
            SELECT rowid, id, searchable_content FROM notifications
        """.trimIndent())

        Timber.i("Migration 28 → 29 completed: FTS table column names fixed")
    }
}
