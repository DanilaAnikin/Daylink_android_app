# Notification Testing Scripts Documentation

Complete reference for all notification testing and automation scripts.

**Status**: Production Ready (2025-11-18) - All scripts verified working after backend fixes.

## Available Scripts

| Script | Language | Purpose | Complexity |
|--------|----------|---------|------------|
| [notify-claude-completion.sh](#notify-claude-completionsh) | Bash | Production notification script | Medium |
| [send_test_fcm.py](#send_test_fcmpy) | Python | Direct FCM testing | Simple |
| [claude-notify](#claude-notify) | Bash | Wrapper for easy access | Simple |

## notify-claude-completion.sh

**Production-ready bash script for sending notifications with automatic token management.**

### Features

- Automatic JWT token loading from `~/.daylink/settings.json`
- Automatic token refresh on expiry
- Exponential backoff retry logic
- Message validation (1-50,000 characters)
- Dry-run mode for testing
- Verbose mode for debugging
- Color-coded terminal output
- Comprehensive error handling

### Usage

```bash
./notify-claude-completion.sh "Your message here"
```

### Options

| Option | Description | Default |
|--------|-------------|---------|
| `-h, --help` | Show help message | - |
| `-v, --verbose` | Enable verbose output | Off |
| `-d, --dry-run` | Test without sending | Off |
| `-b, --backend URL` | Backend API URL | http://185.120.71.223:8000 |
| `-w, --workspace ID` | Workspace UUID | 33cf30cb-7fba-4d57-ac4c-a0be69d85d4c |

### Examples

**Basic Usage**:
```bash
./notify-claude-completion.sh "Task completed successfully"
```

**Verbose Mode** (show debug info):
```bash
./notify-claude-completion.sh "Test" --verbose
```

**Dry Run** (test without sending):
```bash
./notify-claude-completion.sh "Test" --dry-run
```

**Custom Backend and Workspace**:
```bash
./notify-claude-completion.sh \
  -b "http://localhost:8000" \
  -w "your-workspace-uuid" \
  "Custom configuration test"
```

**Combined Options**:
```bash
./notify-claude-completion.sh "Deployment complete" --verbose --dry-run
```

### Environment Variables

Override defaults via environment:

```bash
export DAYLINK_BACKEND_URL="http://localhost:8000"
export DAYLINK_WORKSPACE_ID="your-workspace-uuid"
./notify-claude-completion.sh "Using environment config"
```

### Exit Codes

| Code | Meaning | Action |
|------|---------|--------|
| 0 | Success | None |
| 1 | Invalid arguments | Check message format |
| 2 | Authentication error | Re-authenticate with CLI |
| 3 | Network/API error | Check backend connectivity |
| 4 | Rate limit exceeded | Wait and retry |
| 5 | Configuration error | Install dependencies (jq, curl) |

### Prerequisites

```bash
# Install jq for JSON parsing
sudo apt install jq

# Authenticate with CLI (creates ~/.daylink/settings.json)
cd apps/cli && ./bin/cli login
```

### Token Management

The script automatically:
1. Loads JWT token from `~/.daylink/settings.json`
2. Checks if token is expired
3. Refreshes token using refresh token if needed
4. Updates settings file with new token
5. Retries original request with new token

**Manual Token Refresh**:
```bash
cd apps/cli && ./bin/cli login
```

### Error Handling

**Automatic Retry** (exponential backoff):
- Initial delay: 1 second
- Max retries: 3 attempts
- Backoff multiplier: 2x
- Max delay: 8 seconds

**Rate Limiting** (HTTP 429):
- Script waits for `Retry-After` header value
- Then retries automatically
- Max wait: 60 seconds

### Configuration

**Default Settings**:
- Backend URL: http://185.120.71.223:8000
- Workspace ID: 33cf30cb-7fba-4d57-ac4c-a0be69d85d4c
- Source Channel: api
- Source App: Claude Code

**Token File Location**: `~/.daylink/settings.json`

**Format**:
```json
{
  "auth_url": "http://localhost:8001",
  "api_url": "http://localhost:8000",
  "access_token": "eyJhbGci...",
  "refresh_token": "eyJhbGci...",
  "token_expiry": "2025-11-18T14:00:00Z"
}
```

### Integration Examples

**After Build**:
```bash
make build && ./notify-claude-completion.sh "Build completed"
```

**After Tests**:
```bash
pytest tests/ && ./notify-claude-completion.sh "All tests passed"
```

**Git Commit Hook** (.git/hooks/post-commit):
```bash
#!/bin/bash
COMMIT_MSG=$(git log -1 --pretty=%B)
/path/to/notify-claude-completion.sh "Committed: $COMMIT_MSG"
```

**Cron Job**:
```bash
# Add to crontab -e
0 * * * * /path/to/notify-claude-completion.sh "Hourly health check"
```

---

## send_test_fcm.py

**Direct FCM notification script using Firebase Admin SDK (bypasses backend notification API).**

### Features

- Direct Firebase Cloud Messaging integration
- No backend notification database entry
- Supports both CLI args and device lookup
- Comprehensive error handling
- Detailed success/failure output
- Firebase Admin SDK initialization

### Usage

```bash
python3 send_test_fcm.py \
  --fcm-token "YOUR_FCM_TOKEN" \
  --workspace "YOUR_WORKSPACE_ID" \
  --message "Your notification message"
```

### Options

| Option | Required | Description |
|--------|----------|-------------|
| `--fcm-token` | No* | Firebase Cloud Messaging token |
| `--device-id` | No* | Device ID (for token lookup) |
| `--workspace` | Yes | Workspace UUID |
| `--message` | Yes | Notification message |

*Either `--fcm-token` or `--device-id` required

### Examples

**With FCM Token** (Direct):
```bash
python3 send_test_fcm.py \
  --fcm-token "fNeixINbSZy8dbkYNx-DS7:APA91bFPo_Ij..." \
  --workspace "33cf30cb-7fba-4d57-ac4c-a0be69d85d4c" \
  --message "Direct FCM test notification"
```

**With Device ID** (Token Lookup):
```bash
python3 send_test_fcm.py \
  --device-id "android-samsung-s21" \
  --workspace "33cf30cb-7fba-4d57-ac4c-a0be69d85d4c" \
  --message "Notification via device lookup"
```

**Long Message Test**:
```bash
python3 send_test_fcm.py \
  --fcm-token "$FCM_TOKEN" \
  --workspace "$WORKSPACE_ID" \
  --message "$(python3 -c 'print("A" * 500)')"
```

### Prerequisites

**Python Dependencies**:
```bash
pip install firebase-admin google-auth requests
```

**Firebase Configuration**:
Place `firebase_admin_config.json` in project root:

```bash
# Copy from VM
scp ubuntu@185.120.71.223:/path/to/firebase_admin_config.json .
```

**Required Fields in Config**:
```json
{
  "type": "service_account",
  "project_id": "daylinkdata",
  "private_key_id": "...",
  "private_key": "-----BEGIN PRIVATE KEY-----\n...\n-----END PRIVATE KEY-----\n",
  "client_email": "...",
  "client_id": "...",
  "auth_uri": "...",
  "token_uri": "...",
  "auth_provider_x509_cert_url": "...",
  "client_x509_cert_url": "..."
}
```

### FCM Token Extraction

**From Android Logcat**:
```bash
# Enable verbose FCM logging
adb logcat -s FirebaseMessaging:V | grep "token"

# Or filter for token registration
adb logcat | grep "FCM token registered"
```

**From Android Device Storage** (requires root):
```bash
adb shell "run-as com.daylink.app \
  cat /data/data/com.daylink.app/shared_prefs/fcm_prefs.xml" \
  | grep fcm_token
```

### Success Output

**Verified Working Example (2025-11-18)**:
```
✓ Firebase Admin SDK initialized
✓ FCM notification sent successfully!
✓ Message ID: projects/daylinkdata/messages/0:1763469873877972%7485fee0f9fd7ecd

Notification Details:
  - Workspace: 33cf30cb-7fba-4d57-ac4c-a0be69d85d4c
  - Notification ID: dbc1806b-8039-4a04-99c8-a2d55a0f6103
  - Message: Direct FCM test notification
  - FCM Token: fNeixINbSZy8d... (truncated)

# Android verification:
# ✓ FCM message received within 500ms
# ✓ Notification saved to encrypted database
# ✓ TTS playback initiated on headphones
# ✓ System notification displayed in status bar
```

### Error Handling

**Invalid FCM Token**:
```
✗ Error: Invalid registration token
- Check token format (150+ characters)
- Token may have expired (app reinstall)
- Device may be unregistered
```

**Firebase Config Missing**:
```
✗ Error: firebase_admin_config.json not found
- Download from Firebase Console
- Or copy from VM backend
```

**Network Error**:
```
✗ Error: Connection refused
- Check internet connectivity
- Verify Firebase project ID
```

### FCM Message Format

The script sends data-only FCM messages:

```json
{
  "data": {
    "type": "backend_notification",
    "notification_id": "dbc1806b-8039-4a04-99c8-a2d55a0f6103",
    "message": "Direct FCM test notification",
    "source_app": "Backend",
    "workspace_id": "33cf30cb-7fba-4d57-ac4c-a0be69d85d4c"
  }
}
```

### Advantages Over Backend API

- **No Database Entry**: Doesn't create notification in backend database
- **Direct Delivery**: Bypasses backend notification API
- **Backend Independent**: Works even if backend is down
- **Testing FCM**: Isolates FCM delivery issues from backend issues

### Disadvantages

- **No History**: Notification not saved in backend database
- **No Multi-Device**: Sends to single FCM token only
- **Manual Token**: Requires FCM token extraction
- **Requires Firebase Config**: Needs `firebase_admin_config.json`

---

## claude-notify

**Convenience wrapper script for easy access to notify-claude-completion.sh.**

### Features

- Automatically finds main notification script
- Passes all arguments through
- Can be symlinked to system PATH
- Simple one-command execution

### Usage

```bash
./claude-notify "Your message here"
```

### Installation

**System-wide Access** (Recommended):
```bash
# Create symlink in system PATH
sudo ln -s \
  /home/anakin/programming/daylink/apps/android/docs/notifications/scripts/claude-notify \
  /usr/local/bin/claude-notify

# Now use from anywhere
claude-notify "Task completed!"
```

**Bash Alias**:
```bash
# Add to ~/.bashrc
echo 'alias notify="/home/anakin/programming/daylink/apps/android/docs/notifications/scripts/claude-notify"' >> ~/.bashrc
source ~/.bashrc

# Use alias
notify "Notification via alias"
```

### Examples

```bash
# Basic usage
./claude-notify "Build completed"

# With options
./claude-notify "Test" --verbose --dry-run

# Custom backend
./claude-notify -b "http://localhost:8000" "Local test"
```

### How It Works

```bash
#!/bin/bash
# Find notify-claude-completion.sh in same directory
SCRIPT_DIR=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
"$SCRIPT_DIR/notify-claude-completion.sh" "$@"
```

---

## Comparison Table

| Feature | notify-claude-completion.sh | send_test_fcm.py | claude-notify |
|---------|----------------------------|------------------|---------------|
| **Backend API** | ✓ Yes | ✗ No | ✓ Yes (via wrapper) |
| **Database Entry** | ✓ Yes | ✗ No | ✓ Yes (via wrapper) |
| **Token Management** | ✓ Auto | ✗ Manual | ✓ Auto (via wrapper) |
| **Retry Logic** | ✓ Yes | ✗ No | ✓ Yes (via wrapper) |
| **Multi-Device** | ✓ Yes | ✗ No | ✓ Yes (via wrapper) |
| **Firebase Required** | ✗ No | ✓ Yes | ✗ No |
| **Dependencies** | jq, curl | firebase-admin | None |
| **Best For** | Production | FCM testing | Quick use |

## Common Workflows

### Daily Development

```bash
# Send completion notification
./claude-notify "Feature implementation complete"
```

### Testing FCM Delivery

```bash
# Direct FCM test (bypasses backend)
python3 send_test_fcm.py \
  --fcm-token "$FCM_TOKEN" \
  --workspace "$WORKSPACE_ID" \
  --message "Testing FCM delivery"
```

### Debugging Backend Issues

```bash
# Enable verbose mode
./notify-claude-completion.sh "Debug test" --verbose

# Check backend response
# View token refresh
# See full HTTP request/response
```

### CI/CD Integration

```bash
# In .gitlab-ci.yml or .github/workflows/
after_script:
  - ./notify-claude-completion.sh "Build $CI_COMMIT_SHA completed"
```

### Monitoring Android Logs

```bash
# Clear logs
adb logcat -c

# Send notification
./claude-notify "Test with log monitoring"

# Watch logs
adb logcat | grep -E "FirebaseMessaging|BackgroundTts|NotificationList"
```

## Troubleshooting

### Script Not Executable

```bash
chmod +x notify-claude-completion.sh send_test_fcm.py claude-notify
```

### jq: command not found

```bash
sudo apt install jq
```

### Python ModuleNotFoundError

```bash
pip install firebase-admin google-auth requests
```

### Settings file not found

```bash
# Authenticate with CLI
cd apps/cli && ./bin/cli login
```

### Firebase config not found

```bash
# Copy from VM
scp ubuntu@185.120.71.223:/path/to/firebase_admin_config.json .
```

## Best Practices

1. **Use notify-claude-completion.sh for production**: Full features, automatic retry
2. **Use send_test_fcm.py for FCM debugging**: Isolate FCM issues
3. **Use claude-notify for quick tests**: Convenient wrapper
4. **Always test with --dry-run first**: Verify before sending
5. **Enable --verbose for debugging**: See full request/response
6. **Check logs on Android**: Verify delivery and TTS playback

## File Locations

```
/apps/android/docs/notifications/scripts/
├── README.md (this file)
├── notify-claude-completion.sh (20KB, production script)
├── send_test_fcm.py (8KB, FCM test script)
└── claude-notify (857B, wrapper)
```

## Related Documentation

- [Quick Start Guide](../quickstart.md) - Get started in 5 minutes
- [Backend API Integration](../backend-api-integration.md) - API reference
- [Troubleshooting Guide](../troubleshooting.md) - Common issues
- [Test Report](../testing/test-report.md) - Comprehensive tests

---

**Last Updated**: 2025-11-18 (Post-fix verification)
**Maintained By**: Daylink Notification Team
**Status**: Production Ready - All Scripts Verified Working

---

## Recent Updates (2025-11-18)

**Backend Fixes Deployed**: Critical backend bugs fixed, all scripts now work correctly with production backend.

**Verified Working**:
- ✓ `notify-claude-completion.sh` - Full backend API integration working
- ✓ `send_test_fcm.py` - Direct FCM delivery verified
- ✓ `claude-notify` - Wrapper functioning correctly

**Test Results**: End-to-end notification delivery verified with TTS playback on Android device.
