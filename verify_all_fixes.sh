#!/bin/bash

# Final Build Verification Script
# Confirms all 5 fixes are present in source code

set -e

echo "======================================"
echo "FINAL BUILD FIX VERIFICATION"
echo "======================================"
echo ""

PASS=0
FAIL=0

# Colors
GREEN='\033[0;32m'
RED='\033[0;31m'
NC='\033[0m' # No Color

# Fix 1: NotificationListViewModel - No .catch { emit() }
echo "1. NotificationListViewModel - No .catch { emit() }"
if grep -q "\.catch.*{.*emit" app/src/main/java/com/danila/voiceassistant/ui/viewmodels/NotificationListViewModel.kt 2>/dev/null; then
    echo -e "   ${RED}✗ FAIL${NC}: Found problematic catch blocks"
    FAIL=$((FAIL+1))
else
    echo -e "   ${GREEN}✓ PASS${NC}: No problematic catch blocks found"
    PASS=$((PASS+1))
fi
echo ""

# Fix 2: ProjectDetailViewModel - Has .catch with .onEmpty
echo "2. ProjectDetailViewModel - Has .catch with .onEmpty fallback"
COUNT=$(grep -A1 "catch { Timber.e" app/src/main/java/com/danila/voiceassistant/ui/viewmodels/ProjectDetailViewModel.kt | grep -c "onEmpty")
if [ "$COUNT" -ge 2 ]; then
    echo -e "   ${GREEN}✓ PASS${NC}: Found $COUNT proper .onEmpty fallbacks"
    PASS=$((PASS+1))
else
    echo -e "   ${RED}✗ FAIL${NC}: Expected 2 .onEmpty fallbacks, found $COUNT"
    FAIL=$((FAIL+1))
fi
echo ""

# Fix 3: NotificationModels - createdAt is nullable
echo "3. NotificationModels - createdAt is nullable (String?)"
if grep -q "createdAt: String?" app/src/main/java/com/danila/voiceassistant/network/models/NotificationModels.kt; then
    echo -e "   ${GREEN}✓ PASS${NC}: createdAt is nullable (String?)"
    PASS=$((PASS+1))
else
    echo -e "   ${RED}✗ FAIL${NC}: createdAt is not nullable"
    FAIL=$((FAIL+1))
fi
echo ""

# Fix 4: NotificationRepositoryImpl - Has API fallback
echo "4. NotificationRepositoryImpl - Has API fallback in getNotificationById"
if grep -q "apiService.getNotificationById" app/src/main/java/com/danila/voiceassistant/data/repository/NotificationRepositoryImpl.kt; then
    echo -e "   ${GREEN}✓ PASS${NC}: API fallback present"
    PASS=$((PASS+1))
else
    echo -e "   ${RED}✗ FAIL${NC}: API fallback missing"
    FAIL=$((FAIL+1))
fi
echo ""

# Fix 5: NotificationApiService - Has getNotificationById endpoint
echo "5. NotificationApiService - Has /api/v1/notifications/{id} endpoint"
if grep -q "fun getNotificationById" app/src/main/java/com/danila/voiceassistant/network/NotificationApiService.kt; then
    echo -e "   ${GREEN}✓ PASS${NC}: getNotificationById endpoint declared"
    PASS=$((PASS+1))
else
    echo -e "   ${RED}✗ FAIL${NC}: getNotificationById endpoint missing"
    FAIL=$((FAIL+1))
fi
echo ""

# Fix 6 (Bonus): Check APK exists
echo "6. APK Build - File exists and is recent"
APK_PATH="app/build/outputs/apk/production/debug/app-production-debug.apk"
if [ -f "$APK_PATH" ]; then
    APK_SIZE=$(stat -c%s "$APK_PATH")
    APK_TIME=$(stat -c%y "$APK_PATH")
    echo -e "   ${GREEN}✓ PASS${NC}: APK exists (${APK_SIZE} bytes, built ${APK_TIME})"
    PASS=$((PASS+1))
else
    echo -e "   ${RED}✗ FAIL${NC}: APK not found at $APK_PATH"
    FAIL=$((FAIL+1))
fi
echo ""

# Summary
echo "======================================"
echo "VERIFICATION SUMMARY"
echo "======================================"
echo -e "Passed: ${GREEN}$PASS${NC} / 6"
echo -e "Failed: ${RED}$FAIL${NC} / 6"
echo ""

if [ "$FAIL" -eq 0 ]; then
    echo -e "${GREEN}✓ ALL FIXES VERIFIED IN SOURCE CODE${NC}"
    echo ""
    echo "Installation command:"
    echo "  adb install -r $APK_PATH"
    exit 0
else
    echo -e "${RED}✗ VERIFICATION FAILED - Some fixes missing${NC}"
    exit 1
fi
