package com.daylink.app.data.local.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.google.firebase.crashlytics.FirebaseCrashlytics
import timber.log.Timber

/**
 * Room database migration v42 → v43: Add Chat tables for Feature 096: Android Chat Frontend
 *
 * **Purpose**: Add Matrix-based chat system with workspace scope and offline-first architecture.
 *
 * **Changes**:
 * 1. Create chat_rooms table for Matrix chat rooms
 * 2. Create chat_messages table for message storage
 * 3. Create chat_outbox table for reliable message delivery queue
 * 4. Create room_memberships table for room member tracking
 * 5. Create chat_unread_status table for read receipts
 * 6. Create matrix_credentials table for Matrix session state
 * 7. Create space_associations table for multi-space room membership
 *
 * **Schema Details**:
 * - All UUIDs stored as TEXT (String)
 * - All timestamps stored as INTEGER (Long, milliseconds since epoch)
 * - Foreign keys with CASCADE or SET NULL for referential integrity
 * - Compound indexes for efficient sorting and filtering
 * - Unique indexes for Matrix identifiers
 *
 * **Feature**: Android Chat Frontend (Feature 096)
 */
val MIGRATION_42_43 = object : Migration(42, 43) {
    override fun migrate(db: SupportSQLiteDatabase) {
        try {
            Timber.i("Starting migration 42 → 43: Adding chat tables for Android Chat Frontend")

            // 1. Create chat_rooms table
            db.execSQL("""
                CREATE TABLE IF NOT EXISTS `chat_rooms` (
                    `id` TEXT NOT NULL PRIMARY KEY,
                    `matrix_room_id` TEXT NOT NULL,
                    `workspace_id` TEXT NOT NULL,
                    `space_id` TEXT,
                    `name` TEXT NOT NULL,
                    `topic` TEXT,
                    `room_type` TEXT NOT NULL,
                    `member_count` INTEGER NOT NULL DEFAULT 0,
                    `unread_count` INTEGER NOT NULL DEFAULT 0,
                    `last_activity` INTEGER NOT NULL,
                    `last_message_preview` TEXT,
                    `created_at` INTEGER NOT NULL,
                    `updated_at` INTEGER NOT NULL,
                    `last_synced_at` INTEGER,
                    FOREIGN KEY(`workspace_id`) REFERENCES `workspaces`(`id`) ON DELETE CASCADE,
                    FOREIGN KEY(`space_id`) REFERENCES `spaces`(`id`) ON DELETE SET NULL
                )
            """.trimIndent())

            db.execSQL("CREATE INDEX IF NOT EXISTS `index_chat_rooms_workspace_id` ON `chat_rooms` (`workspace_id`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_chat_rooms_space_id` ON `chat_rooms` (`space_id`)")
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_chat_rooms_matrix_room_id` ON `chat_rooms` (`matrix_room_id`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_chat_rooms_workspace_id_last_activity` ON `chat_rooms` (`workspace_id`, `last_activity`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_chat_rooms_workspace_id_unread_count` ON `chat_rooms` (`workspace_id`, `unread_count`)")

            Timber.d("Created chat_rooms table with 5 indexes")

            // 2. Create matrix_chat_messages table
            db.execSQL("""
                CREATE TABLE IF NOT EXISTS `matrix_chat_messages` (
                    `id` TEXT NOT NULL PRIMARY KEY,
                    `matrix_event_id` TEXT NOT NULL,
                    `room_id` TEXT NOT NULL,
                    `sender_matrix_id` TEXT NOT NULL,
                    `sender_display_name` TEXT NOT NULL,
                    `sender_avatar_url` TEXT,
                    `body` TEXT NOT NULL,
                    `formatted_body` TEXT,
                    `timestamp` INTEGER NOT NULL,
                    `delivery_status` TEXT NOT NULL,
                    `is_from_me` INTEGER NOT NULL,
                    `created_at` INTEGER NOT NULL,
                    `updated_at` INTEGER NOT NULL,
                    FOREIGN KEY(`room_id`) REFERENCES `chat_rooms`(`id`) ON DELETE CASCADE
                )
            """.trimIndent())

            db.execSQL("CREATE INDEX IF NOT EXISTS `index_matrix_chat_messages_room_id` ON `matrix_chat_messages` (`room_id`)")
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_matrix_chat_messages_matrix_event_id` ON `matrix_chat_messages` (`matrix_event_id`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_matrix_chat_messages_room_id_timestamp` ON `matrix_chat_messages` (`room_id`, `timestamp`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_matrix_chat_messages_room_id_delivery_status` ON `matrix_chat_messages` (`room_id`, `delivery_status`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_matrix_chat_messages_sender_matrix_id` ON `matrix_chat_messages` (`sender_matrix_id`)")

            Timber.d("Created matrix_chat_messages table with 5 indexes")

            // 3. Create chat_outbox table
            db.execSQL("""
                CREATE TABLE IF NOT EXISTS `chat_outbox` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `room_id` TEXT NOT NULL,
                    `body` TEXT NOT NULL,
                    `transaction_id` TEXT NOT NULL,
                    `retry_count` INTEGER NOT NULL DEFAULT 0,
                    `created_at` INTEGER NOT NULL,
                    `next_retry_at` INTEGER,
                    FOREIGN KEY(`room_id`) REFERENCES `chat_rooms`(`id`) ON DELETE CASCADE
                )
            """.trimIndent())

            db.execSQL("CREATE INDEX IF NOT EXISTS `index_chat_outbox_room_id` ON `chat_outbox` (`room_id`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_chat_outbox_created_at` ON `chat_outbox` (`created_at`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_chat_outbox_retry_count` ON `chat_outbox` (`retry_count`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_chat_outbox_next_retry_at` ON `chat_outbox` (`next_retry_at`)")

            Timber.d("Created chat_outbox table with 4 indexes")

            // 4. Create room_memberships table
            db.execSQL("""
                CREATE TABLE IF NOT EXISTS `room_memberships` (
                    `id` TEXT NOT NULL PRIMARY KEY,
                    `room_id` TEXT NOT NULL,
                    `user_matrix_id` TEXT NOT NULL,
                    `user_display_name` TEXT NOT NULL,
                    `user_avatar_url` TEXT,
                    `role` TEXT NOT NULL,
                    `joined_at` INTEGER NOT NULL,
                    `updated_at` INTEGER NOT NULL,
                    FOREIGN KEY(`room_id`) REFERENCES `chat_rooms`(`id`) ON DELETE CASCADE
                )
            """.trimIndent())

            db.execSQL("CREATE INDEX IF NOT EXISTS `index_room_memberships_room_id` ON `room_memberships` (`room_id`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_room_memberships_user_matrix_id` ON `room_memberships` (`user_matrix_id`)")
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_room_memberships_room_id_user_matrix_id` ON `room_memberships` (`room_id`, `user_matrix_id`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_room_memberships_room_id_role` ON `room_memberships` (`room_id`, `role`)")

            Timber.d("Created room_memberships table with 4 indexes")

            // 5. Create chat_unread_status table
            db.execSQL("""
                CREATE TABLE IF NOT EXISTS `chat_unread_status` (
                    `room_id` TEXT NOT NULL PRIMARY KEY,
                    `last_read_message_id` TEXT,
                    `last_read_timestamp` INTEGER,
                    `updated_at` INTEGER NOT NULL,
                    FOREIGN KEY(`room_id`) REFERENCES `chat_rooms`(`id`) ON DELETE CASCADE,
                    FOREIGN KEY(`last_read_message_id`) REFERENCES `matrix_chat_messages`(`id`) ON DELETE SET NULL
                )
            """.trimIndent())

            db.execSQL("CREATE INDEX IF NOT EXISTS `index_chat_unread_status_last_read_message_id` ON `chat_unread_status` (`last_read_message_id`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_chat_unread_status_updated_at` ON `chat_unread_status` (`updated_at`)")

            Timber.d("Created chat_unread_status table with 2 indexes")

            // 6. Create matrix_credentials table
            db.execSQL("""
                CREATE TABLE IF NOT EXISTS `matrix_credentials` (
                    `id` INTEGER NOT NULL PRIMARY KEY DEFAULT 1,
                    `access_token` TEXT NOT NULL,
                    `user_id` TEXT NOT NULL,
                    `device_id` TEXT NOT NULL,
                    `homeserver_url` TEXT NOT NULL,
                    `sync_token` TEXT,
                    `created_at` INTEGER NOT NULL,
                    `updated_at` INTEGER NOT NULL
                )
            """.trimIndent())

            db.execSQL("CREATE INDEX IF NOT EXISTS `index_matrix_credentials_user_id` ON `matrix_credentials` (`user_id`)")

            Timber.d("Created matrix_credentials table with 1 index")

            // 7. Create space_associations table
            db.execSQL("""
                CREATE TABLE IF NOT EXISTS `space_associations` (
                    `id` TEXT NOT NULL PRIMARY KEY,
                    `room_id` TEXT NOT NULL,
                    `space_id` TEXT NOT NULL,
                    `scope_type` TEXT NOT NULL,
                    `created_at` INTEGER NOT NULL,
                    FOREIGN KEY(`room_id`) REFERENCES `chat_rooms`(`id`) ON DELETE CASCADE,
                    FOREIGN KEY(`space_id`) REFERENCES `spaces`(`id`) ON DELETE CASCADE
                )
            """.trimIndent())

            db.execSQL("CREATE INDEX IF NOT EXISTS `index_space_associations_room_id` ON `space_associations` (`room_id`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_space_associations_space_id` ON `space_associations` (`space_id`)")
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_space_associations_room_id_space_id` ON `space_associations` (`room_id`, `space_id`)")

            Timber.d("Created space_associations table with 3 indexes")

            // Log success to Crashlytics
            FirebaseCrashlytics.getInstance().apply {
                setCustomKey("migration_event", "database_migration_success")
                setCustomKey("from_version", 42)
                setCustomKey("to_version", 43)
                setCustomKey("migration_timestamp", System.currentTimeMillis())
                setCustomKey("migration_type", "add_chat_tables")
                setCustomKey("tables_added", 7)
                log("Migration 42→43 completed successfully")
            }

            Timber.i("Migration 42 → 43 completed successfully (7 tables, 24 indexes)")

        } catch (e: Exception) {
            // Log failure to Crashlytics with detailed context
            Timber.e(e, "Migration 42 → 43 failed")

            FirebaseCrashlytics.getInstance().apply {
                setCustomKey("migration_event", "database_migration_failed")
                setCustomKey("from_version", 42)
                setCustomKey("to_version", 43)
                setCustomKey("migration_type", "add_chat_tables")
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
 * Downgrade migration v43 → v42: Remove chat tables.
 *
 * **Purpose**: Allow downgrading app version (removes all chat tables).
 *
 * **Changes**:
 * 1. Drop all 7 chat-related tables and associated indexes
 *
 * **Data Retention**:
 * - All chat data is permanently deleted during downgrade
 * - User will need to re-sync chat data after upgrading again
 *
 * **Note**: This is a destructive operation. User data will be lost.
 */
val MIGRATION_43_42 = object : Migration(43, 42) {
    override fun migrate(db: SupportSQLiteDatabase) {
        try {
            Timber.i("Starting downgrade migration 43 → 42: Removing chat tables")

            // Drop tables in reverse dependency order

            // Drop space_associations indexes and table
            db.execSQL("DROP INDEX IF EXISTS `index_space_associations_room_id`")
            db.execSQL("DROP INDEX IF EXISTS `index_space_associations_space_id`")
            db.execSQL("DROP INDEX IF EXISTS `index_space_associations_room_id_space_id`")
            db.execSQL("DROP TABLE IF EXISTS `space_associations`")
            Timber.d("Dropped space_associations table")

            // Drop matrix_credentials indexes and table
            db.execSQL("DROP INDEX IF EXISTS `index_matrix_credentials_user_id`")
            db.execSQL("DROP TABLE IF EXISTS `matrix_credentials`")
            Timber.d("Dropped matrix_credentials table")

            // Drop chat_unread_status indexes and table
            db.execSQL("DROP INDEX IF EXISTS `index_chat_unread_status_last_read_message_id`")
            db.execSQL("DROP INDEX IF EXISTS `index_chat_unread_status_updated_at`")
            db.execSQL("DROP TABLE IF EXISTS `chat_unread_status`")
            Timber.d("Dropped chat_unread_status table")

            // Drop room_memberships indexes and table
            db.execSQL("DROP INDEX IF EXISTS `index_room_memberships_room_id`")
            db.execSQL("DROP INDEX IF EXISTS `index_room_memberships_user_matrix_id`")
            db.execSQL("DROP INDEX IF EXISTS `index_room_memberships_room_id_user_matrix_id`")
            db.execSQL("DROP INDEX IF EXISTS `index_room_memberships_room_id_role`")
            db.execSQL("DROP TABLE IF EXISTS `room_memberships`")
            Timber.d("Dropped room_memberships table")

            // Drop chat_outbox indexes and table
            db.execSQL("DROP INDEX IF EXISTS `index_chat_outbox_room_id`")
            db.execSQL("DROP INDEX IF EXISTS `index_chat_outbox_created_at`")
            db.execSQL("DROP INDEX IF EXISTS `index_chat_outbox_retry_count`")
            db.execSQL("DROP INDEX IF EXISTS `index_chat_outbox_next_retry_at`")
            db.execSQL("DROP TABLE IF EXISTS `chat_outbox`")
            Timber.d("Dropped chat_outbox table")

            // Drop matrix_chat_messages indexes and table
            db.execSQL("DROP INDEX IF EXISTS `index_matrix_chat_messages_room_id`")
            db.execSQL("DROP INDEX IF EXISTS `index_matrix_chat_messages_matrix_event_id`")
            db.execSQL("DROP INDEX IF EXISTS `index_matrix_chat_messages_room_id_timestamp`")
            db.execSQL("DROP INDEX IF EXISTS `index_matrix_chat_messages_room_id_delivery_status`")
            db.execSQL("DROP INDEX IF EXISTS `index_matrix_chat_messages_sender_matrix_id`")
            db.execSQL("DROP TABLE IF EXISTS `matrix_chat_messages`")
            Timber.d("Dropped matrix_chat_messages table")

            // Drop chat_rooms indexes and table
            db.execSQL("DROP INDEX IF EXISTS `index_chat_rooms_workspace_id`")
            db.execSQL("DROP INDEX IF EXISTS `index_chat_rooms_space_id`")
            db.execSQL("DROP INDEX IF EXISTS `index_chat_rooms_matrix_room_id`")
            db.execSQL("DROP INDEX IF EXISTS `index_chat_rooms_workspace_id_last_activity`")
            db.execSQL("DROP INDEX IF EXISTS `index_chat_rooms_workspace_id_unread_count`")
            db.execSQL("DROP TABLE IF EXISTS `chat_rooms`")
            Timber.d("Dropped chat_rooms table")

            // Log success to Crashlytics
            FirebaseCrashlytics.getInstance().apply {
                setCustomKey("migration_event", "database_downgrade_success")
                setCustomKey("from_version", 43)
                setCustomKey("to_version", 42)
                setCustomKey("migration_timestamp", System.currentTimeMillis())
                setCustomKey("migration_type", "remove_chat_tables")
                setCustomKey("tables_removed", 7)
                log("Downgrade migration 43→42 completed successfully")
            }

            Timber.i("Downgrade migration 43 → 42 completed successfully")

        } catch (e: Exception) {
            // Log failure to Crashlytics
            Timber.e(e, "Downgrade migration 43 → 42 failed")

            FirebaseCrashlytics.getInstance().apply {
                setCustomKey("migration_event", "database_downgrade_failed")
                setCustomKey("from_version", 43)
                setCustomKey("to_version", 42)
                setCustomKey("migration_type", "remove_chat_tables")
                setCustomKey("error_message", e.message ?: "Unknown error")
                setCustomKey("error_stacktrace", e.stackTraceToString())
                recordException(e)
            }

            // Re-throw to trigger Room migration failure
            throw e
        }
    }
}
