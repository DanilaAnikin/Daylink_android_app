#!/bin/bash

# Notification Fix Verification Script
# Verifies that the transaction visibility fix is working correctly
#
# This script:
# 1. Clears logcat
# 2. Triggers a test notification (if possible)
# 3. Monitors for save and query events
# 4. Verifies that Flow queries return data
# 5. Generates a test report

echo "=================================================="
echo "Transaction Visibility Fix Verification"
echo "=================================================="
echo ""

# Colors
GREEN='\033[0;32m'
RED='\033[0;31m'
YELLOW='\033[1;33m'
BLUE='\033[0;34m'
NC='\033[0m'

# Test results
SAVE_SUCCESS=0
FLOW_EMISSION=0
ENTITY_COUNT=0
VIEWMODEL_UPDATE=0

# Clear logcat and start monitoring
echo -e "${BLUE}Clearing logcat...${NC}"
adb logcat -c

echo -e "${BLUE}Starting 30-second monitoring window...${NC}"
echo -e "${YELLOW}Please trigger a test notification now!${NC}"
echo ""

# Capture 30 seconds of logs
LOGFILE="/tmp/notification_test_$(date +%s).log"
timeout 30 adb logcat -v time \
    NotificationListener:D \
    NotificationRepoImpl:D \
    NotificationListViewModel:D \
    *:S > "$LOGFILE" 2>&1

echo ""
echo "=================================================="
echo "TEST RESULTS"
echo "=================================================="
echo ""

# Analyze logs
if grep -q "saved notification" "$LOGFILE"; then
    SAVE_SUCCESS=1
    echo -e "${GREEN}✓ Notification saved successfully${NC}"
    grep "saved notification" "$LOGFILE" | head -1
else
    echo -e "${RED}✗ No notification save detected${NC}"
fi
echo ""

if grep -q "DAO FLOW EMISSION" "$LOGFILE"; then
    FLOW_EMISSION=1
    echo -e "${GREEN}✓ DAO Flow emission detected${NC}"

    # Extract entity count
    ENTITY_COUNT=$(grep "Entity count:" "$LOGFILE" | tail -1 | sed 's/.*Entity count: \([0-9]*\).*/\1/')
    if [ -n "$ENTITY_COUNT" ] && [ "$ENTITY_COUNT" -gt 0 ]; then
        echo -e "${GREEN}✓ Entity count: $ENTITY_COUNT (GOOD - Data returned!)${NC}"
    else
        echo -e "${RED}✗ Entity count: 0 (BUG - No data returned!)${NC}"
    fi
else
    echo -e "${RED}✗ No DAO Flow emission detected${NC}"
fi
echo ""

if grep -q "_notifications.value updated" "$LOGFILE"; then
    VIEWMODEL_UPDATE=1
    NOTIFICATION_COUNT=$(grep "_notifications.value updated" "$LOGFILE" | tail -1 | sed 's/.*updated with \([0-9]*\) items.*/\1/')
    echo -e "${GREEN}✓ ViewModel updated with $NOTIFICATION_COUNT items${NC}"
else
    echo -e "${RED}✗ No ViewModel update detected${NC}"
fi
echo ""

# Final verdict
echo "=================================================="
echo "VERDICT"
echo "=================================================="
echo ""

if [ "$SAVE_SUCCESS" -eq 1 ] && [ "$FLOW_EMISSION" -eq 1 ] && [ -n "$ENTITY_COUNT" ] && [ "$ENTITY_COUNT" -gt 0 ] && [ "$VIEWMODEL_UPDATE" -eq 1 ]; then
    echo -e "${GREEN}✓✓✓ FIX VERIFIED - Transaction visibility working correctly!${NC}"
    echo ""
    echo "Summary:"
    echo "- Notification saved to database: YES"
    echo "- Flow query triggered: YES"
    echo "- Data returned by query: YES ($ENTITY_COUNT entities)"
    echo "- ViewModel received data: YES ($NOTIFICATION_COUNT items)"
    EXIT_CODE=0
else
    echo -e "${RED}✗✗✗ FIX NOT WORKING - Transaction visibility issue persists${NC}"
    echo ""
    echo "Summary:"
    echo "- Notification saved to database: $([ "$SAVE_SUCCESS" -eq 1 ] && echo 'YES' || echo 'NO')"
    echo "- Flow query triggered: $([ "$FLOW_EMISSION" -eq 1 ] && echo 'YES' || echo 'NO')"
    echo "- Data returned by query: $([ -n "$ENTITY_COUNT" ] && [ "$ENTITY_COUNT" -gt 0 ] && echo "YES ($ENTITY_COUNT entities)" || echo 'NO (0 entities)')"
    echo "- ViewModel received data: $([ "$VIEWMODEL_UPDATE" -eq 1 ] && echo 'YES' || echo 'NO')"
    EXIT_CODE=1
fi
echo ""

echo "=================================================="
echo "Full log saved to: $LOGFILE"
echo "=================================================="

exit $EXIT_CODE
