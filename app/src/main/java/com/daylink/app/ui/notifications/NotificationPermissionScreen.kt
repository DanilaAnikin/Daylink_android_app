package com.daylink.app.ui.notifications

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.daylink.app.services.NotificationListenerService

/**
 * Jetpack Compose screen for requesting notification listener permission.
 *
 * **Feature**: 033 - Android Notifications System (updated from Feature 030)
 * **Task**: T087
 *
 * **Functionality**:
 * - Explains notification capture feature to user
 * - Guides user to Settings → Notification Access
 * - Opens system notification listener settings when user taps button
 * - Checks permission status on lifecycle resume (when user returns from Settings)
 * - Navigates to main app when permission granted
 *
 * **UI Layout**:
 * - Icon: Notification bell icon
 * - Title: "Enable Notification Capture"
 * - Description: Explains what notifications will be captured and why
 * - Button: "Open Settings" (opens system notification listener settings)
 * - Status indicator: Shows current permission state
 *
 * **Permission Check**:
 * - Uses NotificationListenerService.isPermissionGranted()
 * - Checks ComponentName against NotificationManager.enabledNotificationListeners
 * - Automatically navigates away when permission granted
 *
 * **Lifecycle Integration**:
 * - Recheck permission on Lifecycle.Event.ON_RESUME
 * - Handles user returning from Settings app
 * - Shows toast "Permission granted!" when permission detected
 *
 * **Navigation**:
 * - onPermissionGranted callback: Called when permission is granted
 * - onSkip callback: Called if user wants to skip (optional)
 *
 * @param onPermissionGranted Callback when permission is granted (navigate to main app)
 * @param onSkip Optional callback if user wants to skip this step
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationPermissionScreen(
    onPermissionGranted: () -> Unit,
    onSkip: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    // Track permission state
    var isPermissionGranted by remember {
        mutableStateOf(NotificationListenerService.isPermissionGranted(context))
    }

    // Check permission on lifecycle resume (when user returns from Settings)
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val wasGranted = isPermissionGranted
                isPermissionGranted = NotificationListenerService.isPermissionGranted(context)

                // Show toast and navigate if permission was just granted
                if (!wasGranted && isPermissionGranted) {
                    Toast.makeText(
                        context,
                        "Notification permission granted!",
                        Toast.LENGTH_SHORT
                    ).show()
                    onPermissionGranted()
                }
            }
        }

        lifecycleOwner.lifecycle.addObserver(observer)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Navigate immediately if permission already granted
    LaunchedEffect(isPermissionGranted) {
        if (isPermissionGranted) {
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
                text = "Enable Notification Capture",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Description
            Text(
                text = "Daylink captures notifications from your apps to provide context-aware assistance. " +
                        "Notifications are processed locally and synced to your personal workspace.",
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Privacy note
            Text(
                text = "Your notification data is encrypted and never shared without your permission.",
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Light
            )

            Spacer(modifier = Modifier.height(32.dp))

            // Permission status
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = if (isPermissionGranted) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.errorContainer
                    }
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isPermissionGranted) {
                            "Permission Granted"
                        } else {
                            "Permission Not Granted"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = if (isPermissionGranted) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onErrorContainer
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Open Settings button
            Button(
                onClick = {
                    NotificationListenerService.openSettings(context)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                enabled = !isPermissionGranted
            ) {
                Text(
                    text = if (isPermissionGranted) {
                        "Permission Granted"
                    } else {
                        "Open Settings"
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Skip button (optional)
            if (onSkip != null) {
                TextButton(
                    onClick = onSkip,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Skip for now",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Help text
            Text(
                text = "In Settings, find \"Daylink\" in the list and toggle the switch to enable notification access.",
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
