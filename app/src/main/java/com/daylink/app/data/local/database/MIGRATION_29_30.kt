package com.daylink.app.data.local.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import timber.log.Timber

/**
 * Migration 29 → 30: Fix FTS4 content-less table UPDATE trigger
 *
 * FTS4 content-less tables (content='notifications') do NOT have physical columns.
 * The UPDATE trigger must use DELETE + INSERT pattern, not direct UPDATE.
 */
val MIGRATION_29_30 = object : Migration(29, 30) {
    override fun migrate(db: SupportSQLiteDatabase) {
        Timber.i("Starting migration 29 → 30: Fix FTS4 UPDATE trigger")

        // Drop all existing FTS triggers
        db.execSQL("DROP TRIGGER IF EXISTS notification_fts_insert")
        db.execSQL("DROP TRIGGER IF EXISTS notification_fts_delete")
        db.execSQL("DROP TRIGGER IF EXISTS notification_fts_update")

        // Recreate INSERT trigger (same as before)
        db.execSQL("""
            CREATE TRIGGER IF NOT EXISTS notification_fts_insert
            AFTER INSERT ON notifications BEGIN
                INSERT INTO notification_fts(docid, notification_id, searchable_content)
                VALUES (new.rowid, new.id, new.searchable_content);
            END
        """.trimIndent())

        // Recreate DELETE trigger (same as before)
        db.execSQL("""
            CREATE TRIGGER IF NOT EXISTS notification_fts_delete
            AFTER DELETE ON notifications BEGIN
                DELETE FROM notification_fts WHERE docid = old.rowid;
            END
        """.trimIndent())

        // Fix UPDATE trigger: Use DELETE + INSERT pattern for content-less FTS tables
        db.execSQL("""
            CREATE TRIGGER IF NOT EXISTS notification_fts_update
            AFTER UPDATE ON notifications BEGIN
                DELETE FROM notification_fts WHERE docid = old.rowid;
                INSERT INTO notification_fts(docid, notification_id, searchable_content)
                VALUES (new.rowid, new.id, new.searchable_content);
            END
        """.trimIndent())

        Timber.i("Migration 29 → 30 completed: FTS4 triggers fixed")
    }
}
