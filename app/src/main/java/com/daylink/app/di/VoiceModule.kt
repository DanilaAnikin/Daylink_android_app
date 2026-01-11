package com.daylink.app.di

import com.daylink.app.audio.player.AudioPlayerFactory
import com.daylink.app.audio.recorder.AudioRecorderFactory
import com.daylink.app.data.repository.VoiceSessionRepository
import com.daylink.app.data.repository.VoiceSessionRepositoryImpl
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * VoiceModule - Hilt DI module for Voice Assistant dependencies
 *
 * Purpose: Provides singleton instances of voice session components for
 * consistent state management across the entire application.
 *
 * Feature: 070-voice-assistant-refactor
 *
 * Dependency Graph:
 * ```
 * OkHttpClient (from NetworkModule)
 *     ↓
 * VoiceSessionWebSocketFactory (Singleton, via @Inject constructor)
 *     ↓
 * VoiceSessionRepository (Singleton, bound to VoiceSessionRepositoryImpl)
 *     ↓
 * VoiceSessionViewModel (@HiltViewModel)
 *     ↓
 * VoiceSessionScreen (@Composable with hiltViewModel())
 * ```
 *
 * Key Components:
 * - VoiceSessionWebSocketFactory: Creates WebSocket connections with dynamic base URL
 *   (uses @Inject constructor directly, no @Provides needed)
 * - AudioRecorderFactory: Creates audio recorders for user speech (Kotlin object)
 * - AudioPlayerFactory: Creates audio players for assistant responses (Kotlin object)
 * - VoiceSessionRepository: Coordinates WebSocket, recorder, and player
 *   (interface bound to VoiceSessionRepositoryImpl)
 *
 * Architecture:
 * - VoiceSessionWebSocketFactory: Network layer for real-time communication
 * - AudioRecorderFactory: Audio input (microphone) with 24kHz 16-bit PCM mono
 * - AudioPlayerFactory: Audio output (speaker) with 24kHz 16-bit PCM mono streaming playback
 * - VoiceSessionRepository: Repository pattern for session lifecycle management
 *
 * @see VoiceSessionWebSocketFactory for WebSocket connection management
 * @see AudioRecorderFactory for audio recording
 * @see AudioPlayerFactory for audio playback
 * @see VoiceSessionRepository for session coordination
 * @see VoiceSessionRepositoryImpl for implementation details
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class VoiceModule {

    /**
     * Bind VoiceSessionRepository interface to VoiceSessionRepositoryImpl
     *
     * Uses @Binds for zero-overhead interface binding. The implementation
     * (VoiceSessionRepositoryImpl) uses @Inject constructor for its dependencies.
     *
     * Features:
     * - Session lifecycle management (start, stop)
     * - Real-time state updates via callbacks
     * - Transcript tracking
     * - Speaking state monitoring (user and assistant)
     * - Error handling with user-friendly messages
     * - Automatic reconnection with exponential backoff
     *
     * @param impl The VoiceSessionRepositoryImpl instance (created via @Inject constructor)
     * @return VoiceSessionRepository interface bound to the implementation
     */
    @Binds
    @Singleton
    abstract fun bindVoiceSessionRepository(
        impl: VoiceSessionRepositoryImpl
    ): VoiceSessionRepository

    companion object {
        /**
         * Provide AudioRecorderFactory as singleton
         *
         * AudioRecorderFactory is an object (Kotlin singleton), but we provide it
         * through Hilt for consistency and future extensibility (e.g., adding context
         * or configuration parameters).
         *
         * Features:
         * - 24kHz sample rate for AI Gateway compatibility
         * - 16-bit PCM mono audio format
         * - 100ms audio chunks (4800 bytes = 2400 samples x 2 bytes)
         * - Real-time streaming to WebSocket
         *
         * @return AudioRecorderFactory instance (Kotlin object)
         */
        @Provides
        @Singleton
        fun provideAudioRecorderFactory(): AudioRecorderFactory = AudioRecorderFactory

        /**
         * Provide AudioPlayerFactory as singleton
         *
         * AudioPlayerFactory is an object (Kotlin singleton), but we provide it
         * through Hilt for consistency and future extensibility.
         *
         * Features:
         * - 24kHz sample rate matching AI Gateway output
         * - 16-bit PCM mono audio format
         * - Streaming playback with minimal latency
         * - Automatic buffer management
         *
         * @return AudioPlayerFactory instance (Kotlin object)
         */
        @Provides
        @Singleton
        fun provideAudioPlayerFactory(): AudioPlayerFactory = AudioPlayerFactory
    }
}
