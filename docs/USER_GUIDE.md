# Android App User Guide

## Table of Contents
1. [Server Configuration](#server-configuration)
2. [Connecting to Your Daylink Instance](#connecting-to-your-daylink-instance)
3. [Switching Instances](#switching-instances)
4. [Local Development](#local-development)
5. [Troubleshooting](#troubleshooting)

## Server Configuration

The Daylink Android app uses an intelligent instance discovery system to automatically configure all service URLs (backend API, authentication, authclient, and Gitea) from a single instance URL. This eliminates the need for manual port configuration and makes it easy to connect to any Daylink instance.

### How It Works

When you enter an instance URL, the app:
1. Contacts the backend API at `/api/v1/instance/discovery`
2. Automatically discovers all service URLs
3. Saves the configuration for future use
4. Establishes a secure connection

**Discovered Services:**
- **Backend API URL** - For data operations (projects, issues, notifications)
- **Auth Service URL** - For authentication (login, token management)
- **Authclient URL** - For external service connections (Google, Gitea)
- **Gitea URL** - For Git repository access

## Connecting to Your Daylink Instance

### Default Setup (Official Instance)

1. Open the Daylink Android app
2. On the login screen, tap **"Sign in with Daylink"**
3. The app uses the official production instance by default
4. Sign in with your credentials
5. You're ready to go!

### Custom Instance Setup

If you're using a self-hosted or custom Daylink instance:

1. **Open the app** on the login screen
2. **Tap "Use custom server"** button
3. **Enter your instance URL** in the text field:
   - **Production:** `team.daylink.ai`
   - **Staging:** `staging.daylink.ai`
   - **Custom:** `your-company.daylink.ai`
4. **Tap "Sign in with Daylink"**
5. **Wait for discovery** - The app automatically discovers all service URLs (takes 1-3 seconds)
6. **Sign in** with your credentials for the instance
7. **Done!** - Your configuration is saved for future launches

**Example URLs:**
```
Production:  team.daylink.ai
Staging:     staging.daylink.ai
Enterprise:  daylink.yourcompany.com
Custom:      custom-instance.example.com
```

**Important Notes:**
- Do NOT include `https://` prefix - the app adds it automatically
- Do NOT include trailing slashes - the app normalizes URLs
- Do NOT include port numbers - the app uses standard HTTPS (port 443)
- URLs are case-insensitive but will be lowercased automatically

## Switching Instances

You can easily switch between different Daylink instances without reinstalling the app.

### How to Switch

1. **Log out** of the current instance:
   - Go to **Settings** → **Account** → **Logout**
2. On the login screen, **tap "Use custom server"**
3. **Enter the new instance URL**:
   - Example: `staging.daylink.ai` → `team.daylink.ai`
4. **Tap "Sign in with Daylink"**
5. **Sign in** with your credentials for the new instance
6. The app updates all service URLs automatically

**What Happens When You Switch:**
- Your authentication token for the old instance is cleared
- All service URLs are updated to point to the new instance
- Local data (projects, issues) from the old instance remains cached
- You must sign in with credentials for the new instance

**Important Security Note:**
- Each instance has its own authentication system
- You cannot use a token from one instance on another
- This is by design to prevent security vulnerabilities

## Local Development

Developers can use the Android app with local backend servers running on their development machine.

### Setup for Local Development

1. **Find your local IP address**:
   ```bash
   # Linux/Mac
   ip addr show wlan0 | grep inet
   ifconfig | grep inet

   # Windows
   ipconfig | findstr IPv4
   ```

2. **Use your local IP in the app**:
   - Example: `192.168.1.100` (replace with your actual IP)

3. **Enter the IP on login screen**:
   - Tap **"Use custom server"**
   - Enter: `192.168.1.100`
   - Tap **"Sign in with Daylink"**

4. **Instance discovery will attempt port-based URLs**:
   - If discovery fails, the app automatically falls back to port-based URLs:
     - **Backend:** `http://192.168.1.100:8000`
     - **Auth:** `http://192.168.1.100:8001`
     - **Authclient:** `http://192.168.1.100:8003`
     - **Gitea:** `http://192.168.1.100:3002`

### Network Requirements

- Your Android device must be on the **same network** as your development machine
- Ensure your firewall allows connections to the backend ports (8000, 8001, etc.)
- For Android emulator, use `10.0.2.2` instead of `localhost` to access the host machine

**Android Emulator Special Case:**
```
Instead of:  localhost:8000
Use:         10.0.2.2:8000
```

The `10.0.2.2` address is a special alias for the host machine when using the Android emulator.

## Troubleshooting

### Failed to connect to server

**Problem:** "Failed to connect to server" error when entering instance URL

**Possible Causes:**
- Instance URL is incorrect or misspelled
- No internet connection
- Daylink instance is offline or unreachable
- Firewall blocking the connection

**Solution:**
1. **Verify the URL** - Check spelling and format
2. **Check internet connection** - Ensure you have Wi-Fi or mobile data
3. **Test in browser** - Open `https://[your-instance-url]` in a browser to verify it's reachable
4. **Try again later** - The instance may be temporarily down for maintenance

### Invalid URL format

**Problem:** "Invalid URL format" error when entering instance URL

**Causes:**
- URL includes protocol prefix (`https://`)
- URL includes path or trailing slash (`/`)
- URL is not a valid domain name

**Solution:**
1. **Remove protocol prefix**:
   - ❌ Wrong: `https://team.daylink.ai`
   - ✅ Correct: `team.daylink.ai`

2. **Remove trailing slashes**:
   - ❌ Wrong: `team.daylink.ai/`
   - ✅ Correct: `team.daylink.ai`

3. **Use valid domain or IP**:
   - ✅ Valid: `team.daylink.ai`, `192.168.1.100`, `custom.example.com`
   - ❌ Invalid: `not a valid url`, `http:/example`, `192.168.1`

### Authentication Issues

**Problem:** Cannot sign in after entering correct credentials

**Possible Causes:**
- Using credentials for a different instance
- Instance authentication server is misconfigured
- Network connectivity issues during login
- Instance uses a different authentication provider

**Solution:**
1. **Verify credentials** - Ensure you're using the correct username/password for this instance
2. **Check instance URL** - Confirm you're connecting to the correct instance
3. **Contact admin** - If you're using a self-hosted instance, contact your administrator
4. **Try the web interface** - Open `https://[your-instance-url]` in a browser and try logging in there

### Localhost Detection Error

**Problem:** "Localhost URLs are not allowed" error in production builds

**Cause:**
- You entered `localhost` or `127.0.0.1` as the instance URL
- Production builds block localhost for security reasons

**Solution:**
1. **Use your local network IP** instead of localhost:
   - ❌ Wrong: `localhost`, `127.0.0.1`
   - ✅ Correct: `192.168.1.100`, `10.0.0.5`

2. **Find your IP address** (see [Local Development](#local-development) section above)

3. **For Android emulator only**, use the special alias:
   - ✅ Emulator: `10.0.2.2`

**Note:** Debug builds allow localhost for development convenience.

### Instance Discovery Failed

**Problem:** "Instance discovery failed" error with fallback to port-based URLs

**What This Means:**
- The backend's `/api/v1/instance/discovery` endpoint is unavailable
- The app automatically falls back to standard port-based URLs
- This is normal for local development setups

**Solution:**
1. **Continue with fallback** - The app will work with port-based URLs
2. **Verify backend is running** - Check that your backend server is running on port 8000
3. **Check backend logs** - Ensure the discovery endpoint is enabled
4. **Update backend** - Older backend versions may not have the discovery endpoint

### Slow Connection or Timeouts

**Problem:** App takes too long to connect or shows timeout errors

**Possible Causes:**
- Slow network connection
- Instance server is overloaded
- Geographic distance to server

**Solution:**
1. **Check network speed** - Run a speed test on your device
2. **Try mobile data** - If on Wi-Fi, try switching to mobile data
3. **Wait and retry** - Server may be temporarily overloaded
4. **Contact admin** - Report slow performance to instance administrator

### Data Not Syncing After Instance Switch

**Problem:** Old data still visible after switching instances

**Explanation:**
- This is expected behavior
- Local data is cached and persists across instance switches
- The app shows cached data until you sync with the new instance

**Solution:**
1. **Pull to refresh** - Swipe down in lists to trigger sync
2. **Force sync** - Go to **Settings** → **Sync** → **Sync Now**
3. **Clear app data** - For a clean slate:
   - Go to device **Settings** → **Apps** → **Daylink** → **Storage** → **Clear Data**
   - ⚠️ Warning: This deletes all local data and logs you out

### Cannot Switch Back to Previous Instance

**Problem:** Error when trying to reconnect to a previous instance

**Cause:**
- Authentication token for old instance was cleared (security feature)
- Instance configuration changed since last connection

**Solution:**
1. **Re-authenticate** - Sign in again with credentials for the instance
2. **Verify instance URL** - Ensure the URL hasn't changed
3. **Check instance availability** - Confirm the instance is still online

### App Crashes on Startup After Instance Change

**Problem:** App crashes immediately after changing instance URL

**Cause:**
- Android Keystore corruption (rare)
- Invalid configuration saved

**Solution:**
1. **Clear app data**:
   - Device **Settings** → **Apps** → **Daylink** → **Storage** → **Clear Data**
2. **Restart app** and reconfigure instance URL
3. **If persists**, reinstall the app:
   ```bash
   adb uninstall com.daylink.app
   adb install app/build/outputs/apk/debug/app-debug.apk
   ```

## Getting Help

If you encounter issues not covered in this guide:

1. **Check the main README** - See [README.md](../README.md) for general troubleshooting
2. **Search GitHub Issues** - Check if the issue is already reported
3. **Enable debug logging**:
   ```bash
   adb logcat -s DaylinkAuth DaylinkNetwork DaylinkConfig
   ```
4. **Create an issue** on GitHub with:
   - Instance URL (sanitized if necessary)
   - Steps to reproduce
   - Logcat output
   - Android version and device model

## Additional Resources

- **Main Documentation:** [README.md](../README.md)
- **Architecture Guide:** [architecture.md](architecture.md)
- **Troubleshooting:** [troubleshooting.md](troubleshooting.md)
- **API Integration:** [api-integration.md](api-integration.md)
