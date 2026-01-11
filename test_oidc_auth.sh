#!/bin/bash
# Automated OIDC Authentication Test for Android
# Tests the complete auth flow and captures detailed logs

set -e

RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
NC='\033[0m' # No Color

echo -e "${GREEN}=== Android OIDC Authentication Test ===${NC}"
echo ""

# Configuration
PACKAGE="com.daylink.app"
ACTIVITY=".MainActivity"
LOG_FILE="/tmp/daylink_auth_test_$(date +%Y%m%d_%H%M%S).log"

echo "Test Configuration:"
echo "  Package: $PACKAGE"
echo "  Log File: $LOG_FILE"
echo ""

# Step 1: Clear logs
echo -e "${YELLOW}Step 1:${NC} Clearing Android logs..."
adb logcat -c
sleep 1

# Step 2: Kill existing app instance
echo -e "${YELLOW}Step 2:${NC} Stopping existing app instance..."
adb shell am force-stop $PACKAGE
sleep 2

# Step 3: Start logcat monitoring
echo -e "${YELLOW}Step 3:${NC} Starting log monitoring..."
adb logcat -v time \
    "OidcAuthManager:V" \
    "OidcCallbackActivity:V" \
    "OidcTokenStorage:V" \
    "AuthViewModel:V" \
    "EmailEntryScreen:V" \
    "chromium:I" \
    "cr_OidcBrowserImpl:V" \
    "*:E" > "$LOG_FILE" 2>&1 &
LOGCAT_PID=$!
echo "  Logcat PID: $LOGCAT_PID"
sleep 2

# Step 4: Launch app
echo -e "${YELLOW}Step 4:${NC} Launching app..."
adb shell am start -n "$PACKAGE/$ACTIVITY"
sleep 3

# Step 5: Wait for auth flow (manual or automated)
echo ""
echo -e "${GREEN}=== PLEASE TRIGGER LOGIN NOW ===${NC}"
echo "Options:"
echo "  1. Tap the login button in the app"
echo "  2. Or I can try to find and tap it automatically"
echo ""
read -p "Try automatic tap? (y/n): " -n 1 -r AUTO_TAP
echo ""

if [[ $AUTO_TAP =~ ^[Yy]$ ]]; then
    echo "Attempting to find login button..."
    # Dump UI and look for login-related elements
    adb shell uiautomator dump

    # Try to find and tap login/email related buttons
    if adb shell uiautomator dump | grep -qi "login\|email\|sign"; then
        echo "Found potential login element, attempting tap..."
        # This is a simplified approach - you'd need actual coordinates
        adb shell input tap 540 1500  # Adjust coordinates as needed
    fi
fi

echo ""
echo "Monitoring for 60 seconds..."
echo "Press Ctrl+C to stop early"
echo ""

# Monitor for auth activity
for i in {1..60}; do
    printf "\r${YELLOW}Waiting:${NC} %02d/60 seconds" $i
    sleep 1

    # Check for auth events
    if grep -qi "performAuthorizationRequest\|Authorization successful\|Token exchange" "$LOG_FILE" 2>/dev/null; then
        echo -e "\n${GREEN}✓ Auth flow activity detected!${NC}"
        sleep 15  # Give more time to complete
        break
    fi
done

echo ""
echo ""

# Step 6: Stop logging
echo -e "${YELLOW}Step 6:${NC} Stopping log capture..."
kill $LOGCAT_PID 2>/dev/null || true
sleep 1

# Step 7: Analyze results
echo -e "${GREEN}=== Test Results ===${NC}"
echo ""

if [ ! -f "$LOG_FILE" ] || [ ! -s "$LOG_FILE" ]; then
    echo -e "${RED}ERROR: No logs captured${NC}"
    exit 1
fi

# Extract key events
echo -e "${YELLOW}Authorization Events:${NC}"
grep -i "performAuthorizationRequest\|Generated PKCE\|Launching authorization" "$LOG_FILE" 2>/dev/null | tail -10 || echo "  None found"

echo ""
echo -e "${YELLOW}Callback Events:${NC}"
grep -i "OidcCallbackActivity\|handleAuthorizationCallback\|Authorization successful" "$LOG_FILE" 2>/dev/null | tail -10 || echo "  None found"

echo ""
echo -e "${YELLOW}Token Exchange Events:${NC}"
grep -i "performTokenExchange\|Token exchange\|Retrieved code_verifier" "$LOG_FILE" 2>/dev/null | tail -10 || echo "  None found"

echo ""
echo -e "${YELLOW}Errors and Exceptions:${NC}"
grep -E "Error|Exception|FATAL" "$LOG_FILE" 2>/dev/null | grep -v "Finsky\|getItems\|audit" | tail -20 || echo "  None found"

echo ""
echo -e "${GREEN}=== Summary ===${NC}"

# Check for success indicators
if grep -qi "Token exchange completed\|access_token.*refresh_token" "$LOG_FILE" 2>/dev/null; then
    echo -e "${GREEN}✓ SUCCESS: Authentication flow completed${NC}"
    exit 0
elif grep -qi "JSON deserialization error\|Authentication failed" "$LOG_FILE" 2>/dev/null; then
    echo -e "${RED}✗ FAILURE: Authentication error detected${NC}"
    echo ""
    echo "Error details:"
    grep -i "error\|exception\|fail" "$LOG_FILE" | grep -i "auth\|token\|oidc" | tail -10
    exit 1
else
    echo -e "${YELLOW}⚠ UNKNOWN: No clear success or failure detected${NC}"
    echo "  Check full log at: $LOG_FILE"
    exit 2
fi
