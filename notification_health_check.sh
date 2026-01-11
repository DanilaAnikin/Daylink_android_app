#!/bin/bash

# Notification System Health Check
# Quick verification that notification system is working
# Usage: ./notification_health_check.sh

set -e

# Colors
RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
BLUE='\033[0;34m'
NC='\033[0m'

PACKAGE_NAME="com.daylink.app"
DB_PATH="/data/data/${PACKAGE_NAME}/databases/voice_assistant.db"

echo -e "${BLUE}========================================${NC}"
echo -e "${BLUE}Notification System Health Check${NC}"
echo -e "${BLUE}========================================${NC}"
echo ""

# Check 1: Device connected
echo -n "Device connection: "
if adb devices | grep -q "device$"; then
    echo -e "${GREEN}✓ Connected${NC}"
else
    echo -e "${RED}✗ No device${NC}"
    exit 1
fi

# Check 2: App installed
echo -n "App installed: "
if adb shell pm list packages | grep -q "${PACKAGE_NAME}"; then
    echo -e "${GREEN}✓ Installed${NC}"
else
    echo -e "${RED}✗ Not installed${NC}"
    exit 1
fi

# Check 3: Database accessible
echo -n "Database access: "
if adb shell "run-as ${PACKAGE_NAME} ls ${DB_PATH}" &>/dev/null; then
    echo -e "${GREEN}✓ Accessible${NC}"
else
    echo -e "${RED}✗ Cannot access${NC}"
    exit 1
fi

# Check 4: Notification listener enabled
echo -n "Notification listener: "
if adb shell dumpsys notification | grep -q "NotificationListenerService"; then
    echo -e "${GREEN}✓ Enabled${NC}"
else
    echo -e "${YELLOW}⚠ Not enabled or not running${NC}"
fi

# Check 5: Database schema
echo -n "Database schema: "
schema=$(adb shell "run-as ${PACKAGE_NAME} sqlite3 ${DB_PATH} '.schema notifications'" 2>&1)
if echo "$schema" | grep -q "created_at"; then
    echo -e "${GREEN}✓ Valid${NC}"
else
    echo -e "${RED}✗ Schema issues${NC}"
    echo "$schema"
fi

# Check 6: Notification count
echo -n "Notifications in DB: "
count=$(adb shell "run-as ${PACKAGE_NAME} sqlite3 ${DB_PATH} 'SELECT COUNT(*) FROM notifications;'" 2>&1 | tr -d '[:space:]')
if [ "$count" -ge 0 ] 2>/dev/null; then
    echo -e "${GREEN}${count}${NC}"
else
    echo -e "${RED}✗ Query failed${NC}"
fi

# Check 7: Recent notification timestamps
echo ""
echo "Recent notification timestamps:"
adb shell "run-as ${PACKAGE_NAME} sqlite3 ${DB_PATH} 'SELECT id, title, created_at, updated_at FROM notifications ORDER BY created_at DESC LIMIT 3;'" 2>&1 | while IFS='|' read -r id title created updated; do
    if [ ! -z "$id" ]; then
        echo "  ID: $id"
        echo "  Title: $title"
        echo "  Created: $created"
        echo "  Updated: $updated"
        echo ""
    fi
done

# Check 8: Backend connectivity
echo -n "Backend database: "
if docker ps | grep -q "daylink-postgresql"; then
    backend_count=$(docker exec daylink-postgresql psql -U daylink -d daylink -t -c "SELECT COUNT(*) FROM notifications;" 2>&1 | tr -d ' ')
    if [ ! -z "$backend_count" ] && [ "$backend_count" -ge 0 ] 2>/dev/null; then
        echo -e "${GREEN}✓ Reachable (${backend_count} notifications)${NC}"
    else
        echo -e "${YELLOW}⚠ Reachable but query failed${NC}"
    fi
else
    echo -e "${YELLOW}⚠ Container not running${NC}"
fi

# Check 9: Recent errors in logcat
echo ""
echo "Recent notification errors (last 100 lines):"
adb logcat -d -v time NotificationRepository:E NotificationListenerService:E NotificationEntity:E NotificationDao:E *:S | tail -5
if [ $? -eq 0 ]; then
    error_count=$(adb logcat -d -v time NotificationRepository:E NotificationListenerService:E NotificationEntity:E NotificationDao:E *:S | wc -l)
    if [ "$error_count" -eq 0 ]; then
        echo -e "${GREEN}✓ No recent errors${NC}"
    else
        echo -e "${YELLOW}⚠ Found ${error_count} error lines${NC}"
    fi
fi

echo ""
echo -e "${BLUE}========================================${NC}"
echo -e "${BLUE}Health Check Complete${NC}"
echo -e "${BLUE}========================================${NC}"
