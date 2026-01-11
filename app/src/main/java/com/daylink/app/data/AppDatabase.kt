// app/src/main/java/com/danila/voiceassistant/data/AppDatabase.kt
package com.daylink.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
// Chat package entities and DAOs (Feature 006 - Native chat with DMs and workspaces)
import com.daylink.app.data.chat.ChatMessage as ChatThreadMessage
import com.daylink.app.data.chat.ChatMessageDao as ChatThreadMessageDao
import com.daylink.app.data.chat.DirectConversation
import com.daylink.app.data.chat.DirectConversationDao
import com.daylink.app.data.chat.MessageMention
import com.daylink.app.data.chat.MessageMentionDao
import com.daylink.app.data.chat.OutboxMessage
import com.daylink.app.data.chat.OutboxMessageDao
import com.daylink.app.data.chat.UnreadStatus
import com.daylink.app.data.chat.UnreadStatusDao
import com.daylink.app.data.chat.User as ChatUser
import com.daylink.app.data.chat.UserDao as ChatUserDao
import com.daylink.app.data.chat.GroupConversationDao
import com.daylink.app.data.chat.GroupMembershipDao

// Database configuration
import com.daylink.app.data.local.database.Converters
import com.daylink.app.data.local.database.MIGRATION_11_12
import com.daylink.app.data.local.database.MIGRATION_14_15
import com.daylink.app.data.local.database.MIGRATION_15_16
import com.daylink.app.data.local.database.MIGRATION_16_17
import com.daylink.app.data.local.database.MIGRATION_17_18
import com.daylink.app.data.local.database.MIGRATION_18_19
import com.daylink.app.data.local.database.MIGRATION_19_20
import com.daylink.app.data.local.database.MIGRATION_20_21
import com.daylink.app.data.local.database.MIGRATION_21_22
import com.daylink.app.data.local.database.MIGRATION_22_23
import com.daylink.app.data.local.database.MIGRATION_23_24
import com.daylink.app.data.local.database.MIGRATION_24_23
import com.daylink.app.data.local.database.MIGRATION_24_25
import com.daylink.app.data.local.database.MIGRATION_25_24
import com.daylink.app.data.local.database.MIGRATION_25_26
import com.daylink.app.data.local.database.MIGRATION_26_25
import com.daylink.app.data.local.database.MIGRATION_26_27
import com.daylink.app.data.local.database.MIGRATION_27_26
import com.daylink.app.data.local.database.MIGRATION_27_28
import com.daylink.app.data.local.database.MIGRATION_28_29
import com.daylink.app.data.local.database.MIGRATION_29_30
import com.daylink.app.data.local.database.MIGRATION_30_31
import com.daylink.app.data.local.database.MIGRATION_31_32
import com.daylink.app.data.local.database.MIGRATION_32_33
import com.daylink.app.data.local.database.MIGRATION_33_34
import com.daylink.app.data.local.database.MIGRATION_34_35
import com.daylink.app.data.local.database.MIGRATION_35_36
import com.daylink.app.data.local.database.MIGRATION_36_37
import com.daylink.app.data.local.database.MIGRATION_37_38
import com.daylink.app.data.local.database.MIGRATION_38_39
import com.daylink.app.data.local.database.MIGRATION_39_40
import com.daylink.app.data.local.database.MIGRATION_40_41
import com.daylink.app.data.local.database.MIGRATION_41_40
import com.daylink.app.data.local.database.MIGRATION_41_42
import com.daylink.app.data.local.database.MIGRATION_42_43

// Local package entities
import com.daylink.app.data.local.entities.CommentEntity
import com.daylink.app.data.local.entities.GroupEntity
import com.daylink.app.data.local.entities.GroupMembershipEntity
import com.daylink.app.data.local.entities.IssueEntity
import com.daylink.app.data.local.entities.OutboxItem
import com.daylink.app.data.local.entities.ProjectEntity
// SpaceEntity removed - spaces are now UI-only (matching frontend)
import com.daylink.app.data.local.entities.TaskDependency
import com.daylink.app.data.local.entities.TaskEntity
import com.daylink.app.data.local.entities.WorkspaceEntity
import com.daylink.app.data.local.entities.WorkspaceMembershipEntity
// Feature 020 entities
import com.daylink.app.data.local.entities.SpaceEntity
import com.daylink.app.data.local.entities.PageEntity
import com.daylink.app.data.local.entities.BlockEntity
import com.daylink.app.data.local.entities.FavoriteEntity
import com.daylink.app.data.local.entities.DatabaseViewEntity
import com.daylink.app.data.local.entities.SyncQueueEntity
// Feature 029 entities
import com.daylink.app.data.local.entity.MigrationStateEntity
// Feature 031 entities (Fix Notification System - Phase 17)
import com.daylink.app.data.local.entities.NotificationEntity
// Feature 039 entities (Advanced Notification Filtering)
import com.daylink.app.data.local.entities.AdvancedNotificationFilterEntity
// Notes feature entities
import com.daylink.app.data.local.entities.NoteEntity
// Feature 096 entities (Android Chat Frontend - Matrix chat)
import com.daylink.app.data.chat.entity.ChatRoomEntity
import com.daylink.app.data.chat.entity.ChatMessageEntity as MatrixChatMessageEntity
import com.daylink.app.data.chat.entity.OutboxMessageEntity as MatrixOutboxMessageEntity
import com.daylink.app.data.chat.entity.RoomMembershipEntity
import com.daylink.app.data.chat.entity.UnreadStatusEntity as MatrixUnreadStatusEntity
import com.daylink.app.data.chat.entity.MatrixCredentialsEntity
import com.daylink.app.data.chat.entity.SpaceAssociationEntity

// Local package DAOs
import com.daylink.app.data.local.dao.CommentDao
import com.daylink.app.data.local.dao.IssueDao
import com.daylink.app.data.local.dao.OutboxDao
import com.daylink.app.data.local.dao.ProjectDao
import com.daylink.app.data.local.dao.TaskDao
import com.daylink.app.data.local.dao.TaskDependencyDao
import com.daylink.app.data.local.dao.WorkspaceDao
import com.daylink.app.data.local.dao.WorkspaceMembershipDao as OrgWorkspaceMembershipDao
// Feature 020 DAOs
import com.daylink.app.data.local.dao.SpaceDao
import com.daylink.app.data.local.dao.PageDao
import com.daylink.app.data.local.dao.BlockDao
import com.daylink.app.data.local.dao.FavoriteDao
import com.daylink.app.data.local.dao.DatabaseViewDao
import com.daylink.app.data.local.dao.SyncQueueDao
// Feature 029 DAOs
import com.daylink.app.data.local.dao.MigrationStateDao
// Feature 030 DAOs (Notifications System)
import com.daylink.app.data.local.dao.NotificationDao
// Feature 039 DAOs (Advanced Notification Filtering)
import com.daylink.app.data.local.dao.AdvancedNotificationFilterDao
// Notes feature DAOs
import com.daylink.app.data.local.dao.NoteDao
// Feature 096 DAOs (Android Chat Frontend - Matrix chat)
import com.daylink.app.data.chat.dao.ChatRoomDao as MatrixChatRoomDao
import com.daylink.app.data.chat.dao.ChatMessageDao as MatrixChatMessageDao
import com.daylink.app.data.chat.dao.OutboxMessageDao as MatrixOutboxMessageDao
import com.daylink.app.data.chat.dao.RoomMembershipDao as MatrixRoomMembershipDao
import com.daylink.app.data.chat.dao.UnreadStatusDao as MatrixUnreadStatusDao

@Database(
    entities = [
        Message::class,
        User::class, // Old user entity (legacy)
        ChatMessage::class, // AI bot conversation history (legacy - com.daylink.app.data.ChatMessage)
        UsageStatistics::class,
        Chat::class,
        // New chat feature entities (T020)
        ChatUser::class,
        DirectConversation::class,
        GroupEntity::class, // Renamed from WorkspaceConversation (Feature 018)
        GroupMembershipEntity::class, // Renamed from WorkspaceMembership for chat (Feature 018)
        ChatThreadMessage::class, // Native chat messages (Feature 006 - com.daylink.app.data.chat.ChatMessage)
        MessageMention::class,
        UnreadStatus::class,
        OutboxMessage::class,
        // NEW: Projects module entities (Feature 017)
        ProjectEntity::class,
        TaskEntity::class,
        IssueEntity::class,
        CommentEntity::class,
        OutboxItem::class,
        TaskDependency::class, // T127: Task dependencies
        // NEW: Workspace management entities (Feature 018)
        WorkspaceEntity::class,
        WorkspaceMembershipEntity::class, // Organizational workspace memberships (Feature 018)
        // NEW: Workspace switch queue (Feature 019 Phase 7 - T077)
        com.daylink.app.data.local.entities.WorkspaceSwitchQueueItem::class, // Offline workspace/space switching queue
        // NEW: Feature 020 entities (Notion-inspired UI)
        SpaceEntity::class,
        PageEntity::class,
        BlockEntity::class,
        FavoriteEntity::class,
        DatabaseViewEntity::class,
        SyncQueueEntity::class,
        // NEW: Feature 029 entities (Android OIDC Authentication)
        MigrationStateEntity::class,
        // NEW: Feature 031 entities (Fix Notification System - Phase 17: Full Notification Schema)
        NotificationEntity::class,
        // NEW: Feature 033 entities (Android Notifications System - Phase 2: Foundational Infrastructure)
        com.daylink.app.data.local.entities.NotificationSyncStateEntity::class,
        com.daylink.app.data.local.entities.ForwardingStatusEntity::class,
        com.daylink.app.data.local.entities.FilteringRulesEntity::class,
        com.daylink.app.data.local.entities.ForwardingSettingsEntity::class,
        com.daylink.app.data.local.entities.AIAgentSettingsEntity::class,
        // NEW: Feature 039 entities (Advanced Notification Filtering)
        AdvancedNotificationFilterEntity::class,
        // Note: NotificationFtsEntity is NOT a Room entity - FTS5 table created manually in migration
        // NEW: Notes feature entities
        NoteEntity::class,
        // NEW: Feature 096 entities (Android Chat Frontend - Matrix chat)
        ChatRoomEntity::class,
        MatrixChatMessageEntity::class,
        MatrixOutboxMessageEntity::class,
        RoomMembershipEntity::class,
        MatrixUnreadStatusEntity::class,
        MatrixCredentialsEntity::class,
        SpaceAssociationEntity::class
    ],
    version = 43, // Add Matrix chat feature support (Feature 096)
    exportSchema = true
)
@TypeConverters(Converters::class)  // Add type converters for enums and List<String>
abstract class AppDatabase : RoomDatabase() {
  abstract fun messageDao(): MessageDao
  abstract fun chatDao(): ChatDao
  abstract fun userDao(): UserDao
  abstract fun chatMessageDao(): ChatMessageDao
  abstract fun usageStatisticsDao(): UsageStatisticsDao

  // New chat feature DAOs (T020)
  abstract fun chatUserDao(): ChatUserDao
  abstract fun directConversationDao(): DirectConversationDao
  abstract fun groupConversationDao(): GroupConversationDao // Renamed from WorkspaceConversationDao for clarity
  abstract fun groupMembershipDao(): GroupMembershipDao // Renamed from WorkspaceMembershipDao for clarity
  abstract fun chatChatMessageDao(): ChatThreadMessageDao
  abstract fun messageMentionDao(): MessageMentionDao
  abstract fun unreadStatusDao(): UnreadStatusDao
  abstract fun outboxMessageDao(): OutboxMessageDao

  // NEW: Projects module DAOs (Feature 017)
  abstract fun projectDao(): ProjectDao
  abstract fun taskDao(): TaskDao
  abstract fun issueDao(): IssueDao
  abstract fun commentDao(): CommentDao
  abstract fun outboxDao(): OutboxDao
  abstract fun taskDependencyDao(): TaskDependencyDao // T128

  // NEW: Workspace management DAOs (Feature 018)
  abstract fun workspaceDao(): WorkspaceDao
  abstract fun orgWorkspaceMembershipDao(): OrgWorkspaceMembershipDao

  // Spaces DAO removed - spaces are now UI-only (matching frontend)

  // NEW: Workspace switch queue DAO (Feature 019 Phase 7 - T078)
  abstract fun workspaceSwitchQueueDao(): com.daylink.app.data.local.dao.WorkspaceSwitchQueueDao

  // NEW: Notion-inspired UI DAOs (Feature 020)
  abstract fun spaceDao(): SpaceDao
  abstract fun pageDao(): PageDao
  abstract fun blockDao(): BlockDao
  abstract fun favoriteDao(): FavoriteDao
  abstract fun databaseViewDao(): DatabaseViewDao
  abstract fun syncQueueDao(): SyncQueueDao

  // NEW: Android OIDC Authentication DAOs (Feature 029)
  abstract fun migrationStateDao(): MigrationStateDao

  // NEW: Notifications System DAOs (Feature 030)
  abstract fun notificationDao(): NotificationDao

  // NEW: Notification System DAOs (Feature 033 Phase 2: Foundational Infrastructure)
  abstract fun notificationSyncStateDao(): com.daylink.app.data.local.dao.NotificationSyncStateDao
  abstract fun forwardingStatusDao(): com.daylink.app.data.local.dao.ForwardingStatusDao
  abstract fun workspaceSettingsDao(): com.daylink.app.data.local.dao.WorkspaceSettingsDao

  // NEW: Advanced Notification Filtering DAOs (Feature 039)
  abstract fun advancedNotificationFilterDao(): AdvancedNotificationFilterDao

  // NEW: Notes feature DAOs
  abstract fun noteDao(): NoteDao

  // NEW: Feature 096 DAOs (Android Chat Frontend - Matrix chat)
  abstract fun matrixChatRoomDao(): MatrixChatRoomDao
  abstract fun matrixChatMessageDao(): MatrixChatMessageDao
  abstract fun matrixOutboxMessageDao(): MatrixOutboxMessageDao
  abstract fun matrixRoomMembershipDao(): MatrixRoomMembershipDao
  abstract fun matrixUnreadStatusDao(): MatrixUnreadStatusDao

  companion object {
    @Volatile private var INSTANCE: AppDatabase? = null
    
    private val MIGRATION_1_2 = object : Migration(1, 2) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("""
          CREATE TABLE IF NOT EXISTS `users` (
            `id` INTEGER NOT NULL,
            `username` TEXT NOT NULL,
            `password` TEXT NOT NULL,
            `isLoggedIn` INTEGER NOT NULL,
            `rememberMe` INTEGER NOT NULL,
            `appVersion` TEXT NOT NULL,
            PRIMARY KEY(`id`)
          )
        """)
      }
    }
    
    private val MIGRATION_2_3 = object : Migration(2, 3) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("""
          CREATE TABLE IF NOT EXISTS `chat_messages` (
            `id` TEXT NOT NULL,
            `userMessage` TEXT NOT NULL,
            `assistantResponse` TEXT NOT NULL,
            `timestamp` INTEGER NOT NULL,
            `userId` TEXT NOT NULL,
            `sessionId` TEXT,
            `category` TEXT,
            PRIMARY KEY(`id`)
          )
        """)
      }
    }
    
    private val MIGRATION_3_4 = object : Migration(3, 4) {
      override fun migrate(db: SupportSQLiteDatabase) {
        // Add indices for better search performance
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_chat_messages_userId` ON `chat_messages` (`userId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_chat_messages_timestamp` ON `chat_messages` (`timestamp`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_chat_messages_userId_timestamp` ON `chat_messages` (`userId`, `timestamp`)")
      }
    }
    
    private val MIGRATION_4_5 = object : Migration(4, 5) {
      override fun migrate(db: SupportSQLiteDatabase) {
        // Add usage statistics table
        db.execSQL("""
          CREATE TABLE IF NOT EXISTS `usage_statistics` (
            `date` TEXT NOT NULL,
            `messagesCount` INTEGER NOT NULL DEFAULT 0,
            `voiceInputsCount` INTEGER NOT NULL DEFAULT 0,
            `textInputsCount` INTEGER NOT NULL DEFAULT 0,
            `totalTimeSeconds` INTEGER NOT NULL DEFAULT 0,
            `charactersTyped` INTEGER NOT NULL DEFAULT 0,
            `wordsSpoken` INTEGER NOT NULL DEFAULT 0,
            `averageResponseTime` REAL NOT NULL DEFAULT 0.0,
            `mostUsedHour` INTEGER NOT NULL DEFAULT 12,
            `favoriteFeature` TEXT NOT NULL DEFAULT 'chat',
            PRIMARY KEY(`date`)
          )
        """)
      }
    }
    
    private val MIGRATION_6_7 = object : Migration(6, 7) {
      override fun migrate(db: SupportSQLiteDatabase) {
        // No actual schema changes needed - just updating Room's internal hash
        // The index was already created in MIGRATION_5_6
      }
    }
    
    private val MIGRATION_5_6 = object : Migration(5, 6) {
      override fun migrate(db: SupportSQLiteDatabase) {
        // Create chats table
        db.execSQL("""
          CREATE TABLE IF NOT EXISTS `chats` (
            `id` TEXT NOT NULL,
            `name` TEXT NOT NULL,
            `description` TEXT NOT NULL DEFAULT '',
            `createdAt` INTEGER NOT NULL,
            `lastMessageAt` INTEGER NOT NULL,
            `messageCount` INTEGER NOT NULL DEFAULT 0,
            `isActive` INTEGER NOT NULL DEFAULT 1,
            `color` TEXT NOT NULL DEFAULT '#6366F1',
            `emoji` TEXT NOT NULL DEFAULT '💬',
            PRIMARY KEY(`id`)
          )
        """)
        
        // Add chatId column to messages table
        db.execSQL("ALTER TABLE messages ADD COLUMN chatId TEXT NOT NULL DEFAULT 'default'")
        
        // Create default chat for existing messages
        db.execSQL("""
          INSERT OR REPLACE INTO chats (id, name, description, createdAt, lastMessageAt, messageCount, isActive, color, emoji)
          VALUES ('default', 'General Chat', 'Your main conversation', ${System.currentTimeMillis()}, ${System.currentTimeMillis()}, 
                  (SELECT COUNT(*) FROM messages), 1, '#6366F1', '💬')
        """)
        
        // Create index for better performance
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_messages_chatId` ON `messages` (`chatId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_chats_lastMessageAt` ON `chats` (`lastMessageAt`)")
      }
    }

    private val MIGRATION_7_8 = object : Migration(7, 8) {
      override fun migrate(db: SupportSQLiteDatabase) {
        // Chat feature entities with renamed tables to avoid conflicts
        db.execSQL("""
          CREATE TABLE IF NOT EXISTS `chat_users` (
            `id` INTEGER NOT NULL,
            `username` TEXT NOT NULL,
            `email` TEXT NOT NULL,
            `first_name` TEXT NOT NULL,
            `last_name` TEXT NOT NULL,
            `avatar_url` TEXT,
            `is_active` INTEGER NOT NULL DEFAULT 1,
            `cached_at` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
          )
        """)

        db.execSQL("""
          CREATE TABLE IF NOT EXISTS `direct_conversations` (
            `id` TEXT NOT NULL,
            `participant1_id` INTEGER NOT NULL,
            `participant2_id` INTEGER NOT NULL,
            `last_message_at` INTEGER,
            `last_message_preview` TEXT,
            `created_at` INTEGER NOT NULL,
            `is_archived` INTEGER NOT NULL DEFAULT 0,
            PRIMARY KEY(`id`),
            FOREIGN KEY(`participant1_id`) REFERENCES `chat_users`(`id`) ON DELETE CASCADE,
            FOREIGN KEY(`participant2_id`) REFERENCES `chat_users`(`id`) ON DELETE CASCADE
          )
        """)
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_direct_conversations_participant1_id` ON `direct_conversations` (`participant1_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_direct_conversations_participant2_id` ON `direct_conversations` (`participant2_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_direct_conversations_last_message_at` ON `direct_conversations` (`last_message_at`)")

        db.execSQL("""
          CREATE TABLE IF NOT EXISTS `workspace_conversations` (
            `id` TEXT NOT NULL,
            `name` TEXT NOT NULL,
            `created_at` INTEGER NOT NULL,
            `last_message_at` INTEGER,
            `last_message_preview` TEXT,
            `member_count` INTEGER NOT NULL,
            `my_role` TEXT NOT NULL,
            `is_archived` INTEGER NOT NULL DEFAULT 0,
            PRIMARY KEY(`id`)
          )
        """)
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_workspace_conversations_last_message_at` ON `workspace_conversations` (`last_message_at`)")

        db.execSQL("""
          CREATE TABLE IF NOT EXISTS `workspace_memberships` (
            `workspace_id` TEXT NOT NULL,
            `user_id` INTEGER NOT NULL,
            `role` TEXT NOT NULL,
            `joined_at` INTEGER NOT NULL,
            PRIMARY KEY(`workspace_id`, `user_id`),
            FOREIGN KEY(`workspace_id`) REFERENCES `workspace_conversations`(`id`) ON DELETE CASCADE,
            FOREIGN KEY(`user_id`) REFERENCES `chat_users`(`id`) ON DELETE CASCADE
          )
        """)
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_workspace_memberships_workspace_id` ON `workspace_memberships` (`workspace_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_workspace_memberships_user_id` ON `workspace_memberships` (`user_id`)")

        db.execSQL("""
          CREATE TABLE IF NOT EXISTS `chat_thread_messages` (
            `id` TEXT NOT NULL,
            `conversation_id` TEXT,
            `workspace_id` TEXT,
            `sender_id` INTEGER NOT NULL,
            `body` TEXT NOT NULL,
            `timestamp` INTEGER NOT NULL,
            `is_from_me` INTEGER NOT NULL,
            `sync_status` TEXT NOT NULL,
            `has_mentions` INTEGER NOT NULL DEFAULT 0,
            PRIMARY KEY(`id`),
            FOREIGN KEY(`sender_id`) REFERENCES `chat_users`(`id`) ON DELETE CASCADE
          )
        """)
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_chat_thread_messages_conversation_id` ON `chat_thread_messages` (`conversation_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_chat_thread_messages_workspace_id` ON `chat_thread_messages` (`workspace_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_chat_thread_messages_sender_id` ON `chat_thread_messages` (`sender_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_chat_thread_messages_timestamp` ON `chat_thread_messages` (`timestamp`)")

        db.execSQL("""
          CREATE TABLE IF NOT EXISTS `message_mentions` (
            `message_id` TEXT NOT NULL,
            `mentioned_user_id` INTEGER NOT NULL,
            `mention_text` TEXT NOT NULL,
            `position` INTEGER NOT NULL,
            PRIMARY KEY(`message_id`, `mentioned_user_id`),
            FOREIGN KEY(`message_id`) REFERENCES `chat_thread_messages`(`id`) ON DELETE CASCADE,
            FOREIGN KEY(`mentioned_user_id`) REFERENCES `chat_users`(`id`) ON DELETE CASCADE
          )
        """)
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_message_mentions_message_id` ON `message_mentions` (`message_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_message_mentions_mentioned_user_id` ON `message_mentions` (`mentioned_user_id`)")

        db.execSQL("""
          CREATE TABLE IF NOT EXISTS `unread_status` (
            `conversation_id` TEXT NOT NULL,
            `user_id` INTEGER NOT NULL,
            `unread_count` INTEGER NOT NULL DEFAULT 0,
            `last_read_timestamp` INTEGER,
            `is_muted` INTEGER NOT NULL DEFAULT 0,
            PRIMARY KEY(`conversation_id`, `user_id`)
          )
        """)

        db.execSQL("""
          CREATE TABLE IF NOT EXISTS `outbox_messages` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `conversation_id` TEXT,
            `workspace_id` TEXT,
            `body` TEXT NOT NULL,
            `timestamp` INTEGER NOT NULL,
            `retry_count` INTEGER NOT NULL DEFAULT 0,
            `status` TEXT NOT NULL,
            `error_message` TEXT
          )
        """)
      }
    }

    private val MIGRATION_8_9 = object : Migration(8, 9) {
      override fun migrate(db: SupportSQLiteDatabase) {
        // Add delivery/read status columns to chat_thread_messages table
        db.execSQL("ALTER TABLE chat_thread_messages ADD COLUMN delivered_at INTEGER DEFAULT NULL")
        db.execSQL("ALTER TABLE chat_thread_messages ADD COLUMN read_at INTEGER DEFAULT NULL")
      }
    }

    private val MIGRATION_9_10 = object : Migration(9, 10) {
      override fun migrate(db: SupportSQLiteDatabase) {
        // Feature 009: Add conversation creation queue support to outbox_messages

        // Step 1: Add request_type column (default: "MESSAGE" for existing rows)
        db.execSQL("""
          ALTER TABLE outbox_messages
          ADD COLUMN request_type TEXT NOT NULL DEFAULT 'MESSAGE'
        """)

        // Step 2: Add target_user_id column for conversation creation
        db.execSQL("""
          ALTER TABLE outbox_messages
          ADD COLUMN target_user_id INTEGER DEFAULT NULL
        """)

        // Step 3: Add index for better queue performance
        db.execSQL("""
          CREATE INDEX IF NOT EXISTS index_outbox_request_type
          ON outbox_messages(request_type, status)
        """)
      }
    }

    private val MIGRATION_10_11 = object : Migration(10, 11) {
      override fun migrate(db: SupportSQLiteDatabase) {
        // Create projects table
        db.execSQL("""
          CREATE TABLE IF NOT EXISTS `projects` (
            `id` TEXT NOT NULL,
            `workspace_id` TEXT NOT NULL,
            `title` TEXT NOT NULL,
            `description` TEXT NOT NULL,
            `status` TEXT NOT NULL,
            `start_date` TEXT NOT NULL,
            `end_date` TEXT NOT NULL,
            `owner_id` INTEGER NOT NULL,
            `team_members` TEXT NOT NULL,
            `progress` REAL NOT NULL,
            `priority` TEXT NOT NULL,
            `tags` TEXT NOT NULL,
            `created_at` INTEGER NOT NULL,
            `updated_at` INTEGER NOT NULL,
            `needs_sync` INTEGER NOT NULL DEFAULT 0,
            PRIMARY KEY(`id`)
          )
        """)
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_projects_workspace_id` ON `projects` (`workspace_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_projects_status` ON `projects` (`status`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_projects_owner_id` ON `projects` (`owner_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_projects_created_at` ON `projects` (`created_at`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_projects_needs_sync` ON `projects` (`needs_sync`)")

        // Create tasks table
        db.execSQL("""
          CREATE TABLE IF NOT EXISTS `tasks` (
            `id` TEXT NOT NULL,
            `project_id` TEXT NOT NULL,
            `workspace_id` TEXT NOT NULL,
            `title` TEXT NOT NULL,
            `description` TEXT NOT NULL,
            `status` TEXT NOT NULL,
            `assignee_id` INTEGER NOT NULL,
            `due_date` TEXT,
            `priority` TEXT NOT NULL,
            `estimated_hours` REAL NOT NULL,
            `actual_hours` REAL NOT NULL,
            `dependencies` TEXT NOT NULL,
            `tags` TEXT NOT NULL,
            `created_at` INTEGER NOT NULL,
            `updated_at` INTEGER NOT NULL,
            PRIMARY KEY(`id`),
            FOREIGN KEY(`project_id`) REFERENCES `projects`(`id`) ON DELETE CASCADE
          )
        """)
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_tasks_project_id` ON `tasks` (`project_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_tasks_workspace_id` ON `tasks` (`workspace_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_tasks_status` ON `tasks` (`status`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_tasks_assignee_id` ON `tasks` (`assignee_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_tasks_created_at` ON `tasks` (`created_at`)")
      }
    }

    private val MIGRATION_12_13 = object : Migration(12, 13) {
      override fun migrate(db: SupportSQLiteDatabase) {
        // T127-T128: Create task_dependencies table for task dependency management
        db.execSQL("""
          CREATE TABLE IF NOT EXISTS `task_dependencies` (
            `id` TEXT NOT NULL,
            `task_id` TEXT NOT NULL,
            `depends_on_task_id` TEXT NOT NULL,
            `created_at` INTEGER NOT NULL,
            `reason` TEXT,
            PRIMARY KEY(`id`),
            FOREIGN KEY(`task_id`) REFERENCES `tasks`(`id`) ON DELETE CASCADE,
            FOREIGN KEY(`depends_on_task_id`) REFERENCES `tasks`(`id`) ON DELETE CASCADE
          )
        """)
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_task_dependencies_task_id` ON `task_dependencies` (`task_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_task_dependencies_depends_on_task_id` ON `task_dependencies` (`depends_on_task_id`)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_task_dependencies_task_id_depends_on_task_id` ON `task_dependencies` (`task_id`, `depends_on_task_id`)")
      }
    }

    private val MIGRATION_13_14 = object : Migration(13, 14) {
      override fun migrate(db: SupportSQLiteDatabase) {
        try {
          // Feature 018: Workspace management - rename tables and add workspace scoping

          // Phase 1: Rename existing chat tables to avoid naming conflict
          db.execSQL("ALTER TABLE workspace_conversations RENAME TO group_conversations")
          db.execSQL("ALTER TABLE workspace_memberships RENAME TO group_memberships")

          // Phase 2: Create new organizational workspace tables
          db.execSQL("""
            CREATE TABLE IF NOT EXISTS `workspaces` (
              `id` TEXT PRIMARY KEY NOT NULL,
              `name` TEXT NOT NULL,
              `storage_quota_gb` REAL NOT NULL DEFAULT 100.0,
              `owner_id` TEXT NOT NULL,
              `created_at` INTEGER NOT NULL,
              `is_archived` INTEGER NOT NULL DEFAULT 0
            )
          """)

          db.execSQL("""
            CREATE TABLE IF NOT EXISTS `workspace_memberships` (
              `workspace_id` TEXT NOT NULL,
              `user_id` TEXT NOT NULL,
              `role` TEXT NOT NULL,
              `joined_at` INTEGER NOT NULL,
              PRIMARY KEY(`workspace_id`, `user_id`),
              FOREIGN KEY(`workspace_id`) REFERENCES `workspaces`(`id`) ON DELETE CASCADE
            )
          """)
          db.execSQL("CREATE INDEX IF NOT EXISTS `index_workspace_memberships_workspace_id` ON `workspace_memberships` (`workspace_id`)")

          // Phase 3: Add workspace_id to projects table (SKIP - already exists from MIGRATION_11_12)
          // MIGRATION_11_12 already created projects table with workspace_id column
          // Only create index if it doesn't exist
          db.execSQL("CREATE INDEX IF NOT EXISTS `index_projects_workspace_id_v2` ON `projects` (`workspace_id`)")

          // Phase 4: Add workspace_id to issues table (SKIP - already exists from MIGRATION_11_12)
          // MIGRATION_11_12 already created issues table with workspace_id column
          // Only create index if it doesn't exist
          db.execSQL("CREATE INDEX IF NOT EXISTS `index_issues_workspace_id_v2` ON `issues` (`workspace_id`)")

          // Phase 5: Comments table already has CASCADE delete constraint from Feature 017
          // No changes needed - comments.issue_id already has ON DELETE CASCADE

          // Log success to Crashlytics
          com.google.firebase.crashlytics.FirebaseCrashlytics.getInstance().apply {
            setCustomKey("migration_event", "database_migration_success")
            setCustomKey("from_version", 13)
            setCustomKey("to_version", 14)
            setCustomKey("migration_timestamp", System.currentTimeMillis())
          }

        } catch (e: Exception) {
          // Log failure to Crashlytics with detailed context
          com.google.firebase.crashlytics.FirebaseCrashlytics.getInstance().apply {
            setCustomKey("migration_event", "database_migration_failed")
            setCustomKey("from_version", 13)
            setCustomKey("to_version", 14)
            setCustomKey("error_message", e.message ?: "Unknown error")
            setCustomKey("error_stacktrace", e.stackTraceToString())
            recordException(e)
          }
          // Re-throw to trigger Room migration failure
          throw e
        }
      }
    }

    fun get(context: Context): AppDatabase =
      INSTANCE ?: synchronized(this) {
        INSTANCE ?: Room.databaseBuilder(
          context.applicationContext,
          AppDatabase::class.java,
          "daylink.db"
        )
        .addMigrations(
          MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5,
          MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9,
          MIGRATION_9_10, MIGRATION_10_11,
          com.daylink.app.data.local.database.MIGRATION_11_12,  // Feature 017
          MIGRATION_12_13,
          MIGRATION_13_14,  // Feature 018: Workspace management
          com.daylink.app.data.local.database.MIGRATION_14_15,  // Feature 019: Workspace scoping
          com.daylink.app.data.local.database.MIGRATION_15_16,  // Feature 019 Phase 4 (T051): Outbox workspace scoping
          com.daylink.app.data.local.database.MIGRATION_16_17,  // Feature 019 Phase 7 (T081): Workspace switch queue
          com.daylink.app.data.local.database.MIGRATION_17_18,  // Feature 019: Entity class renaming schema hash update
          com.daylink.app.data.local.database.MIGRATION_18_19,  // Remove SpaceEntity from schema (spaces now UI-only)
          com.daylink.app.data.local.database.MIGRATION_19_20,  // Feature 020: Notion-inspired UI (add 6 tables)
          com.daylink.app.data.local.database.MIGRATION_20_21,  // Feature 029: Android OIDC Authentication (migration_state table)
          com.daylink.app.data.local.database.MIGRATION_21_22,  // UUID user ID support (Feature 025 backend integration)
          com.daylink.app.data.local.database.MIGRATION_22_23,  // Feature 030: Notifications System (Android notification capture)
          MIGRATION_23_24,  // Feature 031 Phase 17: Full notification schema with 17+ fields (T133)
          MIGRATION_24_23,  // Feature 031 Phase 17: Downgrade migration (optional, for rollback)
          MIGRATION_24_25,  // Feature 033 Phase 1: Notification system infrastructure (FTS5, sync state, forwarding, settings)
          MIGRATION_25_24,  // Feature 033 Phase 1: Downgrade migration (optional, for rollback)
          MIGRATION_25_26,  // Feature 039 Phase 7: Workspace-specific notification app filtering (T072-T080)
          MIGRATION_26_25,  // Feature 039 Phase 7: Downgrade migration (optional, for rollback)
          MIGRATION_26_27,  // Feature 031 Hotfix: Remove workspace foreign key constraint from notifications
          MIGRATION_27_26,   // Feature 031 Hotfix: Restore workspace foreign key constraint (downgrade)
          MIGRATION_27_28,
          MIGRATION_28_29,
          MIGRATION_29_30,   // Fix FTS4 UPDATE trigger for content-less tables
          MIGRATION_30_31,   // Add app name search support to FTS index
          MIGRATION_31_32,   // Fix FTS4 column name mismatch (notification_id → id, contentless mode)
          MIGRATION_32_33,   // Repair broken FTS table from backtick bug in migration 30→31
          MIGRATION_33_34,   // Repair FTS column name mismatch for users on version 33
          MIGRATION_34_35,   // Remove FTS UPDATE trigger (incompatible with contentless FTS4)
          MIGRATION_35_36,   // Add AdvancedNotificationFilterEntity for enhanced filtering
          MIGRATION_36_37,   // Remove notification_filters table (App Filters deprecated)
          MIGRATION_37_38,   // Add is_personal column to workspaces table
          MIGRATION_38_39,   // Add filtered_out column to notifications table
          MIGRATION_39_40,   // Add is_from_backend column to notifications table
          MIGRATION_40_41,   // Upgrade FTS4 to FTS5 and permanently remove UPDATE trigger
          MIGRATION_41_40,   // Downgrade migration (optional, for rollback)
          MIGRATION_41_42,   // Add notes feature support
          MIGRATION_42_43    // Add Matrix chat feature support (Feature 096)
        )
        .addCallback(object : RoomDatabase.Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                super.onCreate(db)
                // Manually create FTS table and triggers for fresh installs
                // because it's not a Room Entity
                // Using FTS5 (falls back to FTS4 for older SQLite versions)
                //
                // CONTENTLESS MODE (content=""):
                // - Prevents automatic column name matching errors
                // - Gives full control over FTS column names
                // - Column 'id' (not notification_id) matches DAO query joins
                // - All INSERT/DELETE handled manually via triggers
                // - UPDATE must be handled in DAO (not via trigger - causes SQL logic error)
                try {
                    // Try FTS5 first (available on Android API 21+ with modern SQLite)
                    db.execSQL("""
                        CREATE VIRTUAL TABLE IF NOT EXISTS `notification_fts` USING fts5(
                            id UNINDEXED,
                            searchable_content,
                            content=""
                        )
                    """.trimIndent())
                } catch (e: Exception) {
                    // Fallback to FTS4 for older SQLite versions
                    db.execSQL("""
                        CREATE VIRTUAL TABLE IF NOT EXISTS `notification_fts` USING fts4(
                            content="",
                            id UNINDEXED,
                            searchable_content
                        )
                    """.trimIndent())
                }

                db.execSQL("""
                    CREATE TRIGGER IF NOT EXISTS notification_fts_insert
                    AFTER INSERT ON notifications
                    WHEN new.searchable_content IS NOT NULL AND new.searchable_content != ''
                    BEGIN
                        INSERT INTO notification_fts(rowid, id, searchable_content)
                        VALUES (new.rowid, new.id, new.searchable_content);
                    END
                """.trimIndent())

                db.execSQL("""
                    CREATE TRIGGER IF NOT EXISTS notification_fts_delete
                    AFTER DELETE ON notifications BEGIN
                        DELETE FROM notification_fts WHERE rowid = old.rowid;
                    END
                """.trimIndent())

                // NOTE: No UPDATE trigger created because contentless FTS (content="")
                // causes "SQL logic error" when SQLite tries to validate docid against
                // empty content table: `FROM 'main'.''`
                // DAO methods must manually sync FTS when searchable_content changes.
            }
        })
        .fallbackToDestructiveMigration()
        // Enable multi-instance invalidation to ensure Flow queries observe changes
        // from different threads/coroutines. Critical for notification sync where
        // batch inserts happen on IO thread and Flow observation happens on Main thread.
        .setMultiInstanceInvalidationServiceIntent(
          android.content.Intent(context, androidx.room.MultiInstanceInvalidationService::class.java)
        )
        .build().also { INSTANCE = it }
      }
  }
}
