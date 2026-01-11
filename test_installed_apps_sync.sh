#!/bin/bash
# test_installed_apps_sync.sh - Automated test for installed apps sync
# Usage: ./test_installed_apps_sync.sh

set -e

echo "========================================="
echo "Installed Apps Sync Test"
echo "========================================="
echo ""

# Colors for output
GREEN='\033[0;32m'
RED='\033[0;31m'
YELLOW='\033[1;33m'
NC='\033[0m' # No Color

# Check if device is connected
echo -e "${YELLOW}[1/7] Checking device connection...${NC}"
DEVICE=$(adb devices | grep -w "device" | awk '{print $1}')
if [ -z "$DEVICE" ]; then
    echo -e "${RED}❌ No device connected. Please connect your Android device and enable USB debugging.${NC}"
    exit 1
fi
echo -e "${GREEN}✅ Device connected: $DEVICE${NC}"
echo ""

# Check if app is installed
echo -e "${YELLOW}[2/7] Checking if Daylink app is installed...${NC}"
if adb shell pm list packages | grep -q "com.daylink.app"; then
    echo -e "${GREEN}✅ Daylink app is installed${NC}"
else
    echo -e "${RED}❌ Daylink app is not installed. Run './gradlew installDebug' first.${NC}"
    exit 1
fi
echo ""

# Clear logcat
echo -e "${YELLOW}[3/7] Clearing logcat buffer...${NC}"
adb logcat -c
echo -e "${GREEN}✅ Logcat cleared${NC}"
echo ""

# Restart app
echo -e "${YELLOW}[4/7] Restarting Daylink app...${NC}"
adb shell am force-stop com.daylink.app
sleep 1
adb shell am start -n com.daylink.app/.MainActivity
echo -e "${GREEN}✅ App restarted${NC}"
echo ""

# Monitor logs
echo -e "${YELLOW}[5/7] Monitoring installed apps sync...${NC}"
echo "Waiting for sync to start (max 60 seconds)..."
echo ""

# Start logcat monitoring in background
adb logcat | grep -iE "(InstalledApps|AppMetadata|syncInstalledApps)" > /tmp/daylink_sync_logs.txt 2>&1 &
LOGCAT_PID=$!

# Wait for sync to start (max 60 seconds)
TIMEOUT=60
ELAPSED=0
SYNC_STARTED=false

while [ $ELAPSED -lt $TIMEOUT ]; do
    # Check if worker started
    if grep -q "InstalledAppsSyncWorker.doWork() STARTED" /tmp/daylink_sync_logs.txt 2>/dev/null; then
        SYNC_STARTED=true
        echo -e "${GREEN}✅ Installed apps sync started!${NC}"
        break
    fi

    # Check if sync was enqueued
    if grep -q "Enqueued installed apps sync" /tmp/daylink_sync_logs.txt 2>/dev/null; then
        echo -e "${GREEN}✅ Sync enqueued, waiting for worker to start...${NC}"
    fi

    sleep 1
    ELAPSED=$((ELAPSED + 1))

    # Show progress
    if [ $((ELAPSED % 10)) -eq 0 ]; then
        echo "Still waiting... (${ELAPSED}s elapsed)"
    fi
done

if [ "$SYNC_STARTED" = false ]; then
    echo -e "${RED}❌ Sync did not start within ${TIMEOUT} seconds${NC}"
    echo ""
    echo "Recent logs:"
    tail -20 /tmp/daylink_sync_logs.txt
    kill $LOGCAT_PID 2>/dev/null
    exit 1
fi

# Wait for sync to complete (max 30 seconds)
echo ""
echo -e "${YELLOW}[6/7] Waiting for sync to complete...${NC}"
TIMEOUT=30
ELAPSED=0
SYNC_COMPLETED=false

while [ $ELAPSED -lt $TIMEOUT ]; do
    # Check if sync completed
    if grep -q "Synced .* apps in .*ms" /tmp/daylink_sync_logs.txt 2>/dev/null; then
        SYNC_COMPLETED=true
        echo -e "${GREEN}✅ Installed apps sync completed!${NC}"
        break
    fi

    # Check for errors
    if grep -q "Failed to sync installed apps" /tmp/daylink_sync_logs.txt 2>/dev/null; then
        echo -e "${RED}❌ Sync failed!${NC}"
        break
    fi

    sleep 1
    ELAPSED=$((ELAPSED + 1))
done

# Kill logcat monitoring
kill $LOGCAT_PID 2>/dev/null

echo ""
echo -e "${YELLOW}[7/7] Test Results${NC}"
echo "========================================="
echo ""

# Extract key metrics from logs
TOTAL_PACKAGES=$(grep "Found .* total installed packages" /tmp/daylink_sync_logs.txt | tail -1 | sed -E 's/.*Found ([0-9]+) total.*/\1/')
APPS_EXTRACTED=$(grep "Extracted .* apps in .*ms" /tmp/daylink_sync_logs.txt | tail -1 | sed -E 's/.*Extracted ([0-9]+) apps.*/\1/')
APPS_SYNCED=$(grep "Synced .* apps in .*ms" /tmp/daylink_sync_logs.txt | tail -1 | sed -E 's/.*Synced ([0-9]+) apps.*/\1/')
CRITICAL_APPS=$(grep "CRITICAL: Found messaging app" /tmp/daylink_sync_logs.txt | wc -l)

echo "Metrics:"
echo "  Total packages detected:  ${TOTAL_PACKAGES:-N/A}"
echo "  Apps extracted:           ${APPS_EXTRACTED:-N/A}"
echo "  Apps synced to backend:   ${APPS_SYNCED:-N/A}"
echo "  Critical messaging apps:  ${CRITICAL_APPS:-0}"
echo ""

# Check for issues
ISSUES=0

if [ -z "$TOTAL_PACKAGES" ]; then
    echo -e "${RED}⚠️  Package detection did not run${NC}"
    ISSUES=$((ISSUES + 1))
elif [ "$TOTAL_PACKAGES" -lt 50 ]; then
    echo -e "${YELLOW}⚠️  Low package count (expected 200-400)${NC}"
    ISSUES=$((ISSUES + 1))
fi

if [ -z "$APPS_EXTRACTED" ]; then
    echo -e "${RED}⚠️  App extraction did not complete${NC}"
    ISSUES=$((ISSUES + 1))
elif [ "$APPS_EXTRACTED" -ne "$TOTAL_PACKAGES" ]; then
    echo -e "${YELLOW}⚠️  Not all packages were extracted${NC}"
    ISSUES=$((ISSUES + 1))
fi

if [ -z "$APPS_SYNCED" ]; then
    echo -e "${RED}⚠️  Backend sync did not complete${NC}"
    ISSUES=$((ISSUES + 1))
fi

if [ "$CRITICAL_APPS" -eq 0 ]; then
    echo -e "${YELLOW}⚠️  No critical messaging apps detected${NC}"
    ISSUES=$((ISSUES + 1))
fi

if grep -q "Exceeded maximum retry attempts" /tmp/daylink_sync_logs.txt 2>/dev/null; then
    echo -e "${RED}⚠️  Max retries exceeded${NC}"
    ISSUES=$((ISSUES + 1))
fi

if grep -q "No workspace ID available" /tmp/daylink_sync_logs.txt 2>/dev/null; then
    echo -e "${RED}⚠️  Workspace ID missing${NC}"
    ISSUES=$((ISSUES + 1))
fi

echo ""
echo "========================================="
if [ $ISSUES -eq 0 ]; then
    echo -e "${GREEN}✅ ALL TESTS PASSED!${NC}"
    echo ""
    echo "Next steps:"
    echo "  1. Verify backend received the apps (check API)"
    echo "  2. Test notification filtering with synced apps"
    echo "  3. Create pull request with test results"
else
    echo -e "${RED}❌ $ISSUES ISSUE(S) DETECTED${NC}"
    echo ""
    echo "Review full logs:"
    echo "  cat /tmp/daylink_sync_logs.txt"
    echo ""
    echo "Debug steps:"
    echo "  1. Check workspace sync completed"
    echo "  2. Verify device registration succeeded"
    echo "  3. Check network connectivity"
    echo "  4. Review backend logs for errors"
fi
echo "========================================="
echo ""

# Save full logs
cp /tmp/daylink_sync_logs.txt ./installed_apps_sync_test_results.txt
echo "Full logs saved to: ./installed_apps_sync_test_results.txt"
echo ""

exit $ISSUES
