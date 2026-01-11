package com.daylink.app.ui.screens.onboarding

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import timber.log.Timber

/**
 * Onboarding screen for POST_NOTIFICATIONS permission request (Phase 19).
 *
 * **Feature**: 031 - Fix Notification System (User Story 7: Proper Permission Handling)
 * **Tasks**: T151-T153, T156
 *
 * **Functionality:**
 * - Request POST_NOTIFICATIONS permission on Android 13+ (API 33+)
 * - Show contextual explanation before requesting permission (FR-035)
 * - Handle permission grant: Navigate to main app
 * - Handle permission denial: Show "Open Settings" dialog (SC-009)
 * - Skip permission request on Android 12- (API 32-)
 *
 * **UI Layout:**
 * - Icon: Notification bell icon
 * - Title: "Enable Notifications"
 * - Contextual Explanation: "Enable notifications to receive real-time updates about your workspace activity" (FR-035)
 * - Button: "Enable Notifications" (requests permission)
 * - Dialog (on denial): "Permission Denied" with "Open Settings" button
 *
 * **Permission Flow (Android 13+):**
 * 1. Check if permission already granted → proceed to main app
 * 2. Show contextual explanation (FR-035)
 * 3. User clicks "Enable Notifications" button
 * 4. System permission dialog shown
 * 5a. Grant → Navigate to main app (onPermissionGranted callback)
 * 5b. Deny → Show "Open Settings" dialog (SC-009)
 *
 * **Android 12- Behavior:**
 * - Permission not required on Android 12- (API 32-)
 * - Automatically proceeds to main app (onPermissionGranted callback)
 * - No permission request shown
 *
 * **Security:**
 * - Uses ActivityResultContracts.RequestPermission() (recommended approach)
 * - Permission check via ContextCompat.checkSelfPermission()
 * - Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU check (T153)
 *
 * @param onPermissionGranted Callback when permission granted or not required (navigate to main app)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnboardingScreen(
    onPermissionGranted: () -> Unit
) {
    val context = LocalContext.current

    // State: Track if permission denied (to show settings dialog)
    var showSettingsDialog by remember { mutableStateOf(false) }

    // T153: Check if permission required (Android 13+ only)
    val isPermissionRequired = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    // Check if permission already granted
    val isPermissionGranted = remember {
        if (isPermissionRequired) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true // Permission not required on Android 12-
        }
    }

    // T151: Permission request launcher using rememberLauncherForActivityResult
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            // Permission granted → Navigate to main app
            Timber.i("POST_NOTIFICATIONS permission granted")
            onPermissionGranted()
        } else {
            // Permission denied → Show settings dialog (SC-009)
            Timber.w("POST_NOTIFICATIONS permission denied")
            showSettingsDialog = true
        }
    }

    // If permission already granted or not required, proceed immediately
    LaunchedEffect(isPermissionGranted) {
        if (isPermissionGranted) {
            Timber.i("POST_NOTIFICATIONS permission already granted or not required (API ${Build.VERSION.SDK_INT})")
            onPermissionGranted()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Setup") },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // Icon
            Icon(
                imageVector = Icons.Default.Notifications,
                contentDescription = "Notifications",
                modifier = Modifier.size(80.dp),
                tint = MaterialTheme.colorScheme.primary
            )

            Spacer(modifier = Modifier.height(24.dp))

            // Title
            Text(
                text = "Enable Notifications",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(16.dp))

            // T152: Contextual explanation (FR-035)
            Text(
                text = "Enable notifications to receive real-time updates about your workspace activity",
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Additional context
            Text(
                text = "Stay informed about tasks, projects, and team updates without opening the app.",
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Light
            )

            Spacer(modifier = Modifier.height(32.dp))

            // Enable Notifications button
            Button(
                onClick = {
                    // T153: Only request permission on Android 13+ (API 33+)
                    if (isPermissionRequired) {
                        Timber.d("Requesting POST_NOTIFICATIONS permission")
                        permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        Timber.d("POST_NOTIFICATIONS permission not required on API ${Build.VERSION.SDK_INT}")
                        onPermissionGranted()
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
            ) {
                Text(
                    text = "Enable Notifications",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Help text
            Text(
                text = if (isPermissionRequired) {
                    "You'll be asked to allow Daylink to send you notifications. This helps you stay updated on workspace activity."
                } else {
                    "Notifications are enabled by default on your Android version."
                },
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    // T156: "Open Settings" dialog when permission denied
    if (showSettingsDialog) {
        AlertDialog(
            onDismissRequest = { showSettingsDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Default.Notifications,
                    contentDescription = "Notifications"
                )
            },
            title = {
                Text(
                    text = "Permission Denied",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "Notification permission is required to receive real-time updates. " +
                            "You can enable it in Settings → Apps → Daylink → Notifications.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        // Open app settings
                        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = Uri.fromParts("package", context.packageName, null)
                        }
                        context.startActivity(intent)
                        showSettingsDialog = false
                    }
                ) {
                    Text("Open Settings")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showSettingsDialog = false }
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}
