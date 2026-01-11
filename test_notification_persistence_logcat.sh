#!/bin/bash

# Notification Persistence Test Script (Logcat-based)
# Tests that notifications are NOT deleted after syncing with backend
# This version uses logcat for monitoring since sqlite3 is not available on device

set -e

PACKAGE_NAME="com.daylink.app"
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
RED='\033[0;31m'
BLUE='\033[0;34m'
NC='\033[0m' # No Color

echo -e "${BLUE}========================================${NC}"
echo -e "${BLUE}Notification Persistence Test (Logcat)${NC}"
echo -e "${BLUE}========================================${NC}"
echo ""

echo -e "${YELLOW}Note: This test uses logcat monitoring since sqlite3 is not available on device.${NC}"
echo ""

# Function to check if app is running
check_app_running() {
    adb shell dumpsys activity activities | grep -q "${PACKAGE_NAME}"
    return $?
}

echo -e "${YELLOW}Step 1: Verify App is Running${NC}"
echo "----------------------------------------"
if check_app_running; then
    echo -e "${GREEN}✓ App is running${NC}"
else
    echo -e "${RED}✗ App is not running${NC}"
    echo "Please launch the app and make sure you're logged in."
    read -p "Press ENTER after launching the app..."
    if ! check_app_running; then
        echo -e "${RED}App still not detected. Exiting.${NC}"
        exit 1
    fi
    echo -e "${GREEN}✓ App is now running${NC}"
fi

echo -e "\n${YELLOW}Step 2: Clear Logcat and Start Monitoring${NC}"
echo "----------------------------------------"
adb logcat -c
echo "Logcat cleared."
echo ""

echo "Starting background logcat monitoring..."
adb logcat -v time | grep -E "(NotificationDao|NotificationRepository|NotificationSync|deleteAllNotifications|clearAll|insertBatch|notification count)" &
LOGCAT_PID=$!
sleep 2

echo -e "\n${YELLOW}Step 3: Create Test Notifications${NC}"
echo "----------------------------------------"
echo "Please perform the following on your device:"
echo ""
echo "  1. Send yourself 3-5 notifications:"
echo "     - Gmail (send yourself an email)"
echo "     - Telegram/WhatsApp (send yourself a message)"
echo "     - Any other messaging app"
echo ""
echo "  2. Wait 5-10 seconds for notifications to be captured"
echo ""
echo "  3. Open the Daylink app and go to Notifications screen"
echo "     to verify notifications appear in the list"
echo ""
echo "Watch the logs above for messages like:"
echo "  - 'Notification posted: <package_name>'"
echo "  - 'Inserting notification into database'"
echo ""
read -p "Press ENTER after creating notifications and seeing them in the app..."

echo -e "\n${YELLOW}Step 4: Record Initial State${NC}"
echo "----------------------------------------"
echo "Look at the notification list in the app."
echo "Count how many notifications you see."
echo ""
read -p "How many notifications do you see? " INITIAL_COUNT

if [ -z "$INITIAL_COUNT" ] || [ "$INITIAL_COUNT" -eq 0 ]; then
    echo -e "${RED}No notifications detected!${NC}"
    echo "Make sure notifications are being captured."
    echo "Check notification listener permission."
    kill $LOGCAT_PID 2>/dev/null || true
    exit 1
fi

echo -e "Recorded initial count: ${GREEN}${INITIAL_COUNT}${NC}"

echo -e "\n${YELLOW}Step 5: Trigger Sync${NC}"
echo "----------------------------------------"
echo "Now we will trigger a sync to test if notifications are deleted."
echo ""
echo "Please perform ONE of the following:"
echo ""
echo "  Option A: Pull down to refresh in the Notifications screen"
echo "  Option B: Wait 30 seconds for automatic background sync"
echo ""
echo "Watch the logs for:"
echo "  ${GREEN}✓ 'Starting notification sync'${NC} - Normal"
echo "  ${GREEN}✓ 'insertBatch'${NC} - Normal (syncing from backend)"
echo "  ${GREEN}✓ 'Sync completed successfully'${NC} - Normal"
echo ""
echo "  ${RED}✗ 'deleteAllNotifications'${NC} - BUG!"
echo "  ${RED}✗ 'clearAll'${NC} - BUG!"
echo "  ${RED}✗ 'Scheduling notification deletion'${NC} - BUG!"
echo ""
echo "Monitoring for 45 seconds..."

# Monitor for 45 seconds
sleep 45

echo -e "\n${YELLOW}Step 6: Verify Notifications Still Exist${NC}"
echo "----------------------------------------"
echo "Go back to the Notifications screen in the app."
echo "Count how many notifications you see now."
echo ""
read -p "How many notifications do you see now? " AFTER_SYNC_COUNT

echo -e "\n${YELLOW}Step 7: Test Results${NC}"
echo "========================================"

if [ -z "$AFTER_SYNC_COUNT" ]; then
    echo -e "${YELLOW}⚠️  No count provided${NC}"
    kill $LOGCAT_PID 2>/dev/null || true
    exit 1
fi

if [ "$AFTER_SYNC_COUNT" -lt "$INITIAL_COUNT" ]; then
    DELETED_COUNT=$((INITIAL_COUNT - AFTER_SYNC_COUNT))
    echo -e "${RED}❌ TEST FAILED!${NC}"
    echo -e "Notifications were DELETED during sync!"
    echo -e "Notifications before sync: ${GREEN}${INITIAL_COUNT}${NC}"
    echo -e "Notifications after sync:  ${RED}${AFTER_SYNC_COUNT}${NC}"
    echo -e "Deleted notifications:     ${RED}${DELETED_COUNT}${NC}"
    echo ""
    echo "This indicates the bug is still present."
    echo ""
    echo "Check the logs above for:"
    echo "  - 'deleteAllNotifications' calls"
    echo "  - 'clearAll' calls"
    echo "  - 'Scheduling notification deletion'"
    RESULT=1
elif [ "$AFTER_SYNC_COUNT" -eq "$INITIAL_COUNT" ]; then
    echo -e "${GREEN}✅ TEST PASSED!${NC}"
    echo -e "Notifications persisted correctly!"
    echo -e "Notifications before sync: ${GREEN}${INITIAL_COUNT}${NC}"
    echo -e "Notifications after sync:  ${GREEN}${AFTER_SYNC_COUNT}${NC}"
    echo ""
    echo "The fix is working correctly."
    RESULT=0
else
    echo -e "${BLUE}ℹ️  UNEXPECTED RESULT${NC}"
    echo -e "Notification count increased during sync."
    echo -e "Notifications before sync: ${GREEN}${INITIAL_COUNT}${NC}"
    echo -e "Notifications after sync:  ${GREEN}${AFTER_SYNC_COUNT}${NC}"
    echo ""
    echo "This might be due to new notifications arriving during the test."
    echo "As long as count didn't decrease, the fix is working."
    RESULT=0
fi

# Stop logcat monitoring
kill $LOGCAT_PID 2>/dev/null || true

echo -e "\n${YELLOW}Additional Checks${NC}"
echo "========================================"
echo "Review the logs above for any suspicious patterns."
echo ""
echo "If you see any of these, the bug might still be present:"
echo "  - deleteAllNotifications"
echo "  - clearAll (during sync)"
echo "  - Scheduling notification deletion"
echo ""

echo -e "\n${YELLOW}Manual Verification${NC}"
echo "========================================"
echo "To further verify:"
echo ""
echo "1. Do another sync (pull to refresh)"
echo "2. Count notifications again"
echo "3. They should still be ${INITIAL_COUNT} (or more if new ones arrived)"
echo ""
echo "4. Try creating a few more notifications"
echo "5. Sync again"
echo "6. All notifications should persist"
echo ""

echo -e "\n${BLUE}========================================${NC}"
echo -e "${BLUE}Test Complete${NC}"
echo -e "${BLUE}========================================${NC}"

exit $RESULT
