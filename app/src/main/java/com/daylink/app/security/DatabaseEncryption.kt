// security/DatabaseEncryption.kt
package com.daylink.app.security

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import java.security.SecureRandom

/**
 * DatabaseEncryption - Manages database passphrase for SQLCipher encryption
 *
 * ## Feature 020: Notion-Inspired UI Refactoring
 * Provides AES-256-CBC encryption for entire Room database using SQLCipher.
 * Passphrase is stored securely in EncryptedSharedPreferences backed by Android Keystore.
 *
 * ## Security Features
 * - **Encryption**: AES-256-GCM for passphrase storage (Android Keystore)
 * - **Passphrase**: 256-bit (32 bytes) random passphrase generated once
 * - **Storage**: EncryptedSharedPreferences with hardware-backed keys (StrongBox if available)
 * - **Key Isolation**: Each app instance has unique passphrase, cannot be extracted
 *
 * ## Usage
 * ```kotlin
 * val passphrase = DatabaseEncryption.getDatabasePassphrase(context)
 * val factory = SupportFactory(passphrase)
 * Room.databaseBuilder(context, AppDatabase::class.java, "app.db")
 *     .openHelperFactory(factory)
 *     .build()
 * ```
 *
 * ## Performance
 * - First call: ~100ms (generates and stores passphrase)
 * - Subsequent calls: ~10ms (reads from EncryptedSharedPreferences cache)
 * - Database overhead: +10% query latency due to encryption/decryption
 *
 * ## Failure Handling
 * If Android Keystore becomes unavailable (rare):
 * - App logs error to Crashlytics
 * - User shown error message prompting device unlock or app reinstall
 * - Database remains encrypted and inaccessible until key restored
 *
 * @see KeystoreManager for MasterKey generation
 */
object DatabaseEncryption {

    private const val PREFS_NAME = "daylink_db_encryption"
    private const val KEY_DB_PASSPHRASE = "db_passphrase"
    private const val PASSPHRASE_LENGTH_BYTES = 32 // 256-bit

    /**
     * Get database passphrase for SQLCipher encryption
     * Generates new passphrase on first call, returns cached value on subsequent calls
     *
     * @param context Application context
     * @return 256-bit passphrase as ByteArray
     * @throws SecurityException if Android Keystore becomes unavailable
     */
    fun getDatabasePassphrase(context: Context): ByteArray {
        try {
            val prefs = getEncryptedSharedPreferences(context)

            // Check if passphrase already exists
            val existingPassphrase = prefs.getString(KEY_DB_PASSPHRASE, null)
            if (existingPassphrase != null) {
                return Base64.decode(existingPassphrase, Base64.NO_WRAP)
            }

            // Generate new passphrase
            return generateNewPassphrase(prefs)

        } catch (e: Exception) {
            // Log to Crashlytics for debugging
            com.google.firebase.crashlytics.FirebaseCrashlytics.getInstance().apply {
                setCustomKey("error_type", "database_encryption_failure")
                setCustomKey("error_message", e.message ?: "Unknown error")
                recordException(e)
            }

            throw SecurityException(
                "Failed to access database encryption key. " +
                "Please ensure device is unlocked and try again.",
                e
            )
        }
    }

    /**
     * Check if database passphrase exists (for migration scenarios)
     *
     * @param context Application context
     * @return true if passphrase already generated
     */
    fun hasPassphrase(context: Context): Boolean {
        return try {
            val prefs = getEncryptedSharedPreferences(context)
            prefs.contains(KEY_DB_PASSPHRASE)
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Clear database passphrase (WARNING: will make existing encrypted database unreadable)
     * Only use for testing or when intentionally resetting the database
     *
     * @param context Application context
     */
    @Suppress("unused")
    fun clearPassphrase(context: Context) {
        try {
            val prefs = getEncryptedSharedPreferences(context)
            prefs.edit().remove(KEY_DB_PASSPHRASE).apply()

            com.google.firebase.crashlytics.FirebaseCrashlytics.getInstance().apply {
                setCustomKey("event", "database_passphrase_cleared")
                setCustomKey("timestamp", System.currentTimeMillis())
            }
        } catch (e: Exception) {
            com.google.firebase.crashlytics.FirebaseCrashlytics.getInstance().recordException(e)
        }
    }

    /**
     * Get EncryptedSharedPreferences instance backed by Android Keystore
     *
     * @param context Application context
     * @return EncryptedSharedPreferences instance
     */
    private fun getEncryptedSharedPreferences(context: Context): SharedPreferences {
        val masterKey = KeystoreManager.getMasterKey(context)

        return EncryptedSharedPreferences.create(
            context,
            PREFS_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    /**
     * Generate new 256-bit passphrase and store in EncryptedSharedPreferences
     *
     * @param prefs EncryptedSharedPreferences instance
     * @return Generated passphrase as ByteArray
     */
    private fun generateNewPassphrase(prefs: SharedPreferences): ByteArray {
        val passphrase = ByteArray(PASSPHRASE_LENGTH_BYTES)
        SecureRandom().nextBytes(passphrase)

        // Store Base64-encoded passphrase
        val base64Passphrase = Base64.encodeToString(passphrase, Base64.NO_WRAP)
        prefs.edit().putString(KEY_DB_PASSPHRASE, base64Passphrase).apply()

        // Log passphrase generation to Crashlytics (for debugging, not actual passphrase)
        com.google.firebase.crashlytics.FirebaseCrashlytics.getInstance().apply {
            setCustomKey("event", "database_passphrase_generated")
            setCustomKey("passphrase_length_bytes", PASSPHRASE_LENGTH_BYTES)
            setCustomKey("hardware_backed", KeystoreManager.isKeyHardwareBacked())
            setCustomKey("timestamp", System.currentTimeMillis())
        }

        return passphrase
    }
}
