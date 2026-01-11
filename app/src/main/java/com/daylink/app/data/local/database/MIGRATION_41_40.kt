package com.daylink.app.data.local.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import timber.log.Timber

/**
 * Migration 41 → 40: Downgrade from FTS5 back to FTS4 (rollback)
 *
 * **Purpose**: Rollback migration for testing/debugging or emergency downgrade scenarios
 *
 * **What This Does**:
 * - Drops FTS5 table and triggers
 * - Recreates FTS4 table in contentless mode
 * - Recreates INSERT and DELETE triggers only (NO UPDATE trigger)
 * - Repopulates FTS index from notifications table
 *
 * **Note**: This is a safe downgrade because both migrations use the same contentless
 * approach and same trigger strategy (INSERT + DELETE only, no UPDATE).
 */
val MIGRATION_41_40 = object : Migration(41, 40) {
    override fun migrate(db: SupportSQLiteDatabase) {
        Timber.i("Starting migration 41 → 40: Downgrade from FTS5 to FTS4")

        // Step 1: Drop all FTS triggers
        db.execSQL("DROP TRIGGER IF EXISTS notification_fts_insert")
        db.execSQL("DROP TRIGGER IF EXISTS notification_fts_update")
        db.execSQL("DROP TRIGGER IF EXISTS notification_fts_delete")
        Timber.d("Dropped all FTS triggers")

        // Step 2: Drop FTS table (FTS5 or FTS4)
        db.execSQL("DROP TABLE IF EXISTS notification_fts")
        Timber.d("Dropped FTS table")

        // Step 3: Recreate FTS4 table (downgrade from FTS5)
        db.execSQL("""
            CREATE VIRTUAL TABLE IF NOT EXISTS notification_fts USING fts4(
                content="",
                id UNINDEXED,
                searchable_content
            )
        """.trimIndent())
        Timber.d("Recreated FTS4 table in contentless mode (downgrade)")

        // Step 4: Repopulate FTS index
        db.execSQL("""
            INSERT INTO notification_fts(docid, id, searchable_content)
            SELECT rowid, id, searchable_content
            FROM notifications
            WHERE deleted_at IS NULL
              AND searchable_content IS NOT NULL
              AND searchable_content != ''
        """.trimIndent())
        Timber.d("Repopulated FTS index")

        // Step 5: Recreate INSERT trigger
        db.execSQL("""
            CREATE TRIGGER IF NOT EXISTS notification_fts_insert
            AFTER INSERT ON notifications
            WHEN new.searchable_content IS NOT NULL AND new.searchable_content != ''
            BEGIN
                INSERT INTO notification_fts(docid, id, searchable_content)
                VALUES (new.rowid, new.id, new.searchable_content);
            END
        """.trimIndent())
        Timber.d("Recreated INSERT trigger")

        // Step 6: Recreate DELETE trigger
        db.execSQL("""
            CREATE TRIGGER IF NOT EXISTS notification_fts_delete
            AFTER DELETE ON notifications BEGIN
                DELETE FROM notification_fts WHERE docid = old.rowid;
            END
        """.trimIndent())
        Timber.d("Recreated DELETE trigger")

        // Step 7: NO UPDATE TRIGGER (matches migration 40 state)
        Timber.d("Skipped UPDATE trigger creation (incompatible with contentless FTS)")

        Timber.i("Migration 41 → 40 completed: Downgraded to FTS4 successfully")
    }
}
