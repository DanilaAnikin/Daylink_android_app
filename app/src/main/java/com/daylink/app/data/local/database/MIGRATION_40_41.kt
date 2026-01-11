package com.daylink.app.data.local.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import timber.log.Timber

/**
 * Migration 40 → 41: Upgrade FTS4 to FTS5 and fix UPDATE trigger issue
 *
 * **Root Cause**:
 * 1. Some devices running Android 13+ with SQLite 3.39+ have FTS5 available and more robust
 * 2. Contentless FTS tables (content="") cannot have UPDATE triggers (causes SQL logic error)
 * 3. Migration 32→33 incorrectly created an UPDATE trigger that should not exist
 * 4. Migration 34→35 correctly removed it, but this migration ensures clean slate
 *
 * **Symptom**: SQL error when updating notifications:
 * ```
 * (1) no such table: main. in "SELECT rowid, x.'id', x.'searchable_content' FROM 'main'.'' AS x WHERE rowid = ?"
 * (1) statement aborts at 12: [UPDATE notifications SET last_accessed_at = ? WHERE id = ?] SQL logic error
 * ```
 *
 * **Fix Strategy**:
 * - Drop ALL existing FTS triggers (INSERT, UPDATE, DELETE)
 * - Drop the FTS4 table entirely
 * - Recreate using FTS5 with `content=""` (contentless mode)
 * - Recreate ONLY INSERT and DELETE triggers (NOT UPDATE per migration 34→35)
 * - Repopulate FTS index from notifications table
 *
 * **Why FTS5 over FTS4?**
 * - Better performance and more robust error handling
 * - Available on Android API 21+ with modern SQLite versions
 * - If FTS5 is not available, falls back to FTS4 (handled in code)
 *
 * **Why NO UPDATE trigger?**
 * - Contentless FTS tables (content="") cause SQL logic error with UPDATE triggers
 * - SQLite tries to validate docid against content table, but content="" results in empty table name
 * - DAO methods must manually sync FTS when searchable_content changes (delete + insert)
 *
 * **Implementation**:
 * - Drop all triggers unconditionally (repair any broken state)
 * - Drop FTS table unconditionally (clean slate)
 * - Try FTS5 first, fall back to FTS4 if not available
 * - Create INSERT and DELETE triggers only
 * - Repopulate from existing notifications
 */
val MIGRATION_40_41 = object : Migration(40, 41) {
    override fun migrate(db: SupportSQLiteDatabase) {
        Timber.i("Starting migration 40 → 41: Upgrade to FTS5 and remove UPDATE trigger")

        // Step 1: Drop ALL existing FTS triggers unconditionally
        // This ensures we have a clean slate regardless of which migrations ran before
        db.execSQL("DROP TRIGGER IF EXISTS notification_fts_insert")
        db.execSQL("DROP TRIGGER IF EXISTS notification_fts_update")
        db.execSQL("DROP TRIGGER IF EXISTS notification_fts_delete")
        Timber.d("Dropped all FTS triggers (including problematic UPDATE trigger)")

        // Step 2: Drop the existing FTS table (FTS4)
        db.execSQL("DROP TABLE IF EXISTS notification_fts")
        Timber.d("Dropped existing FTS4 table")

        // Step 3: Recreate FTS table using FTS5 with contentless mode
        // CRITICAL: Use content="" to enable contentless mode (manual trigger control)
        // Use 'id' column name (matching notifications.id column)
        // FTS5 provides better performance and more robust error handling than FTS4
        try {
            db.execSQL("""
                CREATE VIRTUAL TABLE IF NOT EXISTS notification_fts USING fts5(
                    id UNINDEXED,
                    searchable_content,
                    content=""
                )
            """.trimIndent())
            Timber.d("Created FTS5 table in contentless mode (modern SQLite)")
        } catch (e: Exception) {
            // Fallback to FTS4 for older SQLite versions that don't support FTS5
            Timber.w("FTS5 not available, falling back to FTS4: ${e.message}")
            db.execSQL("""
                CREATE VIRTUAL TABLE IF NOT EXISTS notification_fts USING fts4(
                    content="",
                    id UNINDEXED,
                    searchable_content
                )
            """.trimIndent())
            Timber.d("Created FTS4 table in contentless mode (legacy SQLite)")
        }

        // Step 4: Repopulate FTS index from notifications table
        // Only include non-deleted notifications with valid searchable content
        db.execSQL("""
            INSERT INTO notification_fts(rowid, id, searchable_content)
            SELECT rowid, id, searchable_content
            FROM notifications
            WHERE deleted_at IS NULL
              AND searchable_content IS NOT NULL
              AND searchable_content != ''
        """.trimIndent())
        Timber.d("Repopulated FTS index from notifications table")

        // Step 5: Recreate INSERT trigger
        // This handles new notifications automatically
        db.execSQL("""
            CREATE TRIGGER IF NOT EXISTS notification_fts_insert
            AFTER INSERT ON notifications
            WHEN new.searchable_content IS NOT NULL AND new.searchable_content != ''
            BEGIN
                INSERT INTO notification_fts(rowid, id, searchable_content)
                VALUES (new.rowid, new.id, new.searchable_content);
            END
        """.trimIndent())
        Timber.d("Created INSERT trigger for automatic FTS sync")

        // Step 6: Recreate DELETE trigger
        // This handles notification deletion automatically
        db.execSQL("""
            CREATE TRIGGER IF NOT EXISTS notification_fts_delete
            AFTER DELETE ON notifications BEGIN
                DELETE FROM notification_fts WHERE rowid = old.rowid;
            END
        """.trimIndent())
        Timber.d("Created DELETE trigger for automatic FTS cleanup")

        // Step 7: NO UPDATE TRIGGER CREATED
        // Contentless FTS tables (content="") cannot have UPDATE triggers without causing
        // SQL logic errors. DAO methods must manually sync FTS on updates (delete + insert).
        Timber.d("Skipped UPDATE trigger creation (incompatible with contentless FTS)")
        Timber.w("Note: DAO must manually sync FTS when searchable_content changes")

        Timber.i("Migration 40 → 41 completed: FTS5 table created, UPDATE trigger permanently removed")
        Timber.i("FTS search functionality restored with contentless mode (manual trigger control)")
    }
}
