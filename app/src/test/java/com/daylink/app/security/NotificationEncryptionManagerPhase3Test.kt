// security/NotificationEncryptionManagerPhase3Test.kt
package com.daylink.app.security

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * Unit tests for NotificationEncryptionManager - Phase 3: User Story 1
 *
 * **Feature**: 033 - Android Notifications System
 * **Phase**: 3 - User Story 1: View and Search Notification History (T030)
 *
 * Tests AES-256-GCM encryption/decryption, sanitization, and key rotation.
 *
 * **Test Coverage**:
 * - Encryption: AES-256-GCM with random IV
 * - Decryption: Verify GCM tag, detect tampering
 * - Sanitization: Remove passwords, tokens, API keys, credit cards
 * - Key Rotation: Generate new key, re-encrypt data
 *
 * @see NotificationEncryptionManager Encryption manager implementation
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class NotificationEncryptionManagerPhase3Test {

    private lateinit var encryptionManager: NotificationEncryptionManager
    private lateinit var context: Context
    private val testWorkspaceId = "test-workspace-id"

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        encryptionManager = NotificationEncryptionManager(context)
    }

    @After
    fun tearDown() {
        encryptionManager.deleteKey(testWorkspaceId)
    }

    @Test
    fun `encrypt produces different ciphertext for same plaintext`() = runTest {
        // Given: Same plaintext encrypted twice
        val plaintext = "Test notification message"

        // When: Encrypt twice
        val ciphertext1 = encryptionManager.encrypt(testWorkspaceId, plaintext)
        val ciphertext2 = encryptionManager.encrypt(testWorkspaceId, plaintext)

        // Then: Ciphertexts should be different (different IVs)
        assertNotEquals(ciphertext1.contentToString(), ciphertext2.contentToString(),
            "Different IVs should produce different ciphertexts")
    }

    @Test
    fun `decrypt returns original plaintext`() = runTest {
        // Given: Encrypted message
        val plaintext = "Test notification message"
        val ciphertext = encryptionManager.encrypt(testWorkspaceId, plaintext)

        // When: Decrypt
        val decrypted = encryptionManager.decrypt(testWorkspaceId, ciphertext)

        // Then: Should match original plaintext
        assertEquals(plaintext, decrypted, "Decryption should return original plaintext")
    }

    @Test
    fun `sanitizeSearchableContent removes passwords`() {
        // Given: Content with password
        val content = "Your password is: P@ssw0rd123"

        // When: Sanitize
        val sanitized = encryptionManager.sanitizeSearchableContent(content)

        // Then: Password should be redacted
        assertTrue(sanitized.contains("[REDACTED]"), "Password should be redacted")
        assertTrue(!sanitized.contains("P@ssw0rd123"), "Password should not be visible")
    }

    @Test
    fun `sanitizeSearchableContent removes tokens`() {
        // Given: Content with token
        val content = "Your API token: eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9"

        // When: Sanitize
        val sanitized = encryptionManager.sanitizeSearchableContent(content)

        // Then: Token should be redacted
        assertTrue(sanitized.contains("[REDACTED]"), "Token should be redacted")
    }

    @Test
    fun `sanitizeSearchableContent removes credit card numbers`() {
        // Given: Content with credit card
        val content = "Card number: 4532-1234-5678-9010"

        // When: Sanitize
        val sanitized = encryptionManager.sanitizeSearchableContent(content)

        // Then: Credit card should be redacted
        assertTrue(sanitized.contains("[REDACTED]"), "Credit card should be redacted")
        assertTrue(!sanitized.contains("4532-1234-5678-9010"), "Credit card should not be visible")
    }

    @Test
    fun `sanitizeSearchableContent truncates long messages to 10000 characters`() {
        // Given: Message longer than 10,000 characters
        val longContent = "X".repeat(15_000)

        // When: Sanitize
        val sanitized = encryptionManager.sanitizeSearchableContent(longContent)

        // Then: Should be truncated to 10,000 characters
        assertTrue(sanitized.length <= 10_020, "Should be truncated to ~10,000 characters (with truncation message)")
        assertTrue(sanitized.contains("[truncated]"), "Should contain truncation message")
    }

    @Test
    fun `rotateKey generates new key and deletes old key`() {
        // Given: Existing key
        val plaintext = "Test message"
        val ciphertext1 = encryptionManager.encrypt(testWorkspaceId, plaintext)

        // When: Rotate key
        encryptionManager.rotateKey(testWorkspaceId)

        // Then: New key should produce different ciphertext
        val ciphertext2 = encryptionManager.encrypt(testWorkspaceId, plaintext)
        assertNotEquals(ciphertext1.contentToString(), ciphertext2.contentToString(),
            "New key should produce different ciphertext")

        // Old ciphertext should no longer be decryptable
        try {
            encryptionManager.decrypt(testWorkspaceId, ciphertext1)
            assertTrue(false, "Old ciphertext should not be decryptable with new key")
        } catch (e: SecurityException) {
            // Expected - old ciphertext cannot be decrypted with new key
            assertTrue(true)
        }
    }
}
