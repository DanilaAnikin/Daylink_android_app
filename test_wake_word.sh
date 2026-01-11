#!/bin/bash

# Test script to verify wake word behavior
echo "=== Wake Word Behavior Test ==="
echo ""

# Check if device is connected
if ! adb devices | grep -q "device$"; then
    echo "❌ No Android device connected. Please connect your device and try again."
    exit 1
fi

echo "📱 Device connected"
echo ""

echo "🔧 Installing updated APK..."
adb install -r ./app/build/outputs/apk/debug/app-debug.apk

echo ""
echo "🧪 Testing new features:"
echo ""
echo "📐 Voice Settings (Compact UI):"
echo "1. Open the app and go to Settings"
echo "2. Notice the compact 'Voice Settings' section (smaller than before)"
echo "3. Test TTS toggle and voice speed slider"
echo ""
echo "🎨 Immediate Color Theme:"
echo "4. In Settings, scroll to 'Main Color Theme'"  
echo "5. Click any color - theme should change IMMEDIATELY"
echo "6. Try different colors - each click applies instantly"
echo ""
echo "🔊 Wake Word Behavior:"
echo "7. Select 'Wake Word' activation method"
echo "8. Set a custom wake word (e.g., 'hey assistant')"
echo "9. Go back and minimize the app"
echo "10. You should see a notification: 'Listening for [your wake word]'"
echo "11. Say your wake word - the app should open"
echo "12. When app is open, the notification should disappear"
echo ""

echo "📋 To monitor logs, run:"
echo "adb logcat | grep -E '(MainActivity|HotwordDetector|WakeWordService)'"
echo ""

echo "✅ APK installed successfully! Test the wake word behavior manually."