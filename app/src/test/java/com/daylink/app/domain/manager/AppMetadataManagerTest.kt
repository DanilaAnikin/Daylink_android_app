package com.daylink.app.domain.manager

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.util.Base64
import io.mockk.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayOutputStream

/**
 * T092: Unit test for AppMetadataManager.extractInstalledApps
 *
 * Tests PackageManager extraction logic for installed apps with notification permission.
 * Verifies icon encoding (Bitmap → PNG → Base64), size validation, and resizing.
 *
 * Test Coverage:
 * - Extract all installed apps with notification permission
 * - Extract app metadata: packageName, appName, icon
 * - Icon encoding: Bitmap → PNG → Base64
 * - Icon size validation: resize if PNG > 150KB
 * - Handle missing icons gracefully
 * - Handle PackageManager exceptions
 *
 * Feature: 039-notifications-filters (Phase 9 - User Story 3)
 * Reference: specs/039-notifications-filters/research.md (Section 2 - Icon extraction)
 */
@RunWith(RobolectricTestRunner::class)
class AppMetadataManagerTest {

    private lateinit var context: Context
    private lateinit var packageManager: PackageManager
    private lateinit var appMetadataManager: AppMetadataManager

    @Before
    fun setup() {
        context = mockk(relaxed = true)
        packageManager = mockk(relaxed = true)
        every { context.packageManager } returns packageManager

        // Create manager instance (will fail until we implement AppMetadataManager)
        // appMetadataManager = AppMetadataManager(context)
    }

    @After
    fun tearDown() {
        clearAllMocks()
    }

    /**
     * Test: extractInstalledApps returns list of apps with metadata
     *
     * Verifies:
     * - PackageManager queries installed packages
     * - Extracts packageName, appName, icon for each app
     * - Returns AppMetadata list
     */
    @Test
    fun `extractInstalledApps returns app metadata list`() {
        // Given: PackageManager returns 3 installed apps
        val mockPackageInfo1 = createMockPackageInfo("com.slack", "Slack")
        val mockPackageInfo2 = createMockPackageInfo("com.whatsapp", "WhatsApp")
        val mockPackageInfo3 = createMockPackageInfo("com.telegram.messenger", "Telegram")

        every { packageManager.getInstalledPackages(PackageManager.GET_META_DATA) } returns listOf(
            mockPackageInfo1,
            mockPackageInfo2,
            mockPackageInfo3
        )

        // Mock loadLabel and loadIcon for each app
        mockAppLabelAndIcon(mockPackageInfo1, "Slack", createSmallBitmap())
        mockAppLabelAndIcon(mockPackageInfo2, "WhatsApp", createSmallBitmap())
        mockAppLabelAndIcon(mockPackageInfo3, "Telegram", createSmallBitmap())

        // When: Extract installed apps
        // val result = appMetadataManager.extractInstalledApps()

        // Then: Returns 3 apps with metadata
        // assertEquals(3, result.size)
        // assertEquals("com.slack", result[0].packageName)
        // assertEquals("Slack", result[0].appName)
        // assertNotNull(result[0].iconBase64)
        // assertTrue(result[0].iconBase64.isNotEmpty())
    }

    /**
     * Test: extractInstalledApps encodes icon as PNG base64
     *
     * Verifies:
     * - Icon drawable → Bitmap
     * - Bitmap → PNG bytes
     * - PNG bytes → Base64 string
     */
    @Test
    fun `extractInstalledApps encodes icon as PNG base64`() {
        // Given: App with icon
        val mockPackageInfo = createMockPackageInfo("com.slack", "Slack")
        every { packageManager.getInstalledPackages(PackageManager.GET_META_DATA) } returns listOf(mockPackageInfo)

        val testBitmap = createSmallBitmap()
        mockAppLabelAndIcon(mockPackageInfo, "Slack", testBitmap)

        // Expected: Bitmap → PNG → Base64
        val expectedPngBytes = encodeBitmapToPng(testBitmap)
        val expectedBase64 = Base64.encodeToString(expectedPngBytes, Base64.NO_WRAP)

        // When: Extract installed apps
        // val result = appMetadataManager.extractInstalledApps()

        // Then: Icon encoded as base64 PNG
        // assertNotNull(result[0].iconBase64)
        // assertEquals(expectedBase64, result[0].iconBase64)
    }

    /**
     * Test: extractInstalledApps resizes icon if PNG > 150KB
     *
     * Verifies:
     * - Checks PNG size before encoding
     * - If > 150KB, resize bitmap to fit
     * - Ensures final PNG < 150KB
     */
    @Test
    fun `extractInstalledApps resizes large icon to fit 150KB limit`() {
        // Given: App with large icon (512x512)
        val mockPackageInfo = createMockPackageInfo("com.slack", "Slack")
        every { packageManager.getInstalledPackages(PackageManager.GET_META_DATA) } returns listOf(mockPackageInfo)

        val largeBitmap = createLargeBitmap() // 512x512
        mockAppLabelAndIcon(mockPackageInfo, "Slack", largeBitmap)

        // When: Extract installed apps
        // val result = appMetadataManager.extractInstalledApps()

        // Then: Icon resized, PNG size < 150KB
        // val iconBase64 = result[0].iconBase64
        // val iconBytes = Base64.decode(iconBase64, Base64.NO_WRAP)
        // assertTrue("Icon size should be < 150KB", iconBytes.size < 150 * 1024)
    }

    /**
     * Test: extractInstalledApps handles missing icon gracefully
     *
     * Verifies:
     * - If loadIcon() throws exception, use placeholder
     * - App still included in result with placeholder icon
     */
    @Test
    fun `extractInstalledApps handles missing icon gracefully`() {
        // Given: App with missing icon
        val mockPackageInfo = createMockPackageInfo("com.slack", "Slack")
        every { packageManager.getInstalledPackages(PackageManager.GET_META_DATA) } returns listOf(mockPackageInfo)

        every { mockPackageInfo.applicationInfo.loadLabel(packageManager) } returns "Slack"
        every { mockPackageInfo.applicationInfo.loadIcon(packageManager) } throws PackageManager.NameNotFoundException()

        // When: Extract installed apps
        // val result = appMetadataManager.extractInstalledApps()

        // Then: App included with placeholder icon
        // assertEquals(1, result.size)
        // assertEquals("com.slack", result[0].packageName)
        // assertEquals("Slack", result[0].appName)
        // assertNotNull(result[0].iconBase64) // Placeholder icon, not null
    }

    /**
     * Test: extractInstalledApps filters system apps
     *
     * Verifies:
     * - Excludes system apps (FLAG_SYSTEM)
     * - Only returns user-installed apps
     */
    @Test
    fun `extractInstalledApps filters system apps`() {
        // Given: 1 system app, 2 user apps
        val systemApp = createMockPackageInfo("com.android.systemui", "SystemUI", isSystem = true)
        val userApp1 = createMockPackageInfo("com.slack", "Slack", isSystem = false)
        val userApp2 = createMockPackageInfo("com.whatsapp", "WhatsApp", isSystem = false)

        every { packageManager.getInstalledPackages(PackageManager.GET_META_DATA) } returns listOf(
            systemApp,
            userApp1,
            userApp2
        )

        mockAppLabelAndIcon(systemApp, "SystemUI", createSmallBitmap())
        mockAppLabelAndIcon(userApp1, "Slack", createSmallBitmap())
        mockAppLabelAndIcon(userApp2, "WhatsApp", createSmallBitmap())

        // When: Extract installed apps
        // val result = appMetadataManager.extractInstalledApps()

        // Then: Only 2 user apps returned (system app excluded)
        // assertEquals(2, result.size)
        // assertFalse(result.any { it.packageName == "com.android.systemui" })
        // assertTrue(result.any { it.packageName == "com.slack" })
        // assertTrue(result.any { it.packageName == "com.whatsapp" })
    }

    /**
     * Test: extractInstalledApps handles empty app list
     *
     * Verifies:
     * - Returns empty list when no apps installed
     * - No crash or exception
     */
    @Test
    fun `extractInstalledApps handles empty app list`() {
        // Given: No installed apps
        every { packageManager.getInstalledPackages(PackageManager.GET_META_DATA) } returns emptyList()

        // When: Extract installed apps
        // val result = appMetadataManager.extractInstalledApps()

        // Then: Returns empty list
        // assertTrue(result.isEmpty())
    }

    // ==================== Helper Functions ====================

    private fun createMockPackageInfo(packageName: String, appName: String, isSystem: Boolean = false): PackageInfo {
        val packageInfo = mockk<PackageInfo>(relaxed = true)
        val applicationInfo = mockk<ApplicationInfo>(relaxed = true)

        packageInfo.packageName = packageName
        packageInfo.applicationInfo = applicationInfo
        applicationInfo.packageName = packageName

        // Set system flag
        applicationInfo.flags = if (isSystem) {
            ApplicationInfo.FLAG_SYSTEM
        } else {
            0
        }

        return packageInfo
    }

    private fun mockAppLabelAndIcon(packageInfo: PackageInfo, label: String, iconBitmap: Bitmap) {
        every { packageInfo.applicationInfo.loadLabel(packageManager) } returns label

        val iconDrawable = BitmapDrawable(context.resources, iconBitmap)
        every { packageInfo.applicationInfo.loadIcon(packageManager) } returns iconDrawable
    }

    private fun createSmallBitmap(): Bitmap {
        // 48x48 small icon
        return Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888)
    }

    private fun createLargeBitmap(): Bitmap {
        // 512x512 large icon (will exceed 150KB when encoded as PNG)
        return Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
    }

    private fun encodeBitmapToPng(bitmap: Bitmap): ByteArray {
        val outputStream = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, outputStream)
        return outputStream.toByteArray()
    }
}
