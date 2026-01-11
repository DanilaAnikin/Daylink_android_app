#!/bin/bash

# Notification Sync Monitoring Script
# Tests the transaction visibility fix for Android notifications
#
# Purpose: Monitor notification save and Flow query emission to verify
# that Room Flow queries return data after notifications are saved

echo "=================================================="
echo "Android Notification Sync Monitor"
echo "Testing Transaction Visibility Fix"
echo "=================================================="
echo ""

# Colors for output
GREEN='\033[0;32m'
RED='\033[0;31m'
YELLOW='\033[1;33m'
BLUE='\033[0;34m'
NC='\033[0m' # No Color

# Clear logcat
echo -e "${BLUE}[1/4] Clearing logcat...${NC}"
adb logcat -c
echo -e "${GREEN}✓ Logcat cleared${NC}"
echo ""

# Check if app is installed
echo -e "${BLUE}[2/4] Checking app installation...${NC}"
APP_INSTALLED=$(adb shell pm list packages | grep com.daylink.app)
if [ -z "$APP_INSTALLED" ]; then
    echo -e "${RED}✗ App not installed. Please install first.${NC}"
    exit 1
fi
echo -e "${GREEN}✓ App installed${NC}"
echo ""

# Monitor notification activity
echo -e "${BLUE}[3/4] Monitoring notification activity...${NC}"
echo -e "${YELLOW}Waiting for notifications to be saved and queried...${NC}"
echo -e "${YELLOW}Press Ctrl+C to stop monitoring${NC}"
echo ""
echo "=================================================="
echo "KEY INDICATORS TO WATCH:"
echo "=================================================="
echo "1. 'Successfully saved notification X' - Backend API save success"
echo "2. 'DAO FLOW EMISSION' - Room Flow query triggered"
echo "3. 'Entity count: X' - Number of entities returned by query"
echo "4. '_notifications.value updated with X items' - ViewModel received data"
echo ""
echo "EXPECTED BEHAVIOR (After Fix):"
echo "- Entity count should be > 0"
echo "- ViewModel should receive notifications"
echo ""
echo "CURRENT BUG (Before Fix):"
echo "- Entity count = 0 (no local data)"
echo "- ViewModel receives empty list"
echo ""
echo "=================================================="
echo "LIVE LOGCAT OUTPUT:"
echo "=================================================="
echo ""

# Monitor specific log tags with detailed filtering
adb logcat -v time \
    NotificationListener:D \
    NotificationRepoImpl:D \
    NotificationListViewModel:D \
    NotificationDao:D \
    NotificationWebSocketService:D \
    FcmNotificationService:D \
    *:S | \
    grep -E "(saved notification|DAO FLOW|Entity count|_notifications.value|Successfully saved|OBSERVE NOTIFICATIONS)"

echo ""
echo -e "${BLUE}[4/4] Monitoring stopped${NC}"
