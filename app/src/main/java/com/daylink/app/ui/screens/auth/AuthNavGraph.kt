package com.daylink.app.ui.screens.auth

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.*
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController

/**
 * T038: AuthNavGraph - Navigation graph for authentication flow
 *
 * Implements conditional routing based on user's authentication method configuration.
 * Includes MethodChoiceScreen for PASSWORD_OR_OTP method.
 *
 * Routes:
 * - "email_entry" → EmailEntryScreen (starting destination)
 * - "password/{email}" → PasswordEntryScreen
 * - "otp_request/{email}" → OtpRequestScreen
 * - "otp_verify/{email}/{expiresAt}" → OtpVerifyScreen
 * - "email_verification/{email}" → EmailVerificationScreen
 * - "method_choice/{email}" → MethodChoiceScreen (PASSWORD_OR_OTP only)
 *
 * Conditional Routing Logic:
 * - PASSWORD_ONLY → PasswordEntryScreen
 * - OTP_ONLY → OtpRequestScreen (auto-request OTP)
 * - PASSWORD_OR_OTP → MethodChoiceScreen (user chooses password or OTP)
 * - PASSWORD_THEN_OTP → PasswordEntryScreen, then OtpRequestScreen after success
 *
 * @param onAuthSuccess Callback when authentication is complete
 *
 * Reference: data-model.md Section 3 (navigation logic), quickstart.md Scenario 4,
 *           FR-039 (back navigation), FR-040 (data preservation)
 */
@Composable
fun AuthNavGraph(
    onAuthSuccess: () -> Unit = {}
) {
    val navController = rememberNavController()
    val authViewModel: AuthViewModel = hiltViewModel()
    val authState by authViewModel.authState.collectAsState()

    NavHost(
        navController = navController,
        startDestination = "email_entry"
    ) {
        // Email Entry Screen (starting point) - Feature 016: Backend URL Configuration
        composable("email_entry") {
            EmailEntryScreen(
                authState = authState,
                authViewModel = authViewModel,
                onEmailSubmit = { email ->
                    authViewModel.checkAuthConfig(email)
                },
                onNavigateToPassword = {
                    val email = (authState as? AuthState.EmailEntered)?.email ?: ""
                    navController.navigate("password/$email") {
                        // Don't clear back stack, allow back navigation
                    }
                },
                onNavigateToOtpRequest = {
                    val email = (authState as? AuthState.EmailEntered)?.email ?: ""
                    navController.navigate("otp_request/$email?autoRequest=true") {
                        // Auto-request OTP for OTP_ONLY method
                    }
                },
                onNavigateToMethodChoice = {
                    val email = (authState as? AuthState.EmailEntered)?.email ?: ""
                    navController.navigate("method_choice/$email")
                }
            )
        }

        // Password Entry Screen
        composable(
            route = "password/{email}",
            arguments = listOf(navArgument("email") { type = NavType.StringType })
        ) { backStackEntry ->
            val email = backStackEntry.arguments?.getString("email") ?: ""

            PasswordEntryScreen(
                email = email,
                authState = authState,
                onPasswordSubmit = { password, rememberMe ->
                    authViewModel.loginWithPassword(email, password, rememberMe)
                },
                onLoginSuccess = onAuthSuccess,
                onNavigateToEmailVerification = {
                    navController.navigate("email_verification/$email") {
                        // Remove password screen from back stack for security
                        popUpTo("email_entry") { inclusive = false }
                    }
                },
                onNavigateToOtpRequest = {
                    // 2FA: Password succeeded, now need OTP
                    navController.navigate("otp_request/$email") {
                        // Keep password screen in back stack
                    }
                },
                onNavigateBack = {
                    navController.popBackStack()
                }
            )
        }

        // OTP Request Screen
        composable(
            route = "otp_request/{email}?autoRequest={autoRequest}",
            arguments = listOf(
                navArgument("email") { type = NavType.StringType },
                navArgument("autoRequest") {
                    type = NavType.BoolType
                    defaultValue = false
                }
            )
        ) { backStackEntry ->
            val email = backStackEntry.arguments?.getString("email") ?: ""
            val autoRequest = backStackEntry.arguments?.getBoolean("autoRequest") ?: false

            OtpRequestScreen(
                email = email,
                authState = authState,
                onRequestOtp = {
                    authViewModel.requestOtp(email)
                },
                onNavigateToOtpVerify = {
                    val otpState = authState as? AuthState.OtpRequested
                    if (otpState != null) {
                        navController.navigate("otp_verify/$email/${otpState.expiresAt}") {
                            // Remove OTP request from back stack to prevent double requests
                            popUpTo("otp_request/$email") { inclusive = true }
                        }
                    }
                },
                onNavigateBack = {
                    navController.popBackStack()
                }
            )
        }

        // OTP Verify Screen
        composable(
            route = "otp_verify/{email}/{expiresAt}",
            arguments = listOf(
                navArgument("email") { type = NavType.StringType },
                navArgument("expiresAt") { type = NavType.LongType }
            )
        ) { backStackEntry ->
            val email = backStackEntry.arguments?.getString("email") ?: ""
            val expiresAt = backStackEntry.arguments?.getLong("expiresAt") ?: 0L

            OtpVerifyScreen(
                email = email,
                otpExpiresAt = expiresAt,
                purpose = "login", // Default purpose, can be parameterized
                authState = authState,
                onVerifyOtp = { code ->
                    // Use loginWithOtp for OTP-only login (doesn't require authentication)
                    authViewModel.loginWithOtp(email, code, rememberMe = false)
                },
                onRequestNewCode = {
                    // Navigate back to OTP request screen
                    navController.popBackStack()
                },
                onNavigateBack = {
                    navController.popBackStack()
                },
                onVerificationSuccess = onAuthSuccess
            )
        }

        // Email Verification Screen
        composable(
            route = "email_verification/{email}",
            arguments = listOf(navArgument("email") { type = NavType.StringType })
        ) { backStackEntry ->
            val email = backStackEntry.arguments?.getString("email") ?: ""

            EmailVerificationScreen(
                email = email,
                authState = authState,
                onVerifyCode = { code ->
                    // For email verification during login, use loginWithOtp instead of verifyOtp
                    // because the user doesn't have authentication tokens yet
                    authViewModel.loginWithOtp(email, code, rememberMe = false)
                },
                onResendCode = {
                    authViewModel.requestOtp(email)
                },
                onVerificationSuccess = onAuthSuccess
            )
        }

        // Method Choice Screen (for PASSWORD_OR_OTP authentication method)
        composable(
            route = "method_choice/{email}",
            arguments = listOf(navArgument("email") { type = NavType.StringType })
        ) { backStackEntry ->
            val email = backStackEntry.arguments?.getString("email") ?: ""

            MethodChoiceScreen(
                email = email,
                onChoosePassword = {
                    navController.navigate("password/$email")
                },
                onChooseOtp = {
                    navController.navigate("otp_request/$email?autoRequest=false")
                },
                onNavigateBack = {
                    navController.popBackStack()
                }
            )
        }
    }
}

/**
 * MethodChoiceScreen - Allows user to choose between password or OTP authentication
 *
 * Displayed when user's authentication method is PASSWORD_OR_OTP.
 *
 * @param email User email
 * @param onChoosePassword Callback when user chooses password login
 * @param onChooseOtp Callback when user chooses OTP login
 * @param onNavigateBack Callback to navigate back
 *
 * Reference: quickstart.md Scenario 4 (PASSWORD_OR_OTP method)
 */
@Composable
fun MethodChoiceScreen(
    email: String,
    onChoosePassword: () -> Unit = {},
    onChooseOtp: () -> Unit = {},
    onNavigateBack: () -> Unit = {}
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        // Title
        Text(
            text = "Choose Login Method",
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.onSurface
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = email,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(48.dp))

        // Password login button
        Button(
            onClick = onChoosePassword,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
        ) {
            Text("Login with Password")
        }

        Spacer(modifier = Modifier.height(16.dp))

        // OTP login button
        OutlinedButton(
            onClick = onChooseOtp,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
        ) {
            Text("Login with Email Code")
        }

        Spacer(modifier = Modifier.height(32.dp))

        // Explanation text
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant
            )
        ) {
            Column(
                modifier = Modifier.padding(16.dp)
            ) {
                Text(
                    text = "Password: ",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Quick access with your password",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = "Email Code: ",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Secure login with a code sent to your email",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // Back button
        TextButton(onClick = onNavigateBack) {
            Text("Use different email")
        }
    }
}
