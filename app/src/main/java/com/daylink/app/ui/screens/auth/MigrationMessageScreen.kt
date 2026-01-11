package com.daylink.app.ui.screens.auth

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.daylink.app.ui.theme.AppTheme

/**
 * MigrationMessageScreen - Full-screen modal migration message
 *
 * Purpose: Display migration message to users upgrading from WebView-based
 * authentication to AppAuth OIDC authentication. Explains benefits and guides
 * user through re-authentication process.
 *
 * Key Features:
 * - Full-screen modal (cannot be dismissed)
 * - Clear title: "Enhanced Security Update"
 * - Benefits explanation (password managers, biometric auth, faster login)
 * - Single "Continue" button to proceed with re-authentication
 * - Responsive layout (handles landscape and portrait)
 * - Accessibility support (screen reader friendly)
 *
 * User Flow:
 * 1. User updates app to OIDC version with legacy WebView tokens
 * 2. App detects migration needed (via WebViewToOidcMigration)
 * 3. This screen appears before MainActivity
 * 4. User reads benefits and taps "Continue"
 * 5. App clears legacy tokens and launches OIDC login
 * 6. After successful login, screen never appears again
 *
 * Feature: 029-android-oidc-authentication
 * Reference: specs/029-android-oidc-authentication/spec.md (User Story 3)
 *
 * @param onContinue Callback when user taps "Continue" button
 */
@Composable
fun MigrationMessageScreen(
    onContinue: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Spacer for vertical centering
            Spacer(modifier = Modifier.height(32.dp))

            // Content section (title, icon, benefits)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.weight(1f)
            ) {
                // Security icon
                Icon(
                    imageVector = Icons.Default.Security,
                    contentDescription = "Security update icon",
                    modifier = Modifier.size(80.dp),
                    tint = MaterialTheme.colorScheme.primary
                )

                Spacer(modifier = Modifier.height(24.dp))

                // Title
                Text(
                    text = "Enhanced Security Update",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onBackground
                )

                Spacer(modifier = Modifier.height(16.dp))

                // Subtitle
                Text(
                    text = "We've upgraded Daylink's authentication system to provide better security and a smoother login experience.",
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
                )

                Spacer(modifier = Modifier.height(32.dp))

                // Benefits list
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    BenefitItem(
                        title = "Password Manager Support",
                        description = "Use Google Password Manager, Bitwarden, 1Password, and other password managers for seamless login."
                    )

                    BenefitItem(
                        title = "Biometric Authentication",
                        description = "Sign in faster with fingerprint or face unlock when using your saved passwords."
                    )

                    BenefitItem(
                        title = "Enhanced Security",
                        description = "Industry-standard OAuth 2.0 authentication with advanced security features."
                    )

                    BenefitItem(
                        title = "Faster Login",
                        description = "Streamlined authentication flow with native browser integration."
                    )
                }

                Spacer(modifier = Modifier.height(24.dp))

                // Re-authentication notice
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "You'll need to sign in again to activate these improvements. Your data and settings will remain unchanged.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            // Continue button (bottom)
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(modifier = Modifier.height(24.dp))

                Button(
                    onClick = onContinue,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Text(
                        text = "Continue to Sign In",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Footer text
                Text(
                    text = "This is a one-time update",
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f)
                )

                Spacer(modifier = Modifier.height(32.dp))
            }
        }
    }
}

/**
 * BenefitItem - Composable for displaying a single benefit with checkmark
 *
 * @param title Benefit title (e.g., "Password Manager Support")
 * @param description Benefit description explaining the feature
 */
@Composable
private fun BenefitItem(
    title: String,
    description: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        // Checkmark icon
        Surface(
            modifier = Modifier.size(24.dp),
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.primaryContainer
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxSize()
            ) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        // Benefit text
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
            )
        }
    }
}

/**
 * Preview for MigrationMessageScreen (Light theme)
 */
@Preview(
    name = "Migration Message Screen - Light",
    showBackground = true,
    showSystemUi = true
)
@Composable
private fun MigrationMessageScreenPreview() {
    AppTheme(darkTheme = false) {
        MigrationMessageScreen(
            onContinue = {}
        )
    }
}

/**
 * Preview for MigrationMessageScreen (Dark theme)
 */
@Preview(
    name = "Migration Message Screen - Dark",
    showBackground = true,
    showSystemUi = true
)
@Composable
private fun MigrationMessageScreenDarkPreview() {
    AppTheme(darkTheme = true) {
        MigrationMessageScreen(
            onContinue = {}
        )
    }
}

/**
 * Preview for BenefitItem component
 */
@Preview(
    name = "Benefit Item",
    showBackground = true
)
@Composable
private fun BenefitItemPreview() {
    AppTheme {
        Surface(
            modifier = Modifier.padding(16.dp)
        ) {
            BenefitItem(
                title = "Password Manager Support",
                description = "Use Google Password Manager, Bitwarden, 1Password, and other password managers for seamless login."
            )
        }
    }
}
