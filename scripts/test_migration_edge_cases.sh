#!/bin/bash

###############################################################################
# Schema Migration Edge Case Testing Script
# Feature 031: Fix Notification System
#
# Purpose: Test MIGRATION_23_24 and MIGRATION_24_23 with edge cases
#
# Usage:
#   ./scripts/test_migration_edge_cases.sh [test_case]
#
# Test Cases:
#   all               - Run all tests (default)
#   empty_db          - Test migration on empty database
#   large_dataset     - Test migration with 10,000+ notifications
#   encrypted_data    - Test encrypted data survives migration
#   downgrade         - Test v24 → v23 downgrade
#   re_upgrade        - Test v23 → v24 → v23 → v24 cycle
#   concurrent        - Test migration during background sync
#
# Requirements:
#   - Android device/emulator connected (adb devices)
#   - Debug APK installed (v23 schema)
#   - SQLite3 available on device
###############################################################################

set -e  # Exit on error

# Configuration
PACKAGE_NAME="com.daylink.app.debug"
DB_NAME="voice_assistant.db"
DB_PATH="/data/data/${PACKAGE_NAME}/databases/${DB_NAME}"
APK_V23="app/build/outputs/apk/debug/app-v23-debug.apk"
APK_V24="app/build/outputs/apk/debug/app-v24-debug.apk"

# Colors
RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
BLUE='\033[0;34m'
NC='\033[0m' # No Color

# Helper functions
print_header() {
    echo -e "${BLUE}═══════════════════════════════════════════════════════════${NC}"
    echo -e "${BLUE}  $1${NC}"
    echo -e "${BLUE}═══════════════════════════════════════════════════════════${NC}"
}

print_success() {
    echo -e "${GREEN}✅ $1${NC}"
}

print_error() {
    echo -e "${RED}❌ $1${NC}"
}

print_warning() {
    echo -e "${YELLOW}⚠️  $1${NC}"
}

print_info() {
    echo -e "${BLUE}ℹ️  $1${NC}"
}

# Check prerequisites
check_prerequisites() {
    print_header "Checking Prerequisites"

    # Check adb
    if ! command -v adb &> /dev/null; then
        print_error "adb not found. Please install Android SDK Platform Tools."
        exit 1
    fi

    # Check device connected
    if ! adb devices | grep -q "device$"; then
        print_error "No Android device/emulator connected. Run 'adb devices' to verify."
        exit 1
    fi

    # Check app installed
    if ! adb shell pm list packages | grep -q "${PACKAGE_NAME}"; then
        print_warning "App not installed. Installing debug APK..."
        adb install -r "${APK_V23}"
    fi

    print_success "All prerequisites met"
}

# Test 1: Empty database migration
test_empty_database() {
    print_header "Test 1: Empty Database Migration (v23 → v24)"

    # Uninstall and reinstall to get clean v23 database
    print_info "Installing v23 APK..."
    adb uninstall "${PACKAGE_NAME}" 2>/dev/null || true
    adb install "${APK_V23}"

    # Launch app to create v23 database
    print_info "Launching app to create v23 database..."
    adb shell am start -n "${PACKAGE_NAME}/.MainActivity"
    sleep 5
    adb shell am force-stop "${PACKAGE_NAME}"

    # Verify v23 schema
    print_info "Verifying v23 schema (captured_notifications table)..."
    adb shell "run-as ${PACKAGE_NAME} sqlite3 ${DB_PATH} 'SELECT name FROM sqlite_master WHERE type=\"table\" AND name=\"captured_notifications\";'" | grep -q "captured_notifications"
    if [ $? -eq 0 ]; then
        print_success "v23 schema verified (captured_notifications exists)"
    else
        print_error "v23 schema verification failed"
        return 1
    fi

    # Upgrade to v24
    print_info "Installing v24 APK (triggers migration)..."
    adb install -r "${APK_V24}"
    adb shell am start -n "${PACKAGE_NAME}/.MainActivity"
    sleep 10
    adb shell am force-stop "${PACKAGE_NAME}"

    # Verify v24 schema
    print_info "Verifying v24 schema (notifications table)..."
    adb shell "run-as ${PACKAGE_NAME} sqlite3 ${DB_PATH} 'SELECT name FROM sqlite_master WHERE type=\"table\" AND name=\"notifications\";'" | grep -q "notifications"
    if [ $? -eq 0 ]; then
        print_success "v24 schema verified (notifications table created)"
    else
        print_error "v24 schema verification failed"
        return 1
    fi

    # Verify captured_notifications dropped
    print_info "Verifying captured_notifications table dropped..."
    adb shell "run-as ${PACKAGE_NAME} sqlite3 ${DB_PATH} 'SELECT name FROM sqlite_master WHERE type=\"table\" AND name=\"captured_notifications\";'" | grep -q "captured_notifications"
    if [ $? -ne 0 ]; then
        print_success "captured_notifications table successfully dropped"
    else
        print_error "captured_notifications table still exists (should be dropped)"
        return 1
    fi

    # Check migration log
    print_info "Checking migration success log..."
    adb logcat -d | grep -q "Migration 23 → 24 completed successfully"
    if [ $? -eq 0 ]; then
        print_success "Migration log confirmed success"
    else
        print_warning "Migration success log not found (check Crashlytics)"
    fi

    print_success "Test 1 PASSED: Empty database migration successful"
}

# Test 2: Large dataset migration
test_large_dataset() {
    print_header "Test 2: Large Dataset Migration (10,000 notifications)"

    # Install v23 and create database
    print_info "Installing v23 APK..."
    adb uninstall "${PACKAGE_NAME}" 2>/dev/null || true
    adb install "${APK_V23}"
    adb shell am start -n "${PACKAGE_NAME}/.MainActivity"
    sleep 5
    adb shell am force-stop "${PACKAGE_NAME}"

    # Generate 10,000 test notifications
    print_info "Generating 10,000 test notifications in v23 schema..."

    # Create SQL script for bulk insert
    cat > /tmp/bulk_insert.sql <<EOF
BEGIN TRANSACTION;
EOF

    for i in {1..10000}; do
        echo "INSERT INTO captured_notifications (app_name, message, timestamp, workspace_id, sync_status, created_at) VALUES ('com.test.app${i}', 'Test message ${i}', $((1704067200000 + i * 1000)), 'workspace-uuid-${i}', 'pending', $((1704067200000 + i * 1000)));" >> /tmp/bulk_insert.sql
    done

    echo "COMMIT;" >> /tmp/bulk_insert.sql

    # Execute bulk insert
    adb push /tmp/bulk_insert.sql /sdcard/bulk_insert.sql
    adb shell "run-as ${PACKAGE_NAME} sh -c 'cat /sdcard/bulk_insert.sql | sqlite3 ${DB_PATH}'"
    adb shell rm /sdcard/bulk_insert.sql
    rm /tmp/bulk_insert.sql

    # Verify row count
    row_count=$(adb shell "run-as ${PACKAGE_NAME} sqlite3 ${DB_PATH} 'SELECT COUNT(*) FROM captured_notifications;'" | tr -d '\r')
    print_info "v23 database has ${row_count} notifications"

    if [ "${row_count}" -ne 10000 ]; then
        print_error "Expected 10,000 rows, found ${row_count}"
        return 1
    fi

    # Measure migration time
    print_info "Upgrading to v24 and measuring migration time..."
    start_time=$(date +%s)
    adb install -r "${APK_V24}"
    adb shell am start -n "${PACKAGE_NAME}/.MainActivity"
    sleep 15
    end_time=$(date +%s)
    migration_time=$((end_time - start_time))

    print_info "Migration completed in ${migration_time} seconds"

    # Verify v24 schema
    adb shell "run-as ${PACKAGE_NAME} sqlite3 ${DB_PATH} 'SELECT name FROM sqlite_master WHERE type=\"table\" AND name=\"notifications\";'" | grep -q "notifications"
    if [ $? -eq 0 ]; then
        print_success "v24 schema verified"
    else
        print_error "v24 schema verification failed"
        return 1
    fi

    # Verify performance (migration should complete in <10s for 10k rows)
    if [ "${migration_time}" -lt 10 ]; then
        print_success "Migration performance acceptable (${migration_time}s < 10s target)"
    else
        print_warning "Migration slower than expected (${migration_time}s > 10s target)"
    fi

    adb shell am force-stop "${PACKAGE_NAME}"
    print_success "Test 2 PASSED: Large dataset migration successful"
}

# Test 3: Encrypted data survives migration
test_encrypted_data() {
    print_header "Test 3: Encrypted Data Migration"

    print_warning "This test requires manual verification via app UI"
    print_info "Steps:"
    print_info "1. Install v24 APK (fresh install)"
    print_info "2. Create 10 notifications via app UI"
    print_info "3. Verify notifications are displayed correctly (decryption works)"
    print_info "4. Check logcat for encryption/decryption logs"

    # Automated checks
    print_info "Installing v24 APK..."
    adb uninstall "${PACKAGE_NAME}" 2>/dev/null || true
    adb install "${APK_V24}"
    adb shell am start -n "${PACKAGE_NAME}/.MainActivity"

    print_info "Waiting 30 seconds for manual testing..."
    sleep 30

    # Check encryption logs
    print_info "Checking encryption logs..."
    adb logcat -d | grep -i "EncryptionManager" | tail -10

    print_warning "Test 3 requires manual verification - check app UI for decrypted notifications"
}

# Test 4: Downgrade migration (v24 → v23)
test_downgrade() {
    print_header "Test 4: Downgrade Migration (v24 → v23)"

    # Install v24 first
    print_info "Installing v24 APK..."
    adb uninstall "${PACKAGE_NAME}" 2>/dev/null || true
    adb install "${APK_V24}"
    adb shell am start -n "${PACKAGE_NAME}/.MainActivity"
    sleep 5
    adb shell am force-stop "${PACKAGE_NAME}"

    # Verify v24 schema
    adb shell "run-as ${PACKAGE_NAME} sqlite3 ${DB_PATH} 'SELECT name FROM sqlite_master WHERE type=\"table\" AND name=\"notifications\";'" | grep -q "notifications"
    if [ $? -eq 0 ]; then
        print_success "v24 schema verified"
    else
        print_error "v24 schema verification failed"
        return 1
    fi

    # Downgrade to v23
    print_info "Downgrading to v23 APK (triggers downgrade migration)..."
    adb install -r "${APK_V23}"
    adb shell am start -n "${PACKAGE_NAME}/.MainActivity"
    sleep 10
    adb shell am force-stop "${PACKAGE_NAME}"

    # Verify v23 schema restored
    print_info "Verifying v23 schema restored (captured_notifications table)..."
    adb shell "run-as ${PACKAGE_NAME} sqlite3 ${DB_PATH} 'SELECT name FROM sqlite_master WHERE type=\"table\" AND name=\"captured_notifications\";'" | grep -q "captured_notifications"
    if [ $? -eq 0 ]; then
        print_success "v23 schema restored (captured_notifications exists)"
    else
        print_error "v23 schema restoration failed"
        return 1
    fi

    # Verify notifications table dropped
    adb shell "run-as ${PACKAGE_NAME} sqlite3 ${DB_PATH} 'SELECT name FROM sqlite_master WHERE type=\"table\" AND name=\"notifications\";'" | grep -q "notifications"
    if [ $? -ne 0 ]; then
        print_success "notifications table successfully dropped"
    else
        print_error "notifications table still exists (should be dropped)"
        return 1
    fi

    # Check downgrade migration log
    print_info "Checking downgrade migration log..."
    adb logcat -d | grep -q "Downgrade migration 24 → 23 completed successfully"
    if [ $? -eq 0 ]; then
        print_success "Downgrade migration log confirmed success"
    else
        print_warning "Downgrade migration log not found (check Crashlytics)"
    fi

    print_success "Test 4 PASSED: Downgrade migration successful"
}

# Test 5: Re-upgrade (v23 → v24 → v23 → v24)
test_re_upgrade() {
    print_header "Test 5: Re-Upgrade Cycle (v23 → v24 → v23 → v24)"

    print_info "Cycle 1: v23 → v24"
    adb uninstall "${PACKAGE_NAME}" 2>/dev/null || true
    adb install "${APK_V23}"
    adb shell am start -n "${PACKAGE_NAME}/.MainActivity"
    sleep 5
    adb shell am force-stop "${PACKAGE_NAME}"

    adb install -r "${APK_V24}"
    adb shell am start -n "${PACKAGE_NAME}/.MainActivity"
    sleep 10
    adb shell am force-stop "${PACKAGE_NAME}"

    print_info "Cycle 2: v24 → v23"
    adb install -r "${APK_V23}"
    adb shell am start -n "${PACKAGE_NAME}/.MainActivity"
    sleep 10
    adb shell am force-stop "${PACKAGE_NAME}"

    print_info "Cycle 3: v23 → v24 (final)"
    adb install -r "${APK_V24}"
    adb shell am start -n "${PACKAGE_NAME}/.MainActivity"
    sleep 10
    adb shell am force-stop "${PACKAGE_NAME}"

    # Verify final v24 schema
    adb shell "run-as ${PACKAGE_NAME} sqlite3 ${DB_PATH} 'SELECT name FROM sqlite_master WHERE type=\"table\" AND name=\"notifications\";'" | grep -q "notifications"
    if [ $? -eq 0 ]; then
        print_success "Final v24 schema verified after multiple cycles"
    else
        print_error "Final v24 schema verification failed"
        return 1
    fi

    # Check for database corruption
    print_info "Checking for database corruption..."
    adb shell "run-as ${PACKAGE_NAME} sqlite3 ${DB_PATH} 'PRAGMA integrity_check;'" | grep -q "ok"
    if [ $? -eq 0 ]; then
        print_success "Database integrity check passed"
    else
        print_error "Database corruption detected"
        return 1
    fi

    print_success "Test 5 PASSED: Re-upgrade cycles successful, no corruption"
}

# Test 6: Concurrent access during migration
test_concurrent_access() {
    print_header "Test 6: Concurrent Access During Migration"

    print_warning "This test requires manual simulation"
    print_info "Manual steps:"
    print_info "1. Install v23 APK"
    print_info "2. Trigger background sync (create offline notifications)"
    print_info "3. While sync is running, upgrade to v24 APK"
    print_info "4. Verify no database locks or crashes"

    print_info "Automated setup..."
    adb uninstall "${PACKAGE_NAME}" 2>/dev/null || true
    adb install "${APK_V23}"
    adb shell am start -n "${PACKAGE_NAME}/.MainActivity"

    print_info "App running in background. Manually trigger notifications, then upgrade to v24."
    print_info "Press Enter when ready to check results..."
    read -r

    # Check for crashes
    print_info "Checking for crashes during concurrent access..."
    adb logcat -d | grep -i "ANR\|FATAL EXCEPTION" | tail -10

    print_warning "Test 6 requires manual verification - check for ANRs or crashes"
}

# Main test runner
run_tests() {
    local test_case="${1:-all}"

    check_prerequisites

    case "${test_case}" in
        all)
            test_empty_database
            test_large_dataset
            test_encrypted_data
            test_downgrade
            test_re_upgrade
            test_concurrent_access
            ;;
        empty_db)
            test_empty_database
            ;;
        large_dataset)
            test_large_dataset
            ;;
        encrypted_data)
            test_encrypted_data
            ;;
        downgrade)
            test_downgrade
            ;;
        re_upgrade)
            test_re_upgrade
            ;;
        concurrent)
            test_concurrent_access
            ;;
        *)
            print_error "Unknown test case: ${test_case}"
            echo "Usage: $0 [all|empty_db|large_dataset|encrypted_data|downgrade|re_upgrade|concurrent]"
            exit 1
            ;;
    esac

    print_header "Test Summary"
    print_success "All automated tests completed. Check manual test results."
}

# Execute tests
run_tests "$@"
