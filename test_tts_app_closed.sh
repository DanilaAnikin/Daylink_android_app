#!/bin/bash

# Test TTS when app is closed
# Usage: ./test_tts_app_closed.sh

set -e

echo "=========================================="
echo "TTS App Closed Fix - Test Script"
echo "=========================================="
echo ""

# Check if device is connected
if ! adb devices | grep -q "device$"; then
    echo "❌ ERROR: No Android device connected"
    echo "Please connect a device and try again"
    exit 1
fi

echo "✅ Android device connected"
echo ""

# Build and install APK
echo "🔨 Building APK..."
./gradlew :app:assembleProductionDebug -q

echo "📦 Installing APK..."
adb install -r app/build/outputs/apk/production/debug/app-production-debug.apk

echo "✅ APK installed"
echo ""

# Enable notification listener permission (if not already enabled)
echo "⚙️  Checking Notification Listener permission..."
ENABLED_LISTENERS=$(adb shell settings get secure enabled_notification_listeners)
if [[ "$ENABLED_LISTENERS" == *"com.daylink.app"* ]]; then
    echo "✅ Notification Listener permission already granted"
else
    echo "⚠️  Notification Listener permission NOT granted"
    echo "Please grant permission manually:"
    echo "Settings → Apps → Daylink → Notifications → Notification Access → Enable"
    echo ""
    echo "Press Enter when done..."
    read -r
fi

echo ""
echo "=========================================="
echo "Manual Test Instructions"
echo "=========================================="
echo ""
echo "1. ✅ Enable TTS in Daylink app settings"
echo "2. ✅ Enable at least one app in Notification Filters (e.g., Gmail)"
echo "3. ✅ Close Daylink app completely (swipe away from recent apps)"
echo "4. ✅ Send a test notification from enabled app (e.g., send yourself an email)"
echo "5. ✅ Verify TTS plays the notification message"
echo ""
echo "=========================================="
echo "Monitoring Logs..."
echo "=========================================="
echo ""
echo "Watching for TTS trigger events (Ctrl+C to stop):"
echo ""

# Monitor logs for TTS trigger
adb logcat -c
adb logcat -s NotificationListenerService:D BackgroundTtsService:D NotificationFilterCache:D | grep -E "(Captured notification|Starting TTS|TTS skipped|Filter cache|onStartCommand|Text to speak|selected as primary)"
