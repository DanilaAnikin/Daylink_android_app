#!/bin/bash
# Final OIDC Authentication Test
# Tests complete authentication flow with mobile redirect fix

set -e

GREEN='\033[0;32m'
YELLOW='\033[1;33m'
BLUE='\033[0;34m'
NC='\033[0m' # No Color

echo -e "${GREEN}=== Final Android OIDC Authentication Test ===${NC}"
echo ""
echo "This test verifies the complete authentication flow including:"
echo "  ✓ Authorization request with PKCE"
echo "  ✓ Chrome Custom Tabs login"
echo "  ✓ OAuth callback handling"
echo "  ✓ Token exchange"
echo "  ✓ Mobile redirect HTML page (NEW FIX)"
echo "  ✓ App navigation to MainActivity"
echo ""

# Check device connected
if ! adb devices | grep -q "device$"; then
    echo -e "${YELLOW}⚠ No Android device connected${NC}"
    echo "Please connect a device and try again"
    exit 1
fi

DEVICE=$(adb devices | grep "device$" | awk '{print $1}')
echo -e "${BLUE}Device:${NC} $DEVICE"
echo ""

# Clear previous logs
echo -e "${YELLOW}Step 1:${NC} Clearing Android logs..."
adb logcat -c
sleep 1

# Force stop app
echo -e "${YELLOW}Step 2:${NC} Force stopping app..."
adb shell am force-stop com.daylink.app
sleep 1

# Start log monitoring
echo -e "${YELLOW}Step 3:${NC} Starting log monitoring..."
LOG_FILE="/tmp/final_auth_test_$(date +%Y%m%d_%H%M%S).log"
adb logcat -v time \
    "OidcAuthManager:V" \
    "OidcCallbackActivity:V" \
    "AuthViewModel:V" \
    "chromium:I" \
    "*:E" > "$LOG_FILE" 2>&1 &
LOGCAT_PID=$!
echo "  Log file: $LOG_FILE"
echo "  Logcat PID: $LOGCAT_PID"
sleep 2

# Launch app
echo -e "${YELLOW}Step 4:${NC} Launching app..."
adb shell am start -n com.daylink.app/.MainActivity
sleep 3

echo ""
echo -e "${GREEN}=== READY FOR TESTING ===${NC}"
echo ""
echo "Please perform the following steps:"
echo "  1. Tap the login/email button in the app"
echo "  2. Enter email and tap 'Continue' or 'Next'"
echo "  3. Complete OTP authentication in Chrome Custom Tabs"
echo "  4. Observe the new SUCCESS page with purple gradient"
echo "  5. Verify Chrome Custom Tabs closes and app returns to MainActivity"
echo ""
echo -e "${BLUE}Expected behavior after fix:${NC}"
echo "  ✓ Chrome Custom Tabs shows 'Authentication Successful' page"
echo "  ✓ Page has purple gradient background with checkmark"
echo "  ✓ App automatically returns to MainActivity"
echo "  ✓ NO broken page or redirect to frontend login"
echo ""
echo "Monitoring for 60 seconds..."
echo "Press Ctrl+C to stop early"
echo ""

# Monitor for key events
for i in {1..60}; do
    printf "\r${YELLOW}Waiting:${NC} %02d/60 seconds" $i
    sleep 1

    # Check for successful flow
    if grep -q "Token exchange completed successfully" "$LOG_FILE" 2>/dev/null; then
        echo ""
        echo -e "${GREEN}✓ Token exchange detected!${NC}"
        sleep 10  # Give more time to observe the redirect
        break
    fi
done

echo ""
echo ""

# Stop logging
echo -e "${YELLOW}Step 5:${NC} Stopping log capture..."
kill $LOGCAT_PID 2>/dev/null || true
sleep 1

# Analyze results
echo -e "${GREEN}=== Test Results ===${NC}"
echo ""

if [ ! -f "$LOG_FILE" ] || [ ! -s "$LOG_FILE" ]; then
    echo -e "${YELLOW}⚠ No logs captured${NC}"
    exit 1
fi

echo -e "${BLUE}Authorization Flow:${NC}"
if grep -q "performAuthorizationRequest" "$LOG_FILE"; then
    echo "  ✓ Authorization request initiated"
    grep "Generated PKCE" "$LOG_FILE" 2>/dev/null | tail -1 || true
else
    echo "  ✗ No authorization request found"
fi
echo ""

echo -e "${BLUE}Callback Handling:${NC}"
if grep -q "handleAuthorizationCallback" "$LOG_FILE"; then
    echo "  ✓ OAuth callback received"
    grep "Authorization successful" "$LOG_FILE" 2>/dev/null | tail -1 || true
else
    echo "  ✗ No callback received"
fi
echo ""

echo -e "${BLUE}Token Exchange:${NC}"
if grep -q "performTokenExchange" "$LOG_FILE"; then
    echo "  ✓ Token exchange started"
    if grep -q "Token exchange completed successfully" "$LOG_FILE"; then
        echo "  ✓ Token exchange completed"
        DURATION=$(grep "Token exchange completed" "$LOG_FILE" | tail -1 | grep -oP '\d+ms' || echo "unknown")
        echo "  ✓ Duration: $DURATION"
    else
        echo "  ✗ Token exchange failed"
    fi
else
    echo "  ✗ No token exchange detected"
fi
echo ""

echo -e "${BLUE}Navigation:${NC}"
if grep -q "Navigating to MainActivity" "$LOG_FILE"; then
    echo "  ✓ App navigated to MainActivity"
else
    echo "  ✗ No MainActivity navigation found"
fi
echo ""

echo -e "${BLUE}Errors:${NC}"
ERRORS=$(grep -E "Error|Exception|FATAL" "$LOG_FILE" 2>/dev/null | grep -v "Finsky\|getItems\|audit" | wc -l)
if [ "$ERRORS" -eq 0 ]; then
    echo "  ✓ No errors detected"
else
    echo "  ⚠ Found $ERRORS error(s):"
    grep -E "Error|Exception|FATAL" "$LOG_FILE" | grep -v "Finsky\|getItems\|audit" | tail -5
fi
echo ""

# Final verdict
echo -e "${GREEN}=== Summary ===${NC}"
echo ""

if grep -q "Token exchange completed successfully" "$LOG_FILE" && grep -q "Navigating to MainActivity" "$LOG_FILE"; then
    echo -e "${GREEN}✓✓✓ SUCCESS! Authentication flow completed${NC}"
    echo ""
    echo "Verification checklist:"
    echo "  [ ] Did you see the purple gradient success page?"
    echo "  [ ] Did Chrome Custom Tabs close automatically?"
    echo "  [ ] Did the app return to MainActivity?"
    echo "  [ ] NO broken page or redirect to frontend login?"
    echo ""
    echo "If all checked, the mobile redirect fix is working perfectly!"
    exit 0
else
    echo -e "${YELLOW}⚠ INCOMPLETE: Check the steps above${NC}"
    echo ""
    echo "Full log available at: $LOG_FILE"
    exit 2
fi
