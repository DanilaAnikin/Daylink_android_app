package com.daylink.app.data.local.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import timber.log.Timber

/**
 * Room database migration v27 → v28: Ensure FTS5 table exists.
 *
 * **Fix**: Resolves "no such table: notification_fts" error.
 * Re-runs the creation logic for notification_fts table and triggers
 * using IF NOT EXISTS to ensure they are present.
 */
val MIGRATION_27_28 = object : Migration(27, 28) {
    override fun migrate(db: SupportSQLiteDatabase) {
        Timber.i("Starting migration 27 → 28: Ensuring notification_fts table exists (FTS4)")

        // 1. Create FTS4 virtual table (Downgraded from FTS5 for compatibility)
        // FTS4 supports 'content=' option since SQLite 3.7.13 (Android API 16+)
        db.execSQL("""
            CREATE VIRTUAL TABLE IF NOT EXISTS `notification_fts` USING fts4(
                content=`notifications`,
                notificationId,
                searchableContent
            )
        """.trimIndent())

        // 2. Create FTS4 triggers
        // Note: FTS4 uses 'docid' instead of 'rowid' for external content mapping
        db.execSQL("""
            CREATE TRIGGER IF NOT EXISTS notification_fts_insert AFTER INSERT ON notifications BEGIN
                INSERT INTO notification_fts(docid, notificationId, searchableContent)
                VALUES (new.rowid, new.id, new.searchable_content);
            END
        """.trimIndent())

        db.execSQL("""
            CREATE TRIGGER IF NOT EXISTS notification_fts_delete AFTER DELETE ON notifications BEGIN
                DELETE FROM notification_fts WHERE docid = old.rowid;
            END
        """.trimIndent())

        db.execSQL("""
            CREATE TRIGGER IF NOT EXISTS notification_fts_update AFTER UPDATE ON notifications BEGIN
                UPDATE notification_fts SET searchableContent = new.searchable_content WHERE docid = new.rowid;
            END
        """.trimIndent())

        // 3. Backfill existing data
        Timber.i("Backfilling FTS table with existing notifications")
        db.execSQL("""
            INSERT INTO notification_fts(docid, notificationId, searchableContent)
            SELECT rowid, id, searchable_content FROM notifications
        """)

        Timber.i("Migration 27 → 28 completed: notification_fts table created and populated (FTS4)")
    }
}
