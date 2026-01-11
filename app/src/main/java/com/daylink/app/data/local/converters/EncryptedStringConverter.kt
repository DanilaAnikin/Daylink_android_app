package com.daylink.app.data.local.converters

import androidx.room.TypeConverter
import com.daylink.app.data.security.EncryptionManager
import kotlinx.coroutines.runBlocking
import timber.log.Timber

/**
 * Room TypeConverter for encrypted string fields.
 *
 * **Feature**: 031 - Fix Notification System (Phase 16 - User Story 4: Secure Data Storage)
 * **Task**: T124
 *
 * **Purpose**: Automatically encrypt/decrypt string fields annotated with @TypeConverter
 * in Room entities before saving/loading from SQLite database.
 *
 * **Algorithm**: AES-256-GCM via EncryptionManager (Android Keystore)
 *
 * **Usage**:
 * ```kotlin
 * @Entity(tableName = "notifications")
 * @TypeConverters(EncryptedStringConverter::class)
 * data class NotificationEntity(
 *     @ColumnInfo(name = "message")
 *     @TypeConverters(EncryptedStringConverter::class)
 *     val message: String // Automatically encrypted in DB
 * )
 * ```
 *
 * **Database Storage Format**: Base64(IV || ciphertext || tag)
 * - Plaintext "Hello" → Base64 ciphertext (~60 chars)
 * - NULL remains NULL (no encryption)
 * - Empty string → empty ciphertext
 *
 * **Thread Safety**: Uses runBlocking for coroutine-to-sync bridge
 * (Room queries run on background threads, safe to block)
 *
 * **Error Handling**:
 * - Encryption failure: Logs error, returns plaintext (degraded mode)
 * - Decryption failure: Logs error, returns "[ENCRYPTED_DATA]" placeholder
 *
 * @property encryptionManager Injected EncryptionManager instance
 */
class EncryptedStringConverter(
    private val encryptionManager: EncryptionManager
) {

    companion object {
        private const val DECRYPTION_ERROR_PLACEHOLDER = "[ENCRYPTED_DATA]"
    }

    /**
     * Convert plaintext to encrypted Base64 string for database storage.
     *
     * **Called By**: Room when inserting/updating entity with encrypted field
     *
     * **Process**:
     * 1. Check if plaintext is null or empty → return as-is
     * 2. Call encryptionManager.encrypt(plaintext)
     * 3. Return Base64-encoded ciphertext
     *
     * **Error Handling**: If encryption fails, log error and return plaintext
     * (degraded mode - allows app to continue but data not encrypted)
     *
     * @param plaintext Plaintext string to encrypt (nullable)
     * @return Base64-encoded ciphertext or null if input is null
     */
    @TypeConverter
    fun encrypt(plaintext: String?): String? {
        if (plaintext.isNullOrEmpty()) {
            return plaintext // NULL and empty strings not encrypted
        }

        return try {
            // Use runBlocking to bridge suspend function to sync Room query
            // Room queries already run on background thread, safe to block
            runBlocking {
                encryptionManager.encrypt(plaintext)
            }
        } catch (e: Exception) {
            // Encryption failure: log error and return plaintext (degraded mode)
            Timber.e(e, "Failed to encrypt string (length: ${plaintext.length}). Storing plaintext.")
            plaintext
        }
    }

    /**
     * Convert encrypted Base64 string from database to plaintext.
     *
     * **Called By**: Room when querying entity with encrypted field
     *
     * **Process**:
     * 1. Check if ciphertext is null or empty → return as-is
     * 2. Call encryptionManager.decrypt(ciphertext)
     * 3. Return decrypted plaintext
     *
     * **Error Handling**: If decryption fails (tampering, corrupted data, missing key),
     * log error and return placeholder "[ENCRYPTED_DATA]" to prevent app crash
     *
     * @param encryptedBase64 Base64-encoded ciphertext from database (nullable)
     * @return Decrypted plaintext or placeholder if decryption fails
     */
    @TypeConverter
    fun decrypt(encryptedBase64: String?): String? {
        if (encryptedBase64.isNullOrEmpty()) {
            return encryptedBase64 // NULL and empty strings not decrypted
        }

        return try {
            // Use runBlocking to bridge suspend function to sync Room query
            // Room queries already run on background thread, safe to block
            runBlocking {
                encryptionManager.decrypt(encryptedBase64)
            }
        } catch (e: Exception) {
            // Decryption failure: log error and return placeholder
            // Prevents app crash but indicates data is encrypted and unreadable
            Timber.e(e, "Failed to decrypt string (length: ${encryptedBase64.length}). Returning placeholder.")
            DECRYPTION_ERROR_PLACEHOLDER
        }
    }
}

/**
 * Factory for creating EncryptedStringConverter instances.
 *
 * **Purpose**: Room requires TypeConverter to have a no-arg constructor or be
 * provided via @TypeConverters annotation. This factory allows Hilt dependency
 * injection of EncryptionManager.
 *
 * **Usage**:
 * ```kotlin
 * @Module
 * @InstallIn(SingletonComponent::class)
 * object DatabaseModule {
 *     @Provides
 *     @Singleton
 *     fun provideEncryptedStringConverter(
 *         encryptionManager: EncryptionManager
 *     ): EncryptedStringConverter {
 *         return EncryptedStringConverter(encryptionManager)
 *     }
 * }
 * ```
 */
object EncryptedStringConverterFactory {
    /**
     * Create EncryptedStringConverter with provided EncryptionManager.
     *
     * @param encryptionManager Injected EncryptionManager instance
     * @return EncryptedStringConverter ready for Room database
     */
    fun create(encryptionManager: EncryptionManager): EncryptedStringConverter {
        return EncryptedStringConverter(encryptionManager)
    }
}
