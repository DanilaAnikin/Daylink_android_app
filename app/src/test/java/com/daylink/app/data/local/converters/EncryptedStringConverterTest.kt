package com.daylink.app.data.local.converters

import com.daylink.app.data.security.EncryptionManager
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull

/**
 * Unit tests for EncryptedStringConverter (Phase 16: Secure Data Storage, Task T118).
 *
 * Tests Room TypeConverter for automatic encryption/decryption of notification
 * message fields during database operations.
 *
 * **Test Coverage:**
 * - Encryption roundtrip (encrypt -> decrypt)
 * - Base64-encoded ciphertext format
 * - Empty string handling
 * - Null handling (should return null)
 * - Long message support (50,000 characters)
 * - Unicode character preservation
 *
 * **Requirements (T118):**
 * - Room TypeConverter annotations (@TypeConverter)
 * - encrypt(plaintext: String?): String? - encrypt for database storage
 * - decrypt(ciphertext: String?): String? - decrypt when reading from database
 * - Uses EncryptionManager internally
 * - Handles null input gracefully
 *
 * @see EncryptedStringConverter
 * @see EncryptionManager
 * @see com.daylink.app.data.models.CapturedNotification
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33]) // Android 13+
class EncryptedStringConverterTest {

    private lateinit var converter: EncryptedStringConverter
    private lateinit var encryptionManager: EncryptionManager

    @Before
    fun setUp() {
        // Use real EncryptionManager for integration-style tests
        encryptionManager = EncryptionManager()
        converter = EncryptedStringConverter(encryptionManager)
    }

    /**
     * Test: encrypt produces Base64-encoded ciphertext.
     *
     * Verifies:
     * - Non-empty plaintext produces non-empty ciphertext
     * - Ciphertext differs from plaintext
     * - Ciphertext is Base64-encoded
     */
    @Test
    fun `encrypt produces Base64-encoded ciphertext`() = runTest {
        // Given: Plaintext notification message
        val plaintext = "WhatsApp message: Hello from Alice"

        // When: Convert to encrypted (for database storage)
        val encrypted = converter.encrypt(plaintext)

        // Then: Should produce valid Base64 ciphertext
        assertNotNull(encrypted, "Encrypted text should not be null")
        assertNotEquals(plaintext, encrypted, "Encrypted text should differ from plaintext")

        // Verify Base64 format
        val decoded = android.util.Base64.decode(encrypted, android.util.Base64.NO_WRAP)
        assertNotNull(decoded, "Should decode as valid Base64")
    }

    /**
     * Test: decrypt returns original plaintext (roundtrip test).
     *
     * Verifies:
     * - encrypt -> decrypt preserves original plaintext
     * - No data corruption during encryption/decryption
     * - Integration with EncryptionManager works correctly
     */
    @Test
    fun `decrypt returns original plaintext after encrypt`() = runTest {
        // Given: Plaintext notification message
        val plaintext = "Slack notification: Meeting in 10 minutes"

        // When: Encrypt then decrypt (roundtrip)
        val encrypted = converter.encrypt(plaintext)
        val decrypted = converter.decrypt(encrypted)

        // Then: Should match original plaintext
        assertEquals(plaintext, decrypted, "Decrypted text should match original")
    }

    /**
     * Test: encrypt handles empty string.
     *
     * Verifies:
     * - Empty string returns empty string (no encryption needed)
     * - No exception thrown
     */
    @Test
    fun `encrypt handles empty string`() = runTest {
        // Given: Empty string
        val plaintext = ""

        // When: Convert to encrypted
        val encrypted = converter.encrypt(plaintext)

        // Then: Should return empty string
        assertEquals("", encrypted, "Empty string should return empty string")
    }

    /**
     * Test: decrypt handles empty string.
     *
     * Verifies:
     * - Empty ciphertext returns empty plaintext
     * - No exception thrown
     */
    @Test
    fun `decrypt handles empty string`() = runTest {
        // Given: Empty ciphertext
        val ciphertext = ""

        // When: Convert from encrypted
        val plaintext = converter.decrypt(ciphertext)

        // Then: Should return empty string
        assertEquals("", plaintext, "Empty ciphertext should return empty plaintext")
    }

    /**
     * Test: encrypt handles null input.
     *
     * Verifies:
     * - Null input returns null (not empty string)
     * - Room can store null values in nullable columns
     */
    @Test
    fun `encrypt handles null input`() = runTest {
        // Given: Null plaintext
        val plaintext: String? = null

        // When: Convert to encrypted
        val encrypted = converter.encrypt(plaintext)

        // Then: Should return null
        assertEquals(null, encrypted, "Null plaintext should return null")
    }

    /**
     * Test: decrypt handles null input.
     *
     * Verifies:
     * - Null ciphertext returns null plaintext
     * - Consistent null handling across both directions
     */
    @Test
    fun `decrypt handles null input`() = runTest {
        // Given: Null ciphertext
        val ciphertext: String? = null

        // When: Convert from encrypted
        val plaintext = converter.decrypt(ciphertext)

        // Then: Should return null
        assertEquals(null, plaintext, "Null ciphertext should return null")
    }

    /**
     * Test: Handles long messages (50,000 characters).
     *
     * Verifies:
     * - Large notifications are encrypted/decrypted correctly
     * - No truncation or buffer overflow
     * - Matches CapturedNotification.MAX_MESSAGE_LENGTH
     */
    @Test
    fun `handles long messages up to 50000 characters`() = runTest {
        // Given: Max-length notification message
        val plaintext = "X".repeat(50_000)

        // When: Encrypt and decrypt
        val encrypted = converter.encrypt(plaintext)
        val decrypted = converter.decrypt(encrypted)

        // Then: Should preserve full message
        assertEquals(plaintext, decrypted, "Long message should roundtrip correctly")
        assertEquals(50_000, decrypted?.length, "Decrypted length should be 50,000")
    }

    /**
     * Test: Preserves Unicode characters.
     *
     * Verifies:
     * - Emoji and international characters are preserved
     * - UTF-8 encoding handled correctly
     * - Multi-byte characters work in encryption/decryption
     */
    @Test
    fun `preserves Unicode characters and emoji`() = runTest {
        // Given: Message with Unicode and emoji
        val plaintext = "Message from 日本 with emoji 🔒💬🌐 and Arabic العربية"

        // When: Encrypt and decrypt
        val encrypted = converter.encrypt(plaintext)
        val decrypted = converter.decrypt(encrypted)

        // Then: Should preserve all characters
        assertEquals(plaintext, decrypted, "Unicode characters should be preserved")
    }

    /**
     * Test: Same plaintext produces different ciphertext (unique IV).
     *
     * Verifies:
     * - Each encryption uses unique IV
     * - Prevents pattern analysis attacks
     * - EncryptionManager IV generation is working
     */
    @Test
    fun `same plaintext produces different ciphertext each time`() = runTest {
        // Given: Same plaintext encrypted twice
        val plaintext = "Duplicate notification"

        // When: Encrypt twice
        val encrypted1 = converter.encrypt(plaintext)
        val encrypted2 = converter.encrypt(plaintext)

        // Then: Ciphertexts should differ (different IVs)
        assertNotEquals(encrypted1, encrypted2, "Same plaintext should produce different ciphertext")

        // But both should decrypt to same plaintext
        assertEquals(plaintext, converter.decrypt(encrypted1))
        assertEquals(plaintext, converter.decrypt(encrypted2))
    }

    /**
     * Test: Multiple consecutive conversions work correctly.
     *
     * Verifies:
     * - Converter can be used repeatedly
     * - No state corruption between calls
     * - Thread-safe operation
     */
    @Test
    fun `multiple consecutive conversions work correctly`() = runTest {
        // Given: Multiple plaintext messages
        val messages = listOf(
            "First notification",
            "Second notification",
            "Third notification"
        )

        // When: Encrypt and decrypt each message
        messages.forEach { plaintext ->
            val encrypted = converter.encrypt(plaintext)
            val decrypted = converter.decrypt(encrypted)

            // Then: Each should roundtrip correctly
            assertEquals(plaintext, decrypted, "Message should roundtrip: $plaintext")
        }
    }

    /**
     * Test: Whitespace-only string handling.
     *
     * Verifies:
     * - Whitespace is preserved during encryption/decryption
     * - Empty-looking notifications are handled correctly
     */
    @Test
    fun `preserves whitespace-only strings`() = runTest {
        // Given: Whitespace-only string
        val plaintext = "   \n\t  "

        // When: Encrypt and decrypt
        val encrypted = converter.encrypt(plaintext)
        val decrypted = converter.decrypt(encrypted)

        // Then: Should preserve whitespace
        assertEquals(plaintext, decrypted, "Whitespace should be preserved")
    }

    /**
     * Test: Special characters handling.
     *
     * Verifies:
     * - Special characters don't break encryption
     * - SQL injection characters are handled safely
     * - All printable characters are preserved
     */
    @Test
    fun `handles special characters and symbols`() = runTest {
        // Given: Message with special characters
        val plaintext = "Special chars: <>&\"'`@#\$%^&*()[]{}|;:,.<>?/~"

        // When: Encrypt and decrypt
        val encrypted = converter.encrypt(plaintext)
        val decrypted = converter.decrypt(encrypted)

        // Then: Should preserve all special characters
        assertEquals(plaintext, decrypted, "Special characters should be preserved")
    }

    /**
     * Test: Newlines and line breaks preservation.
     *
     * Verifies:
     * - Multi-line notifications are preserved
     * - Line breaks (\n, \r\n) are maintained
     * - Formatting is not lost
     */
    @Test
    fun `preserves newlines and multi-line text`() = runTest {
        // Given: Multi-line message
        val plaintext = "Line 1\nLine 2\r\nLine 3\n\nLine 5"

        // When: Encrypt and decrypt
        val encrypted = converter.encrypt(plaintext)
        val decrypted = converter.decrypt(encrypted)

        // Then: Should preserve line breaks
        assertEquals(plaintext, decrypted, "Line breaks should be preserved")
    }
}
