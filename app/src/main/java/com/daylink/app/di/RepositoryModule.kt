package com.daylink.app.di

import android.content.Context
import com.daylink.app.data.local.dao.*
import com.daylink.app.data.remote.api.IssuesApi
import com.daylink.app.data.remote.api.NotesApi
import com.daylink.app.data.remote.api.ProjectsApi
import com.daylink.app.data.remote.api.TasksApi
import com.daylink.app.data.repository.*
import com.daylink.app.domain.repository.NotesRepository
import com.daylink.app.network.WorkspaceApiService
import com.daylink.app.repository.AuthRepository
import com.daylink.app.util.NetworkMonitor
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * RepositoryModule - Hilt module for repository implementations
 *
 * Provides:
 * - WorkspaceRepository implementation (Phase 5)
 * - ProjectRepository implementation
 * - TaskRepository implementation
 * - IssueRepository implementation
 *
 * NOTE: Implementation classes will be created in Phase 3 (US1) and Phase 4 (US2)
 * This module is prepared for dependency injection once implementations are ready
 */
@Module
@InstallIn(SingletonComponent::class)
object RepositoryModule {

    // ============================================================================
    // Repository implementations
    // ============================================================================

    @Provides
    @Singleton
    fun provideWorkspaceRepository(
        @ApplicationContext context: Context,
        workspaceDao: WorkspaceDao,
        membershipDao: WorkspaceMembershipDao,
        outboxDao: OutboxDao,
        workspaceApi: WorkspaceApiService,
        authRepository: AuthRepository,
        networkMonitor: NetworkMonitor
    ): WorkspaceRepository {
        return WorkspaceRepositoryImpl(
            context = context,
            workspaceDao = workspaceDao,
            membershipDao = membershipDao,
            outboxDao = outboxDao,
            workspaceApi = workspaceApi,
            authRepository = authRepository,
            networkMonitor = networkMonitor
        )
    }

    @Provides
    @Singleton
    fun provideProjectRepository(
        projectDao: ProjectDao,
        projectsApi: ProjectsApi,
        outboxDao: OutboxDao,
        networkMonitor: NetworkMonitor,
        workspaceDao: WorkspaceDao,
        workspaceMembershipDao: WorkspaceMembershipDao,
        authRepository: AuthRepository
    ): ProjectRepository {
        return ProjectRepositoryImpl(
            projectDao = projectDao,
            projectsApi = projectsApi,
            outboxDao = outboxDao,
            networkMonitor = networkMonitor,
            workspaceDao = workspaceDao,
            workspaceMembershipDao = workspaceMembershipDao,
            authRepository = authRepository
        )
    }

    @Provides
    @Singleton
    fun provideTaskRepository(
        taskDao: TaskDao,
        projectDao: ProjectDao,
        taskDependencyDao: TaskDependencyDao,
        tasksApi: TasksApi,
        outboxDao: OutboxDao,
        networkMonitor: NetworkMonitor
    ): TaskRepository {
        return TaskRepositoryImpl(
            taskDao = taskDao,
            projectDao = projectDao,
            taskDependencyDao = taskDependencyDao,
            tasksApi = tasksApi,
            outboxDao = outboxDao,
            networkMonitor = networkMonitor
        )
    }

    @Provides
    @Singleton
    fun provideIssueRepository(
        issueDao: IssueDao,
        commentDao: CommentDao,
        outboxDao: OutboxDao,
        issuesApi: IssuesApi,
        tasksApi: TasksApi,
        networkMonitor: NetworkMonitor,
        workspaceDao: WorkspaceDao,
        workspaceMembershipDao: WorkspaceMembershipDao,
        authRepository: AuthRepository
    ): IssueRepository {
        return IssueRepositoryImpl(
            issueDao = issueDao,
            commentDao = commentDao,
            outboxDao = outboxDao,
            issuesApi = issuesApi,
            tasksApi = tasksApi,
            networkMonitor = networkMonitor,
            workspaceDao = workspaceDao,
            workspaceMembershipDao = workspaceMembershipDao,
            authRepository = authRepository
        )
    }

    // Note: Spaces are UI-only sections in the frontend, not database entities
    // SpaceRepository and provideSpaceRepository removed

    // ============================================================================
    // NEW: Feature 020 - WorkspaceRepositoryNavigation for Notion-inspired UI
    // ============================================================================

    @Provides
    @Singleton
    fun provideWorkspaceRepositoryNavigation(
        workspaceDao: WorkspaceDao,
        spaceDao: SpaceDao,
        projectDao: ProjectDao,
        pageDao: PageDao
    ): com.daylink.app.data.repository.WorkspaceRepositoryNavigation {
        return com.daylink.app.data.repository.WorkspaceRepositoryNavigation(
            workspaceDao = workspaceDao,
            spaceDao = spaceDao,
            projectDao = projectDao,
            pageDao = pageDao
        )
    }

    // ============================================================================
    // NEW: Feature 033 - Android Notifications System
    // ============================================================================

    @Provides
    @Singleton
    fun provideWorkspaceSettingsRepository(
        workspaceSettingsDao: com.daylink.app.data.local.dao.WorkspaceSettingsDao
    ): com.daylink.app.data.repository.WorkspaceSettingsRepository {
        return com.daylink.app.data.repository.WorkspaceSettingsRepository(
            workspaceSettingsDao = workspaceSettingsDao
        )
    }

    @Provides
    @Singleton
    fun provideNotificationRepository(
        notificationDao: com.daylink.app.data.local.dao.NotificationDao,
        syncStateDao: com.daylink.app.data.local.dao.NotificationSyncStateDao,
        encryptionManager: com.daylink.app.security.NotificationEncryptionManager,
        apiService: com.daylink.app.network.NotificationApiService,
        workspaceSettingsRepository: com.daylink.app.data.repository.WorkspaceSettingsRepository,
        installedAppsApi: com.daylink.app.data.remote.api.InstalledAppsApi,
        gson: com.google.gson.Gson,
        database: com.daylink.app.data.AppDatabase
    ): com.daylink.app.data.repository.NotificationRepository {
        return com.daylink.app.data.repository.NotificationRepositoryImpl(
            notificationDao = notificationDao,
            syncStateDao = syncStateDao,
            encryptionManager = encryptionManager,
            apiService = apiService,
            workspaceSettingsRepository = workspaceSettingsRepository,
            installedAppsApi = installedAppsApi,
            gson = gson,
            database = database
        )
    }

    // ============================================================================
    // NEW: Notes Feature - Android Notes Application
    // ============================================================================

    @Provides
    @Singleton
    fun provideNotesRepository(
        noteDao: NoteDao,
        notesApi: NotesApi,
        outboxDao: OutboxDao,
        networkMonitor: NetworkMonitor
    ): NotesRepository {
        return NotesRepositoryImpl(
            noteDao = noteDao,
            notesApi = notesApi,
            outboxDao = outboxDao,
            networkMonitor = networkMonitor
        )
    }

    // ============================================================================
    // NEW: Advanced Notification Filters
    // ============================================================================

    @Provides
    @Singleton
    fun provideAdvancedNotificationFilterRepository(
        filterDao: com.daylink.app.data.local.dao.AdvancedNotificationFilterDao,
        filterApi: com.daylink.app.data.remote.api.AdvancedNotificationFiltersApi,
        notificationRepository: com.daylink.app.data.repository.NotificationRepository,
        @IoDispatcher ioDispatcher: kotlinx.coroutines.CoroutineDispatcher
    ): com.daylink.app.data.repository.AdvancedNotificationFilterRepository {
        return com.daylink.app.data.repository.AdvancedNotificationFilterRepository(
            filterDao = filterDao,
            filterApi = filterApi,
            notificationRepository = notificationRepository,
            ioDispatcher = ioDispatcher
        )
    }
}
