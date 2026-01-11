# Auth Monitoring Integration Guide

**Feature**: 032-fix-android-authentication (Phase 12)
**Tasks**: T074-T076
**Status**: Implementation Guide

## Overview

This document provides integration instructions for Firebase Analytics, Crashlytics, and Performance Monitoring in the Android authentication system.

## Components Created

1. **AuthMetrics.kt** (T074) - Firebase Analytics event tracking
2. **AuthMonitoring.kt** (T075-T076) - Crashlytics + Performance Monitoring integration

## Integration Points

### 1. OidcAuthManager Integration

**Methods to update**:
- `performAuthorizationRequest()` - Track Chrome Custom Tabs launch
- `performTokenExchange()` - Track token exchange with performance
- `revokeTokens()` - Track logout

**Example Integration**:

```kotlin
// In OidcAuthManager constructor, inject AuthMonitoring
class OidcAuthManager(
    context: Context,
    private val authMonitoring: AuthMonitoring  // Add this parameter
) {
    // ... existing code ...

    /**
     * Launch Chrome Custom Tabs for authorization (with monitoring)
     */
    fun performAuthorizationRequest(activity: Activity) {
        val trace = authMonitoring.startTrace(AuthMonitoring.TRACE_CHROME_LAUNCH)
        val startTime = System.currentTimeMillis()

        try {
            // ... existing Chrome Custom Tabs launch code ...

            val launchDuration = System.currentTimeMillis() - startTime
            trace.putAttribute("client_id", BuildConfig.CLIENT_ID)
            trace.stop()

            authMonitoring.checkPerformanceTarget(
                AuthMonitoring.TRACE_CHROME_LAUNCH,
                launchDuration,
                AuthMonitoring.TARGET_CHROME_LAUNCH_MS
            )

            authMonitoring.logBreadcrumb("Chrome Custom Tabs launched successfully")
        } catch (e: Exception) {
            trace.stop()
            authMonitoring.trackError(
                e,
                "login",
                mapOf("step" to "chrome_launch"),
                System.currentTimeMillis() - startTime
            )
            throw e
        }
    }

    /**
     * Exchange authorization code for tokens (with monitoring)
     */
    suspend fun performTokenExchange(code: String, state: String): AuthState {
        val trace = authMonitoring.startTrace(AuthMonitoring.TRACE_TOKEN_EXCHANGE)
        val startTime = System.currentTimeMillis()

        try {
            authMonitoring.logBreadcrumb("Starting token exchange")

            // ... existing token exchange code ...

            val duration = System.currentTimeMillis() - startTime
            trace.putAttribute("has_refresh_token", authState.refreshToken != null)
            trace.stop()

            authMonitoring.trackOperationSuccess("login", duration)
            authMonitoring.checkPerformanceTarget(
                AuthMonitoring.TRACE_TOKEN_EXCHANGE,
                duration,
                AuthMonitoring.TARGET_TOKEN_EXCHANGE_MS
            )

            return authState
        } catch (e: Exception) {
            val duration = System.currentTimeMillis() - startTime
            trace.putAttribute("error_type", e.javaClass.simpleName)
            trace.stop()

            authMonitoring.trackError(
                e,
                "login",
                mapOf("step" to "token_exchange", "code_length" to code.length.toString()),
                duration
            )

            throw e
        }
    }

    /**
     * Revoke tokens on logout (with monitoring)
     */
    suspend fun revokeTokens(): Boolean {
        val trace = authMonitoring.startTrace(AuthMonitoring.TRACE_LOGOUT)
        val startTime = System.currentTimeMillis()

        try {
            authMonitoring.logBreadcrumb("Starting token revocation")

            // ... existing revocation code ...

            val duration = System.currentTimeMillis() - startTime
            trace.putAttribute("revoked_on_server", success)
            trace.stop()

            authMonitoring.trackOperationSuccess("logout", duration)

            return success
        } catch (e: Exception) {
            val duration = System.currentTimeMillis() - startTime
            trace.stop()

            authMonitoring.trackError(
                e,
                "logout",
                mapOf("step" to "revocation"),
                duration
            )

            // Continue with local token clearing even if revocation failed
            return false
        } finally {
            // Always clear local tokens
            tokenStorage.clear()
        }
    }
}
```

### 2. OidcTokenRefreshManager Integration

**Methods to update**:
- `refreshTokenIfNeeded()` - Track refresh attempts and performance

**Example Integration**:

```kotlin
// In OidcTokenRefreshManager constructor, inject AuthMonitoring
class OidcTokenRefreshManager(
    context: Context,
    private val authMonitoring: AuthMonitoring  // Add this parameter
) {
    // ... existing code ...

    /**
     * Refresh token if needed (with monitoring)
     */
    suspend fun refreshTokenIfNeeded(): AuthState? {
        val trace = authMonitoring.startTrace(AuthMonitoring.TRACE_TOKEN_REFRESH)
        val startTime = System.currentTimeMillis()

        authMonitoring.logBreadcrumb("Checking token expiration")

        // Check if refresh needed
        if (!needsRefresh()) {
            trace.putAttribute("refresh_needed", "false")
            trace.stop()
            return null  // Token still valid
        }

        authMonitoring.logBreadcrumb("Token refresh needed, acquiring mutex")

        return refreshMutex.withLock {
            try {
                authMonitoring.logBreadcrumb("Mutex acquired, starting refresh")

                // ... existing refresh code ...

                val duration = System.currentTimeMillis() - startTime
                trace.putAttribute("refresh_needed", "true")
                trace.putAttribute("new_token_issued", "true")
                trace.stop()

                authMonitoring.trackOperationSuccess("token_refresh", duration)
                authMonitoring.checkPerformanceTarget(
                    AuthMonitoring.TRACE_TOKEN_REFRESH,
                    duration,
                    AuthMonitoring.TARGET_TOKEN_REFRESH_MS
                )

                newAuthState
            } catch (e: Exception) {
                val duration = System.currentTimeMillis() - startTime
                trace.putAttribute("error_type", e.javaClass.simpleName)
                trace.stop()

                authMonitoring.trackError(
                    e,
                    "token_refresh",
                    mapOf("has_refresh_token" to (refreshToken != null).toString()),
                    duration
                )

                throw e
            }
        }
    }
}
```

### 3. Update AuthModule Providers

**Update providers to inject AuthMonitoring**:

```kotlin
@Provides
@Singleton
fun provideOidcAuthManager(
    @ApplicationContext context: Context,
    tokenStorage: OidcTokenStorage,
    authMonitoring: AuthMonitoring  // Add this
): OidcAuthManager {
    return OidcAuthManager(context, authMonitoring)
}

@Provides
@Singleton
fun provideOidcTokenRefreshManager(
    @ApplicationContext context: Context,
    tokenStorage: OidcTokenStorage,
    authMonitoring: AuthMonitoring  // Add this
): OidcTokenRefreshManager {
    return OidcTokenRefreshManager(context, authMonitoring)
}
```

## Firebase Analytics Events

**Automatically tracked by AuthMetrics**:

| Event Name | Parameters | Trigger |
|------------|------------|---------|
| `auth_login_attempt` | operation | User taps login button |
| `auth_login_success` | operation, duration_ms, success | Token exchange completes |
| `auth_login_failure` | operation, error_type, duration_ms | Login fails at any stage |
| `auth_token_refresh_success` | operation, duration_ms, success | Token refresh succeeds |
| `auth_token_refresh_failure` | operation, error_type, duration_ms | Token refresh fails |
| `auth_logout` | operation, success, duration_ms | User logs out |
| `auth_timeout` | operation | Operation exceeds 30s timeout |
| `auth_metrics_batch` | All counters, success rates | Every 5 events or 30s |

## Firebase Crashlytics Context

**Automatically set for each error**:

- `operation`: login / token_refresh / logout
- `error_type`: network / credentials / server / timeout / client / unknown
- `duration_ms`: Duration before failure
- Custom context from caller (e.g., step, client_id, server_url)

## Firebase Performance Traces

**Automatically tracked**:

| Trace Name | Target | Attributes |
|------------|--------|------------|
| `auth_chrome_launch` | <500ms | client_id, error_type (if failed) |
| `auth_token_exchange` | <2s | has_refresh_token, error_type (if failed) |
| `auth_token_refresh` | <1s | refresh_needed, new_token_issued, error_type (if failed) |
| `auth_logout` | <3s | revoked_on_server, error_type (if failed) |
| `auth_oidc_discovery` | <2s | cache_hit, error_type (if failed) |

## Testing

**Unit Tests** (add to existing test files):

```kotlin
@Test
fun `performTokenExchange tracks success metrics`() = runTest {
    // Arrange
    val authMonitoring = mockk<AuthMonitoring>(relaxed = true)
    val manager = OidcAuthManager(context, authMonitoring)

    // Act
    manager.performTokenExchange(code, state)

    // Assert
    verify {
        authMonitoring.startTrace(AuthMonitoring.TRACE_TOKEN_EXCHANGE)
        authMonitoring.trackOperationSuccess("login", any())
        authMonitoring.checkPerformanceTarget(any(), any(), any())
    }
}

@Test
fun `performTokenExchange tracks failure metrics`() = runTest {
    // Arrange
    val authMonitoring = mockk<AuthMonitoring>(relaxed = true)
    val manager = OidcAuthManager(context, authMonitoring)

    // Simulate network error
    coEvery { authService.performTokenRequest(any(), any()) } throws UnknownHostException()

    // Act & Assert
    assertThrows<OidcAuthException.NetworkException> {
        manager.performTokenExchange(code, state)
    }

    verify {
        authMonitoring.trackError(
            any<UnknownHostException>(),
            "login",
            any(),
            any()
        )
    }
}
```

**Integration Tests**:

```kotlin
@Test
fun `full login flow reports metrics correctly`() = runTest {
    // Arrange
    val authMetrics = AuthMetrics(context)
    val authMonitoring = AuthMonitoring(authMetrics)
    val manager = OidcAuthManager(context, authMonitoring)

    // Act
    manager.performAuthorizationRequest(activity)
    manager.performTokenExchange(code, state)

    // Assert
    val metrics = authMetrics.getMetrics()
    assertEquals(1, metrics["login_attempts"])
    assertEquals(1, metrics["login_successes"])
    assertEquals(0, metrics["login_failures_network"])
}
```

## Validation

**After integration, verify**:

1. **Firebase Analytics Dashboard**:
   - Events appear within 24 hours
   - `auth_login_success`, `auth_login_failure`, `auth_token_refresh_success` events present
   - Success rates visible in custom reports

2. **Firebase Crashlytics Dashboard**:
   - Non-fatal errors logged with context
   - Custom keys visible: `operation`, `error_type`, `duration_ms`
   - Breadcrumbs show auth flow steps

3. **Firebase Performance Dashboard**:
   - Traces appear for each operation
   - p50, p90, p99 latencies tracked
   - Performance targets met (p99 < targets)

4. **Logcat Output**:
   ```
   AuthMetrics: Login success tracked (duration: 1234ms, total: 1)
   AuthMonitoring: Performance target met - trace=auth_token_exchange, actual=1234ms, target=2000ms
   AuthMonitoring: Breadcrumb - Token exchange successful
   ```

## Notes

- AuthMonitoring is injected as singleton via Hilt
- Performance traces must be stopped in finally blocks
- Error tracking is automatic (categorizes based on exception type)
- Metrics batching happens every 5 events or 30 seconds
- No PII (email, tokens) is logged to Firebase

## TODO for Implementation

Due to the size and complexity of OidcAuthManager and OidcTokenRefreshManager, the full integration requires:

1. Add `authMonitoring: AuthMonitoring` parameter to constructors
2. Update Hilt providers in AuthModule to inject AuthMonitoring
3. Wrap each operation with performance traces
4. Add error tracking in catch blocks
5. Track success metrics in success paths
6. Add breadcrumbs at key points

This document serves as the integration blueprint. The actual code changes should be made carefully to avoid disrupting the existing authentication flow.
