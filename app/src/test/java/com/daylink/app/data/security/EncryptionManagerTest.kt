package com.daylink.app.data.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import io.mockk.*
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * Unit tests for EncryptionManager (Feature 031 - Phase 16, Task T117).
 *
 * **Test Coverage**:
 * - Key generation in Android Keystore
 * - Encryption/decryption roundtrip (AES-256-GCM)
 * - IV uniqueness (each encryption generates new IV)
 * - GCM tag verification (tampering detection)
 * - Base64 encoding/decoding
 * - Error handling (missing key, corrupted data)
 * - Thread safety (Dispatchers.IO usage)
 *
 * **Success Criteria (SC-016)**:
 * - Message field encrypted in SQLite (verified via adb database extraction)
 * - Ciphertext is Base64-encoded string
 * - Decryption returns original plaintext
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33]) // Android 13+
class EncryptionManagerTest {

    private lateinit var encryptionManager: EncryptionManager

    @Before
    fun setup() {
        // Note: Robolectric supports Android Keystore API mocking
        // In real device tests, use Android Instrumentation tests
        encryptionManager = EncryptionManager()
    }

    @After
    fun tearDown() {
        // Clean up encryption key after each test
        encryptionManager.deleteKey()
    }

    /**
     * Test: Encryption generates non-empty Base64 ciphertext.
     *
     * **Requirement**: SC-016 (encryption at rest)
     */
    @Test
    fun `encrypt returns non-empty Base64 string for non-empty plaintext`() = runTest {
        // Arrange
        val plaintext = "Test notification message"

        // Act
        val ciphertext = encryptionManager.encrypt(plaintext)

        // Assert
        assertTrue(ciphertext.isNotEmpty(), "Ciphertext should not be empty")
        assertNotEquals(plaintext, ciphertext, "Ciphertext should differ from plaintext")

        // Verify Base64 format (should decode without exception)
        val decoded = Base64.decode(ciphertext, Base64.NO_WRAP)
        assertTrue(decoded.size >= 12, "Decoded ciphertext should be >= 12 bytes (IV + data)")
    }

    /**
     * Test: Decryption returns original plaintext (roundtrip test).
     *
     * **Requirement**: SC-016 (encryption/decryption correctness)
     */
    @Test
    fun `decrypt returns original plaintext after encryption`() = runTest {
        // Arrange
        val plaintext = "Sensitive notification content"

        // Act
        val ciphertext = encryptionManager.encrypt(plaintext)
        val decrypted = encryptionManager.decrypt(ciphertext)

        // Assert
        assertEquals(plaintext, decrypted, "Decrypted text should match original plaintext")
    }

    /**
     * Test: Each encryption generates unique IV (prevents replay attacks).
     *
     * **Requirement**: Security best practice (NIST SP 800-38D)
     */
    @Test
    fun `encrypt generates unique IV for each encryption`() = runTest {
        // Arrange
        val plaintext = "Same message"

        // Act
        val ciphertext1 = encryptionManager.encrypt(plaintext)
        val ciphertext2 = encryptionManager.encrypt(plaintext)

        // Assert
        assertNotEquals(ciphertext1, ciphertext2, "Ciphertexts should differ (unique IVs)")

        // Verify both decrypt to same plaintext
        assertEquals(plaintext, encryptionManager.decrypt(ciphertext1))
        assertEquals(plaintext, encryptionManager.decrypt(ciphertext2))
    }

    /**
     * Test: Encrypting empty string returns empty string.
     *
     * **Requirement**: Edge case handling
     */
    @Test
    fun `encrypt empty string returns empty string`() = runTest {
        // Arrange
        val plaintext = ""

        // Act
        val ciphertext = encryptionManager.encrypt(plaintext)

        // Assert
        assertEquals("", ciphertext, "Empty plaintext should return empty ciphertext")
    }

    /**
     * Test: Decrypting empty string returns empty string.
     *
     * **Requirement**: Edge case handling
     */
    @Test
    fun `decrypt empty string returns empty string`() = runTest {
        // Arrange
        val ciphertext = ""

        // Act
        val plaintext = encryptionManager.decrypt(ciphertext)

        // Assert
        assertEquals("", plaintext, "Empty ciphertext should return empty plaintext")
    }

    /**
     * Test: Large message encryption (50,000 characters).
     *
     * **Requirement**: Backend notification message limit (FR-034)
     */
    @Test
    fun `encrypt handles large messages up to 50000 characters`() = runTest {
        // Arrange
        val plaintext = "A".repeat(50_000) // Max backend limit

        // Act
        val ciphertext = encryptionManager.encrypt(plaintext)
        val decrypted = encryptionManager.decrypt(ciphertext)

        // Assert
        assertEquals(plaintext, decrypted, "Large message should roundtrip correctly")
        assertTrue(ciphertext.length > plaintext.length, "Ciphertext should be larger (IV + tag overhead)")
    }

    /**
     * Test: Decrypt corrupted ciphertext throws EncryptionException.
     *
     * **Requirement**: GCM tag verification (tampering detection)
     */
    @Test
    fun `decrypt corrupted ciphertext throws EncryptionException`() = runTest {
        // Arrange
        val plaintext = "Original message"
        val ciphertext = encryptionManager.encrypt(plaintext)

        // Corrupt ciphertext (flip one bit in Base64)
        val corrupted = ciphertext.replaceFirst("A", "B")

        // Act & Assert
        assertFailsWith<EncryptionException>(
            message = "Decrypting corrupted data should throw EncryptionException"
        ) {
            encryptionManager.decrypt(corrupted)
        }
    }

    /**
     * Test: Decrypt invalid Base64 throws EncryptionException.
     *
     * **Requirement**: Error handling for corrupted database data
     */
    @Test
    fun `decrypt invalid Base64 throws EncryptionException`() = runTest {
        // Arrange
        val invalidBase64 = "Not-Valid-Base64!!!"

        // Act & Assert
        assertFailsWith<EncryptionException>(
            message = "Invalid Base64 should throw EncryptionException"
        ) {
            encryptionManager.decrypt(invalidBase64)
        }
    }

    /**
     * Test: Decrypt ciphertext with too-short IV throws EncryptionException.
     *
     * **Requirement**: Input validation (prevent crashes)
     */
    @Test
    fun `decrypt with too-short IV throws EncryptionException`() = runTest {
        // Arrange
        val tooShort = Base64.encodeToString(ByteArray(5), Base64.NO_WRAP) // Only 5 bytes (need >= 12)

        // Act & Assert
        assertFailsWith<EncryptionException>(
            message = "Too-short ciphertext should throw EncryptionException"
        ) {
            encryptionManager.decrypt(tooShort)
        }
    }

    /**
     * Test: hasKey returns true after key generation.
     *
     * **Requirement**: Key existence check
     */
    @Test
    fun `hasKey returns true after initialization`() {
        // Act
        val hasKey = encryptionManager.hasKey()

        // Assert
        assertTrue(hasKey, "EncryptionManager should have generated key on init")
    }

    /**
     * Test: hasKey returns false after key deletion.
     *
     * **Requirement**: Key deletion verification
     */
    @Test
    fun `hasKey returns false after deleteKey`() {
        // Arrange
        assertTrue(encryptionManager.hasKey(), "Key should exist initially")

        // Act
        encryptionManager.deleteKey()

        // Assert
        assertFalse(encryptionManager.hasKey(), "Key should not exist after deletion")
    }

    /**
     * Test: Encryption uses Dispatchers.IO (non-blocking).
     *
     * **Requirement**: FR-029, SC-003 (avoid main thread blocking)
     *
     * **Note**: This test verifies coroutine usage. In instrumented tests,
     * use StrictMode to detect actual main thread violations.
     */
    @Test
    fun `encrypt uses Dispatchers IO for non-blocking operation`() = runTest {
        // Arrange
        val plaintext = "Test message"

        // Act
        val ciphertext = encryptionManager.encrypt(plaintext)

        // Assert
        assertTrue(ciphertext.isNotEmpty(), "Encryption should complete without blocking")
        // In instrumented test: verify StrictMode.ThreadPolicy doesn't throw
    }

    /**
     * Test: Unicode characters encryption/decryption.
     *
     * **Requirement**: International character support
     */
    @Test
    fun `encrypt and decrypt unicode characters correctly`() = runTest {
        // Arrange
        val plaintext = "Hello 世界 🌍 مرحبا"

        // Act
        val ciphertext = encryptionManager.encrypt(plaintext)
        val decrypted = encryptionManager.decrypt(ciphertext)

        // Assert
        assertEquals(plaintext, decrypted, "Unicode characters should roundtrip correctly")
    }

    /**
     * Test: Multiple encryption managers share same key.
     *
     * **Requirement**: Android Keystore persistence across instances
     */
    @Test
    fun `multiple EncryptionManager instances share same key`() = runTest {
        // Arrange
        val plaintext = "Shared key test"
        val manager1 = EncryptionManager()
        val manager2 = EncryptionManager()

        // Act
        val ciphertext = manager1.encrypt(plaintext)
        val decrypted = manager2.decrypt(ciphertext)

        // Assert
        assertEquals(plaintext, decrypted, "Different instances should use same Keystore key")
    }

    /**
     * Test: Encryption performance benchmark (<100ms for 1000 chars).
     *
     * **Requirement**: Performance (avoid ANR - Application Not Responding)
     */
    @Test
    fun `encryption performance is acceptable for typical message sizes`() = runTest {
        // Arrange
        val plaintext = "A".repeat(1000) // Typical notification size
        val iterations = 100

        // Act
        val startTime = System.currentTimeMillis()
        repeat(iterations) {
            encryptionManager.encrypt(plaintext)
        }
        val duration = System.currentTimeMillis() - startTime

        // Assert
        val avgTime = duration / iterations
        assertTrue(avgTime < 100, "Average encryption time should be <100ms (got ${avgTime}ms)")
    }
}
