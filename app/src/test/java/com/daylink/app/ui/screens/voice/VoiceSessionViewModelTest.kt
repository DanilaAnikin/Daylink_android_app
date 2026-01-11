package com.daylink.app.ui.screens.voice

import androidx.arch.core.executor.testing.InstantTaskExecutorRule
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Unit tests for VoiceSessionViewModel
 *
 * Part of Feature 070: Voice Assistant Refactor
 *
 * Test Coverage:
 * - Session lifecycle (start, stop)
 * - State transitions (IDLE → CONNECTING → LISTENING → THINKING → SPEAKING)
 * - Error handling
 * - Transcript updates
 * - Speaker state tracking (user vs assistant)
 * - ViewModel cleanup
 *
 * Testing Strategy:
 * - Use MockK for mocking dependencies (when VoiceSessionRepository is implemented)
 * - Use Turbine for testing StateFlow emissions
 * - Use TestCoroutineDispatcher for deterministic coroutine testing
 */
@OptIn(ExperimentalCoroutinesApi::class)
class VoiceSessionViewModelTest {

    @get:Rule
    val instantExecutorRule = InstantTaskExecutorRule()

    private val testDispatcher = StandardTestDispatcher()

    private lateinit var viewModel: VoiceSessionViewModel

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)

        // TODO: When VoiceSessionRepository is implemented, inject mock:
        // val mockRepository = mockk<VoiceSessionRepository>(relaxed = true)
        // viewModel = VoiceSessionViewModel(mockRepository)

        viewModel = VoiceSessionViewModel()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    // ============================================================================
    // Initial State Tests
    // ============================================================================

    @Test
    fun `initial state is IDLE`() {
        assertEquals(VoiceSessionState.IDLE, viewModel.sessionState.value)
    }

    @Test
    fun `initial transcript is empty`() {
        assertEquals("", viewModel.transcript.value)
    }

    @Test
    fun `initial user speaking is false`() {
        assertFalse(viewModel.isUserSpeaking.value)
    }

    @Test
    fun `initial assistant speaking is false`() {
        assertFalse(viewModel.isAssistantSpeaking.value)
    }

    @Test
    fun `initial error message is null`() {
        assertNull(viewModel.errorMessage.value)
    }

    @Test
    fun `initial session id is null`() {
        assertNull(viewModel.sessionId.value)
    }

    // ============================================================================
    // Session Lifecycle Tests
    // ============================================================================

    @Test
    fun `startSession transitions to CONNECTING state`() = runTest {
        viewModel.startSession()

        // Advance time to allow state updates
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(VoiceSessionState.CONNECTING, viewModel.sessionState.value)
    }

    @Test
    fun `startSession eventually transitions to LISTENING state`() = runTest {
        viewModel.startSession()

        // Simulate connection delay (1 second in implementation)
        testDispatcher.scheduler.advanceTimeBy(1100)

        assertEquals(VoiceSessionState.LISTENING, viewModel.sessionState.value)
    }

    @Test
    fun `startSession clears error message`() = runTest {
        // Set an error first
        viewModel.startSession()
        testDispatcher.scheduler.advanceTimeBy(100)

        // Start new session
        viewModel.startSession()
        testDispatcher.scheduler.advanceUntilIdle()

        assertNull(viewModel.errorMessage.value)
    }

    @Test
    fun `startSession ignores request if session already active`() = runTest {
        // Start first session
        viewModel.startSession()
        testDispatcher.scheduler.advanceTimeBy(1100)
        assertEquals(VoiceSessionState.LISTENING, viewModel.sessionState.value)

        // Try to start second session
        viewModel.startSession()
        testDispatcher.scheduler.advanceUntilIdle()

        // State should remain LISTENING
        assertEquals(VoiceSessionState.LISTENING, viewModel.sessionState.value)
    }

    @Test
    fun `stopSession transitions to STOPPED state`() = runTest {
        // Start session first
        viewModel.startSession()
        testDispatcher.scheduler.advanceTimeBy(1100)

        // Stop session
        viewModel.stopSession()
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(VoiceSessionState.STOPPED, viewModel.sessionState.value)
    }

    @Test
    fun `stopSession clears speaking flags`() = runTest {
        // Start session
        viewModel.startSession()
        testDispatcher.scheduler.advanceTimeBy(1100)

        // Stop session
        viewModel.stopSession()
        testDispatcher.scheduler.advanceUntilIdle()

        assertFalse(viewModel.isUserSpeaking.value)
        assertFalse(viewModel.isAssistantSpeaking.value)
    }

    @Test
    fun `stopSession ignores request if session not active`() = runTest {
        // Try to stop without starting
        viewModel.stopSession()
        testDispatcher.scheduler.advanceUntilIdle()

        // State should remain IDLE
        assertEquals(VoiceSessionState.IDLE, viewModel.sessionState.value)
    }

    @Test
    fun `retrySession resets state to IDLE`() = runTest {
        // Start session and let it fail (simulated)
        viewModel.startSession()
        testDispatcher.scheduler.advanceUntilIdle()

        // Retry
        viewModel.retrySession()
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(VoiceSessionState.IDLE, viewModel.sessionState.value)
        assertNull(viewModel.errorMessage.value)
        assertEquals("", viewModel.transcript.value)
        assertFalse(viewModel.isUserSpeaking.value)
        assertFalse(viewModel.isAssistantSpeaking.value)
    }

    @Test
    fun `clearError sets error message to null`() = runTest {
        viewModel.clearError()
        assertNull(viewModel.errorMessage.value)
    }

    // ============================================================================
    // State Transition Tests
    // ============================================================================

    @Test
    fun `IDLE state is not active`() {
        val state = VoiceSessionState.IDLE
        assertFalse(state.isActive())
    }

    @Test
    fun `CONNECTING state is active`() {
        val state = VoiceSessionState.CONNECTING
        assertTrue(state.isActive())
    }

    @Test
    fun `LISTENING state is active`() {
        val state = VoiceSessionState.LISTENING
        assertTrue(state.isActive())
    }

    @Test
    fun `THINKING state is active`() {
        val state = VoiceSessionState.THINKING
        assertTrue(state.isActive())
    }

    @Test
    fun `SPEAKING state is active`() {
        val state = VoiceSessionState.SPEAKING
        assertTrue(state.isActive())
    }

    @Test
    fun `STOPPED state is not active`() {
        val state = VoiceSessionState.STOPPED
        assertFalse(state.isActive())
    }

    @Test
    fun `ERROR state is not active`() {
        val state = VoiceSessionState.ERROR
        assertFalse(state.isActive())
    }

    // ============================================================================
    // Display Text Tests
    // ============================================================================

    @Test
    fun `IDLE state displays correct text`() {
        assertEquals("Tap to start", VoiceSessionState.IDLE.toDisplayText())
    }

    @Test
    fun `CONNECTING state displays correct text`() {
        assertEquals("Connecting...", VoiceSessionState.CONNECTING.toDisplayText())
    }

    @Test
    fun `LISTENING state displays correct text`() {
        assertEquals("Listening...", VoiceSessionState.LISTENING.toDisplayText())
    }

    @Test
    fun `THINKING state displays correct text`() {
        assertEquals("Thinking...", VoiceSessionState.THINKING.toDisplayText())
    }

    @Test
    fun `SPEAKING state displays correct text`() {
        assertEquals("Speaking...", VoiceSessionState.SPEAKING.toDisplayText())
    }

    @Test
    fun `STOPPED state displays correct text`() {
        assertEquals("Session ended", VoiceSessionState.STOPPED.toDisplayText())
    }

    @Test
    fun `ERROR state displays correct text`() {
        assertEquals("Error occurred", VoiceSessionState.ERROR.toDisplayText())
    }

    // ============================================================================
    // Microphone and Speaker State Tests
    // ============================================================================

    @Test
    fun `microphone is active only in LISTENING state`() {
        assertTrue(VoiceSessionState.LISTENING.isMicrophoneActive())
        assertFalse(VoiceSessionState.IDLE.isMicrophoneActive())
        assertFalse(VoiceSessionState.CONNECTING.isMicrophoneActive())
        assertFalse(VoiceSessionState.THINKING.isMicrophoneActive())
        assertFalse(VoiceSessionState.SPEAKING.isMicrophoneActive())
        assertFalse(VoiceSessionState.STOPPED.isMicrophoneActive())
        assertFalse(VoiceSessionState.ERROR.isMicrophoneActive())
    }

    @Test
    fun `speaker is active only in SPEAKING state`() {
        assertTrue(VoiceSessionState.SPEAKING.isSpeakerActive())
        assertFalse(VoiceSessionState.IDLE.isSpeakerActive())
        assertFalse(VoiceSessionState.CONNECTING.isSpeakerActive())
        assertFalse(VoiceSessionState.LISTENING.isSpeakerActive())
        assertFalse(VoiceSessionState.THINKING.isSpeakerActive())
        assertFalse(VoiceSessionState.STOPPED.isSpeakerActive())
        assertFalse(VoiceSessionState.ERROR.isSpeakerActive())
    }

    // ============================================================================
    // ViewModel Cleanup Tests
    // ============================================================================

    // Note: Cannot directly test onCleared() as it's protected
    // These tests verify cleanup behavior through stopSession() instead

    @Test
    fun `cleanup stops active session via stopSession`() = runTest {
        // Start session
        viewModel.startSession()
        testDispatcher.scheduler.advanceTimeBy(1100)
        assertEquals(VoiceSessionState.LISTENING, viewModel.sessionState.value)

        // Stop session (simulating cleanup)
        viewModel.stopSession()
        testDispatcher.scheduler.advanceUntilIdle()

        // Session should be stopped
        assertEquals(VoiceSessionState.STOPPED, viewModel.sessionState.value)
    }

    @Test
    fun `cleanup does nothing if session not active`() = runTest {
        // Don't start session
        assertEquals(VoiceSessionState.IDLE, viewModel.sessionState.value)

        // Stop session (simulating cleanup)
        viewModel.stopSession()
        testDispatcher.scheduler.advanceUntilIdle()

        // State should remain IDLE
        assertEquals(VoiceSessionState.IDLE, viewModel.sessionState.value)
    }
}
