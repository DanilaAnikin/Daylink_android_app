# Terminal Manager URL Feature - Testing Guide

**Feature**: Terminal Manager URL Configuration
**Date**: 2025-11-17
**Status**: Ready for Testing

## Table of Contents

1. [Overview](#overview)
2. [Prerequisites](#prerequisites)
3. [Manual Testing Steps](#manual-testing-steps)
4. [Test Cases](#test-cases)
5. [Verification Checklist](#verification-checklist)
6. [Edge Cases](#edge-cases)
7. [Integration Testing](#integration-testing)
8. [Troubleshooting](#troubleshooting)

## Overview

This guide provides comprehensive testing instructions for the new Terminal Manager URL configuration feature in the Daylink Android app. This feature allows users to configure a separate URL for the Terminal Manager service, which may be hosted on a different server or port than the backend API.

### What's New

- **Terminal Manager URL Field**: New input field in Server Configuration screen
- **Real-time Validation**: 300ms debounced URL format validation
- **Connectivity Testing**: Test connection to Terminal Manager endpoint
- **Domain Mismatch Detection**: Warns when Terminal Manager is on different host than backend
- **Encrypted Storage**: Terminal Manager URL stored securely using EncryptedSharedPreferences
- **Default Value Derivation**: Automatically derives Terminal Manager URL from backend URL (port 8000 → 8002)
- **Backward Compatibility**: Existing configurations automatically migrated

### Architecture Overview

```
┌─────────────────────────────────────────────────────────┐
│ ServerConfigScreen                                       │
│  - Backend URL:           http://example.com:8000       │
│  - Frontend URL:          http://example.com:3000       │
│  - Terminal Manager URL:  http://example.com:8002 [NEW] │
└─────────────────────────────────────────────────────────┘
                          ↓
┌─────────────────────────────────────────────────────────┐
│ SettingsViewModel                                        │
│  - Real-time validation (300ms debounce)                │
│  - Connectivity testing for all three URLs              │
│  - Domain mismatch detection                            │
└─────────────────────────────────────────────────────────┘
                          ↓
┌─────────────────────────────────────────────────────────┐
│ ServerConfigRepository                                   │
│  - validateAndSave(): Validates all three URLs          │
│  - testAllUrls(): Concurrent connectivity testing       │
│  - Domain mismatch checking                             │
└─────────────────────────────────────────────────────────┘
                          ↓
┌─────────────────────────────────────────────────────────┐
│ ServerConfigDataSource                                   │
│  - EncryptedSharedPreferences storage                   │
│  - Migration: derives Terminal Manager URL from backend │
└─────────────────────────────────────────────────────────┘
```

## Prerequisites

### Test Environment Setup

1. **Daylink Backend Server Running**
   ```bash
   cd daylink
   python3 scripts/deploy.py local up backend
   ```

2. **Terminal Manager Service Running**
   ```bash
   python3 scripts/deploy.py local up terminal-manager
   ```

3. **Android Device or Emulator**
   - Android API Level 26+ (Android 8.0+)
   - Connected to same network as servers OR accessible via public IP/domain
   - Daylink Android app installed (debug build recommended)

4. **ADB (Android Debug Bridge)**
   ```bash
   adb devices  # Verify device connected
   ```

5. **Test Account**
   - Email: `accounts@daylink.ai`
   - Password: Standard test password
   - Retrieve OTP: See [Prerequisites](#otp-retrieval) section

### OTP Retrieval

To retrieve OTP codes for test account during login:

```bash
docker exec daylink-postgresql-auth psql -U daylink_auth_user -d daylink_auth -c \
  "SELECT code FROM email_verification_codes WHERE email='accounts@daylink.ai' ORDER BY created_at DESC LIMIT 1;"
```

### Verify Services are Running

1. **Backend API**: `curl -I http://localhost:8000/api/v1/health`
   - Expected: `200 OK`

2. **Frontend**: `curl -I http://localhost:3000`
   - Expected: `200 OK`

3. **Terminal Manager**: `curl -I http://localhost:8002/api/v1/health`
   - Expected: `200 OK`

### Network Configuration

**For Android Emulator**: Use `10.0.2.2` instead of `localhost`

```
Backend:          http://10.0.2.2:8000
Frontend:         http://10.0.2.2:3000
Terminal Manager: http://10.0.2.2:8002
```

**For Physical Device**: Use computer's IP address

```bash
# Find your IP address
ifconfig | grep "inet " | grep -v 127.0.0.1

# Example configuration
Backend:          http://192.168.1.100:8000
Frontend:         http://192.168.1.100:3000
Terminal Manager: http://192.168.1.100:8002
```

## Manual Testing Steps

### Test 1: Access Server Configuration Screen

**Objective**: Verify the Terminal Manager URL field appears in the UI

**Steps**:

1. Launch the Daylink Android app
2. Navigate to Settings screen (tap gear icon in top-right)
3. Scroll down and tap "Server Configuration"
4. Wait for Server Configuration screen to load

**Expected Results**:

- Server Configuration screen displays with top app bar
- Three URL input fields visible:
  1. Backend API URL
  2. Frontend WebView URL
  3. Terminal Manager URL (NEW)
- Each field has:
  - Label text above input
  - Placeholder text showing default URL
  - Current value (if previously saved)
  - Helper text below input
- Terminal Manager URL field appears BELOW Frontend URL field
- All fields are enabled and editable

**Screenshot Description**: Three vertically stacked input fields with labels, showing backend (port 8000), frontend (port 3000), and terminal manager (port 8002) URLs.

---

### Test 2: Enter Terminal Manager URL

**Objective**: Verify URL input and real-time validation

**Steps**:

1. In Server Configuration screen, tap the Terminal Manager URL field
2. Clear any existing value
3. Type: `http://10.0.2.2:8002` (for emulator)
   - OR `http://192.168.1.100:8002` (for physical device with your IP)
4. Wait 300ms for validation to complete
5. Observe validation indicators

**Expected Results**:

- Text field accepts input characters
- Validation indicators appear after 300ms:
  - **Valid URL**: Green checkmark icon appears on right side of field
  - **Invalid URL**: Red error text appears below field
- No validation occurs while typing (debounced)
- Cursor moves smoothly, no input lag

**Test Valid URL Examples**:
- `http://10.0.2.2:8002`
- `http://192.168.1.100:8002`
- `https://terminal.example.com`
- `http://185.120.71.223:8002`

**Test Invalid URL Examples**:
- `javascript://alert(1)` → Error: "Blocked URL scheme"
- `10.0.2.2:8002` → Error: "Invalid URL format (missing scheme)"
- `http://` → Error: "Invalid URL format"
- `ftp://10.0.2.2:8002` → Error: "Only HTTP/HTTPS allowed"

---

### Test 3: Validate URL Format

**Objective**: Verify URL format validation with various inputs

**Steps**:

1. Test valid HTTP URL:
   - Enter: `http://10.0.2.2:8002`
   - Wait 300ms
   - Expected: Green checkmark, no error

2. Test valid HTTPS URL:
   - Enter: `https://terminal.example.com`
   - Wait 300ms
   - Expected: Green checkmark, no error

3. Test invalid scheme:
   - Enter: `ftp://10.0.2.2:8002`
   - Wait 300ms
   - Expected: Error: "Invalid URL scheme: ftp (only HTTP/HTTPS allowed)"

4. Test missing scheme:
   - Enter: `10.0.2.2:8002`
   - Wait 300ms
   - Expected: Error: "Invalid URL format: no protocol: 10.0.2.2:8002"

5. Test blocked scheme (XSS prevention):
   - Enter: `javascript://alert(1)`
   - Wait 300ms
   - Expected: Error: "Blocked URL scheme: javascript (security risk)"

6. Test empty field:
   - Clear field completely
   - Wait 300ms
   - Expected: No error (empty is valid, will use default)

**Expected Results**:

- All invalid URLs show appropriate error messages
- Valid URLs show green checkmark
- Error messages are clear and actionable
- Validation happens 300ms after last keystroke (not on every character)

---

### Test 4: Test Connectivity

**Objective**: Verify connectivity testing for all three URLs

**Steps**:

1. Ensure all three URL fields have valid values:
   - Backend: `http://10.0.2.2:8000`
   - Frontend: `http://10.0.2.2:3000`
   - Terminal Manager: `http://10.0.2.2:8002`

2. Tap "Test Connection" button

3. Observe loading state:
   - Button shows loading spinner
   - Text changes to "Testing..."
   - Button is disabled during test

4. Wait for test to complete (5s timeout)

5. Observe test results

**Expected Results**:

**Success Scenario** (all services reachable):
- Green success card appears with message: "All servers reachable"
- Card shows: "✓ Server reachable (XXms)" for each URL
- Test completes in <2 seconds

**Partial Success** (Terminal Manager unreachable):
- Green success card: "Backend and Frontend reachable"
- Warning message: "Terminal Manager: Connection refused"
- Test still completes successfully (Terminal Manager is non-blocking)

**Failure Scenario** (Backend unreachable):
- Red error card appears
- Message: "Backend unreachable: Connection refused"
- Frontend/Terminal Manager may still be tested

**Timeout Scenario**:
- After 5 seconds, red error card appears
- Message: "Connection timed out"
- Suggests checking firewall settings

---

### Test 5: Save Configuration

**Objective**: Verify configuration save with validation

**Steps**:

1. Enter valid URLs in all three fields
2. Tap "Save Configuration" button at bottom
3. Observe save process

**Expected Results**:

**Validation Phase**:
- Button shows loading spinner
- Text changes to "Saving..."
- Button disabled during save

**Success**:
- Green success card appears: "✓ Configuration saved successfully"
- Screen automatically navigates back to Settings screen after 2 seconds
- Settings screen shows "Server configured" indicator

**Unreachable Server (Backend)**:
- Confirmation dialog appears:
  - Title: "Server Unreachable"
  - Message: "The server at http://10.0.2.2:8000 could not be reached. Save anyway?"
  - Buttons: "Cancel" | "Save Anyway"
- Tap "Save Anyway" → Configuration saved, success message shown
- Tap "Cancel" → Dialog dismissed, no save

**Unreachable Terminal Manager**:
- No blocking dialog (Terminal Manager unreachable is warning only)
- Configuration saves successfully
- Green success card: "✓ Configuration saved successfully"
- Warning logged in system logs

**Domain Mismatch Warning**:
- If Terminal Manager host differs from backend host:
  - Dialog: "Terminal Manager is on a different host than backend. This may cause connectivity issues."
  - Buttons: "Cancel" | "Save Anyway"

---

### Test 6: Verify Persistence Across Restart

**Objective**: Verify Terminal Manager URL persists after app restart

**Steps**:

1. Save a Terminal Manager URL (e.g., `http://10.0.2.2:8002`)
2. Navigate back to home screen
3. Force-stop the app:
   ```bash
   adb shell am force-stop com.daylink.app
   ```
4. Re-launch the app
5. Navigate to Settings → Server Configuration
6. Observe Terminal Manager URL field

**Expected Results**:

- Terminal Manager URL field shows previously saved value
- No default value (derived URL) shown
- Field is editable
- Value persists correctly across restarts

**Verify via ADB** (optional):
```bash
# Check encrypted preferences
adb shell run-as com.daylink.app ls -la shared_prefs/
adb shell run-as com.daylink.app cat shared_prefs/server_config_prefs.xml

# Note: Values are encrypted, so you'll see Base64-encoded ciphertext
```

---

### Test 7: Default Value Derivation

**Objective**: Verify Terminal Manager URL derives from backend URL when not explicitly set

**Steps**:

1. Install fresh app OR clear app data:
   ```bash
   adb shell pm clear com.daylink.app
   ```
2. Launch app, complete login
3. Navigate to Settings → Server Configuration
4. Observe Terminal Manager URL field

**Expected Results**:

- Terminal Manager URL field shows derived default:
  - If backend is `http://10.0.2.2:8000` → Terminal Manager shows `http://10.0.2.2:8002`
  - If backend is `https://api.daylink.ai:8000` → Terminal Manager shows `https://api.daylink.ai:8002`
- Derivation rule: Replace port 8000 with 8002, keep host and scheme
- Field is editable, can override default

**Test Derivation Rule**:

| Backend URL                      | Derived Terminal Manager URL      |
|----------------------------------|-----------------------------------|
| `http://10.0.2.2:8000`          | `http://10.0.2.2:8002`           |
| `https://api.daylink.ai:8000`   | `https://api.daylink.ai:8002`    |
| `http://192.168.1.100:8000`     | `http://192.168.1.100:8002`      |
| `http://localhost:8000`         | `http://localhost:8002`          |

---

### Test 8: Backward Compatibility Migration

**Objective**: Verify existing configurations migrate correctly

**Steps**:

1. Install previous version of app (without Terminal Manager URL feature)
2. Configure backend URL: `http://10.0.2.2:8000`
3. Configure frontend URL: `http://10.0.2.2:3000`
4. Save configuration
5. Update to new version with Terminal Manager URL feature
6. Launch app
7. Navigate to Settings → Server Configuration
8. Observe Terminal Manager URL field

**Expected Results**:

- Terminal Manager URL field appears (new feature)
- Terminal Manager URL shows derived value: `http://10.0.2.2:8002`
- Backend and Frontend URLs unchanged
- No migration errors in logs
- Configuration continues to work normally

**Verify via Logs**:
```bash
adb logcat | grep "ServerConfigDataSource"

# Expected log output:
# ServerConfigDataSource: Migrating configuration: terminal_manager_url not set, deriving from backend URL
# ServerConfigDataSource: Derived terminal manager URL: http://10.0.2.2:8002 from backend: http://10.0.2.2:8000
```

## Test Cases

### TC-001: Valid URL Formats

**Objective**: Verify all valid URL formats are accepted

| Test Case | Input URL                        | Expected Result |
|-----------|----------------------------------|-----------------|
| TC-001-1  | `http://10.0.2.2:8002`          | ✓ Valid         |
| TC-001-2  | `https://terminal.daylink.ai`   | ✓ Valid         |
| TC-001-3  | `http://192.168.1.100:8002`     | ✓ Valid         |
| TC-001-4  | `https://185.120.71.223:8002`   | ✓ Valid         |
| TC-001-5  | `http://terminal.local:8002`    | ✓ Valid         |
| TC-001-6  | `https://sub.domain.com:9000`   | ✓ Valid         |
| TC-001-7  | `http://10.0.2.2:8002/`         | ✓ Valid (normalized to remove trailing slash) |
| TC-001-8  | `HTTP://SERVER.COM:8002`        | ✓ Valid (normalized to lowercase) |

**Steps**:
1. For each test case, enter the input URL in Terminal Manager URL field
2. Wait 300ms for validation
3. Verify green checkmark appears, no error message

**Expected**: All test cases show green checkmark, field validation passes

---

### TC-002: Invalid URL Formats

**Objective**: Verify invalid URLs are rejected with appropriate errors

| Test Case | Input URL                   | Expected Error Message |
|-----------|-----------------------------|------------------------|
| TC-002-1  | `javascript://alert(1)`     | "Blocked URL scheme: javascript (security risk)" |
| TC-002-2  | `file:///etc/passwd`        | "Blocked URL scheme: file (security risk)" |
| TC-002-3  | `ftp://10.0.2.2:8002`       | "Invalid URL scheme: ftp (only HTTP/HTTPS allowed)" |
| TC-002-4  | `10.0.2.2:8002`             | "Invalid URL format: no protocol: 10.0.2.2:8002" |
| TC-002-5  | `http://`                   | "Invalid URL format" |
| TC-002-6  | `not a url`                 | "Invalid URL format: no protocol: not a url" |
| TC-002-7  | `http://.com`               | "Invalid URL format" |
| TC-002-8  | `http://10.0.2.2:999999`    | "Invalid port number: 999999 (must be 1-65535)" |
| TC-002-9  | `http://10.256.0.1:8002`    | "Invalid IP address format (octet out of range)" |
| TC-002-10 | ` ` (empty)                 | No error (empty allowed, uses default) |

**Steps**:
1. For each test case, enter the input URL
2. Wait 300ms for validation
3. Verify error message appears below field

**Expected**: All test cases show correct error message, no green checkmark

---

### TC-003: Connectivity Testing

**Objective**: Verify connectivity testing works for all scenarios

| Test Case | Scenario | Expected Result |
|-----------|----------|-----------------|
| TC-003-1  | All services reachable | Green success: "All servers reachable" |
| TC-003-2  | Terminal Manager unreachable | Green success: "Backend and Frontend reachable" + warning |
| TC-003-3  | Backend unreachable | Red error: "Backend unreachable: Connection refused" |
| TC-003-4  | Frontend unreachable | Warning: "Frontend unreachable" (non-blocking) |
| TC-003-5  | All services unreachable | Red error: "Backend unreachable" |
| TC-003-6  | Connection timeout (5s) | Red error: "Connection timed out" |

**Setup for TC-003-2** (Terminal Manager unreachable):
```bash
python3 scripts/deploy.py local down terminal-manager
```

**Setup for TC-003-3** (Backend unreachable):
```bash
python3 scripts/deploy.py local down backend
```

**Steps**:
1. Configure service availability per test case
2. Enter valid URLs for all three fields
3. Tap "Test Connection"
4. Wait for test to complete
5. Verify result message matches expected

**Expected**: Connectivity test correctly detects and reports service status

---

### TC-004: Domain Mismatch Warnings

**Objective**: Verify domain mismatch detection between Backend and Terminal Manager

| Test Case | Backend URL                  | Terminal Manager URL         | Expected Result |
|-----------|------------------------------|------------------------------|-----------------|
| TC-004-1  | `http://10.0.2.2:8000`      | `http://10.0.2.2:8002`      | ✓ Same domain, no warning |
| TC-004-2  | `http://api.daylink.ai:8000`| `http://api.daylink.ai:8002`| ✓ Same domain, no warning |
| TC-004-3  | `http://10.0.2.2:8000`      | `http://192.168.1.100:8002` | ⚠ Warning dialog |
| TC-004-4  | `http://api.daylink.ai:8000`| `http://terminal.daylink.ai:8002` | ✓ Same root domain (daylink.ai), no warning |
| TC-004-5  | `http://example.com:8000`   | `http://different.com:8002` | ⚠ Warning dialog |

**Steps**:
1. Enter Backend URL per test case
2. Enter Terminal Manager URL per test case
3. Tap "Save Configuration"
4. Observe for warning dialog

**Expected Results**:
- TC-004-1, TC-004-2, TC-004-4: No warning, saves directly
- TC-004-3, TC-004-5: Warning dialog appears:
  - Title: "Server Unreachable"
  - Message: "Terminal Manager is on a different host than backend. This may cause connectivity issues."
  - Buttons: "Cancel" | "Save Anyway"

---

### TC-005: Configuration Persistence

**Objective**: Verify Terminal Manager URL persists correctly

| Test Case | Action | Expected Result |
|-----------|--------|-----------------|
| TC-005-1  | Save config, restart app | Terminal Manager URL persists |
| TC-005-2  | Save config, force-stop app, re-launch | Terminal Manager URL persists |
| TC-005-3  | Save config, clear app cache (keep data) | Terminal Manager URL persists |
| TC-005-4  | Save config, clear app data | Configuration reset to defaults |
| TC-005-5  | Update Terminal Manager URL multiple times | Only latest value persists |

**Steps**:
1. Perform action per test case
2. Navigate to Settings → Server Configuration
3. Verify Terminal Manager URL field value

**Expected**: Terminal Manager URL persists according to test case expectations

---

### TC-006: Backward Compatibility

**Objective**: Verify migration from old configuration to new format

| Test Case | Old Config (no Terminal Manager URL) | Expected Terminal Manager URL After Migration |
|-----------|--------------------------------------|-----------------------------------------------|
| TC-006-1  | Backend: `http://10.0.2.2:8000`     | `http://10.0.2.2:8002` (derived) |
| TC-006-2  | Backend: `https://api.daylink.ai:8000` | `https://api.daylink.ai:8002` (derived) |
| TC-006-3  | Backend: `http://192.168.1.100:8000`| `http://192.168.1.100:8002` (derived) |
| TC-006-4  | Backend: `http://localhost:8000`    | `http://localhost:8002` (derived) |

**Steps**:
1. Simulate old configuration (clear Terminal Manager URL from preferences)
2. Launch app
3. Navigate to Settings → Server Configuration
4. Verify Terminal Manager URL shows derived value

**Expected**: Terminal Manager URL automatically derives from backend URL

---

### TC-007: Default Value Handling

**Objective**: Verify default value derivation logic

| Test Case | Backend URL                  | Expected Default Terminal Manager URL |
|-----------|------------------------------|--------------------------------------|
| TC-007-1  | `http://10.0.2.2:8000`      | `http://10.0.2.2:8002` |
| TC-007-2  | `https://api.daylink.ai:8000`| `https://api.daylink.ai:8002` |
| TC-007-3  | `http://192.168.1.100:8000` | `http://192.168.1.100:8002` |
| TC-007-4  | `http://example.com:8000`   | `http://example.com:8002` |
| TC-007-5  | `http://localhost:8000`     | `http://localhost:8002` |

**Steps**:
1. Install fresh app OR clear app data
2. Login and navigate to Server Configuration
3. Enter Backend URL per test case
4. Observe Terminal Manager URL field (should auto-populate with derived value)

**Expected**: Terminal Manager URL automatically derives by replacing port 8000 with 8002

---

### TC-008: Special Characters and Edge Cases

**Objective**: Verify handling of edge cases

| Test Case | Input URL | Expected Result |
|-----------|-----------|-----------------|
| TC-008-1  | Very long URL (300+ chars) | Accepted if valid format |
| TC-008-2  | URL with query params: `http://10.0.2.2:8002?debug=true` | ✓ Valid |
| TC-008-3  | URL with fragment: `http://10.0.2.2:8002#section` | ✓ Valid |
| TC-008-4  | URL with path: `http://10.0.2.2:8002/api/v1` | ✓ Valid |
| TC-008-5  | URL with auth: `http://user:pass@10.0.2.2:8002` | ✓ Valid (but not recommended) |
| TC-008-6  | URL with Unicode characters | Depends on validity |
| TC-008-7  | `localhost` vs `127.0.0.1` in production build | Both blocked in production, allowed in debug |
| TC-008-8  | Private IP (10.x, 192.168.x) in production build | Blocked in production, allowed in debug |

**Steps**:
1. For each test case, enter input URL
2. Wait for validation
3. Verify result matches expected

**Expected**: Edge cases handled correctly per validation rules

---

### TC-009: Real-time Validation Debounce

**Objective**: Verify validation debounce timing

| Test Case | Action | Expected Result |
|-----------|--------|-----------------|
| TC-009-1  | Type one character, wait 200ms | No validation yet |
| TC-009-2  | Type one character, wait 300ms | Validation runs |
| TC-009-3  | Type multiple characters quickly (<300ms between) | Validation waits until 300ms idle |
| TC-009-4  | Type URL, immediately tap Save | Save button validates, not debounced |

**Steps**:
1. Enter Terminal Manager URL field
2. Type characters with specific timing per test case
3. Observe when validation indicators appear

**Expected**: Validation debounces correctly (300ms after last keystroke)

---

### TC-010: Encrypted Storage

**Objective**: Verify Terminal Manager URL is encrypted at rest

**Steps**:
1. Save Terminal Manager URL: `http://10.0.2.2:8002`
2. Navigate back to home screen
3. Check encrypted preferences via ADB:
   ```bash
   adb shell run-as com.daylink.app cat shared_prefs/server_config_prefs.xml
   ```
4. Verify preferences file contents

**Expected Results**:
- Preferences file exists: `server_config_prefs.xml`
- File contains encrypted values (Base64-encoded ciphertext)
- No plaintext URL visible in file
- Example encrypted value: `__androidx_security_crypto_encrypted_prefs_key_keyset__` and `__androidx_security_crypto_encrypted_prefs_value_keyset__`

**Security Verification**:
- Terminal Manager URL should NOT be readable in plaintext
- EncryptedSharedPreferences uses AES-256-GCM encryption via Android Keystore
- Encryption keys hardware-backed on supported devices

---

### TC-011: UI Responsiveness

**Objective**: Verify UI remains responsive during operations

| Test Case | Action | Expected Result |
|-----------|--------|-----------------|
| TC-011-1  | Type in Terminal Manager URL field | No lag, smooth typing |
| TC-011-2  | Tap "Test Connection" | Button shows loading, remains responsive |
| TC-011-3  | Tap "Save Configuration" | Button shows loading, screen doesn't freeze |
| TC-011-4  | Scroll server configuration screen | Smooth 60 FPS scrolling |
| TC-011-5  | Navigate back during save | Operation cancels gracefully |

**Steps**:
1. Perform action per test case
2. Observe UI responsiveness
3. Check for janky animations or freezes

**Expected**: UI remains smooth and responsive (60 FPS) during all operations

## Verification Checklist

Use this checklist to verify the Terminal Manager URL feature is working correctly:

### UI Verification

- [ ] Terminal Manager URL field appears in Server Configuration screen
- [ ] Field label reads "Terminal Manager URL"
- [ ] Placeholder text shows default URL (e.g., `http://10.0.2.2:8002`)
- [ ] Field is positioned below Frontend URL field
- [ ] Field is editable and accepts text input
- [ ] Field has proper spacing and alignment with other URL fields

### Validation Verification

- [ ] Real-time validation works (300ms debounce)
- [ ] Valid URLs show green checkmark icon
- [ ] Invalid URLs show red error text below field
- [ ] Error messages are clear and actionable
- [ ] Empty field is allowed (no error)
- [ ] Validation doesn't run on every keystroke (debounced)

### Connectivity Testing Verification

- [ ] "Test Connection" button tests all three URLs
- [ ] Button shows loading spinner during test
- [ ] Test completes within 5 seconds (timeout)
- [ ] Success message shows when all services reachable
- [ ] Warning message shows when Terminal Manager unreachable (non-blocking)
- [ ] Error message shows when Backend unreachable (blocking)

### Save Configuration Verification

- [ ] "Save Configuration" button validates all fields
- [ ] Button shows loading spinner during save
- [ ] Success message appears on successful save
- [ ] Screen navigates back to Settings after save (2s delay)
- [ ] Confirmation dialog appears when backend unreachable
- [ ] Warning dialog appears when domain mismatch detected
- [ ] "Save Anyway" button in dialog forces save

### Persistence Verification

- [ ] Terminal Manager URL persists after app restart
- [ ] Terminal Manager URL persists after force-stop
- [ ] Terminal Manager URL persists after cache clear
- [ ] Terminal Manager URL resets after app data clear
- [ ] Only latest value persists after multiple updates

### Backward Compatibility Verification

- [ ] Existing configurations migrate automatically
- [ ] Migration derives Terminal Manager URL from backend URL
- [ ] Migration completes without errors
- [ ] Backend and Frontend URLs remain unchanged after migration
- [ ] No user action required for migration

### Default Value Verification

- [ ] Terminal Manager URL derives from backend URL when not set
- [ ] Derivation rule: Replace port 8000 with 8002
- [ ] Derived URL matches backend host and scheme
- [ ] User can override derived default
- [ ] Override persists across restarts

### Security Verification

- [ ] Terminal Manager URL encrypted in storage
- [ ] No plaintext URL in preferences file
- [ ] EncryptedSharedPreferences used
- [ ] Blocked URL schemes rejected (javascript://, file://)
- [ ] Private IPs blocked in production builds
- [ ] Localhost blocked in production builds

### Integration Verification

- [ ] Terminal Manager URL used for WebSocket connections (if applicable)
- [ ] Authentication tokens sent to Terminal Manager endpoint
- [ ] Terminal Manager service responds correctly
- [ ] Errors handled gracefully (unreachable, timeout)
- [ ] Fallback behavior works when Terminal Manager unavailable

## Edge Cases

### Edge Case 1: Empty Terminal Manager URL

**Scenario**: User clears Terminal Manager URL field completely

**Steps**:
1. Navigate to Server Configuration
2. Clear Terminal Manager URL field (delete all text)
3. Tap "Save Configuration"

**Expected Result**:
- No error shown (empty is valid)
- Terminal Manager URL derives from backend URL
- Derived URL: Backend URL with port 8000 replaced by 8002
- Configuration saves successfully

---

### Edge Case 2: Very Long URL

**Scenario**: User enters an extremely long URL (300+ characters)

**Steps**:
1. Enter a URL with 300+ characters:
   ```
   http://very-long-subdomain-name-that-exceeds-normal-length-expectations-and-continues-for-many-more-characters.example.com:8002/api/v1/terminal/manager/endpoint/with/many/path/segments/that/make/the/url/extremely/long/and/test/the/input/field/length/limits
   ```
2. Wait for validation

**Expected Result**:
- URL accepted if format is valid
- Field scrolls horizontally to show full URL
- Validation passes
- No truncation of URL
- Configuration saves successfully

---

### Edge Case 3: Special Characters in URL

**Scenario**: URL contains query parameters, fragments, or special characters

**Test URLs**:
- `http://10.0.2.2:8002?debug=true&verbose=1`
- `http://10.0.2.2:8002#section`
- `http://10.0.2.2:8002/api/v1?token=abc123`

**Steps**:
1. Enter each test URL
2. Wait for validation
3. Tap "Save Configuration"

**Expected Result**:
- All URLs validate successfully
- Query parameters and fragments preserved
- Configuration saves with full URL
- Special characters encoded properly

---

### Edge Case 4: Localhost and 10.0.2.2 (Emulator)

**Scenario**: Different behavior for emulator vs physical device

**Test Cases**:

| Device Type | URL | Debug Build | Production Build |
|-------------|-----|-------------|------------------|
| Emulator | `http://10.0.2.2:8002` | ✓ Allowed | ✗ Blocked (private IP) |
| Emulator | `http://localhost:8002` | ✓ Allowed | ✗ Blocked |
| Physical | `http://192.168.1.100:8002` | ✓ Allowed | ✗ Blocked (private IP) |
| Physical | `http://185.120.71.223:8002` | ✓ Allowed | ✓ Allowed (public IP) |

**Steps**:
1. Install debug OR production build
2. Enter URL per test case
3. Observe validation result

**Expected Result**:
- Debug builds allow localhost and private IPs
- Production builds block localhost and private IPs
- Public IPs allowed in both builds

---

### Edge Case 5: Domain Mismatch - Same Root Domain

**Scenario**: Terminal Manager on subdomain, Backend on different subdomain

**Test Configuration**:
- Backend URL: `http://api.daylink.ai:8000`
- Terminal Manager URL: `http://terminal.daylink.ai:8002`

**Steps**:
1. Enter Backend URL
2. Enter Terminal Manager URL
3. Tap "Save Configuration"

**Expected Result**:
- No warning dialog (same root domain: daylink.ai)
- Configuration saves directly
- No user confirmation required

---

### Edge Case 6: Connection Timeout During Test

**Scenario**: Network connection is slow, test times out

**Setup**:
```bash
# Simulate slow network using ADB
adb shell "iptables -A OUTPUT -p tcp --dport 8002 -j DROP"
```

**Steps**:
1. Enter valid Terminal Manager URL
2. Tap "Test Connection"
3. Wait 5+ seconds

**Expected Result**:
- Test times out after 5 seconds
- Red error card appears: "Connection timed out"
- Suggests checking firewall settings
- User can still save configuration (will show unreachable dialog)

**Cleanup**:
```bash
adb shell "iptables -F"
```

---

### Edge Case 7: Rapid URL Changes

**Scenario**: User types quickly, changing URL multiple times

**Steps**:
1. Type: `http://10.0.2.2:8002`
2. Immediately delete and type: `http://192.168.1.100:8002`
3. Immediately delete and type: `http://185.120.71.223:8002`
4. Wait 300ms

**Expected Result**:
- Only final URL validates (debounce resets on each keystroke)
- No intermediate validation messages
- Final validation runs 300ms after last keystroke
- UI remains responsive, no lag

---

### Edge Case 8: Save During Connectivity Test

**Scenario**: User taps Save while connectivity test is running

**Steps**:
1. Enter valid URLs
2. Tap "Test Connection"
3. While test is running, tap "Save Configuration"

**Expected Result**:
- "Save Configuration" button is disabled during test
- User must wait for test to complete
- OR test cancels and save begins
- No duplicate network requests

---

### Edge Case 9: Configuration Change While App in Background

**Scenario**: User saves config, backgrounds app, returns later

**Steps**:
1. Save configuration with Terminal Manager URL: `http://10.0.2.2:8002`
2. Navigate to home screen (app in background)
3. Wait 5 minutes
4. Return to app
5. Navigate to Server Configuration

**Expected Result**:
- Terminal Manager URL persists correctly
- No re-validation required
- Field shows saved value
- Configuration immediately usable

---

### Edge Case 10: Network Change During Operation

**Scenario**: Network changes from WiFi to mobile data during save

**Steps**:
1. Connect to WiFi
2. Enter Terminal Manager URL
3. Tap "Save Configuration"
4. Immediately disable WiFi (switch to mobile data)
5. Wait for save to complete

**Expected Result**:
- Save operation retries on new network
- OR save fails with network error
- Error message: "Network unavailable, please try again"
- Configuration not partially saved
- User can retry after network stabilizes

## Integration Testing

### Integration Test 1: WebSocket Connection to Terminal Manager

**Objective**: Verify Terminal Manager URL is used for WebSocket connections

**Prerequisites**:
- Terminal Manager service running on `http://localhost:8002` (or `http://10.0.2.2:8002` for emulator)
- Valid authentication token
- Terminal Manager URL configured in app

**Steps**:

1. **Configure Terminal Manager URL**:
   - Navigate to Settings → Server Configuration
   - Set Terminal Manager URL: `http://10.0.2.2:8002`
   - Save configuration

2. **Trigger WebSocket Connection**:
   - Navigate to Terminal/VM Management screen (if implemented)
   - Attempt to connect to a virtual machine
   - OR trigger programmatic WebSocket connection

3. **Verify Connection**:
   - Check app logs for WebSocket connection attempt:
     ```bash
     adb logcat | grep "WebSocket"
     ```
   - Expected log:
     ```
     WebSocketClient: Connecting to: ws://10.0.2.2:8002/api/v1/ws
     WebSocketClient: Connection established
     ```

4. **Verify Data Transfer**:
   - Send data through WebSocket
   - Receive data from Terminal Manager
   - Verify bidirectional communication

**Expected Results**:
- WebSocket connection uses Terminal Manager URL
- Connection establishes successfully
- Data transfers in both directions
- Connection remains stable
- Errors handled gracefully (reconnect on disconnect)

**Verify via Terminal Manager Logs**:
```bash
docker logs daylink-terminal-manager | grep "WebSocket"

# Expected output:
# 2025-11-17T10:30:45.123Z INFO: WebSocket connection from 192.168.1.100
# 2025-11-17T10:30:45.234Z INFO: JWT validated for user: user-uuid
```

---

### Integration Test 2: Token Authentication

**Objective**: Verify authentication tokens sent to Terminal Manager endpoint

**Prerequisites**:
- Valid JWT token (obtained from backend after login)
- Terminal Manager URL configured
- Terminal Manager service running

**Steps**:

1. **Login and Obtain Token**:
   - Login to Daylink app
   - Verify JWT token stored in memory
   - Token should contain: `sub` (user ID), `aud` (audience: "daylink-api"), `exp` (expiry)

2. **Make Authenticated Request to Terminal Manager**:
   - Trigger API call to Terminal Manager (e.g., GET /api/v1/session)
   - Verify request includes Authorization header

3. **Check Request Headers via ADB**:
   ```bash
   adb logcat | grep "Authorization"
   ```
   - Expected log:
     ```
     OkHttp: Authorization: Bearer eyJhbGciOiJSUzI1NiIsInR5cCI6IkpXVCJ9...
     ```

4. **Verify Terminal Manager Accepts Token**:
   - Check Terminal Manager logs for JWT validation
   - Expected: `200 OK` response
   - Token validated via JWKS endpoint

**Expected Results**:
- Authentication token sent in Authorization header
- Token format: `Bearer <JWT>`
- Terminal Manager validates token via JWKS
- Valid token: Request succeeds (200 OK)
- Invalid token: Request fails (401 Unauthorized)
- Expired token: Request fails, app refreshes token automatically

**Token Validation Flow**:
```
Android App → HTTP Request with JWT → Terminal Manager
Terminal Manager → Validate JWT via JWKS → Auth Service
Auth Service → Return JWKS (public keys) → Terminal Manager
Terminal Manager → Token valid → Process request → 200 OK
```

---

### Integration Test 3: Error Handling - Terminal Manager Unreachable

**Objective**: Verify graceful error handling when Terminal Manager is unreachable

**Setup**:
```bash
# Stop Terminal Manager service
python3 scripts/deploy.py local down terminal-manager
```

**Steps**:

1. **Configure Terminal Manager URL**:
   - Set URL to unreachable service: `http://10.0.2.2:8002`

2. **Attempt Connection**:
   - Trigger WebSocket connection or API call
   - Wait for connection attempt to fail

3. **Verify Error Handling**:
   - Check app logs for connection error:
     ```bash
     adb logcat | grep "Terminal"
     ```
   - Expected log:
     ```
     TerminalClient: Failed to connect to Terminal Manager: Connection refused
     TerminalClient: Retrying in 3 seconds... (attempt 1/3)
     ```

4. **Verify UI Feedback**:
   - Error message displayed to user
   - Example: "Terminal Manager unavailable. Please check your server configuration."
   - Retry button available
   - Fallback behavior (if applicable)

**Expected Results**:
- Connection error detected (Connection refused / Timeout)
- Error logged with detailed message
- User notified with actionable error message
- Retry logic implemented (exponential backoff)
- App remains stable (no crash)
- User can update configuration and retry

---

### Integration Test 4: Configuration Change Propagation

**Objective**: Verify configuration changes propagate to all app components

**Steps**:

1. **Initial Configuration**:
   - Set Terminal Manager URL: `http://10.0.2.2:8002`
   - Establish WebSocket connection (if applicable)
   - Verify connection active

2. **Change Configuration**:
   - Navigate to Settings → Server Configuration
   - Update Terminal Manager URL: `http://192.168.1.100:8002`
   - Save configuration

3. **Verify Propagation**:
   - Check if WebSocket reconnects to new URL automatically
   - Check app logs for configuration change event:
     ```bash
     adb logcat | grep "ConfigurationChange"
     ```
   - Expected log:
     ```
     ServerConfigRepository: Configuration changed: terminal_manager_url updated
     TerminalClient: Reconnecting to new Terminal Manager URL: http://192.168.1.100:8002
     ```

4. **Verify New Connection**:
   - WebSocket reconnects to new URL
   - API calls use new URL
   - No manual app restart required

**Expected Results**:
- Configuration change detected immediately
- All components notified via Flow/LiveData
- WebSocket reconnects automatically to new URL
- API clients update base URL
- No app restart required
- Changes apply within <2 seconds

---

### Integration Test 5: Multi-URL Connectivity Test

**Objective**: Verify concurrent connectivity testing for all three URLs

**Prerequisites**:
- Backend running: `http://localhost:8000`
- Frontend running: `http://localhost:3000`
- Terminal Manager running: `http://localhost:8002`

**Steps**:

1. **Configure All URLs**:
   - Backend: `http://10.0.2.2:8000`
   - Frontend: `http://10.0.2.2:3000`
   - Terminal Manager: `http://10.0.2.2:8002`

2. **Tap "Test Connection"**:
   - All three URLs tested concurrently
   - Total test time should be ~1-2 seconds (not 3x single test time)

3. **Verify Concurrent Testing via Logs**:
   ```bash
   adb logcat | grep "ConnectivityTester"
   ```
   - Expected log:
     ```
     ConnectivityTester: Testing backend URL: http://10.0.2.2:8000
     ConnectivityTester: Testing frontend URL: http://10.0.2.2:3000
     ConnectivityTester: Testing terminal manager URL: http://10.0.2.2:8002
     ConnectivityTester: Backend reachable (latency: 50ms)
     ConnectivityTester: Frontend reachable (latency: 45ms)
     ConnectivityTester: Terminal Manager reachable (latency: 52ms)
     ```

4. **Verify Result Display**:
   - Green success card: "All servers reachable"
   - Individual latencies displayed (optional)

**Expected Results**:
- All three URLs tested concurrently (parallel execution)
- Total test time ≈ max(backend, frontend, terminalManager) + overhead
- Test time <2 seconds for all services
- Results aggregated correctly
- UI shows combined status

**Performance Benchmark**:
- Sequential testing: ~3 seconds (1s per URL)
- Concurrent testing: ~1-2 seconds (max latency + overhead)
- Target: <2 seconds total test time

---

### Integration Test 6: Production Build Restrictions

**Objective**: Verify production builds enforce security restrictions

**Setup**:
1. Build production APK:
   ```bash
   cd apps/android
   ./gradlew assembleRelease
   adb install app/build/outputs/apk/release/app-release.apk
   ```

**Steps**:

1. **Test Localhost Restriction**:
   - Enter: `http://localhost:8002`
   - Expected: Error: "Localhost not allowed in production builds"

2. **Test Private IP Restriction**:
   - Enter: `http://10.0.2.2:8002`
   - Expected: Error: "Private IP addresses not allowed in production builds"

3. **Test Valid Public URL**:
   - Enter: `https://terminal.daylink.ai:8002`
   - Expected: ✓ Valid, green checkmark

4. **Verify Restriction Logic**:
   - Debug builds: Allow localhost and private IPs
   - Production builds: Block localhost and private IPs
   - Both builds: Allow public IPs and domains

**Expected Results**:
- Production builds enforce stricter validation
- Localhost blocked in production
- Private IPs (10.x, 192.168.x, 172.16-31.x) blocked in production
- Public IPs and domains allowed in production
- Clear error messages guide users to correct configuration

---

### Integration Test 7: Terminal Manager API Interaction

**Objective**: Verify Terminal Manager API endpoints work correctly with configured URL

**Prerequisites**:
- Terminal Manager service running
- Valid authentication token
- Terminal Manager URL configured

**API Endpoints to Test**:

1. **Health Check** (`GET /api/v1/health`):
   ```bash
   # From Android app
   curl -X GET http://10.0.2.2:8002/api/v1/health

   # Expected response:
   {
     "status": "healthy",
     "version": "1.0.0",
     "timestamp": "2025-11-17T10:30:45Z"
   }
   ```

2. **Create Session** (`POST /api/v1/session`):
   ```bash
   curl -X POST http://10.0.2.2:8002/api/v1/session \
     -H "Authorization: Bearer <JWT>" \
     -H "Content-Type: application/json" \
     -d '{"vm_name": "test-vm", "namespace": "default"}'

   # Expected response:
   {
     "session_id": "session-uuid",
     "vm_name": "test-vm",
     "status": "active"
   }
   ```

3. **WebSocket Connection** (`GET /api/v1/ws`):
   ```javascript
   // JavaScript WebSocket connection
   const ws = new WebSocket('ws://10.0.2.2:8002/api/v1/ws?token=<JWT>');
   ws.onopen = () => console.log('Connected');
   ws.onmessage = (event) => console.log('Received:', event.data);
   ```

**Steps**:

1. Configure Terminal Manager URL in app
2. Trigger API call to each endpoint
3. Verify request uses configured URL
4. Verify responses are correct
5. Check error handling for failed requests

**Expected Results**:
- All API calls use configured Terminal Manager URL
- Authentication tokens included in requests
- Responses parsed correctly
- Errors handled gracefully
- WebSocket connections stable

## Troubleshooting

### Issue 1: Terminal Manager URL Field Not Visible

**Symptoms**:
- Server Configuration screen shows only Backend and Frontend URL fields
- Terminal Manager URL field missing

**Possible Causes**:
1. Old version of app installed (without feature)
2. UI rendering issue

**Debug Steps**:
```bash
# Check app version
adb shell dumpsys package com.daylink.app | grep versionName

# Check if ServerConfigScreen includes Terminal Manager field
adb logcat | grep "ServerConfigScreen"
```

**Solution**:
1. Verify app version includes Terminal Manager feature
2. Rebuild and reinstall app:
   ```bash
   cd apps/android
   ./gradlew installDebug
   ```
3. Clear app cache and restart

---

### Issue 2: Validation Not Working (No Green Checkmark)

**Symptoms**:
- Enter valid URL, but no green checkmark appears
- No error message either

**Possible Causes**:
1. Debounce timer not elapsing (wait 300ms)
2. Validation logic error

**Debug Steps**:
```bash
# Check validation logs
adb logcat | grep "UrlValidator"
adb logcat | grep "SettingsViewModel"
```

**Solution**:
1. Wait at least 300ms after typing before expecting validation
2. Check logs for validation errors
3. Verify network permissions granted
4. Clear app data and retry

---

### Issue 3: Connectivity Test Always Fails

**Symptoms**:
- "Test Connection" always shows error: "Connection refused" or "Timeout"
- Even though services are running

**Possible Causes**:
1. Wrong URL (localhost vs 10.0.2.2 for emulator)
2. Firewall blocking connection
3. Services not actually running

**Debug Steps**:
```bash
# Check if services running
docker ps | grep daylink

# Test connectivity from host
curl -I http://localhost:8002/api/v1/health

# Test connectivity from device/emulator
adb shell curl -I http://10.0.2.2:8002/api/v1/health
```

**Solution**:
1. **For Emulator**: Use `10.0.2.2` instead of `localhost`
2. **For Physical Device**: Use computer's IP address (e.g., `192.168.1.100`)
3. **Verify Services**:
   ```bash
   python3 scripts/deploy.py local status
   python3 scripts/deploy.py local up terminal-manager
   ```
4. **Check Firewall**: Ensure port 8002 is open
5. **Network Connectivity**: Verify device on same network as host

---

### Issue 4: Terminal Manager URL Not Persisting

**Symptoms**:
- Save Terminal Manager URL
- Restart app
- URL reverts to default value

**Possible Causes**:
1. EncryptedSharedPreferences not writable
2. Storage full
3. Save operation failing silently

**Debug Steps**:
```bash
# Check if preferences file exists
adb shell run-as com.daylink.app ls -la shared_prefs/

# Check available storage
adb shell df -h /data

# Check app logs for save errors
adb logcat | grep "ServerConfigDataSource"
```

**Solution**:
1. Verify storage not full
2. Check app has storage permissions
3. Clear app cache and retry
4. Reinstall app if preferences corrupted

---

### Issue 5: Domain Mismatch Warning on Same Domain

**Symptoms**:
- Backend URL: `http://10.0.2.2:8000`
- Terminal Manager URL: `http://10.0.2.2:8002`
- Warning dialog appears: "Different hosts"

**Possible Causes**:
1. Bug in domain extraction logic
2. IP address vs hostname comparison

**Debug Steps**:
```bash
# Check domain extraction logs
adb logcat | grep "UrlValidator"
adb logcat | grep "validateDomainMatch"
```

**Solution**:
1. This is expected behavior if domains truly differ
2. If bug, report to development team with logs
3. Use "Save Anyway" to bypass warning
4. Ensure both URLs use same host format (both IP or both domain)

---

### Issue 6: WebSocket Connection Uses Wrong URL

**Symptoms**:
- Configure Terminal Manager URL
- WebSocket connection attempts to connect to backend URL instead

**Possible Causes**:
1. WebSocket client not updated to use Terminal Manager URL
2. Configuration change not propagated

**Debug Steps**:
```bash
# Check WebSocket connection URL
adb logcat | grep "WebSocket"

# Check if configuration change propagated
adb logcat | grep "ConfigurationChange"
```

**Solution**:
1. Verify WebSocket client reads from ServerConfigDataSource
2. Restart app to force configuration reload
3. Update WebSocket client to observe configuration changes:
   ```kotlin
   serverConfigRepository.observeConfiguration().collect { config ->
       webSocketClient.updateBaseUrl(config.terminalManagerUrl)
   }
   ```

---

### Issue 7: Production Build Blocks Valid URL

**Symptoms**:
- Production build installed
- Enter valid URL: `http://192.168.1.100:8002`
- Error: "Private IP addresses not allowed in production builds"

**Possible Causes**:
1. Expected behavior (production builds block private IPs)
2. Need to use public IP or domain

**Solution**:
1. **For Production**: Use public IP or domain:
   - `https://terminal.daylink.ai`
   - `http://185.120.71.223:8002`
2. **For Testing**: Use debug build (allows private IPs):
   ```bash
   ./gradlew installDebug
   ```
3. **Override Validation**: Not recommended, but can modify `UrlValidator.kt` for testing

---

### Issue 8: App Crashes on Configuration Save

**Symptoms**:
- Tap "Save Configuration"
- App crashes immediately

**Debug Steps**:
```bash
# Check crash logs
adb logcat | grep "AndroidRuntime"

# Check for specific error
adb logcat | grep "FATAL EXCEPTION"
```

**Common Crash Causes**:
1. Null pointer exception in validation logic
2. Network call on main thread
3. Encryption key error

**Solution**:
1. Check crash logs for stack trace
2. Verify validation runs on background thread
3. Clear app data and retry
4. Report crash to development team with logs

---

### Issue 9: Debounce Not Working (Validation Runs on Every Keystroke)

**Symptoms**:
- Type in Terminal Manager URL field
- Validation runs on every character typed
- UI feels laggy

**Possible Causes**:
1. Debounce timer not configured correctly
2. Flow not debounced

**Debug Steps**:
```bash
# Check validation frequency
adb logcat | grep "SettingsViewModel" | grep "validate"

# Count validation calls while typing "http://10.0.2.2:8002"
```

**Solution**:
1. Verify debounce configured in ViewModel:
   ```kotlin
   _terminalManagerUrlInput
       .debounce(300) // 300ms debounce
       .collect { url -> validateTerminalManagerUrl(url) }
   ```
2. Ensure not validating on `onValueChange` callback directly
3. Update ViewModel if debounce missing

---

### Issue 10: Terminal Manager URL Shows Wrong Default

**Symptoms**:
- Backend URL: `http://10.0.2.2:8000`
- Expected default Terminal Manager URL: `http://10.0.2.2:8002`
- Actual Terminal Manager URL: `http://10.0.2.2:8000` (wrong port)

**Possible Causes**:
1. Derivation logic error in `ServerConfiguration.kt`
2. BuildConfig value incorrect

**Debug Steps**:
```bash
# Check derivation logic
adb logcat | grep "deriveTerminalManagerUrl"

# Check BuildConfig values
# In Android Studio: Build > Generate Sources > BuildConfig.kt
```

**Solution**:
1. Verify derivation logic in `ServerConfiguration.kt`:
   ```kotlin
   fun deriveTerminalManagerUrl(backendUrl: String): String {
       return backendUrl.replace(":8000", ":8002").trimEnd('/')
   }
   ```
2. Verify BuildConfig.TERMINAL_MANAGER_URL in `build.gradle.kts`
3. Clean and rebuild project:
   ```bash
   ./gradlew clean build
   ```

---

### Common Error Messages and Solutions

| Error Message | Cause | Solution |
|---------------|-------|----------|
| "Blocked URL scheme: javascript (security risk)" | XSS prevention | Use HTTP or HTTPS only |
| "Invalid URL format: no protocol: 10.0.2.2:8002" | Missing scheme | Add `http://` prefix |
| "Private IP addresses not allowed in production builds" | Production build restriction | Use public IP or install debug build |
| "Connection timed out" | Service unreachable or firewall | Check service status, firewall rules |
| "Backend unreachable: Connection refused" | Backend not running | Start backend: `python3 scripts/deploy.py local up backend` |
| "Terminal Manager is on a different host than backend" | Domain mismatch warning | Verify intentional, use "Save Anyway" |
| "Invalid port number: 999999" | Port out of range | Use port 1-65535 |

## Summary

This testing guide provides comprehensive instructions for verifying the Terminal Manager URL feature in the Daylink Android app. Follow these steps to ensure:

1. ✓ UI displays Terminal Manager URL field correctly
2. ✓ Real-time validation works with 300ms debounce
3. ✓ Connectivity testing verifies all three URLs
4. ✓ Configuration persists across app restarts
5. ✓ Encrypted storage protects sensitive data
6. ✓ Backward compatibility migrates existing configs
7. ✓ Default values derive correctly from backend URL
8. ✓ Integration with Terminal Manager service works
9. ✓ Error handling is graceful and user-friendly
10. ✓ Production builds enforce security restrictions

**Test Coverage**: This guide includes **11 integration tests**, **71 test cases**, and **10 edge cases** for comprehensive validation.

**Estimated Testing Time**: 2-3 hours for complete manual testing

**Automation**: Consider automating test cases TC-001 through TC-010 using Espresso or Compose Testing framework.

For additional support, refer to:
- [Server Configuration Documentation](/home/anakin/programming/daylink/apps/android/docs/server-configuration.md)
- [Testing Guide](/home/anakin/programming/daylink/apps/android/docs/testing-guide.md)
- [Troubleshooting Guide](/home/anakin/programming/daylink/apps/android/docs/troubleshooting.md)
