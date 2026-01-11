#!/bin/bash

# Master Test Runner for Notification System
# Runs health check first, then comprehensive test if health check passes
# Usage: ./run_all_tests.sh

set -e

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"

# Colors
RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
BLUE='\033[0;34m'
NC='\033[0m'

echo -e "${BLUE}========================================${NC}"
echo -e "${BLUE}Notification System Test Suite${NC}"
echo -e "${BLUE}========================================${NC}"
echo ""

# Step 1: Run health check
echo -e "${BLUE}Running health check...${NC}"
echo ""

if "${SCRIPT_DIR}/notification_health_check.sh"; then
    echo ""
    echo -e "${GREEN}✓ Health check passed${NC}"
    echo ""
else
    echo ""
    echo -e "${RED}✗ Health check failed${NC}"
    echo "Please fix issues before running comprehensive test"
    exit 1
fi

# Step 2: Ask user if they want to run comprehensive test
echo ""
echo -e "${YELLOW}Health check passed. Ready for comprehensive test.${NC}"
echo ""
echo "The comprehensive test will:"
echo "  1. Monitor logcat for 30+ seconds"
echo "  2. Require you to send a test notification"
echo "  3. Verify database state"
echo "  4. Check backend sync"
echo "  5. Generate detailed log file"
echo ""
echo -n "Do you want to run the comprehensive test? (y/n): "
read -r response

if [[ "$response" =~ ^[Yy]$ ]]; then
    echo ""
    echo -e "${BLUE}Running comprehensive test...${NC}"
    echo ""
    "${SCRIPT_DIR}/comprehensive_notification_test.sh"
else
    echo ""
    echo -e "${YELLOW}Skipping comprehensive test${NC}"
    echo "Run it manually when ready: ./comprehensive_notification_test.sh"
    exit 0
fi
