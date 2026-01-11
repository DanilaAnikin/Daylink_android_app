package com.daylink.app.data.local.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import timber.log.Timber

/**
 * Migration 34 → 35: Remove problematic FTS UPDATE trigger
 *
 * **Root Cause**: Contentless FTS4 tables (`content=""`) cannot have UPDATE triggers
 * because SQLite tries to validate docid against the content table, but the content
 * table name is an empty string, causing: `FROM 'main'.''` SQL logic error.
 *
 * **Symptom**: SQL logic error when performing ANY UPDATE on notifications table:
 * ```
 * (1) no such table: main. in "SELECT rowid, x.'id', x.'searchable_content' FROM 'main'.'' AS x WHERE rowid = ?"
 * (1) statement aborts at 12: [UPDATE notifications SET last_accessed_at = ? WHERE id = ?] SQL logic error
 * ```
 *
 * **Why This Happens**:
 * - FTS4 with `content=""` is "contentless" - it doesn't link to a base table
 * - SQLite FTS UPDATE triggers try to validate docid by querying the content table
 * - Since content="" (empty string), SQLite generates query: `SELECT ... FROM 'main'.''`
 * - Empty table name causes "no such table: main." error
 *
 * **Fix Strategy**: Remove UPDATE trigger entirely, handle updates manually in DAO
 * - Keep INSERT trigger (works fine with contentless FTS)
 * - Keep DELETE trigger (works fine with contentless FTS)
 * - Remove UPDATE trigger (causes SQL logic error with contentless FTS)
 * - DAO methods will manually delete+insert to FTS when searchable_content changes
 *
 * **Alternative Solutions Rejected**:
 * 1. Switch to FTS5 with `content=notifications` - Breaks existing migrations, requires full rebuild
 * 2. Use separate update mechanism - Requires changing all 50+ notification update call sites
 * 3. Disable FTS entirely - Loses search functionality
 *
 * **Implementation**:
 * - Drop the problematic notification_fts_update trigger
 * - Keep INSERT and DELETE triggers (they work correctly)
 * - Add @Transaction wrapper to DAO update methods (ensures atomicity)
 *
 * **Impact**: Future updates to notifications.searchable_content will need manual FTS sync
 * in the DAO, but this is more reliable than trigger-based sync with contentless FTS4.
 */
val MIGRATION_34_35 = object : Migration(34, 35) {
    override fun migrate(db: SupportSQLiteDatabase) {
        Timber.i("Starting migration 34 → 35: Remove problematic FTS UPDATE trigger")

        // Drop the UPDATE trigger that causes "SQL logic error" with contentless FTS4
        db.execSQL("DROP TRIGGER IF EXISTS notification_fts_update")
        Timber.d("Dropped notification_fts_update trigger (incompatible with contentless FTS4)")

        // Keep INSERT and DELETE triggers - they work correctly with contentless FTS4
        Timber.d("Kept notification_fts_insert trigger (compatible with contentless FTS4)")
        Timber.d("Kept notification_fts_delete trigger (compatible with contentless FTS4)")

        Timber.i("Migration 34 → 35 completed: FTS UPDATE trigger removed successfully")
        Timber.w("Note: Future searchable_content updates must be manually synced to FTS in DAO")
    }
}
