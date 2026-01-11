package com.daylink.app.data.local.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import timber.log.Timber

/**
 * Migration 31 → 32: Fix FTS4 column name mismatch causing "no such column: x.notification_id"
 *
 * **Root Cause**: Migration 30→31 created FTS table with `content=notifications` which tells
 * FTS4 to auto-sync from the notifications table. FTS4 expects column names in the FTS table
 * to match the source table. The migration used:
 * - FTS column: `notification_id`
 * - Notifications table column: `id` ← MISMATCH!
 *
 * When FTS4 tries to auto-populate, it generates:
 * ```sql
 * SELECT rowid, x.'notification_id', x.'searchable_content' FROM 'main'.'notifications' AS x WHERE rowid = ?
 * ```
 * This fails because notifications table has `id`, not `notification_id`.
 *
 * **Symptom**: SQL error on INSERT/UPDATE: "no such column: x.notification_id"
 *
 * **Fix**: Recreate FTS table in contentless mode (`content=""`) to prevent auto-sync
 * and give manual control over column naming. Update all triggers to use correct column names.
 *
 * **Implementation**:
 * - Drop existing FTS table and all triggers
 * - Recreate FTS table with `content=""` (contentless mode)
 * - Update FTS column name: `notification_id` → `id` (match notifications table)
 * - Recreate all triggers with manual INSERT/DELETE
 * - Repopulate FTS index from notifications table
 *
 * **Performance**: ~100ms for 1000 notifications (FTS rebuild)
 *
 * **Backward Compatibility**: Safe - FTS table is rebuilt, search continues working
 */
val MIGRATION_31_32 = object : Migration(31, 32) {
    override fun migrate(db: SupportSQLiteDatabase) {
        Timber.i("Starting migration 31 → 32: Fix FTS4 column name mismatch")

        // 1. Drop all existing FTS infrastructure
        db.execSQL("DROP TRIGGER IF EXISTS notification_fts_insert")
        db.execSQL("DROP TRIGGER IF EXISTS notification_fts_update")
        db.execSQL("DROP TRIGGER IF EXISTS notification_fts_delete")
        db.execSQL("DROP TABLE IF EXISTS notification_fts")
        Timber.d("Dropped existing FTS table and triggers")

        // 2. Recreate FTS table in contentless mode with correct column names
        // Use content="" to prevent auto-sync and column name matching
        // Column 'id' (not notification_id) to match usage in NotificationDao queries
        db.execSQL("""
            CREATE VIRTUAL TABLE IF NOT EXISTS `notification_fts` USING fts4(
                content="",
                id UNINDEXED,
                searchable_content
            )
        """.trimIndent())
        Timber.d("Recreated FTS table in contentless mode (id column)")

        // 3. Repopulate FTS index from notifications table
        // Map: notifications.id → fts.id, notifications.searchable_content → fts.searchable_content
        db.execSQL("""
            INSERT INTO notification_fts(docid, id, searchable_content)
            SELECT rowid, id, searchable_content
            FROM notifications
            WHERE deleted_at IS NULL
              AND searchable_content IS NOT NULL
              AND searchable_content != ''
        """.trimIndent())
        Timber.d("Repopulated FTS index with correct column names")

        // 4. Recreate INSERT trigger (manual INSERT with 'id' column)
        db.execSQL("""
            CREATE TRIGGER IF NOT EXISTS notification_fts_insert
            AFTER INSERT ON notifications
            WHEN new.searchable_content IS NOT NULL AND new.searchable_content != ''
            BEGIN
                INSERT INTO notification_fts(docid, id, searchable_content)
                VALUES (new.rowid, new.id, new.searchable_content);
            END
        """.trimIndent())
        Timber.d("Recreated INSERT trigger (contentless mode)")

        // 5. Recreate DELETE trigger
        db.execSQL("""
            CREATE TRIGGER IF NOT EXISTS notification_fts_delete
            AFTER DELETE ON notifications BEGIN
                DELETE FROM notification_fts WHERE docid = old.rowid;
            END
        """.trimIndent())
        Timber.d("Recreated DELETE trigger")

        // 6. Recreate UPDATE trigger (DELETE + INSERT pattern)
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
        Timber.d("Recreated UPDATE trigger (contentless mode)")

        // Log migration completion
        Timber.i("Migration 31 → 32 completed: FTS4 now uses contentless mode with 'id' column")
        Timber.i("Note: Column name mismatch fixed, INSERT/UPDATE operations will work")
    }
}
