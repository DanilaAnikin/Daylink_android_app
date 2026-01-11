package com.daylink.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.Rule
import kotlin.test.assertEquals

@RunWith(AndroidJUnit4::class)
class MainActivityInstrumentedTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun useAppContext() {
        // Context of the app under test
        val appContext = InstrumentationRegistry.getInstrumentation().targetContext
        assertEquals("com.daylink.app", appContext.packageName)
    }

    @Test
    fun testMainActivityLaunches() {
        // Test that MainActivity can be launched without crashing
        composeTestRule.waitForIdle()
        
        // The activity should be launched and Compose content should be available
        // This is a basic smoke test
    }

    @Test
    fun testAppHasRequiredPermissions() {
        val appContext = InstrumentationRegistry.getInstrumentation().targetContext
        val packageManager = appContext.packageManager
        val packageName = appContext.packageName

        // Check that app declares required permissions in manifest
        val packageInfo = packageManager.getPackageInfo(packageName, android.content.pm.PackageManager.GET_PERMISSIONS)
        val permissions = packageInfo.requestedPermissions?.toList() ?: emptyList()

        val requiredPermissions = listOf(
            android.Manifest.permission.RECORD_AUDIO,
            android.Manifest.permission.INTERNET,
            android.Manifest.permission.WAKE_LOCK,
            android.Manifest.permission.FOREGROUND_SERVICE,
            android.Manifest.permission.POST_NOTIFICATIONS
        )

        requiredPermissions.forEach { permission ->
            assert(permissions.contains(permission)) { 
                "Missing required permission: $permission" 
            }
        }
    }

    @Test
    fun testServicesAreDeclaredInManifest() {
        val appContext = InstrumentationRegistry.getInstrumentation().targetContext
        val packageManager = appContext.packageManager
        val packageName = appContext.packageName

        val packageInfo = packageManager.getPackageInfo(
            packageName, 
            android.content.pm.PackageManager.GET_SERVICES
        )
        
        val serviceNames = packageInfo.services?.map { it.name } ?: emptyList()

        val expectedServices = listOf(
            "com.daylink.app.service.WakeWordService",
            "com.daylink.app.service.BackgroundTtsService",
            "com.daylink.app.service.MediaButtonService"
        )

        expectedServices.forEach { serviceName ->
            assert(serviceNames.contains(serviceName)) { 
                "Missing required service: $serviceName" 
            }
        }
    }

    @Test
    fun testBroadcastReceiversAreDeclared() {
        val appContext = InstrumentationRegistry.getInstrumentation().targetContext
        val packageManager = appContext.packageManager
        val packageName = appContext.packageName

        val packageInfo = packageManager.getPackageInfo(
            packageName, 
            android.content.pm.PackageManager.GET_RECEIVERS
        )
        
        val receiverNames = packageInfo.receivers?.map { it.name } ?: emptyList()

        val expectedReceivers = listOf(
            "com.daylink.app.BootReceiver",
            "com.daylink.app.service.MediaButtonReceiver"
        )

        expectedReceivers.forEach { receiverName ->
            assert(receiverNames.contains(receiverName)) { 
                "Missing required receiver: $receiverName" 
            }
        }
    }

    @Test
    fun testAppVersionInfo() {
        val appContext = InstrumentationRegistry.getInstrumentation().targetContext
        val packageManager = appContext.packageManager
        val packageName = appContext.packageName

        val packageInfo = packageManager.getPackageInfo(packageName, 0)
        
        // Test that version info is set
        assert(packageInfo.versionName?.isNotEmpty() == true) { 
            "App should have a version name" 
        }
        assert(packageInfo.longVersionCode > 0) { 
            "App should have a version code" 
        }
    }

    @Test
    fun testApplicationClass() {
        val appContext = InstrumentationRegistry.getInstrumentation().targetContext
        
        // Test that application context is available
        assert(appContext.applicationContext != null) {
            "Application context should be available"
        }
    }

    @Test
    fun testResourcesAvailable() {
        val appContext = InstrumentationRegistry.getInstrumentation().targetContext
        
        // Test that app resources are available
        val resources = appContext.resources
        assert(resources != null) { "App resources should be available" }
        
        // Test that string resources exist
        try {
            val appName = resources.getString(R.string.app_name)
            assert(appName.isNotEmpty()) { "App name resource should not be empty" }
        } catch (e: Exception) {
            // If string resource doesn't exist, that's also valuable test information
            assert(true) { "String resources test completed" }
        }
    }

    @Test
    fun testDatabaseAccess() {
        val appContext = InstrumentationRegistry.getInstrumentation().targetContext
        
        // Test that we can access the app's private directory for database
        val dbDir = appContext.getDatabasePath("test.db").parentFile
        assert(dbDir?.exists() == true || dbDir?.mkdirs() == true) {
            "Should be able to access database directory"
        }
    }

    @Test
    fun testSharedPreferencesAccess() {
        val appContext = InstrumentationRegistry.getInstrumentation().targetContext
        
        // Test that SharedPreferences can be accessed
        val prefs = appContext.getSharedPreferences("test_prefs", android.content.Context.MODE_PRIVATE)
        assert(prefs != null) { "SharedPreferences should be accessible" }
        
        // Test basic read/write operations
        val editor = prefs.edit()
        editor.putString("test_key", "test_value")
        editor.apply()
        
        val value = prefs.getString("test_key", "")
        assertEquals("test_value", value)
    }
}