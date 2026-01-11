package com.daylink.app.data.local.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Migrations - Room database migrations for schema changes
 *
 * MIGRATION_11_12: Adds new tables for Feature 017 (Android Native Refactoring)
 * - projects table with workspace foreign key
 * - tasks table with project and self-referential foreign keys
 * - issues table with workspace foreign key
 * - comments table with polymorphic issue/project foreign keys
 * - outbox table for offline sync pattern
 *
 * MIGRATION_14_15: Feature 019 - Add Workspace Scoping
 * - Create spaces table
 * - Add workspace_id to tasks table
 * - Add workspace_id to comments table
 * - Migrate existing data to personal workspace
 *
 * MIGRATION_15_16: Feature 019 Phase 4 (T051) - Add workspace_id to outbox
 * - Add workspace_id column to outbox table for workspace-scoped sync
 * - Create index on workspace_id for query performance
 * - Set default value to empty string for existing items
 *
 * All indexes per data-model.md specifications
 */

/**
 * MIGRATION_17_18 - Fix group_conversations schema to match GroupEntity
 *
 * Changes:
 * - Add my_role column to group_conversations table (if missing)
 * - Add last_message_preview column to group_conversations table (if missing)
 *
 * Purpose: Entity class GroupEntity expects my_role and last_message_preview columns,
 * but the actual database table is missing these columns. This migration adds them.
 *
 * Migration Strategy: ALTER TABLE to add missing columns
 */
val MIGRATION_17_18 = object : Migration(17, 18) {
    override fun migrate(database: SupportSQLiteDatabase) {
        // Check if my_role column exists, if not add it
        val hasMyRoleColumn = database.query("PRAGMA table_info(group_conversations)").use { cursor ->
            var found = false
            while (cursor.moveToNext()) {
                val columnName = cursor.getString(cursor.getColumnIndex("name"))
                if (columnName == "my_role") {
                    found = true
                    break
                }
            }
            found
        }

        if (!hasMyRoleColumn) {
            database.execSQL("""
                ALTER TABLE group_conversations ADD COLUMN my_role TEXT NOT NULL DEFAULT 'viewer'
            """.trimIndent())
        }

        // Check if last_message_preview column exists, if not add it
        val hasLastMessagePreviewColumn = database.query("PRAGMA table_info(group_conversations)").use { cursor ->
            var found = false
            while (cursor.moveToNext()) {
                val columnName = cursor.getString(cursor.getColumnIndex("name"))
                if (columnName == "last_message_preview") {
                    found = true
                    break
                }
            }
            found
        }

        if (!hasLastMessagePreviewColumn) {
            database.execSQL("""
                ALTER TABLE group_conversations ADD COLUMN last_message_preview TEXT
            """.trimIndent())
        }
    }
}

/**
 * MIGRATION_16_17 - Add workspace_switch_queue table (T081)
 *
 * Changes:
 * 1. Create workspace_switch_queue table for offline workspace/space switching
 * 2. Add indexes for timestamp (FIFO ordering) and retry_count (backoff logic)
 * 3. Add last_fetched_at column to workspaces table for cache TTL (T071)
 *
 * Purpose: Enables offline workspace/space switching with background sync when network returns.
 * Queue persists across app restarts to ensure switches are not lost.
 *
 * Migration Strategy: CREATE TABLE (new table for Phase 7)
 * - Queue items processed in FIFO order by WorkspaceSwitchSyncWorker
 * - Exponential backoff on retry: 1s, 2s, 4s, 8s, 16s (max)
 * - last_fetched_at enables 5-minute cache TTL for workspace list
 */
val MIGRATION_16_17 = object : Migration(16, 17) {
    override fun migrate(database: SupportSQLiteDatabase) {
        // Create workspace_switch_queue table
        database.execSQL("""
            CREATE TABLE IF NOT EXISTS workspace_switch_queue (
                id TEXT PRIMARY KEY NOT NULL,
                workspace_id TEXT NOT NULL,
                space_id TEXT,
                timestamp INTEGER NOT NULL,
                retry_count INTEGER NOT NULL DEFAULT 0,
                next_retry_at INTEGER NOT NULL DEFAULT 0
            )
        """.trimIndent())

        // Create indexes for queue processing
        database.execSQL("""
            CREATE INDEX IF NOT EXISTS index_workspace_switch_queue_timestamp
            ON workspace_switch_queue(timestamp)
        """.trimIndent())

        database.execSQL("""
            CREATE INDEX IF NOT EXISTS index_workspace_switch_queue_retry_count
            ON workspace_switch_queue(retry_count)
        """.trimIndent())

        // Add last_fetched_at column to workspaces table for cache TTL (T071)
        database.execSQL("""
            ALTER TABLE workspaces ADD COLUMN last_fetched_at INTEGER
        """.trimIndent())
    }
}

/**
 * MIGRATION_15_16 - Add workspace_id to outbox table (T051)
 *
 * Changes:
 * 1. Add workspace_id column to outbox table with default empty string
 * 2. Create index on workspace_id for workspace-scoped sync queries
 *
 * Purpose: Ensures offline changes are synced to correct workspace,
 * preventing cross-workspace data leakage during sync operations.
 *
 * Migration Strategy: ALTER TABLE (simple column addition)
 * - Existing outbox items get workspace_id = "" (will be filtered during sync)
 * - New outbox items will have proper workspace_id from repositories
 */
val MIGRATION_15_16 = object : Migration(15, 16) {
    override fun migrate(database: SupportSQLiteDatabase) {
        // Add workspace_id column with default value
        database.execSQL("""
            ALTER TABLE outbox ADD COLUMN workspace_id TEXT NOT NULL DEFAULT ''
        """.trimIndent())

        // Create index for workspace-scoped queries
        database.execSQL("""
            CREATE INDEX IF NOT EXISTS index_outbox_workspace_id ON outbox(workspace_id)
        """.trimIndent())
    }
}

/**
 * MIGRATION_14_15 - Add workspace scoping to all entities
 *
 * Changes:
 * 1. Create spaces table with workspace_id FK (Re-enabled in Feature 020, currently ACTIVE)
 * 2. Add workspace_id to tasks table (table recreation required)
 * 3. Add workspace_id to comments table (table recreation required)
 * 4. Migrate existing tasks/comments to personal workspace
 * 5. Create indexes for query performance
 *
 * Note: Projects and Issues already have workspace_id from Feature 018
 * Note: Spaces table was briefly deprecated (MIGRATION_18_19) but revived in Feature 020 (MIGRATION_19_20)
 *       for Notion-inspired hierarchical navigation. See inline comment for full history.
 */
val MIGRATION_14_15 = object : Migration(14, 15) {
    override fun migrate(database: SupportSQLiteDatabase) {
        /**
         * DEPRECATED TABLE: spaces (created in MIGRATION_14_15, re-enabled in MIGRATION_19_20)
         *
         * History:
         * - Created in MIGRATION_14_15 (Feature 019) for workspace organization
         * - Marked deprecated in MIGRATION_18_19 when SpaceEntity removed from @Database
         * - Re-enabled in MIGRATION_19_20 (Feature 020) for Notion-inspired hierarchical navigation
         * - Currently ACTIVE: SpaceEntity exists in AppDatabase.kt, SpaceDao provides queries
         *
         * Current Status (Feature 020):
         * - Table is ACTIVELY USED for hierarchical workspace organization
         * - SpaceEntity: /app/src/main/java/com/danila/voiceassistant/data/local/entities/SpaceEntity.kt
         * - SpaceDao: /app/src/main/java/com/danila/voiceassistant/data/local/dao/SpaceDao.kt
         * - Usage: NavigationViewModel, WorkspaceRepositoryNavigation, HamburgerMenuScreen
         * - Provides: Expandable/collapsible sidebar sections, space-scoped page navigation
         *
         * Note: Despite being marked "DEPRECATED" in earlier migrations, this table
         * was revived in Feature 020 and is now a core part of the navigation hierarchy.
         * The "deprecated" comment below is historical context only - DO NOT DELETE this table.
         */
        database.execSQL("""
            CREATE TABLE IF NOT EXISTS spaces (
                id TEXT PRIMARY KEY NOT NULL,
                workspace_id TEXT NOT NULL,
                name TEXT NOT NULL,
                icon TEXT NOT NULL,
                created_by TEXT NOT NULL,
                created_at INTEGER NOT NULL,
                updated_at INTEGER NOT NULL,
                last_synced_at INTEGER,
                FOREIGN KEY(workspace_id) REFERENCES workspaces(id) ON DELETE CASCADE
            )
        """.trimIndent())

        database.execSQL("CREATE INDEX IF NOT EXISTS index_spaces_workspace_id ON spaces(workspace_id)")
        database.execSQL("CREATE INDEX IF NOT EXISTS index_spaces_updated_at ON spaces(updated_at)")

        // Step 2: Add workspace_id to tasks table (requires table recreation)
        // Check if tasks table exists first
        val hasTasksTable = database.query("SELECT name FROM sqlite_master WHERE type='table' AND name='tasks'").use { cursor ->
            cursor.moveToFirst()
        }

        if (hasTasksTable) {
            // Get the first workspace ID from workspaces table as default
            // If no workspace exists, create a placeholder workspace for migration
            val defaultWorkspaceId = database.query("SELECT id FROM workspaces ORDER BY created_at ASC LIMIT 1").use { cursor ->
                if (cursor.moveToFirst()) {
                    cursor.getString(0)
                } else {
                    // Create a temporary default workspace if none exists
                    val tempWorkspaceId = java.util.UUID.randomUUID().toString()
                    val now = System.currentTimeMillis()
                    database.execSQL("""
                        INSERT INTO workspaces (id, name, storage_quota_gb, owner_id, created_at, is_archived)
                        VALUES ('$tempWorkspaceId', 'Personal Workspace', 100.0, 'unknown', $now, 0)
                    """.trimIndent())
                    tempWorkspaceId
                }
            }

            database.execSQL("""
                CREATE TABLE tasks_new (
                    id TEXT PRIMARY KEY NOT NULL,
                    workspace_id TEXT NOT NULL,
                    project_id TEXT NOT NULL,
                    parent_task_id TEXT,
                    title TEXT NOT NULL,
                    description TEXT,
                    status TEXT NOT NULL,
                    priority TEXT NOT NULL,
                    assignee_id TEXT,
                    due_date INTEGER,
                    estimated_hours REAL,
                    sort_order INTEGER NOT NULL,
                    created_at INTEGER NOT NULL,
                    updated_at INTEGER NOT NULL,
                    last_synced_at INTEGER,
                    FOREIGN KEY(workspace_id) REFERENCES workspaces(id) ON DELETE CASCADE,
                    FOREIGN KEY(project_id) REFERENCES projects(id) ON DELETE CASCADE,
                    FOREIGN KEY(parent_task_id) REFERENCES tasks(id) ON DELETE SET NULL
                )
            """.trimIndent())

            // Migrate existing tasks - assign all to default workspace
            database.execSQL("""
                INSERT INTO tasks_new (id, workspace_id, project_id, parent_task_id, title, description, status, priority, assignee_id, due_date, estimated_hours, sort_order, created_at, updated_at, last_synced_at)
                SELECT id, '$defaultWorkspaceId', project_id, parent_task_id, title, description, status, priority, assignee_id, due_date, estimated_hours, sort_order, created_at, updated_at, last_synced_at
                FROM tasks
            """.trimIndent())

            database.execSQL("DROP TABLE tasks")
            database.execSQL("ALTER TABLE tasks_new RENAME TO tasks")
            database.execSQL("CREATE INDEX IF NOT EXISTS index_tasks_workspace_id ON tasks(workspace_id)")
            database.execSQL("CREATE INDEX IF NOT EXISTS index_tasks_project_id ON tasks(project_id)")
            database.execSQL("CREATE INDEX IF NOT EXISTS index_tasks_parent_task_id ON tasks(parent_task_id)")
            database.execSQL("CREATE INDEX IF NOT EXISTS index_tasks_assignee_id ON tasks(assignee_id)")
            database.execSQL("CREATE INDEX IF NOT EXISTS index_tasks_status ON tasks(status)")
            database.execSQL("CREATE INDEX IF NOT EXISTS index_tasks_sort_order ON tasks(sort_order)")
            database.execSQL("CREATE INDEX IF NOT EXISTS index_tasks_due_date ON tasks(due_date)")
        } else {
            // No tasks table exists - create it with workspace_id from scratch
            // Ensure at least one workspace exists for the foreign key constraint
            database.query("SELECT id FROM workspaces ORDER BY created_at ASC LIMIT 1").use { cursor ->
                if (!cursor.moveToFirst()) {
                    // Create a temporary default workspace if none exists
                    val tempWorkspaceId = java.util.UUID.randomUUID().toString()
                    val now = System.currentTimeMillis()
                    database.execSQL("""
                        INSERT INTO workspaces (id, name, storage_quota_gb, owner_id, created_at, is_archived)
                        VALUES ('$tempWorkspaceId', 'Personal Workspace', 100.0, 'unknown', $now, 0)
                    """.trimIndent())
                }
            }

            database.execSQL("""
                CREATE TABLE tasks (
                    id TEXT PRIMARY KEY NOT NULL,
                    workspace_id TEXT NOT NULL,
                    project_id TEXT NOT NULL,
                    parent_task_id TEXT,
                    title TEXT NOT NULL,
                    description TEXT,
                    status TEXT NOT NULL,
                    priority TEXT NOT NULL,
                    assignee_id TEXT,
                    due_date INTEGER,
                    estimated_hours REAL,
                    sort_order INTEGER NOT NULL,
                    created_at INTEGER NOT NULL,
                    updated_at INTEGER NOT NULL,
                    last_synced_at INTEGER,
                    FOREIGN KEY(workspace_id) REFERENCES workspaces(id) ON DELETE CASCADE,
                    FOREIGN KEY(project_id) REFERENCES projects(id) ON DELETE CASCADE,
                    FOREIGN KEY(parent_task_id) REFERENCES tasks(id) ON DELETE SET NULL
                )
            """.trimIndent())

            database.execSQL("CREATE INDEX IF NOT EXISTS index_tasks_workspace_id ON tasks(workspace_id)")
            database.execSQL("CREATE INDEX IF NOT EXISTS index_tasks_project_id ON tasks(project_id)")
            database.execSQL("CREATE INDEX IF NOT EXISTS index_tasks_parent_task_id ON tasks(parent_task_id)")
            database.execSQL("CREATE INDEX IF NOT EXISTS index_tasks_assignee_id ON tasks(assignee_id)")
            database.execSQL("CREATE INDEX IF NOT EXISTS index_tasks_status ON tasks(status)")
            database.execSQL("CREATE INDEX IF NOT EXISTS index_tasks_sort_order ON tasks(sort_order)")
            database.execSQL("CREATE INDEX IF NOT EXISTS index_tasks_due_date ON tasks(due_date)")
        }

        // Step 3: Add workspace_id to comments table (same pattern as tasks)
        // Check if comments table exists first
        val hasCommentsTable = database.query("SELECT name FROM sqlite_master WHERE type='table' AND name='comments'").use { cursor ->
            cursor.moveToFirst()
        }

        if (hasCommentsTable) {
            // Get workspace ID for comments migration
            val commentsWorkspaceId = database.query("SELECT id FROM workspaces ORDER BY created_at ASC LIMIT 1").use { cursor ->
                if (cursor.moveToFirst()) {
                    cursor.getString(0)
                } else {
                    // This should never happen as we created workspace above, but handle it anyway
                    val tempWorkspaceId = java.util.UUID.randomUUID().toString()
                    val now = System.currentTimeMillis()
                    database.execSQL("""
                        INSERT INTO workspaces (id, name, storage_quota_gb, owner_id, created_at, is_archived)
                        VALUES ('$tempWorkspaceId', 'Personal Workspace', 100.0, 'unknown', $now, 0)
                    """.trimIndent())
                    tempWorkspaceId
                }
            }

            database.execSQL("""
                CREATE TABLE comments_new (
                    id TEXT PRIMARY KEY NOT NULL,
                    workspace_id TEXT NOT NULL,
                    issue_id TEXT,
                    project_id TEXT,
                    user_id TEXT NOT NULL,
                    content TEXT NOT NULL,
                    mentions TEXT NOT NULL,
                    created_at INTEGER NOT NULL,
                    updated_at INTEGER NOT NULL,
                    FOREIGN KEY(workspace_id) REFERENCES workspaces(id) ON DELETE CASCADE,
                    FOREIGN KEY(issue_id) REFERENCES issues(id) ON DELETE CASCADE,
                    FOREIGN KEY(project_id) REFERENCES projects(id) ON DELETE CASCADE
                )
            """.trimIndent())

            database.execSQL("""
                INSERT INTO comments_new (id, workspace_id, issue_id, project_id, user_id, content, mentions, created_at, updated_at)
                SELECT id, '$commentsWorkspaceId', issue_id, project_id, user_id, content, mentions, created_at, updated_at
                FROM comments
            """.trimIndent())

            database.execSQL("DROP TABLE comments")
            database.execSQL("ALTER TABLE comments_new RENAME TO comments")
            database.execSQL("CREATE INDEX IF NOT EXISTS index_comments_workspace_id ON comments(workspace_id)")
            database.execSQL("CREATE INDEX IF NOT EXISTS index_comments_issue_id ON comments(issue_id)")
            database.execSQL("CREATE INDEX IF NOT EXISTS index_comments_project_id ON comments(project_id)")
            database.execSQL("CREATE INDEX IF NOT EXISTS index_comments_user_id ON comments(user_id)")
            database.execSQL("CREATE INDEX IF NOT EXISTS index_comments_created_at ON comments(created_at)")
        } else {
            // No comments table exists - create it with workspace_id from scratch
            database.execSQL("""
                CREATE TABLE comments (
                    id TEXT PRIMARY KEY NOT NULL,
                    workspace_id TEXT NOT NULL,
                    issue_id TEXT,
                    project_id TEXT,
                    user_id TEXT NOT NULL,
                    content TEXT NOT NULL,
                    mentions TEXT NOT NULL,
                    created_at INTEGER NOT NULL,
                    updated_at INTEGER NOT NULL,
                    FOREIGN KEY(workspace_id) REFERENCES workspaces(id) ON DELETE CASCADE,
                    FOREIGN KEY(issue_id) REFERENCES issues(id) ON DELETE CASCADE,
                    FOREIGN KEY(project_id) REFERENCES projects(id) ON DELETE CASCADE
                )
            """.trimIndent())

            database.execSQL("CREATE INDEX IF NOT EXISTS index_comments_workspace_id ON comments(workspace_id)")
            database.execSQL("CREATE INDEX IF NOT EXISTS index_comments_issue_id ON comments(issue_id)")
            database.execSQL("CREATE INDEX IF NOT EXISTS index_comments_project_id ON comments(project_id)")
            database.execSQL("CREATE INDEX IF NOT EXISTS index_comments_user_id ON comments(user_id)")
            database.execSQL("CREATE INDEX IF NOT EXISTS index_comments_created_at ON comments(created_at)")
        }
    }
}

val MIGRATION_11_12 = object : Migration(11, 12) {
    override fun migrate(db: SupportSQLiteDatabase) {
        // ====================================================================
        // Create projects table
        // ====================================================================
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS `projects` (
                `id` TEXT NOT NULL,
                `workspace_id` TEXT NOT NULL,
                `title` TEXT NOT NULL,
                `description` TEXT,
                `status` TEXT NOT NULL,
                `priority` TEXT NOT NULL,
                `progress` INTEGER NOT NULL,
                `created_by_user_id` TEXT NOT NULL,
                `created_at` INTEGER NOT NULL,
                `updated_at` INTEGER NOT NULL,
                `last_synced_at` INTEGER,
                PRIMARY KEY(`id`),
                FOREIGN KEY(`workspace_id`) REFERENCES `workspace_conversations`(`id`) ON DELETE CASCADE
            )
        """)

        // Create indexes for projects
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_projects_workspace_id` ON `projects` (`workspace_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_projects_status` ON `projects` (`status`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_projects_priority` ON `projects` (`priority`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_projects_updated_at` ON `projects` (`updated_at`)")

        // ====================================================================
        // Create tasks table
        // NOTE: workspace_id will be added in MIGRATION_14_15 with proper FK
        // ====================================================================
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS `tasks` (
                `id` TEXT NOT NULL,
                `project_id` TEXT NOT NULL,
                `parent_task_id` TEXT,
                `title` TEXT NOT NULL,
                `description` TEXT,
                `status` TEXT NOT NULL,
                `priority` TEXT NOT NULL,
                `assignee_id` TEXT,
                `due_date` INTEGER,
                `estimated_hours` REAL,
                `sort_order` INTEGER NOT NULL,
                `created_at` INTEGER NOT NULL,
                `updated_at` INTEGER NOT NULL,
                `last_synced_at` INTEGER,
                PRIMARY KEY(`id`),
                FOREIGN KEY(`project_id`) REFERENCES `projects`(`id`) ON DELETE CASCADE,
                FOREIGN KEY(`parent_task_id`) REFERENCES `tasks`(`id`) ON DELETE SET NULL
            )
        """)

        // Create indexes for tasks
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_tasks_project_id` ON `tasks` (`project_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_tasks_parent_task_id` ON `tasks` (`parent_task_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_tasks_assignee_id` ON `tasks` (`assignee_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_tasks_status` ON `tasks` (`status`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_tasks_sort_order` ON `tasks` (`sort_order`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_tasks_due_date` ON `tasks` (`due_date`)")

        // ====================================================================
        // Create issues table
        // ====================================================================
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS `issues` (
                `id` TEXT NOT NULL,
                `workspace_id` TEXT NOT NULL,
                `title` TEXT NOT NULL,
                `description` TEXT,
                `status` TEXT NOT NULL,
                `severity` TEXT NOT NULL,
                `impact` TEXT NOT NULL,
                `queue` TEXT NOT NULL,
                `assignee_id` TEXT,
                `created_by_user_id` TEXT NOT NULL,
                `task_id` TEXT,
                `created_at` INTEGER NOT NULL,
                `updated_at` INTEGER NOT NULL,
                PRIMARY KEY(`id`),
                FOREIGN KEY(`workspace_id`) REFERENCES `workspace_conversations`(`id`) ON DELETE CASCADE
            )
        """)

        // Create indexes for issues
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_issues_workspace_id` ON `issues` (`workspace_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_issues_status` ON `issues` (`status`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_issues_severity` ON `issues` (`severity`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_issues_impact` ON `issues` (`impact`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_issues_queue` ON `issues` (`queue`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_issues_assignee_id` ON `issues` (`assignee_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_issues_created_at` ON `issues` (`created_at`)")

        // ====================================================================
        // Create comments table
        // ====================================================================
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS `comments` (
                `id` TEXT NOT NULL,
                `issue_id` TEXT,
                `project_id` TEXT,
                `user_id` TEXT NOT NULL,
                `content` TEXT NOT NULL,
                `mentions` TEXT NOT NULL,
                `created_at` INTEGER NOT NULL,
                `updated_at` INTEGER NOT NULL,
                PRIMARY KEY(`id`),
                FOREIGN KEY(`issue_id`) REFERENCES `issues`(`id`) ON DELETE CASCADE,
                FOREIGN KEY(`project_id`) REFERENCES `projects`(`id`) ON DELETE CASCADE
            )
        """)

        // Create indexes for comments
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_comments_issue_id` ON `comments` (`issue_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_comments_project_id` ON `comments` (`project_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_comments_user_id` ON `comments` (`user_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_comments_created_at` ON `comments` (`created_at`)")

        // ====================================================================
        // Create outbox table (offline sync pattern)
        // ====================================================================
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS `outbox` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `entity_type` TEXT NOT NULL,
                `entity_id` TEXT NOT NULL,
                `operation` TEXT NOT NULL,
                `payload` TEXT NOT NULL,
                `retry_count` INTEGER NOT NULL,
                `status` TEXT NOT NULL,
                `created_at` INTEGER NOT NULL,
                `last_retry_at` INTEGER
            )
        """)

        // Create indexes for outbox
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_outbox_status` ON `outbox` (`status`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_outbox_entity_type` ON `outbox` (`entity_type`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_outbox_retry_count` ON `outbox` (`retry_count`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_outbox_created_at` ON `outbox` (`created_at`)")
    }
}

/**
 * MIGRATION_18_19 - Remove SpaceEntity from database schema
 *
 * Changes:
 * - No database schema changes (SpaceEntity already removed from @Database entities list)
 * - This migration only updates the schema hash to match the new entity configuration
 * - Spaces are now UI-only labels ("Personal"/"Work"), not database entities
 *
 * Note: This is a no-op migration that exists solely to update Room's schema version
 * after removing SpaceEntity from the entities list in AppDatabase.kt
 */
val MIGRATION_18_19 = object : Migration(18, 19) {
    override fun migrate(database: SupportSQLiteDatabase) {
        // No-op migration - SpaceEntity was removed from @Database annotation
        // but the spaces table created in MIGRATION_14_15 remains for backward compatibility
        // The app no longer uses this table - spaces are now hardcoded UI sections
    }
}

/**
 * MIGRATION_19_20 - Add Feature 020 tables (Notion-Inspired UI Refactoring)
 *
 * Changes:
 * 1. Re-create spaces table (SpaceEntity re-added to @Database for Feature 020)
 * 2. Create pages table for block-based content
 * 3. Create blocks table for individual content units
 * 4. Create favorites table for quick access shortcuts
 * 5. Create database_views table for configurable views
 * 6. Create sync_queue table for offline sync (outbox pattern)
 *
 * Purpose: Feature 020 adds comprehensive Notion-style hierarchical navigation,
 * block-based editing, favorites, and offline sync capabilities.
 *
 * Migration Strategy: CREATE TABLE for all new Feature 020 entities
 */
val MIGRATION_19_20 = object : Migration(19, 20) {
    override fun migrate(database: SupportSQLiteDatabase) {
        // 1. Create spaces table (re-added for Feature 020)
        database.execSQL("""
            CREATE TABLE IF NOT EXISTS `spaces` (
                `id` TEXT PRIMARY KEY NOT NULL,
                `workspace_id` TEXT NOT NULL,
                `name` TEXT NOT NULL,
                `icon` TEXT,
                `sort_order` INTEGER NOT NULL,
                `is_expanded` INTEGER NOT NULL DEFAULT 1,
                `created_at` INTEGER NOT NULL,
                `updated_at` INTEGER NOT NULL,
                `sync_status` TEXT NOT NULL,
                FOREIGN KEY(`workspace_id`) REFERENCES `workspaces`(`id`) ON DELETE CASCADE
            )
        """.trimIndent())
        database.execSQL("CREATE INDEX IF NOT EXISTS `index_spaces_workspace_id` ON `spaces`(`workspace_id`)")
        database.execSQL("CREATE INDEX IF NOT EXISTS `index_spaces_workspace_id_sort_order` ON `spaces`(`workspace_id`, `sort_order`)")

        // 2. Create pages table
        database.execSQL("""
            CREATE TABLE IF NOT EXISTS `pages` (
                `id` TEXT PRIMARY KEY NOT NULL,
                `workspace_id` TEXT NOT NULL,
                `space_id` TEXT,
                `project_id` TEXT,
                `parent_page_id` TEXT,
                `title` TEXT NOT NULL,
                `icon` TEXT,
                `cover_image_url` TEXT,
                `nesting_level` INTEGER NOT NULL,
                `is_favorite` INTEGER NOT NULL DEFAULT 0,
                `created_at` INTEGER NOT NULL,
                `updated_at` INTEGER NOT NULL,
                `sync_status` TEXT NOT NULL,
                `encryptedContent` BLOB,
                FOREIGN KEY(`workspace_id`) REFERENCES `workspaces`(`id`) ON DELETE CASCADE,
                FOREIGN KEY(`space_id`) REFERENCES `spaces`(`id`) ON DELETE CASCADE,
                FOREIGN KEY(`project_id`) REFERENCES `projects`(`id`) ON DELETE CASCADE,
                FOREIGN KEY(`parent_page_id`) REFERENCES `pages`(`id`) ON DELETE CASCADE
            )
        """.trimIndent())
        database.execSQL("CREATE INDEX IF NOT EXISTS `index_pages_workspace_id` ON `pages`(`workspace_id`)")
        database.execSQL("CREATE INDEX IF NOT EXISTS `index_pages_space_id` ON `pages`(`space_id`)")
        database.execSQL("CREATE INDEX IF NOT EXISTS `index_pages_project_id` ON `pages`(`project_id`)")
        database.execSQL("CREATE INDEX IF NOT EXISTS `index_pages_parent_page_id` ON `pages`(`parent_page_id`)")
        database.execSQL("CREATE INDEX IF NOT EXISTS `index_pages_workspace_id_updated_at` ON `pages`(`workspace_id`, `updated_at`)")
        database.execSQL("CREATE INDEX IF NOT EXISTS `index_pages_workspace_id_is_favorite` ON `pages`(`workspace_id`, `is_favorite`)")
        database.execSQL("CREATE INDEX IF NOT EXISTS `index_pages_title` ON `pages`(`title`)")

        // 3. Create blocks table
        database.execSQL("""
            CREATE TABLE IF NOT EXISTS `blocks` (
                `id` TEXT PRIMARY KEY NOT NULL,
                `page_id` TEXT NOT NULL,
                `type` TEXT NOT NULL,
                `content` TEXT NOT NULL,
                `sort_order` INTEGER NOT NULL,
                `formatting` TEXT,
                `metadata` TEXT,
                `created_at` INTEGER NOT NULL,
                `updated_at` INTEGER NOT NULL,
                FOREIGN KEY(`page_id`) REFERENCES `pages`(`id`) ON DELETE CASCADE
            )
        """.trimIndent())
        database.execSQL("CREATE INDEX IF NOT EXISTS `index_blocks_page_id` ON `blocks`(`page_id`)")
        database.execSQL("CREATE INDEX IF NOT EXISTS `index_blocks_page_id_sort_order` ON `blocks`(`page_id`, `sort_order`)")
        database.execSQL("CREATE INDEX IF NOT EXISTS `index_blocks_type` ON `blocks`(`type`)")
        database.execSQL("CREATE INDEX IF NOT EXISTS `index_blocks_updated_at` ON `blocks`(`updated_at`)")

        // 4. Create favorites table
        database.execSQL("""
            CREATE TABLE IF NOT EXISTS `favorites` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `workspace_id` TEXT NOT NULL,
                `target_type` TEXT NOT NULL,
                `target_id` TEXT NOT NULL,
                `sort_order` INTEGER NOT NULL,
                `added_at` INTEGER NOT NULL,
                FOREIGN KEY(`workspace_id`) REFERENCES `workspaces`(`id`) ON DELETE CASCADE
            )
        """.trimIndent())
        database.execSQL("CREATE INDEX IF NOT EXISTS `index_favorites_workspace_id` ON `favorites`(`workspace_id`)")
        database.execSQL("CREATE INDEX IF NOT EXISTS `index_favorites_workspace_id_sort_order` ON `favorites`(`workspace_id`, `sort_order`)")
        database.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_favorites_workspace_id_target_type_target_id` ON `favorites`(`workspace_id`, `target_type`, `target_id`)")

        // 5. Create database_views table
        database.execSQL("""
            CREATE TABLE IF NOT EXISTS `database_views` (
                `id` TEXT PRIMARY KEY NOT NULL,
                `page_id` TEXT,
                `project_id` TEXT,
                `view_type` TEXT NOT NULL,
                `filters` TEXT,
                `sorts` TEXT,
                `visible_columns` TEXT,
                `group_by` TEXT,
                `created_at` INTEGER NOT NULL,
                `updated_at` INTEGER NOT NULL,
                FOREIGN KEY(`page_id`) REFERENCES `pages`(`id`) ON DELETE CASCADE,
                FOREIGN KEY(`project_id`) REFERENCES `projects`(`id`) ON DELETE CASCADE
            )
        """.trimIndent())
        database.execSQL("CREATE INDEX IF NOT EXISTS `index_database_views_page_id` ON `database_views`(`page_id`)")
        database.execSQL("CREATE INDEX IF NOT EXISTS `index_database_views_project_id` ON `database_views`(`project_id`)")

        // 6. Create sync_queue table
        database.execSQL("""
            CREATE TABLE IF NOT EXISTS `sync_queue` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `entity_type` TEXT NOT NULL,
                `entity_id` TEXT NOT NULL,
                `operation` TEXT NOT NULL,
                `payload` TEXT NOT NULL,
                `timestamp` INTEGER NOT NULL,
                `retry_count` INTEGER NOT NULL DEFAULT 0,
                `status` TEXT NOT NULL,
                `error_message` TEXT
            )
        """.trimIndent())
        database.execSQL("CREATE INDEX IF NOT EXISTS `index_sync_queue_status_retry_count` ON `sync_queue`(`status`, `retry_count`)")
        database.execSQL("CREATE INDEX IF NOT EXISTS `index_sync_queue_entity_type` ON `sync_queue`(`entity_type`)")
        database.execSQL("CREATE INDEX IF NOT EXISTS `index_sync_queue_timestamp` ON `sync_queue`(`timestamp`)")
    }
}

/**
 * MIGRATION_20_21 - Add migration_state table for Feature 029 (Android OIDC Authentication)
 *
 * Changes:
 * 1. Create migration_state table to track WebView-to-OIDC migration progress
 *
 * Purpose: Tracks whether user has seen migration message and completed OIDC re-authentication
 * after upgrading from WebView-based authentication to AppAuth OIDC flow.
 *
 * Migration Strategy: CREATE TABLE (new table for migration tracking)
 *
 * Feature: 029-android-oidc-authentication
 * Reference: specs/029-android-oidc-authentication/data-model.md
 */
val MIGRATION_20_21 = object : Migration(20, 21) {
    override fun migrate(database: SupportSQLiteDatabase) {
        // Create migration_state table
        database.execSQL("""
            CREATE TABLE IF NOT EXISTS migration_state (
                id TEXT PRIMARY KEY NOT NULL,
                migration_shown INTEGER NOT NULL DEFAULT 0,
                migration_completed_at INTEGER,
                webview_token_cleared INTEGER NOT NULL DEFAULT 0,
                created_at INTEGER NOT NULL
            )
        """.trimIndent())
    }
}

/**
 * MIGRATION_21_22 - Convert user IDs from INTEGER to TEXT (UUID support)
 *
 * Changes:
 * 1. Convert chat_users.id from INTEGER to TEXT (UUID string)
 * 2. Convert direct_conversations.participant1_id and participant2_id from INTEGER to TEXT
 * 3. Convert chat_messages.sender_id from INTEGER to TEXT
 * 4. Convert unread_status.user_id from INTEGER to TEXT (composite PRIMARY KEY)
 * 5. Convert outbox_messages.target_user_id from INTEGER to TEXT
 * 6. Convert group_memberships.user_id from INTEGER to TEXT (composite PRIMARY KEY)
 *
 * Purpose: Backend now returns UUID strings for all user IDs (Feature 025), Android app
 * must support String user IDs instead of Integer for all chat and messaging functionality.
 *
 * Migration Strategy:
 * - CREATE new tables with TEXT user_id columns
 * - COPY data from old tables (converting INTEGER to TEXT)
 * - DROP old tables
 * - RENAME new tables to original names
 * - RECREATE all indexes and foreign keys
 *
 * Note: This is a destructive migration that clears user data because backend user IDs
 * have changed from integers to UUIDs. Apps will need to re-sync from backend.
 */
val MIGRATION_21_22 = object : Migration(21, 22) {
    override fun migrate(database: SupportSQLiteDatabase) {
        // IMPORTANT: Handle legacy chat_messages table conflict
        // There are TWO entities using "chat_messages":
        // 1. OLD: com.daylink.app.data.ChatMessage (voice assistant)
        // 2. NEW: com.daylink.app.data.chat.ChatMessage (chat threading)
        // Solution: Rename old table, then create new one

        // Rename old chat_messages to legacy_chat_messages to preserve voice assistant data
        database.execSQL("ALTER TABLE chat_messages RENAME TO legacy_chat_messages")

        // 1. Migrate chat_users table (id: INTEGER -> TEXT)
        database.execSQL("""
            CREATE TABLE IF NOT EXISTS chat_users_new (
                id TEXT PRIMARY KEY NOT NULL,
                username TEXT NOT NULL,
                email TEXT NOT NULL,
                firstName TEXT,
                lastName TEXT,
                displayName TEXT,
                avatarUrl TEXT,
                createdAt INTEGER NOT NULL,
                updatedAt INTEGER NOT NULL
            )
        """.trimIndent())
        // Clear old data - UUIDs are different from integer IDs, data must be re-synced
        database.execSQL("DROP TABLE IF EXISTS chat_users")
        database.execSQL("ALTER TABLE chat_users_new RENAME TO chat_users")

        // 2. Migrate direct_conversations table (participant1_id, participant2_id: INTEGER -> TEXT)
        database.execSQL("""
            CREATE TABLE IF NOT EXISTS direct_conversations_new (
                id TEXT PRIMARY KEY NOT NULL,
                participant1_id TEXT NOT NULL,
                participant2_id TEXT NOT NULL,
                created_at INTEGER NOT NULL,
                last_message_at INTEGER,
                last_message_preview TEXT
            )
        """.trimIndent())
        database.execSQL("DROP TABLE IF EXISTS direct_conversations")
        database.execSQL("ALTER TABLE direct_conversations_new RENAME TO direct_conversations")
        database.execSQL("CREATE INDEX IF NOT EXISTS index_direct_conversations_participant1_id ON direct_conversations(participant1_id)")
        database.execSQL("CREATE INDEX IF NOT EXISTS index_direct_conversations_participant2_id ON direct_conversations(participant2_id)")

        // 3. Create NEW chat_messages table for chat threading (old table already renamed to legacy_chat_messages)
        database.execSQL("""
            CREATE TABLE IF NOT EXISTS chat_messages (
                id TEXT PRIMARY KEY NOT NULL,
                conversation_id TEXT,
                workspace_id TEXT,
                sender_id TEXT NOT NULL,
                body TEXT NOT NULL,
                timestamp INTEGER NOT NULL,
                is_from_me INTEGER NOT NULL,
                sync_status TEXT NOT NULL,
                has_mentions INTEGER NOT NULL
            )
        """.trimIndent())
        database.execSQL("CREATE INDEX IF NOT EXISTS index_chat_messages_conversation_id ON chat_messages(conversation_id)")
        database.execSQL("CREATE INDEX IF NOT EXISTS index_chat_messages_workspace_id ON chat_messages(workspace_id)")
        database.execSQL("CREATE INDEX IF NOT EXISTS index_chat_messages_timestamp ON chat_messages(timestamp)")

        // 4. Migrate unread_status table (user_id: INTEGER -> TEXT, composite PK)
        database.execSQL("""
            CREATE TABLE IF NOT EXISTS unread_status_new (
                conversation_id TEXT NOT NULL,
                user_id TEXT NOT NULL,
                unread_count INTEGER NOT NULL DEFAULT 0,
                last_read_message_id TEXT,
                PRIMARY KEY(conversation_id, user_id)
            )
        """.trimIndent())
        database.execSQL("DROP TABLE IF EXISTS unread_status")
        database.execSQL("ALTER TABLE unread_status_new RENAME TO unread_status")
        database.execSQL("CREATE INDEX IF NOT EXISTS index_unread_status_user_id ON unread_status(user_id)")

        // 5. Migrate outbox_messages table (target_user_id: INTEGER -> TEXT)
        database.execSQL("""
            CREATE TABLE IF NOT EXISTS outbox_messages_new (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                operation_type TEXT NOT NULL,
                request_data TEXT NOT NULL,
                target_user_id TEXT,
                created_at INTEGER NOT NULL,
                retry_count INTEGER NOT NULL DEFAULT 0
            )
        """.trimIndent())
        database.execSQL("DROP TABLE IF EXISTS outbox_messages")
        database.execSQL("ALTER TABLE outbox_messages_new RENAME TO outbox_messages")

        // 6. Migrate group_memberships table (user_id: INTEGER -> TEXT, composite PK)
        database.execSQL("""
            CREATE TABLE IF NOT EXISTS group_memberships_new (
                group_id TEXT NOT NULL,
                user_id TEXT NOT NULL,
                role TEXT NOT NULL,
                joined_at INTEGER NOT NULL,
                PRIMARY KEY(group_id, user_id)
            )
        """.trimIndent())
        database.execSQL("DROP TABLE IF EXISTS group_memberships")
        database.execSQL("ALTER TABLE group_memberships_new RENAME TO group_memberships")
        database.execSQL("CREATE INDEX IF NOT EXISTS index_group_memberships_group_id ON group_memberships(group_id)")
        database.execSQL("CREATE INDEX IF NOT EXISTS index_group_memberships_user_id ON group_memberships(user_id)")
    }
}

/**
 * MIGRATION_22_23: Feature 030 - Notifications System (User Story 3: Android Notification Capture)
 * 
 * Adds captured_notifications table for offline queue of Android notifications
 * waiting for sync to backend API.
 * 
 * Schema:
 * - id: Auto-increment primary key
 * - app_name: Package name of notification source app
 * - message: Notification content (max 50,000 chars per backend limit)
 * - timestamp: When notification was posted to Android status bar
 * - workspace_id: Personal workspace UUID (null until synced)
 * - sync_status: 'pending', 'synced', 'failed'
 * - created_at: When notification was captured by listener
 * 
 * Indexes:
 * - sync_status: For efficient getPendingSync() queries
 * - timestamp: For chronological ordering
 * - created_at: For retention policy enforcement
 */
val MIGRATION_22_23 = object : Migration(22, 23) {
    override fun migrate(database: SupportSQLiteDatabase) {
        // Create captured_notifications table
        database.execSQL("""
            CREATE TABLE IF NOT EXISTS captured_notifications (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                app_name TEXT NOT NULL,
                message TEXT NOT NULL,
                timestamp INTEGER NOT NULL,
                workspace_id TEXT,
                sync_status TEXT NOT NULL,
                created_at INTEGER NOT NULL
            )
        """.trimIndent())
        
        // Create indexes for efficient queries
        database.execSQL("""
            CREATE INDEX IF NOT EXISTS index_captured_notifications_sync_status
            ON captured_notifications(sync_status)
        """.trimIndent())
        
        database.execSQL("""
            CREATE INDEX IF NOT EXISTS index_captured_notifications_timestamp
            ON captured_notifications(timestamp)
        """.trimIndent())
        
        database.execSQL("""
            CREATE INDEX IF NOT EXISTS index_captured_notifications_created_at
            ON captured_notifications(created_at)
        """.trimIndent())
    }
}
