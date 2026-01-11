#!/bin/bash
#
# TTS Manual Test Script
# Tests Text-to-Speech functionality for notification app filters
#
# Usage: ./test_tts_manual.sh
#
# Prerequisites:
# - Android device connected via USB
# - Voice Assistant app installed
# - Notification listener permission granted
# - Backend services running (python3 scripts/deploy.py local up)

set -e

echo "=================================="
echo "TTS Manual Test Script"
echo "Branch: 039-notifications-filters"
echo "Date: $(date)"
echo "=================================="
echo ""

# Color codes
GREEN='\033[0;32m'
RED='\033[0;31m'
YELLOW='\033[1;33m'
BLUE='\033[0;34m'
NC='\033[0m' # No Color

# Step 1: Check device connection
echo -e "${BLUE}[Step 1]${NC} Checking device connection..."
if ! adb devices | grep -q "device$"; then
    echo -e "${RED}ERROR: No Android device connected${NC}"
    echo "Connect device via USB and enable USB debugging"
    exit 1
fi
echo -e "${GREEN}✓ Device connected${NC}"
echo ""

# Step 2: Check app installation
echo -e "${BLUE}[Step 2]${NC} Checking app installation..."
if ! adb shell pm list packages | grep -q "com.daylink.app"; then
    echo -e "${RED}ERROR: Voice Assistant app not installed${NC}"
    echo "Install app: cd apps/android && ./gradlew installDebug"
    exit 1
fi
echo -e "${GREEN}✓ App installed${NC}"
echo ""

# Step 3: Check notification listener permission
echo -e "${BLUE}[Step 3]${NC} Checking notification listener permission..."
adb shell dumpsys notification | grep -A 20 "Current Notification Listeners" > /tmp/notification_listeners.txt
if grep -q "com.daylink.app" /tmp/notification_listeners.txt; then
    echo -e "${GREEN}✓ Notification listener permission granted${NC}"
else
    echo -e "${YELLOW}⚠ Notification listener permission NOT granted${NC}"
    echo "Grant permission:"
    echo "  Settings → Apps → Special app access → Notification access → Voice Assistant"
    echo ""
    read -p "Press ENTER after granting permission..."
fi
echo ""

# Step 4: Check audio configuration
echo -e "${BLUE}[Step 4]${NC} Checking audio configuration..."
echo "Bluetooth status:"
adb shell settings get global bluetooth_on | grep -q "1" && echo -e "${GREEN}  ✓ Bluetooth enabled${NC}" || echo -e "${YELLOW}  ⚠ Bluetooth disabled${NC}"

echo ""
echo "Audio devices:"
adb shell dumpsys audio | grep -E "Headphone|Bluetooth" | head -5

echo ""

# Step 5: Clear logcat and start monitoring
echo -e "${BLUE}[Step 5]${NC} Setting up log monitoring..."
adb logcat -c
echo -e "${GREEN}✓ Logcat cleared${NC}"
echo ""

# Create log capture function
capture_logs() {
    local app_name=$1
    local log_file=$2

    echo -e "${YELLOW}Waiting 10 seconds for notification processing...${NC}"
    sleep 10

    adb logcat -d | grep -E "NotificationListener|TTS|BackgroundTts|shouldRead|app-enabled-in-any-workspace|AudioRouting" > "$log_file"

    if [ -s "$log_file" ]; then
        echo -e "${GREEN}✓ Logs captured to: $log_file${NC}"
        echo ""
        echo "=== Log Summary ==="

        # Check for TTS trigger
        if grep -q "Starting TTS for notification" "$log_file"; then
            echo -e "${GREEN}✓ TTS TRIGGERED${NC}"
            grep "Starting TTS for notification" "$log_file"
        elif grep -q "TTS skipped" "$log_file"; then
            echo -e "${YELLOW}⚠ TTS SKIPPED${NC}"
            grep "TTS skipped" "$log_file"
        else
            echo -e "${RED}✗ No TTS decision found${NC}"
        fi

        echo ""

        # Check for app filter check
        if grep -q "app-enabled-in-any-workspace" "$log_file"; then
            echo -e "${GREEN}✓ App filter checked${NC}"
            grep "app-enabled-in-any-workspace" "$log_file"
        fi

        echo ""
        echo "Full logs available in: $log_file"
    else
        echo -e "${RED}✗ No logs captured${NC}"
        echo "This likely means no notification was processed"
    fi

    echo ""
}

# Step 6: Test enabled app (Gmail)
echo -e "${BLUE}[Step 6]${NC} Testing ENABLED app (Gmail)..."
echo ""
echo -e "${YELLOW}ACTION REQUIRED:${NC}"
echo "1. Send an email to your Gmail account from another device"
echo "2. OR trigger a Gmail notification in any way"
echo ""
read -p "Press ENTER after sending Gmail notification..."

capture_logs "Gmail" "/tmp/tts_gmail_test.log"

# Step 7: Test disabled app
echo -e "${BLUE}[Step 7]${NC} Testing DISABLED app (e.g., Snapchat, Twitter)..."
echo ""
echo -e "${YELLOW}ACTION REQUIRED:${NC}"
echo "1. Choose an app that is NOT enabled in your app filters"
echo "2. Send a notification from that app"
echo ""
read -p "Enter app name for reference (e.g., Snapchat): " disabled_app_name
read -p "Press ENTER after sending notification from $disabled_app_name..."

adb logcat -c
capture_logs "$disabled_app_name" "/tmp/tts_disabled_test.log"

# Step 8: Check recent notifications
echo -e "${BLUE}[Step 8]${NC} Checking recent notification capture logs..."
echo ""
adb logcat -d | grep "NotificationCapture" | tail -20 > /tmp/notification_capture.log

if [ -s /tmp/notification_capture.log ]; then
    echo "Recent notifications captured:"
    cat /tmp/notification_capture.log
else
    echo -e "${YELLOW}No recent notification capture logs found${NC}"
fi
echo ""

# Step 9: Summary
echo "=================================="
echo "Test Complete"
echo "=================================="
echo ""
echo "Log files created:"
echo "  - /tmp/tts_gmail_test.log (enabled app test)"
echo "  - /tmp/tts_disabled_test.log (disabled app test)"
echo "  - /tmp/notification_capture.log (notification capture logs)"
echo ""
echo "Next steps:"
echo "1. Review log files for TTS decision logic"
echo "2. Verify TTS played for enabled apps"
echo "3. Verify TTS skipped for disabled apps"
echo "4. Check for any errors or unexpected behavior"
echo ""

# Step 10: Display TTS decision criteria
echo "=================================="
echo "TTS Decision Criteria (All must be true)"
echo "=================================="
echo "1. App enabled in ANY workspace (backend API check)"
echo "2. Global TTS setting enabled (default: true)"
echo "3. Audio hardware connected (phone OR headphones)"
echo "4. Backend returns success response with summary"
echo ""

# Optional: Live monitoring
echo -e "${YELLOW}Optional: Live log monitoring${NC}"
echo "Run this command in another terminal to monitor logs in real-time:"
echo ""
echo "  adb logcat | grep -E 'NotificationListener|TTS|BackgroundTts'"
echo ""
