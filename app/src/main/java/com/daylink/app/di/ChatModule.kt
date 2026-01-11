// di/ChatModule.kt
package com.daylink.app.di

import com.daylink.app.data.AppDatabase
import com.daylink.app.data.chat.dao.ChatRoomDao
import com.daylink.app.data.chat.dao.ChatMessageDao
import com.daylink.app.data.chat.dao.OutboxMessageDao
import com.daylink.app.data.chat.dao.UnreadStatusDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Hilt DI module for Matrix chat feature DAOs and repositories
 *
 * ## Feature 096: Android Chat Frontend
 * Provides database access objects for Matrix-based chat system.
 *
 * ## Provided Dependencies
 * - ChatRoomDao: Room data access for chat rooms
 * - ChatMessageDao: Message data access
 * - OutboxMessageDao: Outbound message queue access
 * - UnreadStatusDao: Unread status and read receipts
 *
 * ## Future Additions (Phase 3+)
 * - MatrixRepository: Matrix sync and room management
 * - ChatRoomRepository: Room list and details
 * - ChatMessageRepository: Message sending and receiving
 */
@Module
@InstallIn(SingletonComponent::class)
object ChatModule {

    /**
     * Provide ChatRoomDao singleton
     *
     * @param database App database instance
     * @return ChatRoomDao for room operations
     */
    @Provides
    @Singleton
    fun provideChatRoomDao(database: AppDatabase): ChatRoomDao {
        return database.matrixChatRoomDao()
    }

    /**
     * Provide ChatMessageDao singleton
     *
     * @param database App database instance
     * @return ChatMessageDao for message operations
     */
    @Provides
    @Singleton
    fun provideChatMessageDao(database: AppDatabase): ChatMessageDao {
        return database.matrixChatMessageDao()
    }

    /**
     * Provide OutboxMessageDao singleton
     *
     * @param database App database instance
     * @return OutboxMessageDao for outbox queue operations
     */
    @Provides
    @Singleton
    fun provideOutboxMessageDao(database: AppDatabase): OutboxMessageDao {
        return database.matrixOutboxMessageDao()
    }

    /**
     * Provide UnreadStatusDao singleton
     *
     * @param database App database instance
     * @return UnreadStatusDao for unread status operations
     */
    @Provides
    @Singleton
    fun provideUnreadStatusDao(database: AppDatabase): UnreadStatusDao {
        return database.matrixUnreadStatusDao()
    }

    // TODO: Phase 3 - Add repository providers
    // - MatrixRepository (Matrix sync, room creation)
    // - ChatRoomRepository (room list, details)
    // - ChatMessageRepository (send, receive, pagination)
}
