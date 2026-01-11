#!/bin/bash

# Quick test launcher for notification deletion fix
# Usage: ./RUN_TEST.sh

echo "========================================="
echo "Notification Deletion Fix - Test Launcher"
echo "========================================="
echo ""
echo "Choose test method:"
echo ""
echo "  1) Automated test (recommended, ~3 minutes)"
echo "  2) Show manual test commands"
echo "  3) View comprehensive test plan"
echo "  4) View quick reference"
echo "  5) Count current notifications (quick check)"
echo ""
read -p "Enter choice (1-5): " choice

case $choice in
    1)
        echo ""
        echo "Launching automated test..."
        ./test_notification_persistence.sh
        ;;
    2)
        echo ""
        echo "========================================="
        echo "Manual Test Commands"
        echo "========================================="
        echo ""
        echo "1. Count initial notifications:"
        echo '   adb shell "run-as com.daylink.app sqlite3 /data/data/com.daylink.app/databases/voice_assistant_database '"'SELECT COUNT(*) FROM notification_entities;'"'"'"'
        echo ""
        echo "2. Create 3-5 notifications on your phone (Gmail, Telegram, etc.)"
        echo ""
        echo "3. Count notifications again (should be 3-5):"
        echo '   adb shell "run-as com.daylink.app sqlite3 /data/data/com.daylink.app/databases/voice_assistant_database '"'SELECT COUNT(*) FROM notification_entities;'"'"'"'
        echo ""
        echo "4. Monitor logs in separate terminal:"
        echo '   adb logcat | grep -E "(NotificationSync|deleteAllNotifications|clearAll)"'
        echo ""
        echo "5. Trigger sync (pull down in Notifications screen or wait 30s)"
        echo ""
        echo "6. Count notifications after sync (should match step 3):"
        echo '   adb shell "run-as com.daylink.app sqlite3 /data/data/com.daylink.app/databases/voice_assistant_database '"'SELECT COUNT(*) FROM notification_entities;'"'"'"'
        echo ""
        echo "SUCCESS: Count stays the same"
        echo "FAILURE: Count drops to 0"
        echo ""
        ;;
    3)
        echo ""
        echo "Opening comprehensive test plan..."
        cat NOTIFICATION_DELETION_FIX_TEST_PLAN.md
        ;;
    4)
        echo ""
        echo "Opening quick reference..."
        cat QUICK_TEST_REFERENCE.md
        ;;
    5)
        echo ""
        echo "Current notification count:"
        adb shell "run-as com.daylink.app sqlite3 /data/data/com.daylink.app/databases/voice_assistant_database 'SELECT COUNT(*) FROM notification_entities;'"
        echo ""
        echo "Recent notifications:"
        adb shell "run-as com.daylink.app sqlite3 /data/data/com.daylink.app/databases/voice_assistant_database 'SELECT id, title, package_name, posted_time FROM notification_entities ORDER BY posted_time DESC LIMIT 5;'"
        ;;
    *)
        echo ""
        echo "Invalid choice. Please run again and select 1-5."
        exit 1
        ;;
esac
