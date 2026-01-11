# Android Re-login Bug Analysis

## Problem Description

When a user logs in normally, the app works correctly - workspaces, spaces, and data load as expected. However, when the user:

1. Goes to Settings screen
2. Signs out (which leads to login tab)
3. Logs in with a **DIFFERENT server name** (e.g., first login was `dev2.daylink.ai`, second login is `staging.daylink.ai`)

The app does NOT load the correct data:
- **Workspace shows the same as on the first server** (stale data from old server)
- **Space is not even loaded** (remains null or stale)
- **Some data are not present** at all

This indicates that data from the previous server persists after logout and interferes with data from the new server.

---

## Root Cause Analysis

### Bug 1: Hilt Singleton API Services Not Recreated on Server Change

**Location**: `/home/anakin/programming/WORK/daylink/daylink/apps/android/app/src/main/java/com/daylink/app/di/NetworkModule.kt`

**Lines**: 241-270 (provideRetrofit), 278-338 (API service providers)

**Issue**:
- Hilt provides API services as `@Singleton` instances
- These singletons are created once and cached for the app's lifetime
- When server URL changes (via logout → re-login with different server), the cached Retrofit instances still point to the old server
- The `DynamicBaseUrlInterceptor` does read fresh config on each request, BUT the interceptor logic has a critical flaw:
  - Line 117-124 in `NetworkModule.kt`: When `usesInstanceDiscovery=true`, it only rewrites the URL if hosts don't match
  - On first login to `dev2.daylink.ai`, the interceptor sets host to `dev2.daylink.ai`
  - On logout → re-login to `staging.daylink.ai`, the config changes BUT the interceptor still sees the old request host (`dev2.daylink.ai`) and rewrites it
  - However, there's a race condition where some early requests might slip through before the interceptor reads fresh config

**Evidence**:
```kotlin
// Line 241 - Retrofit is a singleton
@Provides
@Singleton
fun provideRetrofit(
    @ApplicationContext context: Context,
    okHttpClient: OkHttpClient
): Retrofit {
    // ...
    val baseUrl = try {
        val dataSource = ServerConfigDataSource(context)
        val config = dataSource.getConfiguration()
        config.backendUrl
    } catch (e: Exception) {
        AppSettings.getServerUrl(context)
    }
    return Retrofit.Builder()
        .baseUrl(baseUrl)  // ❌ BUG: This is set ONCE when Retrofit is created, never updated
        .client(okHttpClient)
        .addConverterFactory(json.asConverterFactory(contentType))
        .build()
}
```

The `baseUrl` is read from config when the Retrofit singleton is created, but this happens only once. When the user logs out and logs in with a different server, the Retrofit singleton is NOT recreated because Hilt caches it.

**Impact**: High - All API calls may target the wrong server

---

### Bug 2: RetrofitClient Singleton Instances Not Cleared

**Location**: `/home/anakin/programming/WORK/daylink/daylink/apps/android/app/src/main/java/com/daylink/app/network/RetrofitClient.kt`

**Lines**: 143-146, 267-413

**Issue**:
- `RetrofitClient` maintains its own singleton instances for API services:
  - `apiServiceInstance`
  - `chatApiServiceInstance`
  - `authApiServiceInstance`
  - `spaceApiServiceInstance`
- These are created lazily and cached
- On logout, the logout flow in `SettingsScreen.kt` (lines 1613-1646) does NOT call `RetrofitClient.invalidateAllCaches()`
- When re-logging with a different server, the cached instances still point to the old server

**Evidence**:
```kotlin
// Line 143-146
private var apiServiceInstance: ChatService? = null
private var chatApiServiceInstance: ChatApiService? = null
private var authApiServiceInstance: AuthApiService? = null
private var spaceApiServiceInstance: SpaceApiService? = null

// Line 406-412 - Method exists but is NEVER called during logout
fun invalidateAllCaches() {
    Log.i(TAG, "Invalidating all cached API service instances due to configuration change")
    apiServiceInstance = null
    chatApiServiceInstance = null
    authApiServiceInstance = null
    spaceApiServiceInstance = null
}
```

**Impact**: Critical - All API services continue using old server URL

---

### Bug 3: OidcTokenStorage OIDC Config Cache Not Cleared on Logout

**Location**: `/home/anakin/programming/WORK/daylink/daylink/apps/android/app/src/main/java/com/daylink/app/auth/oidc/OidcTokenStorage.kt`

**Lines**: 221-232 (clearTokens method)

**Issue**:
- OIDC configuration (discovery metadata like authorization endpoint, token endpoint, jwks_uri) is cached with 30-day TTL (line 60)
- The `clearTokens()` method DOES clear `KEY_OIDC_CONFIG` (line 226)
- However, the logout flow calls `oidcAuthManager.revokeTokens()` which may not use `OidcTokenStorage.clearTokens()`
- Need to verify if `OidcAuthManager.revokeTokens()` properly clears OIDC config cache

**Evidence**:
```kotlin
// Line 221-232
fun clearTokens() {
    try {
        encryptedPrefs.edit().apply {
            remove(KEY_AUTH_STATE)
            remove(KEY_OIDC_CONFIG)  // ✅ GOOD: This is cleared
            apply()
        }
        Log.d(TAG, "All tokens cleared successfully")
    } catch (e: Exception) {
        Log.e(TAG, "Failed to clear tokens", e)
    }
}
```

The method looks correct, but we need to verify that `OidcAuthManager.revokeTokens()` calls this method.

**Impact**: Medium - If OIDC config is not cleared, authentication with new server may use stale endpoints

---

### Bug 4: WorkspaceManager Not Cleared on Logout

**Location**: `/home/anakin/programming/WORK/daylink/daylink/apps/android/app/src/main/java/com/daylink/app/data/config/WorkspaceManager.kt`

**Lines**: 509-521 (clearAllData method), Logout flow

**Issue**:
- `WorkspaceManager` is a Hilt `@Singleton` that holds workspace/space state in memory
- The `clearAllData()` method exists and clears in-memory state + persistent storage
- **CRITICAL BUG**: The logout flow in `SettingsScreen.kt` (lines 1636-1644) creates a NEW instance of `WorkspacePreferences` directly:
  ```kotlin
  val workspacePreferences = com.daylink.app.data.config.WorkspacePreferences(context)
  workspacePreferences.clearAllData()
  ```
- This clears the SharedPreferences storage BUT does NOT clear the in-memory state in the `WorkspaceManager` singleton
- The `WorkspaceManager` singleton persists across logout and continues to hold stale workspace/space IDs

**Evidence**:
```kotlin
// WorkspaceManager.kt - Line 509-521
fun clearAllData(): Boolean {
    Log.d(TAG, "Clearing all workspace data")

    // Clear in-memory state
    _currentWorkspaceId.value = null
    _currentSpaceId.value = null

    // Clear from AppSettings for WorkManager workers
    com.daylink.app.settings.AppSettings.setCurrentWorkspaceId(context, null)

    // Clear persistent storage
    return workspacePreferences.clearAllData()
}
```

The method exists but is NEVER called during logout because:
1. `SettingsScreen` is not a Hilt component and cannot inject `WorkspaceManager`
2. The logout flow directly clears `WorkspacePreferences` storage without clearing the `WorkspaceManager` singleton state

**Impact**: CRITICAL - This is the PRIMARY bug causing stale workspace/space data

---

### Bug 5: AppDatabase.clearAllTables() Called But Room Cache May Persist

**Location**: `/home/anakin/programming/WORK/daylink/daylink/apps/android/app/src/main/java/com/daylink/app/data/AppDatabase.kt`

**Lines**: Logout flow (SettingsScreen.kt lines 1618-1626)

**Issue**:
- The logout flow correctly calls `AppDatabase.get(context).clearAllTables()` (line 1621)
- However, Room may have in-memory query caches that are not cleared by `clearAllTables()`
- Room `Flow` queries auto-update when data changes, but DAOs themselves may cache instances
- If ViewModels are not recreated after logout, they may continue observing stale Room Flows

**Evidence**:
```kotlin
// SettingsScreen.kt - Line 1618-1626
withContext(Dispatchers.IO) {
    try {
        AppDatabase.get(context).clearAllTables()
        android.util.Log.d("SettingsScreen", "Cleared Room database")
    } catch (e: Exception) {
        android.util.Log.e("SettingsScreen", "Failed to clear Room database", e)
    }
}
```

This looks correct, but Room's multi-instance invalidation (line 752-754 in AppDatabase.kt) may not propagate the clear to all observers.

**Impact**: Medium - Room data should be cleared, but observers may not update

---

### Bug 6: Hilt OidcTokenRefreshManager Singleton Not Reset

**Location**: `/home/anakin/programming/WORK/daylink/daylink/apps/android/app/src/main/java/com/daylink/app/di/NetworkModule.kt`

**Lines**: 204-210 (provideOkHttpClient)

**Issue**:
- `OidcTokenRefreshManager` is provided as a Hilt singleton (injected into `AuthInterceptor`)
- This manager may cache authentication state or tokens in memory
- On logout → re-login with different server, the singleton is not recreated
- The manager may continue using stale tokens or state from the old server

**Evidence**:
```kotlin
// Line 204-210
@Provides
@Singleton
fun provideOkHttpClient(
    @ApplicationContext context: Context,
    oidcTokenStorage: com.daylink.app.auth.oidc.OidcTokenStorage,
    oidcTokenRefreshManager: com.daylink.app.auth.oidc.OidcTokenRefreshManager  // ❌ Singleton never reset
): OkHttpClient {
    // ...
}
```

**Impact**: Medium-High - May cause authentication issues with new server

---

## Affected Components

### Data Layer
- `/home/anakin/programming/WORK/daylink/daylink/apps/android/app/src/main/java/com/daylink/app/data/AppDatabase.kt` - Room database (cleared but observers may not update)
- `/home/anakin/programming/WORK/daylink/daylink/apps/android/app/src/main/java/com/daylink/app/data/config/ServerConfigDataSource.kt` - Server config (correctly cleared)
- `/home/anakin/programming/WORK/daylink/daylink/apps/android/app/src/main/java/com/daylink/app/data/config/WorkspacePreferences.kt` - Workspace preferences storage (cleared but in-memory state not cleared)
- `/home/anakin/programming/WORK/daylink/daylink/apps/android/app/src/main/java/com/daylink/app/data/config/WorkspaceManager.kt` - **BUG: Singleton state not cleared**

### Network Layer
- `/home/anakin/programming/WORK/daylink/daylink/apps/android/app/src/main/java/com/daylink/app/di/NetworkModule.kt` - **BUG: Hilt singletons not recreated**
- `/home/anakin/programming/WORK/daylink/daylink/apps/android/app/src/main/java/com/daylink/app/network/RetrofitClient.kt` - **BUG: Singleton instances not invalidated**
- `/home/anakin/programming/WORK/daylink/daylink/apps/android/app/src/main/java/com/daylink/app/network/AuthInterceptor.kt` - Uses stale token manager

### Authentication Layer
- `/home/anakin/programming/WORK/daylink/daylink/apps/android/app/src/main/java/com/daylink/app/auth/oidc/OidcTokenStorage.kt` - OIDC config cleared (verify)
- `/home/anakin/programming/WORK/daylink/daylink/apps/android/app/src/main/java/com/daylink/app/auth/oidc/OidcTokenRefreshManager.kt` - **BUG: Singleton not reset**
- `/home/anakin/programming/WORK/daylink/daylink/apps/android/app/src/main/java/com/daylink/app/auth/oidc/OidcAuthManager.kt` - Need to verify revokeTokens() implementation

### UI Layer
- `/home/anakin/programming/WORK/daylink/daylink/apps/android/app/src/main/java/com/daylink/app/ui/screens/SettingsScreen.kt` - Logout flow (missing critical cleanup calls)

---

## Recommended Fixes

### Fix 1: Clear WorkspaceManager Singleton State on Logout

**File**: `/home/anakin/programming/WORK/daylink/daylink/apps/android/app/src/main/java/com/daylink/app/ui/screens/SettingsScreen.kt`

**Change**: Lines 1636-1644

**Before**:
```kotlin
// 4. Clear workspace preferences (workspace/space IDs)
// Note: WorkspaceManager requires Hilt injection, so we directly use WorkspacePreferences
try {
    val workspacePreferences = com.daylink.app.data.config.WorkspacePreferences(context)
    workspacePreferences.clearAllData()
    android.util.Log.d("SettingsScreen", "Cleared workspace preferences")
} catch (e: Exception) {
    android.util.Log.e("SettingsScreen", "Failed to clear workspace preferences", e)
}
```

**After**:
```kotlin
// 4. Clear workspace manager state (workspace/space IDs)
// Get WorkspaceManager singleton from Application
try {
    val app = context.applicationContext as DaylinkApplication
    val workspaceManager = app.workspaceManager // Need to expose this in DaylinkApplication
    workspaceManager.clearAllData()
    android.util.Log.d("SettingsScreen", "Cleared workspace manager state")
} catch (e: Exception) {
    android.util.Log.e("SettingsScreen", "Failed to clear workspace manager", e)
    // Fallback: clear preferences directly
    val workspacePreferences = com.daylink.app.data.config.WorkspacePreferences(context)
    workspacePreferences.clearAllData()
}
```

**Rationale**: This ensures the in-memory state in `WorkspaceManager` singleton is cleared, not just the persistent storage.

---

### Fix 2: Invalidate RetrofitClient Caches on Logout

**File**: `/home/anakin/programming/WORK/daylink/daylink/apps/android/app/src/main/java/com/daylink/app/ui/screens/SettingsScreen.kt`

**Change**: After line 1616 (after clearing server configuration)

**Before**:
```kotlin
// 1. Clear server configuration (API URLs, auth URLs, etc.)
val serverConfigDataSource = ServerConfigDataSource(context)
serverConfigDataSource.clearConfiguration()
android.util.Log.d("SettingsScreen", "Cleared server configuration")
```

**After**:
```kotlin
// 1. Clear server configuration (API URLs, auth URLs, etc.)
val serverConfigDataSource = ServerConfigDataSource(context)
serverConfigDataSource.clearConfiguration()
android.util.Log.d("SettingsScreen", "Cleared server configuration")

// 1a. Invalidate all RetrofitClient cached API service instances
com.daylink.app.network.RetrofitClient.invalidateAllCaches()
android.util.Log.d("SettingsScreen", "Invalidated RetrofitClient caches")
```

**Rationale**: This forces RetrofitClient to recreate API service instances on next use, ensuring they use the new server URL.

---

### Fix 3: Add Hilt Component Reset Hook (Advanced)

**Option A: Manual Component Invalidation**

**File**: `/home/anakin/programming/WORK/daylink/daylink/apps/android/app/src/main/java/com/daylink/app/DaylinkApplication.kt`

Add a method to reset Hilt singletons:

```kotlin
class DaylinkApplication : Application() {
    @Inject
    lateinit var workspaceManager: WorkspaceManager

    @Inject
    lateinit var oidcTokenRefreshManager: com.daylink.app.auth.oidc.OidcTokenRefreshManager

    /**
     * Reset all singleton state on logout
     * Called when user logs out and may re-login with different server
     */
    fun resetSingletonState() {
        android.util.Log.d("DaylinkApplication", "Resetting singleton state")

        // Clear workspace manager state
        workspaceManager.clearAllData()

        // Reset token refresh manager (if it has a reset method)
        // oidcTokenRefreshManager.reset()

        android.util.Log.d("DaylinkApplication", "Singleton state reset complete")
    }
}
```

Then call from logout flow:
```kotlin
val app = context.applicationContext as DaylinkApplication
app.resetSingletonState()
```

**Option B: Full App Restart (Simpler but less elegant)**

**File**: `/home/anakin/programming/WORK/daylink/daylink/apps/android/app/src/main/java/com/daylink/app/ui/screens/SettingsScreen.kt`

After all cleanup, force app restart:

```kotlin
// After all data clearing is complete
android.util.Log.d("SettingsScreen", "Forcing app restart to clear singleton state")

// Kill app process to ensure all singletons are recreated
android.os.Process.killProcess(android.os.Process.myPid())
```

**Rationale**: This ensures ALL Hilt singletons are recreated from scratch on next app launch.

---

### Fix 4: Verify OidcAuthManager.revokeTokens() Clears OIDC Config

**File**: Need to check `/home/anakin/programming/WORK/daylink/daylink/apps/android/app/src/main/java/com/daylink/app/auth/oidc/OidcAuthManager.kt`

**Action**: Verify that `revokeTokens()` calls `OidcTokenStorage.clearTokens()` which clears both `KEY_AUTH_STATE` and `KEY_OIDC_CONFIG`.

If not, add explicit clear:

```kotlin
// In logout flow after oidcAuthManager.revokeTokens()
val oidcTokenStorage = com.daylink.app.auth.oidc.OidcTokenStorage(context)
oidcTokenStorage.clearTokens()
oidcTokenStorage.clearOidcConfig() // Ensure OIDC discovery config is cleared
```

---

### Fix 5: Add ViewModel Recreation Trigger

**Issue**: ViewModels may continue observing stale Room Flows even after database is cleared.

**Solution**: Ensure navigation fully recreates the destination:

**File**: `/home/anakin/programming/WORK/daylink/daylink/apps/android/app/src/main/java/com/daylink/app/ui/screens/SettingsScreen.kt`

**Change**: Line 1654

**Before**:
```kotlin
val activity = context as? MainActivity
activity?.clearAndNavigateToLogin()
```

**After**:
```kotlin
val activity = context as? MainActivity
activity?.clearAndNavigateToLogin()

// Force activity recreation to ensure all ViewModels are recreated
activity?.recreate()
```

**Rationale**: This ensures all ViewModels are destroyed and recreated, clearing any cached state.

---

### Fix 6: Add Comprehensive Logout Cleanup Helper

**File**: Create new file `/home/anakin/programming/WORK/daylink/daylink/apps/android/app/src/main/java/com/daylink/app/util/LogoutHelper.kt`

```kotlin
package com.daylink.app.util

import android.content.Context
import com.daylink.app.DaylinkApplication
import com.daylink.app.data.AppDatabase
import com.daylink.app.data.config.ServerConfigDataSource
import com.daylink.app.settings.AppSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object LogoutHelper {
    /**
     * Comprehensive logout cleanup
     * Clears all app state to ensure fresh login works correctly
     */
    suspend fun performCompleteLogout(context: Context): Boolean {
        return try {
            android.util.Log.d("LogoutHelper", "Starting complete logout")

            // 1. Clear server configuration
            val serverConfigDataSource = ServerConfigDataSource(context)
            serverConfigDataSource.clearConfiguration()
            android.util.Log.d("LogoutHelper", "✓ Cleared server configuration")

            // 2. Invalidate all RetrofitClient cached instances
            com.daylink.app.network.RetrofitClient.invalidateAllCaches()
            android.util.Log.d("LogoutHelper", "✓ Invalidated RetrofitClient caches")

            // 3. Clear Room database
            withContext(Dispatchers.IO) {
                AppDatabase.get(context).clearAllTables()
            }
            android.util.Log.d("LogoutHelper", "✓ Cleared Room database")

            // 4. Clear all app settings
            AppSettings.clearAllData(context)
            AppSettings.setSetupWizardCompleted(context, false)
            android.util.Log.d("LogoutHelper", "✓ Cleared app settings")

            // 5. Clear workspace manager singleton state
            val app = context.applicationContext as DaylinkApplication
            app.workspaceManager.clearAllData()
            android.util.Log.d("LogoutHelper", "✓ Cleared workspace manager state")

            // 6. Clear OIDC token storage and config cache
            val oidcTokenStorage = com.daylink.app.auth.oidc.OidcTokenStorage(context)
            oidcTokenStorage.clearTokens()
            oidcTokenStorage.clearOidcConfig()
            android.util.Log.d("LogoutHelper", "✓ Cleared OIDC tokens and config")

            android.util.Log.d("LogoutHelper", "Complete logout finished successfully")
            true
        } catch (e: Exception) {
            android.util.Log.e("LogoutHelper", "Complete logout failed", e)
            false
        }
    }
}
```

**Usage in SettingsScreen.kt**:

Replace lines 1610-1646 with:
```kotlin
// COMPREHENSIVE DATA CLEARING
val success = LogoutHelper.performCompleteLogout(context)

if (success) {
    // Dispose auth service
    oidcAuthManager.dispose()

    // Stop token expiration monitoring
    tokenMonitor.stopMonitoring()

    // Clear user state
    currentUser = null
    showLogoutDialog = false

    // Clear navigation stack and navigate to login
    val activity = context as? MainActivity
    activity?.clearAndNavigateToLogin()

    // Force app restart to recreate all singletons
    android.os.Process.killProcess(android.os.Process.myPid())
} else {
    authError = "Logout failed. Please try again."
}
```

---

## Testing Checklist

After implementing the fixes, verify the following scenarios:

### Scenario 1: Basic Re-login with Different Server

1. ✅ Login to `dev2.daylink.ai` with valid credentials
2. ✅ Verify workspace loads correctly
3. ✅ Verify space loads correctly
4. ✅ Create a test project in workspace
5. ✅ Sign out from Settings
6. ✅ Login to `staging.daylink.ai` with valid credentials
7. ✅ Verify workspace shows DIFFERENT workspace (not from dev2)
8. ✅ Verify space shows DIFFERENT space (not from dev2)
9. ✅ Verify test project from dev2 is NOT visible
10. ✅ Verify API calls target `staging.daylink.ai` (check network logs)

### Scenario 2: Multiple Server Switches

1. ✅ Login to server A
2. ✅ Create test data
3. ✅ Logout
4. ✅ Login to server B
5. ✅ Verify no data from server A
6. ✅ Create test data on server B
7. ✅ Logout
8. ✅ Login back to server A
9. ✅ Verify only server A data visible
10. ✅ Logout
11. ✅ Login to server C
12. ✅ Verify clean slate (no data from A or B)

### Scenario 3: Workspace/Space Persistence

1. ✅ Login to server A
2. ✅ Select workspace W1
3. ✅ Select space S1
4. ✅ Logout
5. ✅ Login to server B
6. ✅ Verify workspace is NOT W1 (should be default workspace on server B)
7. ✅ Verify space is NOT S1 (should be null or default space on server B)

### Scenario 4: API Service Recreation

1. ✅ Login to server A
2. ✅ Make API call (check logs for server A URL)
3. ✅ Logout
4. ✅ Login to server B
5. ✅ Make API call (check logs for server B URL - NOT server A)
6. ✅ Verify no 404/connection errors

### Scenario 5: Room Database Isolation

1. ✅ Login to server A
2. ✅ Create workspace, space, project, task
3. ✅ Logout
4. ✅ Login to server B
5. ✅ Query database directly (via Room inspector)
6. ✅ Verify zero workspaces from server A
7. ✅ Verify zero projects from server A
8. ✅ Verify zero tasks from server A

### Scenario 6: OIDC Config Cache Isolation

1. ✅ Login to server A (triggers OIDC discovery)
2. ✅ Check OIDC config cached (auth_url, token_url, etc. for server A)
3. ✅ Logout
4. ✅ Login to server B (triggers fresh OIDC discovery)
5. ✅ Verify OIDC config shows server B endpoints (NOT server A)

---

## Priority of Fixes

**CRITICAL (Must Fix)**:
1. **Fix 1**: Clear WorkspaceManager singleton state
2. **Fix 2**: Invalidate RetrofitClient caches
3. **Fix 6**: Use comprehensive logout helper

**HIGH (Should Fix)**:
4. **Fix 3 (Option B)**: Force app restart to clear all singletons
5. **Fix 4**: Verify and clear OIDC config cache

**MEDIUM (Nice to Have)**:
6. **Fix 5**: Force ViewModel recreation
7. **Fix 3 (Option A)**: Manual Hilt component reset (cleaner but more complex)

---

## Summary

The root cause is **incomplete singleton state cleanup on logout**. When switching servers:

1. **Hilt singleton API services** are not recreated
2. **RetrofitClient cached instances** are not invalidated
3. **WorkspaceManager singleton state** is not cleared (PRIMARY BUG)
4. **OidcTokenRefreshManager singleton** may hold stale state
5. **ViewModels** may observe stale Room Flows

The recommended fix is to implement **Fix 6 (LogoutHelper)** which comprehensively clears all state, then force an app restart to ensure all Hilt singletons are recreated. This is the safest and most reliable approach.

**Estimated Implementation Time**: 2-4 hours (including testing)

**Risk Level**: Low (logout is already destructive, adding app restart is safe)

---

## IMPLEMENTED FIXES (2025-12-21)

All critical fixes have been implemented. Here's what was done:

### Fix 1: Created LogoutHelper Utility Class

**File**: `/app/src/main/java/com/daylink/app/util/LogoutHelper.kt` (NEW)

Created comprehensive logout cleanup utility that performs all state clearing in the correct order:

```kotlin
object LogoutHelper {
    suspend fun performCompleteLogout(
        context: Context,
        workspaceManager: WorkspaceManager? = null
    ): Boolean {
        // 1. Clear server configuration
        // 2. Invalidate RetrofitClient caches
        // 3. Clear Room database
        // 4. Clear app settings
        // 5. Clear WorkspaceManager singleton state (CRITICAL)
        // 6. Clear OIDC tokens and config cache
    }

    fun forceAppRestart(context: Context) {
        // Schedule restart via PendingIntent
        // Kill process to clear all Hilt singletons
    }
}
```

### Fix 2: Exposed WorkspaceManager via Hilt EntryPoint

**File**: `/app/src/main/java/com/daylink/app/DaylinkApplication.kt` (MODIFIED)

Added accessor method and Hilt EntryPoint to allow non-Hilt components (like Composables) to access the WorkspaceManager singleton:

```kotlin
fun getWorkspaceManager(): WorkspaceManager? {
    return try {
        val entryPoint = dagger.hilt.android.EntryPointAccessors.fromApplication(
            this,
            WorkspaceManagerEntryPoint::class.java
        )
        entryPoint.workspaceManager()
    } catch (e: Exception) {
        Log.e(TAG, "Failed to get WorkspaceManager from Hilt: ${e.message}")
        null
    }
}

@dagger.hilt.EntryPoint
@dagger.hilt.InstallIn(dagger.hilt.components.SingletonComponent::class)
interface WorkspaceManagerEntryPoint {
    fun workspaceManager(): WorkspaceManager
}
```

### Fix 3: Updated SettingsScreen Logout Flow

**File**: `/app/src/main/java/com/daylink/app/ui/screens/SettingsScreen.kt` (MODIFIED)

Replaced manual cleanup code with LogoutHelper calls:

```kotlin
// In logout dialog onConfirm handler:

// COMPREHENSIVE DATA CLEARING using LogoutHelper
val cleanupSuccess = LogoutHelper.performCompleteLogout(context)

if (cleanupSuccess) {
    Log.d("SettingsScreen", "Comprehensive logout cleanup completed successfully")
} else {
    Log.w("SettingsScreen", "Comprehensive logout cleanup completed with some errors")
}

// ... navigation and state clearing ...

// Force app restart to clear all Hilt singletons
LogoutHelper.forceAppRestart(context)
```

### Why These Fixes Work

1. **LogoutHelper.performCompleteLogout()** clears ALL state layers in the correct order:
   - Server configuration cleared first (stops new API calls from using old URLs)
   - RetrofitClient caches invalidated (forces recreation of API services)
   - Room database cleared (removes all cached data from old server)
   - App settings cleared (removes user preferences and cached IDs)
   - **WorkspaceManager singleton state cleared** (fixes PRIMARY BUG - clears in-memory workspace/space)
   - OIDC tokens and config cache cleared (removes auth state for old server)

2. **LogoutHelper.forceAppRestart()** kills the process, ensuring:
   - All Hilt singletons are recreated on next launch
   - All ViewModels are destroyed and recreated
   - No stale state survives in memory

3. **WorkspaceManagerEntryPoint** allows SettingsScreen (a Composable) to access the Hilt-injected WorkspaceManager singleton, enabling proper cleanup of its in-memory state.

### Files Changed

| File | Change Type | Description |
|------|-------------|-------------|
| `util/LogoutHelper.kt` | NEW | Comprehensive logout cleanup utility |
| `DaylinkApplication.kt` | MODIFIED | Added WorkspaceManager accessor + EntryPoint |
| `ui/screens/SettingsScreen.kt` | MODIFIED | Use LogoutHelper for logout flow |

### Verification Notes

- `OidcTokenStorage.clearOidcConfig()` already existed and is called by LogoutHelper
- `OidcTokenRefreshManager` is stateless (reads from storage each time), no reset needed
- `RetrofitClient.invalidateAllCaches()` already existed but was never called - now called by LogoutHelper
- `WorkspaceManager.clearAllData()` already existed but was never called during logout - now called by LogoutHelper

### Status: ✅ COMPLETE

All critical fixes have been implemented. The re-login flow should now:
1. Clear ALL local state (memory + storage) on logout
2. Force app restart to ensure clean Hilt singleton state
3. Load fresh data from the new server on re-login
