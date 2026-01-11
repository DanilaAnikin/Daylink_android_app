package com.daylink.app.data.local.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.google.firebase.crashlytics.FirebaseCrashlytics
import timber.log.Timber

/**
 * Room database migration v24 → v25: Add notification system infrastructure.
 *
 * **Feature**: 033 - Android Notifications System (Phase 1 - Setup Infrastructure)
 * **Tasks**: T002, T003
 *
 * **Changes**:
 * 1. Create notification_fts FTS5 virtual table for full-text search
 * 2. Create notification_sync_state table for offline sync tracking
 * 3. Create forwarding_status table for multi-channel forwarding tracking
 * 4. Create filtering_rules table for workspace-level filtering configuration
 * 5. Create forwarding_settings table for workspace-level forwarding configuration
 * 6. Create ai_agent_settings table for workspace-level AI agent configuration
 * 7. Add FTS5 triggers for auto-sync between notifications and notification_fts
 * 8. Add indexes for performance optimization
 *
 * **Schema Additions**:
 * - **New Table**: notification_fts (FTS5 virtual table for search)
 * - **New Table**: notification_sync_state (sync status tracking)
 * - **New Table**: forwarding_status (per-channel forwarding attempts)
 * - **New Table**: filtering_rules (workspace filtering configuration)
 * - **New Table**: forwarding_settings (workspace forwarding configuration)
 * - **New Table**: ai_agent_settings (workspace AI agent configuration)
 * - **New Triggers**: FTS5 auto-sync triggers (insert, update, delete)
 * - **New Indexes**: Composite indexes for query optimization
 *
 * **FTS5 Virtual Table**:
 * - Uses external content table pattern (content=notifications)
 * - Automatically synced via triggers on notifications table
 * - Enables fast full-text search with p99 < 500ms for 10k+ notifications
 *
 * **Sync State Table**:
 * - Tracks pending/synced/failed/abandoned status
 * - Supports exponential backoff retry (1s, 2s, 4s, 8s, 16s, 32s, 64s)
 * - Max 7 retry attempts before marking as abandoned
 *
 * **Forwarding Status Table**:
 * - Tracks forwarding attempts per channel (mobile_notification, mobile_voice, browser)
 * - Supports exponential backoff retry (1s, 2s, 4s)
 * - Max 3 retry attempts per channel
 * - Same-channel exclusion enforced in business logic
 *
 * **Filtering Rules Table**:
 * - Workspace-scoped whitelist/blacklist rules
 * - App package name filtering
 * - Text pattern filtering (case-insensitive substring)
 * - Whitelist takes precedence over blacklist
 *
 * **Forwarding Settings Table**:
 * - Workspace-scoped forwarding channel toggles
 * - At least one channel must be enabled (enforced in business logic)
 *
 * **AI Agent Settings Table**:
 * - Workspace-scoped AI processing configuration
 * - Custom system prompt (max 2000 chars)
 * - AI processing with 10s timeout
 *
 * **Error Handling**:
 * - Migration failure logged to Firebase Crashlytics
 * - Exception re-thrown to trigger Room fallback migration
 *
 * @see NotificationEntity
 * @see NotificationFtsEntity
 * @see NotificationSyncStateEntity
 * @see ForwardingStatusEntity
 * @see FilteringRulesEntity
 * @see ForwardingSettingsEntity
 * @see AIAgentSettingsEntity
 */
val MIGRATION_24_25 = object : Migration(24, 25) {
    override fun migrate(db: SupportSQLiteDatabase) {
        try {
            Timber.i("Starting migration 24 → 25: Adding notification system infrastructure")

            // Step 1: Create FTS5 virtual table for full-text search
            db.execSQL("""
                CREATE VIRTUAL TABLE IF NOT EXISTS `notification_fts` USING fts5(
                    notificationId UNINDEXED,
                    searchableContent,
                    content=notifications,
                    content_rowid=rowid
                )
            """.trimIndent())

            Timber.d("Created notification_fts FTS5 virtual table")

            // Step 2: Create FTS5 triggers for auto-sync
            db.execSQL("""
                CREATE TRIGGER IF NOT EXISTS notification_fts_insert AFTER INSERT ON notifications BEGIN
                    INSERT INTO notification_fts(rowid, notificationId, searchableContent)
                    VALUES (new.rowid, new.id, new.searchable_content);
                END
            """.trimIndent())

            db.execSQL("""
                CREATE TRIGGER IF NOT EXISTS notification_fts_delete AFTER DELETE ON notifications BEGIN
                    DELETE FROM notification_fts WHERE rowid = old.rowid;
                END
            """.trimIndent())

            db.execSQL("""
                CREATE TRIGGER IF NOT EXISTS notification_fts_update AFTER UPDATE ON notifications BEGIN
                    UPDATE notification_fts SET searchableContent = new.searchable_content WHERE rowid = new.rowid;
                END
            """.trimIndent())

            Timber.d("Created FTS5 auto-sync triggers")

            // Step 3: Create notification_sync_state table
            db.execSQL("""
                CREATE TABLE IF NOT EXISTS `notification_sync_state` (
                    `notificationId` TEXT PRIMARY KEY NOT NULL,
                    `syncStatus` TEXT NOT NULL,
                    `retryCount` INTEGER NOT NULL DEFAULT 0,
                    `lastError` TEXT,
                    `lastAttemptAt` INTEGER,
                    `syncedAt` INTEGER,
                    `nextRetryAt` INTEGER,
                    FOREIGN KEY(`notificationId`) REFERENCES `notifications`(`id`) ON DELETE CASCADE
                )
            """.trimIndent())

            db.execSQL("""
                CREATE INDEX IF NOT EXISTS `index_notification_sync_state_status_retry`
                ON `notification_sync_state` (`syncStatus`, `nextRetryAt`)
            """.trimIndent())

            Timber.d("Created notification_sync_state table")

            // Step 4: Create forwarding_status table
            db.execSQL("""
                CREATE TABLE IF NOT EXISTS `forwarding_status` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `notificationId` TEXT NOT NULL,
                    `channel` TEXT NOT NULL,
                    `status` TEXT NOT NULL,
                    `errorReason` TEXT,
                    `attemptCount` INTEGER NOT NULL DEFAULT 0,
                    `attemptedAt` INTEGER,
                    `succeededAt` INTEGER,
                    `nextRetryAt` INTEGER,
                    FOREIGN KEY(`notificationId`) REFERENCES `notifications`(`id`) ON DELETE CASCADE
                )
            """.trimIndent())

            db.execSQL("""
                CREATE INDEX IF NOT EXISTS `index_forwarding_status_notification_channel`
                ON `forwarding_status` (`notificationId`, `channel`)
            """.trimIndent())

            db.execSQL("""
                CREATE INDEX IF NOT EXISTS `index_forwarding_status_retry`
                ON `forwarding_status` (`status`, `nextRetryAt`)
            """.trimIndent())

            Timber.d("Created forwarding_status table")

            // Step 5: Create filtering_rules table
            db.execSQL("""
                CREATE TABLE IF NOT EXISTS `filtering_rules` (
                    `workspaceId` TEXT PRIMARY KEY NOT NULL,
                    `filteringEnabled` INTEGER NOT NULL DEFAULT 0,
                    `appWhitelist` TEXT NOT NULL DEFAULT '[]',
                    `appBlacklist` TEXT NOT NULL DEFAULT '[]',
                    `textWhitelist` TEXT NOT NULL DEFAULT '[]',
                    `textBlacklist` TEXT NOT NULL DEFAULT '[]',
                    `updatedAt` INTEGER NOT NULL,
                    FOREIGN KEY(`workspaceId`) REFERENCES `workspaces`(`id`) ON DELETE CASCADE
                )
            """.trimIndent())

            Timber.d("Created filtering_rules table")

            // Step 6: Create forwarding_settings table
            db.execSQL("""
                CREATE TABLE IF NOT EXISTS `forwarding_settings` (
                    `workspaceId` TEXT PRIMARY KEY NOT NULL,
                    `mobileNotificationEnabled` INTEGER NOT NULL DEFAULT 1,
                    `mobileVoiceEnabled` INTEGER NOT NULL DEFAULT 0,
                    `browserEnabled` INTEGER NOT NULL DEFAULT 0,
                    `updatedAt` INTEGER NOT NULL,
                    FOREIGN KEY(`workspaceId`) REFERENCES `workspaces`(`id`) ON DELETE CASCADE
                )
            """.trimIndent())

            Timber.d("Created forwarding_settings table")

            // Step 7: Create ai_agent_settings table
            db.execSQL("""
                CREATE TABLE IF NOT EXISTS `ai_agent_settings` (
                    `workspaceId` TEXT PRIMARY KEY NOT NULL,
                    `aiAgentEnabled` INTEGER NOT NULL DEFAULT 0,
                    `systemPrompt` TEXT NOT NULL DEFAULT '',
                    `updatedAt` INTEGER NOT NULL,
                    FOREIGN KEY(`workspaceId`) REFERENCES `workspaces`(`id`) ON DELETE CASCADE
                )
            """.trimIndent())

            Timber.d("Created ai_agent_settings table")

            // Step 8: Add lastAccessedAt column to notifications table for LRU cleanup
            db.execSQL("""
                ALTER TABLE notifications ADD COLUMN lastAccessedAt INTEGER
            """.trimIndent())

            db.execSQL("""
                CREATE INDEX IF NOT EXISTS `index_notifications_last_accessed`
                ON `notifications` (`lastAccessedAt` ASC)
            """.trimIndent())

            Timber.d("Added lastAccessedAt column and index to notifications table")

            // Step 9: Add retentionPeriodDays column to notifications table
            db.execSQL("""
                ALTER TABLE notifications ADD COLUMN retentionPeriodDays INTEGER NOT NULL DEFAULT 7
            """.trimIndent())

            Timber.d("Added retentionPeriodDays column to notifications table")

            // Log success to Crashlytics
            FirebaseCrashlytics.getInstance().apply {
                setCustomKey("migration_event", "database_migration_success")
                setCustomKey("from_version", 24)
                setCustomKey("to_version", 25)
                setCustomKey("migration_timestamp", System.currentTimeMillis())
                setCustomKey("migration_type", "notification_system_infrastructure")
            }

            Timber.i("Migration 24 → 25 completed successfully")

        } catch (e: Exception) {
            // Log failure to Crashlytics with detailed context
            Timber.e(e, "Migration 24 → 25 failed")

            FirebaseCrashlytics.getInstance().apply {
                setCustomKey("migration_event", "database_migration_failed")
                setCustomKey("from_version", 24)
                setCustomKey("to_version", 25)
                setCustomKey("migration_type", "notification_system_infrastructure")
                setCustomKey("error_message", e.message ?: "Unknown error")
                setCustomKey("error_stacktrace", e.stackTraceToString())
                recordException(e)
            }

            // Re-throw to trigger Room migration failure
            throw e
        }
    }
}

/**
 * Downgrade migration v25 → v24: Revert notification system infrastructure.
 *
 * **Purpose**: Allow downgrading app version without losing core notification data.
 *
 * **Changes**:
 * 1. Drop notification_fts FTS5 virtual table
 * 2. Drop FTS5 triggers
 * 3. Drop notification_sync_state table
 * 4. Drop forwarding_status table
 * 5. Drop filtering_rules table
 * 6. Drop forwarding_settings table
 * 7. Drop ai_agent_settings table
 * 8. Remove lastAccessedAt and retentionPeriodDays columns from notifications
 *
 * **Data Retention**:
 * - Core notifications table preserved
 * - Sync state, forwarding status, and workspace settings lost
 *
 * **Note**: Downgrade migrations are optional but recommended for rollback capability.
 */
val MIGRATION_25_24 = object : Migration(25, 24) {
    override fun migrate(db: SupportSQLiteDatabase) {
        try {
            Timber.i("Starting downgrade migration 25 → 24: Reverting notification system infrastructure")

            // Step 1: Drop FTS5 triggers
            db.execSQL("DROP TRIGGER IF EXISTS notification_fts_insert")
            db.execSQL("DROP TRIGGER IF EXISTS notification_fts_update")
            db.execSQL("DROP TRIGGER IF EXISTS notification_fts_delete")

            Timber.d("Dropped FTS5 triggers")

            // Step 2: Drop FTS5 virtual table
            db.execSQL("DROP TABLE IF EXISTS notification_fts")

            Timber.d("Dropped notification_fts table")

            // Step 3: Drop support tables
            db.execSQL("DROP TABLE IF EXISTS notification_sync_state")
            db.execSQL("DROP TABLE IF EXISTS forwarding_status")
            db.execSQL("DROP TABLE IF EXISTS filtering_rules")
            db.execSQL("DROP TABLE IF EXISTS forwarding_settings")
            db.execSQL("DROP TABLE IF EXISTS ai_agent_settings")

            Timber.d("Dropped notification system support tables")

            // Step 4: Remove added columns from notifications table (requires table recreation)
            db.execSQL("""
                CREATE TABLE IF NOT EXISTS `notifications_temp` (
                    `id` TEXT PRIMARY KEY NOT NULL,
                    `user_id` TEXT NOT NULL,
                    `workspace_id` TEXT NOT NULL,
                    `message` TEXT NOT NULL,
                    `original_message` TEXT,
                    `searchable_content` TEXT,
                    `source_app` TEXT,
                    `source_channel` TEXT NOT NULL,
                    `filtering_status` TEXT NOT NULL,
                    `filtering_reason` TEXT,
                    `ai_processing_status` TEXT NOT NULL,
                    `ai_reasoning` TEXT,
                    `forwarding_destinations` TEXT NOT NULL,
                    `forwarding_status` TEXT NOT NULL,
                    `created_at` INTEGER NOT NULL,
                    `updated_at` INTEGER NOT NULL,
                    `deleted_at` INTEGER,
                    `retention_until` INTEGER,
                    `sync_status` TEXT NOT NULL,
                    `retry_count` INTEGER NOT NULL DEFAULT 0,
                    `last_error_message` TEXT
                )
            """.trimIndent())

            db.execSQL("""
                INSERT INTO notifications_temp
                SELECT id, user_id, workspace_id, message, original_message, searchable_content,
                       source_app, source_channel, filtering_status, filtering_reason,
                       ai_processing_status, ai_reasoning, forwarding_destinations, forwarding_status,
                       created_at, updated_at, deleted_at, retention_until, sync_status,
                       retry_count, last_error_message
                FROM notifications
            """.trimIndent())

            db.execSQL("DROP TABLE notifications")
            db.execSQL("ALTER TABLE notifications_temp RENAME TO notifications")

            // Recreate indexes
            db.execSQL("""
                CREATE INDEX IF NOT EXISTS `index_notifications_workspace_created_at`
                ON `notifications` (`workspace_id`, `created_at`)
            """.trimIndent())

            db.execSQL("""
                CREATE INDEX IF NOT EXISTS `index_notifications_sync_status`
                ON `notifications` (`sync_status`)
            """.trimIndent())

            Timber.d("Removed added columns from notifications table")

            // Log success to Crashlytics
            FirebaseCrashlytics.getInstance().apply {
                setCustomKey("migration_event", "database_downgrade_success")
                setCustomKey("from_version", 25)
                setCustomKey("to_version", 24)
                setCustomKey("migration_timestamp", System.currentTimeMillis())
                setCustomKey("migration_type", "notification_system_infrastructure_downgrade")
            }

            Timber.i("Downgrade migration 25 → 24 completed successfully")

        } catch (e: Exception) {
            // Log failure to Crashlytics
            Timber.e(e, "Downgrade migration 25 → 24 failed")

            FirebaseCrashlytics.getInstance().apply {
                setCustomKey("migration_event", "database_downgrade_failed")
                setCustomKey("from_version", 25)
                setCustomKey("to_version", 24)
                setCustomKey("migration_type", "notification_system_infrastructure_downgrade")
                setCustomKey("error_message", e.message ?: "Unknown error")
                setCustomKey("error_stacktrace", e.stackTraceToString())
                recordException(e)
            }

            // Re-throw to trigger Room migration failure
            throw e
        }
    }
}
