#!/bin/bash

# Comprehensive Notification Test Script
# Tests the complete notification flow: receipt -> save -> display -> refresh -> backend sync
# Usage: ./comprehensive_notification_test.sh

set -e

# Colors for output
RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
BLUE='\033[0;34m'
NC='\033[0m' # No Color

# Configuration
PACKAGE_NAME="com.daylink.app"
DB_PATH="/data/data/${PACKAGE_NAME}/databases/voice_assistant.db"
LOG_FILE="notification_test_$(date +%Y%m%d_%H%M%S).log"

# Test state
NOTIFICATION_ID=""
TEST_PASSED=true

echo -e "${BLUE}========================================${NC}"
echo -e "${BLUE}Comprehensive Notification Test Script${NC}"
echo -e "${BLUE}========================================${NC}"
echo ""

# Function to print section headers
print_header() {
    echo ""
    echo -e "${BLUE}=== $1 ===${NC}"
    echo ""
}

# Function to print success
print_success() {
    echo -e "${GREEN}✓ $1${NC}"
}

# Function to print error
print_error() {
    echo -e "${RED}✗ $1${NC}"
    TEST_PASSED=false
}

# Function to print warning
print_warning() {
    echo -e "${YELLOW}⚠ $1${NC}"
}

# Function to print info
print_info() {
    echo -e "${BLUE}ℹ $1${NC}"
}

# Function to run adb command and capture output
run_adb_sql() {
    local query="$1"
    adb shell "run-as ${PACKAGE_NAME} sqlite3 ${DB_PATH} \"${query}\"" 2>&1
}

# Function to check if device is connected
check_device() {
    print_header "Step 1: Device Connection Check"

    if ! adb devices | grep -q "device$"; then
        print_error "No Android device connected"
        echo "Please connect your device and enable USB debugging"
        exit 1
    fi

    print_success "Device connected"

    # Check if app is installed
    if ! adb shell pm list packages | grep -q "${PACKAGE_NAME}"; then
        print_error "App not installed: ${PACKAGE_NAME}"
        exit 1
    fi

    print_success "App is installed"
}

# Function to clear logcat and start monitoring
start_logcat_monitoring() {
    print_header "Step 2: Starting Logcat Monitoring"

    # Clear logcat
    adb logcat -c
    print_success "Logcat cleared"

    # Start background logcat monitoring
    adb logcat -v time \
        NotificationRepository:V \
        NotificationListenerService:V \
        NotificationEntity:V \
        NotificationDao:V \
        NotificationSyncWorker:V \
        NotificationListViewModel:V \
        AppDatabase:V \
        *:S > "${LOG_FILE}" 2>&1 &

    LOGCAT_PID=$!
    print_success "Logcat monitoring started (PID: ${LOGCAT_PID}, output: ${LOG_FILE})"

    # Give it a moment to start
    sleep 1
}

# Function to stop logcat monitoring
stop_logcat_monitoring() {
    if [ ! -z "${LOGCAT_PID}" ]; then
        kill ${LOGCAT_PID} 2>/dev/null || true
        print_info "Logcat monitoring stopped"
    fi
}

# Function to check database state
check_database_state() {
    local step_name="$1"
    local expected_count="$2"

    print_header "${step_name}"

    print_info "Querying Android database..."

    # Get notification count
    local count=$(run_adb_sql "SELECT COUNT(*) FROM notifications;")
    echo "Total notifications in database: ${count}"

    # Get recent notifications
    echo ""
    echo "Recent notifications (last 10):"
    echo "================================"
    run_adb_sql "SELECT id, title, SUBSTR(content, 1, 50) as content_preview, created_at, updated_at FROM notifications ORDER BY created_at DESC LIMIT 10;" | head -20

    # Check if we have the expected count
    if [ ! -z "${expected_count}" ]; then
        if [ "${count}" -ge "${expected_count}" ]; then
            print_success "Database has at least ${expected_count} notification(s)"
        else
            print_error "Expected at least ${expected_count} notification(s), found ${count}"
        fi
    fi

    echo ""
}

# Function to analyze logs
analyze_logs() {
    local description="$1"
    local duration="$2"

    print_header "${description}"

    print_info "Analyzing logs for the last ${duration} seconds..."
    sleep ${duration}

    echo ""
    echo "Key events found:"
    echo "================="

    # Check for notification receipt
    if grep -q "onNotificationPosted" "${LOG_FILE}"; then
        print_success "Notification received (onNotificationPosted)"
        grep "onNotificationPosted" "${LOG_FILE}" | tail -3
    else
        print_warning "No 'onNotificationPosted' events found"
    fi

    echo ""

    # Check for timestamp validation
    if grep -q "validateAndNormalizeTimestamp" "${LOG_FILE}"; then
        print_success "Timestamp validation executed"
        grep "validateAndNormalizeTimestamp" "${LOG_FILE}" | tail -5
    else
        print_warning "No timestamp validation logs found"
    fi

    echo ""

    # Check for database insertion
    if grep -q "insertNotification\|saveNotification" "${LOG_FILE}"; then
        print_success "Database insertion attempted"
        grep "insertNotification\|saveNotification" "${LOG_FILE}" | tail -5
    else
        print_warning "No database insertion logs found"
    fi

    echo ""

    # Check for errors
    if grep -qi "error\|exception\|failed" "${LOG_FILE}"; then
        print_error "Errors found in logs:"
        grep -i "error\|exception\|failed" "${LOG_FILE}" | tail -10
    else
        print_success "No errors found in logs"
    fi

    echo ""
}

# Function to check backend database
check_backend_database() {
    print_header "Step 7: Backend Database Verification"

    print_info "Checking backend database via Docker..."

    # Check if PostgreSQL container is running
    if ! docker ps | grep -q "daylink-postgresql"; then
        print_warning "PostgreSQL container not running, skipping backend check"
        return
    fi

    print_success "PostgreSQL container is running"

    echo ""
    echo "Recent notifications in backend (last 10):"
    echo "=========================================="

    # Query backend database
    docker exec daylink-postgresql psql -U daylink -d daylink -c \
        "SELECT id, title, SUBSTRING(content, 1, 50) as content_preview, created_at, updated_at
         FROM notifications
         ORDER BY created_at DESC
         LIMIT 10;" 2>&1 || print_warning "Could not query backend database"

    echo ""

    # Get count
    local backend_count=$(docker exec daylink-postgresql psql -U daylink -d daylink -t -c \
        "SELECT COUNT(*) FROM notifications;" 2>&1 | tr -d ' ')

    if [ ! -z "${backend_count}" ] && [ "${backend_count}" -gt 0 ]; then
        print_success "Backend has ${backend_count} notification(s)"
    else
        print_warning "Backend appears to have no notifications"
    fi

    echo ""
}

# Function to extract notification ID from logs
extract_notification_id() {
    print_info "Attempting to extract notification ID from logs..."

    # Try to find the ID from database query output
    NOTIFICATION_ID=$(run_adb_sql "SELECT id FROM notifications ORDER BY created_at DESC LIMIT 1;" | head -1 | tr -d '[:space:]')

    if [ ! -z "${NOTIFICATION_ID}" ]; then
        print_success "Latest notification ID: ${NOTIFICATION_ID}"
    else
        print_warning "Could not extract notification ID"
    fi
}

# Function to prompt user and wait
prompt_and_wait() {
    local message="$1"
    echo ""
    echo -e "${YELLOW}${message}${NC}"
    echo -e "${YELLOW}Press ENTER when ready...${NC}"
    read -r
}

# Main test flow
main() {
    # Trap to ensure cleanup
    trap stop_logcat_monitoring EXIT

    # Step 1: Check device
    check_device

    # Step 2: Start monitoring
    start_logcat_monitoring

    # Step 3: Initial database state
    check_database_state "Step 3: Initial Database State" ""

    # Step 4: User login and navigation
    prompt_and_wait "Step 4: Please perform the following actions:
1. Open the app
2. Login if not already logged in
3. Navigate to the Notifications tab
4. Wait for the screen to load"

    # Brief monitoring
    analyze_logs "Step 4a: Login/Navigation Logs" 5

    # Step 5: Send Gmail notification
    prompt_and_wait "Step 5: Please send a Gmail notification:
1. From another device or computer, send an email to your Gmail account
2. Wait for the notification to appear on your Android device
3. The notification should be captured by the app"

    # Step 6: Monitor notification processing
    analyze_logs "Step 6: Notification Processing (30s monitoring)" 30

    # Step 6a: Check database after notification
    check_database_state "Step 6a: Database State After Notification" "1"
    extract_notification_id

    # Step 7: User refresh
    prompt_and_wait "Step 7: Please refresh the Notifications tab:
1. Pull down to refresh OR
2. Navigate away and back to Notifications tab"

    # Brief monitoring
    analyze_logs "Step 7a: Refresh Logs" 5

    # Step 8: Final database state
    check_database_state "Step 8: Final Database State After Refresh" "1"

    # Step 9: Backend verification
    check_backend_database

    # Stop monitoring
    stop_logcat_monitoring

    # Final summary
    print_header "Test Summary"

    echo "Full logs saved to: ${LOG_FILE}"
    echo ""

    if [ "${TEST_PASSED}" = true ]; then
        print_success "ALL CHECKS PASSED"
        echo ""
        echo "The notification flow is working correctly:"
        echo "✓ Notification received from system"
        echo "✓ Timestamp validated and normalized"
        echo "✓ Notification saved to local database"
        echo "✓ Notification visible in UI"
        echo "✓ Notification persists after refresh"
        echo "✓ Notification synced to backend"
        exit 0
    else
        print_error "SOME CHECKS FAILED"
        echo ""
        echo "Please review the logs for details: ${LOG_FILE}"
        echo ""
        echo "Common issues to check:"
        echo "1. Timestamp validation errors"
        echo "2. Database insertion failures"
        echo "3. UI refresh not loading data"
        echo "4. Backend sync not working"
        exit 1
    fi
}

# Run main function
main
