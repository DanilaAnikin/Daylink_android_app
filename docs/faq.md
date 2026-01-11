# Frequently Asked Questions (FAQ)

## Table of Contents
1. [General](#general)
2. [Offline Mode](#offline-mode)
3. [Workspace & Projects](#workspace--projects)
4. [Voice Commands](#voice-commands)
5. [Issues & Bugs](#issues--bugs)
6. [Performance](#performance)
7. [Security & Privacy](#security--privacy)

## General

### What is this app?

The Day link Android app is a comprehensive voice-enabled project management and issue tracking application with offline-first architecture. It enables hands-free interaction with projects, tasks, and issues through natural language voice commands and Bluetooth headset control.

### What Android version is required?

Minimum: Android 7.0 (API 24)
Recommended: Android 12+ (API 31+) for best experience

### How do I get started?

1. Install the APK from the releases page or build from source
2. Grant required permissions (microphone, notifications, etc.)
3. Authenticate through the embedded web interface
4. Configure your backend server URL in Settings (if self-hosting)
5. Start creating projects and issues!

### Is internet connection required?

No! The app works fully offline. All operations (creating projects, adding tasks, triaging issues) work without network connection and automatically sync when you're back online.

## Offline Mode

### How does offline mode work?

The app uses an **offline-first architecture** with the outbox pattern:

1. **Local-First** - All data stored in Room database (SQLite)
2. **Optimistic UI** - Changes appear immediately in the UI
3. **Background Sync** - ModuleSyncWorker syncs every 15 minutes
4. **Automatic Retry** - Failed operations retry with exponential backoff (1s, 2s, 4s)
5. **Conflict Resolution** - Server data wins on conflicts

### What happens when there's a sync conflict?

**Server-Wins Strategy:**
- Server data always overwrites local changes on conflict
- You receive a notification about the conflict
- Your local unsaved changes are discarded
- This prevents data corruption and ensures consistency

**Example:**
1. You edit a project title offline: "Q4 Launch" → "Q4 Launch Plan"
2. A teammate edits the same project online: "Q4 Launch" → "Q4 Product Launch"
3. When you sync, server wins: Final title is "Q4 Product Launch"
4. You get a notification: "Project title updated by server (conflict resolved)"

### How do I know if changes are syncing?

- **Sync indicator** in the toolbar shows sync status
- **Notification** appears when sync completes
- **Outbox count** in Settings shows pending operations
- **Pull-to-refresh** triggers manual sync

### What if I have 100+ pending changes?

You'll receive a notification: "Large sync queue detected. Syncing may take several minutes."

- Sync continues in background
- You can keep using the app
- Cancel sync from notification if needed

## Workspace & Projects

### How do I switch workspaces?

1. Open the navigation drawer (swipe from left or tap menu icon)
2. Tap on workspace name at the top
3. Select a different workspace from the list
4. Data immediately switches to the new workspace (<3 seconds)

### What's the difference between projects, tasks, and issues?

- **Projects** - High-level initiatives with tasks and progress tracking
- **Tasks** - Actionable work items within projects with status workflow (TODO → IN_PROGRESS → DONE)
- **Issues** - Bug reports, support requests, and change requests requiring triage

### Can I have subtasks?

Yes! Tasks support parent-child relationships:
```
Project: Q4 Launch
├─ Task: Design new homepage
│  ├─ Subtask: Create wireframes
│  ├─ Subtask: Get stakeholder approval
│  └─ Subtask: Implement designs
└─ Task: Update documentation
```

Create subtasks by tapping "Add Subtask" on a task detail screen.

### Can tasks depend on other tasks?

Yes! Set task dependencies in the task detail screen under "Dependencies". Tasks with unfulfilled dependencies show a "Blocked" badge.

### How is project progress calculated?

```
Progress = (Completed Tasks / Total Tasks) * 100
```

Progress updates automatically when you mark tasks as done.

## Voice Commands

### What voice commands are supported?

**Projects:**
- "create project [name]" - Create new project
- "what's the status of [project name]" - Query project status

**Tasks:**
- "add task to [project name]" - Add task to project
- "mark [task name] as done" - Complete a task
- "what are my tasks" - List your tasks due today

**Issues:**
- "report bug: [description]" - Submit bug report

### How do I activate voice assistant?

**Three Ways:**
1. **Wake Word** - Say the configured wake word (default: "Hey Assistant")
2. **Bluetooth Button** - Press play/pause on your headset
3. **Manual** - Tap microphone icon in the app

### What if voice command doesn't match exactly?

The app uses **fuzzy matching** with Levenshtein distance (max 3 edits):

**Example:**
- You say: "add task to Q4 lanch" (typo)
- App matches: "Q4 Launch" project (1 character difference)
- Command executes successfully

If multiple matches found, app asks for clarification:
- "Which project? You have: 'Q4 Launch', 'Q3 Launch', 'Marketing Launch'."

### How do I report a bug through voice?

Say: **"report bug: [description]"**

Examples:
- "report bug: login button doesn't work on mobile"
- "report bug: app crashes when uploading large images"

Bug submitted to the BUGS queue with MEDIUM severity/impact by default.

### Why aren't my changes syncing?

Common causes:

1. **No network connection** - Check WiFi/mobile data
2. **Backend server offline** - Test connection in Settings → Server Configuration
3. **Invalid authentication token** - Token expires after 7 days, re-authenticate if needed
4. **Maximum retries exceeded** - Check Settings → Sync → Failed Items

**Solution:** Trigger manual sync by pulling down to refresh on any screen.

## Issues & Bugs

### What's the difference between issues and tasks?

- **Issues** - Problems that need triage before becoming actionable (bugs, support requests, change requests)
- **Tasks** - Actionable work items already assigned to projects

**Workflow:** Issue (NEW) → Triage → Convert to Task → Complete

### What is issue triage?

Triage is the process of classifying issues by severity and impact:

**Severity** (technical seriousness):
- CRITICAL - System crash, data loss
- HIGH - Major feature broken
- MEDIUM - Minor feature broken
- LOW - Cosmetic issue

**Impact** (business effect):
- CRITICAL - All users affected
- HIGH - Many users affected
- MEDIUM - Some users affected
- LOW - Few users affected

Severity + Impact determines priority (P1 = most urgent, P4 = lowest priority).

### How do I convert an issue to a task?

1. Open issue detail screen
2. Tap "Convert to Task"
3. Select target project
4. Task created with issue description
5. Issue marked as RESOLVED and linked to task

### What are issue queues?

Issues are organized into three queues:

- **BUGS** - Software defects and errors
- **SUPPORT_REQUESTS** - User help requests and questions
- **CHANGE_REQUESTS** - Feature requests and enhancements

Filter by queue using tabs on the Issues screen.

## Performance

### Why is the app slow to start?

**Possible causes:**

1. **Large database** - 10,000+ items can slow initial load
   - Solution: Archive old projects in Settings
2. **Sync in progress** - Background sync may delay startup
   - Solution: Wait for sync to complete
3. **Device limitations** - Older devices with <2GB RAM
   - Solution: Close other apps

**Target startup time:** <3 seconds (cold start)

### Why is scrolling laggy?

**Possible causes:**

1. **Images not cached** - Re-downloading images on every scroll
   - Solution: Use Coil image caching (automatic)
2. **Too many items** - Rendering 1000+ items at once
   - Solution: Pagination loads 50 items at a time automatically
3. **Debug build** - Debug builds are slower than release
   - Solution: Build release APK for testing

**Target performance:** 60 FPS scrolling

### How do I reduce APK size?

**Current APK size:** ~15MB (debug), ~8MB (release with ProGuard)

**Reduce size:**
1. Enable ProGuard/R8 (automatic in release builds)
2. Remove unused resources: `android { buildTypes { release { shrinkResources true } } }`
3. Use WebP images instead of PNG
4. Enable APK splits: `android { splits { abi { enable true } } }`

### Does the app drain battery?

**Battery usage:**
- **Idle:** ~1-2% per hour (wake word detection off)
- **Active:** ~5-10% per hour (voice assistant in use)
- **Sync:** <1% per sync cycle (every 15 minutes)

**Optimize battery:**
1. Disable wake word detection if not needed (Settings → Voice → Wake Word)
2. Reduce sync frequency (Settings → Sync → Sync Interval)
3. Use power saver mode

## Security & Privacy

### Is my data secure?

**Security measures:**

1. **Encrypted Storage** - EncryptedSharedPreferences for sensitive data
2. **Secure Tokens** - Android Keystore for JWT token storage
3. **HTTPS** - All network traffic encrypted (if backend uses HTTPS)
4. **No Logging** - Sensitive data never logged
5. **Local-First** - Data stored locally, synced to your controlled backend

### What data is stored locally?

**Room Database Contains:**
- Projects, tasks, issues, comments
- User profile (name, email, avatar URL)
- Workspace memberships
- Outbox (pending sync operations)
- Authentication token (encrypted)

**NOT Stored:**
- Passwords (only authentication token)
- Payment information (not applicable)
- Sensitive files (images stored on backend S3)

### What permissions are required?

**Required:**
- `RECORD_AUDIO` - Voice recognition and wake word detection
- `INTERNET` - Communication with backend server
- `ACCESS_NETWORK_STATE` - Detect online/offline status
- `POST_NOTIFICATIONS` - Show sync status and FCM notifications
- `BIND_NOTIFICATION_LISTENER_SERVICE` - Capture incoming notifications (optional)

**Optional:**
- `BLUETOOTH` - Bluetooth headset integration
- `RECEIVE_BOOT_COMPLETED` - Auto-start after device reboot
- `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` - Prevent killing background services

### Can I use the app without Google services?

**Partially.** The app works without Google services but loses some features:

**Works:**
- Project/task/issue management
- Offline sync
- Speech recognition (if alternative TTS engine installed)

**Doesn't Work:**
- Firebase Cloud Messaging (FCM) push notifications
- Google Speech Services TTS (can use alternative like Sherpa-ONNX)

**Alternative:** Build app without Firebase dependency (community fork available).

### How long does my session last?

- **Authentication Token:** 7 days
- **Auto Re-authentication:** Prompted when token expires
- **Background Monitoring:** Checks token validity every 60 seconds
- **Logout:** Manual logout immediately invalidates token

### What happens to my data if I uninstall?

**Local Data:** Deleted from device (Room database removed)
**Server Data:** Remains intact on backend server
**Re-install:** Login again to sync data from server

## Additional Questions

### How do I @ mention someone?

1. Type `@` in a comment field
2. Start typing name or email
3. Select from autocomplete suggestions (max 5 shown)
4. User receives FCM notification when mentioned

### How do I upload images?

1. Tap camera icon in comment input
2. Select image from gallery or take photo
3. Image automatically compressed to <1MB
4. Uploaded to backend S3
5. Image URL saved in comment

### How do I test server connectivity?

Settings → Server Configuration → Test Connection

Shows:
- Reachability (✓/✗)
- Latency (e.g., "123ms")
- Error details if unreachable

### Can I use custom backend URL?

Yes! Set backend URL before authentication:

1. Launch app on login screen
2. Tap "Server URL" field
3. Enter your backend URL (e.g., `http://192.168.1.100:8000`)
4. Tap "Test Connection" (optional but recommended)
5. Enter email and authenticate

**Note:** Localhost URLs blocked in production builds for security. Use IP address instead.

### How do I export my data?

**Current Implementation:** No built-in export

**Workaround:**
1. Use `adb shell` to access database:
   ```bash
   adb pull /data/data/com.daylink.app/databases/voice_assistant_database
   ```
2. Use SQLite browser to view/export data

**Future:** Export to JSON/CSV planned for future release.

### How do I report a problem?

1. **GitHub Issues** - Create issue at github.com/yourusername/daylink/issues
2. **Voice Command** - Say "report bug: [description]"
3. **In-App** - Issues screen → Tap "+" → Submit support request

Include:
- Device model (e.g., "Pixel 5")
- Android version (e.g., "Android 12")
- Steps to reproduce
- Logcat output (if available)

## Summary

The Daylink Android app provides:
- Full offline functionality with automatic sync
- Voice-enabled project management
- Issue tracking with triage workflow
- Server-wins conflict resolution
- Secure local storage with encrypted tokens
- Bluetooth headset support for hands-free operation

For questions not covered here, check the documentation at `/docs/` or create a GitHub issue.
