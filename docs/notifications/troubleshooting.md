# Notification System Troubleshooting Guide

Complete troubleshooting reference for common notification system issues.

## Table of Contents

1. [Quick Diagnosis](#quick-diagnosis)
2. [Common Issues](#common-issues)
3. [Android Issues](#android-issues)
4. [Backend Issues](#backend-issues)
5. [FCM Issues](#fcm-issues)
6. [Network Issues](#network-issues)
7. [Performance Issues](#performance-issues)
8. [Debug Commands](#debug-commands)

## Recently Fixed Issues (2025-11-18)

**Critical backend bugs have been fixed and deployed to production. If you experienced issues before 2025-11-18, try again now.**

### Fixed #1: AsyncSession AttributeError (RESOLVED)

**Status**: FIXED and deployed to production

**Previous Error**:
```python
AttributeError: 'AsyncSession' object has no attribute 'query'
HTTP 500 - "Unexpected error occurred while retrieving devices"
```

**What Was Wrong**: Backend was using synchronous SQLAlchemy patterns (`db.query()`) with async database sessions.

**Fix Applied**: Converted all 9 methods in `device_token_service.py` to async/await pattern with SQLAlchemy 2.0 syntax.

**Verification**: Backend test endpoint now works correctly. You can verify with:
```bash
curl -X POST \
  "http://185.120.71.223:8000/api/v1/workspaces/$WORKSPACE_ID/notifications/test" \
  -H "Authorization: Bearer $JWT_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"message": "Testing fixed backend"}'
# Should return HTTP 200 with successful FCM delivery
```

### Fixed #2: Missing await Keywords (RESOLVED)

**Status**: FIXED and deployed to production

**Previous Behavior**: Notifications created in database but never sent to devices (silent failure).

**What Was Wrong**: Four locations in `notifications.py` were calling async functions without `await`, causing device retrieval to fail silently.

**Fix Applied**: Added `await` keyword to all async function calls in notification endpoints.

**Verification**: End-to-end notification delivery now working with TTS playback confirmed.

### When to Retry

If you experienced these errors before 2025-11-18 14:00 UTC:
1. Update your backend (it's already updated on production VM 185.120.71.223:8000)
2. Retry your failed notification sends
3. All functionality should now work as expected

## Quick Diagnosis

### Notification Not Received?

Run this diagnostic checklist:

```bash
# 1. Check backend health
curl http://185.120.71.223:8000/health

# 2. Check Firebase status
curl -H "Authorization: Bearer $JWT_TOKEN" \
  http://185.120.71.223:8000/api/v1/firebase/status

# 3. Check device registration
curl -H "Authorization: Bearer $JWT_TOKEN" \
  "http://185.120.71.223:8000/api/v1/workspaces/$WORKSPACE_ID/devices"

# 4. Check Android logs
adb logcat | grep -E "FirebaseMessaging|NotificationList|ERROR"
```

### Diagnostic Decision Tree

```
Notification not received?
├─ Backend returns 200 OK?
│  ├─ YES → Check FCM delivery
│  └─ NO → See Backend Issues
├─ FCM message sent?
│  ├─ YES → Check Android receipt
│  └─ NO → See FCM Issues
└─ Android received?
   ├─ YES → Check UI update
   └─ NO → Check device registration
```

## Common Issues

### Issue 1: HTTP 401 - Authentication Failed

**Symptoms**:
```
HTTP 401 Unauthorized
{"detail":"Invalid token signature: Error decoding token headers."}
```

**Causes**:
1. JWT token expired (60-minute lifetime)
2. JWT token invalid or malformed
3. Token not sent in header
4. Wrong token format

**Solutions**:

**Solution A: Get New Token (CLI)**
```bash
cd apps/cli
./bin/cli login
# Follow browser authentication

# Verify token
cat ~/.daylink/settings.json | jq -r '.access_token' | head -c 50
```

**Solution B: Get New Token (Browser)**
1. Open http://185.120.71.223:3000
2. Login to account
3. F12 → Network tab
4. Find API request
5. Copy Bearer token from headers

**Solution C: Check Token Format**
```bash
# Token should start with 'eyJ'
echo $JWT_TOKEN | head -c 10
# Expected: eyJhbGciOi...

# Token should be 500+ characters
echo $JWT_TOKEN | wc -c
# Expected: >500
```

**Verification**:
```bash
# Test token validity
curl -H "Authorization: Bearer $JWT_TOKEN" \
  http://185.120.71.223:8000/api/v1/workspaces
# Should return workspace list (HTTP 200)
```

---

### Issue 2: HTTP 404 - Workspace Not Found

**Symptoms**:
```
HTTP 404 Not Found
{"detail":"Workspace not found"}
```

**Causes**:
1. Wrong workspace UUID
2. User not member of workspace
3. Workspace deleted

**Solutions**:

**Solution A: List Your Workspaces**
```bash
curl -H "Authorization: Bearer $JWT_TOKEN" \
  http://185.120.71.223:8000/api/v1/workspaces | jq -r '.[] | .id + " - " + .name'
```

**Solution B: Extract from Android**
```bash
adb shell "run-as com.daylink.app cat \
  /data/data/com.daylink.app/shared_prefs/notification_listener_prefs.xml" \
  | grep workspace_id
```

**Solution C: Use Correct UUID**
```bash
# Workspace ID format: UUID v4 (36 characters with hyphens)
# Example: 33cf30cb-7fba-4d57-ac4c-a0be69d85d4c

export WORKSPACE_ID="your-correct-workspace-uuid"
```

---

### Issue 3: "devices_count": 0 (No Devices Registered)

**Symptoms**:
```json
{
  "devices": {},
  "count": 0,
  "firebase_active": true
}
```

**Causes**:
1. Device not registered yet (app just installed)
2. FCM token registration failed
3. Wrong workspace selected

**Solutions**:

**Solution A: Register Device**
```bash
# 1. Open Daylink app on Android
# 2. Login to account
# 3. Wait 30 seconds for auto-registration
# 4. Check logs for confirmation

adb logcat | grep "FCM token registered"
# Should see: "FCM token registered successfully"
```

**Solution B: Manual Registration**
```bash
# Get FCM token from Android
FCM_TOKEN=$(adb logcat -d | grep "FCM token:" | tail -1 | awk '{print $NF}')

# Register device
curl -X POST \
  "http://185.120.71.223:8000/api/v1/devices/register" \
  -H "Authorization: Bearer $JWT_TOKEN" \
  -H "Content-Type: application/json" \
  -d "{
    \"device_id\": \"android-$(date +%s)\",
    \"device_type\": \"android\",
    \"device_name\": \"Manual Registration\",
    \"fcm_token\": \"$FCM_TOKEN\",
    \"workspace_id\": \"$WORKSPACE_ID\"
  }"
```

**Solution C: Check Registration**
```bash
curl -H "Authorization: Bearer $JWT_TOKEN" \
  "http://185.120.71.223:8000/api/v1/workspaces/$WORKSPACE_ID/devices" | jq
```

---

### Issue 4: HTTP 429 - Rate Limit Exceeded

**Symptoms**:
```
HTTP 429 Too Many Requests
{"detail":"Rate limit exceeded. Try again in 60 seconds.","retry_after":60}
```

**Causes**:
1. Too many requests in short time
2. Script in infinite loop
3. Shared workspace (multiple users)

**Rate Limits**:
- Create Notification: 100/minute per workspace
- Test Notification: 10/minute per workspace
- List Notifications: 60/minute per user
- Search: 30/minute per user

**Solutions**:

**Solution A: Wait and Retry**
```bash
# Backend tells you how long to wait
echo "Waiting 60 seconds..."
sleep 60

# Then retry
python3 scripts/send_test_fcm.py --message "After rate limit"
```

**Solution B: Use Exponential Backoff**
```python
import time
import requests

def send_with_backoff(url, headers, data, max_retries=3):
    delay = 1
    for attempt in range(max_retries):
        response = requests.post(url, headers=headers, json=data)

        if response.status_code == 429:
            retry_after = int(response.headers.get('Retry-After', delay))
            print(f"Rate limited. Waiting {retry_after}s...")
            time.sleep(retry_after)
            delay *= 2  # Exponential backoff
        else:
            return response

    raise Exception("Max retries exceeded")
```

**Solution C: Reduce Request Rate**
```bash
# Add delay between requests
for i in {1..10}; do
  python3 scripts/send_test_fcm.py --message "Message $i"
  sleep 1  # 1 second delay
done
```

---

## Android Issues

### Issue A1: No System Notification in Status Bar

**Symptoms**:
- FCM message received (logs show success)
- But no notification in status bar

**Causes**:
1. Notification permission not granted (Android 13+)
2. DND (Do Not Disturb) enabled
3. App notifications disabled
4. Notification channel disabled

**Solutions**:

**Solution A: Check Permissions**
```bash
# Check notification permission
adb shell dumpsys package com.daylink.app | grep NOTIFICATION

# Grant permission (if denied)
adb shell pm grant com.daylink.app android.permission.POST_NOTIFICATIONS
```

**Solution B: Check DND Mode**
```bash
# Check DND status
adb shell settings get global zen_mode
# 0 = Off, 1 = Priority only, 2 = Total silence, 3 = Alarms only

# Disable DND
adb shell settings put global zen_mode 0
```

**Solution C: Check App Notification Settings**
```
1. Settings → Apps → Daylink
2. Notifications → Allow all
3. Check all notification categories enabled
```

**Solution D: Check Notification Channel**
```bash
# List notification channels
adb shell cmd notification list --channels com.daylink.app

# Should see channel enabled
```

---

### Issue A2: No TTS Playback

**Symptoms**:
- Notification received
- System notification appears
- But no voice playback

**Causes**:
1. Headphones not connected
2. TTS engine not installed
3. Volume muted
4. Audio routing to wrong output

**Solutions**:

**Solution A: Check Headphones**
```bash
# Check audio devices
adb shell dumpsys audio | grep "mConnectedDevices"

# Should show Bluetooth or wired headset
```

**Solution B: Check TTS Engine**
```bash
# Check TTS status
adb shell "dumpsys media_session | grep TTS"

# Install Google TTS (if missing)
# Play Store → Google Text-to-Speech
```

**Solution C: Check Volume**
```bash
# Check media volume
adb shell "dumpsys audio | grep STREAM_MUSIC"

# Set volume to 50%
adb shell "media volume --stream 3 --set 15"
```

**Solution D: Check TTS Logs**
```bash
adb logcat | grep BackgroundTts

# Should see:
# "TTS initialized successfully"
# "Starting TTS playback"
# "TTS playback completed"
```

---

### Issue A3: Notification Not in App List

**Symptoms**:
- System notification appeared
- TTS played
- But notification missing from app's Notifications tab

**Causes**:
1. Workspace mismatch
2. Broadcast receiver not registered
3. Database save failed
4. UI state not refreshed

**Solutions**:

**Solution A: Check Workspace Match**
```bash
# Check notification workspace
adb logcat | grep "workspace_id"

# Check app's current workspace
adb shell "run-as com.daylink.app cat \
  /data/data/com.daylink.app/shared_prefs/notification_listener_prefs.xml"
```

**Solution B: Check Broadcast**
```bash
adb logcat | grep "NOTIFICATION_CREATED"

# Should see two lines:
# 1. "Broadcast NOTIFICATION_CREATED event: notificationId=..."
# 2. "Received NOTIFICATION_CREATED broadcast"
```

**Solution C: Check Database**
```bash
adb shell "run-as com.daylink.app sqlite3 \
  /data/data/com.daylink.app/databases/daylink.db \
  'SELECT id, message, created_at FROM notifications ORDER BY created_at DESC LIMIT 5;'"
```

**Solution D: Force Refresh**
```bash
# Force stop app
adb shell am force-stop com.daylink.app

# Restart app
adb shell am start -n com.daylink.app/.MainActivity

# Open Notifications tab
```

---

### Issue A4: Decryption Error

**Symptoms**:
```
Error decrypting notification: javax.crypto.AEADBadTagException
```

**Causes**:
1. Encryption key deleted (app reinstall)
2. Database corruption
3. Encrypted data tampered with
4. Key mismatch between workspaces

**Solutions**:

**Solution A: Clear App Data**
```bash
# WARNING: This deletes all local data
adb shell pm clear com.daylink.app

# Then re-login to app
```

**Solution B: Check Keystore**
```bash
adb logcat | grep EncryptionManager

# Should see:
# "Encryption key loaded successfully"
# NOT: "Failed to load encryption key"
```

**Solution C: Verify Encryption Format**
```bash
# Check database encryption
adb shell "run-as com.daylink.app sqlite3 \
  /data/data/com.daylink.app/databases/daylink.db \
  'SELECT message FROM notifications LIMIT 1;'"

# Should be Base64-encoded ciphertext
```

---

## Backend Issues

### Issue B1: Backend Unreachable

**Symptoms**:
```
curl: (7) Failed to connect to 185.120.71.223 port 8000: Connection refused
```

**Causes**:
1. Backend service down
2. Network connectivity issue
3. Firewall blocking port 8000
4. VM shut down

**Solutions**:

**Solution A: Check Backend Status**
```bash
# SSH into VM
ssh ubuntu@185.120.71.223

# Check backend container
python3 scripts/deploy.py local status

# If down, start it
python3 scripts/deploy.py local up backend
```

**Solution B: Check Logs**
```bash
# SSH into VM
ssh ubuntu@185.120.71.223

# View logs
python3 scripts/deploy.py local logs backend -f

# Look for errors
```

**Solution C: Check Port Binding**
```bash
# On VM
netstat -tulpn | grep 8000

# Should show:
# tcp  0  0  0.0.0.0:8000  0.0.0.0:*  LISTEN
```

**Solution D: Test Network**
```bash
# Ping VM
ping 185.120.71.223

# Test port
telnet 185.120.71.223 8000
```

---

### Issue B2: Backend AsyncSession Bug (FIXED - 2025-11-18)

**Status**: RESOLVED - Fix deployed to production

**Previous Symptoms** (before fix):
```
HTTP 500 Internal Server Error
AttributeError: 'AsyncSession' object has no attribute 'query'
```

**Fix Applied**: All methods in `device_token_service.py` converted to async/await pattern with SQLAlchemy 2.0 syntax.

**Verification**: The backend test endpoint now works correctly:
```bash
curl -X POST \
  "http://185.120.71.223:8000/api/v1/workspaces/$WORKSPACE_ID/notifications/test" \
  -H "Authorization: Bearer $JWT_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"message": "Testing fixed endpoint"}'
# Expected: HTTP 200 with FCM delivery confirmation
```

**No Workaround Needed**: Direct backend API calls now work as expected.

---

## FCM Issues

### Issue F1: Invalid FCM Token

**Symptoms**:
```
FCM error: Invalid registration token
```

**Causes**:
1. FCM token truncated in database
2. Token expired (app reinstall)
3. Token format incorrect

**Solutions**:

**Solution A: Check Token Format**
```bash
# FCM token should be 150+ characters
# Example: fNeixINbSZy8dbkYNx-DS7:APA91bFPo_IjBPQ8...

# Check backend database
ssh ubuntu@185.120.71.223
docker exec daylink-postgresql psql -U daylink -d daylink -c \
  "SELECT device_id, fcm_token, LENGTH(fcm_token) FROM device_tokens WHERE workspace_id='$WORKSPACE_ID';"
```

**Solution B: Re-register Device**
```bash
# 1. Force stop app
adb shell am force-stop com.daylink.app

# 2. Clear app data
adb shell pm clear com.daylink.app

# 3. Restart app and login
# 4. Wait 30 seconds for auto-registration
```

**Solution C: Manual FCM Test**
```bash
# Get full FCM token from logcat
adb logcat -c
adb logcat | grep "FCM token"

# Test directly with Firebase Console
# https://console.firebase.google.com → Cloud Messaging → Send test message
```

---

### Issue F2: Firebase Config Missing

**Symptoms**:
```
FileNotFoundError: firebase_admin_config.json not found
```

**Cause**:
Firebase Admin SDK config file not in project root

**Solution**:
```bash
# Copy from VM
scp ubuntu@185.120.71.223:/path/to/firebase_admin_config.json .

# Or download from Firebase Console
# https://console.firebase.google.com → Project Settings → Service Accounts
# → Generate New Private Key
```

---

## Network Issues

### Issue N1: Slow FCM Delivery (>5 seconds)

**Causes**:
1. Poor network connection
2. FCM server delay
3. Device in doze mode

**Solutions**:

**Solution A: Check Network**
```bash
# Test latency to VM
ping -c 10 185.120.71.223

# Test latency to FCM servers
ping -c 10 fcm.googleapis.com
```

**Solution B: Disable Battery Optimization**
```
Settings → Apps → Daylink → Battery → Unrestricted
```

**Solution C: Keep Device Awake**
```bash
# Prevent doze mode
adb shell dumpsys deviceidle whitelist +com.daylink.app
```

---

## Performance Issues

### Issue P1: High Battery Drain

**Symptoms**:
App using >5% battery per hour

**Causes**:
1. Wake lock leak
2. Frequent TTS playback
3. Excessive background sync

**Solutions**:

**Solution A: Check Wake Locks**
```bash
adb shell dumpsys power | grep "Wake Locks"

# Should not see persistent wake locks from app
```

**Solution B: Reduce Notifications**
```bash
# Limit notification frequency
# Adjust backend rate limits
```

**Solution C: Disable TTS** (if not needed)
```bash
# Modify TTS behavior in app settings
```

---

## Debug Commands

### Android Debugging

```bash
# Full notification logs
adb logcat | grep -E "FirebaseMessaging|BackgroundTts|NotificationList|EncryptionManager"

# FCM token logs
adb logcat | grep "FCM token"

# TTS logs
adb logcat | grep "BackgroundTts"

# Broadcast logs
adb logcat | grep "NOTIFICATION_CREATED"

# Database logs
adb logcat | grep "NotificationRepository"

# Encryption logs
adb logcat | grep "EncryptionManager"

# Error logs only
adb logcat *:E

# Clear logs (for clean test)
adb logcat -c
```

### Backend Debugging

```bash
# SSH into VM
ssh ubuntu@185.120.71.223

# Backend logs
python3 scripts/deploy.py local logs backend -f

# Filter for notifications
python3 scripts/deploy.py local logs backend | grep notification

# Filter for FCM
python3 scripts/deploy.py local logs backend | grep FCM

# Database logs
python3 scripts/deploy.py local logs postgresql -f
```

### Database Inspection

**Backend Database**:
```bash
# On VM
docker exec daylink-postgresql psql -U daylink -d daylink

# List notifications
SELECT id, workspace_id, message, created_at FROM notifications ORDER BY created_at DESC LIMIT 10;

# List devices
SELECT device_id, device_type, fcm_token, is_active FROM device_tokens WHERE workspace_id='$WORKSPACE_ID';
```

**Android Database**:
```bash
# Extract database
adb exec-out run-as com.daylink.app cat \
  /data/data/com.daylink.app/databases/daylink.db > daylink.db

# Inspect with sqlite3
sqlite3 daylink.db "SELECT * FROM notifications ORDER BY created_at DESC LIMIT 5;"
```

### Network Debugging

```bash
# Test backend connectivity
curl -v http://185.120.71.223:8000/health

# Test with authentication
curl -v -H "Authorization: Bearer $JWT_TOKEN" \
  http://185.120.71.223:8000/api/v1/workspaces

# Monitor network traffic
adb shell tcpdump -i any -w /sdcard/capture.pcap
# Then pull and analyze with Wireshark
```

## Support Resources

- [Quick Start Guide](quickstart.md) - Basic setup
- [Test Report](testing/test-report.md) - Comprehensive test results
- [Backend API Documentation](backend-api-integration.md) - API reference
- [Android Architecture](android-architecture.md) - Technical details

## Reporting Bugs

When reporting issues, include:

1. **Environment**:
   - Android version
   - App version
   - Backend version
   - Device model

2. **Logs**:
   ```bash
   # Android logs
   adb logcat -d > android_logs.txt

   # Backend logs
   python3 scripts/deploy.py local logs backend > backend_logs.txt
   ```

3. **Steps to Reproduce**

4. **Expected vs Actual Behavior**

5. **Screenshots/Screen Recordings** (if applicable)

---

**Last Updated**: 2025-11-18
**Status**: Production (All Critical Issues Resolved)
**Support**: See related documentation above

---

## Summary of Recent Fixes (2025-11-18)

Two critical backend bugs have been fixed and deployed:

1. **AsyncSession AttributeError** - All device_token_service methods now use async/await
2. **Missing await Keywords** - All notification endpoints properly await async calls

**Result**: Full end-to-end notification delivery verified working with TTS playback on Android.
