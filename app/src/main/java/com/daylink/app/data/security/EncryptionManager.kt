package com.daylink.app.data.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Android Keystore-based encryption manager for notification message encryption.
 *
 * **Feature**: 031 - Fix Notification System (Phase 16 - User Story 4: Secure Data Storage)
 * **Tasks**: T120-T123
 *
 * **Algorithm**: AES-256-GCM (Authenticated Encryption with Associated Data)
 * **Key Storage**: Android Keystore (hardware-backed when available)
 * **IV**: 12 bytes, prepended to ciphertext
 * **Tag Length**: 128 bits (GCM authentication tag)
 *
 * **Security Features**:
 * - Hardware-backed key storage (TEE/Secure Element when available)
 * - Keys never leave Android Keystore
 * - GCM provides authenticity (prevents tampering)
 * - Unique IV per encryption (prevents replay attacks)
 *
 * **Threading**: All operations use Dispatchers.IO to avoid blocking main thread (FR-029, SC-003)
 *
 * **Usage**:
 * ```kotlin
 * val encryptionManager = EncryptionManager()
 * val plaintext = "Sensitive notification message"
 * val encrypted = encryptionManager.encrypt(plaintext) // Base64 string
 * val decrypted = encryptionManager.decrypt(encrypted) // Original plaintext
 * ```
 *
 * @property KEY_ALIAS Android Keystore key alias for notification encryption
 * @property KEYSTORE_PROVIDER Android Keystore provider name
 * @property TRANSFORMATION AES/GCM/NoPadding cipher transformation
 * @property IV_SIZE_BYTES GCM IV size (12 bytes standard)
 * @property TAG_LENGTH_BITS GCM authentication tag length (128 bits)
 */
@Singleton
class EncryptionManager @Inject constructor() {

    companion object {
        private const val KEY_ALIAS = "daylink_notification_key"
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val IV_SIZE_BYTES = 12
        private const val TAG_LENGTH_BITS = 128
    }

    private val keyStore: KeyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply {
        load(null)
    }

    init {
        // Generate key on first use if not exists
        if (!keyStore.containsAlias(KEY_ALIAS)) {
            generateKey()
        }
    }

    /**
     * Generate AES-256 key in Android Keystore.
     *
     * **Key Properties**:
     * - Algorithm: AES
     * - Size: 256 bits
     * - Block Mode: GCM
     * - Padding: None
     * - Purposes: Encrypt + Decrypt
     * - User Authentication: Not required (notifications need access even when locked)
     * - Invalidated on Enrollment: false (key persists across biometric changes)
     *
     * **Hardware Backing**: Key stored in TEE/Secure Element if available, otherwise software fallback.
     */
    private fun generateKey() {
        try {
            val keyGenerator = KeyGenerator.getInstance(
                KeyProperties.KEY_ALGORITHM_AES,
                KEYSTORE_PROVIDER
            )

            val keyGenParameterSpec = KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setUserAuthenticationRequired(false) // Notifications accessible when locked
                .setInvalidatedByBiometricEnrollment(false) // Key persists across biometric changes
                .build()

            keyGenerator.init(keyGenParameterSpec)
            keyGenerator.generateKey()

            Timber.d("Generated encryption key in Android Keystore (alias: $KEY_ALIAS)")
        } catch (e: Exception) {
            Timber.e(e, "Failed to generate encryption key")
            throw EncryptionException("Key generation failed", e)
        }
    }

    /**
     * Get secret key from Android Keystore.
     *
     * @return SecretKey for AES-256-GCM encryption
     * @throws EncryptionException if key not found or retrieval fails
     */
    private fun getSecretKey(): SecretKey {
        try {
            val entry = keyStore.getEntry(KEY_ALIAS, null)
            if (entry !is KeyStore.SecretKeyEntry) {
                throw EncryptionException("Key not found in Keystore (alias: $KEY_ALIAS)")
            }
            return entry.secretKey
        } catch (e: Exception) {
            Timber.e(e, "Failed to retrieve encryption key")
            throw EncryptionException("Key retrieval failed", e)
        }
    }

    /**
     * Encrypt plaintext string using AES-256-GCM.
     *
     * **Process**:
     * 1. Get secret key from Android Keystore
     * 2. Initialize Cipher in ENCRYPT_MODE (generates random IV)
     * 3. Encrypt plaintext
     * 4. Prepend IV to ciphertext (IV || ciphertext || tag)
     * 5. Base64 encode result
     *
     * **Output Format**: Base64(IV || ciphertext || tag)
     * - IV: 12 bytes
     * - Ciphertext: Variable length
     * - GCM Tag: 16 bytes (128 bits)
     *
     * **Thread Safety**: Uses Dispatchers.IO to avoid blocking main thread
     *
     * @param plaintext String to encrypt (notification message)
     * @return Base64-encoded encrypted data (IV || ciphertext || tag)
     * @throws EncryptionException if encryption fails
     */
    suspend fun encrypt(plaintext: String): String = withContext(Dispatchers.IO) {
        try {
            if (plaintext.isEmpty()) {
                return@withContext "" // Empty plaintext returns empty ciphertext
            }

            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getSecretKey())

            val iv = cipher.iv
            val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))

            // Prepend IV to ciphertext (IV || ciphertext || tag)
            val combined = ByteArray(iv.size + ciphertext.size)
            System.arraycopy(iv, 0, combined, 0, iv.size)
            System.arraycopy(ciphertext, 0, combined, iv.size, ciphertext.size)

            // Base64 encode
            val encoded = Base64.encodeToString(combined, Base64.NO_WRAP)
            Timber.v("Encrypted ${plaintext.length} chars → ${encoded.length} Base64 chars")
            encoded
        } catch (e: Exception) {
            Timber.e(e, "Encryption failed for plaintext length: ${plaintext.length}")
            throw EncryptionException("Encryption failed", e)
        }
    }

    /**
     * Decrypt Base64-encoded ciphertext using AES-256-GCM.
     *
     * **Process**:
     * 1. Base64 decode input
     * 2. Extract IV (first 12 bytes)
     * 3. Extract ciphertext (remaining bytes)
     * 4. Initialize Cipher in DECRYPT_MODE with IV and GCMParameterSpec
     * 5. Decrypt ciphertext (GCM automatically verifies authentication tag)
     * 6. Convert bytes to UTF-8 string
     *
     * **Input Format**: Base64(IV || ciphertext || tag)
     *
     * **GCM Tag Verification**: If ciphertext was tampered with, decryption throws
     * javax.crypto.AEADBadTagException (integrity check failure)
     *
     * **Thread Safety**: Uses Dispatchers.IO to avoid blocking main thread
     *
     * @param encryptedBase64 Base64-encoded encrypted data
     * @return Decrypted plaintext string
     * @throws EncryptionException if decryption fails (invalid ciphertext, tampering, or corrupted IV)
     */
    suspend fun decrypt(encryptedBase64: String): String = withContext(Dispatchers.IO) {
        try {
            if (encryptedBase64.isEmpty()) {
                return@withContext "" // Empty ciphertext returns empty plaintext
            }

            // Base64 decode
            val combined = Base64.decode(encryptedBase64, Base64.NO_WRAP)

            if (combined.size < IV_SIZE_BYTES) {
                throw EncryptionException("Invalid encrypted data: too short (expected >=$IV_SIZE_BYTES bytes, got ${combined.size})")
            }

            // Extract IV (first 12 bytes)
            val iv = ByteArray(IV_SIZE_BYTES)
            System.arraycopy(combined, 0, iv, 0, IV_SIZE_BYTES)

            // Extract ciphertext (remaining bytes)
            val ciphertext = ByteArray(combined.size - IV_SIZE_BYTES)
            System.arraycopy(combined, IV_SIZE_BYTES, ciphertext, 0, ciphertext.size)

            // Decrypt
            val cipher = Cipher.getInstance(TRANSFORMATION)
            val spec = GCMParameterSpec(TAG_LENGTH_BITS, iv)
            cipher.init(Cipher.DECRYPT_MODE, getSecretKey(), spec)
            val plaintext = cipher.doFinal(ciphertext)

            val decrypted = String(plaintext, Charsets.UTF_8)
            Timber.v("Decrypted ${encryptedBase64.length} Base64 chars → ${decrypted.length} chars")
            decrypted
        } catch (e: Exception) {
            Timber.e(e, "Decryption failed for input length: ${encryptedBase64.length}")
            throw EncryptionException("Decryption failed (possible tampering or corrupted data)", e)
        }
    }

    /**
     * Delete encryption key from Android Keystore.
     *
     * **WARNING**: This operation is irreversible. All encrypted notifications will become
     * unreadable after key deletion.
     *
     * **Use Cases**:
     * - User logout (clear all data)
     * - Factory reset
     * - Security incident response
     *
     * @throws EncryptionException if key deletion fails
     */
    fun deleteKey() {
        try {
            if (keyStore.containsAlias(KEY_ALIAS)) {
                keyStore.deleteEntry(KEY_ALIAS)
                Timber.w("Deleted encryption key from Android Keystore (alias: $KEY_ALIAS)")
            }
        } catch (e: Exception) {
            Timber.e(e, "Failed to delete encryption key")
            throw EncryptionException("Key deletion failed", e)
        }
    }

    /**
     * Check if encryption key exists in Android Keystore.
     *
     * @return true if key exists, false otherwise
     */
    fun hasKey(): Boolean {
        return keyStore.containsAlias(KEY_ALIAS)
    }
}

/**
 * Exception thrown when encryption/decryption operations fail.
 *
 * **Common Causes**:
 * - Key not found in Keystore
 * - Tampering detected (GCM tag verification failed)
 * - Corrupted ciphertext or IV
 * - Invalid Base64 encoding
 * - KeyStore initialization failure
 */
class EncryptionException(message: String, cause: Throwable? = null) : Exception(message, cause)
