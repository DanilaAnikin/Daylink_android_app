# Logout Database Cleanup Fix

## Problem

After logout, workspace and space data persisted in the Room database, causing the app to show stale data when re-logging. The logs showed:

```
LogoutHelper STEP 4: workspaceCountBefore=1
LogoutHelper STEP 4: clearAllTables() called
LogoutHelper STEP 4: workspaceCountAfter=1  // ⚠️ clearAllTables() FAILED
```

Room's `clearAllTables()` was failing silently, leaving workspace and space data in the database.

## Root Cause

`Room.clearAllTables()` can fail for several reasons:
1. Foreign key constraints preventing deletion
2. Triggers or complex table relationships
3. Room's implementation not handling all edge cases

When `clearAllTables()` fails, it doesn't throw an exception - it just leaves data in the database.

## Solution

Implemented a more reliable approach by explicitly deleting workspace and space data BEFORE calling `clearAllTables()`:

### 1. Added `deleteAll()` methods to DAOs

**WorkspaceDao.kt**:
```kotlin
@Query("DELETE FROM workspaces")
suspend fun deleteAll()
```

**SpaceDao.kt**:
```kotlin
@Query("DELETE FROM spaces")
suspend fun deleteAll()
```

These methods use direct SQL `DELETE` queries that bypass Room's foreign key handling.

### 2. Updated LogoutHelper.kt

Modified `LogoutHelper.performCompleteLogout()` to explicitly delete workspace and space data:

```kotlin
// CRITICAL FIX: Delete workspace and space data FIRST
try {
    db.workspaceDao().deleteAll()
    Log.d(TAG, "Explicitly deleted all workspaces")
} catch (e: Exception) {
    Log.e(TAG, "Failed to delete workspaces explicitly", e)
}

try {
    db.spaceDao().deleteAll()
    Log.d(TAG, "Explicitly deleted all spaces")
} catch (e: Exception) {
    Log.e(TAG, "Failed to delete spaces explicitly", e)
}

// Then try clearAllTables for everything else
db.clearAllTables()
```

## Benefits

1. **Reliability**: Direct SQL `DELETE` is more reliable than Room's `clearAllTables()`
2. **Target Critical Tables**: Ensures workspace and space tables (most critical for re-login bug) are always cleared
3. **Fallback**: Still calls `clearAllTables()` for other tables
4. **Error Handling**: Each delete is wrapped in try-catch for better logging
5. **Debug Logs**: Added detailed logs to track success/failure of each step

## Testing

After this fix, logout should show:

```
LogoutHelper STEP 4: workspaceCountBefore=1
LogoutHelper STEP 4: Deleted all workspaces via deleteAll()
LogoutHelper STEP 4: Deleted all spaces via deleteAll()
LogoutHelper STEP 4: clearAllTables() called
LogoutHelper STEP 4: workspaceCountAfter=0  // ✅ SUCCESS
```

## Files Modified

1. `/home/anakin/programming/WORK/daylink/daylink/apps/android/app/src/main/java/com/daylink/app/data/local/dao/WorkspaceDao.kt`
   - Added `deleteAll()` method

2. `/home/anakin/programming/WORK/daylink/daylink/apps/android/app/src/main/java/com/daylink/app/data/local/dao/SpaceDao.kt`
   - Added `deleteAll()` method

3. `/home/anakin/programming/WORK/daylink/daylink/apps/android/app/src/main/java/com/daylink/app/util/LogoutHelper.kt`
   - Added explicit workspace and space deletion before `clearAllTables()`
   - Added detailed debug logging for each deletion step

## Related Issues

- Re-login with different server showing stale workspace data
- `clearAllTables()` not clearing all tables
- Foreign key constraints preventing cascading deletes

## Date

2025-12-21
