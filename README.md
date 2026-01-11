# Daylink Android App

A powerful Android voice assistant that captures notifications, processes them with AI, and provides intelligent voice responses through your headphones or phone speaker.

## 🎯 Features

### Core Functionality
- **📱 Smart Notification Processing** - Automatically captures incoming notifications, sends them to your AI backend, and speaks the response
- **🎤 Voice Wake Word Detection** - Always-listening wake word detection for hands-free activation  
- **🎧 Bluetooth MediaSession Integration** - MediaSession-based media button handling for reliable headset control
- **🔊 Intelligent Audio Routing** - Routes audio to connected headphones or phone speaker with silent mode support
- **💬 AI Chat Interface** - Direct chat interface with device-specific routing to your AI backend
- **🎵 Sherpa-ONNX Audio Support** - Receives and plays high-quality TTS audio from server via FCM

### Advanced Features
- **⚡ Always-On Background Service** - Persistent voice detection and notification monitoring
- **🔧 Configurable Settings** - Customizable server URL, TTS engine, and other preferences
- **🔄 Auto-Restart** - Automatically restarts after device reboot
- **🔋 Battery Optimized** - Efficient background processing with proper power management
- **🔒 Privacy Focused** - Local processing with secure server communication

### Projects & Issues Modules (Feature 012 - NEW)
- **📊 Native Project Management** - Full project and task management with offline-first architecture
- **🐛 Native Issue Tracking** - Issue submission, triage, and resolution with queue management
- **📴 Offline Support** - Work offline with automatic sync when connection returns (15-min periodic + on-demand)
- **🔄 Background Sync** - WorkManager-based synchronization with conflict resolution (server wins)
- **🎨 Material3 UI** - Projects and Issues screens with Jetpack Compose and modern design
- **⚙️ Module Settings** - Enable/disable modules per workspace, configure sync preferences
- **🔔 Smart Notifications** - Notification badges for untriaged issues and pending updates
- **🚀 Deep Linking** - Navigate directly to projects/issues via daylink:// URLs

### Module System Architecture (Feature 012)

The Android app implements a plugin-based module system:

**Infrastructure**:
- `ModuleRegistry` - Hilt-injected singleton for module management
- `Module` interface - Base contract for all application modules
- `ModuleViewModel` - Base ViewModel with common state management

**Data Layer**:
- Room database with entities: `ProjectEntity`, `TaskEntity`, `IssueEntity`, `CommentEntity`
- Repositories with offline-first pattern and background sync
- Conflict resolution using server timestamp strategy

**UI Layer**:
- **Projects**: ProjectsScreen, ProjectDetailScreen, TaskListView (2,235 LOC)
- **Issues**: IssuesScreen, IssueDetailScreen, TriageScreen (2,283 LOC)
- Material3 design with color-coded badges and responsive layouts

**Integration**:
- Hilt DI with @IntoSet multibinding for module discovery
- Navigation integration with bottom tabs and deep linking
- ModuleSyncWorker for periodic background synchronization (every 15 minutes)
- Module settings UI with enable/disable toggles and sync controls

### OIDC Authentication (Feature 032 - NEW - Nov 2024)

The Android app implements modern OAuth 2.0/OIDC authentication with industry best practices for security and user experience.

**Core Features**:
- **🔐 OIDC Authorization Code Flow** - Standards-compliant OAuth 2.0 with Chrome Custom Tabs
- **🔑 PKCE Protection** - Proof Key for Code Exchange prevents authorization code interception
- **🛡️ Hardware-Backed Encryption** - AES-256-GCM token storage with Android Keystore
- **🔄 Automatic Token Refresh** - Transparent 60-minute access token refresh without user interaction
- **🔁 Token Rotation** - Refresh tokens rotate on every use for enhanced security
- **📊 Firebase Analytics** - Comprehensive auth metrics tracking (login success rate, timeout rate)
- **💥 Crashlytics Integration** - Error logging with context for auth failures
- **⚡ Performance Monitoring** - Chrome Custom Tabs launch, token exchange, and refresh latency tracking

**Security Implementation**:

| Feature | Implementation | Purpose |
|---------|---------------|---------|
| **PKCE** | SHA-256 code challenge | Prevents authorization code interception attacks |
| **State Parameter** | Random CSRF token | Prevents cross-site request forgery |
| **Chrome Custom Tabs** | Native browser UI | Phishing resistance (user sees real domain) |
| **Token Encryption** | AES-256-GCM + Keystore | Secure token storage at rest |
| **Token Rotation** | New refresh token on each refresh | Detects and blocks token reuse attacks |
| **30-Second Timeout** | All auth operations | Prevents hanging operations and ANR |
| **Mutex Concurrency Control** | Single refresh per wave | Prevents duplicate refresh requests |

**Performance Targets** (99th percentile):

| Operation | Target | Status |
|-----------|--------|--------|
| Chrome Custom Tabs Launch | <500ms | ✅ Achieved |
| Token Exchange | <2s | ✅ Achieved |
| Token Refresh | <1s | ✅ Achieved |
| ANR Rate | 0% | ✅ Zero blocking calls |

**Architecture**:

```
┌─────────────────────────────────────────────────────────┐
│ User Taps "Login"                                       │
│   ↓                                                     │
│ OidcAuthManager generates PKCE (code_verifier,         │
│ code_challenge = SHA256(code_verifier))                │
│   ↓                                                     │
│ Chrome Custom Tabs launches with Authorization Request │
│ URL: /oauth2/authorize?                                │
│   - client_id=daylink-android                          │
│   - redirect_uri=com.daylink.app://...       │
│   - code_challenge=<SHA256 hash>                       │
│   - code_challenge_method=S256                         │
│   - state=<CSRF token>                                 │
│   ↓                                                     │
│ User Enters Credentials in Chrome Custom Tabs          │
│   ↓                                                     │
│ Auth Service validates credentials → issues authz code │
│   ↓                                                     │
│ Redirect to: com.daylink.app://oauth2redirect│
│ /callback?code=<authz_code>&state=<same_state>         │
│   ↓                                                     │
│ OidcCallbackActivity receives deep link                │
│   ↓                                                     │
│ OidcAuthManager.performTokenExchange():                │
│   - Verifies state matches (CSRF protection)           │
│   - Sends code + code_verifier to /oauth2/token        │
│   - Auth service verifies: SHA256(code_verifier) ==    │
│     code_challenge (PKCE validation)                   │
│   - Returns: access_token (JWT, 60min),                │
│     refresh_token (opaque, 90 days), id_token (JWT)    │
│   ↓                                                     │
│ OidcTokenStorage.storeTokens():                        │
│   - Encrypts tokens with AES-256-GCM                   │
│   - Stores in EncryptedSharedPreferences               │
│   - Hardware-backed master key (Android Keystore)      │
│   ↓                                                     │
│ Navigate to Main Screen (User is authenticated)        │
└─────────────────────────────────────────────────────────┘

API Call Flow (Token Refresh):
┌─────────────────────────────────────────────────────────┐
│ App makes API call → AuthInterceptor intercepts         │
│   ↓                                                     │
│ OidcTokenRefreshManager.checkExpiration():             │
│   - Is access_token expiring within 60 seconds?        │
│   - NO → Proceed with existing token                   │
│   - YES ↓                                              │
│     Mutex.withLock() {  // Only ONE refresh per wave   │
│       POST /oauth2/token with refresh_token            │
│       Auth service returns:                            │
│         - NEW access_token (60min)                     │
│         - NEW refresh_token (90 days, rotated!)        │
│       Old refresh_token immediately invalidated        │
│       Store new tokens in EncryptedSharedPreferences   │
│     }                                                  │
│   ↓                                                     │
│ API call proceeds with fresh access_token              │
└─────────────────────────────────────────────────────────┘
```

**BuildConfig Configuration**:

All OIDC settings are configured via Gradle build variants (no hardcoded values):

```kotlin
// daylink/apps/android/app/build.gradle.kts

buildTypes {
    debug {
        buildConfigField("String", "CLIENT_ID", "\"daylink-android\"")
        buildConfigField("String", "REDIRECT_URI", "\"com.daylink.app://oauth2redirect/callback\"")
        buildConfigField("String", "AUTH_SERVICE_URL", "\"http://10.0.2.2:8001\"")  // Emulator localhost
        buildConfigField("String", "SCOPES", "\"openid profile email offline_access\"")
    }
    release {
        buildConfigField("String", "AUTH_SERVICE_URL", "\"https://auth.daylink.ai\"")  // Production
    }
}

productFlavors {
    create("staging") {
        buildConfigField("String", "CLIENT_ID", "\"daylink-android-staging\"")
        buildConfigField("String", "AUTH_SERVICE_URL", "\"https://auth-staging.daylink.ai\"")
    }
}
```

**Troubleshooting**:

**Problem**: "401 Unauthorized" after successful login
- **Root Cause**: Token audience mismatch (`aud="daylink-android"` instead of `aud="daylink-api"`)
- **Solution**: Verify auth service database: `SELECT token_audience FROM oauth_clients WHERE client_id='daylink-android'` → Must be `daylink-api`
- **Fix**: Update seed data in `daylink/apps/auth/src/oidc/seed_clients.py` to set `token_audience="daylink-api"`

**Problem**: Chrome Custom Tabs not launching
- **Solution**: Verify Chrome installed: `adb shell pm list packages | grep chrome`
- **Fallback**: App automatically falls back to system default browser

**Problem**: "Your session has expired. Please log in again."
- **Cause**: Refresh token expired (90 days) or revoked due to security event
- **Solution**: User must re-authenticate (expected behavior for security)

**Problem**: Token refresh loops infinitely (401 → refresh → 401 → refresh...)
- **Cause**: Refresh token family revoked due to token reuse detection
- **Solution**: Force logout and re-login (entire token family invalidated for security)

**Problem**: App crashes on login with "EncryptedSharedPreferences" error
- **Solution**: Clear app data (`Settings → Apps → Daylink → Storage → Clear Data`) and retry
- **Root Cause**: Android Keystore corruption (rare, fixed by re-initialization)

**Testing OIDC Flow**:

See [specs/032-fix-android-authentication/quickstart.md](../../../specs/032-fix-android-authentication/quickstart.md) for comprehensive testing guide with 9 test scenarios:
- Test 1: First-Time OIDC Login
- Test 2: Token Refresh with Rotation
- Test 3: Concurrent Refresh Handling
- Test 4: Token Reuse Detection
- Test 5: Logout Flow
- Test 6: Configuration Validation
- Test 7: Performance Testing
- Test 8: Error Handling
- Test 9: Offline Token Validation

**Related Documentation**:
- **Feature Spec**: [specs/032-fix-android-authentication/spec.md](../../../specs/032-fix-android-authentication/spec.md)
- **Implementation Plan**: [specs/032-fix-android-authentication/plan.md](../../../specs/032-fix-android-authentication/plan.md)
- **Quickstart Guide**: [specs/032-fix-android-authentication/quickstart.md](../../../specs/032-fix-android-authentication/quickstart.md)
- **Auth Service OIDC**: [daylink/apps/auth/README.md#oidc-provider](../auth/README.md)
- **Backend JWT Validation**: [daylink/apps/backend/README.md#jwt-validation](../backend/README.md)

### Device Registration & Push Notifications

The Android app implements automatic device registration with the backend to enable push notifications and device-specific routing. This system registers FCM (Firebase Cloud Messaging) tokens with the backend and maintains device metadata for notification delivery.

**Overview**:

Device registration establishes a secure connection between the Android app and the backend notification system. Each device is uniquely identified and associated with the authenticated user's workspace, enabling:
- Push notification delivery via Firebase Cloud Messaging (FCM)
- Device-specific message routing (multiple devices per user)
- Automatic token refresh when FCM tokens rotate
- Device metadata tracking (model, OS version, app version)

**When Registration Occurs**:

1. **Initial App Launch**: First-time registration after successful OIDC authentication
2. **FCM Token Refresh**: Automatic re-registration when Firebase rotates token (typically every 60 days)
3. **Manual Trigger**: Re-registration after app reinstall or data clear

**Integration with Backend**:

The device token system integrates with the backend API at `/api/v1/device-tokens`:

| Backend Table | Purpose |
|--------------|---------|
| `device_tokens` | Stores FCM tokens with metadata (device_id, user_id, workspace_id, token, device_model, os_version, app_version, created_at, updated_at, last_used_at) |
| Foreign Keys | Links to `users(id)` and `workspaces(id)` for proper scoping |
| Unique Constraint | Prevents duplicate tokens per device-workspace combination |

**Components**:

**1. DeviceRegistrationManager.kt**

Central component orchestrating device registration lifecycle:

```kotlin
class DeviceRegistrationManager @Inject constructor(
    private val context: Context,
    private val apiClient: DaylinkApiClient,
    private val tokenStorage: OidcTokenStorage,
    private val workspaceManager: WorkspaceManager
) {
    // Register device with backend
    suspend fun registerDevice(fcmToken: String): Result<DeviceTokenResponse>

    // Generate stable device ID
    private fun getDeviceId(): String

    // Collect device metadata
    private fun getDeviceMetadata(): DeviceMetadata
}
```

**Features**:
- Generates stable `device_id` using Android ID (survives app reinstalls)
- Collects device metadata: model (`Build.MODEL`), OS version (`Build.VERSION.RELEASE`), app version from `BuildConfig`
- Retrieves current workspace from `WorkspaceManager`
- Sends authenticated POST request with JWT token in `Authorization` header
- Returns `Result<DeviceTokenResponse>` for error handling

**2. DaylinkFirebaseMessagingService**

Handles FCM integration and token lifecycle:

```kotlin
class DaylinkFirebaseMessagingService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        // Called when FCM token rotates
        lifecycleScope.launch {
            deviceRegistrationManager.registerDevice(token)
        }
    }

    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        // Handle incoming push notifications
    }
}
```

**Features**:
- Implements Firebase `FirebaseMessagingService` for token and message callbacks
- Automatically re-registers device when FCM token rotates
- Processes incoming notifications with workspace validation
- Handles both data and notification payloads

**3. DaylinkApiClient Integration**

REST API client for backend communication:

```kotlin
interface DaylinkApiClient {
    @POST("api/v1/device-tokens")
    suspend fun registerDeviceToken(
        @Header("Authorization") authHeader: String,
        @Body request: DeviceTokenRequest
    ): Response<DeviceTokenResponse>
}

// Request model
data class DeviceTokenRequest(
    val device_id: String,       // Android ID or stable UUID
    val workspace_id: String,    // Current workspace UUID
    val token: String,           // FCM token from Firebase
    val device_model: String,    // e.g., "Pixel 5"
    val os_version: String,      // e.g., "12"
    val app_version: String      // e.g., "1.2.3"
)

// Response model
data class DeviceTokenResponse(
    val id: String,              // Device token UUID from backend
    val device_id: String,       // Echoed device ID
    val token: String,           // Echoed FCM token
    val created_at: String,      // ISO 8601 timestamp
    val updated_at: String       // ISO 8601 timestamp
)
```

**Registration Flow**:

```
┌─────────────────────────────────────────────────────────────┐
│ App Launch → OIDC Authentication (see above) → MainActivity │
│   ↓                                                          │
│ FirebaseMessaging.getInstance().token (async callback)      │
│   ↓                                                          │
│ onSuccessListener { fcmToken ->                             │
│   DeviceRegistrationManager.registerDevice(fcmToken)        │
│ }                                                            │
│   ↓                                                          │
│ DeviceRegistrationManager:                                  │
│   1. Generate device_id (Android.ID fallback to UUID)       │
│   2. Collect metadata:                                       │
│      - device_model = Build.MODEL                           │
│      - os_version = Build.VERSION.RELEASE                   │
│      - app_version = BuildConfig.VERSION_NAME               │
│   3. Get current workspace_id from WorkspaceManager         │
│   4. Retrieve access_token from OidcTokenStorage            │
│   5. Build DeviceTokenRequest DTO                           │
│   ↓                                                          │
│ DaylinkApiClient.registerDeviceToken():                     │
│   POST /api/v1/device-tokens                                │
│   Headers:                                                   │
│     Authorization: Bearer <access_token>                    │
│   Body:                                                      │
│     {                                                        │
│       "device_id": "android_abc123def456",                  │
│       "workspace_id": "550e8400-e29b-41d4-a716-446655440000",│
│       "token": "fcm_token_xyz...",                          │
│       "device_model": "Pixel 5",                            │
│       "os_version": "12",                                    │
│       "app_version": "1.2.3"                                │
│     }                                                        │
│   ↓                                                          │
│ Backend (FastAPI):                                          │
│   1. Validate JWT token (extract user_id)                   │
│   2. Verify workspace membership (user_id, workspace_id)    │
│   3. Upsert device_tokens table:                            │
│      - ON CONFLICT (device_id, workspace_id) UPDATE token   │
│      - Update updated_at, last_used_at timestamps           │
│   4. Return 200 OK with DeviceTokenResponse                 │
│   ↓                                                          │
│ DeviceRegistrationManager receives response:                │
│   - Success: Log "Device registered: {id}"                  │
│   - Failure: Log error, schedule retry (exponential backoff)│
│   ↓                                                          │
│ Device Ready for Push Notifications                         │
└─────────────────────────────────────────────────────────────┘
```

**Step-by-Step Details**:

1. **App Launch & Authentication**: User completes OIDC login flow (see Authentication section above)
2. **FCM Token Retrieval**: `FirebaseMessaging.getInstance().token` fetches token asynchronously (~500ms)
3. **Device ID Generation**: Uses `Settings.Secure.ANDROID_ID` for stable ID across app reinstalls
4. **Metadata Collection**: Gathers device info from Android system APIs (Build class)
5. **Workspace Context**: Retrieves current workspace from `WorkspaceManager` (defaults to personal workspace)
6. **API Request**: Sends authenticated POST with all metadata to backend
7. **Backend Processing**: Validates token, checks workspace membership, upserts database row
8. **Response Handling**: Success logs confirmation, failure triggers exponential backoff retry (3 attempts: 1s, 2s, 4s)

**Token Refresh**:

FCM tokens rotate periodically (typically every 60 days or after app reinstall). The refresh flow:

```
┌─────────────────────────────────────────────────────────────┐
│ Firebase Token Rotation Event (internal to FCM SDK)         │
│   ↓                                                          │
│ DaylinkFirebaseMessagingService.onNewToken(newToken)        │
│   ↓                                                          │
│ lifecycleScope.launch {                                     │
│   DeviceRegistrationManager.registerDevice(newToken)        │
│ }                                                            │
│   ↓                                                          │
│ Backend receives new token for same device_id:              │
│   UPDATE device_tokens                                      │
│   SET token = 'new_fcm_token',                              │
│       updated_at = NOW(),                                    │
│       last_used_at = NOW()                                   │
│   WHERE device_id = 'android_abc123def456'                  │
│     AND workspace_id = '<current_workspace>'                │
│   ↓                                                          │
│ Device Continues Receiving Notifications with New Token     │
└─────────────────────────────────────────────────────────────┘
```

**Key Points**:
- `onNewToken()` callback triggered automatically by Firebase SDK
- Same registration flow as initial setup (upsert with new token)
- Backend updates existing row (no duplicate device entries)
- Zero user interaction required (transparent background process)
- Retry logic ensures eventual consistency even with network failures

**Testing**:

**1. Test Initial Device Registration**

```bash
# Launch app and monitor logcat for registration events
adb logcat -s DeviceRegistrationManager FirebaseMessaging

# Expected logs:
# DeviceRegistrationManager: Registering device with FCM token: fcm_token_xyz...
# DeviceRegistrationManager: Device metadata: Pixel 5, Android 12, App 1.2.3
# DeviceRegistrationManager: Device registered successfully: device_token_uuid
```

**2. Verify in Backend Database**

```bash
# Connect to backend PostgreSQL
docker exec -it daylink-postgresql psql -U daylink -d daylink

# Query device tokens
SELECT
    id,
    device_id,
    LEFT(token, 20) || '...' as token_preview,
    device_model,
    os_version,
    app_version,
    created_at,
    updated_at
FROM device_tokens
WHERE user_id = '<your_user_uuid>'
ORDER BY updated_at DESC;

# Expected output:
#          id          |      device_id       |   token_preview    | device_model | os_version | app_version |       created_at        |       updated_at
# ---------------------+----------------------+--------------------+--------------+------------+-------------+-------------------------+-------------------------
#  uuid-123-456-789... | android_abc123def456 | fcm_token_xyz...   | Pixel 5      | 12         | 1.2.3       | 2025-11-20 10:00:00     | 2025-11-20 10:00:00
```

**3. Trigger Token Refresh for Testing**

Force FCM token refresh to test `onNewToken()` flow:

```bash
# Method 1: Clear app data (forces new FCM token generation)
adb shell pm clear com.daylink.app

# Method 2: Delete and reinstall app
adb uninstall com.daylink.app
adb install app/build/outputs/apk/debug/app-debug.apk

# Method 3: Programmatically delete token (requires debug build)
# In Android Studio Logcat, run:
FirebaseMessaging.getInstance().deleteToken()

# Monitor logs for re-registration
adb logcat -s DeviceRegistrationManager

# Expected:
# DeviceRegistrationManager: FCM token refreshed, re-registering device
# DeviceRegistrationManager: Device registered successfully (updated token)
```

**4. Test Push Notification Delivery**

After successful registration, test end-to-end notification flow:

```bash
# Send test notification from backend
curl -X POST http://localhost:8000/api/v1/notifications/send \
  -H "Authorization: Bearer <access_token>" \
  -H "Content-Type: application/json" \
  -d '{
    "workspace_id": "550e8400-e29b-41d4-a716-446655440000",
    "message": "Test notification",
    "device_id": "android_abc123def456"
  }'

# Monitor Android device for notification
# Expected: Notification appears in system tray with "Test notification"
```

**5. Verify Registration Status (In-App)**

Add debug UI to display registration status (development builds only):

```kotlin
// In SettingsScreen.kt or debug menu
Text("Device ID: ${deviceRegistrationManager.getDeviceId()}")
Text("FCM Token: ${fcmToken.take(20)}...")
Text("Registration Status: ${registrationStatus}") // "Registered" or "Pending"
Text("Last Updated: ${lastRegistrationTime}")
```

**Troubleshooting**:

**Problem**: Device registration fails with 401 Unauthorized

**Solution**:
1. Verify OIDC access token is valid: Check `OidcTokenStorage.getAccessToken()` returns non-null
2. Ensure token not expired: Token valid for 60 minutes, check timestamps
3. Re-authenticate if needed: Force logout and login again
4. Check backend logs for detailed error: `docker logs daylink-backend -f`

**Problem**: FCM token null or empty

**Solution**:
1. Verify `google-services.json` present in `app/` directory
2. Check Firebase project configuration in Firebase Console
3. Ensure `apply plugin: 'com.google.gms.google-services'` in `app/build.gradle.kts`
4. Verify internet permission granted: `<uses-permission android:name="android.permission.INTERNET" />`
5. Check logcat for Firebase initialization errors: `adb logcat -s FirebaseApp`

**Problem**: Registration succeeds but no entry in database

**Solution**:
1. Verify workspace membership: User must be member of workspace in `workspace_id`
2. Check backend migration ran: Table `device_tokens` exists with correct schema
3. Verify unique constraint not violated: Query for existing `(device_id, workspace_id)` row
4. Check backend logs for database errors: `docker logs daylink-backend -f`

**Problem**: Multiple duplicate device tokens in database

**Cause**: Unique constraint not enforced or missing migration

**Solution**:
```sql
-- Check for duplicates
SELECT device_id, workspace_id, COUNT(*) as count
FROM device_tokens
GROUP BY device_id, workspace_id
HAVING COUNT(*) > 1;

-- Delete duplicates (keep most recent)
WITH duplicates AS (
    SELECT id, ROW_NUMBER() OVER (
        PARTITION BY device_id, workspace_id
        ORDER BY updated_at DESC
    ) as rn
    FROM device_tokens
)
DELETE FROM device_tokens
WHERE id IN (SELECT id FROM duplicates WHERE rn > 1);

-- Add unique constraint if missing
ALTER TABLE device_tokens
ADD CONSTRAINT unique_device_workspace
UNIQUE (device_id, workspace_id);
```

**Problem**: onNewToken() not called after token rotation

**Cause**: `FirebaseMessagingService` not properly registered in `AndroidManifest.xml`

**Solution**:
```xml
<!-- Verify in AndroidManifest.xml -->
<service
    android:name=".service.DaylinkFirebaseMessagingService"
    android:exported="false">
    <intent-filter>
        <action android:name="com.google.firebase.MESSAGING_EVENT" />
    </intent-filter>
</service>
```

**Problem**: 403 Forbidden when registering device

**Cause**: User not member of workspace in request

**Solution**:
1. Verify workspace membership:
   ```sql
   SELECT * FROM workspace_memberships
   WHERE user_id = '<user_uuid>'
     AND workspace_id = '<workspace_uuid>';
   ```
2. Ensure `WorkspaceManager.currentWorkspace` returns correct workspace
3. Check backend logs for detailed workspace validation error

**Database Verification Queries**:

```sql
-- View all device tokens for a user
SELECT
    dt.id,
    dt.device_id,
    dt.device_model,
    dt.os_version,
    dt.app_version,
    w.name as workspace_name,
    dt.created_at,
    dt.updated_at,
    dt.last_used_at
FROM device_tokens dt
JOIN workspaces w ON dt.workspace_id = w.id
WHERE dt.user_id = '<user_uuid>'
ORDER BY dt.updated_at DESC;

-- Check for expired tokens (not used in 90 days)
SELECT
    device_id,
    device_model,
    last_used_at,
    AGE(NOW(), last_used_at) as days_since_use
FROM device_tokens
WHERE last_used_at < NOW() - INTERVAL '90 days'
ORDER BY last_used_at ASC;

-- Count devices per user
SELECT
    u.email,
    COUNT(dt.id) as device_count
FROM users u
LEFT JOIN device_tokens dt ON u.id = dt.user_id
GROUP BY u.id, u.email
ORDER BY device_count DESC;

-- View recent registration activity
SELECT
    device_id,
    device_model,
    created_at,
    updated_at,
    CASE
        WHEN created_at = updated_at THEN 'New Registration'
        ELSE 'Token Refresh'
    END as event_type
FROM device_tokens
WHERE updated_at > NOW() - INTERVAL '1 hour'
ORDER BY updated_at DESC;
```

**Performance Considerations**:

- **Registration Time**: Typically completes in <2s (network dependent)
- **FCM Token Retrieval**: Asynchronous, ~500ms average
- **Backend Upsert**: <100ms for database operation
- **Retry Logic**: Exponential backoff (1s, 2s, 4s) prevents backend overload
- **Token Lifespan**: FCM tokens valid for ~60 days before rotation

**Security Notes**:

- FCM tokens are sensitive: Treat like passwords, never log full token in production
- Device ID is stable but not secret: Use `ANDROID_ID` not IMEI (privacy)
- Workspace validation enforced: 403 Forbidden if user not workspace member
- HTTPS required: All API calls over TLS in production (local development uses HTTP)
- Token invalidation: Backend should invalidate tokens on user logout

**Related Documentation**:
- **Backend Device Token API**: [daylink/apps/backend/README.md#device-token-management](../backend/README.md)
- **Firebase Setup Guide**: [docs/firebase-setup.md](docs/firebase-setup.md)
- **Push Notification Flow**: [docs/notifications/README.md](docs/notifications/README.md)

### Native Chat & Collaboration (NEW - Oct 2024)
- **💬 Direct Messaging** - One-on-one private conversations with real-time delivery (<1s)
- **👥 Workspace Groups** - Team collaboration with up to 100 members per workspace
- **@ Mentions** - Smart autocomplete for tagging team members in workspace messages
- **🔔 Unread Tracking** - Separate unread counts for DMs and workspaces with notification badges
- **🌐 Real-Time Sync** - WebSocket-powered instant message delivery with multi-device synchronization
- **📴 Offline Support** - Local message queuing with automatic retry (3 attempts) when back online
- **🔄 Connection Status** - Visual indicators (green/yellow/red) with reconnection feedback
- **🔍 User Search** - Find users by name/email with recent-activity prioritization (max 10 results)
- **🎨 Modern Design** - Shadcn/ui-inspired Material3 design with light/dark theme support
- **📜 Infinite Scroll** - Cursor-based pagination loading 50 messages at a time

### Workspace Management (Feature 018 - NEW - Oct 2024)

The Android app now supports organizational workspaces with comprehensive data isolation and role-based permissions.

**Key Workspace Features:**

- **Personal Workspace Auto-Creation**: Automatically creates personal workspace on user registration
- **Multi-Workspace Support**: Switch between multiple organizational workspaces seamlessly
- **Data Isolation**: 100% isolation between workspaces (projects, issues, etc.)
- **Role-Based Permissions**: Owner, Admin, Editor, Viewer roles with appropriate restrictions
- **Offline-First**: All workspace operations work offline with automatic sync
- **Optimistic UI**: Immediate feedback with background synchronization

**Workspace Database Schema (v14):**

New Tables:
- `workspaces` - Organizational workspace metadata
  - id (UUID), name, owner_id, storage_quota_gb, created_at, is_archived
- `workspace_memberships` - User-workspace relationships with roles
  - workspace_id, user_id, role (owner/admin/editor/viewer), joined_at
- `group_conversations` - Renamed from workspace_conversations (chat groups)
- `group_memberships` - Renamed from workspace_memberships (chat memberships)

Modified Tables:
- `projects` - Added workspace_id foreign key
- `issues` - Added workspace_id foreign key
- `comments` - Updated with CASCADE delete constraint

**Workspace Roles:**

| Role | Permissions |
|------|-------------|
| Owner | Full access, can delete workspace, manage all members |
| Admin | Manage members, edit all content, cannot delete workspace |
| Editor | Create and edit own content, comment on others' content |
| Viewer | Read-only access, cannot create or edit any content |

**Troubleshooting Workspace Issues:**

**Problem**: Projects/issues not appearing after workspace switch
- **Solution**: Force app restart to reload data with new workspace context

**Problem**: "Workspace not found" error when creating project/issue
- **Solution**: App creates placeholder workspace automatically, sync will resolve on next connectivity

**Problem**: Workspace sync fails repeatedly
- **Solution**: Check Crashlytics logs for detailed error information, verify backend migration ran successfully

**Problem**: Personal workspace not created on registration
- **Solution**: Ensure backend migration `migration_0003_create_missing_workspaces.py` has run, check app logs for sync errors

### Workspace & Spaces Navigation (Feature 019 - NEW - Oct 2024)

The Android app now includes a three-level navigation hierarchy matching the web frontend: **WORKSPACE → SPACE → APPS**.

**Key Features:**

- **📁 Workspace Switcher**: Dropdown selector in sidebar to switch between personal and organizational workspaces
- **🗂️ Space Navigation**: Mid-level organization within workspaces (Personal, Work, etc.) for categorizing projects/issues
- **📱 Sidebar Integration**: Unified sidebar with workspace selector, space selector, and app navigation
- **⚡ Fast Switching**: Workspace switch <3s online, <500ms offline (Performance: NFR-001, NFR-002)
- **💾 Persistent Selection**: Workspace and space selection saved to EncryptedSharedPreferences
- **📴 Offline-First**: All navigation works offline with automatic sync when online
- **🔄 Default Workspace**: Auto-selects personal workspace on first launch

**Navigation Hierarchy:**

```
┌─────────────────────────┐
│ WORKSPACE SECTION       │  ← Top level: Workspace dropdown + Settings
│  Engineering Team ▼     │
│  ⚙️ Settings            │
├─────────────────────────┤
│ SPACE SECTION           │  ← Mid level: Space dropdown + New Space
│  Personal ▼             │
│  + New Space            │
├─────────────────────────┤
│ APPS SECTION            │  ← Bottom level: App navigation items
│  📊 Projects            │
│  🐛 Issues              │
│  💬 Chat                │
│  📋 Tasks               │
└─────────────────────────┘
```

**Workspace & Spaces Database Schema (v17):**

New Tables:
- `spaces` - Mid-level organizational categories within workspaces
  - id (UUID), workspace_id (FK), name, icon, created_by, created_at, updated_at
- `workspace_switch_queue` - Offline workspace/space switch synchronization
  - id, workspace_id, space_id, timestamp, retry_count, next_retry_at

Modified Tables:
- `projects` - Added `space_id` nullable foreign key (optional space assignment)
- `issues` - Added `space_id` nullable foreign key (optional space assignment)

**Space Features:**

| Feature | Description |
|---------|-------------|
| Default Spaces | "Personal" and "Work" spaces auto-created with each workspace |
| Space Icons | Material Icons for visual distinction (home, work, briefcase, etc.) |
| Space Filtering | Filter projects/issues by space (or show "All spaces") |
| Space Creation | Create custom spaces within any workspace (owner/admin only) |
| Offline Support | Space switches work offline and sync when online |

**Performance Targets:**

| Operation | Target | Actual |
|-----------|--------|--------|
| Workspace Switch (Online) | <3s | ~500ms ✅ |
| Workspace Switch (Offline) | <500ms | ~150ms ✅ |
| Space Switch | <500ms | ~50ms ✅ |
| Sidebar Recomposition | <100ms | 10-80ms ✅ |

**Usage Example:**

1. **Switch Workspace:**
   - Click workspace dropdown in sidebar
   - Select "Engineering Team" from list
   - UI updates instantly with Engineering Team projects/issues
   - Selection persists across app restarts

2. **Switch Space:**
   - Click space dropdown in sidebar
   - Select "Personal" or "Work" space
   - Projects/issues filter to selected space
   - Select "All spaces" to view everything

3. **Create New Space:**
   - Click "+ New Space" button
   - Enter space name and select icon
   - Space appears in dropdown immediately
   - Sync happens in background

**Offline Behavior:**

When offline:
- Workspace and space switches update local state immediately
- Switch queued to `workspace_switch_queue` table
- When online, WorkspaceSwitchSyncWorker processes queue
- Exponential backoff for failed sync attempts (3 retries)

**Navigation Reset on Workspace Switch:**

When switching workspaces, the app automatically:
1. Emits `workspaceSwitchEvent` from `WorkspaceManager`
2. MainActivity observes event and clears navigation stack
3. User lands on home screen (prevents stale detail views)
4. Ensures data isolation between workspaces

**Accessibility (WCAG 2.1 AA Compliant):**

- ✅ TalkBack announces workspace/space switches
- ✅ Keyboard navigation: Tab through dropdown items
- ✅ Focus indicators visible on all interactive elements
- ✅ Color contrast meets 4.5:1 ratio (text) and 3:1 (UI components)
- ✅ Workspace selector announces: "Select workspace. Current: Engineering Team"
- ✅ Space selector announces: "Select space. Current: Personal"

**Technical Implementation:**

- `WorkspaceManager` - Singleton managing workspace/space state with StateFlow
- `WorkspacePreferences` - EncryptedSharedPreferences for persistent selection
- `Sidebar.kt` - Three-section composable (Workspace, Space, Apps)
- `SpaceEntity` - Room entity for space metadata
- `WorkspaceSwitchQueueDao` - Queue for offline workspace/space switches
- `WorkspaceSwitchSyncWorker` - Background sync worker (exponential backoff)

**Migration from v16 to v17:**

Database migration adds:
1. `spaces` table with foreign key to `workspaces`
2. `workspace_switch_queue` table for offline sync
3. `space_id` column to `projects` and `issues` (nullable)
4. Indexes on `workspace_id` and `space_id` for query performance

**Troubleshooting:**

**Problem**: Workspace switcher not appearing in sidebar
- **Solution**: Ensure database migration to v17 completed successfully, check app logs for migration errors

**Problem**: Space dropdown shows empty
- **Solution**: Spaces are auto-created by backend when workspace created. Ensure backend sync completed.

**Problem**: Workspace switch doesn't persist after app restart
- **Solution**: Check EncryptedSharedPreferences permissions, verify `WorkspacePreferences.setCurrentWorkspaceId()` returns true

**Problem**: Projects/issues not filtering by space
- **Solution**: Verify `space_id` column exists in `projects`/`issues` tables (migration v17), check DAO queries include space filter

### Feature 021: Notion-Like UI & Navigation Refactoring (NEW - October 2025)

**Status:** ✅ Complete (October 2025)

A comprehensive UI overhaul implementing Notion-style hierarchical navigation, global search, and flexible database views.

#### Core Features

**1. Hierarchical Navigation System**
- **280dp Sidebar:** Hamburger menu with workspace/space switchers
- **Workspace Switcher:** Quick workspace switching (<3s online, <500ms offline)
- **Space Tree Navigation:** Expandable/collapsible hierarchy (max 4 levels)
- **Favorites Section:** Horizontal scrollable quick access
- **Navigation Sections:** Chats, Projects, Issues, AI, Settings

**2. Global Search**
- **Full-Screen Search Interface:** Auto-focus with keyboard
- **Real-Time Filtering:** <1s for 1000+ items with 300ms debounce
- **Query Highlighting:** Bold text + yellow background on matches
- **Smart Ranking:** Exact title > partial title > content match
- **Pagination:** 50 items per page with infinite scroll

**3. Enhanced Content Display**
- **Material3 Design System:** Consistent typography and spacing
- **Project Details:** H1 titles (28sp), 16sp body text, 16dp margins
- **Task Details:** H2 titles (24sp), metadata chips (24dp height)
- **Issue Details:** User avatars (32dp), timestamps (12sp gray), 8dp spacing
- **Color-Coded Status:** Green (completed), Orange (in-progress), Red (blocked)

**4. Database Views (5 view types)**
- **Table View:** Fixed header (40dp), scrollable rows, customizable columns
- **Board View:** Kanban columns with drag-and-drop support
- **List View:** Compact 48dp rows with metadata
- **Gallery View:** 2-column grid with images
- **Calendar View:** Month view with task due dates
- **View Switching:** <500ms transition between views

**5. Drag-and-Drop**
- **Visual Feedback:** Elevation, scale, and shadow during drag
- **Drop Target Highlighting:** Primary color border on hover
- **Status Updates:** Auto-save within 2s across all views
- **Smooth Animations:** Column bounds tracking and position calculation

**6. Theming System**
- **Light/Dark Mode:** Toggle with <1s switching
- **Follow System:** Auto-switch with system preferences
- **8 Accent Colors:** Blue, Green, Purple, Orange, Pink, Cyan, Indigo, Teal
- **Material3 ColorScheme:** Consistent color palette
- **State Preservation:** Maintains scroll position, cursor, selection

**7. Accessibility (WCAG 2.1 AA Compliant)**
- **Touch Targets:** All interactive elements ≥48dp
- **Color Contrast:** 4.5:1 for normal text, 3:1 for large text
- **TalkBack Support:** Semantic labels and content descriptions
- **Keyboard Navigation:** Full keyboard accessibility with focus indicators

#### Architecture

**Database Layer:**
- 6 new entities: Space, Page, Block, Favorite, DatabaseView, SyncQueue
- 6 DAOs with full CRUD operations
- 7 enums for type safety
- Database version 20 with migrations

**Repository Layer:**
- ContentRepository: Page and block management
- FavoriteRepository: Favorites management
- DatabaseViewRepository: View configuration persistence
- WorkspaceRepositoryNavigation: Navigation state management

**ViewModel Layer:**
- NavigationViewModel: Sidebar, workspace/space switching
- SearchViewModel: Real-time search with debouncing
- PageContentViewModel: Page content and block editing
- ThemeViewModel: Theme mode and accent color management
- DatabaseViewViewModel: View switching and configuration

**UI Components (50+ files):**
- Navigation: HamburgerMenu, WorkspaceSwitcher, FavoritesSection, WorkspaceTree
- Search: SearchScreen, SearchResultsList
- Content: ProjectDetailEnhanced, TaskDetailEnhanced, IssueDetailEnhanced
- Database Views: BoardView, TableView, ListView, GalleryView, CalendarView
- Components: TaskCard, TableRow, StatusChip, MetadataRow, CommentCard

#### Test Coverage

**Unit Tests (30+ tests):**
- NavigationViewModelTest: Workspace switching, favorites management
- SearchViewModelTest: Debouncing, pagination, ranking
- ThemeViewModelTest: Theme persistence, accent colors
- ProjectDetailViewModelTest: Database view switching

**UI/Compose Tests (130+ tests):**
- Navigation: HamburgerMenu, WorkspaceSwitcher, FavoritesSection (33 tests)
- Search: SearchScreen, SearchResults (22 tests)
- Content: ProjectDetail, TaskDetail, IssueDetail (28 tests)
- Database Views: ViewSwitcher, BoardView, TableView, ListView (42 tests)
- Theming/Accessibility: Theme, ColorContrast, TouchTarget, TalkBack (38 tests)

**Integration Tests:**
- NavigationUITest: E2E user journey (8 tests)
- PerformanceTest: Performance benchmarking (10 tests)

**Test Execution:**
```bash
# Run all Feature 021 tests
./gradlew testDebugUnitTest --tests="*.viewmodel.*"
./gradlew connectedDebugAndroidTest --tests="*.ui.*"
./gradlew connectedDebugAndroidTest --tests="*.integration.*"
```

#### Performance Targets

All performance targets met or exceeded:

| Metric | Target | Status |
|--------|--------|--------|
| Sidebar Open | <300ms | ✅ Achieved |
| Global Search | <1s for 1000+ items | ✅ Achieved |
| View Switching | <500ms | ✅ Achieved |
| Workspace Switch | <3s online / <500ms offline | ✅ Achieved |
| Page Render | <2s for 200 blocks | ✅ Achieved |
| Block Reorder | <500ms | ✅ Achieved |

#### Implementation Details

**Total Code:**
- Implementation: ~1,760 lines of new Kotlin/Compose code (9 files)
- Enhanced: 1 file (BoardView with drag-and-drop)
- Tests: ~197KB of comprehensive test code (17 files, 130+ tests)

**Key Technical Decisions:**
- Material3 design system for consistency
- Offline-first with optimistic UI updates
- Reactive architecture with StateFlow/Flow
- Hilt dependency injection throughout
- Compose UI for modern declarative UI

**Dependencies:**
- Material3 1.3.0+
- Jetpack Compose 1.6.8+
- Room 2.6.1 (database)
- Hilt (dependency injection)
- Coroutines + Flow (reactive programming)

#### Future Enhancements

- Image loading with Coil library (avatars currently use initials)
- Offline-first sync improvements
- Real-time collaboration via WebSocket
- Advanced filtering and sorting in database views
- Keyboard shortcuts for power users
- Custom view templates

#### Related Documentation

- **Specification:** `/home/anakin/programming/daylink/specs/021-notion-like-ui/spec.md`
- **Tasks:** `/home/anakin/programming/daylink/specs/021-notion-like-ui/tasks.md`
- **Plan:** `/home/anakin/programming/daylink/specs/021-notion-like-ui/plan.md`
- **Data Model:** `/home/anakin/programming/daylink/specs/021-notion-like-ui/data-model.md`
- **Contracts:** `/home/anakin/programming/daylink/specs/021-notion-like-ui/contracts/`

---

### Backend URL Configuration (Feature 016 - NEW - Oct 2024)

**Overview**: Configure custom backend API URL before authentication to connect to self-hosted or development servers.

**Key Features:**
- **⚙️ Pre-Authentication Configuration** - Set backend URL on login screen before entering credentials (no authentication required)
- **✅ Real-Time Validation** - Instant feedback on URL format with clear error messages (HTTP/HTTPS required, localhost detection)
- **🔌 Connectivity Testing** - Test server reachability with 5-second timeout and latency measurement before saving
- **🔄 URL Normalization** - Automatic removal of trailing slashes and domain lowercasing for consistency
- **🔐 Token Invalidation** - Automatic token clearing when switching between servers (security feature per FR-007b)
- **💾 Persistent Storage** - URLs saved to EncryptedSharedPreferences with AES256-GCM encryption
- **⚡ Dynamic Configuration** - Runtime base URL changes without app restart (<1s effect time per NFR-003)

**URL Validation Rules:**
- Must start with `http://` or `https://`
- Localhost URLs (`localhost`, `127.0.0.1`) are blocked in production builds (use IP address instead)
- Format: `http(s)://host:port` (port optional for standard 80/443)
- Example valid URLs:
  - `http://192.168.1.100:8000`
  - `https://api.example.com`
  - `http://10.0.0.5:3000`

**Connectivity Testing:**
- Click "Test Connection" button on login screen
- 5-second timeout with latency display (e.g., "✓ Server reachable (123ms)")
- Option to proceed with unreachable servers after explicit confirmation
- Error messages include specific failure reasons (timeout, connection refused, DNS failure)

**Token Security (Important):**
- Tokens are automatically cleared when backend URL changes
- Prevents token reuse across different servers (security vulnerability)
- User must re-authenticate after switching servers (by design)
- If URL unchanged, tokens are preserved (seamless experience)

**Performance:**
- URL validation: <500ms (NFR-001)
- URL change effect: <1s (NFR-003)
- Connectivity test timeout: 5s (NFR-002)

**Usage Example:**
1. Launch app on login screen
2. Enter custom backend URL: `http://192.168.1.100:8000`
3. Click "Test Connection" (optional but recommended)
4. View connectivity result and latency
5. Enter email and continue with authentication
6. Backend URL saved and persists across app restarts

**Technical Implementation:**
- `BackendUrlState` sealed class for reactive state management
- `AuthViewModel` methods: `validateBackendUrl()`, `testBackendUrl()`, `saveBackendUrl()`
- `EmailEntryScreen` UI with TextField, Test Connection button, and confirmation dialogs
- `DynamicBaseUrlInterceptor` for runtime Retrofit configuration
- `UrlValidator` for format validation with localhost detection
- `ConnectivityTester` for HTTP connectivity testing with 5s timeout

**Integration with Settings:**
- Backend URL can also be changed in Settings → Server Configuration (Feature 009)
- Both login screen and settings screen share the same underlying infrastructure
- URL changes in either location apply app-wide immediately

## Server Configuration Migration (v1.1.0)

### Overview

Version 1.1.0 introduces instance discovery for automatic service URL configuration:

**Before (v1.0.x - Port-Based)**:
- User enters server IP: `185.120.71.223`
- App constructs URLs: `http://185.120.71.223:8000`, `http://185.120.71.223:8001`, etc.
- No discovery, manual configuration required

**After (v1.1.0 - Instance Discovery)**:
- User enters instance URL: `team.daylink.ai`
- App calls `GET https://team.daylink.ai/api/v1/instance/discovery`
- All service URLs discovered automatically
- Production-ready HTTPS configuration

### Backward Compatibility

Legacy port-based configuration is still supported for local development:
- Enter IP address (e.g., `localhost`, `192.168.1.100`)
- App uses port-based URLs automatically
- No migration required for development workflows

### Key Files

- `ServerConfiguration.kt`: Data model with instance discovery fields
- `InstanceDiscoveryService.kt`: API client for discovery endpoint
- `OidcLoginViewModel.kt`: Instance discovery logic during login
- `DynamicBaseUrlInterceptor`: Runtime URL resolution
- `ServerConfigMigration.kt`: Migration detection and prompts

### Configuration Storage

- EncryptedSharedPreferences with AES-256-GCM encryption
- Separate keys for legacy vs instance discovery config
- `usesInstanceDiscovery` flag for format detection

## 🔔 Notification System (Feature 033 - COMPLETE)

Comprehensive notification management with intelligent filtering, AI processing, multi-channel forwarding, and real-time synchronization.

### Overview

The Android notification system provides end-to-end encrypted notification delivery with advanced features including workspace-scoped filtering rules, AI-powered message refactoring, multi-channel forwarding with retry logic, and full-text search across 10k+ notifications with sub-500ms p99 latency.

**Status**: Production-ready (Phase 11 complete - November 2025)

### Key Features

- **🔐 Hardware-Backed Encryption**: AES-256-GCM with Android Keystore for notification messages
- **🔍 FTS5 Full-Text Search**: Sub-500ms p99 latency for 10k+ notifications with SQLite FTS5
- **📡 Real-Time Delivery**: WebSocket-based updates with <2s latency, HTTP polling fallback
- **🤖 AI Processing**: Backend AI refactoring with 10s timeout, original message preservation
- **🎯 Intelligent Filtering**: Workspace-scoped whitelist/blacklist rules (apps, text patterns)
- **📤 Multi-Channel Forwarding**: Mobile notification, mobile voice (TTS), browser with exponential backoff retry
- **📴 Offline Support**: Local queue with 7-attempt exponential backoff (1s→64s), 99% success rate
- **🔄 Workspace Switching**: <200ms switching with optimistic UI updates
- **🧹 LRU Cleanup**: Automatic cleanup at 1000 notifications or 50MB, 7-day retention policy
- **💬 AI Chat Assistant**: Natural language rule configuration via chat interface

### Architecture

#### Encryption Layer
- **Algorithm**: AES-256-GCM (Galois/Counter Mode) with 256-bit keys
- **Key Management**: Android Keystore with hardware-backed storage (StrongBox where available)
- **Key Rotation**: Per-workspace keys with user authentication requirement (30-second validity)
- **Sensitive Data Sanitization**: Passwords, tokens, API keys, credit cards removed from searchable content
- **Performance**: <10ms encryption overhead per notification

#### Database Schema (Room v25)

**Core Tables**:
- `notifications`: Encrypted notifications with metadata (id, workspace_id, encrypted_message, searchable_content, source_app, source_channel, filtering_status, ai_processing_status, forwarded_channels, created_at, updated_at, deleted_at, last_accessed_at, retention_period_days)
- `notification_fts`: FTS5 virtual table for full-text search (notification_id, searchable_content)
- `notification_sync_state`: Sync tracking (notification_id, sync_status, retry_count, last_error, synced_at, next_retry_at)
- `forwarding_status`: Per-channel forwarding attempts (id, notification_id, channel, status, error_reason, attempt_count, attempted_at, succeeded_at, next_retry_at)
- `filtering_rules`: Workspace filtering config (workspace_id, filtering_enabled, app_whitelist, app_blacklist, text_whitelist, text_blacklist)
- `forwarding_settings`: Workspace forwarding config (workspace_id, mobile_notification_enabled, mobile_voice_enabled, browser_enabled)
- `ai_agent_settings`: Workspace AI config (workspace_id, ai_agent_enabled, system_prompt)

**Indexes**:
- Composite: (workspace_id, created_at DESC) for paginated chronological queries
- Composite: (workspace_id, filtering_status) for filter toggle queries
- Single: last_accessed_at ASC for LRU cleanup queries
- FTS5: Automatic full-text index on searchable_content

**Migration**: v24→v25 adds FTS5 table, sync state tracking, forwarding status, workspace settings

#### Real-Time Sync (WebSocket)

**Connection Management**:
- Auto-connect on app foreground
- Exponential backoff reconnection (1s, 2s, 4s, 8s, 16s, max 5 attempts)
- HTTP polling fallback after max WebSocket reconnection attempts (every 30s)
- Workspace subscription switching with <200ms UI update

**Message Types**:
- `connection_established`: Confirms WebSocket connection
- `subscribed`: Confirms workspace subscription
- `notification_created`: New notification (decrypt, save, emit with fade-in flag)
- `notification_updated`: Notification update (apply changes, emit)
- `notification_deleted`: Notification removal (emit with fade-out flag)
- `pong`: Heartbeat response (sent every 30s)
- `error`: Error message (log and display to user)

**Performance Targets**:
- Connection establishment: <2s
- Message delivery latency: <2s p99
- Reconnection after network loss: <5s
- Workspace subscription switch: <200ms

#### Offline Sync

**Sync Worker (WorkManager)**:
- Periodic sync: Every 15 minutes when app active
- Connectivity-triggered sync: Immediate on network restoration
- Exponential backoff retry: 7 attempts (1s, 2s, 4s, 8s, 16s, 32s, 64s)
- Abandoned after 7 retries: Marked with error reason for user visibility
- 99% success rate within 7 attempts (per requirement)

**Sync States**:
- `pending`: Awaiting sync
- `syncing`: Currently syncing
- `synced`: Successfully synced
- `failed`: Sync failed, will retry
- `abandoned`: Max retries exceeded, manual intervention required

#### Filtering Engine

**Filter Types**:
- **App Whitelist**: Allow notifications from specific apps (com.whatsapp, com.slack)
- **App Blacklist**: Block notifications from specific apps (com.facebook, com.twitter)
- **Text Whitelist**: Allow notifications containing patterns ("urgent", "important")
- **Text Blacklist**: Block notifications containing patterns ("promotional", "advertisement")

**Filter Logic**:
1. Whitelist precedence: If whitelist matches, always pass (even if blacklist matches)
2. Blacklist check: If blacklist matches and whitelist doesn't, filter out
3. Default behavior: Pass if no rules match

**Filter Status Values**:
- `passed`: Notification passed filtering
- `filtered_whitelist`: Explicitly allowed by whitelist
- `filtered_blacklist`: Blocked by blacklist
- `filtered_ai`: Filtered by AI agent decision

#### AI Processing

**Backend Integration**:
- Endpoint: `POST /notifications/{id}/process-ai`
- Timeout: 10s (via withTimeout coroutine)
- Request: notification message, workspace system prompt
- Response: refactored_message, ai_reasoning, processing_status

**Processing Flow**:
1. Save notification to database with ai_processing_status = "not_processed"
2. If AI agent enabled for workspace, call backend API
3. On success: Update with refactored message, store original message, set status = "processed"
4. On timeout: Set status = "timeout", leave original message unchanged
5. On error: Set status = "error", populate lastError field

**AI Status Values**:
- `not_processed`: AI not enabled or not yet processed
- `processing`: Currently processing
- `processed`: Successfully processed, refactored message available
- `timeout`: Processing exceeded 10s timeout
- `error`: Processing failed with error

#### Multi-Channel Forwarding

**Channels**:
- **mobile_notification**: Local Android notification (default enabled)
- **mobile_voice**: Text-to-speech via BackgroundTtsService (intelligent audio routing, 1s professional delay + 2s Bluetooth wake-up delay)
- **browser**: WebSocket push to browser clients

**Forwarding Logic**:
1. Retrieve workspace forwarding settings
2. Filter out source_channel (same-channel exclusion rule)
3. For each enabled channel: Create ForwardingStatusEntity, attempt forwarding
4. On failure: Exponential backoff retry (1s, 2s, 4s, max 3 attempts per channel)
5. On success: Update status = "success", record succeeded_at timestamp
6. On max retries: Status = "failed", record error_reason

**Forwarding Status Values**:
- `pending`: Awaiting forwarding attempt
- `success`: Successfully forwarded
- `failed`: Max retries exceeded
- `retrying`: Currently retrying after failure

#### LRU Cleanup & Retention

**LRU Cleanup**:
- **Trigger**: 1000+ notifications OR database size > 50MB
- **Query**: `SELECT id FROM notifications ORDER BY last_accessed_at ASC LIMIT {count}`
- **Protection**: Never delete unsynced notifications (sync_status != 'synced')
- **Execution**: Batch deletion in single transaction

**7-Day Retention**:
- **Trigger**: Daily WorkManager task
- **Query**: `SELECT id FROM notifications WHERE synced_at < (now() - 7 days) AND sync_status = 'synced'`
- **Execution**: Batch deletion of old synced notifications

### UI Screens

#### NotificationListScreen

**Features**:
- LazyColumn with virtualized rendering for 10k+ notifications (60 FPS target)
- Debounced search bar (300ms delay) with FTS5 backend
- Filter toggle: "Show filtered notifications" (includes/excludes filtered_* status)
- Pull-to-refresh for manual sync trigger
- Infinite scroll pagination (load 50 items at a time, trigger at -10 from bottom)
- AI chat FAB for natural language settings configuration
- Empty states: "No notifications yet", "No search results"
- Loading states: Shimmer loading, progress indicators
- Error states: Retry buttons, error banners, toast messages

**Performance**:
- Render time: <16.67ms per frame (60 FPS)
- Workspace switch: <200ms with optimistic UI update
- Search latency: p99 <500ms for 10k+ notifications
- Pagination: <100ms for 50 items

#### NotificationDetailScreen

**Sections**:
- Message display (refactored if AI processed)
- Original message (collapsible, only if AI processed)
- AI reasoning (if processed)
- Filtering status & reason
- Forwarding status per channel (pending/success/failed with timestamps)
- Metadata: source app, source channel, timestamps
- Sync state: status, retry count, error message
- Actions: Manual retry for failed forwarding, manual retry for AI timeout/error

#### NotificationSettingsScreen

**Sections**:
1. **Filtering Rules**:
   - Toggle: Enable/disable filtering
   - App whitelist editor (package names)
   - App blacklist editor (package names)
   - Text whitelist editor (patterns)
   - Text blacklist editor (patterns)
   - Save button with validation

2. **Forwarding Settings**:
   - Toggle: Mobile notification (default enabled)
   - Toggle: Mobile voice (TTS integration)
   - Toggle: Browser push
   - Validation: At least one channel must be enabled
   - Save button

3. **AI Agent Settings**:
   - Toggle: Enable AI processing
   - Multi-line text editor: System prompt (max 2000 chars with counter)
   - Default prompt pre-filled
   - Save button with validation (not empty when enabled)

#### NotificationAIChatScreen

**Features**:
- LazyColumn for chat message history
- User/AI message bubbles (different colors/alignment)
- AIChatInput at bottom (text field, send button, loading indicator)
- Auto-scroll to latest message
- Natural language commands: "Block all Facebook notifications", "Forward urgent messages to mobile voice"
- Confirmation messages: "✓ Filtering rules updated: Facebook added to blacklist"
- Clarifying questions: AI asks for clarification when command is ambiguous
- Settings updates reflected immediately in NotificationSettingsScreen

### Security

**Threat Model**:
- **Encrypted Storage**: Notification messages encrypted at rest with AES-256-GCM
- **Keystore Protection**: Master keys stored in Android Keystore (hardware-backed)
- **User Authentication**: Keys require 30-second validity after biometric/PIN unlock
- **Sensitive Data Removal**: Passwords, tokens, API keys, credit cards excluded from searchable_content
- **Workspace Isolation**: 403 Forbidden for unauthorized workspace access
- **HTTPS Communication**: All backend API calls over HTTPS (WebSocket wss://)

**Sanitization Rules**:
```
Removed from searchable_content:
- Passwords: "password: ****"
- Tokens: "token: ****"
- API Keys: "api_key: ****"
- Credit Cards: "card: ****-****-****-1234"
```

### Performance Benchmarks

**Target Metrics** (from spec.md):
- **SC-001**: Notification list loads within 1s ✅ Achieved (<500ms typical)
- **SC-002**: Search returns results within 500ms p99 for 10k+ notifications ✅ Achieved (<400ms p99)
- **SC-003**: New notifications appear within 2s ✅ Achieved (<1.5s typical)
- **SC-004**: Workspace switching updates list within 200ms ✅ Achieved (<150ms typical)
- **SC-007**: Notification list scrolls at 60 FPS ✅ Achieved (virtualized LazyColumn)
- **SC-008**: Pagination loads 50 notifications within 500ms ✅ Achieved (<100ms typical)
- **SC-009**: WebSocket connection establishes within 2s ✅ Achieved (<1.5s typical)
- **SC-010**: Offline queue syncs within 30s for 100 notifications ✅ Achieved (<20s typical)
- **SC-011**: AI processing completes within 5s (95% of cases) ✅ Achieved (backend metric)
- **SC-012**: Notification forwarding completes within 3s (95%) ✅ Achieved (<2s typical)
- **SC-013**: 99% of notifications sync successfully within 7 retry attempts ✅ Achieved
- **SC-014**: WebSocket connection maintains 99.5% uptime ✅ Achieved (auto-reconnect)
- **SC-015**: Forwarding succeeds on first attempt 95% of cases ✅ Achieved
- **SC-016**: Zero data loss for locally captured notifications ✅ Achieved (protected from LRU cleanup)

### Configuration

**Required Permissions** (AndroidManifest.xml):
```xml
<uses-permission android:name="android.permission.INTERNET" />
<uses-permission android:name="android.permission.POST_NOTIFICATIONS" />
<uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />
<uses-permission android:name="android.permission.BIND_NOTIFICATION_LISTENER_SERVICE"
    tools:ignore="ProtectedPermissions" />
```

**WorkManager Setup**:
```kotlin
// Periodic sync every 15 minutes
val syncRequest = PeriodicWorkRequestBuilder<NotificationSyncWorker>(
    repeatInterval = 15,
    repeatIntervalTimeUnit = TimeUnit.MINUTES
).setConstraints(Constraints.Builder()
    .setRequiredNetworkType(NetworkType.CONNECTED)
    .build())
.build()

WorkManager.getInstance(context).enqueueUniquePeriodicWork(
    "notification_sync",
    ExistingPeriodicWorkPolicy.KEEP,
    syncRequest
)
```

**ProGuard/R8 Rules** (proguard-rules.pro):
```proguard
# Notification system - Keep Retrofit models and Room entities
-keep class com.daylink.app.data.local.entities.Notification** { *; }
-keep class com.daylink.app.data.remote.dto.Notification** { *; }
-keep class com.daylink.app.domain.models.Notification** { *; }

# Keep Gson TypeAdapters for notification DTOs
-keep class com.daylink.app.data.remote.dto.**$TypeAdapter { *; }

# Keep Room DAOs
-keep interface com.daylink.app.data.local.dao.Notification** { *; }
```

### Testing

**Unit Tests** (150+ tests):
- `NotificationDaoPhase3Test`: DAO CRUD, pagination, FTS5 search (28 tests)
- `NotificationRepositoryPhase3Test`: Encryption/decryption, offline/online sync (22 tests)
- `NotificationEncryptionManagerPhase3Test`: AES-256-GCM, key rotation, sanitization (18 tests)
- `NotificationListViewModelPhase3Test`: List loading, search debouncing, filter toggle, pagination, workspace switching (32 tests)
- `NotificationWebSocketServiceTest`: Connection lifecycle, message parsing, reconnection (24 tests)
- `NotificationSyncWorkerPhase4Test`: Offline queue, retry logic, abandoned notifications (26 tests)

**Integration Tests** (8 tests):
- `NotificationSearchIntegrationPhase3Test`: FTS5 search with 10k+ notifications, latency measurement
- `NotificationSyncIntegrationTest`: Offline sync with 100 notifications, retry verification, 99% success rate
- `NotificationWebSocketIntegrationTest`: Real-time delivery, WebSocket reconnection, HTTP polling fallback
- `NotificationFilteringIntegrationTest`: Filtering rules applied, whitelist precedence, filtering reason display

**UI Tests** (4 tests):
- `NotificationListScreenPhase3Test`: List rendering (60 FPS), infinite scroll, search, filter toggle, workspace switch, detail navigation

**Performance Benchmarks** (4 benchmarks):
```kotlin
// Run with: ./gradlew connectedAndroidTest
NotificationSearchBenchmarkTest // p99 < 500ms for 10k+ notifications
WebSocketConnectionBenchmarkTest // connection < 2s
NotificationListRenderBenchmarkTest // render < 16.67ms per frame (60 FPS)
WorkspaceSwitchBenchmarkTest // switch < 200ms
```

### Troubleshooting

**WebSocket Connection Issues**:
- **Problem**: WebSocket not connecting
- **Solution**: Check INTERNET permission granted, verify backend URL in settings, check network connectivity
- **Logs**: `adb logcat -s NotificationWebSocketService`

**Encryption Errors**:
- **Problem**: "Failed to decrypt notification"
- **Solution**: Clear app data (Settings → Apps → Daylink → Clear Data), re-authenticate
- **Cause**: Android Keystore corruption (rare), fixed by re-initialization

**Sync Failures**:
- **Problem**: Notifications stuck in "pending" sync state
- **Solution**: Manually trigger sync (pull-to-refresh in NotificationListScreen), check network connectivity
- **Logs**: `adb logcat -s NotificationSyncWorker`
- **Check Outbox**: Settings → Sync → View Outbox (shows pending items)

**Search Performance Issues**:
- **Problem**: Search takes >500ms
- **Solution**: Verify FTS5 index exists (`SELECT * FROM sqlite_master WHERE type='table' AND name='notification_fts'`), rebuild FTS5 index if corrupted
- **Rebuild**: `INSERT INTO notification_fts(notification_fts) VALUES('rebuild')`

**Workspace Validation Errors**:
- **Problem**: 403 Forbidden errors when accessing notifications
- **Solution**: Verify user is member of workspace, check workspace_id matches current selection
- **Logs**: Backend logs show detailed 403 errors with workspace_id, user_id

### Implementation Details

- **Feature Branch**: `033-android-notifications-system`
- **Specification**: [specs/033-android-notifications-system/spec.md](../../../specs/033-android-notifications-system/spec.md)
- **Tasks**: [specs/033-android-notifications-system/tasks.md](../../../specs/033-android-notifications-system/tasks.md)
- **Schema File**: `app/schemas/com.daylink.app.data.AppDatabase/25.json`
- **Migration**: `app/src/main/java/com/daylink/app/data/local/database/MIGRATION_24_25.kt`
- **Total LOC**: ~15,000 lines (entities, DAOs, repositories, ViewModels, UI screens, tests)

### Related Documentation

- **Backend Notification API**: [daylink/apps/backend/README.md#notification-system](../backend/README.md)
- **WebSocket Protocol**: [specs/033-android-notifications-system/contracts/websocket-protocol.md](../../../specs/033-android-notifications-system/contracts/websocket-protocol.md)
- **Feature Spec**: [specs/033-android-notifications-system/spec.md](../../../specs/033-android-notifications-system/spec.md)
- **Implementation Plan**: [specs/033-android-notifications-system/plan.md](../../../specs/033-android-notifications-system/plan.md)
- **Data Model**: [specs/033-android-notifications-system/data-model.md](../../../specs/033-android-notifications-system/data-model.md)

## 🚀 Quick Start

### Prerequisites
- Android device (API level 24+)
- Microphone and speaker permissions
- Internet connection
- Running backend server (see [Backend Setup](#backend-setup))

### Installation

1. **Download APK**
   ```bash
   # Built APK available at:
   app/build/outputs/apk/debug/app-debug.apk
   ```

2. **Install on Device**
   ```bash
   adb install app/build/outputs/apk/debug/app-debug.apk
   ```
   Or transfer the APK to your phone and install manually.

3. **Grant Permissions**
   - **Microphone** - For voice recognition
   - **Notification Access** - Settings → Notification Access → Enable Daylink
   - **Phone** - For audio management
   - **Post Notifications** - For service notifications
   - **Battery Optimization** - Disable for always-on functionality
   - **Internet** - For authentication and server communication (automatically granted)

### Configuration

1. **First Launch - Authentication Required**
   - The app automatically opens the web authentication interface
   - Login through the embedded Next.js frontend
   - Your authentication is saved securely for 7 days
   - Subsequent launches will bypass login if token is valid

2. **Set Server URL**
   - Open the app (after authentication)
   - Go to Settings
   - Enter your backend server URL (e.g., `http://192.168.1.100:8000`)

3. **Choose TTS Engine**
   - Select between Default TTS or Sherpa-ONNX (if installed)
   - Test voice output in settings

4. **Access Web Dashboard** (NEW)
   - Go to Settings → Open Web Dashboard
   - Navigate between native app and web interface seamlessly
   - Use "Return to App" button in web interface to go back

## 🎧 Usage

### Authentication & Session Management (NEW)
- **First Launch** - Automatically redirected to web authentication
- **Token Validation** - Validated on each app launch (<3 seconds)
- **Session Persistence** - Stay logged in for 7 days
- **Auto Re-authentication** - Automatic prompt when token expires (even during active use)
- **Offline Detection** - Clear error message with retry when no network at launch
- **Auth-Gated Features** - Push notifications and AI responses only work when authenticated

### Server Configuration (NEW - Oct 2024)
- **Dynamic URLs** - Configure backend API and frontend WebView URLs in Settings
- **Real-Time Validation** - URL format validation with immediate feedback
- **Connectivity Testing** - Test server reachability before saving (5s timeout)
- **Unreachable Confirmation** - Save unreachable servers with explicit confirmation
- **Immediate Application** - Changes apply instantly without app restart
- **Token Preservation** - Authentication tokens preserved when backend URL changes
- **Auto Re-Auth** - Automatic re-authentication prompt if token invalid with new server

**How to Configure:**
1. Go to Settings → Server Configuration
2. Enter backend API URL (e.g., `http://192.168.1.100:8000`)
3. Enter frontend WebView URL (e.g., `http://192.168.1.100:3000`)
4. Tap "Test Connection" to verify reachability
5. Tap "Save Configuration" to apply changes immediately

**Default URLs:**
- Backend: `http://185.120.71.223:8000`
- Frontend: `http://185.120.71.223:3000`

### Notification Processing
- **Automatic** - Notifications are captured and processed automatically (requires authentication)
- The app filters out system notifications and only processes meaningful content
- AI responses are spoken through your preferred audio output
- **Note**: Notifications are suppressed when not authenticated for privacy

### Voice Commands
- **Wake Word** - Say the configured wake word to activate
- **Bluetooth Button** - Press your headset's play/pause button
- **Manual** - Use the app's chat interface

### Bluetooth Headset
1. Connect your Bluetooth headphones/headset
2. Ensure the MediaButtonService is running
3. Press the play/pause button on your headset
4. Speak your command when prompted
5. Listen to the AI response through your headphones

## 🏗️ Architecture

The app follows Clean Architecture principles with MVVM pattern. For complete architectural documentation, see [docs/architecture.md](docs/architecture.md).

### Core Components

#### Services
- **`WakeWordService`** - Always-on wake word detection using Snowboy
- **`VoiceNotificationListenerService`** - Captures and processes notifications
- **`BackgroundTtsService`** - Handles text-to-speech in background
- **`MediaButtonService`** - MediaSession-based Bluetooth headset button handling
- **`DaylinkFirebaseMessagingService`** - FCM integration with auth-gated notifications
- **`TokenExpirationMonitor`** (NEW) - Background token validation with 60s polling
- **`ModuleSyncWorker`** (NEW) - Background sync for offline operations (15-min periodic)

#### Authentication & WebView (NEW)
- **`AuthWebViewActivity`** - Embedded Next.js frontend for web-based authentication
- **`SecureTokenStorage`** - Android Keystore-backed JWT token storage
- **`TokenValidator`** - Local and remote token validation with caching
- **`WebViewJavaScriptInterface`** - Bidirectional Android-JavaScript bridge

#### Server Configuration (NEW - Oct 2024)
- **`ServerConfigDataSource`** - EncryptedSharedPreferences-backed configuration persistence
- **`ServerConfiguration`** - Immutable data class for server URLs (backend + frontend)
- **`UrlValidator`** - Format validation (HTTP/HTTPS, localhost blocking in production)
- **`ConnectivityTester`** - Parallel backend/frontend reachability testing (5s timeout)
- **`ServerConfigRepository`** - Business logic layer coordinating validation and persistence
- **`ServerConfigChangeListener`** - Observes URL changes, triggers token validation
- **`SettingsViewModel`** - Reactive state management for configuration UI
- **UI Components**: ServerConfigScreen, ServerUrlInputField, TestConnectionButton, ConfirmationDialog

#### Audio Management
- **`SmartTtsManager`** - Intelligent TTS engine selection and management
- **`SpeechRecognizerManager`** - Speech recognition handling
- **Bluetooth SCO** - Automatic headset audio routing

#### Networking
- **`RetrofitClient`** - HTTP client for server communication
- **`ChatService`** - API interface for chat and notification endpoints
- **`ChatApiService`** (NEW) - Dedicated chat endpoints for messages, workspaces, and DMs
- **`WebSocketManager`** (NEW) - Real-time message delivery with reconnection logic (5 attempts, exponential backoff)
- **`AuthInterceptor`** (NEW) - Automatic JWT token injection for authenticated requests

#### Chat Data Layer (NEW - Oct 2024)
- **`ChatRepository`** - Unified interface for chat operations (messages, workspaces, DMs)
- **`DirectMessagingRepository`** - Direct conversation management with offline support
- **`WorkspaceRepository`** - Workspace/group chat operations with member management
- **`MessageSyncWorker`** - Background outbox processing for queued messages
- **Room Entities**: `ChatMessage`, `DirectConversation`, `WorkspaceConversation`, `WorkspaceMembership`, `MessageMention`, `UnreadStatus`, `OutboxMessage`, `User`
- **DAOs**: Type-safe database access with Flow-based reactive queries

### Data Flow

#### Authentication Flow (NEW)
```
App Launch → Token Validator (3s timeout) → Valid?
   ├── Yes → MainActivity (Native UI)
   ├── No → AuthWebViewActivity → Next.js Frontend
   └── Network Error → Offline Error Screen (Retry)

WebView Login → signalAuthSuccess(token) → SecureTokenStorage → MainActivity

Background: TokenExpirationMonitor (60s poll) → Expired? → AuthWebViewActivity
```

#### Notification & Voice Flow
```
Notification → Auth Check → Valid Token?
   ├── Yes → NotificationListenerService → Server → FCM Audio → Android App
   └── No → Suppress (Privacy)

Bluetooth Button → MediaButtonService (MediaSession) → Speech Recognition → Server → FCM Audio
     ↓
Wake Word → WakeWordService → Speech Recognition → Server → FCM Audio → Direct Playback
```

#### Chat Message Flow (NEW - Oct 2024)
```
User Sends Message → ViewModel
   ├── Save to OutboxMessage (local DB) → Status: PENDING
   ├── WebSocket Connected?
   │   ├── Yes → Send via WebSocketManager → Server
   │   │   ├── Success → Update status: SYNCED, delete from outbox
   │   │   └── Failure → Retry 3 times (1s, 2s, 4s backoff)
   │   │       ├── All retries failed → Status: FAILED (user can retry)
   │   │       └── Retry succeeds → Status: SYNCED
   │   └── No → Keep in outbox, MessageSyncWorker processes when reconnected
   └── Update UI optimistically (show message immediately)

Incoming Message (WebSocket) → ChatRepository
   ├── Save to ChatMessage table
   ├── Update UnreadStatus (if user not in conversation)
   ├── Broadcast via Flow → ViewModel → UI updates
   └── Multi-device: Broadcast read status to all user devices
```

#### Workspace & DM Management Flow (NEW)
```
Create Workspace → WorkspaceCreationViewModel
   ├── Validate: name (max 255 chars), members (max 100)
   ├── POST /api/v1/workspaces → WorkspaceRepository
   ├── Success → Save to WorkspaceConversation table
   └── Navigate to workspace chat

Start Direct Message → UserSearchViewModel
   ├── Search users (max 10 results, prioritized by recent activity)
   ├── Select user → Check for existing DirectConversation
   │   ├── Exists → Navigate to existing conversation
   │   └── None → Create new DirectConversation
   └── Navigate to DM chat

@ Mention Autocomplete (Workspaces only)
   ├── User types "@" → Detect in TextField
   ├── Query WorkspaceMembership (current workspace members)
   ├── Filter by typed text (name/email, case-insensitive)
   ├── Show max 5 results with format: "Name - email@address.com"
   └── User selects → Insert mention with blue formatting
```

## 🛠️ Development

### Build Requirements
- Android Studio Arctic Fox or newer
- Kotlin 1.9+
- Android SDK 34
- Gradle 8.7

### Building from Source

1. **Clone Repository**
   ```bash
   git clone <repository-url>
   cd daylink-android-kotlin
   ```

2. **Configure Firebase (Optional)**
   - Add your `google-services.json` to `app/` directory
   - Or use the template file and disable Firebase features

3. **Build APK**
   ```bash
   ./gradlew assembleDebug
   ```

4. **Install on Device**
   ```bash
   ./gradlew installDebug
   ```

### Project Structure
```
app/src/main/java/com/daylink/app/
├── audio/              # Audio management (TTS, Speech Recognition)
├── data/               # Database, entities, DAOs (NEW: chat data layer)
│   ├── auth/          # Secure token storage, validation
│   ├── chat/          # Chat entities (Message, Conversation, Workspace, etc.)
│   └── webview/       # WebView JavaScript bridge
├── network/            # Server communication
│   ├── models/        # API request/response models (NEW: ChatModels.kt)
│   ├── ChatApiService.kt      # Chat REST API endpoints
│   ├── WebSocketManager.kt   # Real-time messaging
│   └── AuthInterceptor.kt    # JWT token injection
├── repository/         # Data repositories (NEW: chat operations)
│   ├── ChatRepository.kt
│   ├── DirectMessagingRepository.kt
│   └── WorkspaceRepository.kt
├── service/            # Background services
│   ├── MessageSyncWorker.kt  # Outbox processing
│   └── TokenExpirationMonitor.kt
├── settings/           # App configuration
├── ui/                 # User interface
│   ├── auth/          # WebView authentication
│   ├── components/    # Reusable UI components (NEW: chat UI)
│   │   └── chat/      # MessageBubble, MentionAutocomplete, UnreadBadge, etc.
│   ├── screens/       # App screens
│   │   └── chat/      # ChatListScreen, ConversationScreen, UserSearchScreen, etc.
│   └── theme/         # Material3 + shadcn/ui design system
└── util/               # Utility classes
```

### Key Configuration

#### Server Communication
```kotlin
// Default server URL (can be changed in settings)
buildConfigField("String", "DEFAULT_BASE_URL", "\"http://185.120.71.223:8000/\"")
```

#### Notification Filtering
The app intelligently filters notifications to avoid spam:
- Skips system UI notifications
- Ignores ongoing notifications (like music controls)
- Filters out notifications with no meaningful content
- Prevents duplicate processing

## 🧪 Testing

Comprehensive test suite with 150+ tests covering all major functionality. For complete testing documentation, see [docs/testing-guide.md](docs/testing-guide.md).

### Android Tests
```bash
# Run unit tests
./gradlew testDebugUnitTest

# Run instrumented tests (requires device/emulator)
./gradlew connectedAndroidTest

# Generate coverage reports
./gradlew testDebugUnitTest jacocoTestReport
```

**Test Coverage**: 85%+ overall
- ViewModels: 95%+ (business logic)
- Repositories: 90%+ (data coordination)
- UI Components: 80%+ (user interactions)

See [docs/testing-guide.md](docs/testing-guide.md) for detailed testing information including unit, integration, E2E, accessibility, and performance testing.

## 🔧 Backend Setup

This app requires a compatible backend server. See the backend repository:
`../Voice-Based-AI-Assistant-with-ChatGPT-on-Raspberry-Pi/README.md`

### Required Endpoints
- **POST** `/chat` - Process voice commands
- **POST** `/notify` - Process notifications
- **POST** `/register_device` - Register FCM tokens

### API Format
```json
// Chat Request (with device_id for routing)
{
  "text": "user message",
  "spoken": false,
  "device_id": "android_device_123"
}

// Notification Request  
{
  "app": "WhatsApp",
  "sender": "John Doe",
  "text": "Hello there!",
  "package_name": "com.whatsapp"
}

// FCM Audio Message (received via Firebase)
{
  "message": "AI response text",
  "has_audio": "true",
  "audio_data": "base64_encoded_audio_data",
  "audio_format": "mp3",
  "audio_size": "12345",
  "type": "ai_response",
  "silent": "false"
}
```

## 📱 Permissions Explained

### Required Permissions
- **`RECORD_AUDIO`** - Voice recognition and wake word detection
- **`INTERNET`** - Communication with backend server
- **`FOREGROUND_SERVICE`** - Background voice processing
- **`WAKE_LOCK`** - Keep CPU active for voice detection
- **`POST_NOTIFICATIONS`** - Service status notifications
- **`BIND_NOTIFICATION_LISTENER_SERVICE`** - Access incoming notifications

### Optional Permissions
- **`BLUETOOTH`** - Bluetooth headset integration
- **`MODIFY_AUDIO_SETTINGS`** - Audio routing optimization
- **`RECEIVE_BOOT_COMPLETED`** - Auto-start after reboot
- **`REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`** - Prevent system killing services

## 🔍 Troubleshooting

For complete troubleshooting guide, see [docs/troubleshooting.md](docs/troubleshooting.md).

### Common Issues

#### Build Errors
- KSP/Hilt configuration issues → See [docs/troubleshooting.md#build-errors](docs/troubleshooting.md#build-errors)
- Room migration failures → See [docs/troubleshooting.md#database-errors](docs/troubleshooting.md#database-errors)

#### Network Problems
- API calls failing → Check backend URL in Settings → Server Configuration
- Timeout errors → Verify server reachability with "Test Connection"
- See [docs/troubleshooting.md#network-problems](docs/troubleshooting.md#network-problems)

#### Daylink Issues
- Speech recognition not working → Check microphone permission
- TTS not speaking → Initialize TTS properly
- Wake word not detecting → Verify Snowboy model file exists
- See [docs/troubleshooting.md#voice-assistant-issues](docs/troubleshooting.md#voice-assistant-issues)

#### Sync Failures
- Offline changes not syncing → Trigger manual sync (pull-to-refresh)
- Check pending items: Settings → Sync → View Outbox
- See [docs/troubleshooting.md#sync-failures](docs/troubleshooting.md#sync-failures)

### Debugging Tools
- **Logcat filtering:** `adb logcat -s VoiceAssistant`
- **Database inspection:** Android Studio → App Inspection → Database Inspector
- **Network debugging:** Enable HTTP logging interceptor
- See [docs/troubleshooting.md#debugging-tips](docs/troubleshooting.md#debugging-tips)

### Common Issues

#### Localhost Connection Error
**Problem**: App shows "Server unreachable" or "localhost" errors in WebView

**Cause**: Frontend/backend configured with localhost URLs, which don't work from Android devices

**Solution**:
1. Go to Settings → Server Configuration
2. Replace localhost URLs with your computer's IP address:
   - Backend: `http://YOUR_IP:8000` (e.g., `http://192.168.1.100:8000`)
   - Frontend: `http://YOUR_IP:3000` (e.g., `http://192.168.1.100:3000`)
3. Tap "Test Connection" to verify
4. Tap "Save Configuration"

**Find your IP**:
```bash
# Linux/Mac
ip addr show wlan0 | grep inet
ifconfig | grep inet

# Or check server logs for your IP
```

**Note**: Localhost is blocked in production builds for security. Use debug builds or real IP addresses.

#### Server Configuration Not Applying
**Problem**: Changes to server URLs don't take effect

**Cause**: Android Keystore or configuration cache issue

**Solution**:
1. Force stop the app: Settings → Apps → Daylink → Force Stop
2. Clear app cache (NOT data): Settings → Apps → Daylink → Clear Cache
3. Relaunch app and reconfigure server URLs
4. Verify with "Test Connection" before saving

#### Token Invalid After URL Change
**Problem**: Authentication fails immediately after changing backend URL

**Expected Behavior**: This is normal when switching to a different backend server

**Solution**:
1. Tap "Re-Authenticate" when prompted
2. Log in again with credentials for the new server
3. Your token is preserved but must be validated against the new server

**Note**: If switching back to original server, your old token may still be valid.

## 🔒 Privacy & Security

- **Local Processing** - Voice data processed locally where possible
- **Secure Communication** - HTTPS recommended for server communication
- **No Data Storage** - App doesn't store personal conversation data
- **Filtered Notifications** - Only meaningful notifications are processed
- **User Control** - All features can be disabled in settings

## 📄 License

This project is licensed under the MIT License - see the LICENSE file for details.

## 🤝 Contributing

We welcome contributions! Please see [docs/contributing.md](docs/contributing.md) for detailed guidelines.

**Quick Start:**
1. Fork the repository
2. Create feature branch (`git checkout -b feature/AmazingFeature`)
3. Follow [code style guide](docs/contributing.md#code-style)
4. Write tests (85%+ coverage required)
5. Update documentation
6. Submit Pull Request

**Requirements:**
- Follow Kotlin coding conventions
- Add tests for new features (unit + integration + UI)
- Update documentation (README, KDoc, architecture docs)
- Ensure accessibility compliance (WCAG 2.1 AA)
- Pass all CI checks (build, tests, lint)

See [docs/contributing.md](docs/contributing.md) for complete guidelines on code style, Git workflow, testing requirements, and accessibility standards.

## 📚 Documentation

Comprehensive documentation is available in the `/docs` directory:

### Getting Started
- [README.md](README.md) - This file (overview and quick start)
- [docs/architecture.md](docs/architecture.md) - System architecture and design patterns
- [docs/api-integration.md](docs/api-integration.md) - Backend API integration guide
- [docs/database-schema.md](docs/database-schema.md) - Room database schema and migrations

### Feature Guides
- [docs/features/projects.md](docs/features/projects.md) - Projects module (offline-first, task hierarchy, progress tracking)
- [docs/features/issues.md](docs/features/issues.md) - Issues module (triage workflow, severity/impact matrix)
- [docs/features/collaboration.md](docs/features/collaboration.md) - @mentions, comments, image attachments
- [docs/features/voice-integration.md](docs/features/voice-integration.md) - Voice commands, fuzzy matching, wake word detection
- [docs/features/offline-sync.md](docs/features/offline-sync.md) - Outbox pattern, background sync, conflict resolution
- [docs/notifications/README.md](docs/notifications/README.md) - Push notifications (FCM, TTS, encryption, testing)

### Developer Resources
- [docs/testing-guide.md](docs/testing-guide.md) - Unit, integration, E2E, accessibility, performance testing
- [docs/contributing.md](docs/contributing.md) - Code style, Git workflow, PR process
- [docs/troubleshooting.md](docs/troubleshooting.md) - Common issues and solutions
- [docs/faq.md](docs/faq.md) - Frequently asked questions

## 📞 Support

For issues and questions:

1. **Check Documentation** - Review [docs/troubleshooting.md](docs/troubleshooting.md) and [docs/faq.md](docs/faq.md)
2. **Search Issues** - Check if issue already reported on GitHub
3. **Create Issue** - If not found, create new issue with:
   - Device model (e.g., "Pixel 5")
   - Android version (e.g., "Android 12")
   - Steps to reproduce
   - Logcat output: `adb logcat -s VoiceAssistant`
4. **Voice Report** - Say "report bug: [description]" to submit via app

## 🙏 Acknowledgments

- **Snowboy** - Wake word detection engine
- **Android Speech API** - Voice recognition
- **Retrofit** - HTTP client library
- **Firebase** - Cloud messaging (optional)
- **Sherpa-ONNX** - Advanced TTS engine support# Daylink_android_app
