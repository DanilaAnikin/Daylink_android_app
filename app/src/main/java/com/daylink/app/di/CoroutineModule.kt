package com.daylink.app.di

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import javax.inject.Singleton

/**
 * CoroutineModule - Hilt module for coroutine dispatchers
 *
 * Provides:
 * - IO Dispatcher for IO-bound operations (database, network)
 * - Main Dispatcher for UI operations
 * - Default Dispatcher for CPU-intensive operations
 */
@Module
@InstallIn(SingletonComponent::class)
object CoroutineModule {

    /**
     * Provides IO dispatcher for IO-bound operations.
     * Used for database queries, network calls, and file operations.
     */
    @Provides
    @IoDispatcher
    @Singleton
    fun provideIoDispatcher(): CoroutineDispatcher {
        return Dispatchers.IO
    }

    /**
     * Provides Main dispatcher for UI operations.
     * Used for updating UI components and running on the main thread.
     */
    @Provides
    @MainDispatcher
    @Singleton
    fun provideMainDispatcher(): CoroutineDispatcher {
        return Dispatchers.Main
    }

    /**
     * Provides Default dispatcher for CPU-intensive operations.
     * Used for computational work and data processing.
     */
    @Provides
    @DefaultDispatcher
    @Singleton
    fun provideDefaultDispatcher(): CoroutineDispatcher {
        return Dispatchers.Default
    }
}
