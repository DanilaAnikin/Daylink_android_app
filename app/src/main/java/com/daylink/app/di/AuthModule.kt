package com.daylink.app.di

import android.content.Context
import com.daylink.app.analytics.AuthMetrics
import com.daylink.app.analytics.AuthMonitoring
import com.daylink.app.auth.oidc.OidcAuthManager
import com.daylink.app.auth.oidc.OidcTokenRefreshManager
import com.daylink.app.auth.oidc.OidcTokenStorage
import com.daylink.app.data.config.ServerConfigDataSource
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * AuthModule - Hilt DI module for OIDC authentication dependencies
 *
 * Purpose: Provides singleton instances of authentication managers and storage
 * for consistent state management across the entire application.
 *
 * Feature: 032-fix-android-authentication (Phase 10 - User Story 8)
 * Tasks: T052-T058
 *
 * Dependency Graph:
 * ```
 * OidcTokenStorage (Singleton)
 *     ↓
 * OidcTokenRefreshManager (Singleton)
 *     ↓
 * OidcAuthManager (Singleton)
 *     ↓
 * AuthViewModel (@HiltViewModel)
 * OidcCallbackActivity (@AndroidEntryPoint)
 * AuthInterceptor (via NetworkModule)
 * ```
 *
 * Key Benefits:
 * - Singleton pattern ensures ONE instance of each manager app-wide
 * - Prevents state inconsistencies from multiple manager instances
 * - Enables easy testing via dependency replacement
 * - Reduces boilerplate code (no manual instantiation)
 * - Centralized dependency management
 *
 * Architecture:
 * - OidcTokenStorage: Secure encrypted storage for tokens
 * - OidcTokenRefreshManager: Automatic token refresh with Mutex
 * - OidcAuthManager: OIDC authorization flow with AppAuth + Chrome Custom Tabs
 *
 * @see OidcTokenStorage for token encryption and persistence
 * @see OidcTokenRefreshManager for automatic refresh with 60-second buffer
 * @see OidcAuthManager for OIDC authorization code flow with PKCE
 */
@Module
@InstallIn(SingletonComponent::class)
object AuthModule {

    /**
     * Provide ServerConfigDataSource as singleton
     *
     * Provides access to server configuration (dynamic URL resolution).
     * Used by authentication components to get the correct auth service URL.
     *
     * @param context Application context
     * @return Singleton instance of ServerConfigDataSource
     */
    @Provides
    @Singleton
    fun provideServerConfigDataSource(
        @ApplicationContext context: Context
    ): ServerConfigDataSource {
        return ServerConfigDataSource(context)
    }

    /**
     * T055: Provide OidcTokenStorage as singleton
     *
     * Provides secure encrypted storage for OIDC tokens using EncryptedSharedPreferences.
     * Single source of truth for token state across all app components.
     *
     * Security:
     * - AES256-GCM encryption with Android Keystore
     * - Hardware-backed master key on supported devices
     * - No backup to cloud or ADB
     *
     * @param context Application context (not Activity context to avoid memory leaks)
     * @return Singleton instance of OidcTokenStorage
     */
    @Provides
    @Singleton
    fun provideOidcTokenStorage(
        @ApplicationContext context: Context
    ): OidcTokenStorage {
        return OidcTokenStorage(context)
    }

    /**
     * T054: Provide OidcTokenRefreshManager as singleton
     *
     * Provides automatic token refresh manager with Mutex-based concurrency control.
     * Ensures only ONE refresh operation per wave, preventing race conditions.
     *
     * Features:
     * - 60-second expiration buffer (refreshes before token expires)
     * - Refresh token rotation (new refresh token on each refresh)
     * - Exponential backoff retry (3 attempts: 1s, 2s, 4s)
     * - 30-second timeout for refresh operations
     * - Mutex prevents concurrent refreshes
     * - Dynamic auth URL resolution via ServerConfigDataSource
     *
     * Performance target: Token refresh < 1s
     *
     * @param context Application context
     * @param tokenStorage Injected OidcTokenStorage singleton
     * @param serverConfigDataSource Injected ServerConfigDataSource singleton for dynamic URL resolution
     * @return Singleton instance of OidcTokenRefreshManager
     */
    @Provides
    @Singleton
    fun provideOidcTokenRefreshManager(
        @ApplicationContext context: Context,
        tokenStorage: OidcTokenStorage,
        serverConfigDataSource: ServerConfigDataSource
    ): OidcTokenRefreshManager {
        return OidcTokenRefreshManager(context, serverConfigDataSource)
    }

    /**
     * T053: Provide OidcAuthManager as singleton
     *
     * Provides OIDC authorization manager for OAuth 2.0/OIDC authentication flow.
     * Handles Chrome Custom Tabs, PKCE, state validation, and token exchange.
     *
     * Features:
     * - PKCE (Proof Key for Code Exchange) for authorization code protection
     * - Chrome Custom Tabs for phishing resistance
     * - State parameter for CSRF protection
     * - OIDC discovery with 24-hour cache
     * - Server-side token revocation on logout
     *
     * Performance targets:
     * - Chrome Custom Tabs launch: < 500ms
     * - Token exchange: < 2s
     * - Total authentication time: < 10s
     *
     * @param context Application context
     * @param tokenStorage Injected OidcTokenStorage singleton
     * @return Singleton instance of OidcAuthManager
     */
    @Provides
    @Singleton
    fun provideOidcAuthManager(
        @ApplicationContext context: Context,
        tokenStorage: OidcTokenStorage
    ): OidcAuthManager {
        return OidcAuthManager(context)
    }

    /**
     * Provide AuthMetrics as singleton
     *
     * Provides Firebase Analytics integration for authentication metrics tracking.
     * Tracks login success/failure, token refresh, logout, and timeout events.
     *
     * Features (Feature 032 - Phase 12, Task T074):
     * - Login success/failure tracking by error type
     * - Token refresh success/failure tracking
     * - Timeout rate monitoring
     * - Batched reporting (every 5 events or 30 seconds)
     *
     * @param context Application context
     * @return Singleton instance of AuthMetrics
     */
    @Provides
    @Singleton
    fun provideAuthMetrics(
        @ApplicationContext context: Context
    ): AuthMetrics {
        return AuthMetrics(context)
    }

    /**
     * Provide AuthMonitoring as singleton
     *
     * Provides centralized monitoring for authentication operations with Firebase integration.
     *
     * Features (Feature 032 - Phase 12, Tasks T075-T076):
     * - T075: Firebase Crashlytics error logging with context
     * - T076: Firebase Performance Monitoring traces
     * - Error categorization (network, credentials, server, timeout, client)
     * - Performance target validation
     *
     * @param authMetrics Injected AuthMetrics singleton
     * @return Singleton instance of AuthMonitoring
     */
    @Provides
    @Singleton
    fun provideAuthMonitoring(
        authMetrics: AuthMetrics
    ): AuthMonitoring {
        return AuthMonitoring(authMetrics)
    }
}
