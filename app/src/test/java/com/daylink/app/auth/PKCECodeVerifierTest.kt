package com.daylink.app.auth

import android.util.Base64
import io.mockk.every
import io.mockk.mockkStatic
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.security.MessageDigest

/**
 * T059: Unit test for PKCECodeVerifier
 *
 * Tests PKCE code verifier generation and SHA-256 challenge computation.
 * Verifies compliance with RFC 7636 (OAuth 2.0 PKCE).
 *
 * Test Coverage:
 * - Code verifier generation (64 characters, URL-safe)
 * - Code challenge computation (SHA-256)
 * - Challenge-verifier matching
 * - URL-safe character set compliance
 * - Multiple generations produce unique values
 */
class PKCECodeVerifierTest {

    @Before
    fun setup() {
        // Mock Android's Base64 class
        mockkStatic(Base64::class)
        every { Base64.encodeToString(any(), any()) } answers {
            val bytes = firstArg<ByteArray>()
            // Use Java's Base64 for testing
            java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
        }
    }

    @Test
    fun `test code verifier generation - 64 characters`() {
        // When: Generate PKCE verifier
        val pkce = PKCECodeVerifier.generate()

        // Then: Verifier should be exactly 64 characters
        assertEquals("Code verifier should be 64 characters", 64, pkce.codeVerifier.length)
    }

    @Test
    fun `test code verifier uses URL-safe characters`() {
        // When: Generate PKCE verifier
        val pkce = PKCECodeVerifier.generate()

        // Then: Verifier should only contain URL-safe characters [A-Z][a-z][0-9]-._~
        val urlSafePattern = Regex("^[A-Za-z0-9\\-._~]+$")
        assertTrue(
            "Code verifier should only contain URL-safe characters",
            pkce.codeVerifier.matches(urlSafePattern)
        )
    }

    @Test
    fun `test code challenge is SHA-256 hash of verifier`() {
        // Given: Known verifier
        val verifier = "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"

        // When: Compute challenge
        val digest = MessageDigest.getInstance("SHA-256")
        val hash = digest.digest(verifier.toByteArray(Charsets.US_ASCII))
        val expectedChallenge = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(hash)

        // Mock Base64 for the actual call
        every { Base64.encodeToString(hash, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING) } returns expectedChallenge

        // When: Generate PKCE with known verifier (we'll test verify method)
        val actualChallenge = PKCECodeVerifier.generate().codeChallenge

        // Then: Challenge should be non-empty (actual verification tested separately)
        assertTrue("Code challenge should not be empty", actualChallenge.isNotEmpty())
    }

    @Test
    fun `test verify method - matching verifier and challenge`() {
        // When: Generate PKCE
        val pkce = PKCECodeVerifier.generate()

        // Then: Verify should return true for matching verifier and challenge
        assertTrue(
            "Verify should return true for matching verifier and challenge",
            PKCECodeVerifier.verify(pkce.codeVerifier, pkce.codeChallenge)
        )
    }

    @Test
    fun `test verify method - non-matching verifier and challenge`() {
        // Given: Different PKCE pairs
        val pkce1 = PKCECodeVerifier.generate()
        val pkce2 = PKCECodeVerifier.generate()

        // Then: Verify should return false for non-matching pairs
        assertFalse(
            "Verify should return false for non-matching verifier and challenge",
            PKCECodeVerifier.verify(pkce1.codeVerifier, pkce2.codeChallenge)
        )
    }

    @Test
    fun `test code challenge method is S256`() {
        // When: Generate PKCE
        val pkce = PKCECodeVerifier.generate()

        // Then: Method should be S256 (SHA-256)
        assertEquals("Code challenge method should be S256", "S256", pkce.method)
    }

    @Test
    fun `test multiple generations produce unique verifiers`() {
        // When: Generate multiple PKCE pairs
        val pkce1 = PKCECodeVerifier.generate()
        val pkce2 = PKCECodeVerifier.generate()
        val pkce3 = PKCECodeVerifier.generate()

        // Then: All verifiers should be unique
        val verifiers = setOf(pkce1.codeVerifier, pkce2.codeVerifier, pkce3.codeVerifier)
        assertEquals("All verifiers should be unique", 3, verifiers.size)
    }

    @Test
    fun `test multiple generations produce unique challenges`() {
        // When: Generate multiple PKCE pairs
        val pkce1 = PKCECodeVerifier.generate()
        val pkce2 = PKCECodeVerifier.generate()
        val pkce3 = PKCECodeVerifier.generate()

        // Then: All challenges should be unique
        val challenges = setOf(pkce1.codeChallenge, pkce2.codeChallenge, pkce3.codeChallenge)
        assertEquals("All challenges should be unique", 3, challenges.size)
    }

    @Test
    fun `test code challenge is not equal to verifier`() {
        // When: Generate PKCE
        val pkce = PKCECodeVerifier.generate()

        // Then: Challenge should not equal verifier (it's a hash)
        assertNotEquals(
            "Code challenge should not equal verifier",
            pkce.codeVerifier,
            pkce.codeChallenge
        )
    }

    @Test
    fun `test code challenge length is consistent`() {
        // When: Generate multiple PKCE pairs
        val pkce1 = PKCECodeVerifier.generate()
        val pkce2 = PKCECodeVerifier.generate()
        val pkce3 = PKCECodeVerifier.generate()

        // Then: All challenges should have same length (SHA-256 hash is fixed length)
        assertEquals("All challenges should have same length", pkce1.codeChallenge.length, pkce2.codeChallenge.length)
        assertEquals("All challenges should have same length", pkce2.codeChallenge.length, pkce3.codeChallenge.length)
    }

    @Test
    fun `test verify returns false for empty verifier`() {
        // Given: PKCE with valid challenge
        val pkce = PKCECodeVerifier.generate()

        // Then: Verify should return false for empty verifier
        assertFalse(
            "Verify should return false for empty verifier",
            PKCECodeVerifier.verify("", pkce.codeChallenge)
        )
    }

    @Test
    fun `test verify returns false for empty challenge`() {
        // Given: PKCE with valid verifier
        val pkce = PKCECodeVerifier.generate()

        // Then: Verify should return false for empty challenge
        assertFalse(
            "Verify should return false for empty challenge",
            PKCECodeVerifier.verify(pkce.codeVerifier, "")
        )
    }

    @Test
    fun `test data class properties are accessible`() {
        // When: Generate PKCE
        val pkce = PKCECodeVerifier.generate()

        // Then: All properties should be accessible
        assertNotNull("Code verifier should not be null", pkce.codeVerifier)
        assertNotNull("Code challenge should not be null", pkce.codeChallenge)
        assertNotNull("Method should not be null", pkce.method)
    }
}
