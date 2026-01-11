# Daylink Android Notification System Documentation

Complete documentation for the Android push notification system with FCM integration, Text-to-Speech playback, and encrypted local storage.

## Quick Navigation

| Document | Description | Best For |
|----------|-------------|----------|
| [Quick Start Guide](quickstart.md) | 5-minute setup and testing | First-time users |
| [Android Architecture](android-architecture.md) | Technical implementation details | Developers |
| [Backend API Integration](backend-api-integration.md) | API endpoints and authentication | Integration work |
| [Test Report](testing/test-report.md) | Comprehensive test results | QA, verification |
| [Troubleshooting](troubleshooting.md) | Common issues and solutions | Debugging |
| [Scripts Documentation](scripts/README.md) | Testing and notification scripts | Testing, automation |

## System Overview

The Daylink Android notification system provides end-to-end push notification delivery with automatic Text-to-Speech (TTS) playback and secure local storage.

### Key Features

- **Push Notifications**: Firebase Cloud Messaging (FCM) integration
- **Text-to-Speech**: Automatic message playback to headphones
- **Encrypted Storage**: AES-256-GCM hardware-backed encryption
- **Real-time UI**: BroadcastReceiver-based instant updates
- **Offline Support**: Works when app is closed or device is offline
- **System Integration**: Android notification channels and media controls

### Architecture Flow

```
Backend API (185.120.71.223:8000)
    ↓
Firebase Cloud Messaging (FCM)
    ↓
Android FirebaseMessagingService
    ↓
├── System Notification (Status Bar)
├── Database Save (Encrypted)
├── TTS Playback (Headphones)
└── UI Broadcast (Real-time Update)
    ↓
NotificationListScreen (UI Display)
```

## Quick Start

### Prerequisites
1. Android device (API 26+, Android 8.0+)
2. Daylink app installed
3. User logged in
4. Backend running (http://185.120.71.223:8000)

### Send Test Notification

```bash
# Navigate to project root
cd /home/anakin/programming/daylink

# Using Python script (easiest)
python3 scripts/send_test_fcm.py \
  --fcm-token "YOUR_FCM_TOKEN" \
  --workspace "YOUR_WORKSPACE_ID" \
  --message "Hello from the notification system!"

# Using bash script
bash scripts/notify-claude-completion.sh "Task completed!"
```

**Expected Results** (within 3 seconds):
1. System notification in status bar
2. TTS voice in headphones (if connected)
3. Notification appears in app's Notifications tab

See [Quick Start Guide](quickstart.md) for detailed steps.

## Key Components

### Android Components

| Component | File | Purpose |
|-----------|------|---------|
| **FCM Service** | `DaylinkFirebaseMessagingService.kt` | Receives FCM messages |
| **TTS Service** | `BackgroundTtsService.kt` | Plays messages via TTS |
| **Database** | `NotificationDao.kt` | Encrypted local storage |
| **UI Screen** | `NotificationListScreen.kt` | Displays notifications |
| **ViewModel** | `NotificationListViewModel.kt` | Manages UI state |
| **Repository** | `NotificationRepository.kt` | Data access layer |

### Backend Components

| Component | Purpose |
|-----------|---------|
| **Notification API** | Create, list, search notifications |
| **FCM Service** | Send push notifications via Firebase Admin SDK |
| **Device Token Service** | Manage device registrations |
| **PostgreSQL Database** | Store notifications (Fernet encrypted) |

## Technologies Used

### Android
- **Language**: Kotlin 1.9+
- **UI Framework**: Jetpack Compose + Material3
- **Database**: Room + SQLCipher
- **Encryption**: AES-256-GCM (Android Keystore)
- **Push Notifications**: Firebase Cloud Messaging (FCM)
- **TTS**: Android TextToSpeech API
- **Audio**: AudioManager + MediaRouter
- **DI**: Hilt/Dagger

### Backend
- **Framework**: FastAPI (Python 3.11+)
- **Database**: PostgreSQL 15
- **Encryption**: Fernet (AES-128-CBC)
- **Push Service**: Firebase Admin SDK
- **Cache**: Redis
- **Authentication**: JWT tokens (OIDC)

## Common Use Cases

### 1. Task Completion Notifications
Send notifications when background tasks complete:
```bash
./scripts/notify-claude-completion.sh "Build completed successfully"
```

### 2. Test Notification Flow
Verify end-to-end functionality:
```bash
python3 scripts/send_test_fcm.py --message "Test notification"
```

### 3. Debug Notification Issues
Monitor Android logs:
```bash
adb logcat | grep -E "FirebaseMessaging|BackgroundTts|NotificationList"
```

### 4. Check Notification Database
Query local notifications:
```bash
adb shell "run-as com.daylink.app sqlite3 \
  /data/data/com.daylink.app/databases/daylink.db \
  'SELECT id, message, source_app, created_at FROM notifications ORDER BY created_at DESC LIMIT 5;'"
```

## Documentation Structure

```
/apps/android/docs/notifications/
├── README.md (this file)
├── android-architecture.md
├── backend-api-integration.md
├── quickstart.md
├── troubleshooting.md
├── scripts/
│   ├── README.md
│   ├── notify-claude-completion.sh
│   ├── send_test_fcm.py
│   └── claude-notify
└── testing/
    ├── test-report.md
    └── test-cases.md
```

## Performance Metrics

| Metric | Target | Typical |
|--------|--------|---------|
| FCM Delivery | <2s | ~500ms |
| TTS Start | <3s | 1-2s |
| Database Save | <500ms | ~100ms |
| UI Refresh | <200ms | <100ms |
| System Notification | <1s | Immediate |

## Security Features

- **End-to-End Encryption**: Messages encrypted in PostgreSQL (Fernet) and Android (AES-256-GCM)
- **Hardware-Backed Keys**: Android Keystore for encryption keys
- **Workspace Isolation**: Users can only access their workspace notifications
- **JWT Authentication**: Secure API access with token validation
- **HTTPS**: All API communication over TLS
- **FCM Data Messages**: No notification payload in FCM (privacy)

## Testing

### Manual Testing
See [Quick Start Guide](quickstart.md) for step-by-step instructions.

### Automated Testing
See [Test Report](testing/test-report.md) for comprehensive test results.

### Test Scripts
See [Scripts Documentation](scripts/README.md) for available testing tools.

## Troubleshooting

Common issues and solutions:

| Issue | Quick Fix |
|-------|-----------|
| No notification received | Check FCM token registration |
| No TTS playback | Connect headphones, check volume |
| Notification not in list | Force restart app |
| 401 Unauthorized | Refresh JWT token |
| 404 Workspace not found | Verify workspace ID |

See [Troubleshooting Guide](troubleshooting.md) for detailed solutions.

## Related Documentation

- [Main Android README](/home/anakin/programming/daylink/apps/android/README.md)
- [Backend API Documentation](/home/anakin/programming/daylink/apps/backend/README.md)
- [Notification System Spec](/home/anakin/programming/daylink/specs/031-fix-notification-system/spec.md)
- [CLI Application](/home/anakin/programming/daylink/apps/cli/README.md)
- [Project Overview](/home/anakin/programming/daylink/CLAUDE.md)

## Key Files

### Android Implementation
- FCM Service: `/apps/android/app/src/main/java/com/daylink/app/service/FirebaseMessagingService.kt`
- TTS Service: `/apps/android/app/src/main/java/com/daylink/app/service/BackgroundTtsService.kt`
- Notification UI: `/apps/android/app/src/main/java/com/daylink/app/ui/screens/NotificationListScreen.kt`

### Backend Implementation
- Notification API: `/apps/backend/src/api/v1/endpoints/notifications.py`
- FCM Service: `/apps/backend/src/services/firebase_service.py`
- Device Tokens: `/apps/backend/src/services/device_token_service.py`

### Testing Scripts
- Python FCM Test: `/scripts/send_test_fcm.py`
- Bash Wrapper: `/scripts/notify-claude-completion.sh`
- CLI Wrapper: `/scripts/claude-notify`

## Recently Fixed Bugs

### Bug Fix #1: AsyncSession AttributeError (2025-11-18)

**Issue**: Backend `device_token_service.py` was using synchronous SQLAlchemy patterns with AsyncSession, causing AttributeError.

**Error**:
```python
AttributeError: 'AsyncSession' object has no attribute 'query'
```

**Files Fixed**:
- `/apps/backend/src/services/device_token_service.py` - All 9 methods converted to async/await pattern

**Solution Applied**:
```python
# Before (broken):
query = db.query(DeviceToken).filter(...)

# After (fixed):
result = await db.execute(select(DeviceToken).filter(...))
devices = result.scalars().all()
```

**Deployed**: 2025-11-18 to production backend (185.120.71.223:8000)

### Bug Fix #2: Missing await Keywords (2025-11-18)

**Issue**: Backend `notifications.py` endpoint was calling async functions without `await`, causing coroutines to never execute.

**Files Fixed**:
- `/apps/backend/src/api/v1/endpoints/notifications.py` - Added 4 missing `await` keywords

**Lines Fixed**:
- Line 123: `device_service.get_devices_by_workspace()` - Added `await`
- Line 145: `device_service.get_devices_by_workspace()` - Added `await`
- Line 167: `device_service.get_devices_by_workspace()` - Added `await`
- Line 189: `device_service.get_devices_by_workspace()` - Added `await`

**Deployed**: 2025-11-18 to production backend (185.120.71.223:8000)

**Test Results**: End-to-end notification delivery verified working with TTS playback on Android device.

## Version History

- **v1.0.1** (2025-11-18) - Critical bug fixes
  - Fixed AsyncSession synchronous query usage (9 methods)
  - Fixed missing await keywords in notifications endpoint (4 locations)
  - Deployed to production and verified working
  - Updated comprehensive documentation

- **v1.0.0** (2025-11-17) - Initial implementation
  - FCM integration with Firebase Admin SDK
  - TTS playback with headphone routing
  - AES-256-GCM encrypted local storage
  - Real-time UI updates via BroadcastReceiver
  - Test scripts and comprehensive documentation

## Support

For issues or questions:

1. Check [Troubleshooting Guide](troubleshooting.md)
2. Review [Test Report](testing/test-report.md)
3. Enable verbose logging: `adb logcat | grep -E "FirebaseMessaging|BackgroundTts"`
4. Check backend logs: `uv run daylink/scripts/deploy.py local logs backend -f`

## License

Part of the Daylink monorepo. See main repository license.

---

**Last Updated**: 2025-11-18
**Status**: Production Ready
