package com.daylink.app.data.repository

import com.daylink.app.auth.AuthState
import com.daylink.app.auth.oidc.OidcTokenStorage
import com.daylink.app.network.VoiceSessionWebSocket
import com.daylink.app.network.VoiceSessionWebSocketFactory
import io.mockk.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Before
import org.junit.Test
import kotlin.test.*

/**
 * Unit tests for VoiceSessionRepositoryImpl
 *
 * Part of Feature 070: Voice Assistant Refactor
 *
 * Test Coverage:
 * - Session lifecycle (start, stop)
 * - Authentication validation
 * - WebSocket connection management
 * - State synchronization
 * - Callback dispatching to main thread
 * - Error handling
 * - Resource cleanup
 *
 * Testing Strategy:
 * - Use MockK for mocking dependencies
 * - Use TestCoroutineDispatcher for deterministic async testing
 * - Verify callback invocations on main thread
 * - Test WebSocket event handling
 */
@OptIn(ExperimentalCoroutinesApi::class)
class VoiceSessionRepositoryImplTest {

    private val testDispatcher = StandardTestDispatcher()

    private lateinit var mockWebSocketFactory: VoiceSessionWebSocketFactory
    private lateinit var mockTokenStorage: OidcTokenStorage
    private lateinit var mockWebSocket: VoiceSessionWebSocket
    private lateinit var repository: VoiceSessionRepositoryImpl

    private var stateChanges = mutableListOf<VoiceSessionState>()
    private var transcripts = mutableListOf<Pair<String, String>>()
    private var userSpeakingChanges = mutableListOf<Boolean>()
    private var assistantSpeakingChanges = mutableListOf<Boolean>()
    private var errors = mutableListOf<Throwable>()

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)

        mockWebSocketFactory = mockk()
        mockTokenStorage = mockk()
        mockWebSocket = mockk(relaxed = true)

        repository = VoiceSessionRepositoryImpl(
            webSocketFactory = mockWebSocketFactory,
            tokenStorage = mockTokenStorage
        )

        // Clear captured data
        stateChanges.clear()
        transcripts.clear()
        userSpeakingChanges.clear()
        assistantSpeakingChanges.clear()
        errors.clear()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    // ============================================================================
    // Authentication Tests
    // ============================================================================

    @Test
    fun `startSession fails when no auth state exists`() = runTest {
        // Given: No auth state
        every { mockTokenStorage.loadAuthState() } returns null

        // When: Start session
        repository.startSession(
            onStateChange = { stateChanges.add(it) },
            onTranscript = { text, role -> transcripts.add(text to role) },
            onUserSpeakingChange = { userSpeakingChanges.add(it) },
            onAssistantSpeakingChange = { assistantSpeakingChanges.add(it) },
            onError = { errors.add(it) }
        )

        testDispatcher.scheduler.advanceUntilIdle()

        // Then: Should emit error state
        assertTrue(stateChanges.any { it is VoiceSessionState.Error })
        assertTrue(errors.isNotEmpty())
        assertEquals("Authentication required", errors.first().message)
    }

    @Test
    fun `startSession fails when access token is expired`() = runTest {
        // Given: Expired auth state
        val expiredAuthState = AuthState(
            accessToken = "expired-token",
            accessTokenExpiration = System.currentTimeMillis() - 1000, // Expired
            refreshToken = "refresh-token",
            refreshTokenExpiration = System.currentTimeMillis() + 86400_000,
            idToken = "id-token",
            userId = "user-123",
            userEmail = "test@example.com",
            userName = "Test User"
        )
        every { mockTokenStorage.loadAuthState() } returns expiredAuthState

        // When: Start session
        repository.startSession(
            onStateChange = { stateChanges.add(it) },
            onTranscript = { text, role -> transcripts.add(text to role) },
            onUserSpeakingChange = { userSpeakingChanges.add(it) },
            onAssistantSpeakingChange = { assistantSpeakingChanges.add(it) },
            onError = { errors.add(it) }
        )

        testDispatcher.scheduler.advanceUntilIdle()

        // Then: Should emit error state
        assertTrue(stateChanges.any { it is VoiceSessionState.Error })
        assertTrue(errors.isNotEmpty())
    }

    @Test
    fun `startSession fails when access token is null`() = runTest {
        // Given: Auth state with null access token
        val authState = AuthState(
            accessToken = null,
            accessTokenExpiration = System.currentTimeMillis() + 3600_000,
            refreshToken = "refresh-token",
            refreshTokenExpiration = System.currentTimeMillis() + 86400_000,
            idToken = "id-token",
            userId = "user-123",
            userEmail = "test@example.com",
            userName = "Test User"
        )
        every { mockTokenStorage.loadAuthState() } returns authState

        // When: Start session
        repository.startSession(
            onStateChange = { stateChanges.add(it) },
            onTranscript = { text, role -> transcripts.add(text to role) },
            onUserSpeakingChange = { userSpeakingChanges.add(it) },
            onAssistantSpeakingChange = { assistantSpeakingChanges.add(it) },
            onError = { errors.add(it) }
        )

        testDispatcher.scheduler.advanceUntilIdle()

        // Then: Should emit error state
        assertTrue(stateChanges.any { it is VoiceSessionState.Error })
        assertEquals("No access token available", errors.first().message)
    }

    // ============================================================================
    // Session Start Tests
    // ============================================================================

    @Test
    fun `startSession transitions to Connecting state`() = runTest {
        // Given: Valid auth state
        val authState = createValidAuthState()
        every { mockTokenStorage.loadAuthState() } returns authState
        every { mockWebSocketFactory.create(any(), any(), any(), any(), any(), any(), any(), any(), any()) } returns mockWebSocket

        // When: Start session
        repository.startSession(
            onStateChange = { stateChanges.add(it) },
            onTranscript = { text, role -> transcripts.add(text to role) },
            onUserSpeakingChange = { userSpeakingChanges.add(it) },
            onAssistantSpeakingChange = { assistantSpeakingChanges.add(it) },
            onError = { errors.add(it) }
        )

        testDispatcher.scheduler.advanceUntilIdle()

        // Then: Should transition to Connecting
        assertTrue(stateChanges.any { it is VoiceSessionState.Connecting })
    }

    @Test
    fun `startSession creates WebSocket with correct token`() = runTest {
        // Given: Valid auth state
        val authState = createValidAuthState()
        every { mockTokenStorage.loadAuthState() } returns authState
        every { mockWebSocketFactory.create(any(), any(), any(), any(), any(), any(), any(), any(), any()) } returns mockWebSocket

        // When: Start session
        repository.startSession(
            onStateChange = { stateChanges.add(it) },
            onTranscript = { text, role -> transcripts.add(text to role) },
            onUserSpeakingChange = { userSpeakingChanges.add(it) },
            onAssistantSpeakingChange = { assistantSpeakingChanges.add(it) },
            onError = { errors.add(it) }
        )

        testDispatcher.scheduler.advanceUntilIdle()

        // Then: Should create WebSocket with token
        verify {
            mockWebSocketFactory.create(
                token = "valid-access-token",
                onConnected = any(),
                onAudioReceived = any(),
                onTranscript = any(),
                onUserSpeechStarted = any(),
                onUserSpeechStopped = any(),
                onAssistantSpeechStarted = any(),
                onAssistantSpeechDone = any(),
                onError = any()
            )
        }
    }

    @Test
    fun `startSession connects WebSocket`() = runTest {
        // Given: Valid auth state
        val authState = createValidAuthState()
        every { mockTokenStorage.loadAuthState() } returns authState
        every { mockWebSocketFactory.create(any(), any(), any(), any(), any(), any(), any(), any(), any()) } returns mockWebSocket

        // When: Start session
        repository.startSession(
            onStateChange = { stateChanges.add(it) },
            onTranscript = { text, role -> transcripts.add(text to role) },
            onUserSpeakingChange = { userSpeakingChanges.add(it) },
            onAssistantSpeakingChange = { assistantSpeakingChanges.add(it) },
            onError = { errors.add(it) }
        )

        testDispatcher.scheduler.advanceUntilIdle()

        // Then: Should call connect
        verify { mockWebSocket.connect() }
    }

    // ============================================================================
    // WebSocket Event Handling Tests
    // ============================================================================

    @Test
    fun `onConnected transitions to Connected state`() = runTest {
        // Given: Valid auth state and captured onConnected callback
        val authState = createValidAuthState()
        every { mockTokenStorage.loadAuthState() } returns authState

        var capturedOnConnected: (() -> Unit)? = null
        every {
            mockWebSocketFactory.create(
                token = any(),
                onConnected = capture(slot<() -> Unit>().also { capturedOnConnected = it.captured }),
                onAudioReceived = any(),
                onTranscript = any(),
                onUserSpeechStarted = any(),
                onUserSpeechStopped = any(),
                onAssistantSpeechStarted = any(),
                onAssistantSpeechDone = any(),
                onError = any()
            )
        } returns mockWebSocket

        // When: Start session and trigger onConnected
        repository.startSession(
            onStateChange = { stateChanges.add(it) },
            onTranscript = { text, role -> transcripts.add(text to role) },
            onUserSpeakingChange = { userSpeakingChanges.add(it) },
            onAssistantSpeakingChange = { assistantSpeakingChanges.add(it) },
            onError = { errors.add(it) }
        )

        testDispatcher.scheduler.advanceUntilIdle()

        capturedOnConnected?.invoke()
        testDispatcher.scheduler.advanceUntilIdle()

        // Then: Should transition to Connected
        assertTrue(stateChanges.any { it is VoiceSessionState.Connected })
    }

    @Test
    fun `onTranscript invokes callback on main thread`() = runTest {
        // Given: Valid auth state and captured onTranscript callback
        val authState = createValidAuthState()
        every { mockTokenStorage.loadAuthState() } returns authState

        var capturedOnTranscript: ((String, String) -> Unit)? = null
        every {
            mockWebSocketFactory.create(
                token = any(),
                onConnected = any(),
                onAudioReceived = any(),
                onTranscript = capture(slot<(String, String) -> Unit>().also { capturedOnTranscript = it.captured }),
                onUserSpeechStarted = any(),
                onUserSpeechStopped = any(),
                onAssistantSpeechStarted = any(),
                onAssistantSpeechDone = any(),
                onError = any()
            )
        } returns mockWebSocket

        // When: Start session and trigger onTranscript
        repository.startSession(
            onStateChange = { stateChanges.add(it) },
            onTranscript = { text, role -> transcripts.add(text to role) },
            onUserSpeakingChange = { userSpeakingChanges.add(it) },
            onAssistantSpeakingChange = { assistantSpeakingChanges.add(it) },
            onError = { errors.add(it) }
        )

        testDispatcher.scheduler.advanceUntilIdle()

        capturedOnTranscript?.invoke("Hello world", "user")
        testDispatcher.scheduler.advanceUntilIdle()

        // Then: Should receive transcript
        assertTrue(transcripts.contains("Hello world" to "user"))
    }

    @Test
    fun `onUserSpeechStarted transitions to UserSpeaking state`() = runTest {
        // Given: Valid auth state and captured callback
        val authState = createValidAuthState()
        every { mockTokenStorage.loadAuthState() } returns authState

        var capturedOnUserSpeechStarted: (() -> Unit)? = null
        every {
            mockWebSocketFactory.create(
                token = any(),
                onConnected = any(),
                onAudioReceived = any(),
                onTranscript = any(),
                onUserSpeechStarted = capture(slot<() -> Unit>().also { capturedOnUserSpeechStarted = it.captured }),
                onUserSpeechStopped = any(),
                onAssistantSpeechStarted = any(),
                onAssistantSpeechDone = any(),
                onError = any()
            )
        } returns mockWebSocket

        // When: Start session and trigger onUserSpeechStarted
        repository.startSession(
            onStateChange = { stateChanges.add(it) },
            onTranscript = { text, role -> transcripts.add(text to role) },
            onUserSpeakingChange = { userSpeakingChanges.add(it) },
            onAssistantSpeakingChange = { assistantSpeakingChanges.add(it) },
            onError = { errors.add(it) }
        )

        testDispatcher.scheduler.advanceUntilIdle()

        capturedOnUserSpeechStarted?.invoke()
        testDispatcher.scheduler.advanceUntilIdle()

        // Then: Should transition to UserSpeaking and invoke callback
        assertTrue(stateChanges.any { it is VoiceSessionState.UserSpeaking })
        assertTrue(userSpeakingChanges.contains(true))
    }

    @Test
    fun `onAssistantSpeechStarted transitions to AssistantSpeaking state`() = runTest {
        // Given: Valid auth state and captured callback
        val authState = createValidAuthState()
        every { mockTokenStorage.loadAuthState() } returns authState

        var capturedOnAssistantSpeechStarted: (() -> Unit)? = null
        every {
            mockWebSocketFactory.create(
                token = any(),
                onConnected = any(),
                onAudioReceived = any(),
                onTranscript = any(),
                onUserSpeechStarted = any(),
                onUserSpeechStopped = any(),
                onAssistantSpeechStarted = capture(slot<() -> Unit>().also { capturedOnAssistantSpeechStarted = it.captured }),
                onAssistantSpeechDone = any(),
                onError = any()
            )
        } returns mockWebSocket

        // When: Start session and trigger onAssistantSpeechStarted
        repository.startSession(
            onStateChange = { stateChanges.add(it) },
            onTranscript = { text, role -> transcripts.add(text to role) },
            onUserSpeakingChange = { userSpeakingChanges.add(it) },
            onAssistantSpeakingChange = { assistantSpeakingChanges.add(it) },
            onError = { errors.add(it) }
        )

        testDispatcher.scheduler.advanceUntilIdle()

        capturedOnAssistantSpeechStarted?.invoke()
        testDispatcher.scheduler.advanceUntilIdle()

        // Then: Should transition to AssistantSpeaking and invoke callback
        assertTrue(stateChanges.any { it is VoiceSessionState.AssistantSpeaking })
        assertTrue(assistantSpeakingChanges.contains(true))
    }

    // ============================================================================
    // Session Stop Tests
    // ============================================================================

    @Test
    fun `stopSession disconnects WebSocket`() = runTest {
        // Given: Active session
        val authState = createValidAuthState()
        every { mockTokenStorage.loadAuthState() } returns authState
        every { mockWebSocketFactory.create(any(), any(), any(), any(), any(), any(), any(), any(), any()) } returns mockWebSocket

        repository.startSession(
            onStateChange = { stateChanges.add(it) },
            onTranscript = { text, role -> transcripts.add(text to role) },
            onUserSpeakingChange = { userSpeakingChanges.add(it) },
            onAssistantSpeakingChange = { assistantSpeakingChanges.add(it) },
            onError = { errors.add(it) }
        )

        testDispatcher.scheduler.advanceUntilIdle()

        // When: Stop session
        repository.stopSession()
        testDispatcher.scheduler.advanceUntilIdle()

        // Then: Should disconnect WebSocket
        verify { mockWebSocket.disconnect() }
    }

    @Test
    fun `stopSession transitions to Disconnected state`() = runTest {
        // Given: Active session
        val authState = createValidAuthState()
        every { mockTokenStorage.loadAuthState() } returns authState
        every { mockWebSocketFactory.create(any(), any(), any(), any(), any(), any(), any(), any(), any()) } returns mockWebSocket

        repository.startSession(
            onStateChange = { stateChanges.add(it) },
            onTranscript = { text, role -> transcripts.add(text to role) },
            onUserSpeakingChange = { userSpeakingChanges.add(it) },
            onAssistantSpeakingChange = { assistantSpeakingChanges.add(it) },
            onError = { errors.add(it) }
        )

        testDispatcher.scheduler.advanceUntilIdle()

        // When: Stop session
        repository.stopSession()
        testDispatcher.scheduler.advanceUntilIdle()

        // Then: Should transition to Disconnected
        assertTrue(stateChanges.any { it is VoiceSessionState.Disconnected })
    }

    @Test
    fun `stopSession clears callbacks`() = runTest {
        // Given: Active session
        val authState = createValidAuthState()
        every { mockTokenStorage.loadAuthState() } returns authState
        every { mockWebSocketFactory.create(any(), any(), any(), any(), any(), any(), any(), any(), any()) } returns mockWebSocket

        repository.startSession(
            onStateChange = { stateChanges.add(it) },
            onTranscript = { text, role -> transcripts.add(text to role) },
            onUserSpeakingChange = { userSpeakingChanges.add(it) },
            onAssistantSpeakingChange = { assistantSpeakingChanges.add(it) },
            onError = { errors.add(it) }
        )

        testDispatcher.scheduler.advanceUntilIdle()

        val stateCountBeforeStop = stateChanges.size

        // When: Stop session
        repository.stopSession()
        testDispatcher.scheduler.advanceUntilIdle()

        // Then: Callbacks should be cleared (no more state changes after stop)
        // Note: One more state change for Disconnected is expected
        assertTrue(stateChanges.size == stateCountBeforeStop + 1)
    }

    // ============================================================================
    // isSessionActive Tests
    // ============================================================================

    @Test
    fun `isSessionActive returns false initially`() {
        assertFalse(repository.isSessionActive())
    }

    @Test
    fun `isSessionActive returns true when Connected`() = runTest {
        // Given: Valid auth state and captured onConnected
        val authState = createValidAuthState()
        every { mockTokenStorage.loadAuthState() } returns authState

        var capturedOnConnected: (() -> Unit)? = null
        every {
            mockWebSocketFactory.create(
                token = any(),
                onConnected = capture(slot<() -> Unit>().also { capturedOnConnected = it.captured }),
                onAudioReceived = any(),
                onTranscript = any(),
                onUserSpeechStarted = any(),
                onUserSpeechStopped = any(),
                onAssistantSpeechStarted = any(),
                onAssistantSpeechDone = any(),
                onError = any()
            )
        } returns mockWebSocket

        repository.startSession(
            onStateChange = { stateChanges.add(it) },
            onTranscript = { text, role -> transcripts.add(text to role) },
            onUserSpeakingChange = { userSpeakingChanges.add(it) },
            onAssistantSpeakingChange = { assistantSpeakingChanges.add(it) },
            onError = { errors.add(it) }
        )

        testDispatcher.scheduler.advanceUntilIdle()

        // When: Trigger onConnected
        capturedOnConnected?.invoke()
        testDispatcher.scheduler.advanceUntilIdle()

        // Then: isSessionActive should return true
        assertTrue(repository.isSessionActive())
    }

    @Test
    fun `isSessionActive returns false after stopSession`() = runTest {
        // Given: Active session
        val authState = createValidAuthState()
        every { mockTokenStorage.loadAuthState() } returns authState
        every { mockWebSocketFactory.create(any(), any(), any(), any(), any(), any(), any(), any(), any()) } returns mockWebSocket

        repository.startSession(
            onStateChange = { stateChanges.add(it) },
            onTranscript = { text, role -> transcripts.add(text to role) },
            onUserSpeakingChange = { userSpeakingChanges.add(it) },
            onAssistantSpeakingChange = { assistantSpeakingChanges.add(it) },
            onError = { errors.add(it) }
        )

        testDispatcher.scheduler.advanceUntilIdle()

        // When: Stop session
        repository.stopSession()
        testDispatcher.scheduler.advanceUntilIdle()

        // Then: isSessionActive should return false
        assertFalse(repository.isSessionActive())
    }

    // ============================================================================
    // Helper Methods
    // ============================================================================

    private fun createValidAuthState(): AuthState {
        return AuthState(
            accessToken = "valid-access-token",
            accessTokenExpiration = System.currentTimeMillis() + 3600_000, // Valid for 1 hour
            refreshToken = "refresh-token",
            refreshTokenExpiration = System.currentTimeMillis() + 86400_000,
            idToken = "id-token",
            userId = "user-123",
            userEmail = "test@example.com",
            userName = "Test User"
        )
    }
}
