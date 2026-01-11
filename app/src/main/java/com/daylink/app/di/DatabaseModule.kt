package com.daylink.app.di

import android.content.Context
import androidx.room.Room
import com.daylink.app.data.AppDatabase
import com.daylink.app.data.local.dao.*
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * DatabaseModule - Hilt module for Room database and DAOs
 *
 * Provides:
 * - AppDatabase (Singleton)
 * - All DAOs (WorkspaceDao, WorkspaceMembershipDao, ProjectDao, TaskDao, IssueDao, CommentDao, OutboxDao)
 */
@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    // Note: AppDatabase is already provided by AppModule
    // This module only provides the DAOs for Feature 017 and Feature 018

    // ============================================================================
    // NEW DAOs for Feature 018 (Workspaces)
    // ============================================================================

    @Provides
    @Singleton
    fun provideWorkspaceDao(database: AppDatabase): WorkspaceDao {
        return database.workspaceDao()
    }

    @Provides
    @Singleton
    fun provideWorkspaceMembershipDao(database: AppDatabase): WorkspaceMembershipDao {
        return database.orgWorkspaceMembershipDao()
    }

    // ============================================================================
    // NEW DAOs for Feature 017 (Projects, Tasks, Issues, Comments, Outbox)
    // ============================================================================

    @Provides
    @Singleton
    fun provideProjectDao(database: AppDatabase): ProjectDao {
        return database.projectDao()
    }

    @Provides
    @Singleton
    fun provideTaskDao(database: AppDatabase): TaskDao {
        return database.taskDao()
    }

    @Provides
    @Singleton
    fun provideIssueDao(database: AppDatabase): IssueDao {
        return database.issueDao()
    }

    @Provides
    @Singleton
    fun provideCommentDao(database: AppDatabase): CommentDao {
        return database.commentDao()
    }

    @Provides
    @Singleton
    fun provideOutboxDao(database: AppDatabase): OutboxDao {
        return database.outboxDao()
    }

    @Provides
    @Singleton
    fun provideTaskDependencyDao(database: AppDatabase): TaskDependencyDao {
        return database.taskDependencyDao()
    }

    // ============================================================================
    // NEW DAOs for Feature 019 Phase 7 (Workspace Switch Queue)
    // ============================================================================

    @Provides
    @Singleton
    fun provideWorkspaceSwitchQueueDao(database: AppDatabase): com.daylink.app.data.local.dao.WorkspaceSwitchQueueDao {
        return database.workspaceSwitchQueueDao()
    }

    // ============================================================================
    // NEW DAOs for Feature 020 (Notion-Inspired UI)
    // ============================================================================

    @Provides
    @Singleton
    fun provideSpaceDao(database: AppDatabase): SpaceDao {
        return database.spaceDao()
    }

    @Provides
    @Singleton
    fun providePageDao(database: AppDatabase): PageDao {
        return database.pageDao()
    }

    @Provides
    @Singleton
    fun provideBlockDao(database: AppDatabase): BlockDao {
        return database.blockDao()
    }

    @Provides
    @Singleton
    fun provideFavoriteDao(database: AppDatabase): FavoriteDao {
        return database.favoriteDao()
    }

    @Provides
    @Singleton
    fun provideDatabaseViewDao(database: AppDatabase): DatabaseViewDao {
        return database.databaseViewDao()
    }

    @Provides
    @Singleton
    fun provideSyncQueueDao(database: AppDatabase): SyncQueueDao {
        return database.syncQueueDao()
    }

    // ============================================================================
    // NEW DAOs for Feature 030/031/033 (Notifications System)
    // ============================================================================

    @Provides
    @Singleton
    fun provideNotificationDao(database: AppDatabase): com.daylink.app.data.local.dao.NotificationDao {
        return database.notificationDao()
    }

    @Provides
    @Singleton
    fun provideNotificationSyncStateDao(database: AppDatabase): com.daylink.app.data.local.dao.NotificationSyncStateDao {
        return database.notificationSyncStateDao()
    }

    @Provides
    @Singleton
    fun provideForwardingStatusDao(database: AppDatabase): com.daylink.app.data.local.dao.ForwardingStatusDao {
        return database.forwardingStatusDao()
    }

    @Provides
    @Singleton
    fun provideWorkspaceSettingsDao(database: AppDatabase): com.daylink.app.data.local.dao.WorkspaceSettingsDao {
        return database.workspaceSettingsDao()
    }

    // ============================================================================
    // NEW DAOs for Feature 039 (Advanced Notification Filters)
    // ============================================================================

    @Provides
    @Singleton
    fun provideAdvancedNotificationFilterDao(database: AppDatabase): com.daylink.app.data.local.dao.AdvancedNotificationFilterDao {
        return database.advancedNotificationFilterDao()
    }

    // ============================================================================
    // NEW DAOs for Notes Module
    // ============================================================================

    @Provides
    @Singleton
    fun provideNoteDao(database: AppDatabase): NoteDao {
        return database.noteDao()
    }

    // ============================================================================
    // NEW DAOs for Feature 096 (Android Chat Frontend - Phase 7, 8)
    // ============================================================================

    @Provides
    @Singleton
    fun provideRoomMembershipDao(database: AppDatabase): com.daylink.app.data.chat.dao.RoomMembershipDao {
        return database.matrixRoomMembershipDao()
    }
}
