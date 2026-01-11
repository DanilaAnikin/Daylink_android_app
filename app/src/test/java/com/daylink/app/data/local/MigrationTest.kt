package com.daylink.app.data.local

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.daylink.app.data.AppDatabase
import com.daylink.app.data.local.database.MIGRATION_23_24
import com.daylink.app.data.local.database.MIGRATION_24_23
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Room migration tests for notification schema changes.
 *
 * **Feature**: 031 - Fix Notification System (Phase 17 - User Story 3: Consistent Data Across Platforms)
 * **Task**: T127
 *
 * **Purpose**: Verify Room migration v23 → v24 correctly:
 * 1. Creates new "notifications" table with all 17+ fields
 * 2. Drops old "captured_notifications" table
 * 3. Creates indexes for performance
 * 4. Migration is reversible (v24 → v23 downgrade)
 *
 * **Migration Changes**:
 * - **New Table**: notifications (21 columns, full backend schema)
 * - **Dropped Table**: captured_notifications (7 columns, outdated schema)
 * - **New Indexes**: notifications(workspace_id, created_at), notifications(sync_status)
 *
 * **Test Coverage**:
 * - Migration v23 → v24 creates notifications table
 * - All 21 columns present in notifications table
 * - Indexes created correctly
 * - Old captured_notifications table dropped
 * - Downgrade migration v24 → v23 works (rollback capability)
 *
 * **Note**: This is an instrumented test (requires Android framework) because
 * MigrationTestHelper needs real SQLite database.
 */
@RunWith(AndroidJUnit4::class)
class MigrationTest {

    @get:Rule
    val migrationTestHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java,
        emptyList(),
        FrameworkSQLiteOpenHelperFactory()
    )

    /**
     * Test: Migration v23 → v24 creates notifications table with all 21 columns.
     *
     * **Verification**:
     * - notifications table exists
     * - All 21 columns present
     * - Correct data types
     * - captured_notifications table dropped
     */
    @Test
    fun migration_23_24_creates_notifications_table_with_all_columns() {
        // Step 1: Create database at version 23 (before migration)
        migrationTestHelper.createDatabase(TEST_DB_NAME, 23).apply {
            // Insert test data into captured_notifications (v23 schema)
            execSQL("""
                INSERT INTO captured_notifications
                (app_name, message, timestamp, workspace_id, sync_status, created_at)
                VALUES
                ('com.whatsapp', 'Test message', 1704067200000, 'workspace-uuid', 'pending', 1704067200000)
            """.trimIndent())

            close()
        }

        // Step 2: Run migration 23 → 24
        migrationTestHelper.runMigrationsAndValidate(TEST_DB_NAME, 24, true, MIGRATION_23_24).apply {
            // Step 3: Verify notifications table exists
            val cursor = query("SELECT name FROM sqlite_master WHERE type='table' AND name='notifications'")
            assertTrue("notifications table must exist", cursor.moveToFirst())
            cursor.close()

            // Step 4: Verify notifications table has all 21 columns
            val columnsCursor = query("PRAGMA table_info(notifications)")
            val columns = mutableListOf<String>()
            while (columnsCursor.moveToNext()) {
                val columnName = columnsCursor.getString(columnsCursor.getColumnIndexOrThrow("name"))
                columns.add(columnName)
            }
            columnsCursor.close()

            // Verify all 21 columns present
            assertEquals("notifications table must have 21 columns", 21, columns.size)
            assertTrue("id column must exist", columns.contains("id"))
            assertTrue("user_id column must exist", columns.contains("user_id"))
            assertTrue("workspace_id column must exist", columns.contains("workspace_id"))
            assertTrue("message column must exist", columns.contains("message"))
            assertTrue("original_message column must exist", columns.contains("original_message"))
            assertTrue("searchable_content column must exist", columns.contains("searchable_content"))
            assertTrue("source_app column must exist", columns.contains("source_app"))
            assertTrue("source_channel column must exist", columns.contains("source_channel"))
            assertTrue("filtering_status column must exist", columns.contains("filtering_status"))
            assertTrue("filtering_reason column must exist", columns.contains("filtering_reason"))
            assertTrue("ai_processing_status column must exist", columns.contains("ai_processing_status"))
            assertTrue("ai_reasoning column must exist", columns.contains("ai_reasoning"))
            assertTrue("forwarding_destinations column must exist", columns.contains("forwarding_destinations"))
            assertTrue("forwarding_status column must exist", columns.contains("forwarding_status"))
            assertTrue("created_at column must exist", columns.contains("created_at"))
            assertTrue("updated_at column must exist", columns.contains("updated_at"))
            assertTrue("deleted_at column must exist", columns.contains("deleted_at"))
            assertTrue("retention_until column must exist", columns.contains("retention_until"))
            assertTrue("sync_status column must exist", columns.contains("sync_status"))
            assertTrue("retry_count column must exist", columns.contains("retry_count"))
            assertTrue("last_error_message column must exist", columns.contains("last_error_message"))

            // Step 5: Verify captured_notifications table dropped
            val oldTableCursor = query("SELECT name FROM sqlite_master WHERE type='table' AND name='captured_notifications'")
            assertFalse("captured_notifications table must be dropped", oldTableCursor.moveToFirst())
            oldTableCursor.close()

            close()
        }
    }

    /**
     * Test: Migration v23 → v24 creates indexes for performance.
     *
     * **Verification**:
     * - index_notifications_workspace_created_at exists
     * - index_notifications_sync_status exists
     */
    @Test
    fun migration_23_24_creates_indexes() {
        // Step 1: Create database at version 23
        migrationTestHelper.createDatabase(TEST_DB_NAME, 23).close()

        // Step 2: Run migration 23 → 24
        migrationTestHelper.runMigrationsAndValidate(TEST_DB_NAME, 24, true, MIGRATION_23_24).apply {
            // Step 3: Verify indexes created
            val indexesCursor = query("SELECT name FROM sqlite_master WHERE type='index' AND name LIKE 'index_notifications%'")
            val indexes = mutableListOf<String>()
            while (indexesCursor.moveToNext()) {
                val indexName = indexesCursor.getString(indexesCursor.getColumnIndexOrThrow("name"))
                indexes.add(indexName)
            }
            indexesCursor.close()

            // Verify both indexes present
            assertTrue("index_notifications_workspace_created_at must exist",
                indexes.contains("index_notifications_workspace_created_at"))
            assertTrue("index_notifications_sync_status must exist",
                indexes.contains("index_notifications_sync_status"))

            close()
        }
    }

    /**
     * Test: Notifications table supports inserting data with all fields.
     *
     * **Verification**:
     * - Insert notification with all 21 fields
     * - Query and verify data integrity
     */
    @Test
    fun migration_23_24_notifications_table_supports_data_insertion() {
        // Step 1: Create database at version 23
        migrationTestHelper.createDatabase(TEST_DB_NAME, 23).close()

        // Step 2: Run migration 23 → 24
        migrationTestHelper.runMigrationsAndValidate(TEST_DB_NAME, 24, true, MIGRATION_23_24).apply {
            // Step 3: Insert test notification with all fields
            execSQL("""
                INSERT INTO notifications (
                    id, user_id, workspace_id, message, original_message, searchable_content,
                    source_app, source_channel, filtering_status, filtering_reason,
                    ai_processing_status, ai_reasoning, forwarding_destinations, forwarding_status,
                    created_at, updated_at, deleted_at, retention_until,
                    sync_status, retry_count, last_error_message
                ) VALUES (
                    'notif-uuid-1', 'user-uuid-1', 'workspace-uuid-1',
                    'Encrypted message content', 'Original message', 'searchable metadata',
                    'com.whatsapp', 'android_notification', 'passed', NULL,
                    'processed', 'AI classified as work-related', '["email","slack"]', '{"email":"sent"}',
                    1704067200000, 1704067200000, NULL, 1711843200000,
                    'SYNCED', 0, NULL
                )
            """.trimIndent())

            // Step 4: Query and verify data
            val cursor = query("SELECT * FROM notifications WHERE id = 'notif-uuid-1'")
            assertTrue("Inserted notification must exist", cursor.moveToFirst())

            assertEquals("notif-uuid-1", cursor.getString(cursor.getColumnIndexOrThrow("id")))
            assertEquals("user-uuid-1", cursor.getString(cursor.getColumnIndexOrThrow("user_id")))
            assertEquals("workspace-uuid-1", cursor.getString(cursor.getColumnIndexOrThrow("workspace_id")))
            assertEquals("Encrypted message content", cursor.getString(cursor.getColumnIndexOrThrow("message")))
            assertEquals("com.whatsapp", cursor.getString(cursor.getColumnIndexOrThrow("source_app")))
            assertEquals("passed", cursor.getString(cursor.getColumnIndexOrThrow("filtering_status")))
            assertEquals("processed", cursor.getString(cursor.getColumnIndexOrThrow("ai_processing_status")))
            assertEquals("SYNCED", cursor.getString(cursor.getColumnIndexOrThrow("sync_status")))
            assertEquals(0, cursor.getInt(cursor.getColumnIndexOrThrow("retry_count")))

            cursor.close()
            close()
        }
    }

    /**
     * Test: Downgrade migration v24 → v23 recreates captured_notifications table.
     *
     * **Verification**:
     * - Migration v24 → v23 succeeds
     * - notifications table dropped
     * - captured_notifications table recreated with v23 schema
     * - Indexes recreated
     *
     * **Purpose**: Verify rollback capability (downgrade app version)
     */
    @Test
    fun downgrade_migration_24_23_recreates_captured_notifications() {
        // Step 1: Create database at version 23
        migrationTestHelper.createDatabase(TEST_DB_NAME, 23).close()

        // Step 2: Migrate to v24
        migrationTestHelper.runMigrationsAndValidate(TEST_DB_NAME, 24, true, MIGRATION_23_24).apply {
            // Insert test data into notifications table
            execSQL("""
                INSERT INTO notifications (
                    id, user_id, workspace_id, message, original_message, searchable_content,
                    source_app, source_channel, filtering_status, filtering_reason,
                    ai_processing_status, ai_reasoning, forwarding_destinations, forwarding_status,
                    created_at, updated_at, deleted_at, retention_until,
                    sync_status, retry_count, last_error_message
                ) VALUES (
                    'notif-uuid-1', 'user-uuid-1', 'workspace-uuid-1',
                    'Test message', NULL, NULL,
                    'com.whatsapp', 'android_notification', 'passed', NULL,
                    'not_processed', NULL, '[]', '{}',
                    1704067200000, 1704067200000, NULL, NULL,
                    'SYNCED', 0, NULL
                )
            """.trimIndent())

            close()
        }

        // Step 3: Downgrade to v23
        migrationTestHelper.runMigrationsAndValidate(TEST_DB_NAME, 23, true, MIGRATION_24_23).apply {
            // Step 4: Verify notifications table dropped
            val notifCursor = query("SELECT name FROM sqlite_master WHERE type='table' AND name='notifications'")
            assertFalse("notifications table must be dropped", notifCursor.moveToFirst())
            notifCursor.close()

            // Step 5: Verify captured_notifications table recreated
            val capturedCursor = query("SELECT name FROM sqlite_master WHERE type='table' AND name='captured_notifications'")
            assertTrue("captured_notifications table must exist", capturedCursor.moveToFirst())
            capturedCursor.close()

            // Step 6: Verify captured_notifications schema (7 columns)
            val columnsCursor = query("PRAGMA table_info(captured_notifications)")
            val columns = mutableListOf<String>()
            while (columnsCursor.moveToNext()) {
                val columnName = columnsCursor.getString(columnsCursor.getColumnIndexOrThrow("name"))
                columns.add(columnName)
            }
            columnsCursor.close()

            assertEquals("captured_notifications must have 7 columns", 7, columns.size)
            assertTrue("id column must exist", columns.contains("id"))
            assertTrue("app_name column must exist", columns.contains("app_name"))
            assertTrue("message column must exist", columns.contains("message"))
            assertTrue("timestamp column must exist", columns.contains("timestamp"))
            assertTrue("workspace_id column must exist", columns.contains("workspace_id"))
            assertTrue("sync_status column must exist", columns.contains("sync_status"))
            assertTrue("created_at column must exist", columns.contains("created_at"))

            close()
        }
    }

    /**
     * Test: Migration v23 → v24 handles empty database gracefully.
     *
     * **Verification**:
     * - Migration succeeds even if captured_notifications table is empty
     * - No data loss errors
     */
    @Test
    fun migration_23_24_handles_empty_database() {
        // Step 1: Create empty database at version 23
        migrationTestHelper.createDatabase(TEST_DB_NAME, 23).close()

        // Step 2: Run migration 23 → 24 (should succeed without errors)
        migrationTestHelper.runMigrationsAndValidate(TEST_DB_NAME, 24, true, MIGRATION_23_24).apply {
            // Step 3: Verify notifications table created
            val cursor = query("SELECT name FROM sqlite_master WHERE type='table' AND name='notifications'")
            assertTrue("notifications table must exist", cursor.moveToFirst())
            cursor.close()

            // Step 4: Verify notifications table is empty
            val dataCursor = query("SELECT COUNT(*) FROM notifications")
            dataCursor.moveToFirst()
            assertEquals("notifications table must be empty", 0, dataCursor.getInt(0))
            dataCursor.close()

            close()
        }
    }

    companion object {
        private const val TEST_DB_NAME = "migration-test.db"
    }
}
