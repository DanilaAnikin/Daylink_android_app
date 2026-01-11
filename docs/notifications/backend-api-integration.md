# Backend API Integration Guide

Complete reference for integrating with the Daylink backend notification API, including authentication, endpoints, and examples.

## Table of Contents

1. [Overview](#overview)
2. [Authentication](#authentication)
3. [API Endpoints](#api-endpoints)
4. [Request/Response Examples](#requestresponse-examples)
5. [Error Handling](#error-handling)
6. [Rate Limiting](#rate-limiting)
7. [FCM Integration](#fcm-integration)
8. [Testing](#testing)

## Overview

The Daylink backend provides RESTful API endpoints for creating, retrieving, and managing notifications. All communication is over HTTPS with JWT token authentication.

### Base URL

```
Production: http://185.120.71.223:8000
Local: http://localhost:8000
```

### API Version

Current API version: `v1`

All notification endpoints are prefixed with `/api/v1/`

## Authentication

### JWT Bearer Token

All API requests require a valid JWT token in the `Authorization` header.

**Header Format**:
```
Authorization: Bearer <jwt_token>
```

**Token Lifetime**:
- **Access Token**: 60 minutes
- **Refresh Token**: 90 days (HttpOnly cookie)

### Obtaining a Token

#### Method 1: CLI Authentication

```bash
cd apps/cli
./bin/cli login
# Follow browser authentication flow

# Extract token
cat ~/.daylink/settings.json | jq -r '.access_token'
```

#### Method 2: Browser DevTools

1. Open http://185.120.71.223:3000
2. Login to your account
3. Open DevTools (F12) → Network tab
4. Find any API request
5. Copy token from `Authorization: Bearer ...` header

#### Method 3: Android Logcat

```bash
# Enable OkHttp logging in debug build
adb logcat | grep "Authorization: Bearer"

# Trigger any API call in app (pull to refresh)
# Copy token from logs
```

### Token Validation

Check if your token is valid:

```bash
curl -H "Authorization: Bearer $JWT_TOKEN" \
  http://185.120.71.223:8000/api/v1/workspaces
```

Expected: HTTP 200 with workspace list
Invalid token: HTTP 401 Unauthorized

### Working JWT Token Example (2025-11-18)

**Note**: This token expires after 60 minutes. Use for reference only.

```bash
# Example from successful test (expires: 2025-11-18 14:50:58 UTC)
JWT_TOKEN="eyJhbGciOiJSUzI1NiIsInR5cCI6IkpXVCJ9.eyJzdWIiOiI2MTQ0YzgzYS1lNGJjLTQ3ZTAtOTU3OC1hMTQ0NWM5NjI0MzciLCJleHAiOjE3MzE5Mzc4NTgsImlhdCI6MTczMTkzNDI1OCwidXNlcl9pZCI6IjYxNDRjODNhLWU0YmMtNDdlMC05NTc4LWExNDQ1Yzk2MjQzNyIsImVtYWlsIjoiYWNjb3VudHNAZGF5bGluay5haSIsImF1ZCI6ImRheWxpbmstYXBpIiwiaXNzIjoiaHR0cDovLzE4NS4xMjAuNzEuMjIzOjgwMDEifQ..."

# Verify token (should return 200 if valid)
curl -s -H "Authorization: Bearer $JWT_TOKEN" \
  http://185.120.71.223:8000/api/v1/workspaces | jq -r '.[0].name'
```

**Current Working Configuration** (as of 2025-11-18):
- Backend: http://185.120.71.223:8000
- Auth Service: http://185.120.71.223:8001
- Workspace ID: `33cf30cb-7fba-4d57-ac4c-a0be69d85d4c`
- Test Account: accounts@daylink.ai

### Token Refresh

Tokens auto-refresh on the client side. If manual refresh is needed:

```bash
curl -X POST http://185.120.71.223:8001/oauth2/token \
  -H "Content-Type: application/x-www-form-urlencoded" \
  -d "grant_type=refresh_token&refresh_token=$REFRESH_TOKEN"
```

## API Endpoints

### Notification Management

#### 1. Create Notification

**Endpoint**: `POST /api/v1/workspaces/{workspace_id}/notifications`

**Description**: Create a new notification in the specified workspace.

**Authentication**: Required (JWT)

**Rate Limit**: 100 requests/minute per workspace

**Request Body**:
```json
{
  "message": "Notification message text",
  "source_channel": "api",
  "source_app": "Backend",
  "priority": "high",
  "notification_type": "alert"
}
```

**Parameters**:

| Field | Type | Required | Description |
|-------|------|----------|-------------|
| `message` | string | Yes | Notification message (1-50,000 chars) |
| `source_channel` | string | Yes | Channel: `api`, `email`, `sms`, `webhook` |
| `source_app` | string | Yes | Source application name |
| `priority` | string | No | Priority: `low`, `medium`, `high`, `urgent` |
| `notification_type` | string | No | Type: `info`, `warning`, `error`, `alert` |

**Response** (201 Created):
```json
{
  "id": "550e8400-e29b-41d4-a716-446655440000",
  "workspace_id": "33cf30cb-7fba-4d57-ac4c-a0be69d85d4c",
  "message": "Notification message text",
  "source_channel": "api",
  "source_app": "Backend",
  "priority": "high",
  "notification_type": "alert",
  "filtering_status": "passed",
  "created_at": "2025-11-18T12:00:00Z",
  "updated_at": "2025-11-18T12:00:00Z"
}
```

**Example**:
```bash
curl -X POST \
  "http://185.120.71.223:8000/api/v1/workspaces/33cf30cb-7fba-4d57-ac4c-a0be69d85d4c/notifications" \
  -H "Authorization: Bearer $JWT_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{
    "message": "Build completed successfully",
    "source_channel": "api",
    "source_app": "CI/CD Pipeline",
    "priority": "high"
  }'
```

#### 2. List Notifications

**Endpoint**: `GET /api/v1/workspaces/{workspace_id}/notifications`

**Description**: Retrieve paginated list of notifications for a workspace.

**Authentication**: Required (JWT)

**Query Parameters**:

| Parameter | Type | Default | Description |
|-----------|------|---------|-------------|
| `page` | integer | 1 | Page number (1-indexed) |
| `page_size` | integer | 50 | Items per page (1-100) |
| `source_app` | string | - | Filter by source app |
| `filtering_status` | string | - | Filter by status: `passed`, `filtered`, `pending` |
| `search` | string | - | Search in message content |

**Response** (200 OK):
```json
{
  "notifications": [
    {
      "id": "550e8400-e29b-41d4-a716-446655440000",
      "workspace_id": "33cf30cb-7fba-4d57-ac4c-a0be69d85d4c",
      "message": "Build completed successfully",
      "source_channel": "api",
      "source_app": "CI/CD Pipeline",
      "priority": "high",
      "filtering_status": "passed",
      "created_at": "2025-11-18T12:00:00Z"
    }
  ],
  "total": 150,
  "page": 1,
  "page_size": 50,
  "total_pages": 3
}
```

**Example**:
```bash
curl -H "Authorization: Bearer $JWT_TOKEN" \
  "http://185.120.71.223:8000/api/v1/workspaces/33cf30cb-7fba-4d57-ac4c-a0be69d85d4c/notifications?page=1&page_size=10"
```

#### 3. Get Notification by ID

**Endpoint**: `GET /api/v1/workspaces/{workspace_id}/notifications/{notification_id}`

**Description**: Retrieve a specific notification by ID.

**Authentication**: Required (JWT)

**Response** (200 OK):
```json
{
  "id": "550e8400-e29b-41d4-a716-446655440000",
  "workspace_id": "33cf30cb-7fba-4d57-ac4c-a0be69d85d4c",
  "message": "Build completed successfully",
  "source_channel": "api",
  "source_app": "CI/CD Pipeline",
  "priority": "high",
  "notification_type": "info",
  "filtering_status": "passed",
  "created_at": "2025-11-18T12:00:00Z",
  "updated_at": "2025-11-18T12:00:00Z"
}
```

**Example**:
```bash
curl -H "Authorization: Bearer $JWT_TOKEN" \
  "http://185.120.71.223:8000/api/v1/workspaces/33cf30cb-7fba-4d57-ac4c-a0be69d85d4c/notifications/550e8400-e29b-41d4-a716-446655440000"
```

#### 4. Search Notifications

**Endpoint**: `GET /api/v1/workspaces/{workspace_id}/notifications/search`

**Description**: Full-text search across notification messages.

**Authentication**: Required (JWT)

**Query Parameters**:

| Parameter | Type | Required | Description |
|-----------|------|----------|-------------|
| `query` | string | Yes | Search query (min 3 chars) |
| `page` | integer | No | Page number (default: 1) |
| `page_size` | integer | No | Items per page (default: 50) |

**Response** (200 OK):
```json
{
  "notifications": [...],
  "total": 25,
  "query": "build",
  "page": 1,
  "page_size": 50
}
```

**Example**:
```bash
curl -H "Authorization: Bearer $JWT_TOKEN" \
  "http://185.120.71.223:8000/api/v1/workspaces/33cf30cb-7fba-4d57-ac4c-a0be69d85d4c/notifications/search?query=build&page=1"
```

#### 5. Send Test Notification

**Endpoint**: `POST /api/v1/workspaces/{workspace_id}/notifications/test`

**Description**: Send a test FCM notification to all devices in workspace.

**Authentication**: Required (JWT)

**Rate Limit**: 10 requests/minute per workspace

**Request Body**:
```json
{
  "message": "Test notification message"
}
```

**Response** (200 OK):
```json
{
  "status": "success",
  "notification_id": "550e8400-e29b-41d4-a716-446655440000",
  "message": "Test notification sent successfully",
  "devices_count": 2,
  "fcm_results": [
    {
      "device_id": "android-device-1",
      "device_type": "android",
      "success": true,
      "fcm_message_id": "projects/daylinkdata/messages/0:1763469873877972"
    },
    {
      "device_id": "ios-device-1",
      "device_type": "ios",
      "success": true
    }
  ]
}
```

**Example**:
```bash
curl -X POST \
  "http://185.120.71.223:8000/api/v1/workspaces/33cf30cb-7fba-4d57-ac4c-a0be69d85d4c/notifications/test" \
  -H "Authorization: Bearer $JWT_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{
    "message": "This is a test notification from the backend"
  }'
```

### Device Management

#### 6. Register Device

**Endpoint**: `POST /api/v1/devices/register`

**Description**: Register a device for FCM push notifications.

**Authentication**: Required (JWT)

**Request Body**:
```json
{
  "device_id": "android-unique-device-id",
  "device_type": "android",
  "device_name": "Samsung Galaxy S21",
  "fcm_token": "fcm-token-from-firebase-sdk",
  "workspace_id": "33cf30cb-7fba-4d57-ac4c-a0be69d85d4c"
}
```

**Parameters**:

| Field | Type | Required | Description |
|-------|------|----------|-------------|
| `device_id` | string | Yes | Unique device identifier |
| `device_type` | string | Yes | Type: `android`, `ios`, `web` |
| `device_name` | string | Yes | Human-readable device name |
| `fcm_token` | string | Yes | Firebase Cloud Messaging token |
| `workspace_id` | string | Yes | Workspace UUID |

**Response** (201 Created):
```json
{
  "device_id": "android-unique-device-id",
  "device_type": "android",
  "device_name": "Samsung Galaxy S21",
  "workspace_id": "33cf30cb-7fba-4d57-ac4c-a0be69d85d4c",
  "is_active": true,
  "created_at": "2025-11-18T12:00:00Z"
}
```

**Example**:
```bash
curl -X POST \
  "http://185.120.71.223:8000/api/v1/devices/register" \
  -H "Authorization: Bearer $JWT_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{
    "device_id": "android-samsung-s21",
    "device_type": "android",
    "device_name": "Samsung Galaxy S21",
    "fcm_token": "fNeixINbSZy8dbkYNx-DS7:APA91bFPo_IjBPQ8bcnpOh1U0Ks5vC3HCZ5...",
    "workspace_id": "33cf30cb-7fba-4d57-ac4c-a0be69d85d4c"
  }'
```

#### 7. List Devices

**Endpoint**: `GET /api/v1/workspaces/{workspace_id}/devices`

**Description**: List all devices registered to a workspace.

**Authentication**: Required (JWT)

**Response** (200 OK):
```json
{
  "devices": [
    {
      "device_id": "android-samsung-s21",
      "device_type": "android",
      "device_name": "Samsung Galaxy S21",
      "is_active": true,
      "last_seen": "2025-11-18T12:00:00Z"
    }
  ],
  "count": 1,
  "firebase_active": true
}
```

**Example**:
```bash
curl -H "Authorization: Bearer $JWT_TOKEN" \
  "http://185.120.71.223:8000/api/v1/workspaces/33cf30cb-7fba-4d57-ac4c-a0be69d85d4c/devices"
```

#### 8. Delete Device

**Endpoint**: `DELETE /api/v1/devices/{device_id}`

**Description**: Unregister a device from FCM notifications.

**Authentication**: Required (JWT)

**Response** (204 No Content)

**Example**:
```bash
curl -X DELETE \
  -H "Authorization: Bearer $JWT_TOKEN" \
  "http://185.120.71.223:8000/api/v1/devices/android-samsung-s21"
```

### System Endpoints

#### 9. Backend Health Check

**Endpoint**: `GET /health`

**Description**: Check backend service health.

**Authentication**: Not required

**Response** (200 OK):
```json
{
  "status": "healthy",
  "version": "3.3.0",
  "services": {
    "api": "running",
    "firebase": "active",
    "database": "connected"
  }
}
```

**Example**:
```bash
curl http://185.120.71.223:8000/health
```

#### 10. Firebase Status

**Endpoint**: `GET /api/v1/firebase/status`

**Description**: Check Firebase integration status.

**Authentication**: Required (JWT)

**Response** (200 OK):
```json
{
  "firebase_initialized": true,
  "fcm_enabled": true,
  "project_id": "daylinkdata",
  "total_devices": 15
}
```

**Example**:
```bash
curl -H "Authorization: Bearer $JWT_TOKEN" \
  http://185.120.71.223:8000/api/v1/firebase/status
```

## Request/Response Examples

### Complete Notification Flow Example

**Verified Working Example (2025-11-18)**:

```bash
#!/bin/bash
# Complete notification flow from authentication to FCM delivery
# Tested and verified on production backend

# 1. Set credentials (use your own JWT token)
JWT_TOKEN="your-jwt-token-here"
WORKSPACE_ID="33cf30cb-7fba-4d57-ac4c-a0be69d85d4c"
BACKEND_URL="http://185.120.71.223:8000"

# 2. Check backend health
echo "Checking backend health..."
curl "$BACKEND_URL/health"

# 3. Check Firebase status
echo -e "\nChecking Firebase status..."
curl -H "Authorization: Bearer $JWT_TOKEN" \
  "$BACKEND_URL/api/v1/firebase/status"

# 4. List registered devices
echo -e "\nListing devices..."
curl -H "Authorization: Bearer $JWT_TOKEN" \
  "$BACKEND_URL/api/v1/workspaces/$WORKSPACE_ID/devices"

# 5. Create notification
echo -e "\nCreating notification..."
curl -X POST \
  "$BACKEND_URL/api/v1/workspaces/$WORKSPACE_ID/notifications" \
  -H "Authorization: Bearer $JWT_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{
    "message": "Complete flow test notification",
    "source_channel": "api",
    "source_app": "Test Script",
    "priority": "high"
  }'

# 6. Send test FCM notification
echo -e "\nSending test FCM notification..."
curl -X POST \
  "$BACKEND_URL/api/v1/workspaces/$WORKSPACE_ID/notifications/test" \
  -H "Authorization: Bearer $JWT_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{
    "message": "Test FCM push notification"
  }'

# 7. List recent notifications
echo -e "\nListing recent notifications..."
curl -H "Authorization: Bearer $JWT_TOKEN" \
  "$BACKEND_URL/api/v1/workspaces/$WORKSPACE_ID/notifications?page=1&page_size=5"
```

## Error Handling

### HTTP Status Codes

| Code | Meaning | Description |
|------|---------|-------------|
| 200 | OK | Request successful |
| 201 | Created | Resource created successfully |
| 204 | No Content | Request successful (no response body) |
| 400 | Bad Request | Invalid request parameters |
| 401 | Unauthorized | Missing or invalid JWT token |
| 403 | Forbidden | Insufficient permissions |
| 404 | Not Found | Resource not found |
| 429 | Too Many Requests | Rate limit exceeded |
| 500 | Internal Server Error | Server error |
| 502 | Bad Gateway | Backend unreachable |
| 503 | Service Unavailable | Service temporarily down |

### Error Response Format

```json
{
  "detail": "Error message description",
  "error_code": "SPECIFIC_ERROR_CODE",
  "timestamp": "2025-11-18T12:00:00Z"
}
```

### Common Errors

#### 1. Invalid Token (401)

**Response**:
```json
{
  "detail": "Invalid token signature: Error decoding token headers."
}
```

**Solution**: Get a new JWT token via CLI or browser.

#### 2. Workspace Not Found (404)

**Response**:
```json
{
  "detail": "Workspace not found"
}
```

**Solution**: Verify workspace ID is correct.

#### 3. Rate Limit Exceeded (429)

**Response**:
```json
{
  "detail": "Rate limit exceeded. Try again in 60 seconds.",
  "retry_after": 60
}
```

**Solution**: Wait for `retry_after` seconds before retrying.

#### 4. Invalid Message Length (400)

**Response**:
```json
{
  "detail": "Message length must be between 1 and 50000 characters"
}
```

**Solution**: Ensure message is within length limits.

## Rate Limiting

### Limits by Endpoint

| Endpoint | Limit | Window |
|----------|-------|--------|
| Create Notification | 100/minute | Per workspace |
| Test Notification | 10/minute | Per workspace |
| List Notifications | 60/minute | Per user |
| Search Notifications | 30/minute | Per user |
| Device Registration | 20/minute | Per user |

### Rate Limit Headers

Responses include rate limit information:

```
X-RateLimit-Limit: 100
X-RateLimit-Remaining: 95
X-RateLimit-Reset: 1700232000
```

### Handling Rate Limits

**Exponential Backoff Example**:
```python
import time
import requests

def send_with_retry(url, headers, data, max_retries=3):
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

## FCM Integration

### Firebase Admin SDK (Backend)

The backend uses Firebase Admin SDK to send push notifications.

**Configuration**:
- Firebase config: `/apps/backend/firebase_admin_config.json`
- Project ID: `daylinkdata`
- FCM sender ID: From Firebase Console

### FCM Message Format

**Data-Only Payload** (no notification payload):

```json
{
  "data": {
    "type": "backend_notification",
    "notification_id": "550e8400-e29b-41d4-a716-446655440000",
    "message": "Notification message text",
    "source_app": "Backend",
    "source_channel": "api",
    "workspace_id": "33cf30cb-7fba-4d57-ac4c-a0be69d85d4c",
    "filtering_status": "passed",
    "priority": "high",
    "created_at": "2025-11-18T12:00:00Z"
  }
}
```

**Why Data-Only?**
- Background delivery when app is killed
- Custom processing in `onMessageReceived()`
- Privacy (no notification content in FCM logs)

### FCM Token Management

**Token Lifecycle**:
1. Android app generates FCM token on first launch
2. App registers token with backend via `/api/v1/devices/register`
3. Backend stores token in `device_tokens` table
4. Backend uses token to send push notifications
5. Token refreshes on app reinstall or FCM rotation

**Token Format**:
- Length: 150+ characters
- Format: Base64-encoded string
- Example: `fNeixINbSZy8dbkYNx-DS7:APA91bFPo_IjBPQ8bcnpOh1U0Ks5vC3HCZ5...`

## Testing

### Manual Testing

**Send Test Notification**:
```bash
curl -X POST \
  "http://185.120.71.223:8000/api/v1/workspaces/33cf30cb-7fba-4d57-ac4c-a0be69d85d4c/notifications/test" \
  -H "Authorization: Bearer $JWT_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"message": "Test notification"}'
```

**Expected Results** (within 3 seconds):
1. HTTP 200 response from backend
2. System notification on Android device
3. TTS playback in headphones
4. Notification appears in app

### Automated Testing

**Using Python Script**:
```bash
python3 scripts/send_test_fcm.py \
  --fcm-token "YOUR_FCM_TOKEN" \
  --workspace "YOUR_WORKSPACE_ID" \
  --message "Automated test notification"
```

**Using Bash Script**:
```bash
bash scripts/notify-claude-completion.sh "Task completed!"
```

### Verification

**Check Backend Logs**:
```bash
# On VM
ssh ubuntu@185.120.71.223
python3 scripts/deploy.py local logs backend -f | grep notification
```

**Check Android Logs**:
```bash
adb logcat | grep -E "FirebaseMessaging|BackgroundTts|NotificationList"
```

**Check Database**:
```bash
# Backend database
docker exec daylink-postgresql psql -U daylink -d daylink -c \
  "SELECT id, workspace_id, message, created_at FROM notifications ORDER BY created_at DESC LIMIT 5;"

# Android database
adb shell "run-as com.daylink.app sqlite3 \
  /data/data/com.daylink.app/databases/daylink.db \
  'SELECT id, message, source_app, created_at FROM notifications ORDER BY created_at DESC LIMIT 5;'"
```

## Recently Fixed Backend Issues (2025-11-18)

### Issue #1: AsyncSession AttributeError (NOW FIXED)

**Symptom** (before fix):
```bash
curl -X POST \
  "http://185.120.71.223:8000/api/v1/workspaces/$WORKSPACE_ID/notifications/test" \
  -H "Authorization: Bearer $JWT_TOKEN" \
  -d '{"message": "Test"}'

# Response:
HTTP 500 Internal Server Error
{"detail":"Unexpected error occurred while retrieving devices"}
```

**Backend Error** (before fix):
```python
AttributeError: 'AsyncSession' object has no attribute 'query'
File: /app/src/services/device_token_service.py, line 251
```

**Root Cause**: Backend was using synchronous SQLAlchemy 1.x syntax with async database sessions.

**Fix Applied**: Converted all 9 methods in `device_token_service.py` to async/await pattern:
```python
# Before (broken):
query = db.query(DeviceToken).filter(...)

# After (fixed):
result = await db.execute(select(DeviceToken).filter(...))
devices = result.scalars().all()
```

**Status**: FIXED and deployed to production (2025-11-18)

**Verification**:
```bash
# Test endpoint now works correctly
curl -X POST \
  "http://185.120.71.223:8000/api/v1/workspaces/$WORKSPACE_ID/notifications/test" \
  -H "Authorization: Bearer $JWT_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"message": "Backend fix verification"}'

# Expected: HTTP 200 with successful FCM delivery
```

### Issue #2: Missing await Keywords (NOW FIXED)

**Symptom** (before fix): Notifications created in database but never sent via FCM (silent failure).

**Root Cause**: Async function calls missing `await` keyword, causing coroutines to never execute.

**Files Fixed**: `/apps/backend/src/api/v1/endpoints/notifications.py` (4 locations)

**Fix Applied**:
```python
# Before (broken):
devices = device_service.get_devices_by_workspace(workspace_id, db)

# After (fixed):
devices = await device_service.get_devices_by_workspace(workspace_id, db)
```

**Status**: FIXED and deployed to production (2025-11-18)

**Verification**: End-to-end notification delivery confirmed with TTS playback on Android device.

### Current Working curl Command (2025-11-18)

```bash
# Set credentials (use your own JWT token)
export JWT_TOKEN="your-jwt-token-here"
export WORKSPACE_ID="33cf30cb-7fba-4d57-ac4c-a0be69d85d4c"

# Send notification (verified working)
curl -X POST \
  "http://185.120.71.223:8000/api/v1/workspaces/$WORKSPACE_ID/notifications" \
  -H "Authorization: Bearer $JWT_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{
    "message": "Notification system fully operational",
    "source_channel": "api",
    "source_app": "Production Test",
    "priority": "high"
  }'

# Expected response (HTTP 201):
{
  "id": "notification-uuid",
  "workspace_id": "33cf30cb-7fba-4d57-ac4c-a0be69d85d4c",
  "message": "Notification system fully operational",
  "created_at": "2025-11-18T...",
  "fcm_sent": true,
  "devices_notified": 1
}
```

## Related Documentation

- [Android Architecture](android-architecture.md)
- [Quick Start Guide](quickstart.md)
- [Test Report](testing/test-report.md)
- [Troubleshooting](troubleshooting.md)
- [Scripts Documentation](scripts/README.md)

---

**Last Updated**: 2025-11-18
**API Version**: v1
**Status**: Production Ready (All Known Issues Fixed)
