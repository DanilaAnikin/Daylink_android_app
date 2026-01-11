# UI Tests (Espresso) - Authentication Screens

This directory contains Espresso-based UI tests for the native Android authentication feature.

## Overview

UI tests validate user interactions, screen navigation, form validation, and visual feedback across all authentication screens.

## Test Coverage

### T048: Email Entry and Validation
**Location**: `EmailEntryScreenTest.kt`
**Test Cases**:
1. Open EmailEntryScreen → enter invalid email → verify inline error
2. Enter valid email → tap Continue → loading spinner shows
3. Email validation regex (RFC 5322)
4. Error messages display correctly
5. Loading indicator appears during API call

**Key Assertions**:
- Email validation works
- Error messages display inline
- Loading spinner visible during network call
- Continue button enabled/disabled based on validation

### T049: Password Entry with Show/Hide Toggle
**Location**: `PasswordEntryScreenTest.kt`
**Test Cases**:
1. Open PasswordEntryScreen → enter password (masked)
2. Tap show icon → verify password visible
3. Tap hide icon → verify masked again
4. Remember Me checkbox functional
5. Tap Login button

**Key Assertions**:
- Password masking works by default
- Show/hide toggle functions correctly
- Remember Me checkbox state updates
- Login button enabled when password entered

### T050: OTP Countdown Timer
**Location**: `OtpVerifyScreenTest.kt`
**Test Cases**:
1. Open OtpVerifyScreen with expiresAt (10 min)
2. Verify timer displays "09:59"
3. Wait 1 second → verify "09:58"
4. Fast-forward to 0:00 → verify "Request New Code" enabled
5. OTP input accepts only digits

**Key Assertions**:
- Countdown timer accurate
- Timer updates every second
- "Request New Code" button enabled when expired
- OTP input validation (6 digits only)

### T051: Offline Error Handling
**Location**: `OfflineAuthTest.kt`
**Test Cases**:
1. Enable airplane mode → open EmailEntryScreen
2. Enter email → tap Continue
3. Verify error banner "No internet connection"
4. Verify all controls disabled
5. Disable airplane mode → verify controls re-enabled

**Key Assertions**:
- Offline detection works
- Error banner displays
- All form controls disabled when offline
- Controls re-enabled when network restored

### T052: Back Navigation Preserves Data
**Location**: `NavigationTest.kt`
**Test Cases**:
1. Enter email → navigate to password screen
2. Press back button → verify email still populated
3. Navigate forward again → enter password
4. Press back → verify email preserved (password cleared for security)

**Key Assertions**:
- Back navigation works
- Email data preserved
- Password data cleared on back (security)
- No data loss during navigation

## Running UI Tests

### Prerequisites
- Android device or emulator (API 24+)
- Backend server running
- Internet connection enabled

### Execute All UI Tests
```bash
cd apps/android
./gradlew connectedAndroidTest
```

### Execute Specific Test
```bash
./gradlew connectedAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.daylink.app.ui.screens.auth.EmailEntryScreenTest
```

### Execute Tests on Specific Device
```bash
adb devices # List devices
./gradlew connectedAndroidTest -Pandroid.testInstrumentationRunnerArguments.deviceSerial=<device-id>
```

## Test Implementation Guide

### Example Test Structure

```kotlin
@RunWith(AndroidJUnit4::class)
class EmailEntryScreenTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Before
    fun setup() {
        // Navigate to EmailEntryScreen
        // Mock network responses if needed
    }

    @Test
    fun testEmailValidation() {
        // Test email input validation
        composeTestRule.onNodeWithTag("email_input")
            .performTextInput("invalid-email")

        composeTestRule.onNodeWithTag("continue_button")
            .performClick()

        composeTestRule.onNodeWithText("Invalid email format")
            .assertIsDisplayed()
    }

    @Test
    fun testLoadingSpinner() {
        // Test loading indicator
        composeTestRule.onNodeWithTag("email_input")
            .performTextInput("test@example.com")

        composeTestRule.onNodeWithTag("continue_button")
            .performClick()

        composeTestRule.onNodeWithTag("loading_indicator")
            .assertIsDisplayed()
    }
}
```

### Test Tags Required

Add these test tags to Compose components:

```kotlin
// EmailEntryScreen.kt
OutlinedTextField(
    modifier = Modifier.testTag("email_input"),
    // ...
)

Button(
    modifier = Modifier.testTag("continue_button"),
    // ...
)

CircularProgressIndicator(
    modifier = Modifier.testTag("loading_indicator")
)
```

## Test Configuration

### Add to `build.gradle.kts`

```kotlin
android {
    defaultConfig {
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    testOptions {
        animationsDisabled = true // Disable animations for faster tests
    }
}

dependencies {
    androidTestImplementation("androidx.compose.ui:ui-test-junit4:1.5.0")
    debugImplementation("androidx.compose.ui:ui-test-manifest:1.5.0")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.5.1")
    androidTestImplementation("androidx.test.ext:junit:1.1.5")
    androidTestImplementation("androidx.test:runner:1.5.2")
    androidTestImplementation("androidx.test:rules:1.5.0")
}
```

## Test Environment Setup

### Mock Backend Responses

Use OkHttp MockWebServer for API mocking:

```kotlin
private lateinit var mockWebServer: MockWebServer

@Before
fun setup() {
    mockWebServer = MockWebServer()
    mockWebServer.start()

    // Configure RetrofitClient to use mock server
    val baseUrl = mockWebServer.url("/").toString()
    // ... setup mock responses
}

@After
fun tearDown() {
    mockWebServer.shutdown()
}
```

### Network Condition Simulation

```kotlin
@Test
fun testOfflineBehavior() {
    // Enable airplane mode programmatically
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    // Use UiAutomator for system-level actions
    val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    device.openQuickSettings()
    // Toggle airplane mode...
}
```

## Acceptance Criteria

All UI tests must pass with:
- ✅ No crashes or ANRs
- ✅ All assertions pass
- ✅ Tests complete within 5 minutes total
- ✅ 60 FPS maintained during transitions
- ✅ Accessibility (TalkBack) compatible

## Troubleshooting

### Test Failures

**Issue**: Test cannot find UI element
**Solution**: Add `.printToLog("TAG")` to debug compose tree

**Issue**: Network mocking not working
**Solution**: Verify MockWebServer started on correct port

**Issue**: Flaky tests (random failures)
**Solution**: Add `waitForIdle()` after async operations

### Performance Issues

**Issue**: Tests running slowly
**Solution**: Disable animations in test options

**Issue**: Memory leaks
**Solution**: Clear Compose state in `@After` methods

## Manual Test Scenarios

See `quickstart.md` for complete manual testing guide covering all 12 scenarios.

## Test Metrics

Target metrics for UI tests:
- **Coverage**: >85% of UI code
- **Execution Time**: <5 minutes for full suite
- **Pass Rate**: 100% on target devices (API 24, 29, 34)
- **Flakiness**: <1% failure rate

## Next Steps

After UI tests pass:
1. Execute manual testing scenarios (T053)
2. Run performance validation (T054)
3. Security audit
4. Production rollout preparation

## References

- Jetpack Compose Testing: https://developer.android.com/jetpack/compose/testing
- Espresso Documentation: https://developer.android.com/training/testing/espresso
- quickstart.md: Manual testing scenarios
- tasks.md: Complete task breakdown
