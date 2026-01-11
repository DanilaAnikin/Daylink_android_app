// security/KeystoreManager.kt
package com.daylink.app.security

import android.content.Context
import android.os.Build
import android.security.keystore.KeyInfo
import androidx.security.crypto.MasterKey
import java.security.KeyStore
import javax.crypto.SecretKeyFactory

/**
 * KeystoreManager - Manages Android Keystore integration for encryption keys
 *
 * ## Feature 020: Notion-Inspired UI Refactoring
 * Provides hardware-backed encryption key management for database encryption.
 * Uses Android Keystore system to store cryptographic keys in secure hardware (TEE/StrongBox).
 *
 * ## Security Architecture
 * - **Hardware-Backed Keys**: Keys stored in Trusted Execution Environment (TEE) or StrongBox
 * - **Key Isolation**: Keys cannot be extracted from device, even with root access
 * - **Encryption**: AES-256-GCM for key wrapping
 * - **Authentication**: No user authentication required (background access needed for sync)
 *
 * ## StrongBox Support
 * - Android 9+ (API 28+): Dedicated hardware security module (Titan M chip on Pixel devices)
 * - Android 6-8: Standard TEE (Trusty/Qsee)
 * - Android 5 and below: Software-only keystore (not hardware-backed)
 *
 * ## Key Hierarchy
 * ```
 * Android Keystore (Hardware)
 *     ↓
 * MasterKey (AES-256-GCM)
 *     ↓
 * EncryptedSharedPreferences
 *     ↓
 * Database Passphrase (256-bit)
 *     ↓
 * SQLCipher Database (AES-256-CBC)
 * ```
 *
 * ## Performance
 * - Key generation: ~200ms (one-time on first app launch)
 * - Key access: ~10ms (cached by EncryptedSharedPreferences)
 * - Hardware operations: +5ms latency vs software encryption
 *
 * ## Failure Recovery
 * If key becomes unavailable (device lock change, factory reset):
 * - EncryptedSharedPreferences will throw exception
 * - App prompts user to unlock device
 * - If unrecoverable, app prompts for database reset (data loss)
 *
 * @see DatabaseEncryption for passphrase management
 */
object KeystoreManager {

    private const val MASTER_KEY_ALIAS = "daylink_master_key_v2"
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"

    /**
     * Get MasterKey for EncryptedSharedPreferences
     * Creates new key on first call, returns existing key on subsequent calls
     *
     * @param context Application context
     * @return MasterKey instance for encryption
     * @throws SecurityException if key generation fails
     */
    fun getMasterKey(context: Context): MasterKey {
        return try {
            MasterKey.Builder(context, MASTER_KEY_ALIAS)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .setRequestStrongBoxBacked(isStrongBoxSupported())  // Use StrongBox if available
                .setUserAuthenticationRequired(false)  // Allow background access for sync
                .build()

        } catch (e: Exception) {
            // Log to Crashlytics
            com.google.firebase.crashlytics.FirebaseCrashlytics.getInstance().apply {
                setCustomKey("error_type", "master_key_generation_failure")
                setCustomKey("error_message", e.message ?: "Unknown error")
                setCustomKey("device_api_level", Build.VERSION.SDK_INT)
                setCustomKey("strongbox_supported", isStrongBoxSupported())
                recordException(e)
            }

            throw SecurityException(
                "Failed to create encryption key. Please ensure device is unlocked.",
                e
            )
        }
    }

    /**
     * Check if MasterKey is hardware-backed (stored in TEE/StrongBox)
     * Returns false if keys are software-only (API < 23) or if check fails
     *
     * @return true if key is hardware-backed
     */
    fun isKeyHardwareBacked(): Boolean {
        return try {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
                // Android 5 and below: software-only keystore
                return false
            }

            val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER)
            keyStore.load(null)

            // Check if key exists
            if (!keyStore.containsAlias(MASTER_KEY_ALIAS)) {
                return false
            }

            // Get key information
            val secretKey = keyStore.getKey(MASTER_KEY_ALIAS, null) as javax.crypto.SecretKey
            val factory = SecretKeyFactory.getInstance(secretKey.algorithm, KEYSTORE_PROVIDER)
            val keyInfo = factory.getKeySpec(secretKey, KeyInfo::class.java) as? KeyInfo

            keyInfo?.isInsideSecureHardware == true

        } catch (e: Exception) {
            // Log error but don't throw - this is informational only
            com.google.firebase.crashlytics.FirebaseCrashlytics.getInstance().recordException(e)
            false
        }
    }

    /**
     * Check if StrongBox hardware security module is supported
     * StrongBox provides dedicated tamper-resistant hardware (Titan M chip on Pixel devices)
     *
     * @return true if StrongBox is available (API 28+)
     */
    fun isStrongBoxSupported(): Boolean {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.P  // Android 9+
    }

    /**
     * Get security level summary for debugging/logging
     *
     * @return Security level description
     */
    fun getSecurityLevel(): String {
        return when {
            isStrongBoxSupported() && isKeyHardwareBacked() ->
                "StrongBox (Dedicated HSM)"

            isKeyHardwareBacked() ->
                "Hardware-backed TEE"

            Build.VERSION.SDK_INT >= Build.VERSION_CODES.M ->
                "Software Keystore (API 23+)"

            else ->
                "Software Keystore (API < 23)"
        }
    }

    /**
     * Handle key unavailability scenario
     * Called when MasterKey cannot be accessed (rare scenario)
     *
     * Possible causes:
     * - User changed device lock type (pattern → PIN)
     * - Device factory reset with selective restore
     * - Android Keystore corruption (very rare)
     *
     * Recovery options:
     * 1. Prompt user to unlock device
     * 2. Wait for system to restore key
     * 3. Clear app data (last resort - data loss)
     *
     * @param context Application context
     * @param error Original exception
     * @return Human-readable error message
     */
    fun handleKeyUnavailable(context: Context, error: Exception): String {
        com.google.firebase.crashlytics.FirebaseCrashlytics.getInstance().apply {
            setCustomKey("event", "key_unavailable")
            setCustomKey("error_message", error.message ?: "Unknown error")
            setCustomKey("device_api_level", Build.VERSION.SDK_INT)
            setCustomKey("security_level", getSecurityLevel())
            recordException(error)
        }

        return when {
            Build.VERSION.SDK_INT < Build.VERSION_CODES.M ->
                "Encryption not supported on this device (Android 6+ required)"

            error.message?.contains("KeyStore") == true ->
                "Device encryption keys unavailable. Please unlock device and try again."

            error.message?.contains("User authentication") == true ->
                "Please unlock your device to access encrypted data"

            else ->
                "Encryption error. Please restart the app or clear app data."
        }
    }

    /**
     * Get MasterKey for notification encryption with user authentication
     * Creates new key on first call, returns existing key on subsequent calls
     *
     * **Feature**: 033 - Android Notifications System (Phase 2 - T019A)
     *
     * **Authentication Requirements**:
     * - User must authenticate via biometric or PIN/password within last 30 seconds
     * - StrongBox backing enabled if available (Android 9+)
     * - Key invalidated if user adds new biometric/changes PIN
     *
     * **Use Case**: Notification message encryption (requires user presence)
     *
     * @param context Application context
     * @return MasterKey instance for notification encryption
     * @throws SecurityException if key generation fails or user not authenticated
     */
    fun getNotificationMasterKey(context: Context): MasterKey {
        return try {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
                // Fallback to non-authenticated key for Android 5 and below
                return getMasterKey(context)
            }

            val notificationKeyAlias = "${MASTER_KEY_ALIAS}_notifications"

            MasterKey.Builder(context, notificationKeyAlias)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .setRequestStrongBoxBacked(isStrongBoxSupported())  // Use StrongBox if available
                .setUserAuthenticationRequired(true, 30)  // Require auth within last 30 seconds
                .build()

        } catch (e: Exception) {
            // Log to Crashlytics
            com.google.firebase.crashlytics.FirebaseCrashlytics.getInstance().apply {
                setCustomKey("error_type", "notification_master_key_generation_failure")
                setCustomKey("error_message", e.message ?: "Unknown error")
                setCustomKey("device_api_level", Build.VERSION.SDK_INT)
                setCustomKey("strongbox_supported", isStrongBoxSupported())
                recordException(e)
            }

            throw SecurityException(
                "Failed to create notification encryption key. Please unlock device with biometric or PIN.",
                e
            )
        }
    }

    /**
     * Delete MasterKey (WARNING: makes encrypted data unreadable)
     * Only use for testing or when intentionally resetting encryption
     *
     * @return true if key deleted successfully
     */
    @Suppress("unused")
    fun deleteMasterKey(): Boolean {
        return try {
            val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER)
            keyStore.load(null)

            if (keyStore.containsAlias(MASTER_KEY_ALIAS)) {
                keyStore.deleteEntry(MASTER_KEY_ALIAS)

                com.google.firebase.crashlytics.FirebaseCrashlytics.getInstance().apply {
                    setCustomKey("event", "master_key_deleted")
                    setCustomKey("timestamp", System.currentTimeMillis())
                }

                true
            } else {
                false
            }
        } catch (e: Exception) {
            com.google.firebase.crashlytics.FirebaseCrashlytics.getInstance().recordException(e)
            false
        }
    }
}
