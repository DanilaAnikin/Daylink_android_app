package com.daylink.app.data.local.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import timber.log.Timber

/**
 * Migration 32 → 33: Repair broken FTS table from migration 30→31 backtick bug
 *
 * **Root Cause**: Migration 30→31 (in some installations) created FTS table with
 * `content=\`notifications\`` (backticks). SQLite FTS4 doesn't handle backticks correctly
 * in the content parameter, causing an empty table name reference.
 *
 * **Symptom**: SQL error when opening notification details:
 * ```
 * (1) no such table: main. in "SELECT rowid, x.'id', x.'searchable_content' FROM 'main'.'' AS x WHERE rowid = ?"
 * (1) statement aborts at 12: [UPDATE notifications SET last_accessed_at = ? WHERE id = ?] SQL logic error
 * ```
 *
 * **Fix**: Force recreation of FTS table in contentless mode, even if user already migrated to v32.
 * This is a repair migration that ensures all users have a working FTS table.
 *
 * **Implementation**:
 * - Drop and recreate FTS table with `content=""` (contentless mode)
 * - Use `id` column name (matching onCreate callback and notifications.id)
 * - Recreate all triggers with manual control
 * - Repopulate FTS index from notifications table
 *
 * **Why not just re-run 30→31?** Migrations are one-way. Users at v32 won't re-run v31.
 * We need a new migration to repair the damage.
 */
val MIGRATION_32_33 = object : Migration(32, 33) {
    override fun migrate(db: SupportSQLiteDatabase) {
        Timber.i("Starting migration 32 → 33: Repair broken FTS table (backtick bug fix)")

        // 1. Drop all existing FTS infrastructure (might be broken)
        db.execSQL("DROP TRIGGER IF EXISTS notification_fts_insert")
        db.execSQL("DROP TRIGGER IF EXISTS notification_fts_update")
        db.execSQL("DROP TRIGGER IF EXISTS notification_fts_delete")
        db.execSQL("DROP TABLE IF EXISTS notification_fts")
        Timber.d("Dropped existing FTS table and triggers (repair mode)")

        // 2. Recreate FTS table in contentless mode (NO backticks!)
        // CRITICAL: Use content="" to prevent SQLite backtick parsing bug
        // Use 'id' column name (matching onCreate and notifications.id column)
        db.execSQL("""
            CREATE VIRTUAL TABLE IF NOT EXISTS notification_fts USING fts4(
                content="",
                id UNINDEXED,
                searchable_content
            )
        """.trimIndent())
        Timber.d("Recreated FTS table with contentless mode (repair complete)")

        // 3. Repopulate FTS index from notifications table
        db.execSQL("""
            INSERT INTO notification_fts(docid, id, searchable_content)
            SELECT rowid, id, searchable_content
            FROM notifications
            WHERE deleted_at IS NULL
              AND searchable_content IS NOT NULL
              AND searchable_content != ''
        """.trimIndent())
        Timber.d("Repopulated FTS index (repair data)")

        // 4. Recreate INSERT trigger
        db.execSQL("""
            CREATE TRIGGER IF NOT EXISTS notification_fts_insert
            AFTER INSERT ON notifications
            WHEN new.searchable_content IS NOT NULL AND new.searchable_content != ''
            BEGIN
                INSERT INTO notification_fts(docid, id, searchable_content)
                VALUES (new.rowid, new.id, new.searchable_content);
            END
        """.trimIndent())
        Timber.d("Recreated INSERT trigger (repair)")

        // 5. Recreate DELETE trigger
        db.execSQL("""
            CREATE TRIGGER IF NOT EXISTS notification_fts_delete
            AFTER DELETE ON notifications BEGIN
                DELETE FROM notification_fts WHERE docid = old.rowid;
            END
        """.trimIndent())
        Timber.d("Recreated DELETE trigger (repair)")

        // 6. Recreate UPDATE trigger (DELETE + INSERT pattern for contentless FTS4)
        db.execSQL("""
            CREATE TRIGGER IF NOT EXISTS notification_fts_update
            AFTER UPDATE ON notifications
            WHEN new.searchable_content IS NOT NULL AND new.searchable_content != ''
            BEGIN
                DELETE FROM notification_fts WHERE docid = old.rowid;
                INSERT INTO notification_fts(docid, id, searchable_content)
                VALUES (new.rowid, new.id, new.searchable_content);
            END
        """.trimIndent())
        Timber.d("Recreated UPDATE trigger (repair)")

        Timber.i("Migration 32 → 33 completed: FTS table repaired successfully")
        Timber.i("Note: Backtick bug fixed, UPDATE operations will work")
    }
}
