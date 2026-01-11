#!/usr/bin/env python3
"""
Send Test FCM Notification - Firebase Admin SDK

Sends FCM push notification directly to Android device
This triggers the complete flow: FCM → TTS → Database → UI
"""

import json
import sys
import uuid
from datetime import datetime, timedelta
import os

# Check for firebase-admin
try:
    import firebase_admin
    from firebase_admin import credentials, messaging
except ImportError:
    print("Error: firebase-admin not installed")
    print("Install with: pip install firebase-admin")
    sys.exit(1)

try:
    import requests
except ImportError:
    print("Error: requests not installed")
    print("Install with: pip install requests")
    sys.exit(1)

# Paths
SCRIPT_DIR = os.path.dirname(os.path.abspath(__file__))
PROJECT_ROOT = os.path.dirname(SCRIPT_DIR)
FIREBASE_CONFIG_PATH = os.path.join(PROJECT_ROOT, "apps/android/firebase_admin_config.json")

def initialize_firebase():
    """Initialize Firebase Admin SDK"""
    if not os.path.exists(FIREBASE_CONFIG_PATH):
        print(f"Error: Firebase config not found at: {FIREBASE_CONFIG_PATH}")
        print()
        print("Copy from VM:")
        print("  scp ubuntu@185.120.71.223:~/daylink/apps/backend/firebase_admin_config.json \\")
        print(f"    {FIREBASE_CONFIG_PATH}")
        sys.exit(1)

    if not firebase_admin._apps:
        cred = credentials.Certificate(FIREBASE_CONFIG_PATH)
        firebase_admin.initialize_app(cred)
        print("✓ Firebase Admin SDK initialized")
    return True

def get_device_fcm_token(backend_url: str, jwt_token: str) -> str:
    """Get FCM token from backend device list"""
    headers = {
        "Authorization": f"Bearer {jwt_token}",
        "Content-Type": "application/json"
    }

    print("Fetching FCM token from backend...")
    response = requests.get(f"{backend_url}/devices", headers=headers)

    if response.status_code == 200:
        data = response.json()
        devices = data.get("devices", {})

        if devices:
            # Get first Android device with FCM token
            for device_id, device_info in devices.items():
                if device_info.get("device_type") == "android" and device_info.get("fcm_token"):
                    fcm_token = device_info["fcm_token"]
                    print(f"✓ Found device: {device_id}")
                    print(f"✓ FCM token: {fcm_token[:30]}...")
                    return fcm_token

        print("Error: No Android devices with FCM token found")
        print()
        print("Make sure:")
        print("  1. Daylink app is installed on Android")
        print("  2. User is logged in")
        print("  3. App has registered FCM token")
        sys.exit(1)
    else:
        print(f"Error: Failed to get devices (HTTP {response.status_code})")
        print(response.text)
        sys.exit(1)

def send_fcm_notification(fcm_token: str, message: str, workspace_id: str) -> dict:
    """Send FCM notification using Firebase Admin SDK"""

    notification_id = str(uuid.uuid4())

    # FCM data payload (matches Android app expectations)
    data_payload = {
        "type": "backend_notification",
        "notification_id": notification_id,
        "message": message,
        "source_app": "Backend",
        "workspace_id": workspace_id
    }

    # Create FCM message
    fcm_message = messaging.Message(
        data=data_payload,
        token=fcm_token,
        android=messaging.AndroidConfig(
            priority="high",
            ttl=timedelta(hours=1)
        )
    )

    print()
    print("=" * 60)
    print("Sending FCM Notification")
    print("=" * 60)
    print(f"Message: {message}")
    print(f"Workspace ID: {workspace_id}")
    print(f"Notification ID: {notification_id}")
    print(f"FCM Token: {fcm_token[:30]}...")
    print()

    try:
        # Send message
        response = messaging.send(fcm_message)

        print("✓ FCM notification sent successfully!")
        print(f"✓ Message ID: {response}")
        print()

        return {
            "success": True,
            "message_id": response,
            "notification_id": notification_id
        }

    except Exception as e:
        print(f"✗ Failed to send FCM notification: {e}")
        return {
            "success": False,
            "error": str(e)
        }

def main():
    import argparse

    parser = argparse.ArgumentParser(
        description="Send test FCM notification to Android device",
        formatter_class=argparse.RawDescriptionHelpFormatter,
        epilog="""
Examples:
  # Send test notification
  %(prog)s -t "JWT_TOKEN" -w "WORKSPACE_ID" -m "Hello from FCM!"

  # With environment variables
  export JWT_TOKEN="your-token"
  export WORKSPACE_ID="your-workspace-id"
  %(prog)s -m "Test notification"

Expected Results:
  1. System notification appears on Android (1-2 seconds)
  2. TTS plays message to headphones (1-3 seconds)
  3. Notification saved to database (encrypted)
  4. Notification appears in app Notifications tab

Verify with logcat:
  adb logcat | grep -E "FirebaseMessaging|BackgroundTts|NotificationList"
        """
    )

    parser.add_argument(
        "-t", "--token",
        help="JWT authentication token",
        default=os.environ.get("JWT_TOKEN")
    )

    parser.add_argument(
        "-w", "--workspace",
        help="Workspace UUID",
        default=os.environ.get("WORKSPACE_ID")
    )

    parser.add_argument(
        "-m", "--message",
        help="Notification message",
        required=True
    )

    parser.add_argument(
        "-u", "--url",
        help="Backend URL (default: http://185.120.71.223:8000)",
        default=os.environ.get("BACKEND_URL", "http://185.120.71.223:8000")
    )

    parser.add_argument(
        "--fcm-token",
        help="FCM device token (if known, skips device lookup)"
    )

    args = parser.parse_args()

    # Validate required args
    if not args.token:
        print("Error: JWT token required. Use -t or set JWT_TOKEN environment variable")
        sys.exit(1)

    if not args.workspace:
        print("Error: Workspace ID required. Use -w or set WORKSPACE_ID environment variable")
        sys.exit(1)

    # Initialize Firebase
    initialize_firebase()
    print()

    # Get FCM token
    if args.fcm_token:
        fcm_token = args.fcm_token
        print(f"Using provided FCM token: {fcm_token[:30]}...")
    else:
        fcm_token = get_device_fcm_token(args.url, args.token)

    print()

    # Send notification
    result = send_fcm_notification(fcm_token, args.message, args.workspace)

    if result["success"]:
        print("=" * 60)
        print("Expected Results on Android Device")
        print("=" * 60)
        print("1. System notification appears in status bar")
        print("2. TTS voice reads message aloud (if headphones connected)")
        print("3. Notification saved to encrypted database")
        print("4. Notification appears in Daylink app → Notifications tab")
        print()
        print("Verify with Android logs:")
        print("  adb logcat | grep -E 'FirebaseMessaging|BackgroundTts'")
        print()
        sys.exit(0)
    else:
        print()
        print("FCM notification failed")
        sys.exit(1)

if __name__ == "__main__":
    main()
