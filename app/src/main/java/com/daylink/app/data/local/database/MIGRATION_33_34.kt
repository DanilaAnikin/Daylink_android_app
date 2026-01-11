package com.daylink.app.data.local.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import timber.log.Timber

/**
 * Migration 33 → 34: Repair FTS column name mismatch for users on version 33
 *
 * **Root Cause**: MIGRATION_32_33 used `notification_id` as the FTS column name,
 * but onCreate callback uses `id`. This causes schema mismatch when Room-generated
 * triggers reference different column names.
 *
 * **Symptom**: SQL logic error when performing UPDATE operations on notifications:
 * ```
 * (1) statement aborts at 12: [UPDATE notifications SET last_accessed_at = ? WHERE id = ?] SQL logic error
 * ```
 *
 * **Fix**: Drop and recreate FTS table with correct `id` column name to match onCreate.
 *
 * **Implementation**:
 * - Drop existing FTS table and all triggers
 * - Recreate FTS table with `id` column (matches onCreate and notifications.id)
 * - Recreate all triggers with `id` column references
 * - Repopulate FTS index from notifications table
 *
 * **Target Users**: Users who already ran MIGRATION_32_33 with incorrect `notification_id` column.
 * Fresh installs go directly through onCreate and won't hit this issue.
 */
val MIGRATION_33_34 = object : Migration(33, 34) {
    override fun migrate(db: SupportSQLiteDatabase) {
        Timber.i("Starting migration 33 → 34: Repair FTS column name mismatch (notification_id → id)")

        // 1. Drop all existing FTS infrastructure (has incorrect notification_id column)
        db.execSQL("DROP TRIGGER IF EXISTS notification_fts_insert")
        db.execSQL("DROP TRIGGER IF EXISTS notification_fts_update")
        db.execSQL("DROP TRIGGER IF EXISTS notification_fts_delete")
        db.execSQL("DROP TABLE IF EXISTS notification_fts")
        Timber.d("Dropped existing FTS table and triggers (repair mode)")

        // 2. Recreate FTS table with correct column name: 'id' (matches onCreate)
        db.execSQL("""
            CREATE VIRTUAL TABLE IF NOT EXISTS notification_fts USING fts4(
                content="",
                id UNINDEXED,
                searchable_content
            )
        """.trimIndent())
        Timber.d("Recreated FTS table with correct 'id' column (matches onCreate)")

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

        Timber.i("Migration 33 → 34 completed: FTS column name mismatch repaired successfully")
        Timber.i("Note: Schema now matches onCreate callback exactly")
    }
}
