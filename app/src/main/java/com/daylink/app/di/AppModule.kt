package com.daylink.app.di

import android.content.Context
import com.daylink.app.DaylinkApplication
import com.daylink.app.data.AppDatabase
import com.daylink.app.data.auth.SecureTokenStorage
import com.daylink.app.data.chat.*
import com.daylink.app.data.config.ServerHistoryDataSource
import com.daylink.app.network.ChatApiService
import com.daylink.app.network.ChatService
import com.daylink.app.network.RetrofitClient
import com.daylink.app.network.WebSocketManager
import com.daylink.app.repository.DirectMessagingRepository
import com.daylink.app.repository.GroupRepository
import com.google.gson.Gson
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import javax.inject.Singleton

/**
 * Hilt module for app-wide dependencies
 *
 * Provides:
 * - Database and DAOs
 * - Network (API, WebSocket)
 * - Repositories
 * - Application scope
 */
@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideAppDatabase(@ApplicationContext context: Context): AppDatabase {
        return AppDatabase.get(context)
    }

    // ============================================================================
    // DAOs
    // ============================================================================

    @Provides
    @Singleton
    fun provideDirectConversationDao(database: AppDatabase): DirectConversationDao {
        return database.directConversationDao()
    }

    @Provides
    @Singleton
    fun provideChatMessageDao(database: AppDatabase): com.daylink.app.data.chat.ChatMessageDao {
        return database.chatChatMessageDao()
    }

    @Provides
    @Singleton
    fun provideUnreadStatusDao(database: AppDatabase): UnreadStatusDao {
        return database.unreadStatusDao()
    }

    @Provides
    @Singleton
    fun provideOutboxMessageDao(database: AppDatabase): OutboxMessageDao {
        return database.outboxMessageDao()
    }

    @Provides
    @Singleton
    fun provideUserDao(database: AppDatabase): UserDao {
        return database.chatUserDao()
    }

    @Provides
    @Singleton
    fun provideGroupConversationDao(database: AppDatabase): GroupConversationDao {
        return database.groupConversationDao()
    }

    @Provides
    @Singleton
    fun provideGroupMembershipDao(database: AppDatabase): GroupMembershipDao {
        return database.groupMembershipDao()
    }

    @Provides
    @Singleton
    fun provideMessageMentionDao(database: AppDatabase): MessageMentionDao {
        return database.messageMentionDao()
    }

    // ============================================================================
    // Network
    // ============================================================================
    // NOTE: OkHttpClient is now provided by NetworkModule with enhanced interceptors
    // (DynamicBaseUrlInterceptor, AuthInterceptor, logging)

    @Provides
    @Singleton
    fun provideChatService(@ApplicationContext context: Context): ChatService {
        return RetrofitClient.getApiService(context)
    }

    @Provides
    @Singleton
    fun provideChatApiService(retrofit: Retrofit): ChatApiService {
        // Use the NetworkModule's Retrofit instance which has kotlinx.serialization configured
        // This ensures @SerialName annotations work correctly for RoomInfo and other models
        return retrofit.create(ChatApiService::class.java)
    }

    @Provides
    @Singleton
    fun provideWebSocketManager(
        @ApplicationContext context: Context,
        okHttpClient: OkHttpClient,
        coroutineScope: CoroutineScope,
        networkMonitor: com.daylink.app.util.NetworkMonitor,
        gson: Gson
    ): WebSocketManager {
        return WebSocketManager(context, okHttpClient, coroutineScope, networkMonitor, gson)
    }

    // ============================================================================
    // Utilities
    // ============================================================================

    @Provides
    @Singleton
    fun provideGson(): Gson {
        return Gson()
    }

    @Provides
    @Singleton
    fun provideApplicationScope(): CoroutineScope {
        return CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }

    @Provides
    @Singleton
    fun provideSecureTokenStorage(@ApplicationContext context: Context): SecureTokenStorage {
        return SecureTokenStorage(context)
    }

    // ============================================================================
    // Repositories
    // ============================================================================

    @Provides
    @Singleton
    fun provideDirectMessagingRepository(
        chatApiService: ChatApiService,
        webSocketManager: WebSocketManager,
        directConversationDao: DirectConversationDao,
        chatMessageDao: com.daylink.app.data.chat.ChatMessageDao,
        unreadStatusDao: UnreadStatusDao,
        outboxMessageDao: OutboxMessageDao,
        userDao: UserDao,
        coroutineScope: CoroutineScope,
        gson: Gson
    ): DirectMessagingRepository {
        return DirectMessagingRepository(
            chatApiService = chatApiService,
            webSocketManager = webSocketManager,
            directConversationDao = directConversationDao,
            chatMessageDao = chatMessageDao,
            unreadStatusDao = unreadStatusDao,
            outboxMessageDao = outboxMessageDao,
            userDao = userDao,
            coroutineScope = coroutineScope,
            gson = gson
        )
    }

    @Provides
    @Singleton
    fun provideGroupRepository(
        chatApiService: ChatApiService,
        groupConversationDao: GroupConversationDao,
        groupMembershipDao: GroupMembershipDao,
        userDao: UserDao,
        chatMessageDao: com.daylink.app.data.chat.ChatMessageDao,
        unreadStatusDao: UnreadStatusDao
    ): GroupRepository {
        return GroupRepository(
            chatApiService = chatApiService,
            groupConversationDao = groupConversationDao,
            groupMembershipDao = groupMembershipDao,
            userDao = userDao,
            chatMessageDao = chatMessageDao,
            unreadStatusDao = unreadStatusDao
        )
    }

    @Provides
    @Singleton
    fun provideAuthRepository(@ApplicationContext context: Context): com.daylink.app.repository.AuthRepository {
        return com.daylink.app.repository.AuthRepository(context)
    }

    // ============================================================================
    // Feature 033: Notification System
    // ============================================================================

    @Provides
    @Singleton
    fun provideNotificationEncryptionManager(
        @ApplicationContext context: Context
    ): com.daylink.app.security.NotificationEncryptionManager {
        return com.daylink.app.security.NotificationEncryptionManager(
            context = context
        )
    }

    @Provides
    @Singleton
    fun provideAudioRoutingTtsManager(
        @ApplicationContext context: Context
    ): com.daylink.app.audio.AudioRoutingTtsManager {
        return com.daylink.app.audio.AudioRoutingTtsManager(context)
    }

    // Note: OidcTokenRefreshManager is provided by AuthModule

    // ============================================================================
    // Feature 039: Advanced Notification Filters
    // ============================================================================

    @Provides
    @Singleton
    fun provideAppMetadataManager(
        @ApplicationContext context: Context
    ): com.daylink.app.domain.manager.AppMetadataManager {
        return com.daylink.app.domain.manager.AppMetadataManager(context)
    }

    // ============================================================================
    // Server History
    // ============================================================================

    @Provides
    @Singleton
    fun provideServerHistoryDataSource(
        @ApplicationContext context: Context
    ): ServerHistoryDataSource {
        return ServerHistoryDataSource(context)
    }
}
