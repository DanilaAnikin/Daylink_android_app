#!/bin/bash

# Notification Persistence Test Script
# Tests that notifications are NOT deleted after syncing with backend
# This verifies the fix for the notification deletion bug

set -e

PACKAGE_NAME="com.daylink.app"
DB_PATH="/data/data/${PACKAGE_NAME}/databases/voice_assistant_database"
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
RED='\033[0;31m'
BLUE='\033[0;34m'
NC='\033[0m' # No Color

echo -e "${BLUE}========================================${NC}"
echo -e "${BLUE}Notification Persistence Test${NC}"
echo -e "${BLUE}========================================${NC}"
echo ""

# Function to count notifications in database
count_notifications() {
    local count=$(adb shell "run-as ${PACKAGE_NAME} sqlite3 ${DB_PATH} 'SELECT COUNT(*) FROM notification_entities;'" 2>/dev/null | tr -d '\r')
    echo "$count"
}

# Function to show recent notifications
show_notifications() {
    echo -e "\n${YELLOW}Current notifications in database:${NC}"
    adb shell "run-as ${PACKAGE_NAME} sqlite3 ${DB_PATH} 'SELECT id, title, package_name, posted_time FROM notification_entities ORDER BY posted_time DESC LIMIT 10;'" 2>/dev/null || echo "No notifications found"
}

echo -e "${YELLOW}Step 1: Initial State Check${NC}"
echo "----------------------------------------"
echo "Make sure the app is running and logged in"
echo "Checking current notification count..."
INITIAL_COUNT=$(count_notifications)
echo -e "Initial notification count: ${GREEN}${INITIAL_COUNT}${NC}"
show_notifications

echo -e "\n${YELLOW}Step 2: Create Test Notifications${NC}"
echo "----------------------------------------"
echo "Now we will create test notifications from your phone."
echo ""
echo "Please perform the following actions on your device:"
echo "  1. Send yourself a few messages (Gmail, Telegram, WhatsApp, etc.)"
echo "  2. Wait 5-10 seconds for notifications to be captured"
echo "  3. Press ENTER when done"
read -p "Press ENTER after creating notifications..."

echo ""
echo "Checking notification count after creation..."
AFTER_CREATE_COUNT=$(count_notifications)
NEW_NOTIFICATIONS=$((AFTER_CREATE_COUNT - INITIAL_COUNT))
echo -e "New notifications created: ${GREEN}${NEW_NOTIFICATIONS}${NC}"
echo -e "Total notifications: ${GREEN}${AFTER_CREATE_COUNT}${NC}"
show_notifications

if [ "$NEW_NOTIFICATIONS" -eq 0 ]; then
    echo -e "${RED}WARNING: No new notifications detected!${NC}"
    echo "Make sure notifications are being captured by the app."
    echo "Check if notification listener permission is granted."
    exit 1
fi

echo -e "\n${YELLOW}Step 3: Monitor Logs During Sync${NC}"
echo "----------------------------------------"
echo "Starting logcat monitoring in the background..."
echo "Watching for sync activity and deletion patterns..."
echo ""

# Start logcat monitoring in background
adb logcat -c
adb logcat | grep -E "(NotificationSync|NotificationRepository|deleteAllNotifications|clearAll|WorkerScheduler)" &
LOGCAT_PID=$!

# Give logcat time to start
sleep 2

echo -e "${BLUE}Triggering notification sync...${NC}"
echo "This will happen automatically, but you can also:"
echo "  - Pull down to refresh in the Notifications screen"
echo "  - Or wait for the automatic sync (runs periodically)"
echo ""
echo "Monitoring for 30 seconds..."
echo "Watch for these log patterns:"
echo "  - 'Syncing notifications' = sync starting"
echo "  - 'deleteAllNotifications' or 'clearAll' = BUG DETECTED"
echo "  - 'Sync completed' = sync finished"
echo ""

# Wait and watch
sleep 30

# Stop logcat
kill $LOGCAT_PID 2>/dev/null || true

echo -e "\n${YELLOW}Step 4: Verify Notifications Still Exist${NC}"
echo "----------------------------------------"
echo "Checking notification count after sync..."
AFTER_SYNC_COUNT=$(count_notifications)
echo -e "Notification count after sync: ${GREEN}${AFTER_SYNC_COUNT}${NC}"
show_notifications

echo -e "\n${YELLOW}Step 5: Test Results${NC}"
echo "========================================"

if [ "$AFTER_SYNC_COUNT" -lt "$AFTER_CREATE_COUNT" ]; then
    DELETED_COUNT=$((AFTER_CREATE_COUNT - AFTER_SYNC_COUNT))
    echo -e "${RED}❌ TEST FAILED!${NC}"
    echo -e "Notifications were DELETED during sync!"
    echo -e "Notifications before sync: ${GREEN}${AFTER_CREATE_COUNT}${NC}"
    echo -e "Notifications after sync:  ${RED}${AFTER_SYNC_COUNT}${NC}"
    echo -e "Deleted notifications:     ${RED}${DELETED_COUNT}${NC}"
    echo ""
    echo "This indicates the bug is still present."
    exit 1
elif [ "$AFTER_SYNC_COUNT" -eq "$AFTER_CREATE_COUNT" ]; then
    echo -e "${GREEN}✅ TEST PASSED!${NC}"
    echo -e "Notifications persisted correctly!"
    echo -e "Notifications before sync: ${GREEN}${AFTER_CREATE_COUNT}${NC}"
    echo -e "Notifications after sync:  ${GREEN}${AFTER_SYNC_COUNT}${NC}"
    echo ""
    echo "The fix is working correctly."
else
    echo -e "${BLUE}ℹ️  UNEXPECTED RESULT${NC}"
    echo -e "Notification count increased during sync."
    echo -e "Notifications before sync: ${GREEN}${AFTER_CREATE_COUNT}${NC}"
    echo -e "Notifications after sync:  ${GREEN}${AFTER_SYNC_COUNT}${NC}"
    echo ""
    echo "This might be due to new notifications arriving during the test."
fi

echo -e "\n${YELLOW}Additional Verification${NC}"
echo "========================================"
echo "To manually verify, you can:"
echo "  1. Open the app and go to Notifications screen"
echo "  2. Pull down to refresh"
echo "  3. Verify all notifications are still visible"
echo ""
echo "Database query command:"
echo "  adb shell \"run-as ${PACKAGE_NAME} sqlite3 ${DB_PATH} 'SELECT COUNT(*) FROM notification_entities;'\""
echo ""
echo "View all notifications:"
echo "  adb shell \"run-as ${PACKAGE_NAME} sqlite3 ${DB_PATH} 'SELECT * FROM notification_entities;'\""
echo ""
echo -e "${BLUE}========================================${NC}"
echo -e "${BLUE}Test Complete${NC}"
echo -e "${BLUE}========================================${NC}"
