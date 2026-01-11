package com.daylink.app.network

import android.util.Base64
import com.google.gson.JsonObject
import io.mockk.*
import okhttp3.*
import okio.ByteString
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.*

/**
 * Unit tests for VoiceSessionWebSocket
 *
 * Part of Feature 070: Voice Assistant Refactor
 *
 * Test Coverage:
 * - WebSocket connection establishment
 * - URL construction from base URL
 * - Authorization header injection
 * - Text message handling (JSON events)
 * - Binary message handling (audio data)
 * - Event type parsing and callback routing
 * - Error event handling
 * - Connection lifecycle (open, close, failure)
 * - Audio sending (base64 encoding)
 *
 * Testing Strategy:
 * - Use MockK for OkHttpClient and WebSocket mocks
 * - Use Robolectric for Android Base64 APIs
 * - Capture WebSocketListener for event simulation
 * - Verify callback invocations
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], manifest = Config.NONE)
class VoiceSessionWebSocketTest {

    private lateinit var mockOkHttpClient: OkHttpClient
    private lateinit var mockWebSocket: WebSocket
    private lateinit var capturedRequest: Request
    private lateinit var capturedListener: WebSocketListener

    private var onConnectedCalled = false
    private var receivedAudioData = mutableListOf<ByteArray>()
    private var receivedTranscripts = mutableListOf<Pair<String, String>>()
    private var userSpeechStartedCalled = false
    private var userSpeechStoppedCalled = false
    private var assistantSpeechStartedCalled = false
    private var assistantSpeechDoneCalled = false
    private var receivedErrors = mutableListOf<Throwable>()

    private lateinit var voiceSessionWebSocket: VoiceSessionWebSocket

    @Before
    fun setup() {
        mockOkHttpClient = mockk()
        mockWebSocket = mockk(relaxed = true)

        // Clear captured data
        onConnectedCalled = false
        receivedAudioData.clear()
        receivedTranscripts.clear()
        userSpeechStartedCalled = false
        userSpeechStoppedCalled = false
        assistantSpeechStartedCalled = false
        assistantSpeechDoneCalled = false
        receivedErrors.clear()

        // Mock OkHttpClient to capture request and listener
        every {
            mockOkHttpClient.newWebSocket(
                capture(slot<Request>().also { capturedRequest = it.captured }),
                capture(slot<WebSocketListener>().also { capturedListener = it.captured })
            )
        } returns mockWebSocket

        voiceSessionWebSocket = VoiceSessionWebSocket(
            okHttpClient = mockOkHttpClient,
            token = "test-jwt-token",
            baseUrl = "https://backend.example.com",
            onConnected = { onConnectedCalled = true },
            onAudioReceived = { data -> receivedAudioData.add(data) },
            onTranscript = { text, role -> receivedTranscripts.add(text to role) },
            onUserSpeechStarted = { userSpeechStartedCalled = true },
            onUserSpeechStopped = { userSpeechStoppedCalled = true },
            onAssistantSpeechStarted = { assistantSpeechStartedCalled = true },
            onAssistantSpeechDone = { assistantSpeechDoneCalled = true },
            onError = { error -> receivedErrors.add(error) }
        )
    }

    // ============================================================================
    // Connection Tests
    // ============================================================================

    @Test
    fun `connect constructs correct WebSocket URL from HTTPS base URL`() {
        voiceSessionWebSocket.connect()

        assertEquals("wss://backend.example.com/v1/realtime/voice-session", capturedRequest.url.toString())
    }

    @Test
    fun `connect constructs correct WebSocket URL from HTTP base URL`() {
        val wsWithHttp = VoiceSessionWebSocket(
            okHttpClient = mockOkHttpClient,
            token = "test-jwt-token",
            baseUrl = "http://backend.example.com",
            onConnected = { onConnectedCalled = true },
            onAudioReceived = { data -> receivedAudioData.add(data) },
            onTranscript = { text, role -> receivedTranscripts.add(text to role) },
            onUserSpeechStarted = { userSpeechStartedCalled = true },
            onUserSpeechStopped = { userSpeechStoppedCalled = true },
            onAssistantSpeechStarted = { assistantSpeechStartedCalled = true },
            onAssistantSpeechDone = { assistantSpeechDoneCalled = true },
            onError = { error -> receivedErrors.add(error) }
        )

        wsWithHttp.connect()

        assertEquals("ws://backend.example.com/v1/realtime/voice-session", capturedRequest.url.toString())
    }

    @Test
    fun `connect adds Authorization header with Bearer token`() {
        voiceSessionWebSocket.connect()

        assertEquals("Bearer test-jwt-token", capturedRequest.header("Authorization"))
    }

    @Test
    fun `connect trims trailing slash from base URL`() {
        val wsWithTrailingSlash = VoiceSessionWebSocket(
            okHttpClient = mockOkHttpClient,
            token = "test-jwt-token",
            baseUrl = "https://backend.example.com/",
            onConnected = { onConnectedCalled = true },
            onAudioReceived = { data -> receivedAudioData.add(data) },
            onTranscript = { text, role -> receivedTranscripts.add(text to role) },
            onUserSpeechStarted = { userSpeechStartedCalled = true },
            onUserSpeechStopped = { userSpeechStoppedCalled = true },
            onAssistantSpeechStarted = { assistantSpeechStartedCalled = true },
            onAssistantSpeechDone = { assistantSpeechDoneCalled = true },
            onError = { error -> receivedErrors.add(error) }
        )

        wsWithTrailingSlash.connect()

        assertEquals("wss://backend.example.com/v1/realtime/voice-session", capturedRequest.url.toString())
    }

    // ============================================================================
    // WebSocket Lifecycle Tests
    // ============================================================================

    @Test
    fun `onOpen invokes onConnected callback`() {
        voiceSessionWebSocket.connect()

        val mockResponse = mockk<Response>()
        capturedListener.onOpen(mockWebSocket, mockResponse)

        assertTrue(onConnectedCalled)
    }

    @Test
    fun `disconnect closes WebSocket with normal closure status`() {
        voiceSessionWebSocket.connect()

        voiceSessionWebSocket.disconnect()

        verify { mockWebSocket.close(1000, "Client disconnect") }
    }

    @Test
    fun `disconnect is safe to call multiple times`() {
        voiceSessionWebSocket.connect()

        voiceSessionWebSocket.disconnect()
        voiceSessionWebSocket.disconnect() // Should not throw

        verify(exactly = 2) { mockWebSocket.close(1000, "Client disconnect") }
    }

    // ============================================================================
    // Binary Message Tests (Audio)
    // ============================================================================

    @Test
    fun `onMessage with binary data invokes onAudioReceived callback`() {
        voiceSessionWebSocket.connect()

        val audioBytes = byteArrayOf(1, 2, 3, 4, 5)
        val byteString = ByteString.of(*audioBytes)

        capturedListener.onMessage(mockWebSocket, byteString)

        assertEquals(1, receivedAudioData.size)
        assertContentEquals(audioBytes, receivedAudioData.first())
    }

    // ============================================================================
    // Text Message Tests (JSON Events)
    // ============================================================================

    @Test
    fun `onMessage with transcript event invokes onTranscript callback`() {
        voiceSessionWebSocket.connect()

        val json = """{"type":"transcript","text":"Hello world","role":"user"}"""

        capturedListener.onMessage(mockWebSocket, json)

        assertEquals(1, receivedTranscripts.size)
        assertEquals("Hello world" to "user", receivedTranscripts.first())
    }

    @Test
    fun `onMessage with user_speech_started event invokes onUserSpeechStarted callback`() {
        voiceSessionWebSocket.connect()

        val json = """{"type":"user_speech_started"}"""

        capturedListener.onMessage(mockWebSocket, json)

        assertTrue(userSpeechStartedCalled)
    }

    @Test
    fun `onMessage with user_speech_stopped event invokes onUserSpeechStopped callback`() {
        voiceSessionWebSocket.connect()

        val json = """{"type":"user_speech_stopped"}"""

        capturedListener.onMessage(mockWebSocket, json)

        assertTrue(userSpeechStoppedCalled)
    }

    @Test
    fun `onMessage with assistant_speech_started event invokes onAssistantSpeechStarted callback`() {
        voiceSessionWebSocket.connect()

        val json = """{"type":"assistant_speech_started"}"""

        capturedListener.onMessage(mockWebSocket, json)

        assertTrue(assistantSpeechStartedCalled)
    }

    @Test
    fun `onMessage with assistant_speech_done event invokes onAssistantSpeechDone callback`() {
        voiceSessionWebSocket.connect()

        val json = """{"type":"assistant_speech_done"}"""

        capturedListener.onMessage(mockWebSocket, json)

        assertTrue(assistantSpeechDoneCalled)
    }

    @Test
    fun `onMessage with error event invokes onError callback`() {
        voiceSessionWebSocket.connect()

        val json = """{"type":"error","message":"Connection failed","code":"CONN_ERROR"}"""

        capturedListener.onMessage(mockWebSocket, json)

        assertEquals(1, receivedErrors.size)
        assertTrue(receivedErrors.first() is VoiceSessionException)
        assertEquals("Voice session error (CONN_ERROR): Connection failed", receivedErrors.first().message)
    }

    @Test
    fun `onMessage with unknown event type logs warning but does not crash`() {
        voiceSessionWebSocket.connect()

        val json = """{"type":"unknown_event"}"""

        // Should not throw, just log warning
        capturedListener.onMessage(mockWebSocket, json)

        // No callbacks should be invoked
        assertEquals(0, receivedErrors.size)
    }

    @Test
    fun `onMessage with malformed JSON invokes onError callback`() {
        voiceSessionWebSocket.connect()

        val malformedJson = """{"type":"transcript", malformed"""

        capturedListener.onMessage(mockWebSocket, malformedJson)

        assertEquals(1, receivedErrors.size)
    }

    // ============================================================================
    // Error Handling Tests
    // ============================================================================

    @Test
    fun `onFailure invokes onError callback`() {
        voiceSessionWebSocket.connect()

        val exception = Exception("Connection timeout")
        val mockResponse = mockk<Response>()

        capturedListener.onFailure(mockWebSocket, exception, mockResponse)

        assertEquals(1, receivedErrors.size)
        assertEquals("Connection timeout", receivedErrors.first().message)
    }

    @Test
    fun `onClosing is handled gracefully`() {
        voiceSessionWebSocket.connect()

        // Should not throw
        capturedListener.onClosing(mockWebSocket, 1000, "Normal closure")
    }

    @Test
    fun `onClosed is handled gracefully`() {
        voiceSessionWebSocket.connect()

        // Should not throw
        capturedListener.onClosed(mockWebSocket, 1000, "Normal closure")
    }

    // ============================================================================
    // Send Audio Tests
    // ============================================================================

    @Test
    fun `sendAudio encodes audio as base64 and sends JSON`() {
        voiceSessionWebSocket.connect()

        val audioBytes = byteArrayOf(1, 2, 3, 4, 5)

        // Mock WebSocket.send to return true
        every { mockWebSocket.send(any<String>()) } returns true

        voiceSessionWebSocket.sendAudio(audioBytes)

        // Verify send was called with JSON containing base64 audio
        verify {
            mockWebSocket.send(match<String> { json ->
                json.contains("\"type\":\"audio\"") && json.contains("\"data\":")
            })
        }
    }

    @Test
    fun `sendAudio handles send failure gracefully`() {
        voiceSessionWebSocket.connect()

        val audioBytes = byteArrayOf(1, 2, 3, 4, 5)

        // Mock WebSocket.send to return false (connection closed)
        every { mockWebSocket.send(any<String>()) } returns false

        // Should not throw, just log warning
        voiceSessionWebSocket.sendAudio(audioBytes)
    }

    @Test
    fun `sendAudio handles null WebSocket gracefully`() {
        // Don't connect, so webSocket is null
        val audioBytes = byteArrayOf(1, 2, 3, 4, 5)

        // Should not throw, just log warning
        voiceSessionWebSocket.sendAudio(audioBytes)
    }

    // ============================================================================
    // VoiceSessionException Tests
    // ============================================================================

    @Test
    fun `VoiceSessionException includes code in message`() {
        val exception = VoiceSessionException("Test error", "TEST_CODE")

        assertEquals("Voice session error (TEST_CODE): Test error", exception.message)
        assertEquals("TEST_CODE", exception.code)
    }

    @Test
    fun `VoiceSessionException handles null code`() {
        val exception = VoiceSessionException("Test error", null)

        assertEquals("Voice session error (null): Test error", exception.message)
        assertNull(exception.code)
    }
}
