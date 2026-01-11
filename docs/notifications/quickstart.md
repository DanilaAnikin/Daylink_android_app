# Notification System Quick Start Guide

Get your notification system up and running in 5 minutes!

**Status**: Verified Working (2025-11-18) - All critical bugs fixed and deployed to production.

## Prerequisites Checklist

Before you begin, make sure you have:

- [ ] Android device (API 26+, Android 8.0+)
- [ ] Daylink Android app installed
- [ ] User account created and logged in
- [ ] Backend running at http://185.120.71.223:8000
- [ ] Terminal access with `curl` and `jq` installed

## Quick Start (5 Minutes)

### Step 1: Get Your Workspace ID (1 minute)

**Option A: From Android Device** (Recommended)

```bash
adb shell "run-as com.daylink.app cat \
  /data/data/com.daylink.app/shared_prefs/notification_listener_prefs.xml" \
  | grep workspace_id
```

**Option B: From CLI**

```bash
cd apps/cli
./bin/cli workspaces list
# Copy the UUID of your workspace
```

**Save it**:
```bash
export WORKSPACE_ID="your-workspace-uuid-here"
```

### Step 2: Get Your JWT Token (2 minutes)

**Option A: From Browser** (Easiest)

1. Open http://185.120.71.223:3000
2. Login with your credentials
3. Press **F12** → **Network** tab
4. Refresh page (Ctrl+R)
5. Click any API request
6. Find `Authorization: Bearer ...` in headers
7. Copy everything **after** `Bearer `

**Option B: From CLI**

```bash
cd apps/cli
./bin/cli login
# Follow browser authentication flow

# Extract token
cat ~/.daylink/settings.json | jq -r '.access_token'
```

**Save it**:
```bash
export JWT_TOKEN="your-jwt-token-here"
```

### Step 3: Send Test Notification (2 minutes)

**Verified Working Commands** (tested 2025-11-18):

**Using Python Script** (Recommended):

```bash
cd /home/anakin/programming/daylink

python3 scripts/send_test_fcm.py \
  --workspace "$WORKSPACE_ID" \
  --message "Hello! This is my first test notification"

# Expected output:
# ✓ Firebase Admin SDK initialized
# ✓ FCM notification sent successfully!
# ✓ Message ID: projects/daylinkdata/messages/0:1763469873877972...
```

**Using Bash Script**:

```bash
bash scripts/notify-claude-completion.sh "Task completed!"

# Expected output:
# ✓ Notification sent successfully!
# ✓ Notification ID: 550e8400-e29b-41d4-a716-446655440000
```

**Using curl** (now working after backend fixes):

```bash
curl -X POST \
  "http://185.120.71.223:8000/api/v1/workspaces/$WORKSPACE_ID/notifications" \
  -H "Authorization: Bearer $JWT_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{
    "message": "Test notification from curl",
    "source_channel": "api",
    "source_app": "Quick Start Guide"
  }'

# Expected HTTP 201 response with notification details
```

### Step 4: Verify on Android

**You should see** (within 3 seconds):

1. **Status Bar**: System notification appears
2. **Headphones**: Voice reads message (if connected)
3. **App**: Open Daylink app → Notifications tab → See message at top

## Expected Results

### Terminal Output

```
✓ Notification sent successfully!

✓ Notification ID: 550e8400-e29b-41d4-a716-446655440000
ℹ Workspace: 33cf30cb-7fba-4d57-ac4c-a0be69d85d4c
ℹ Created: 2025-11-18T13:45:00Z
ℹ Status: passed
```

### Android System Notification

```
Backend
Test notification from curl
Just now
```

### Daylink App (Notifications Tab)

```
Backend               13:45
Test notification from curl
```

## Common Commands

### Send Different Messages

```bash
# Simple message
python3 scripts/send_test_fcm.py --message "Task 1 completed"

# Different source app
curl -X POST \
  "http://185.120.71.223:8000/api/v1/workspaces/$WORKSPACE_ID/notifications" \
  -H "Authorization: Bearer $JWT_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{
    "message": "Build successful",
    "source_channel": "api",
    "source_app": "CI/CD Pipeline",
    "priority": "high"
  }'

# Long message
python3 scripts/send_test_fcm.py \
  --message "This is a longer notification message to test TTS playback with multiple sentences. The system should handle this gracefully and speak the entire message."
```

### Monitor Android Device

```bash
# Watch FCM logs
adb logcat | grep -E "FirebaseMessaging|BackgroundTts|NotificationList"

# Clear logs first for clean output
adb logcat -c

# Then send notification and watch logs
```

### Check Backend Health

```bash
curl http://185.120.71.223:8000/health
```

Expected:
```json
{
  "status": "healthy",
  "version": "3.3.0",
  "services": {
    "api": "running",
    "firebase": "active"
  }
}
```

### List Recent Notifications

```bash
curl -H "Authorization: Bearer $JWT_TOKEN" \
  "http://185.120.71.223:8000/api/v1/workspaces/$WORKSPACE_ID/notifications?page=1&page_size=5"
```

## Troubleshooting (Quick Fixes)

### "HTTP 401 - Authentication failed"

**Problem**: JWT token expired or invalid

**Solution**:
```bash
# Get new token (repeat Step 2)
cd apps/cli && ./bin/cli login
export JWT_TOKEN=$(cat ~/.daylink/settings.json | jq -r '.access_token')
```

### "devices_count": 0

**Problem**: No devices registered to workspace

**Solution**:
```bash
# 1. Open Daylink app on Android
# 2. Wait 30 seconds for FCM token registration
# 3. Check logs: adb logcat | grep "FCM token registered"
# 4. Try sending notification again
```

### No System Notification on Android

**Problem**: Notification permissions not granted

**Solution**:
```bash
# Check notification settings
# Settings → Apps → Daylink → Notifications → Allow all

# Or force grant via adb
adb shell pm grant com.daylink.app android.permission.POST_NOTIFICATIONS
```

### No TTS Playback

**Problem**: Headphones not connected or TTS disabled

**Solution**:
```bash
# 1. Connect Bluetooth or wired headphones
# 2. Check volume is not muted
# 3. Check logs: adb logcat | grep BackgroundTts
# 4. Should see: "Headphones connected: true"
```

### "Backend is not reachable"

**Problem**: Backend down or network issue

**Solution**:
```bash
# Test connectivity
ping 185.120.71.223

# Check backend
curl http://185.120.71.223:8000/health

# If down, start backend on VM:
ssh ubuntu@185.120.71.223
python3 scripts/deploy.py local up backend
```

### "Message too long"

**Problem**: Message exceeds 50,000 character limit

**Solution**:
```bash
# Shorten your message
# Or the script will auto-truncate with warning
```

## Integration Examples

### After Build Success

```bash
make build && python3 scripts/send_test_fcm.py \
  --message "Build completed successfully"
```

### After Test Pass

```bash
pytest tests/ && python3 scripts/send_test_fcm.py \
  --message "All tests passed ✓"
```

### After Deployment

```bash
docker-compose up -d && python3 scripts/send_test_fcm.py \
  --message "Deployed to production"
```

### Git Commit Hook

Add to `.git/hooks/post-commit`:
```bash
#!/bin/bash
COMMIT_MSG=$(git log -1 --pretty=%B)
python3 /path/to/scripts/send_test_fcm.py \
  --message "Committed: $COMMIT_MSG"
```

### Cron Job (Hourly)

```bash
# Add to crontab -e
0 * * * * cd /path/to/daylink && python3 scripts/send_test_fcm.py --message "Hourly health check - all systems operational"
```

## Advanced Usage

### Multiple Concurrent Notifications

```bash
for i in {1..5}; do
  (python3 scripts/send_test_fcm.py \
    --message "Concurrent notification #$i" &)
done
wait
```

### Test App Closed State

```bash
# Force close app
adb shell am force-stop com.daylink.app

# Send notification
python3 scripts/send_test_fcm.py --message "App closed test"

# Should still work! FCM wakes app in background
```

### Test Airplane Mode

```bash
# Enable airplane mode
adb shell cmd connectivity airplane-mode enable

# Send notification (will queue in FCM)
python3 scripts/send_test_fcm.py --message "Queued notification"

# Wait 30 seconds
sleep 30

# Disable airplane mode
adb shell cmd connectivity airplane-mode disable

# Notification should arrive!
```

## Configuration

### Default Settings

The scripts use these defaults:

```bash
BACKEND_URL="http://185.120.71.223:8000"
WORKSPACE_ID="33cf30cb-7fba-4d57-ac4c-a0be69d85d4c"
SOURCE_CHANNEL="api"
SOURCE_APP="Claude Code"
```

### Override via Environment

```bash
export DAYLINK_BACKEND_URL="http://localhost:8000"
export DAYLINK_WORKSPACE_ID="your-workspace-uuid"

python3 scripts/send_test_fcm.py --message "Using custom config"
```

### Override via Flags

```bash
python3 scripts/send_test_fcm.py \
  --backend "http://localhost:8000" \
  --workspace "different-workspace-uuid" \
  --message "Custom settings"
```

## Performance Expectations

| Metric | Expected Time |
|--------|---------------|
| Backend API Response | <200ms |
| FCM Delivery to Device | <2s |
| System Notification Display | <1s |
| TTS Start | 1-3s |
| Database Save | <500ms |
| UI Refresh | <200ms |
| **Total (send to see)** | **~3s** |

## Next Steps

After successful quick start:

1. **Read Full Documentation**
   - [Android Architecture](android-architecture.md)
   - [Backend API Integration](backend-api-integration.md)
   - [Troubleshooting Guide](troubleshooting.md)

2. **Set Up Automation**
   - Create bash aliases
   - Add to CI/CD pipelines
   - Set up git hooks

3. **Explore Scripts**
   - [Scripts Documentation](scripts/README.md)
   - Test different scenarios
   - Customize for your workflow

## Complete Quick Start Script

Save this as `quick_test.sh`:

```bash
#!/bin/bash
set -e

echo "=== Daylink Notification Quick Test ==="

# 1. Get workspace ID
echo -e "\n1. Getting workspace ID..."
WORKSPACE_ID=$(adb shell "run-as com.daylink.app cat \
  /data/data/com.daylink.app/shared_prefs/notification_listener_prefs.xml" \
  | grep -oP 'workspace_id" value="\K[^"]+')
echo "   Workspace: $WORKSPACE_ID"

# 2. Get JWT token (from CLI settings)
echo -e "\n2. Getting JWT token..."
JWT_TOKEN=$(cat ~/.daylink/settings.json | jq -r '.access_token')
echo "   Token: ${JWT_TOKEN:0:20}..."

# 3. Check backend health
echo -e "\n3. Checking backend health..."
curl -s http://185.120.71.223:8000/health | jq -r '.status'

# 4. Clear Android logs
echo -e "\n4. Clearing Android logs..."
adb logcat -c

# 5. Send test notification
echo -e "\n5. Sending test notification..."
curl -X POST \
  "http://185.120.71.223:8000/api/v1/workspaces/$WORKSPACE_ID/notifications" \
  -H "Authorization: Bearer $JWT_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{
    "message": "Quick test notification from script",
    "source_channel": "api",
    "source_app": "Quick Start Script"
  }' | jq -r '.id'

# 6. Monitor logs
echo -e "\n6. Monitoring Android logs (10 seconds)..."
timeout 10 adb logcat | grep -E "FirebaseMessaging|BackgroundTts" || true

echo -e "\n=== Test Complete! ==="
echo "Check your Android device for notification."
```

Make it executable and run:
```bash
chmod +x quick_test.sh
./quick_test.sh
```

## Summary

**You've learned how to:**
- ✓ Get workspace ID and JWT token
- ✓ Send test notifications
- ✓ Verify on Android device
- ✓ Troubleshoot common issues
- ✓ Monitor logs and debug
- ✓ Integrate with your workflow

**Total time**: ~5 minutes for first notification!

## Support

Need help? Check:
- [Troubleshooting Guide](troubleshooting.md) - Common issues
- [Test Report](testing/test-report.md) - Comprehensive testing results
- [Backend API docs](backend-api-integration.md) - API reference

---

**Last Updated**: 2025-11-18
**Difficulty**: Beginner
**Time Required**: 5 minutes
**Status**: All commands verified working after critical bug fixes
