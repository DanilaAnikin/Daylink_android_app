// androidTest/data/MigrationTest.kt
package com.daylink.app.data

import android.content.Context
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Integration test for database migration 19→20
 *
 * ## Feature 020: Notion-Inspired UI Refactoring
 * Tests successful migration from v19 to v20 with all new tables and indexes.
 *
 * ## Test Coverage
 * - MIGRATION_19_20 executes without errors
 * - All 6 new tables created (spaces, pages, blocks, favorites, database_views, sync_queue)
 * - All indexes present
 * - Workspaces table extended with icon, cover_image_url
 * - Projects table extended with space_id, icon, cover_image_url
 * - Default "Personal" space seeded for existing workspaces
 *
 * ## Test Environment
 * - Uses MigrationTestHelper to test migration in isolation
 * - Tests against actual SQLite database
 * - NO SQLCipher (MigrationTestHelper doesn't support encrypted databases)
 *
 * ## Known Limitations
 * - Cannot test SQLCipher integration in migration (separate manual testing required)
 * - MigrationTestHelper doesn't support SupportFactory encryption
 */
@RunWith(AndroidJUnit4::class)
class MigrationTest {

    private val TEST_DB_NAME = "migration-test.db"

    @get:Rule
    val helper: MigrationTestHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java,
        emptyList(),  // No custom TypeConverters needed for migration test
        FrameworkSQLiteOpenHelperFactory()
    )

    @Test
    @Throws(IOException::class)
    fun migration19To20_completesSuccessfully() {
        // Arrange: Create database at version 19
        val db19 = helper.createDatabase(TEST_DB_NAME, 19).apply {
            // Insert test workspace to verify seed data creation
            execSQL("""
                INSERT INTO workspaces (id, name, storage_quota_gb, owner_id, created_at, is_archived)
                VALUES ('workspace-test-1', 'Test Workspace', 100.0, 'user-1', 1697616000000, 0)
            """)
            close()
        }

        // Act: Run migration from 19 to 20
        val db20 = helper.runMigrationsAndValidate(TEST_DB_NAME, 20, true)

        // Assert: Migration completed successfully (no exceptions thrown)
        assertTrue(db20.isOpen, "Database should be open after migration")
    }

    @Test
    @Throws(IOException::class)
    fun migration19To20_createsAllNewTables() {
        // Arrange: Create database at version 19
        helper.createDatabase(TEST_DB_NAME, 19).apply {
            close()
        }

        // Act: Run migration
        val db20 = helper.runMigrationsAndValidate(TEST_DB_NAME, 20, true)

        // Assert: Verify all 6 new tables exist
        val tableNames = getTableNames(db20)

        assertTrue(tableNames.contains("spaces"), "spaces table should exist")
        assertTrue(tableNames.contains("pages"), "pages table should exist")
        assertTrue(tableNames.contains("blocks"), "blocks table should exist")
        assertTrue(tableNames.contains("favorites"), "favorites table should exist")
        assertTrue(tableNames.contains("database_views"), "database_views table should exist")
        assertTrue(tableNames.contains("sync_queue"), "sync_queue table should exist")
    }

    @Test
    @Throws(IOException::class)
    fun migration19To20_createsAllIndexes() {
        // Arrange: Create database at version 19
        helper.createDatabase(TEST_DB_NAME, 19).apply {
            close()
        }

        // Act: Run migration
        val db20 = helper.runMigrationsAndValidate(TEST_DB_NAME, 20, true)

        // Assert: Verify key indexes exist
        val indexes = getIndexNames(db20)

        // Spaces indexes
        assertTrue(indexes.contains("index_spaces_workspace_id"), "Spaces workspace_id index should exist")
        assertTrue(indexes.contains("index_spaces_workspace_id_sort_order"), "Spaces sort_order index should exist")

        // Pages indexes
        assertTrue(indexes.contains("index_pages_workspace_id"), "Pages workspace_id index should exist")
        assertTrue(indexes.contains("index_pages_space_id"), "Pages space_id index should exist")
        assertTrue(indexes.contains("index_pages_project_id"), "Pages project_id index should exist")
        assertTrue(indexes.contains("index_pages_title"), "Pages title index should exist")

        // Blocks indexes
        assertTrue(indexes.contains("index_blocks_page_id"), "Blocks page_id index should exist")
        assertTrue(indexes.contains("index_blocks_page_id_sort_order"), "Blocks page_id + sort_order index should exist")

        // Favorites indexes
        assertTrue(indexes.contains("index_favorites_workspace_id"), "Favorites workspace_id index should exist")
        assertTrue(indexes.contains("index_favorites_workspace_id_target_type_target_id"), "Favorites unique constraint index should exist")

        // Sync queue indexes
        assertTrue(indexes.contains("index_sync_queue_status_retry_count"), "Sync queue status index should exist")
    }

    @Test
    @Throws(IOException::class)
    fun migration19To20_extendsWorkspacesTable() {
        // Arrange: Create database at version 19
        helper.createDatabase(TEST_DB_NAME, 19).apply {
            close()
        }

        // Act: Run migration
        val db20 = helper.runMigrationsAndValidate(TEST_DB_NAME, 20, true)

        // Assert: Verify workspaces table has new columns
        val workspaceColumns = getColumnNames(db20, "workspaces")

        assertTrue(workspaceColumns.contains("icon"), "workspaces.icon column should exist")
        assertTrue(workspaceColumns.contains("cover_image_url"), "workspaces.cover_image_url column should exist")
    }

    @Test
    @Throws(IOException::class)
    fun migration19To20_extendsProjectsTable() {
        // Arrange: Create database at version 19 with projects table
        helper.createDatabase(TEST_DB_NAME, 19).apply {
            close()
        }

        // Act: Run migration
        val db20 = helper.runMigrationsAndValidate(TEST_DB_NAME, 20, true)

        // Assert: Verify projects table has new columns
        val projectColumns = getColumnNames(db20, "projects")

        assertTrue(projectColumns.contains("space_id"), "projects.space_id column should exist")
        assertTrue(projectColumns.contains("icon"), "projects.icon column should exist")
        assertTrue(projectColumns.contains("cover_image_url"), "projects.cover_image_url column should exist")
    }

    @Test
    @Throws(IOException::class)
    fun migration19To20_seedsDefaultSpace() {
        // Arrange: Create database at version 19 with workspace
        val workspaceId = "workspace-seed-test"
        helper.createDatabase(TEST_DB_NAME, 19).apply {
            execSQL("""
                INSERT INTO workspaces (id, name, storage_quota_gb, owner_id, created_at, is_archived)
                VALUES ('$workspaceId', 'Seed Test Workspace', 100.0, 'user-1', 1697616000000, 0)
            """)
            close()
        }

        // Act: Run migration
        val db20 = helper.runMigrationsAndValidate(TEST_DB_NAME, 20, true)

        // Assert: Verify default "Personal" space was created
        val cursor = db20.query("SELECT * FROM spaces WHERE workspace_id = ?", arrayOf(workspaceId))

        assertTrue(cursor.moveToFirst(), "Default space should be created for workspace")

        val nameIndex = cursor.getColumnIndex("name")
        val iconIndex = cursor.getColumnIndex("icon")
        val sortOrderIndex = cursor.getColumnIndex("sort_order")

        assertEquals("Personal", cursor.getString(nameIndex), "Default space should be named 'Personal'")
        assertEquals("👤", cursor.getString(iconIndex), "Default space should have person icon")
        assertEquals(0, cursor.getInt(sortOrderIndex), "Default space should have sortOrder = 0")

        cursor.close()
    }

    @Test
    @Throws(IOException::class)
    fun migration19To20_seedsMultipleWorkspaces() {
        // Arrange: Create database at version 19 with 3 workspaces
        helper.createDatabase(TEST_DB_NAME, 19).apply {
            execSQL("""
                INSERT INTO workspaces (id, name, storage_quota_gb, owner_id, created_at, is_archived)
                VALUES
                ('workspace-1', 'Workspace One', 100.0, 'user-1', 1697616000000, 0),
                ('workspace-2', 'Workspace Two', 100.0, 'user-2', 1697616000000, 0),
                ('workspace-3', 'Workspace Three', 100.0, 'user-3', 1697616000000, 0)
            """)
            close()
        }

        // Act: Run migration
        val db20 = helper.runMigrationsAndValidate(TEST_DB_NAME, 20, true)

        // Assert: Verify default "Personal" space created for all 3 workspaces
        val cursor = db20.query("SELECT COUNT(*) as count FROM spaces WHERE name = 'Personal'")
        cursor.moveToFirst()

        val count = cursor.getInt(cursor.getColumnIndex("count"))
        assertEquals(3, count, "Should create default space for all 3 workspaces")

        cursor.close()
    }

    // Helper functions

    private fun getTableNames(db: androidx.sqlite.db.SupportSQLiteDatabase): List<String> {
        val tables = mutableListOf<String>()
        val cursor = db.query("SELECT name FROM sqlite_master WHERE type='table'")

        while (cursor.moveToNext()) {
            tables.add(cursor.getString(0))
        }

        cursor.close()
        return tables
    }

    private fun getIndexNames(db: androidx.sqlite.db.SupportSQLiteDatabase): List<String> {
        val indexes = mutableListOf<String>()
        val cursor = db.query("SELECT name FROM sqlite_master WHERE type='index'")

        while (cursor.moveToNext()) {
            indexes.add(cursor.getString(0))
        }

        cursor.close()
        return indexes
    }

    private fun getColumnNames(db: androidx.sqlite.db.SupportSQLiteDatabase, tableName: String): List<String> {
        val columns = mutableListOf<String>()
        val cursor = db.query("PRAGMA table_info($tableName)")

        while (cursor.moveToNext()) {
            columns.add(cursor.getString(cursor.getColumnIndex("name")))
        }

        cursor.close()
        return columns
    }
}
