package com.daylink.app.di

import javax.inject.Qualifier

/**
 * Qualifier annotation for IO dispatcher.
 * Used for IO-bound operations like database queries and network calls.
 */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class IoDispatcher

/**
 * Qualifier annotation for Main dispatcher.
 * Used for UI operations that must run on the main thread.
 */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class MainDispatcher

/**
 * Qualifier annotation for Default dispatcher.
 * Used for CPU-intensive operations.
 */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class DefaultDispatcher
