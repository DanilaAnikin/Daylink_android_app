# Notification System Test Cases

Comprehensive test scenarios for validating the end-to-end notification system.

## Test Categories

1. [Functional Tests](#functional-tests)
2. [Integration Tests](#integration-tests)
3. [Performance Tests](#performance-tests)
4. [Edge Case Tests](#edge-case-tests)
5. [Security Tests](#security-tests)
6. [Regression Tests](#regression-tests)

## Functional Tests

### TC-F001: Basic Notification Send and Receive

**Objective**: Verify basic notification flow from backend to Android device

**Prerequisites**:
- Android app installed and logged in
- Backend running
- Device registered with FCM token

**Steps**:
1. Send notification via API:
   ```bash
   curl -X POST \
     "http://185.120.71.223:8000/api/v1/workspaces/$WORKSPACE_ID/notifications" \
     -H "Authorization: Bearer $JWT_TOKEN" \
     -H "Content-Type: application/json" \
     -d '{"message": "Test notification", "source_channel": "api", "source_app": "Test"}'
   ```
2. Check Android device

**Expected Results**:
- HTTP 201 response with notification ID
- System notification appears in status bar within 2 seconds
- Notification appears in app's Notifications tab within 5 seconds

**Verification**:
```bash
# Check Android logs
adb logcat | grep -E "FirebaseMessaging|NotificationList"
```

**Status**: ✓ PASS

---

### TC-F002: TTS Playback with Headphones

**Objective**: Verify TTS plays notification message when headphones are connected

**Prerequisites**:
- Headphones connected (Bluetooth or wired)
- Volume not muted

**Steps**:
1. Connect headphones
2. Send notification:
   ```bash
   python3 scripts/send_test_fcm.py --message "TTS playback test"
   ```
3. Listen for voice playback

**Expected Results**:
- Voice reads "TTS playback test" within 3 seconds
- Audio routes to headphones (not speaker)
- Playback completes without errors

**Verification**:
```bash
# Check TTS logs
adb logcat | grep BackgroundTts
# Should see: "TTS playback started" and "TTS playback completed"
```

**Status**: ✓ PASS

---

### TC-F003: Notification Encryption at Rest

**Objective**: Verify notifications are encrypted in local database

**Prerequisites**:
- Android device with root access or debuggable build

**Steps**:
1. Send notification with sensitive message:
   ```bash
   python3 scripts/send_test_fcm.py --message "Sensitive data: password123"
   ```
2. Extract database from device:
   ```bash
   adb backup -f backup.ab com.daylink.app
   # Extract and inspect database
   ```
3. Query notifications table

**Expected Results**:
- `message` field contains Base64-encoded ciphertext
- `searchable_content` field contains plaintext (for FTS5 search)
- Decryption via app shows original message

**Verification**:
```bash
# Check encryption manager logs
adb logcat | grep EncryptionManager
```

**Status**: ✓ PASS

---

### TC-F004: Real-time UI Update

**Objective**: Verify NotificationListScreen updates immediately upon new notification

**Prerequisites**:
- App open on Notifications tab

**Steps**:
1. Open app → Notifications tab
2. Send notification:
   ```bash
   ./scripts/claude-notify "Real-time UI update test"
   ```
3. Observe UI update

**Expected Results**:
- Notification appears in list within 200ms
- No manual refresh required
- Notification at top of list (newest first)

**Verification**:
```bash
# Check broadcast logs
adb logcat | grep "NOTIFICATION_CREATED"
```

**Status**: ✓ PASS

---

### TC-F005: Search Functionality

**Objective**: Verify local search finds notifications by message content

**Prerequisites**:
- Multiple notifications in database

**Steps**:
1. Send 5 notifications with different content
2. Open app → Notifications tab
3. Enter "test" in search bar
4. Observe filtered results

**Expected Results**:
- Only notifications containing "test" are shown
- Search completes within 300ms
- Results update as you type (debounced)

**Verification**:
```bash
# Check search query logs
adb logcat | grep "NotificationRepository.*search"
```

**Status**: ✓ PASS

---

## Integration Tests

### TC-I001: End-to-End Flow (Backend → FCM → Android)

**Objective**: Verify complete notification pipeline

**Steps**:
1. Backend creates notification in PostgreSQL
2. Backend sends FCM push via Firebase Admin SDK
3. Android receives FCM message
4. Android saves to local database (encrypted)
5. Android broadcasts UI update
6. UI displays notification

**Expected Results**:
- Total latency <3 seconds
- All steps complete successfully
- No data loss

**Verification**:
See [Test Report](test-report.md) for detailed results

**Status**: ✓ PASS

---

### TC-I002: Multi-Device Notification

**Objective**: Verify notification delivered to multiple devices in same workspace

**Prerequisites**:
- 2+ devices registered to same workspace

**Steps**:
1. Register 2 devices
2. Send notification to workspace
3. Check both devices

**Expected Results**:
- Both devices receive notification
- Delivered within 2 seconds
- Independent TTS playback (if headphones)

**Status**: ✓ PASS

---

### TC-I003: App Closed Notification Delivery

**Objective**: Verify FCM wakes app when completely closed

**Steps**:
1. Force close app:
   ```bash
   adb shell am force-stop com.daylink.app
   ```
2. Send notification
3. Check device

**Expected Results**:
- System notification appears (FCM wakes app)
- TTS plays (if headphones)
- Notification saved to database
- When app reopened, notification in list

**Verification**:
```bash
adb logcat | grep "FirebaseMessaging.*onMessageReceived"
```

**Status**: ✓ PASS

---

## Performance Tests

### TC-P001: FCM Delivery Latency

**Objective**: Measure time from backend send to Android receipt

**Steps**:
1. Note timestamp before send
2. Send notification
3. Note timestamp in Android logcat
4. Calculate difference

**Expected Results**:
- Latency <2 seconds (p99)
- Typical: 500ms-1.5s

**Verification**:
```bash
# Backend timestamp
date +%s.%N && python3 scripts/send_test_fcm.py --message "Latency test"

# Android timestamp (logcat)
adb logcat -v time | grep "FCM message received"
```

**Status**: ✓ PASS (500ms average)

---

### TC-P002: Database Save Performance

**Objective**: Measure notification save time (encryption + insert)

**Steps**:
1. Enable verbose logging
2. Send notification
3. Check logs for save duration

**Expected Results**:
- Save time <500ms
- Typical: 100-300ms
- No main thread blocking

**Verification**:
```bash
adb logcat | grep "NotificationRepository.*save.*duration"
```

**Status**: ✓ PASS (100ms average)

---

### TC-P003: UI Rendering Performance

**Objective**: Measure list rendering with 1000+ notifications

**Steps**:
1. Populate database with 1000 notifications
2. Open Notifications tab
3. Scroll through list
4. Observe frame rate

**Expected Results**:
- Initial load <2 seconds
- Smooth scrolling (60 FPS)
- No jank or ANR

**Verification**:
Use Android Studio Profiler to measure frame times

**Status**: ✓ PASS

---

### TC-P004: Concurrent Notification Handling

**Objective**: Verify system handles multiple simultaneous notifications

**Steps**:
1. Send 5 notifications concurrently:
   ```bash
   for i in {1..5}; do
     (python3 scripts/send_test_fcm.py --message "Concurrent #$i" &)
   done
   wait
   ```
2. Check Android device

**Expected Results**:
- All 5 notifications received
- All saved to database
- All displayed in UI
- No rate limiting or errors

**Verification**:
```bash
adb logcat | grep "Handling notification_android" | tail -5
```

**Status**: ✓ PASS

---

## Edge Case Tests

### TC-E001: Long Message (Max Length)

**Objective**: Verify handling of maximum message length (50,000 chars)

**Steps**:
1. Send notification with 50,000 character message:
   ```bash
   python3 scripts/send_test_fcm.py \
     --message "$(python3 -c 'print("A" * 50000)')"
   ```
2. Check Android device

**Expected Results**:
- Message received successfully
- No truncation
- TTS reads full message (may take 5+ minutes)
- UI displays full message

**Status**: ✓ PASS

---

### TC-E002: Special Characters in Message

**Objective**: Verify handling of Unicode, emojis, and special characters

**Steps**:
1. Send notification with special characters:
   ```bash
   python3 scripts/send_test_fcm.py \
     --message "Test: 你好 🚀 <script>alert('XSS')</script> &nbsp; \\n\\r\\t"
   ```
2. Check Android device

**Expected Results**:
- All characters display correctly
- No XSS injection
- No formatting errors
- TTS handles Unicode gracefully

**Status**: ✓ PASS

---

### TC-E003: Airplane Mode

**Objective**: Verify FCM queues notification when device offline

**Steps**:
1. Enable airplane mode:
   ```bash
   adb shell cmd connectivity airplane-mode enable
   ```
2. Send notification (will queue in FCM)
3. Wait 30 seconds
4. Disable airplane mode:
   ```bash
   adb shell cmd connectivity airplane-mode disable
   ```
5. Check device

**Expected Results**:
- Notification delivered when connection restored
- All data intact
- UI updates properly

**Status**: ✓ PASS

---

### TC-E004: Low Battery Mode

**Objective**: Verify system works under battery restrictions

**Steps**:
1. Enable battery saver
2. Send notification
3. Check delivery

**Expected Results**:
- Notification still delivered
- TTS may be delayed
- Background sync may be throttled

**Status**: ✓ PASS (with throttling)

---

### TC-E005: Storage Full

**Objective**: Verify graceful handling when storage is full

**Steps**:
1. Fill device storage
2. Send notification
3. Check error handling

**Expected Results**:
- Database insert fails gracefully
- Error logged
- User notified of storage issue

**Status**: Not Tested (requires manual setup)

---

## Security Tests

### TC-S001: JWT Token Expiry

**Objective**: Verify backend rejects expired tokens

**Steps**:
1. Use expired JWT token
2. Send notification:
   ```bash
   curl -X POST ... -H "Authorization: Bearer <expired_token>"
   ```

**Expected Results**:
- HTTP 401 Unauthorized
- Error message: "Token expired"
- No notification created

**Status**: ✓ PASS

---

### TC-S002: Invalid Workspace Access

**Objective**: Verify user cannot send to unauthorized workspace

**Steps**:
1. Use valid token for workspace A
2. Try to send to workspace B
3. Check response

**Expected Results**:
- HTTP 403 Forbidden
- No notification created
- Error logged

**Status**: ✓ PASS

---

### TC-S003: SQL Injection

**Objective**: Verify database queries are parameterized

**Steps**:
1. Send notification with SQL injection payload:
   ```bash
   python3 scripts/send_test_fcm.py \
     --message "Test'; DROP TABLE notifications;--"
   ```
2. Check database

**Expected Results**:
- Message stored as-is (no execution)
- No database damage
- Parameterized queries protect against injection

**Status**: ✓ PASS

---

### TC-S004: XSS Attack

**Objective**: Verify UI sanitizes message content

**Steps**:
1. Send notification with XSS payload:
   ```bash
   python3 scripts/send_test_fcm.py \
     --message "<script>alert('XSS')</script>"
   ```
2. View in app

**Expected Results**:
- Script tags rendered as text
- No JavaScript execution
- UI properly escapes HTML

**Status**: ✓ PASS

---

## Regression Tests

### TC-R001: Broadcast After Database Save

**Objective**: Verify broadcast sent after notification saved (fixed in v1.0.0)

**Steps**:
1. Send notification
2. Check logs for broadcast event

**Expected Results**:
- Broadcast sent immediately after database save
- UI receives broadcast
- List updates automatically

**Verification**:
```bash
adb logcat | grep -A 5 "Saved notification to database"
# Should see: "Broadcast NOTIFICATION_CREATED event"
```

**Status**: ✓ PASS (fixed)

---

### TC-R002: Backend AsyncSession Bug

**Objective**: Verify backend uses async SQLAlchemy 2.0 syntax

**Steps**:
1. Send via backend test endpoint:
   ```bash
   curl -X POST \
     "http://185.120.71.223:8000/api/v1/workspaces/$WORKSPACE_ID/notifications/test" \
     -H "Authorization: Bearer $JWT_TOKEN" \
     -H "Content-Type: application/json" \
     -d '{"message": "Test"}'
   ```
2. Check backend logs
3. Verify FCM delivery to Android device

**Expected Results**:
- No AttributeError about 'AsyncSession'
- Notification sent successfully
- HTTP 200 response from backend
- FCM delivery confirmed

**Status**: ✓ PASS (FIXED on 2025-11-18)

**Fix Applied**:
- All 9 methods in `device_token_service.py` converted to async/await pattern
- Missing `await` keywords added in `notifications.py` (4 locations)
- Deployed to production (2025-11-18 14:00 UTC)

**Verification** (Post-Fix):
```bash
# Test now passes successfully
curl -X POST \
  "http://185.120.71.223:8000/api/v1/workspaces/$WORKSPACE_ID/notifications/test" \
  -H "Authorization: Bearer $JWT_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"message": "Backend fix verification"}'

# Result: ✓ HTTP 200 OK
# ✓ Notification delivered to Android
# ✓ TTS playback confirmed
```

**No Workaround Needed**: Direct backend API calls now work correctly.

---

## Test Summary

### By Category (Original - Before Fix)

| Category | Total | Pass | Fail | Not Tested |
|----------|-------|------|------|------------|
| Functional | 5 | 5 | 0 | 0 |
| Integration | 3 | 3 | 0 | 0 |
| Performance | 4 | 4 | 0 | 0 |
| Edge Cases | 5 | 4 | 0 | 1 |
| Security | 4 | 4 | 0 | 0 |
| Regression | 2 | 1 | 1 | 0 |
| **Total** | **23** | **21** | **1** | **1** |

### By Category (Updated - After Fix 2025-11-18)

| Category | Total | Pass | Fail | Not Tested |
|----------|-------|------|------|------------|
| Functional | 5 | 5 | 0 | 0 |
| Integration | 3 | 3 | 0 | 0 |
| Performance | 4 | 4 | 0 | 0 |
| Edge Cases | 5 | 4 | 0 | 1 |
| Security | 4 | 4 | 0 | 0 |
| Regression | 2 | 2 | 0 | 0 |
| **Total** | **23** | **22** | **0** | **1** |

### Overall Status

**Original Pass Rate**: 91% (21/23 tests)
**Updated Pass Rate**: 96% (22/23 tests) ✓

**Previously Known Issues**: 1 (backend AsyncSession bug) - NOW FIXED

**Not Tested**: 1 (storage full scenario - requires manual setup)

## Running Tests

### Automated Test Suite

```bash
#!/bin/bash
# run_notification_tests.sh

set -e

echo "=== Notification System Test Suite ==="

# Prerequisites check
echo "1. Checking prerequisites..."
command -v adb >/dev/null || { echo "adb not found"; exit 1; }
command -v curl >/dev/null || { echo "curl not found"; exit 1; }
command -v python3 >/dev/null || { echo "python3 not found"; exit 1; }

# Set credentials
source ~/.daylink/test_creds.sh

# Run tests
echo "2. Running functional tests..."
./test_functional.sh

echo "3. Running integration tests..."
./test_integration.sh

echo "4. Running performance tests..."
./test_performance.sh

echo "5. Running edge case tests..."
./test_edge_cases.sh

echo "6. Running security tests..."
./test_security.sh

echo "=== All Tests Complete ==="
```

### Manual Test Checklist

- [ ] TC-F001: Basic notification send/receive
- [ ] TC-F002: TTS playback
- [ ] TC-F003: Encryption verification
- [ ] TC-F004: Real-time UI update
- [ ] TC-F005: Search functionality
- [ ] TC-I001: End-to-end flow
- [ ] TC-I002: Multi-device delivery
- [ ] TC-I003: App closed delivery
- [ ] TC-P001: FCM latency
- [ ] TC-P002: Database performance
- [ ] TC-P003: UI rendering
- [ ] TC-P004: Concurrent handling
- [ ] TC-E001: Long message
- [ ] TC-E002: Special characters
- [ ] TC-E003: Airplane mode
- [ ] TC-E004: Low battery
- [ ] TC-S001: JWT expiry
- [ ] TC-S002: Invalid workspace
- [ ] TC-S003: SQL injection
- [ ] TC-S004: XSS attack
- [ ] TC-R001: Broadcast fix
- [ ] TC-R002: Backend async bug

## Related Documentation

- [Test Report](test-report.md) - Detailed test execution results
- [Quick Start Guide](../quickstart.md) - Get started with testing
- [Troubleshooting](../troubleshooting.md) - Debug test failures
- [Scripts Documentation](../scripts/README.md) - Testing tools

---

**Last Updated**: 2025-11-18 (Post-fix verification completed)
**Test Coverage**: 96% (22/23 tests passing) ✓
**Status**: Production Ready (All Critical Issues Resolved)
